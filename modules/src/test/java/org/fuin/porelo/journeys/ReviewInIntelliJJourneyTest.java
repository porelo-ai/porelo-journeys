package org.fuin.porelo.journeys;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.lang.ProcessBuilder.Redirect;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.stream.Stream;
import org.fuin.provewalk.core.Journey;
import org.fuin.provewalk.core.JourneyReader;
import org.fuin.provewalk.core.Phase;
import org.fuin.provewalk.core.Presentation;
import org.fuin.provewalk.core.RecordingMark;
import org.fuin.provewalk.core.RunFiles;
import org.fuin.provewalk.core.RunListener;
import org.fuin.provewalk.core.RunResult;
import org.fuin.provewalk.core.Runner;
import org.fuin.provewalk.surface.cli.VisibleTerminal;
import org.fuin.provewalk.display.Viewer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Plays the real journey with a stand-in for the IDE and small scripts in place of porelo and podman. Git is real. */
class ReviewInIntelliJJourneyTest {

    private static final Path JOURNEY = Path.of("../journeys/review-in-intellij.feature");

    @TempDir
    private Path fake;

    private Workstation workstation;

    private Example example;

    private StandInIde ide;

    private String waiting = "";

    /** A task has handed in its change, as the journey with the agent leaves it. */
    @BeforeEach
    void handInAChange() throws Exception {
        workstation = new Workstation(Files.createDirectory(fake.resolve("home")), fake.resolve("data"),
                fake.resolve("porelo.list"), WorkWithAgentJourneyTest.install(fake, "porelo"),
                WorkWithAgentJourneyTest.install(fake, "podman"), "no-journalctl-needed",
                fake.resolve("packaged"), fake.resolve("runtime"));
        example = WorkWithAgentJourneyTest.example(fake);
        ide = new StandInIde(workstation);
        final Path source = fake.resolve("source");
        final Path checkout = workstation.checkout("tool");
        final Path workspace = fake.resolve("tasks/console/workspace");
        WorkWithAgentJourneyTest.git(source, "reset", "--quiet", "--hard", example.commit());
        WorkWithAgentJourneyTest.git(source, "clone", "--quiet", "--bare", ".", workstation.origin("tool").toString());
        WorkWithAgentJourneyTest.git(source, "clone", "--quiet", workstation.origin("tool").toString(), checkout.toString());
        WorkWithAgentJourneyTest.git(source, "clone", "--quiet", "--bare", ".", workstation.mirror("tool").toString());
        WorkWithAgentJourneyTest.git(source, "clone", "--quiet", workstation.mirror("tool").toString(), workspace.toString());
        Files.writeString(checkout.resolve("porelo.yml"), "image:\n");
        for (final String file : List.of(WorkWithAgentJourneyTest.MAIN, WorkWithAgentJourneyTest.TEST, "CHANGELOG.md")) {
            Files.writeString(workspace.resolve(file), "first\n// changed by console\n");
        }
        WorkWithAgentJourneyTest.commit(workspace, "Work of console", "--all");
        WorkWithAgentJourneyTest.git(workspace, "push", "--quiet", "origin", "HEAD:refs/porelo/incoming/console");
        waiting = new Git().head(workspace);
    }

    @AfterEach
    void noIdeIsLeft() {
        assertThat(ide.open).as("open IDEs after every run, also a stopped one").isZero();
    }

    @Test
    void theReviewedCommitReachesItsOwnBranchAndNothingElse() throws Exception {
        final RunResult result = run();

        assertThat(result.stop()).as("the change was approved").isEmpty();
        assertThat(result.passed()).as("every sentence of the journey").hasSize(6);
        assertThat(new Git().branch(workstation.checkout("tool"), "porelo/console")).as("the new branch").contains(waiting);
        assertThat(ide.approvals).as("approvals").isEqualTo(1);
        assertThat(pictures()).as("pictures for the report").anyMatch(name -> name.endsWith("review-of-console.png"))
                .anyMatch(name -> name.endsWith("branch-porelo-console.png"));
        assertThat(Files.readString(result.files().timeline())).as("where the person clicked")
                .contains("\"control\":\"porelo.approveNoBranch.ok\"", "\"bounds\":[0,0,100,100]")
                .containsSubsequence("Porelo.ShowWaiting", "HideAllWindows", "porelo.review.files", "Vcs.Show.Log",
                        "MaximizeToolWindow", "BranchesTreeComponent");
    }

