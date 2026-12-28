package org.fuin.porelo.journeys;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.fuin.provewalk.core.Journey;
import org.fuin.provewalk.core.JourneyReader;
import org.fuin.provewalk.core.Phase;
import org.fuin.provewalk.core.RunListener;
import org.fuin.provewalk.core.RunResult;
import org.fuin.provewalk.core.Runner;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Plays the real journey with a stand-in for the window and a small script in place of the server. */
class SetUpServerJourneyTest {

    private static final Path JOURNEY = Path.of("../journeys/set-up-server.feature");

    /** From the range that is reserved for documentation. */
    private static final String ADDRESS = "192.0.2.17";

    @TempDir
    private Path fake;

    private Path server;

    private Workstation workstation;

    private StandInSetupWindow window;

    private String ssh;

    @BeforeEach
    void rentServer() throws Exception {
        workstation = new Workstation(Files.createDirectory(fake.resolve("home")), fake.resolve("data"),
                fake.resolve("porelo.list"), WorkWithAgentJourneyTest.install(fake, "porelo"),
                WorkWithAgentJourneyTest.install(fake, "podman"));
        ssh = WorkWithAgentJourneyTest.install(fake, "ssh");
        server = Files.createDirectory(fake.resolve("server"));
        Files.writeString(server.resolve("address"), ADDRESS + "\n");
        Files.writeString(server.resolve("system"), "ubuntu 26.04\n");
        Files.writeString(server.resolve("key"), "SHA256:itsOwnKey\n");
        Files.writeString(server.resolve("authorized_keys"), "ssh-ed25519 AAAAmine person@provider\n");
        write(workstation.serverAddress(), ADDRESS + "\n");
        write(workstation.windowSettings(), "{\"form\":2,\"hideAddresses\":true}");
        write(workstation.ssh().resolve("id_ed25519"), "the private part");
        write(workstation.ssh().resolve("id_ed25519.pub"), "ssh-ed25519 AAAAmine person@pc\n");
        window = new StandInSetupWindow(server, workstation);
    }

    @AfterEach
    void noWindowIsLeft() {
        assertThat(window.open).as("open windows after every run, also a stopped one").isZero();
    }

    @Test
    void anEmptyServerBecomesAMachineForWork() throws Exception {
        final RunResult result = run();

        assertThat(result.stop()).as("the server is ready").isEmpty();
        assertThat(result.passed()).as("every sentence of the journey").hasSize(13);
    }

    @Test
    void nothingThatIsSavedNamesTheAddressOrThePassphrase() throws Exception {
        final RunResult result = run();

        assertThat(window.typed).as("the same passphrase twice").hasSize(2).allMatch(text -> text.length() == 24);
        assertThat(window.typed.get(0)).as("the repetition").isEqualTo(window.typed.get(1));
        assertThat(saved()).as("the timeline and the checkpoint").contains("the address of the server")
                .doesNotContain(ADDRESS, window.typed.get(0));
        assertThat(result.stop()).as("the server is ready").isEmpty();
    }

    @Test
    void aStopDoesNotNameTheAddress() throws Exception {
        Files.createFile(server.resolve("off"));

        final RunResult result = run();

        WorkWithAgentJourneyTest.assertStop(result, "new-server", Phase.OUTCOME, "<the server>");
        assertThat(result.stop().orElseThrow().reason()).as("it is saved and shown").doesNotContain(ADDRESS);
        assertThat(saved()).as("what is saved").doesNotContain(ADDRESS);
    }

    @Test
    void doesNotBeginWithoutHiddenAddresses() throws Exception {
        write(workstation.windowSettings(), "{\"form\":2}");

        WorkWithAgentJourneyTest.assertStop(run(), "new-server", Phase.ENTRY, "Hide addresses");
        assertThat(fake.resolve("logins")).as("the server was not touched").doesNotExist();
    }

    @Test
    void saysWhatElseIsMissing() throws Exception {
        window.missing.add("xclip");
        Files.delete(workstation.serverAddress());

        final RunResult result = run();

        WorkWithAgentJourneyTest.assertStop(result, "new-server", Phase.ENTRY, "xclip");
        WorkWithAgentJourneyTest.assertStop(result, "new-server", Phase.ENTRY, "server-address");
    }

    @Test
    void refusesAServerThatHasBeenUsed() throws Exception {
        Files.writeString(server.resolve("packages"), "porelo\n");

        WorkWithAgentJourneyTest.assertStop(run(), "new-server", Phase.OUTCOME, "what Porelo has left on the server");
    }

