package org.fuin.porelo.journeys;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import org.fuin.provewalk.surface.cli.Command;
import org.fuin.provewalk.surface.cli.CommandLine;
import org.fuin.provewalk.surface.cli.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Whose waits end a start, with a small script in place of the journal. */
@Timeout(60)
class StepLogWaitsTest {

    private static final String CONTAINER = "porelo-default_console";

    private static final Duration GRACE = Duration.ofSeconds(1);

    /** Long enough for several looks at the log after the grace. */
    private static final Duration LIMIT = Duration.ofSeconds(4);

    @TempDir
    private Path fake;

    private Workstation workstation;

    private Session session;

    @BeforeEach
    void openTerminal() throws Exception {
        workstation = workstation(WorkWithAgentJourneyTest.install(fake, "journalctl"));
        session = CommandLine.unrecorded().open(Command.of("sleep", "60").within(LIMIT));
    }

    @AfterEach
    void closeTerminal() throws Exception {
        session.close();
    }

    /** Porelo's daemon and its helpers write these, and no process of the journey. */
    @ParameterizedTest
    @ValueSource(strings = {"wait-clearance", "wait-certificate"})
    void endsTheStartForAWaitOfItsTask(String wait) throws Exception {
        write(1, CONTAINER, wait + " start");

        assertThatThrownBy(() -> waits().during(session, () -> session.await("never")))
                .as("the line is named").hasMessageContaining("task=" + CONTAINER + " " + wait + " start");
        assertThat(session.isOpen()).as("the terminal is open").isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"wait-clearance", "wait-certificate"})
    void leavesAWaitOfAnotherTaskAlone(String wait) throws Exception {
        write(1, "porelo-default_background", wait + " start");

        assertWaitsToItsLimit();
    }

    /** Its task is not known yet, as for the own start. */
    @Test
    void leavesAQuestionOfAnotherProcessAlone() throws Exception {
        write(1, "-", "wait-question start");

        assertWaitsToItsLimit();
    }

    @Test
    void leavesAnAnsweredQuestionAlone() throws Exception {
        final long own = ProcessHandle.current().pid();
        write(own, "-", "wait-question start");
        write(own, "-", "wait-question end result=ok ms=18880");

        assertWaitsToItsLimit();
    }

    /** What it reads then is older than the end of the wait. */
    @Test
    void leavesTheTerminalOpenWhenTheWaitIsOverBeforeTheLogIsRead() throws Exception {
        write(1, CONTAINER, "wait-clearance start");
        Files.createFile(fake.resolve("slow-journal"));

        new StepLogWaits(workstation, CONTAINER, Instant.now(), Duration.ZERO, new SimulatedModel(workstation, false)).during(session, () -> Thread.sleep(300));

        assertThat(session.isOpen()).as("the terminal is open").isTrue();
    }

    @Test
    void saysThatTheStepLogCouldNotBeRead() throws Exception {
        Files.createFile(fake.resolve("no-journal"));

        assertThatThrownBy(() -> waits().during(session, () -> session.await("never")))
                .as("both reasons").hasMessageContaining("is still running and did not wait for an answer to \"never\"")
                .hasMessageContaining("step log could not be read")
                .hasMessageContaining("No journal files were opened due to insufficient permissions.");
    }

    @Test
    void saysThatThereIsNoJournalctl() {
        workstation = workstation(fake.resolve("missing").toString());

        assertThatThrownBy(() -> waits().during(session, () -> session.await("never")))
                .as("the missing program").hasMessageContaining("step log could not be read")
                .hasMessageContaining(workstation.journalctl());
    }

    private void assertWaitsToItsLimit() {
        assertThatThrownBy(() -> waits().during(session, () -> session.await("never")))
                .as("only the limit ends the wait").hasMessageContaining("is still running and did not wait")
                .hasMessageNotContaining("step log");
    }

    private StepLogWaits waits() {
        return new StepLogWaits(workstation, CONTAINER, Instant.now(), GRACE, new SimulatedModel(workstation, false));
    }

    private Workstation workstation(String journalctl) {
        return new Workstation(fake, fake, fake, "no-porelo-needed", "no-podman-needed", journalctl,
                fake.resolve("packaged"), fake.resolve("runtime"));
    }

    private void write(long pid, String task, String rest) throws Exception {
        Files.writeString(fake.resolve("steps"), "2026-01-02T03:04:05.060Z porelo[" + pid + "] step=5 task=" + task + " "
                + rest + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }
}