    @Test
    void viewerSeesTheWaitingChangeInTheTerminalAndThenTurnsToTheIde() throws Exception {
        final Path screen = fake.resolve("screen");
        final RunResult result;
        try (PrintStream out = new PrintStream(new FileOutputStream(screen.toFile(), true), true, StandardCharsets.UTF_8)) {
            final Presentation presentation = project().presentation(
                    new VisibleTerminal(out, Redirect.appendTo(screen.toFile()), workstation.home(), VisibleTerminal.Pace.NONE),
                    Viewer.of(out, fake.resolve("screen.mkv"), Duration.ZERO, Duration.ZERO));
            result = new Runner(presentation.bindings(), fake.resolve("runs"), presentation.scenes()).run(journey()).get(0);
        }

        assertThat(result.stop()).as("the presentation").isEmpty();
        assertThat(Files.readString(screen)).as("the terminal, and what a recording of the IDE needs")
                .containsSubsequence("default tool console", "cd ~/tool", "porelo.yml", RecordingMark.SCREEN,
                        RecordingMark.WATCHING, "provewalk click");
    }

    @Test
    void leavesAnUnexpectedQuestionUnanswered() throws Exception {
        ide.faults.add(StandInIde.Fault.QUESTION);

        WorkWithAgentJourneyTest.assertStop(run(), "approve-change", Phase.ACTION, "\"Unread files\": Approve anyway?");

        assertNotApproved();
    }

    @Test
    void doesNotConfirmAnotherBranch() throws Exception {
        ide.faults.add(StandInIde.Fault.OTHER_BRANCH);

        WorkWithAgentJourneyTest.assertStop(run(), "approve-change", Phase.ACTION,
                "Expected a question about " + workstation.checkout("tool") + " as porelo/console but it was \"Bring Work");

        assertNotApproved();
    }

    @Test
    void doesNotConfirmAnotherCheckout() throws Exception {
        ide.faults.add(StandInIde.Fault.OTHER_CHECKOUT);

        WorkWithAgentJourneyTest.assertStop(run(), "approve-change", Phase.ACTION,
                "Expected a question about " + workstation.checkout("tool") + " as porelo/console but it was \"Bring Work");

        assertNotApproved();
    }

    @Test
    void noticesThatTheReviewDoesNotListEveryFile() throws Exception {
        ide.faults.add(StandInIde.Fault.FILE_MISSING);

        WorkWithAgentJourneyTest.assertStop(run(), "open-review", Phase.OUTCOME,
                "the review lists the files that the waiting commit changes: does not hold");
    }

    @Test
    void tellsDirectoriesFromFilesInASmallWindow() throws Exception {
        ide.faults.add(StandInIde.Fault.SMALL_WINDOW);

        assertThat(run().stop()).as("the change was approved").isEmpty();
    }

    @Test
    void noticesThatTheIdeShowsAnotherCommit() throws Exception {
        ide.faults.add(StandInIde.Fault.OTHER_COMMIT);

        WorkWithAgentJourneyTest.assertStop(run(), "look-at-branch", Phase.OUTCOME,
                "the commit shown is the one that Git names for porelo/console: does not hold");
    }

    @Test
    void noticesThatTheApprovalHadNoEffect() throws Exception {
        ide.faults.add(StandInIde.Fault.APPROVAL_LOST);

        WorkWithAgentJourneyTest.assertStop(run(), "approve-change", Phase.OUTCOME,
                "commit that waits at the gate: expected Optional.empty but was Optional[" + waiting);
    }

    @Test
    void noticesThatTheApprovalWasPushed() throws Exception {
        ide.faults.add(StandInIde.Fault.PUSHES);

        WorkWithAgentJourneyTest.assertStop(run(), "change-is-on-branch", Phase.OUTCOME, "branches in the origin: expected");
    }

