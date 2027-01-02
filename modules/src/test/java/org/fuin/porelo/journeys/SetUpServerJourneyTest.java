package org.fuin.porelo.journeys;

import static org.assertj.core.api.Assertions.assertThat;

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

    /** A key that ssh-keygen can read. */
    private static final String PUBLIC_KEY = "AAAAC3NzaC1lZDI1NTE5AAAAI" + "A".repeat(43);

    private static final String KEY = "SHA256:" + "k".repeat(43);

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
                WorkWithAgentJourneyTest.install(fake, "podman"), "no-journalctl-needed",
                fake.resolve("packaged"), fake.resolve("runtime"));
        ssh = WorkWithAgentJourneyTest.install(fake, "ssh");
        server = Files.createDirectory(fake.resolve("server"));
        Files.writeString(server.resolve("address"), ADDRESS + "\n");
        Files.writeString(server.resolve("system"), "ubuntu 26.04\n");
        Files.writeString(server.resolve("packages"), "bash\nopenssh-server\n");
        Files.writeString(server.resolve("key"), KEY + "\n");
        Files.writeString(server.resolve("authorized_keys"), "ssh-ed25519 AAAAmine person@provider\n");
        write(workstation.serverAddress(), ADDRESS + "\n");
        write(workstation.serverFingerprint(), KEY + "\n");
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
    void anEmptyServerBecomesAMachineForWorkAndIsGivenBack() throws Exception {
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

        WorkWithAgentJourneyTest.assertStop(result, "new-server", Phase.ACTION, "<the server>");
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
        Files.delete(workstation.serverFingerprint());

        final RunResult result = run();

        WorkWithAgentJourneyTest.assertStop(result, "new-server", Phase.ENTRY, "xclip");
        WorkWithAgentJourneyTest.assertStop(result, "new-server", Phase.ENTRY, "server-address");
        WorkWithAgentJourneyTest.assertStop(result, "new-server", Phase.ENTRY, "server-fingerprint");
    }

    @Test
    void refusesAServerThatHasBeenUsed() throws Exception {
        Files.writeString(server.resolve("packages"), "bash\nporelo\n");

        WorkWithAgentJourneyTest.assertStop(run(), "new-server", Phase.OUTCOME, "what Porelo has left on the server");
    }

    @Test
    void doesNotTakeAServerForNewWhosePackagesCannotBeRead() throws Exception {
        Files.createFile(server.resolve("packages-unreadable"));

        WorkWithAgentJourneyTest.assertStop(run(), "new-server", Phase.ACTION, "could not answer root. Exit code 3");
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

        WorkWithAgentJourneyTest.assertStop(run(), "compare-key", Phase.ACTION, "another key");
    }

    @Test
    void saysThatTheInstallationFailed() throws Exception {
        window.faults.add(StandInSetupWindow.Fault.INSTALL_FAILS);

        WorkWithAgentJourneyTest.assertStop(run(), "install-on-server", Phase.ACTION, "the question for the passphrase");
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
    void saysThatTheTerminalHasMadeNoVault() throws Exception {
        window.faults.add(StandInSetupWindow.Fault.NO_VAULT);

        WorkWithAgentJourneyTest.assertStop(run(), "create-server-vault", Phase.ACTION, "The window did not come to the end of the setup");
    }

    @Test
    void doesNotBelieveTheWindowThatNothingIsMissing() throws Exception {
        window.faults.add(StandInSetupWindow.Fault.INCOMPLETE);

        WorkWithAgentJourneyTest.assertStop(run(), "server-is-ready", Phase.OUTCOME, "podman");
    }

    @Test
    void noticesThatTheUserForTheWorkMayStillUseAPassword() throws Exception {
        window.faults.add(StandInSetupWindow.Fault.WORKER_PASSWORD_STAYS);

        WorkWithAgentJourneyTest.assertStop(run(), "install-on-server", Phase.OUTCOME, "answer to the user for the work without a key");
    }

    @Test
    void noticesThatAPasswordStillOpensTheServer() throws Exception {
        window.faults.add(StandInSetupWindow.Fault.PASSWORDS_STAY);

        WorkWithAgentJourneyTest.assertStop(run(), "install-on-server", Phase.OUTCOME, "publickey,password");
    }

    @Test
    void noticesThatTheFirewallIsOpen() throws Exception {
        window.faults.add(StandInSetupWindow.Fault.FIREWALL_OPEN);

        WorkWithAgentJourneyTest.assertStop(run(), "install-on-server", Phase.OUTCOME, "ways past the firewall");
    }

    @Test
    void noticesThatTheWindowLeavesOutWhatWasChosen() throws Exception {
        window.faults.add(StandInSetupWindow.Fault.OTHER_CHOICE);

        WorkWithAgentJourneyTest.assertStop(run(), "choose-for-server", Phase.OUTCOME, "the chat");
    }

    @Test
    void saysThatPoreloCouldNotBeTakenOff() throws Exception {
        window.faults.add(StandInSetupWindow.Fault.TAKING_OFF_FAILS);

        WorkWithAgentJourneyTest.assertStop(run(), "take-porelo-off", Phase.ACTION, "the end of taking Porelo off");
    }

    @Test
    void noticesThatTheUserForTheWorkIsStillThere() throws Exception {
        window.faults.add(StandInSetupWindow.Fault.USER_STAYS);

        WorkWithAgentJourneyTest.assertStop(run(), "take-porelo-off", Phase.OUTCOME, "what Porelo has left on the server");
    }

    @Test
    void noticesThatAPackageOfTheSetupIsStillThere() throws Exception {
        window.faults.add(StandInSetupWindow.Fault.PACKAGE_STAYS);

        WorkWithAgentJourneyTest.assertStop(run(), "take-porelo-off", Phase.OUTCOME, "packages that were not there before");
    }

    @Test
    void noticesThatAPackageFromBeforeIsGone() throws Exception {
        window.faults.add(StandInSetupWindow.Fault.PACKAGE_LOST);

        WorkWithAgentJourneyTest.assertStop(run(), "take-porelo-off", Phase.OUTCOME, "packages that are gone");
    }

    @Test
    void noticesThatTheWindowStillHasTheMachine() throws Exception {
        window.faults.add(StandInSetupWindow.Fault.ROW_STAYS);

        WorkWithAgentJourneyTest.assertStop(run(), "take-porelo-off", Phase.OUTCOME, "the window has forgotten the machine");
    }

    @Test
    void noticesThatNoServerIsSuggested() throws Exception {
        window.faults.add(StandInSetupWindow.Fault.NO_SUGGESTION);

        WorkWithAgentJourneyTest.assertStop(run(), "suggest-server", Phase.ACTION, "the suggested server");
    }

    @Test
    void doesNotBeginWithAServerThatSshKnows() throws Exception {
        write(workstation.ssh().resolve("known_hosts"), ADDRESS + " ssh-ed25519 " + PUBLIC_KEY + "\n");

        WorkWithAgentJourneyTest.assertStop(run(), "enter-address", Phase.ENTRY, "SSH does not know the server");
    }

    @Test
    void refusesSomethingElseThanAFingerprint() throws Exception {
        write(workstation.serverFingerprint(), "256 " + KEY + " root@server (ED25519)\n");

        WorkWithAgentJourneyTest.assertStop(run(), "compare-key", Phase.ACTION, "something else than one fingerprint");
    }

    @Test
    void cleanupForgetsTheServerButNoOther() throws Exception {
        final RunResult result = run();
        write(workstation.windowSettings(), "{\"form\":2,\"machines\":[{\"name\":\"this machine\"},{\"name\":\"my-server\"}],"
                + "\"setupDraft\":{\"host\":\"" + ADDRESS + "\"}}");
        write(workstation.ssh().resolve("known_hosts.old"), "the person's own backup");
        final Path known = workstation.ssh().resolve("known_hosts");
        write(known, ADDRESS + " ssh-ed25519 " + PUBLIC_KEY + "\n192.0.2.99 ssh-ed25519 " + PUBLIC_KEY + "\n");

        clean(result);

        assertThat(workstation.windowSettings()).as("the window's settings").content().contains("this machine", "\"form\":2")
                .doesNotContain("my-server", ADDRESS);
        assertThat(workstation.ssh().resolve("known_hosts.old")).as("the backup").content().isEqualTo("the person's own backup");
        assertThat(known).as("the known servers").content().contains("192.0.2.99").doesNotContain(ADDRESS);
        assertThat(workstation.serverKeys()).as("what the reader has seen").doesNotExist();
        assertThat(workstation.serverAddress()).as("the person has made this file").exists();
    }

    @Test
    void cleanupKeepsWhatThePersonEnteredForAnotherMachine() throws Exception {
        final RunResult result = run();
        write(workstation.windowSettings(), "{\"setupDraft\":{\"host\":\"192.0.2.99\"}}");

        clean(result);

        assertThat(workstation.windowSettings()).as("the draft").content().contains("192.0.2.99");
    }

    @Test
    void noticesThatARuleLetsEverythingIn() throws Exception {
        window.faults.add(StandInSetupWindow.Fault.FIREWALL_LEAKS);

        WorkWithAgentJourneyTest.assertStop(run(), "install-on-server", Phase.OUTCOME, "ways past the firewall");
    }

    @Test
    void noticesThatTheFirewallKnowsOnlyIpv4() throws Exception {
        window.faults.add(StandInSetupWindow.Fault.FIREWALL_IPV4_ONLY);

        WorkWithAgentJourneyTest.assertStop(run(), "install-on-server", Phase.OUTCOME, "ways past the firewall");
    }

    @Test
    void noticesThatNoCommandIsShown() throws Exception {
        window.faults.add(StandInSetupWindow.Fault.NO_COMMAND);

        WorkWithAgentJourneyTest.assertStop(run(), "read-server-setup", Phase.ACTION, "the command");
    }

    @Test
    void noticesThatTheHomeOfTheUserIsStillThere() throws Exception {
        window.faults.add(StandInSetupWindow.Fault.HOME_STAYS);

        WorkWithAgentJourneyTest.assertStop(run(), "take-porelo-off", Phase.OUTCOME, "what Porelo has left on the server");
    }

    @Test
    void noticesThatTheServerStillListsWhatWasAdded() throws Exception {
        window.faults.add(StandInSetupWindow.Fault.RECORD_STAYS);

        WorkWithAgentJourneyTest.assertStop(run(), "take-porelo-off", Phase.OUTCOME, "what Porelo has left on the server");
    }

    @Test
    void noticesThatTheFirewallIsOpenAgain() throws Exception {
        window.faults.add(StandInSetupWindow.Fault.FIREWALL_OPENS_AGAIN);

        WorkWithAgentJourneyTest.assertStop(run(), "take-porelo-off", Phase.OUTCOME, "ways past the firewall");
    }

    @Test
    void doesNotBeginWhereASetupHasBeen() throws Exception {
        Files.createFile(server.resolve("record"));

        WorkWithAgentJourneyTest.assertStop(run(), "new-server", Phase.OUTCOME, "/var/lib/porelo");
    }

    @Test
    void doesNotBeginWithASetupThatThePersonHasNotFinished() throws Exception {
        write(workstation.windowSettings(), "{\"form\":2,\"hideAddresses\":true,\"setupDraft\":{\"host\":\"" + ADDRESS + "\"}}");

        WorkWithAgentJourneyTest.assertStop(run(), "enter-address", Phase.ENTRY, "unfinished setup");
    }

    @Test
    void cleanupKeepsAServerThatThePersonKnewBefore() throws Exception {
        final Path known = workstation.ssh().resolve("known_hosts");
        write(known, ADDRESS + " ssh-ed25519 " + PUBLIC_KEY + "\n");

        clean(run());

        assertThat(known).as("the person has accepted this key themselves").content().contains(ADDRESS);
    }

    @Test
    void goesOnAfterThePackagesCouldNotBeRead() throws Exception {
        Files.createFile(server.resolve("packages-unreadable"));
        final RunResult stopped = run();
        Files.delete(server.resolve("packages-unreadable"));

        final RunResult resumed = resume(stopped);

        assertThat(resumed.stop()).as("the packages are read then, and are there for the comparison at the end").isEmpty();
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

    private RunResult resume(RunResult stopped) throws Exception {
        final Journey journey = new JourneyReader(project().modules(), project().bindings()).read(JOURNEY);
        return new Runner(project().bindings(), fake.resolve("runs"), RunListener.NONE).resume(journey, stopped.files());
    }

    private RunResult run() throws Exception {
        final Journey journey = new JourneyReader(project().modules(), project().bindings()).read(JOURNEY);
        return new Runner(project().bindings(), fake.resolve("runs"), RunListener.NONE).run(journey).get(0);
    }
}
