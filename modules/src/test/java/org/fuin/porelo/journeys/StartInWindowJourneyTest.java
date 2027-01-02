package org.fuin.porelo.journeys;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.FileOutputStream;
import java.io.PrintStream;
import java.lang.ProcessBuilder.Redirect;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Optional;
import org.fuin.provewalk.core.Journey;
import org.fuin.provewalk.core.JourneyReader;
import org.fuin.provewalk.core.Phase;
import org.fuin.provewalk.core.Presentation;
import org.fuin.provewalk.core.RecordingMark;
import org.fuin.provewalk.core.RunListener;
import org.fuin.provewalk.core.RunResult;
import org.fuin.provewalk.core.Runner;
import org.fuin.provewalk.display.Viewer;
import org.fuin.provewalk.surface.cli.VisibleTerminal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Plays the real journey with a stand-in for the window and small scripts in place of porelo and podman. Git is real. */
class StartInWindowJourneyTest {

    private static final Path JOURNEY = Path.of("../journeys/start-in-window.feature");

    private static final String TASK = "fuin-libs";

    @TempDir
    private Path fake;

    private Workstation workstation;

    private StandInWindow window;

    @BeforeEach
    void installFakes() throws Exception {
        workstation = new Workstation(Files.createDirectory(fake.resolve("home")), fake.resolve("data"),
                fake.resolve("porelo.list"), WorkWithAgentJourneyTest.install(fake, "porelo"),
                WorkWithAgentJourneyTest.install(fake, "podman"), "no-journalctl-needed",
                fake.resolve("packaged"), fake.resolve("runtime"));
        window = new StandInWindow(fake, workstation);
    }

    @AfterEach
    void noWindowIsLeft() {
        assertThat(window.open).as("open windows after every run, also a stopped one").isZero();
    }

    @Test
    void theTaskStartedInTheWindowIsWorkedOnInTheConsole() throws Exception {
        final RunResult result = run();

        assertThat(result.stop()).as("the change waits").isEmpty();
        assertThat(result.passed()).as("every sentence of the journey").hasSize(13);
        assertThat(window.started).as("starts").isEqualTo(1);
    }

    @Test
    void goesOnBesideTasksOfOtherJourneys() throws Exception {
        Files.createDirectories(fake.resolve("tasks/console"));

        assertThat(run().stop()).as("the window lists both tasks").isEmpty();
    }

    @Test
    void goesOnWithoutSshIfTheForgeNeedsNone() throws Exception {
        window.faults.add(StandInWindow.Fault.NO_SSH_NEEDED);

        assertThat(run().stop()).as("the change waits").isEmpty();
    }

    @Test
    void typesTheModelThatTheEnvironmentNames() throws Exception {
        window.model = Optional.of("a/model");

        assertThat(run().stop()).as("the change waits").isEmpty();
        assertThat(window.typedModel).as("otherwise another model would work, and cost").isEqualTo("a/model");
    }

    @Test
    void waitsForAnAgentThatPushesOnlyAfterItsAnswer() throws Exception {
        Files.createFile(fake.resolve("late-push"));

        assertThat(run().stop()).as("the change comes while the person waits").isEmpty();
    }

    @Test
    void seesAChangeOfTwoCommits() throws Exception {
        Files.createFile(fake.resolve("two-commits"));

        assertThat(run().stop()).as("the change waits").isEmpty();
    }

    @Test
    void saysThatNoChangeIsWaitingIfTheAgentDoesNotPush() throws Exception {
        Files.createFile(fake.resolve("no-push"));

        WorkWithAgentJourneyTest.assertStop(run(), "see-waiting-change", Phase.ACTION, "the waiting commit of " + TASK);
    }

