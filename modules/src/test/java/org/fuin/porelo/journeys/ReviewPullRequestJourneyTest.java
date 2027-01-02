package org.fuin.porelo.journeys;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.FileOutputStream;
import java.io.PrintStream;
import java.lang.ProcessBuilder.Redirect;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import org.fuin.provewalk.core.Journey;
import org.fuin.provewalk.core.JourneyReader;
import org.fuin.provewalk.core.Phase;
import org.fuin.provewalk.core.Presentation;
import org.fuin.provewalk.core.RunListener;
import org.fuin.provewalk.core.RunResult;
import org.fuin.provewalk.core.Runner;
import org.fuin.provewalk.display.Viewer;
import org.fuin.provewalk.surface.cli.VisibleTerminal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/** Plays the real journey with stand-ins for the forge, the window, the IDE, the browser and porelo. Git is real. */
class ReviewPullRequestJourneyTest {

    private static final Path JOURNEY = Path.of("../journeys/review-pull-request.feature");

    private static final String REWORDED = "With 10 percent off, 1000 becomes 1100 instead of 900.";

    @TempDir
    private Path fake;

    private Workstation workstation;

    private StandInForge forge;

    private StandInIde ide;

    private StandInBrowser browser;

    private StandInWindow window;

    private boolean simulated;

    @BeforeEach
    void startStandIns() throws Exception {
        workstation = new Workstation(Files.createDirectory(fake.resolve("home")), fake.resolve("data"),
                fake.resolve("porelo.list"), WorkWithAgentJourneyTest.install(fake, "porelo"),
                WorkWithAgentJourneyTest.install(fake, "podman"), "no-journalctl-needed",
                fake.resolve("packaged"), fake.resolve("runtime"));
        forge = new StandInForge(fake);
        ide = new StandInIde(workstation, "review-1", "Invoice.java", forge.comments::add);
        browser = new StandInBrowser(workstation, forge);
        window = new StandInWindow(fake, workstation);
        SimulatedRun.installProvider(fake);
    }

    @AfterEach
    void nothingIsLeftOpen() throws Exception {
        SimulatedRun.endProgram(workstation);
        forge.close();
        assertThat(ide.open).as("open IDEs after every run, also a stopped one").isZero();
        assertThat(window.open).as("open windows after every run, also a stopped one").isZero();
        assertThat(browser.open).as("open browsers after every run, also a stopped one").isZero();
    }

    @Test
    void theRewordedCommentAndTheRepairReachTheForge() throws Exception {
        final RunResult result = run();

        assertThat(result.stop()).as("the pull request was reviewed").isEmpty();
        assertThat(result.passed()).as("every sentence of the journey").hasSize(21);
        assertThat(browser.pages).as("the page that the person looks at").singleElement().asString()
                .endsWith("/kim/tool/pulls/1/files");
        assertThat(forge.comments).as("comments at the forge, as Porelo sends them").extracting(HeldComment::shown)
                .containsExactly("src/Invoice.java:9: " + REWORDED.replace(":", "\\:"));
        assertThat(new Git().branches(forge.repository())).as("branches at the forge")
                .containsOnlyKeys("refs/heads/main", "refs/heads/discount-and-average");
        assertThat(Fault.in(new Git().file(forge.repository(), "discount-and-average", Fault.FILE)))
                .as("mistakes in the code of the pull request at the forge").isEmpty();
        assertThat(new Git().branchNames(workstation.checkout("tool"))).as("the repair is in the checkout")
                .contains("porelo/review-1");
        assertThat(Files.readString(fake.resolve("held-review-1.json"))).as("the comment about the second mistake still waits")
                .contains("The loop runs one step too far.").doesNotContain("Nothing tests these methods.");
        assertThat(Files.readString(result.files().timeline())).as("no secret in the run").doesNotContain("stand-in");
    }

    @Test
    void takesTheSameCourseTwiceWithTheSimulatedModel() throws Exception {
        simulated = true;
        final RunResult first = run();
        assertThat(first.stop()).as("the first run").isEmpty();
        runner().clean(first.files());
        forge.reset();

        final RunResult second = run();

        assertThat(second.stop()).as("the second run").isEmpty();
        assertThat(SimulatedRun.saved(first, Results.MODEL_REQUESTS)).as("what the agent asked")
                .startsWith("review-1 1: read the change\n").endsWith("review-1 4: say that the review is done")
                .isEqualTo(SimulatedRun.saved(second, Results.MODEL_REQUESTS));
        assertThat(SimulatedRun.saved(first, Results.MODEL_OUTCOMES)).as("what the agent handed in")
                .matches("review-1: files [0-9a-f]{40}").isEqualTo(SimulatedRun.saved(second, Results.MODEL_OUTCOMES));
    }

    /** The review itself would go on for up to 15 minutes. */
    @Test
    @Timeout(30)
    void endsAtOnceWhenTheAgentGetsNoAnswer() throws Exception {
        simulated = true;

        assertStopIn("unknown-review", "let-agent-review", Phase.ACTION, "The simulated model has no answer for POST /v1/messages");
    }