    @Test
    void saysWhatIsMissingForTheIde() throws Exception {
        ide.missing.add("openbox");

        WorkWithAgentJourneyTest.assertStop(run(), "open-project", Phase.ENTRY, "openbox");
        assertThat(ide.starts).as("starts of the IDE").isZero();
    }

    @Test
    void doesNotApproveTwiceAfterARunThatEndedInTheApproval() throws Exception {
        ide.faults.add(StandInIde.Fault.CRASH_AFTER_APPROVAL);
        assertThatThrownBy(this::run).as("the end of the run").isInstanceOf(OutOfMemoryError.class);

        final RunResult result = resume(onlyRun());

        assertThat(result.stop()).as("the rest of the journey").isEmpty();
        assertThat(ide.approvals).as("approvals").isEqualTo(1);
        assertThat(ide.starts).as("the IDE was opened again to look at the branch").isEqualTo(2);
    }

    @Test
    void opensTheReviewAgainBeforeALaterApproval() throws Exception {
        ide.faults.add(StandInIde.Fault.OTHER_BRANCH);
        final RunResult stopped = run();
        assertThat(stopped.stop()).as("the first run").isPresent();
        ide.faults.clear();

        final RunResult result = resume(stopped.files());

        assertThat(result.stop()).as("the rest of the journey").isEmpty();
        assertThat(ide.approvals).as("approvals").isEqualTo(1);
    }

    @Test
    void looksAgainAfterAStopInADisplayCheck() throws Exception {
        for (final StandInIde.Fault fault : List.of(StandInIde.Fault.FILE_MISSING, StandInIde.Fault.OTHER_COMMIT)) {
            ide.faults.add(fault);
        }
        final RunResult first = run();
        ide.faults.remove(StandInIde.Fault.FILE_MISSING);
        final RunResult second = resume(first.files());
        WorkWithAgentJourneyTest.assertStop(second, "look-at-branch", Phase.OUTCOME, "the commit shown");
        ide.faults.clear();

        assertThat(resume(second.files()).stop()).as("the rest of the journey").isEmpty();
        assertThat(ide.approvals).as("approvals").isEqualTo(1);
    }

    @Test
    void cleanupRemovesWhatTheIdeLeft() throws Exception {
        final RunResult result = run();

        runner().clean(result.files());

        assertThat(workstation.ide()).as("the IDE's own directory").doesNotExist();
        assertThat(workstation.checkout("tool").resolve(".idea")).as("the IDE's settings").doesNotExist();
        assertThat(workstation.checkout("tool")).as("the checkout, which was there before").isDirectory();
    }

    private void assertNotApproved() throws Exception {
        assertThat(ide.approvals).as("approvals").isZero();
        assertThat(new Git().ref(workstation.mirror("tool"), "refs/porelo/incoming/console")).as("what waits")
                .contains(waiting);
    }

    private List<String> pictures() throws IOException {
        try (Stream<Path> files = Files.list(workstation.cache().resolve("screenshots"))) {
            return files.map(Path::toString).toList();
        }
    }

    private RunFiles onlyRun() throws IOException {
        try (Stream<Path> runs = Files.list(fake.resolve("runs"))) {
            return new RunFiles(runs.findFirst().orElseThrow());
        }
    }

    private PoreloProject project() {
        return new PoreloProject(workstation, example, Installer.APT, ide, ControlTower.on(workstation));
    }

    private Runner runner() {
        return new Runner(project().bindings(), fake.resolve("runs"), RunListener.NONE);
    }

    private Journey journey() throws Exception {
        final Path file = Files.writeString(fake.resolve("review-in-intellij.feature"),
                Files.readString(JOURNEY).replace("\"utils4j\"", "\"tool\""));
        return new JourneyReader(project().modules(), project().bindings()).read(file);
    }

    private RunResult run() throws Exception {
        return runner().run(journey()).get(0);
    }

    private RunResult resume(RunFiles files) throws Exception {
        return runner().resume(journey(), files);
    }
}
