package org.fuin.porelo.journeys;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.fuin.provewalk.core.Journey;
import org.fuin.provewalk.core.JourneyReader;
import org.fuin.provewalk.core.Phase;
import org.fuin.provewalk.core.RunListener;
import org.fuin.provewalk.core.RunRefusedException;
import org.fuin.provewalk.core.RunResult;
import org.fuin.provewalk.core.Runner;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/** Plays the real journey with the real program of the simulated model. Small scripts take the place of Porelo and the agent. */
@Timeout(180)
class SimulatedModelJourneyTest {

    private static final Path JOURNEY = Path.of("../journeys/work-with-agent.feature");

    private static final String PACKAGED = "name: anthropic\nupstream: https://api.anthropic.com\nheader: x-api-key\n";

    private static final String OWNER = "this test";

    @TempDir
    private Path fake;

    private Workstation workstation;

    private Example example;

    @BeforeEach
    void installFakes() throws Exception {
        Files.createDirectory(fake.resolve("home"));
        workstation = new Workstation(fake.resolve("home"), fake.resolve("data"), fake.resolve("porelo.list"),
                WorkWithAgentJourneyTest.install(fake, "porelo"), WorkWithAgentJourneyTest.install(fake, "podman"),
                WorkWithAgentJourneyTest.install(fake, "journalctl"), fake.resolve("packaged"), fake.resolve("runtime"));
        Files.createDirectories(workstation.mavenRepository());
        Files.createFile(workstation.mavenRepository().resolve("parent.pom"));
        write(fake.resolve("packaged/providers/anthropic.yaml"), PACKAGED);
        example = WorkWithAgentJourneyTest.example(fake);
    }

    @AfterEach
    void endProgram() throws Exception {
        final Path owner = workstation.cache().resolve("simulated-model/owner");
        if (Files.exists(owner)) {
            new SimulatedModel(workstation, true).stop(Files.readString(owner));
        }
    }

    @Test
    void savesWhatTwoRunsAreComparedBy() throws Exception {
        final RunResult first = run(true);
        assertThat(first.stop()).as("the first run").isEmpty();
        final String outcomes = saved(first, Results.MODEL_OUTCOMES);
        runner(true).clean(first.files());

        final RunResult second = run(true);

        assertThat(second.stop()).as("the second run").isEmpty();
        assertThat(outcomes).as("what both tasks handed in")
                .matches("background: files [0-9a-f]{40}\nconsole: files [0-9a-f]{40}")
                .isEqualTo(saved(second, Results.MODEL_OUTCOMES));
        assertThat(saved(second, Results.MODEL_REQUESTS)).as("what the agents asked")
                .startsWith("background 1: read the class\n").endsWith("console 10: say that the file is known");
        assertThat(Files.readString(workstation.checkout("tool").resolve(".porelo.yml"))).as("the agent's switches")
                .contains("CLAUDE_CODE_DISABLE_NONESSENTIAL_TRAFFIC: \"1\"");
    }

    @Test
    void putsEverythingBackAfterAStop() throws Exception {
        final Path authority = workstation.home().resolve(".config/porelo/ca-certificates.pem");
        final Path provider = workstation.poreloData().resolve("providers/anthropic.yaml");
        write(authority, "an authority of the person\n");
        given("unknown-console");
        final RunResult stopped = run(true);
        assertThat(Files.readString(authority)).as("both authorities").startsWith("an authority of the person\n")
                .contains("BEGIN CERTIFICATE");
        assertThat(Files.readString(provider)).as("only another address").contains("upstream: https://127.0.0.1:")
                .contains("header: x-api-key");
        final ProcessHandle program = program();

        runner(true).clean(stopped.files());

        assertThat(Files.readString(authority)).as("as before").isEqualTo("an authority of the person\n");
        assertThat(provider).as("was not there before").doesNotExist();
        assertThat(fake.resolve("vault-key")).as("the invented key").doesNotExist();
        assertThat(program.isAlive()).as("the program").isFalse();
        assertThat(new SimulatedModel(workstation, true).isGone()).as("its files").isTrue();
    }