    @Test
    void doesNotTakeAServerForNewWhosePackagesCannotBeRead() throws Exception {
        Files.createFile(server.resolve("packages-unreadable"));

        WorkWithAgentJourneyTest.assertStop(run(), "new-server", Phase.OUTCOME, "could not answer root. Exit code 3");
    }

    @Test
    void noticesThatTheServerHasTheKeyOfSomebodyElse() throws Exception {
        Files.writeString(server.resolve("authorized_keys"), "ssh-ed25519 AAAAother other@provider\n");

        WorkWithAgentJourneyTest.assertStop(run(), "key-is-on-server", Phase.OUTCOME, "root on the server takes the key");
    }

    @Test
    void doesNotBeginWithoutAPairOfKeys() throws Exception {
        Files.delete(workstation.ssh().resolve("id_ed25519"));

        WorkWithAgentJourneyTest.assertStop(run(), "key-is-on-server", Phase.ENTRY, "the private key id_ed25519");
    }

    @Test
    void noticesThatReadingTheSetupAlreadyRunsIt() throws Exception {
        window.faults.add(StandInSetupWindow.Fault.SHOWING_INSTALLS);

        WorkWithAgentJourneyTest.assertStop(run(), "read-server-setup", Phase.OUTCOME, "what Porelo has left on the server");
    }

    @Test
    void doesNotTrustAnotherKey() throws Exception {
        window.faults.add(StandInSetupWindow.Fault.OTHER_KEY);

        WorkWithAgentJourneyTest.assertStop(run(), "enter-address", Phase.ACTION, "another key");
    }

    @Test
    void saysThatTheInstallationFailed() throws Exception {
        window.faults.add(StandInSetupWindow.Fault.INSTALL_FAILS);

        WorkWithAgentJourneyTest.assertStop(run(), "install-on-server", Phase.ACTION, "Run it as root");
    }

    @Test
    void noticesThatAPackageIsMissing() throws Exception {
        window.faults.add(StandInSetupWindow.Fault.ONE_PACKAGE_LESS);

        WorkWithAgentJourneyTest.assertStop(run(), "install-on-server", Phase.OUTCOME, "packages on the server");
    }

    @Test
    void typesNoPassphraseThatNobodyAsksFor() throws Exception {
        window.faults.add(StandInSetupWindow.Fault.NO_QUESTION);

        WorkWithAgentJourneyTest.assertStop(run(), "create-server-vault", Phase.ACTION, "did not ask for a passphrase");
        assertThat(window.typed).as("the terminal would show it").isEmpty();
    }

    @Test
    void typesNoPassphraseThatTheTerminalWouldShow() throws Exception {
        window.faults.add(StandInSetupWindow.Fault.TERMINAL_ECHOES);

        WorkWithAgentJourneyTest.assertStop(run(), "create-server-vault", Phase.ACTION, "did not ask for a passphrase");
        assertThat(window.typed).as("what was typed").isEmpty();
    }

    @Test
    void noticesThatTheWindowDidNotConnect() throws Exception {
        window.faults.add(StandInSetupWindow.Fault.NOT_CONNECTED);

        WorkWithAgentJourneyTest.assertStop(run(), "connect-to-server", Phase.OUTCOME, "user in the settings of SSH");
    }

    @Test
    void noticesThatTheUserForTheWorkMayStillUseAPassword() throws Exception {
        window.faults.add(StandInSetupWindow.Fault.WORKER_PASSWORD_STAYS);

        WorkWithAgentJourneyTest.assertStop(run(), "lock-server", Phase.OUTCOME, "answer to somebody without a key");
    }

    @Test
    void doesNotTakeOverAHostThatSshAlreadyHas() throws Exception {
        write(workstation.ssh().resolve("config"), "  host porelo-my-server\n    HostName 192.0.2.99\n");

        WorkWithAgentJourneyTest.assertStop(run(), "add-machine", Phase.ENTRY, "SSH does not know the machine");
    }

    @Test
    void noticesThatAPasswordStillOpensTheServer() throws Exception {
        window.faults.add(StandInSetupWindow.Fault.PASSWORDS_STAY);

        WorkWithAgentJourneyTest.assertStop(run(), "lock-server", Phase.OUTCOME, "publickey,password");
    }

    @Test
    void doesNotBelieveTheWindowThatNothingIsMissing() throws Exception {
        window.faults.add(StandInSetupWindow.Fault.INCOMPLETE);

        WorkWithAgentJourneyTest.assertStop(run(), "server-is-ready", Phase.OUTCOME, "podman");
    }

