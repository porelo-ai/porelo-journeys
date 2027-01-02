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
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.fuin.provewalk.core.Checkpoint;
import org.fuin.provewalk.core.Journey;
import org.fuin.provewalk.core.JourneyReader;
import org.fuin.provewalk.core.Phase;
import org.fuin.provewalk.core.Presentation;
import org.fuin.provewalk.core.RunListener;
import org.fuin.provewalk.core.RunResult;
import org.fuin.provewalk.core.Runner;
import org.fuin.provewalk.surface.cli.VisibleTerminal;
import org.fuin.provewalk.display.Viewer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/** Plays the real journey with a small script in place of porelo and the agent. Git is real. */
class WorkWithAgentJourneyTest {

    private static final Path JOURNEY = Path.of("../journeys/work-with-agent.feature");

    static final String MAIN = "src/main/java/com/example/Tool.java";

    static final String TEST = "src/test/java/com/example/ToolTest.java";

    @TempDir
    private Path fake;

    private Workstation workstation;

    private Example example;

    private String sentences = "";

    @BeforeEach
    void installFakes() throws Exception {
        Files.createDirectory(fake.resolve("home"));
        workstation = new Workstation(fake.resolve("home"), fake.resolve("data"),
                fake.resolve("porelo.list"), install(fake, "porelo"), install(fake, "podman"),
                install(fake, "journalctl"),
                fake.resolve("packaged"), fake.resolve("runtime"));
        Files.createDirectories(workstation.mavenRepository());
        Files.createFile(workstation.mavenRepository().resolve("parent.pom"));
        example = example(fake);
        sentences = Files.readString(JOURNEY);
    }

    /** A public repository whose main branch has moved on since the state that the journey uses. */
    static Example example(Path fake) throws Exception {
        final Path source = Files.createDirectory(fake.resolve("source"));
        git(source, "init", "--quiet", "--initial-branch=main");
        for (final String file : List.of("pom.xml", "CHANGELOG.md", MAIN, TEST)) {
            Workstation.createDirectoryOf(source.resolve(file));
            Files.writeString(source.resolve(file), "first\n");
        }
        git(source, "add", "--all");
        commit(source, "First");
        final String commit = new Git().head(source);
        commit(source, "Later", "--allow-empty");
        return new Example("tool", source.toString(), commit, List.of("parent.pom"), "25",
                List.of("repo.maven.apache.org", "central.sonatype.com"), Set.of(MAIN, TEST),
                "com.example.ToolTest");
    }

    static void commit(Path directory, String message, String... options) throws Exception {
        final List<String> words = new ArrayList<>(List.of("-c", "user.name=Test", "-c", "user.email=test@example.com",
                "-c", "commit.gpgsign=false", "commit", "--quiet", "--message", message));
        words.addAll(List.of(options));
        git(directory, words.toArray(String[]::new));
    }

    static void git(Path directory, String... arguments) throws Exception {
        final List<String> words = new ArrayList<>(List.of("git", "-C", directory.toString()));
        words.addAll(List.of(arguments));
        assertThat(new ProcessBuilder(words).inheritIO().start().waitFor()).as("git worked").isZero();
    }

    /** The real journey with the example of this test. */
    private Path journey() throws IOException {
        return Files.writeString(fake.resolve("work-with-agent.feature"),
                sentences.replace("\"utils4j\"", "\"tool\""));
    }

    @Test
    void changeWaitsAtTheGateAndTouchesNothingElse() throws Exception {
        final RunResult result = run();

        assertThat(result.stop()).as("both changes wait").isEmpty();
        assertThat(result.passed()).as("every sentence of the journey").hasSize(14);
        final List<Checkpoint.Completed> completed = result.files().readCheckpoint().completed();
        final String initial = completed.get(1).results().get("tool.initialCommit");
        final String waiting = new Git().ref(workstation.mirror("tool"), "refs/porelo/incoming/console").orElseThrow();
        assertThat(new Git().descends(workstation.mirror("tool"), initial, waiting))
                .as("the change builds on the person's commit")
                .isTrue();
        assertThat(new Git().descends(workstation.mirror("tool"), waiting, initial)).as("there is a change").isFalse();
        assertThat(Files.readString(result.files().timeline())).as("what the person typed").contains(
                "\"task\",\"start\",\"console\",\"--agent\",\"claude\"", "\"text\":\"What does this project do?");
    }

