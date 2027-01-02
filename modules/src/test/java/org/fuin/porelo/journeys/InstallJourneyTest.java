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
import org.fuin.provewalk.core.Bindings;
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
import org.junit.jupiter.api.io.TempDir;

/** Plays the real journey with small scripts in place of the package manager and porelo. */
class InstallJourneyTest {

    private static final Path JOURNEY = Path.of("../journeys/install.feature");

    @TempDir
    private Path fake;

    private Workstation workstation;

    private PoreloProject project;

    private Path journey = JOURNEY;

    @BeforeEach
    void preparePc() throws IOException {
        final Path bin = Files.createDirectory(fake.resolve("bin"));
        for (final String program : List.of("apt", "new-porelo")) {
            try (InputStream in = getClass().getResourceAsStream("/fake/" + program)) {
                Files.write(bin.resolve(program), in.readAllBytes());
            }
            assertThat(bin.resolve(program).toFile().setExecutable(true)).as("the small program can be started")
                    .isTrue();
        }
        final Path source = fake.resolve("porelo.list");
        workstation = new Workstation(Files.createDirectory(fake.resolve("home")), fake.resolve("data"), source,
                bin.resolve("porelo").toString(), "no-podman-needed", "no-journalctl-needed",
                fake.resolve("packaged"), fake.resolve("runtime"));
        project = new PoreloProject(workstation, Example.UTILS4J, new Installer(
                List.of("echo source | tee " + source), bin.resolve("apt") + " install",
                List.of(bin.resolve("apt").toString(), "list")));
        Files.writeString(workstation.home().resolve(".claude.json"), "{\"primaryApiKey\":\"key-of-the-person\"}");
    }

    @Test
    void leavesAnAccountThatIsReadyForTheFirstTask() throws Exception {
        final RunResult result = run();

        assertThat(result.stop()).as("the account is ready").isEmpty();
        assertThat(result.passed()).as("every sentence of the journey").hasSize(7);
    }

    @Test
    void recordsNeitherThePassphraseNorTheKey() throws Exception {
        final RunResult result = run();

        final String passphrase = Files.readString(workstation.passphrase());
        assertThat(passphrase).as("long enough for a test vault").hasSize(24);
        assertThat(Files.getPosixFilePermissions(workstation.passphrase())).as("only the owner may read and write")
                .hasSize(2);
        assertThat(Files.readString(result.files().timeline())).as("the timeline").contains("(secret)")
                .doesNotContain(passphrase, "key-of-the-person");
    }

    @Test
    void refusesAPcThatAlreadyHasPorelo() throws Exception {
        assertThat(run().stop()).as("the first installation").isEmpty();

        assertStop(run(), "pc-without-porelo", Phase.OUTCOME, "installed packages of Porelo: expected [] but was [porelo,");
    }

    @Test
    void doesNotTakeAFailedQueryForAPcWithoutPorelo() throws Exception {
        Files.createFile(fake.resolve("list-broken"));

        assertStop(run(), "pc-without-porelo", Phase.OUTCOME, "dpkg-query: error: the database is locked");
    }

    @Test
    void resumesAnInstallationThatBrokeHalfway() throws Exception {
        Files.createFile(fake.resolve("connection-breaks"));
        final RunResult stopped = run();
        assertStop(stopped, "install-porelo", Phase.ACTION, "E: Failed to fetch");
        Files.delete(fake.resolve("connection-breaks"));

        final RunResult result = new Runner(project.bindings(), fake.resolve("runs"), RunListener.NONE)
                .resume(new JourneyReader(project.modules(), project.bindings()).read(journey), stopped.files());

        assertThat(result.stop()).as("the package manager installs what is still missing").isEmpty();
    }

    @Test
    void refusesAPcOnWhichClaudeCodeIsNotSignedIn() throws Exception {
        Files.writeString(workstation.home().resolve(".claude.json"), "{\"hasCompletedOnboarding\":true}");

        assertStop(run(), "pc-without-porelo", Phase.OUTCOME, "sign-in of Claude Code: expected Optional[an API key] but was Optional.empty");
    }

    @Test
    void tellsASubscriptionFromAnApiKey() throws Exception {
        Files.delete(workstation.home().resolve(".claude.json"));
        Files.createDirectory(workstation.home().resolve(".claude"));
        Files.writeString(workstation.home().resolve(".claude/.credentials.json"), "{\"claudeAiOauth\":{}}");

        assertStop(run(), "pc-without-porelo", Phase.OUTCOME,
                "sign-in of Claude Code: expected Optional[an API key] but was Optional[a subscription]");
        journey = Files.writeString(fake.resolve("install.feature"),
                Files.readString(JOURNEY).replace("\"an API key\"", "\"a subscription\""));
        assertStop(run(), "take-sign-in-over", Phase.ACTION, "porelo vault login claude");
    }

    @Test
    void noticesThatTheVaultHoldsAnotherKindOfSignIn() throws Exception {
        Files.createFile(fake.resolve("wrong-kind"));

        assertStop(run(), "take-sign-in-over", Phase.OUTCOME, "expected [api-key] but was [oauth]");
    }

    @Test
    void namesWhatIsMissingOnThePc() throws Exception {
        Files.createFile(fake.resolve("half-ready"));

        assertStop(run(), "check-pc", Phase.OUTCOME, "expected [] but was [nft]");
    }

    @Test
    void noticesThatTheVaultDidNotGetTheSignIn() throws Exception {
        Files.createFile(fake.resolve("not-stored"));

        assertStop(run(), "take-sign-in-over", Phase.OUTCOME, "the vault holds the sign-in of the agent: does not hold");
    }

    @Test
    void viewerSeesWhatThePersonTypes() throws Exception {
        final Path screen = fake.resolve("screen");
        try (PrintStream out = new PrintStream(new FileOutputStream(screen.toFile(), true), true,
                StandardCharsets.UTF_8)) {
            final Presentation presentation = project.presentation(new VisibleTerminal(out,
                    Redirect.appendTo(screen.toFile()), workstation.home(), VisibleTerminal.Pace.NONE), Viewer.NOBODY);
            assertThat(play(presentation.bindings(), presentation.scenes()).stop()).as("the presentation").isEmpty();
        }

        assertThat(shown(screen)).as("what is typed and answered")
                .containsSubsequence("$\u001b[0m echo source | tee ", "apt install 'porelo*'\n",
                "Continue? [Y/n] y\r\n", "porelo setup\n", "New vault passphrase again:", "Ready:",
                "porelo doctor\n", "porelo vault import claude\n", "imported")
                .doesNotContain(Files.readString(workstation.passphrase()));
    }

    private RunResult run() throws Exception {
        return play(project.bindings(), RunListener.NONE);
    }

    private RunResult play(Bindings bindings, RunListener listener) throws Exception {
        return new Runner(bindings, fake.resolve("runs"), listener)
                .run(new JourneyReader(project.modules(), bindings).read(journey)).get(0);
    }

    private static void assertStop(RunResult result, String module, Phase phase, String reason) {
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
