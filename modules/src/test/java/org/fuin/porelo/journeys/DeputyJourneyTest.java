package org.fuin.porelo.journeys;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.StreamSupport;
import org.fuin.provewalk.core.Journey;
import org.fuin.provewalk.core.JourneyReader;
import org.fuin.provewalk.core.Phase;
import org.fuin.provewalk.core.RunListener;
import org.fuin.provewalk.core.RunResult;
import org.fuin.provewalk.core.Runner;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/** Plays the real journey with stand-ins for GitHub, the planner and the window, and the real program of the simulated model. */
@Timeout(120)
class DeputyJourneyTest {

    private static final Path JOURNEY = Path.of("../journeys/deputy.feature");

    @TempDir
    private Path fake;

    private Workstation workstation;

    private StandInBoard board;

    private StandInPlanner planner;

    private StandInPlanWindow window;

    private PlanBoard reader;

    @BeforeEach
    void installFakes() throws Exception {
        workstation = new Workstation(Files.createDirectory(fake.resolve("home")), fake.resolve("data"), fake.resolve("porelo.list"),
                WorkWithAgentJourneyTest.install(fake, "porelo"), WorkWithAgentJourneyTest.install(fake, "podman"),
                WorkWithAgentJourneyTest.install(fake, "journalctl"), fake.resolve("packaged"), fake.resolve("runtime"));
        final Path provider = fake.resolve("packaged/providers/anthropic.yaml");
        Workstation.createDirectoryOf(provider);
        Files.writeString(provider, "name: anthropic\nupstream: https://api.anthropic.com\n");
        board = new StandInBoard();
        planner = new StandInPlanner(fake, workstation, board);
        window = new StandInPlanWindow(planner, board, workstation);
        reader = board.reader();
    }

    @AfterEach
    void endPrograms() throws Exception {
        board.close();
        planner.close();
        final Path owner = workstation.cache().resolve("simulated-model/owner");
        if (Files.exists(owner)) {
            new SimulatedModel(workstation, true).stop(Files.readString(owner));
        }
    }

    @Test
    void stopsTheStalledTaskAndPutsEverythingBack() throws Exception {
        final RunResult result = run();

        assertThat(result.stop()).as("where it stopped").isEmpty();
        assertThat(Files.readString(fake.resolve("forge-token"))).as("Porelo's token").isEqualTo(StandInBoard.TOKEN);
        assertThat(saved(result, Results.PLAN_COURSE)).as("what happened in each story").isEqualTo("""
                Greet politely: WORK_LANDED WORK_LANDED PLANNER
                Say goodbye politely: TASK_STOPPED STALLED deputy, ATTENTION_RAISED STOPPED_ON_REPORT deputy""");
        assertThat(saved(result, Results.MODEL_REQUESTS)).as("what the agents asked")
                .isEqualTo("deputy 1: watch the plan\nfarewell 1: wait for nothing\ngreeting 1: push the greeting");

        final String story = board.id("Say goodbye politely").replace("#", "%23");

        runner().clean(result.files());

        assertEverythingIsBack();
        assertThat(planner.orders).as("what the planner was told")
                .contains("POST /projects/deputy-journey/plans/" + StandInPlanner.PLAN + "/end",
                        "POST /projects/deputy-journey/stories/" + story + "/work/stop");
    }

    /** So that Porelo's planner, which keeps what it has built, builds them. */
    @Test
    void makesNewIssuesInEachRun() throws Exception {
        final RunResult first = run();
        assertThat(first.stop()).as("the first run").isEmpty();
        runner().clean(first.files());
        planner.forgetPlan();

        final RunResult second = run();

        assertThat(second.stop()).as("the second run").isEmpty();
        assertThat(saved(second, Results.issue("Say Good night"))).as("the issue's name")
                .isNotEqualTo(saved(first, Results.issue("Say Good night"))).isEqualTo(board.id("Say Good night"));
        assertThat(saved(second, Results.PLAN_COURSE)).as("what happened").isEqualTo(saved(first, Results.PLAN_COURSE));
        assertThat(Files.readString(workstation.cache().resolve("simulated-model/deputy.answers.yml"))).as("the answers")
                .contains("\"Build " + board.id("Say Good night") + " of " + board.id("Say goodbye politely") + ",\"")
                .doesNotContain("@Say Good night@");
    }

    @Test
    void cleansUpWhatIsGoneAlready() throws Exception {
        final RunResult result = run();
        board.issues.forEach(issue -> {
            issue.open = false;
            issue.onBoard = false;
        });

        runner().clean(result.files());

        assertEverythingIsBack();
    }