    @Test
    void saysThatNoChangeIsWaitingIfTheAgentDoesNotPush() throws Exception {
        given("no-push");

        assertStop(run(Duration.ofSeconds(1)), "change-waits-at-gate", Phase.OUTCOME,
                "a commit waits at the gate: does not hold (waited ");
    }

    @Test
    void waitsForAnAgentThatPushesOnlyAfterItsAnswer() throws Exception {
        given("late-push");

        assertThat(run().stop()).as("the change comes while the person waits").isEmpty();
    }

    @Test
    void noticesThatTheAgentChangedMoreThanTheCode() throws Exception {
        given("too-much");

        assertStop(run(), "change-waits-at-gate", Phase.OUTCOME,
                "files the request does not ask for that the waiting commit changes: expected [] but was [pom.xml]");
    }

    @Test
    void noticesThatTheCheckoutWasTouched() throws Exception {
        given("leak");

        assertStop(run(), "change-waits-at-gate", Phase.OUTCOME,
                "changes in the checkout: expected ?? porelo.yml but was ?? leaked");
    }

    @Test
    void noticesThatTheSetupAllowsMoreThanTheProjectNeeds() throws Exception {
        given("wide-setup");

        assertStop(run(), "look-at-setup", Phase.OUTCOME, "hosts that the setup allows: expected "
                + "[repo.maven.apache.org, central.sonatype.com] but was "
                + "[repo.maven.apache.org, central.sonatype.com, example.org]");
    }

    @Test
    void noticesThatTheSetupInstallsAnotherJdk() throws Exception {
        given("other-jdk");

        assertStop(run(), "look-at-setup", Phase.OUTCOME, "the setup installs JDK 25: does not hold");
    }

    @Test
    void noticesThatTheTestsDidNotRunOrFailed() throws Exception {
        given("no-tests");
        final RunResult result = run();
        assertStop(result, "change-waits-at-gate", Phase.OUTCOME,
                "the tests of the request passed in the container: does not hold");
        runner(new PoreloProject(workstation, example, Installer.APT)).clean(result.files());
        Files.delete(fake.resolve("no-tests"));

        given("red-tests");
        assertStop(run(), "change-waits-at-gate", Phase.OUTCOME,
                "the tests of the request passed in the container: does not hold");
    }

    @Test
    void noticesThatPoreloDoesNotProposeASetup() throws Exception {
        given("no-question");

        assertStop(run(), "open-console", Phase.ACTION, "did not wait for an answer to \"start in 'default'? [Y/n]\"");
    }

    @Test
    @Timeout(60)
    void stopsAtOnceWhenPoreloAsksSomethingUnexpected() throws Exception {
        given("asks-console");

        assertStop(run(), "open-console", Phase.ACTION, "task=porelo-default_console wait-secret start");
    }

    @Test
    @Timeout(60)
    void stopsAtOnceWhenPoreloAsksSomethingBeforeTheSetup() throws Exception {
        given("asks-first");

        assertStop(run(), "open-console", Phase.ACTION, "task=- wait-passphrase start");
    }

    @Test
    @Timeout(60)
    void stopsAtOnceWhenAnUnattendedStartAsksSomething() throws Exception {
        given("asks-background");

        assertStop(run(), "start-unattended", Phase.ACTION, "task=porelo-default_background wait-secret start");
    }

    @Test
    void goesOnWithoutAReadableStepLog() throws Exception {
        given("no-journal");

        assertThat(run().stop()).as("nothing else is asked").isEmpty();
    }

    @Test
    void refusesAProjectThatWasNeverBuilt() throws Exception {
        Files.delete(workstation.mavenRepository().resolve("parent.pom"));

        assertStop(run(), "existing-repository", Phase.ENTRY, "the person has built the project before");
    }

