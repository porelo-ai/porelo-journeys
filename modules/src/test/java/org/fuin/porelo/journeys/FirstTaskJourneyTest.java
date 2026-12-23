package org.fuin.porelo.journeys;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.lang.ProcessBuilder.Redirect;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.fuin.provewalk.core.Checkpoint;
import org.fuin.provewalk.core.Journey;
import org.fuin.provewalk.core.JourneyReader;
import org.fuin.provewalk.core.Phase;
import org.fuin.provewalk.core.Presentation;
import org.fuin.provewalk.core.RunListener;
import org.fuin.provewalk.core.RunResult;
import org.fuin.provewalk.core.Runner;
import org.fuin.provewalk.surface.cli.VisibleTerminal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Plays the real journey with a small script in place of porelo and the agent. Git is real. */
class FirstTaskJourneyTest {

    private static final Path JOURNEY = Path.of("../journeys/first-task.feature");

    @TempDir
    private Path fake;

    private Workstation workstation;

    @BeforeEach
    void installFakes() throws IOException {
        Files.createDirectory(fake.resolve("home"));
        workstation = new Workstation(fake.resolve("home"), fake.resolve("data"), install("porelo"));
    }

    @Test
    void changeWaitsAtTheGateAndTouchesNothingElse() throws Exception {
        final RunResult result = run();

        assertThat(result.stop()).isEmpty();
        assertThat(result.passed()).hasSize(4);
        final List<Checkpoint.Completed> completed = result.files().readCheckpoint().completed();
        final String initial = completed.get(1).results().get("greeting.initialCommit");
        final String waiting = completed.get(3).results().get("work.waitingCommit");
        assertThat(new Git().descends(workstation.mirror("greeting"), initial, waiting)).isTrue();
        assertThat(new Git().descends(workstation.mirror("greeting"), waiting, initial)).isFalse();
        assertThat(Files.readString(result.files().timeline())).contains(
                "\"task\",\"start\",\"work\",\"--agent\",\"claude\"");
    }

    @Test
    void saysThatNoChangeIsWaitingIfTheAgentDoesNotPush() throws Exception {
        given("no-push");

        assertStop(run(), "change-waits-at-gate", Phase.OUTCOME, "a commit waits at the gate: does not hold");
    }

    @Test
    void noticesThatTheAgentChangedMoreThanTheCode() throws Exception {
        given("too-much");

        assertStop(run(), "change-waits-at-gate", Phase.OUTCOME,
                "files outside src that the waiting commit changes: expected [] but was [pom.xml]");
    }

    @Test
    void noticesThatTheCheckoutWasTouched() throws Exception {
        given("leak");

        assertStop(run(), "change-waits-at-gate", Phase.OUTCOME, "changes in the checkout: expected  but was ?? leaked");
    }

    @Test
    void reportsWhatPoreloSaysWhenTheStartIsRefused() throws Exception {
        given("start-refused");

        assertStop(run(), "start-task", Phase.ACTION, "porelo: refused for a reason");
    }

    @Test
    void refusesAnAccountThatIsNotReady() throws Exception {
        given("vault-shut");
        assertStop(run(), "environment-is-ready", Phase.OUTCOME, "the vault is open: does not hold");
        assertThat(workstation.checkout("greeting")).doesNotExist();
    }

    @Test
    void refusesLeftoversOfAnEarlierRun() throws Exception {
        assertThat(run().stop()).isEmpty();

        assertStop(run(), "environment-is-ready", Phase.OUTCOME, "tasks of this account: expected [] but was [Task[");
    }

    @Test
    void resumesWithoutStartingASecondTask() throws Exception {
        given("no-push");
        final RunResult stopped = run();

        Files.delete(fake.resolve("no-push"));
        final PoreloProject project = new PoreloProject(workstation);
        final Journey journey = new JourneyReader(project.modules(), project.bindings()).read(JOURNEY);
        // The agent hands in its work late.
        new ProcessBuilder("git", "-C", fake.resolve("workspace").toString(), "push", "--quiet", "porelo",
                "HEAD:refs/porelo/incoming/work").start().waitFor();
        final RunResult result = runner(project).resume(journey, stopped.files());

        assertThat(result.stop()).isEmpty();
        assertThat(result.resumed()).isTrue();
        assertThat(Files.readAllLines(fake.resolve("starts"))).hasSize(1);
    }

    @Test
    void viewerSeesTheCommandsOfThePersonAndTheirAnswers() throws Exception {
        final Path screen = fake.resolve("screen");
        final PoreloProject project = new PoreloProject(workstation);
        final RunResult result;
        try (PrintStream out = new PrintStream(new FileOutputStream(screen.toFile(), true), true,
                StandardCharsets.UTF_8)) {
            final Presentation presentation = project.presentation(new VisibleTerminal(out,
                    Redirect.appendTo(screen.toFile()), workstation.home(), VisibleTerminal.Pace.NONE));
            final Journey journey = new JourneyReader(project.modules(), presentation.bindings()).read(JOURNEY);
            result = new Runner(presentation.bindings(), fake.resolve("runs"), presentation.scenes())
                    .run(journey).get(0);
        }

        assertThat(result.stop()).isEmpty();
        assertThat(Files.readString(screen)).containsSubsequence(
                "cd ~/greeting\n", "git ls-files\n", "src/main/java/com/example/Greeting.java\n",
                "task start work --agent claude --model claude-haiku-5-5 --clearance deny --prompt 'Let Greeting",
                "gate pending\n", "default greeting work\n",
                "git status\n", "working tree clean");
    }

    @Test
    void cleanupLeavesNothingBehind() throws Exception {
        final RunResult result = run();

        runner(new PoreloProject(workstation)).clean(result.files());

        assertThat(fake.resolve("task")).doesNotExist();
        assertThat(workstation.mirror("greeting")).doesNotExist();
        assertThat(workstation.checkout("greeting")).doesNotExist();
        assertThat(workstation.origin("greeting")).doesNotExist();
    }

    private Runner runner(PoreloProject project) {
        return new Runner(project.bindings(), fake.resolve("runs"), RunListener.NONE);
    }

    private RunResult run() throws Exception {
        final PoreloProject project = new PoreloProject(workstation);
        final Journey journey = new JourneyReader(project.modules(), project.bindings()).read(JOURNEY);
        return runner(project).run(journey).get(0);
    }

    private void given(String situation) throws IOException {
        Files.createFile(fake.resolve(situation));
    }

    private String install(String program) throws IOException {
        final Path file = Files.createDirectories(fake.resolve("bin")).resolve(program);
        try (InputStream in = getClass().getResourceAsStream("/fake/" + program)) {
            Files.write(file, in.readAllBytes());
        }
        assertThat(file.toFile().setExecutable(true)).isTrue();
        return file.toString();
    }

    private static void assertStop(RunResult result, String module, Phase phase, String reason) {
        final RunResult.Stop stop = result.stop().orElseThrow();
        assertThat(stop.call().moduleId()).isEqualTo(module);
        assertThat(stop.phase()).isEqualTo(phase);
        assertThat(stop.reason()).contains(reason);
    }
}