    @Test
    void endsAtOnceWhenTheAgentInTheConsoleGetsNoAnswer() throws Exception {
        given("unknown-console");

        WorkWithAgentJourneyTest.assertStop(run(true), "ask-agent", Phase.OUTCOME,
                "The simulated model has no answer for POST /v1/messages");
    }

    @Test
    void endsAtOnceWhenTheUnattendedAgentGetsNoAnswer() throws Exception {
        given("unknown-background");

        final RunResult result = run(true);

        assertThat(result.stop().orElseThrow().reason()).as("why it stopped")
                .contains("The simulated model has no answer for POST /v1/messages");
    }

    @Test
    void saysThatTheProgramHasEnded() throws Exception {
        final SimulatedModel model = new SimulatedModel(workstation, true);
        model.start(OWNER);
        assertThat(model.missing()).as("nothing is missing yet").isEmpty();

        final ProcessHandle program = program();
        program.destroy();
        program.onExit().get(10, TimeUnit.SECONDS);

        assertThatThrownBy(model::requireAnswers).hasMessageContaining("The simulated model has ended");
        assertThat(model.answers()).as("nobody answers").isFalse();
    }

    @Test
    void endsAtOnceWhenTheLastRequestGetsNoAnswer() throws Exception {
        given("unknown-notice");

        WorkWithAgentJourneyTest.assertStop(run(true), "change-waits-at-gate", Phase.OUTCOME,
                "The simulated model has no answer for POST /v1/messages");
    }

    @Test
    @Timeout(60)
    void endsAtOnceWhenTheResultsCannotBeRead() throws Exception {
        given("garbled-background");

        assertThat(run(true).stop().orElseThrow().reason()).as("why it stopped")
                .contains("The simulated model's results cannot be read");
        Files.delete(workstation.cache().resolve("simulated-model/results/missing.json"));
    }

    @Test
    void neverRemovesAKeyThatCameAfterItsOwn() throws Exception {
        final SimulatedModel model = new SimulatedModel(workstation, true);
        model.start(OWNER);
        final Path provider = workstation.poreloData().resolve("providers/anthropic.yaml");
        Files.delete(provider);
        write(provider.resolve("in-the-way"), "");
        assertThatThrownBy(() -> model.stop(OWNER)).as("a clean-up that stops halfway").isInstanceOf(IOException.class);
        write(fake.resolve("vault-key"), "a real one");
        Files.delete(provider.resolve("in-the-way"));

        model.stop(OWNER);

        assertThat(fake.resolve("vault-key")).as("the person's key").hasContent("a real one");
    }

    @Test
    void endsTheProgramOfARunThatIsGone() throws Exception {
        final SimulatedModel model = new SimulatedModel(workstation, true);
        model.start(OWNER);
        final ProcessHandle program = program();

        model.stop(OWNER);

        assertThat(program.isAlive()).as("the program").isFalse();
    }

    @Test
    void noticesThatTheAgentReachesItsMakerAtTheLastMoment() throws Exception {
        given("late-maker");

        WorkWithAgentJourneyTest.assertStop(run(true), "change-waits-at-gate", Phase.OUTCOME,
                "statsig.anthropic.com allowed");
    }

    @Test
    void noticesThatTheRequestsGoToARealProvider() throws Exception {
        given("real-upstream");

        WorkWithAgentJourneyTest.assertStop(run(true), "change-waits-at-gate", Phase.OUTCOME,
                "expected [] but was [model requests go to https://api.anthropic.com]");
    }

    @Test
    void noticesThatTheAgentReachesItsMaker() throws Exception {
        given("asks-maker");

        WorkWithAgentJourneyTest.assertStop(run(true), "change-waits-at-gate", Phase.OUTCOME,
                "statsig.anthropic.com allowed");
    }

    @Test
    void noticesAnAgentThatStopsTooEarly() throws Exception {
        given("stops-early");

        WorkWithAgentJourneyTest.assertStop(run(true), "change-waits-at-gate", Phase.OUTCOME,
                "that the agent has not asked for: expected [] but was [say that the file is known]");
    }

    @Test
    void noticesARequestThatTheModelNeverReceived() throws Exception {
        given("unseen-request");

        WorkWithAgentJourneyTest.assertStop(run(true), "change-waits-at-gate", Phase.OUTCOME,
                "the simulated model received exactly the requests that Porelo passed on: does not hold");
    }