    @Test
    void takesTheFirstIssuesOffWhenAnotherCannotBeMade() throws Exception {
        board.takes = 3;

        final RunResult result = run();

        assertStop(result, "stories-are-unplanned", Phase.ACTION, "GitHub answered POST /repos/example/deputy-journey-words/issues with 500");
        assertThat(board.issues).as("the issues it has made").hasSize(3);
        runner().clean(result.files());
        assertThat(board.issues).as("issues that are open or on the project").noneMatch(issue -> issue.open || issue.onBoard);
        assertThat(workstation.projectFile("deputy-journey")).as("the project of this account").doesNotExist();
    }

    /** No file of a run may hold the token. */
    @Test
    void keepsTheTokenOutOfTheRun() throws Exception {
        final RunResult result = run();

        assertThat(result.stop()).as("where it stopped").isEmpty();
        try (var files = Files.walk(fake.resolve("runs"))) {
            for (final Path file : files.filter(Files::isRegularFile).toList()) {
                assertThat(new String(Files.readAllBytes(file), StandardCharsets.ISO_8859_1)).as(file.toString())
                        .doesNotContain(StandInBoard.TOKEN);
            }
        }
    }

    @Test
    void putsADraftBackAfterAStop() throws Exception {
        planner.faults.add(StandInPlanner.Fault.ONE_STORY);

        final RunResult result = run();

        assertStop(result, "make-plan", Phase.OUTCOME, "issues of the plan: expected [");
        runner().clean(result.files());
        assertEverythingIsBack();
        assertThat(planner.orders).as("what the planner was told")
                .contains("DELETE /projects/deputy-journey/plans/" + StandInPlanner.PLAN + "/draft?seen=3");
    }

    @Test
    void cleansUpWhileATaskIsStillStarting() throws Exception {
        planner.faults.add(StandInPlanner.Fault.NO_REPORT);
        final RunResult result = run();
        Files.writeString(fake.resolve("unfinished-start"), "");

        runner().clean(result.files());

        assertEverythingIsBack();
    }

    @Test
    void choosesTheProjectWhereTheWindowAsksForIt() throws Exception {
        window.severalProjects = true;

        assertThat(run().stop()).as("where it stopped").isEmpty();
    }

    @Test
    void waitsForTheListOfPlansBeforeItMakesAnother() throws Exception {
        window.looksBeforeList = 5;

        assertThat(run().stop()).as("where it stopped").isEmpty();
    }

    /** The window starts a task for the analysis, which takes longer than any other answer of it. */
    @Test
    void waitsForTheStartOfTheAnalysis() throws Exception {
        window.analysisStart = window.limit().plusSeconds(1);

        assertThat(run().stop()).as("where it stopped").isEmpty();
    }

    /** GitHub does not list an issue at once that was just put into a project. */
    @Test
    void goesOnWhileTheProjectDoesNotListTheNewIssuesYet() throws Exception {
        board.readsBeforeListed = 8;

        assertThat(run().stop()).as("where it stopped").isEmpty();
    }

    @Test
    void noticesAnIssueThatThePlannerOffersTwice() {
        assertThat(StoriesAreUnplanned.differences(List.of("a", "b"), List.of("b", "a"))).as("the same issues").isEmpty();
        assertThat(StoriesAreUnplanned.differences(List.of("a", "b"), List.of("a", "b", "b"))).as("one offered twice")
                .containsExactly("b only in the planner");
        assertThat(StoriesAreUnplanned.differences(List.of("a", "b"), List.of("b"))).as("one that is missing")
                .containsExactly("a only at GitHub");
    }

    @Test
    void noticesAMissingReportOfTheDeputy() throws Exception {
        planner.faults.add(StandInPlanner.Fault.NO_REPORT);

        assertStop(run(), "deputy-stops-task", Phase.OUTCOME, "who stopped the task and why: expected [deputy STALLED] but was []");
    }

    @Test
    void noticesThatAPersonStoppedTheTask() throws Exception {
        planner.faults.add(StandInPlanner.Fault.STOPPED_BY_PERSON);

        assertStop(run(), "deputy-stops-task", Phase.OUTCOME, "but was [PERSON STALLED]");
    }

    @Test
    void noticesATaskThatRunsOn() throws Exception {
        planner.faults.add(StandInPlanner.Fault.TASK_RUNS_ON);

        assertStop(run(), "deputy-stops-task", Phase.OUTCOME, "Porelo has stopped the task as well: does not hold");
    }

    @Test
    void noticesThatAHealthyTaskIsStopped() throws Exception {
        planner.faults.add(StandInPlanner.Fault.BOTH_STOPPED);

        assertStop(run(), "work-is-not-stopped", Phase.OUTCOME, "stops of its tasks: expected []");
    }

    @Test
    void noticesARequestToARealProvider() throws Exception {
        planner.faults.add(StandInPlanner.Fault.REAL_PROVIDER);

        assertStop(run(), "work-is-not-stopped", Phase.OUTCOME, "model requests go to https://api.anthropic.com");
    }