    @Test
    void viewerSeesTheWindowAndThenTheTerminal() throws Exception {
        final Path screen = fake.resolve("screen");
        final RunResult result;
        try (PrintStream out = new PrintStream(new FileOutputStream(screen.toFile(), true), true, StandardCharsets.UTF_8)) {
            final Presentation presentation = project().presentation(
                    new VisibleTerminal(out, Redirect.appendTo(screen.toFile()), workstation.home(), VisibleTerminal.Pace.NONE),
                    Viewer.of(out, fake.resolve("screen.mkv"), Duration.ZERO, Duration.ZERO));
            result = new Runner(presentation.bindings(), fake.resolve("runs"), presentation.scenes()).run(journey()).get(0);
        }

        assertThat(result.stop()).as("the presentation").isEmpty();
        assertThat(Files.readString(screen)).as("the turn to the window and back").containsSubsequence(RecordingMark.screen("window"),
                "provewalk click", RecordingMark.TERMINAL, "task list", "task subtrees", "Related libraries", "detached",
                RecordingMark.screen("window"), "provewalk click", "provewalk click", "provewalk click");
        assertThat(Files.readString(screen)).as("what the window shows is not shown again in the terminal")
                .doesNotContain("gate pending").containsOnlyOnce("task list");
    }

    @Test
    void doesNotStartATaskWithAnotherName() throws Exception {
        window.faults.add(StandInWindow.Fault.OTHER_NAME);

        WorkWithAgentJourneyTest.assertStop(run(), "start-in-window", Phase.ACTION, "in what will be started");
        assertThat(window.started).as("starts").isZero();
    }

    @Test
    void saysWhyTheStartFailed() throws Exception {
        window.faults.add(StandInWindow.Fault.START_FAILS);

        WorkWithAgentJourneyTest.assertStop(run(), "start-in-window", Phase.ACTION, "It did not come up. (exit code 70)");
    }

    @Test
    void noticesThatARepositoryIsMissingInTheCheckout() throws Exception {
        window.faults.add(StandInWindow.Fault.ONE_LESS);

        WorkWithAgentJourneyTest.assertStop(run(), "task-runs", Phase.OUTCOME,
                "the checkout has a directory for every chosen repository: does not hold");
    }

    @Test
    void noticesThatTheAgentLeftOutARepository() throws Exception {
        Files.createFile(fake.resolve("one-only"));

        WorkWithAgentJourneyTest.assertStop(run(), "see-waiting-change", Phase.OUTCOME, "files that the waiting commit changes");
    }

    @Test
    void noticesThatTheWindowDoesNotListTheTask() throws Exception {
        window.faults.add(StandInWindow.Fault.NOT_LISTED);

        WorkWithAgentJourneyTest.assertStop(run(), "look-at-tasks", Phase.OUTCOME,
                "the window lists exactly the tasks that Porelo has: does not hold");
    }

    @Test
    void saysWhatIsMissingForTheWindow() throws Exception {
        window.missing.add("xdotool");

        WorkWithAgentJourneyTest.assertStop(run(), "open-window", Phase.ENTRY, "xdotool");
    }

    @Test
    void cleanupRemovesTheTaskAndItsCheckout() throws Exception {
        final RunResult result = run();

        new Runner(project().bindings(), fake.resolve("runs"), RunListener.NONE).clean(result.files());

        assertThat(workstation.newCheckout(TASK)).as("the checkout").doesNotExist();
        assertThat(workstation.mirror(TASK)).as("the gate's mirror, which would refuse the name").doesNotExist();
        assertThat(fake.resolve("tasks").resolve(TASK)).as("the task").doesNotExist();
    }

    private PoreloProject project() {
        return new PoreloProject(workstation, Example.UTILS4J, Installer.APT, IntelliJ.on(workstation), window);
    }

    private Journey journey() throws Exception {
        return new JourneyReader(project().modules(), project().bindings()).read(JOURNEY);
    }

    private RunResult run() throws Exception {
        return new Runner(project().bindings(), fake.resolve("runs"), RunListener.NONE).run(journey()).get(0);
    }
}