    @Test
    void cleanupForgetsTheServerButNoOther() throws Exception {
        final RunResult result = run();
        write(workstation.windowSettings(), "{\"form\":2,\"machines\":[{\"name\":\"this machine\"},{\"name\":\"my-server\"}]}");
        final Path key = workstation.ssh().resolve("porelo-person-1.pub");
        write(key, "ssh-ed25519 AAAA");
        write(workstation.ssh().resolve("config"), "Host other\n    HostName 192.0.2.99\nHost porelo-my-server\n    HostName "
                + ADDRESS + "\n    IdentityFile " + key + "\n  host indented\n    Port 23\n");
        write(workstation.ssh().resolve("known_hosts.old"), "the person's own backup");
        final Path known = workstation.ssh().resolve("known_hosts");
        write(known, ADDRESS + " ssh-ed25519 AAAA\n192.0.2.99 ssh-ed25519 BBBB\n");

        clean(result);

        assertThat(workstation.windowSettings()).as("the list of the window").content().contains("this machine", "\"form\":2")
                .doesNotContain("my-server");
        assertThat(workstation.ssh().resolve("config")).as("the settings of SSH").content()
                .isEqualTo("Host other\n    HostName 192.0.2.99\n  host indented\n    Port 23\n");
        assertThat(workstation.ssh().resolve("known_hosts.old")).as("the backup").content().isEqualTo("the person's own backup");
        assertThat(known).as("the known servers").content().contains("192.0.2.99").doesNotContain(ADDRESS);
        assertThat(key).as("the public key for the server").doesNotExist();
        assertThat(workstation.serverKeys()).as("what the reader has seen").doesNotExist();
        assertThat(workstation.serverAddress()).as("the person has made this file").exists();
    }

    @Test
    void cleanupCanBeDoneAgainAfterItStopped() throws Exception {
        final RunResult result = run();
        final Path config = workstation.ssh().resolve("config");
        write(config, "Host porelo-my-server\n    HostName " + ADDRESS + "\n");
        final Path known = workstation.ssh().resolve("known_hosts");
        write(known, "not a line of this file\n");

        assertThatThrownBy(() -> clean(result)).as("ssh-keygen refuses the file").hasStackTraceContaining("ssh-keygen");
        assertThat(config).as("it still says which address is to be forgotten").content().contains(ADDRESS);

        write(known, ADDRESS + " ssh-ed25519 AAAA\n");
        clean(result);

        assertThat(known).as("the known servers").content().doesNotContain(ADDRESS);
        assertThat(config).as("the settings of SSH").content().doesNotContain(ADDRESS);
    }

    @Test
    void cleanupKeepsWhatThePersonEnteredForAnotherMachine() throws Exception {
        final RunResult result = run();
        write(workstation.windowSettings(), "{\"setupDraft\":{\"name\":\"another\"}}");

        clean(result);

        assertThat(workstation.windowSettings()).as("the draft").content().contains("another");
    }

    @Test
    void cleanupKeepsAPublicKeyThatAnotherServerUses() throws Exception {
        final RunResult result = run();
        final Path key = workstation.ssh().resolve("porelo-person-1.pub");
        write(key, "ssh-ed25519 AAAA");
        write(workstation.ssh().resolve("config"), "Host porelo-my-server\n    IdentityFile " + key
                + "\nHost porelo-other\n    IdentityFile " + key + "\n");

        clean(result);

        assertThat(key).as("the key of the other server").exists();
    }

    private static void write(Path file, String text) throws IOException {
        Workstation.createDirectoryOf(file);
        Files.writeString(file, text);
    }

    /** Everything the run has written about itself. */
    private String saved() throws IOException {
        final StringBuilder saved = new StringBuilder();
        final List<Path> files;
        try (Stream<Path> all = Files.walk(fake.resolve("runs"))) {
            files = all.filter(Files::isRegularFile).toList();
        }
        for (final Path file : files) {
            saved.append(Files.readString(file, StandardCharsets.UTF_8));
        }
        return saved.toString();
    }

    private PoreloProject project() {
        return new PoreloProject(workstation, window, ssh);
    }

    private void clean(RunResult result) throws Exception {
        new Runner(project().bindings(), fake.resolve("runs"), RunListener.NONE).clean(result.files());
    }

    private RunResult run() throws Exception {
        final Journey journey = new JourneyReader(project().modules(), project().bindings()).read(JOURNEY);
        return new Runner(project().bindings(), fake.resolve("runs"), RunListener.NONE).run(journey).get(0);
    }
}