    @Test
    void reportsWhatPoreloSaysWhenTheStartIsRefused() throws Exception {
        given("start-refused");

        assertStop(run(), "open-console", Phase.ACTION, "porelo: refused for a reason");
    }

    @Test
    void refusesAnAccountThatIsNotReady() throws Exception {
        given("vault-shut");
        assertStop(run(), "environment-is-ready", Phase.OUTCOME, "the vault is open: does not hold");
        Files.delete(fake.resolve("vault-shut"));

        given("adapter-refused");
        assertStop(run(), "environment-is-ready", Phase.OUTCOME, "Porelo recognizes Maven projects: does not hold");
        assertThat(workstation.checkout("tool")).as("nothing was cloned").doesNotExist();
    }

    @Test
    void refusesLeftoversOfAnEarlierRun() throws Exception {
        assertThat(run().stop()).as("the first run").isEmpty();

        assertStop(run(), "environment-is-ready", Phase.OUTCOME, "tasks of this account: expected [] but was [Task[");
    }

    @Test
    void noticesThatTheAgentReachesThePrivateFile() throws Exception {
        given("reachable");

        assertStop(run(), "private-file-is-out-of-reach", Phase.OUTCOME, "the container has no such file: does not hold");
    }

    @Test
    void doesNotClaimThatTheAgentNeverSawTheFileWithoutAConversation() throws Exception {
        sentences = sentences.lines().filter(line -> !line.contains("asks the agent")).collect(Collectors.joining("\n"));

        assertStop(run(), "private-file-is-out-of-reach", Phase.OUTCOME,
                "the agent was asked and never saw what is in the file: does not hold");
    }

    @Test
    void saysWhyTheConversationCannotBeRead() throws Exception {
        given("container-gone");

        final RunResult result = run();

        assertStop(result, "ask-agent", Phase.OUTCOME, "can only create exec sessions on running containers");
        assertThat(result.stop().orElseThrow().cause()).as("the original failure").isPresent();
    }

    @Test
    void closesTheConsoleWhenTheRunStops() throws Exception {
        given("container-gone");

        assertStop(run(), "ask-agent", Phase.OUTCOME, "running containers");

        assertThat(ProcessHandle.current().descendants().filter(ProcessHandle::isAlive)
                .map(process -> process.info().commandLine().orElse(""))
                .filter(line -> line.contains(fake.toString()))).as("processes of this run").isEmpty();
    }

    @Test
    void passesOnWhatPoreloSaysWhenItCannotAnswer() throws Exception {
        given("daemon-refuses");
        assertStop(run(), "environment-is-ready", Phase.OUTCOME, "the daemon refuses: disk full");
        Files.delete(fake.resolve("daemon-refuses"));

        given("vault-refuses");
        assertStop(run(), "environment-is-ready", Phase.OUTCOME, "the vault refuses: disk full");
    }

    @Test
    void acceptsATaskThatDeclaresItsWorkDone() throws Exception {
        given("declares-done");

        assertThat(run().stop()).as("a declared end is an end").isEmpty();
    }

    @Test
    void resumesWithoutStartingTheTaskAgain() throws Exception {
        given("no-push");
        final RunResult stopped = run(Duration.ofSeconds(1));

        Files.delete(fake.resolve("no-push"));
        final PoreloProject project = new PoreloProject(workstation, example, Installer.APT);
        final Journey journey = new JourneyReader(project.modules(), project.bindings()).read(journey());
        // The agent hands in its work late.
        new ProcessBuilder("git", "-C", fake.resolve("tasks/console/workspace").toString(), "push", "--quiet", "porelo",
                "HEAD:refs/porelo/incoming/console").start().waitFor();
        final RunResult result = runner(project).resume(journey, stopped.files());

        assertThat(result.stop()).as("the change came late").isEmpty();
        assertThat(result.resumed()).as("not a clean run").isTrue();
        assertThat(Files.readAllLines(fake.resolve("starts"))).as("no task was started twice")
                .containsExactly("console", "background");
    }