    @Test
    void noticesARequestToARealProvider() throws Exception {
        simulated = true;

        assertStopIn("real-upstream", "let-agent-review", Phase.OUTCOME, "model requests go to https://api.anthropic.com");
    }

    @Test
    void cleanupRemovesTheRepositoryAtTheForgeAndEverythingHere() throws Exception {
        final RunResult result = run();
        final String name = String.valueOf(forge.repository().getFileName()).replace(".git", "");

        runner().clean(result.files());

        assertThat(forge.deleted).as("repositories deleted at the forge").containsExactly(name);
        assertThat(workstation.checkout("tool")).as("the checkout").doesNotExist();
        assertThat(workstation.mirror("tool")).as("the mirror").doesNotExist();
    }

    @Test
    void viewerSeesTheCodeBeforeTheReview() throws Exception {
        final Path screen = fake.resolve("screen");
        final RunResult result;
        try (PrintStream out = new PrintStream(new FileOutputStream(screen.toFile(), true), true, StandardCharsets.UTF_8)) {
            final Presentation presentation = project().presentation(
                    new VisibleTerminal(out, Redirect.appendTo(screen.toFile()), workstation.home(), VisibleTerminal.Pace.NONE),
                    Viewer.of(out, fake.resolve("screen.mkv"), Duration.ZERO, Duration.ZERO));
            result = new Runner(presentation.bindings(), fake.resolve("runs"), presentation.scenes()).run(journey()).get(0);
        }

        assertThat(result.stop()).as("the presentation").isEmpty();
        assertThat(Files.readString(screen)).as("the terminal").contains("return price + price * percent / 100;");
    }

    @Test
    void saysWhatIsMissingForTheForge() throws Exception {
        Files.delete(fake.resolve("forge-settings/kim.token"));

        WorkWithAgentJourneyTest.assertStop(run(), "open-pull-request", Phase.ENTRY, "the file " + fake.resolve("forge-settings/kim.token"));
    }

    @Test
    void aWrongTokenFileIsNamedWithoutItsContent() throws Exception {
        Files.writeString(fake.resolve("forge-settings/kim.token"), "first-secret\nsecond-secret\n");

        final RunResult result = run();

        WorkWithAgentJourneyTest.assertStop(result, "open-pull-request", Phase.ENTRY, "has something else than one token");
        assertThat(Files.readString(result.files().timeline()) + Files.readString(
                result.files().timeline().resolveSibling("checkpoint.json"))).as("what is saved").doesNotContain("secret");
    }

    @Test
    void noticesThatTheRepairLeavesAMistake() throws Exception {
        assertStopIn("half-repair", "let-agent-review", Phase.OUTCOME,
                "mistakes that are still in the waiting commit: expected [] but was [AVERAGE]");
    }

    @Test
    void noticesACommentInAnotherName() throws Exception {
        forge.author = Forge.COLLEAGUE;

        WorkWithAgentJourneyTest.assertStop(run(), "release-comment", Phase.OUTCOME, "but was [by kim: src/Invoice.java:9: ");
    }

    @Test
    void stopsWhenTheForgeNeverShowsWhatWasPushed() throws Exception {
        forge.learnsBranches = false;

        WorkWithAgentJourneyTest.assertStop(run(), "open-pull-request", Phase.ACTION,
                "The forge does not show the pushed branches after 2 s, only []");
    }

    @Test
    void noticesThatThePageDoesNotShowTheComment() throws Exception {
        browser.showsNothing = true;

        WorkWithAgentJourneyTest.assertStop(run(), "look-at-comment", Phase.OUTCOME,
                "comments on the page: expected [alex: " + REWORDED + "] but was []");
    }

    @Test
    void noticesThatThePageDoesNotShowTheChangedLines() throws Exception {
        browser.showsNoAddedLines = true;

        WorkWithAgentJourneyTest.assertStop(run(), "look-at-repair", Phase.OUTCOME,
                "added lines that the page does not show: expected [] but was [");
    }

    @Test
    void goesToTheWorkWhenTheWindowOpensWithAnotherPage() throws Exception {
        window.begins = "machines";

        assertThat(run().stop()).as("the pull request was reviewed").isEmpty();
    }

    @Test
    void saysWhatIsMissingForTheBrowser() throws Exception {
        browser.missing.add("firefox");

        WorkWithAgentJourneyTest.assertStop(run(), "look-at-comment", Phase.ENTRY, "missing for the browser");
    }

    @Test
    void aRepositoryOfTheSameNameIsNotTouched() throws Exception {
        WorkWithAgentJourneyTest.git(fake.resolve("forge").resolve(Forge.COLLEAGUE), "init", "--quiet", "--bare", "tool.git");

        final RunResult result = run();
        runner().clean(result.files());

        WorkWithAgentJourneyTest.assertStop(result, "open-pull-request", Phase.ENTRY, "the forge has no such repository");
        assertThat(forge.deleted).as("repositories deleted at the forge").isEmpty();
    }