    @Test
    void touchesNothingWhileTheVaultHoldsAKey() throws Exception {
        write(fake.resolve("vault-key"), "a real one");

        WorkWithAgentJourneyTest.assertStop(run(true), "environment-is-ready", Phase.ENTRY,
                "expected [] but was [anthropic-api-key]");

        assertThat(Files.readString(fake.resolve("vault-key"))).as("the person's key").isEqualTo("a real one");
        assertThat(workstation.poreloData().resolve("providers")).as("the provider").doesNotExist();
        Files.delete(fake.resolve("vault-key"));
    }

    @Test
    void neverTakesTheModelOfAnotherRunForItsOwn() throws Exception {
        given("unknown-console");
        final RunResult first = run(true);

        final RunResult second = run(true);

        WorkWithAgentJourneyTest.assertStop(second, "environment-is-ready", Phase.ENTRY,
                "no simulated model of an earlier run is left");
        runner(true).clean(second.files());
        assertThat(program().isAlive()).as("the first run's program goes on").isTrue();
        runner(true).clean(first.files());
    }

    @Test
    void neverGoesOnWithARealModel() throws Exception {
        given("unknown-console");
        final RunResult stopped = run(true);

        assertThatThrownBy(() -> runner(false).resume(journey(false), stopped.files()))
                .isInstanceOf(RunRefusedException.class).hasMessageContaining("no simulated model is in use: does not hold");
    }

    @Test
    void isChosenOnlyPlainlyAndAlone() {
        assertThat(SimulatedModel.chosen(Map.of())).as("by default").isFalse();
        assertThat(SimulatedModel.chosen(Map.of(SimulatedModel.VARIABLE, "yes"))).as("chosen").isTrue();
        assertThatThrownBy(() -> SimulatedModel.chosen(Map.of(SimulatedModel.VARIABLE, "true")))
                .hasMessageContaining("must be \"yes\"");
        assertThatThrownBy(() -> SimulatedModel.chosen(
                Map.of(SimulatedModel.VARIABLE, "yes", AgentModel.MODEL_VARIABLE, "another")))
                .hasMessageContaining("chooses a real model");
    }

    @Test
    void repeatedCleanUpLeavesTheNextRunAlone() throws Exception {
        final SimulatedModel model = new SimulatedModel(workstation, true);
        model.start("an earlier run");
        model.stop("an earlier run");
        model.start(OWNER);

        model.stop("an earlier run");

        assertThat(model.answers()).as("the next run's program").isTrue();
        assertThat(fake.resolve("vault-key")).as("the next run's key").exists();
    }

    private RunResult run(boolean simulated) throws Exception {
        return runner(simulated).run(journey(simulated)).get(0);
    }

    private Runner runner(boolean simulated) {
        return new Runner(project(simulated).bindings(), fake.resolve("runs"), RunListener.NONE);
    }

    private Journey journey(boolean simulated) throws Exception {
        final PoreloProject project = project(simulated);
        return new JourneyReader(project.modules(), project.bindings()).read(Files.writeString(
                fake.resolve("work-with-agent.feature"), Files.readString(JOURNEY).replace("\"utils4j\"", "\"tool\"")));
    }

    private PoreloProject project(boolean simulated) {
        return new PoreloProject(workstation, example, Installer.APT, Duration.ofSeconds(30), simulated);
    }

    /** The program of the simulated model that runs now. */
    private ProcessHandle program() {
        return ProcessHandle.current().descendants()
                .filter(process -> process.info().command().orElse("").endsWith("/java"))
                .filter(process -> process.info().commandLine().orElse("").contains(fake.toString())).findFirst().orElseThrow();
    }

    private static String saved(RunResult result, String name) throws IOException {
        return result.files().readCheckpoint().completed().stream().map(each -> each.results().get(name))
                .filter(value -> value != null).findFirst().orElseThrow();
    }

    private void given(String situation) throws IOException {
        Files.createFile(fake.resolve(situation));
    }

    private static void write(Path file, String content) throws IOException {
        Workstation.createDirectoryOf(file);
        Files.writeString(file, content);
    }
}