    @Test
    void noticesAPlanWithoutItsDeputy() throws Exception {
        planner.faults.add(StandInPlanner.Fault.NO_DEPUTY);

        assertStop(run(), "release-plan", Phase.OUTCOME, "its deputy is switched on: does not hold");
    }

    @Test
    void saysWhyTheWindowDoesNotRelease() throws Exception {
        window.faults.add(StandInPlanWindow.Fault.REFUSED);

        assertStop(run(), "release-plan", Phase.ACTION, "The draft was not released: it changed meanwhile.");
    }

    @Test
    void noticesAMissingQuestion() throws Exception {
        window.faults.add(StandInPlanWindow.Fault.NO_QUESTION);

        assertStop(run(), "see-stopped-task", Phase.ACTION, "the question about deputy-journey-words#");
    }

    @Test
    void noticesAnotherReasonInTheReport() throws Exception {
        window.faults.add(StandInPlanWindow.Fault.OTHER_REASON);

        assertStop(run(), "read-plan-report", Phase.OUTCOME, "with the reason of the deputy: does not hold");
    }

    @Test
    void noticesAnotherIssueInTheReport() throws Exception {
        window.faults.add(StandInPlanWindow.Fault.OTHER_ISSUE);

        assertStop(run(), "read-plan-report", Phase.OUTCOME, "the report names one stopped task");
    }

    @Test
    void touchesNothingWhileAnotherCredentialIsThere() throws Exception {
        Files.writeString(fake.resolve("other-token"), "");

        assertStop(run(), "stories-are-unplanned", Phase.ENTRY, "expected [anthropic-api-key] but was [a-real-one, anthropic-api-key]");

        assertThat(board.changes).as("changes at the forge").isEmpty();
        assertThat(fake.resolve("forge-token")).as("the token").doesNotExist();
    }

    @Test
    void touchesNothingInAProjectWithOtherIssues() throws Exception {
        final StandInBoard.Issue other = new StandInBoard.Issue("somewhere", 5, "Somebody else's story", "");
        other.onBoard = true;
        board.issues.add(other);

        assertStop(run(), "stories-are-unplanned", Phase.ENTRY, "there is already somewhere#5");

        assertThat(board.changes).as("changes at the forge").isEmpty();
    }

    @Test
    void touchesNothingThatEverybodyCanRead() throws Exception {
        board.publicRepositories = true;

        assertStop(run(), "stories-are-unplanned", Phase.ENTRY, "the repository deputy-journey is public");

        assertThat(board.changes).as("changes at the forge").isEmpty();
    }

    @Test
    void asksForWhatTheEnvironmentDoesNotSay() throws Exception {
        reader = PlanBoard.from(Map.of(PlanBoard.ADDRESS_VARIABLE, "https://example.org"));

        assertStop(run(), "stories-are-unplanned", Phase.ENTRY,
                "PORELO_JOURNEYS_BOARD with an address such as https://github.com/orgs/<name>/projects/<number>");
    }

    @Test
    void theAnswersGiveTheReasonThatTheReportMustShow() throws Exception {
        try (var answers = SimulatedModel.class.getResourceAsStream("deputy.answers.yml")) {
            assertThat(new String(answers.readAllBytes(), StandardCharsets.UTF_8)).contains(ReadPlanReport.REASON);
        }
    }

    @Test
    void touchesNothingWhileARepositoryHasAnotherBranch() throws Exception {
        board.branches.add("somebody-elses");

        assertStop(run(), "stories-are-unplanned", Phase.ENTRY, "deputy-journey-words has the branch somebody-elses");

        assertThat(board.changes).as("changes at the forge").isEmpty();
    }

    @Test
    void cleansUpNothingInAnotherProjectThanTheOneOfTheRun() throws Exception {
        final RunResult result = run();
        final List<String> changes = List.copyOf(board.changes);
        reader = board.reader("https://github.com/orgs/example/projects/8");

        assertThatThrownBy(() -> runner().clean(result.files())).hasMessageContaining("https://github.com/orgs/example/projects/7");

        assertThat(board.changes).as("changes at the forge").isEqualTo(changes);
        reader = board.reader();
        runner().clean(result.files());
        assertEverythingIsBack();
    }

    /** Otherwise it could store the token after the clean-up. */
    @Test
    void endsTheStorageOfTheTokenWithTheRun() throws Exception {
        Files.writeString(fake.resolve("slow-forge"), "");
        final Thread run = Thread.ofPlatform().start(() -> {
            try {
                run();
            } catch (Exception ex) {
                // The run is interrupted.
            }
        });
        for (int i = 0; i < 100 && !Files.exists(fake.resolve("asks-forge")); i++) {
            Thread.sleep(100);
        }
        assertThat(fake.resolve("asks-forge")).as("Porelo is asking the forge").exists();

        run.interrupt();
        run.join();
        Thread.sleep(3000);

        assertThat(fake.resolve("forge-token")).as("the token").doesNotExist();
    }