    @Test
    void stopsWhenTheReviewDoes() throws Exception {
        assertStopIn("review-refused", "let-agent-review", Phase.ACTION, "(exit code 70)");
    }

    /** For example because the provider refuses every request. */
    @Test
    void stopsAtOnceWhenTheAgentFails() throws Exception {
        assertStopIn("agent-fails", "let-agent-review", Phase.ACTION, "It ended with code 1.");
    }

    @Test
    void noticesThatTheAgentMissedAMistake() throws Exception {
        assertStopIn("one-mistake", "let-agent-review", Phase.OUTCOME,
                "mistakes without a waiting comment: expected [] but was [AVERAGE]");
    }

    @Test
    void showsNoFileOutsideTheCheckout() throws Exception {
        final Path elsewhere = workstation.checkout("tool").resolveSibling("private.txt");
        Files.createDirectories(elsewhere.getParent());
        Files.writeString(elsewhere, "private");

        assertStopIn("comment-elsewhere", "read-held-comments", Phase.ACTION, "outside the checkout: ../private.txt");
    }

    @Test
    void noticesThatTheCommentsWouldGoOutAtOnce() throws Exception {
        window.faults.add(StandInWindow.Fault.ONLINE);

        WorkWithAgentJourneyTest.assertStop(run(), "choose-pull-request", Phase.OUTCOME, "waits for the person");
    }

    @Test
    void noticesThatNoRepairWaits() throws Exception {
        assertStopIn("no-push", "let-agent-review", Phase.OUTCOME, "a commit waits at the gate: does not hold");
    }

    @Test
    void noticesThatTheRepairWasPushedToThePullRequest() throws Exception {
        assertStopIn("pushes", "let-agent-review", Phase.OUTCOME, "branches at the forge: expected");
    }

    @Test
    void noticesWhatTheIdeDoesWrong() throws Exception {
        final String released = "release-comment: comments at the pull request: expected [src/Invoice.java:9: " + REWORDED + "] but was [";
        final Map<StandInIde.Fault, String> stops = Map.ofEntries(
                Map.entry(StandInIde.Fault.COMMENT_TOO_MANY,
                        "read-held-comments: number of comments shown: expected 3 but was 4"),
                Map.entry(StandInIde.Fault.EDIT_LOST,
                        "reword-comment: waiting comments that the person has changed: expected [" + REWORDED + "] but was []"),
                Map.entry(StandInIde.Fault.EDITS_ANOTHER, "but was [another one: src/Invoice.java:15: With 10 percent"),
                Map.entry(StandInIde.Fault.RELEASE_LOST, released + "]"),
                Map.entry(StandInIde.Fault.RELEASES_OLD_TEXT, released + "src/Invoice.java:9: The discount is added."),
                Map.entry(StandInIde.Fault.RELEASES_ELSEWHERE, released + "src/Invoice.java:10: With 10 percent"),
                Map.entry(StandInIde.Fault.RELEASES_ALL, released + "src/Invoice.java:15: The loop"),
                Map.entry(StandInIde.Fault.REFUSAL_LOST, "refuse-comment: the comment no longer waits: does not hold"),
                Map.entry(StandInIde.Fault.REFUSES_ANOTHER, "refuse-comment: the comment no longer waits: does not hold"),
                Map.entry(StandInIde.Fault.MOVES_PULL_REQUEST,
                        "merge-repair: Entry is missing: commit that is checked out: expected"),
                Map.entry(StandInIde.Fault.MERGE_LOST, "merge-repair: commit that is checked out: expected"),
                Map.entry(StandInIde.Fault.PUSH_LOST, "push-repair: branches at the forge: expected"));
        for (final Map.Entry<StandInIde.Fault, String> stop : stops.entrySet()) {
            ide.faults.add(stop.getKey());
            final RunResult result = run();
            ide.faults.clear();

            final RunResult.Stop reason = result.stop().orElseThrow();
            assertThat(reason.call().moduleId() + ": " + reason.reason()).as("the stop for " + stop.getKey())
                    .contains(stop.getValue());
            runner().clean(result.files());
            forge.reset();
        }
    }

    private void assertStopIn(String situation, String module, Phase phase, String reason) throws Exception {
        Files.createFile(fake.resolve(situation));

        WorkWithAgentJourneyTest.assertStop(run(), module, phase, reason);
    }

    private PoreloProject project() {
        return new PoreloProject(workstation, Example.UTILS4J, Installer.APT, ide, window, browser, forge.reader(),
                Duration.ofSeconds(2), simulated);
    }

    private Runner runner() {
        return new Runner(project().bindings(), fake.resolve("runs"), RunListener.NONE);
    }

    private Journey journey() throws Exception {
        final Path file = Files.writeString(fake.resolve("review-pull-request.feature"),
                Files.readString(JOURNEY).replace("\"invoices\"", "\"tool\""));
        return new JourneyReader(project().modules(), project().bindings()).read(file);
    }

    private RunResult run() throws Exception {
        return runner().run(journey()).get(0);
    }
}