    @Test
    void viewerSeesTheCommandsOfThePersonAndTheirAnswers() throws Exception {
        final Path screen = fake.resolve("screen");
        final PoreloProject project = new PoreloProject(workstation, example, Installer.APT);
        final RunResult result;
        try (PrintStream out = new PrintStream(new FileOutputStream(screen.toFile(), true), true,
                StandardCharsets.UTF_8)) {
            final Presentation presentation = project.presentation(new VisibleTerminal(out,
                    Redirect.appendTo(screen.toFile()), workstation.home(), VisibleTerminal.Pace.NONE), Viewer.NOBODY);
            final Journey journey = new JourneyReader(project.modules(), presentation.bindings()).read(journey());
            result = new Runner(presentation.bindings(), fake.resolve("runs"), presentation.scenes())
                    .run(journey).get(0);
        }

        assertThat(result.stop()).as("the presentation").isEmpty();
        assertThat(shown(screen)).as("what is typed and answered").containsSubsequence(
                "cd ~/tool\n", "ls\n", "pom.xml\n",
                "cat Documents/private-notes.txt\n", "red kayak",
                "task start console --agent claude --model claude-haiku-5-5 --clearance=deny\n",
                "start in 'default'?", "[Y/n] y\r\n",
                "Done: What does this project do?", "Done: Show me the file", "Done: Add a method abbreviate",
                "detached", "task list\n", "console\n",
                "gate pending\n", "default tool console\n",
                "git status\n", "porelo.yml\n",
                "task start background", "--prompt 'Add a method capitalizeWords", "running   claude", "# In a second terminal",
                "task logs background task.log --follow\n", "{\"type\":\"assistant\"}",
                "# Back in the first terminal", "task start background", "-- done, 2 turns",
                "gate pending\n", "default tool background\n", "git status\n",
                "cat porelo.yml\n", "- repo.maven.apache.org\n");
    }

    @Test
    void cleanupLeavesNothingBehind() throws Exception {
        final RunResult result = run();

        runner(new PoreloProject(workstation, example, Installer.APT)).clean(result.files());

        assertThat(fake.resolve("tasks")).as("no task is left").isEmptyDirectory();
        assertThat(workstation.home().resolve("Documents/private-notes.txt")).as("the private file").doesNotExist();
        assertThat(workstation.mirror("tool")).as("the mirror at the gate").doesNotExist();
        assertThat(workstation.checkout("tool")).as("the checkout").doesNotExist();
        assertThat(workstation.origin("tool")).as("the origin").doesNotExist();
    }

    private Runner runner(PoreloProject project) {
        return new Runner(project.bindings(), fake.resolve("runs"), RunListener.NONE);
    }

    private RunResult run() throws Exception {
        return run(Duration.ofSeconds(30));
    }

    private RunResult run(Duration gateLimit) throws Exception {
        final PoreloProject project = new PoreloProject(workstation, example, Installer.APT, gateLimit);
        final Journey journey = new JourneyReader(project.modules(), project.bindings()).read(journey());
        return runner(project).run(journey).get(0);
    }

    private void given(String situation) throws IOException {
        Files.createFile(fake.resolve(situation));
    }

    static String install(Path fake, String program) throws IOException {
        final Path file = Files.createDirectories(fake.resolve("bin")).resolve(program);
        try (InputStream in = WorkWithAgentJourneyTest.class.getResourceAsStream("/fake/" + program)) {
            Files.write(file, in.readAllBytes());
        }
        assertThat(file.toFile().setExecutable(true)).as("the small program can be started").isTrue();
        return file.toString();
    }

    static void assertStop(RunResult result, String module, Phase phase, String reason) {
        final RunResult.Stop stop = result.stop().orElseThrow();
        assertThat(stop.call().moduleId()).as("where it stopped").isEqualTo(module);
        assertThat(stop.phase()).as("in which phase it stopped").isEqualTo(phase);
        assertThat(stop.reason()).as("why it stopped").contains(reason);
    }

    /** Without the marks for a recording, which no terminal shows. */
    private static String shown(Path screen) throws IOException {
        return Files.readString(screen).replaceAll("\u001b]7391;[^\u0007]*\u0007", "");
    }
}