    @Test
    void noticesALandingThatDoesNotReachTheForge() throws Exception {
        planner.faults.add(StandInPlanner.Fault.NOT_AT_THE_FORGE);

        assertStop(run(), "work-is-not-stopped", Phase.OUTCOME, "but was {}");
    }

    @Test
    void noticesALandingWithoutTheChange() throws Exception {
        planner.faults.add(StandInPlanner.Fault.UNCHANGED);

        assertStop(run(), "work-is-not-stopped", Phase.OUTCOME, "but was {porelo/offer-2=Hello");
    }

    @Test
    void noticesARequestWithoutAnswerAtTheQuestion() throws Exception {
        window.faults.add(StandInPlanWindow.Fault.UNANSWERED_AT_QUESTION);

        assertStop(run(), "see-stopped-task", Phase.OUTCOME, StandInPlanWindow.UNANSWERED);
    }

    @Test
    void noticesARequestWithoutAnswerAtTheReport() throws Exception {
        window.faults.add(StandInPlanWindow.Fault.UNANSWERED_AT_REPORT);

        assertStop(run(), "read-plan-report", Phase.OUTCOME, StandInPlanWindow.UNANSWERED);
    }

    @Test
    void knowsTheAnalysisAfterAStopWhileThePlanIsMade() throws Exception {
        planner.faults.add(StandInPlanner.Fault.BROKEN_DRAFT);
        final RunResult stopped = run();
        assertThat(stopped.stop().orElseThrow().call().moduleId()).as("where it stopped").isEqualTo("make-plan");

        final RunResult resumed = runner().resume(journey(), stopped.files());

        // The window that the run had opened is gone, so it stops there at the latest.
        assertThat(resumed.stop().map(RunResult.Stop::phase)).as("the phase it stopped in").isNotEqualTo(Optional.of(Phase.ENTRY));
    }

    @Test
    @Timeout(60)
    void noticesAPlannerThatNamesOnePageAgainAndAgain() throws Exception {
        planner.faults.add(StandInPlanner.Fault.SAME_PAGE);

        assertStop(run(), "deputy-stops-task", Phase.OUTCOME, "page");
    }

    @Test
    void theStalledAgentWaitsAgainWhenItsWaitEnds() throws Exception {
        try (var answers = SimulatedModel.class.getResourceAsStream("deputy.answers.yml")) {
            final JsonNode farewell = StreamSupport.stream(new YAMLMapper().readTree(answers).path("conversations").spliterator(), false)
                    .filter(each -> each.path("name").asText().equals("farewell")).findFirst().orElseThrow();
            final JsonNode first = farewell.path("answers").path(0);
            final JsonNode last = farewell.path("answers").path(1);
            assertThat(last.path("repeat").asBoolean()).as("it waits again and again").isTrue();
            assertThat(last.path("calls").path(0).path("input").path("command").asText()).as("the wait")
                    .isEqualTo(first.path("calls").path(0).path("input").path("command").asText())
                    .contains("echo \"" + last.path("newest").asText() + "\"");
        }
    }

    private void assertEverythingIsBack() throws Exception {
        assertThat(board.issues).as("issues that are open or on the project").noneMatch(issue -> issue.open || issue.onBoard);
        assertThat(board.branches).as("branches").containsExactly("main");
        assertThat(board.files).as("files").containsEntry("deputy-journey-words/greeting.txt", "Hello\n");
        assertThat(new Porelo(workstation).allCredentials()).as("credentials").isEqualTo(Set.of());
        assertThat(workstation.projectFile("deputy-journey")).as("the project").doesNotExist();
        assertThat(new SimulatedModel(workstation, true).isGone()).as("the simulated model is gone").isTrue();
    }

    private static void assertStop(RunResult result, String module, Phase phase, String reason) {
        WorkWithAgentJourneyTest.assertStop(result, module, phase, reason);
    }

    private RunResult run() throws Exception {
        return runner().run(journey()).get(0);
    }

    private Runner runner() {
        return new Runner(project().bindings(), fake.resolve("runs"), RunListener.NONE);
    }

    private Journey journey() throws Exception {
        return new JourneyReader(project().modules(), project().bindings()).read(JOURNEY);
    }

    private PoreloProject project() {
        return new PoreloProject(workstation, window, reader, Duration.ofSeconds(1));
    }

    private static String saved(RunResult result, String name) throws IOException {
        return result.files().readCheckpoint().completed().stream().map(each -> each.results().get(name))
                .filter(value -> value != null).findFirst().orElseThrow();
    }
}
