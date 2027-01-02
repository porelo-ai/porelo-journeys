package org.fuin.porelo.journeys;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;
import org.fuin.provewalk.surface.cli.Command;

/**
 * The machine and account on which a journey runs.
 *
 * @param home Directory in which the person keeps their projects.
 * @param poreloData Porelo's data directory.
 * @param packageSource File that names the source of Porelo's packages.
 * @param porelo Program {@code porelo}.
 * @param podman Program {@code podman}, with which Porelo runs its containers.
 * @param journalctl Program {@code journalctl}, which shows the step log of Porelo.
 * @param packaged What Porelo's packages bring for every account, such as the files of the providers.
 * @param runtime The account's directory for what belongs to running programs.
 */
public record Workstation(Path home, Path poreloData, Path packageSource, String porelo, String podman,
        String journalctl, Path packaged, Path runtime) {

    /** Name of Porelo's built-in project. */
    static final String PROJECT = "default";

    /** The account this process runs in. */
    static Workstation current() {
        final Path home = Path.of(System.getProperty("user.home"));
        final Path data = Optional.ofNullable(System.getenv("XDG_DATA_HOME")).filter(value -> !value.isBlank())
                .map(Path::of).orElse(home.resolve(".local/share"));
        return new Workstation(home, data.resolve("porelo"),
                Path.of("/etc/apt/sources.list.d/porelo.list"), "porelo", "podman", "journalctl", Path.of("/usr/share/porelo"),
                Optional.ofNullable(System.getenv("XDG_RUNTIME_DIR")).filter(value -> !value.isBlank())
                        .map(Path::of).orElseGet(() -> Path.of("/run/user", uid(home))));
    }

    private static String uid(Path home) {
        try {
            return Files.getAttribute(home, "unix:uid").toString();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    /** Creates the directory in which a file will lie. */
    static void createDirectoryOf(Path file) throws IOException {
        Files.createDirectories(Objects.requireNonNull(file.getParent(), "The file system itself is no file"));
    }

    /** Where the person works on a repository. */
    Path checkout(String repository) {
        return home.resolve(repository);
    }

    /** The checkout that Porelo makes for several repositories. */
    Path newCheckout(String name) {
        return home.resolve("porelo-checkouts").resolve(name);
    }

    /** Whether a program can be started by its name. */
    static boolean isInstalled(String program) {
        return Stream.of(Optional.ofNullable(System.getenv("PATH")).orElse("").split(":"))
                .anyMatch(directory -> Files.isExecutable(Path.of(directory, program)));
    }

    /** The bare repository that plays the person's remote. */
    Path origin(String repository) {
        return home.resolve("origins").resolve(repository + ".git");
    }

    /** Whether the PC knows where Porelo's packages come from. */
    boolean hasPackageSource() {
        return Files.exists(packageSource);
    }

    /** File with the passphrase of the test vault. */
    Path passphrase() {
        return home.resolve(".config/porelo-journeys/vault-passphrase");
    }

    /** File with the address of the server that a journey sets up. The person rents it, so it is there before. */
    Path serverAddress() {
        return home.resolve(".config/porelo-journeys/server-address");
    }

    /** File with the fingerprint that the server shows on its own console. The person has copied it from there. */
    Path serverFingerprint() {
        return home.resolve(".config/porelo-journeys/server-fingerprint");
    }

    /** The server's keys, as the reader has seen them. */
    Path serverKeys() {
        return cache().resolve("server-keys");
    }

    /** The packages that were on the server before anything of Porelo. */
    Path serverPackages() {
        return cache().resolve("server-packages");
    }

    /** What Porelo's window keeps for its next start. */
    Path windowSettings() {
        return home.resolve(".config/porelo/frontend.json");
    }

    /** The directory in which SSH keeps what it knows. */
    Path ssh() {
        return home.resolve(".ssh");
    }

    /** Where Maven keeps what it has downloaded for the person. */
    Path mavenRepository() {
        return home.resolve(".m2/repository");
    }

    /** What journeys need or create besides the person's own files. */
    Path cache() {
        return home.resolve(".cache/porelo-journeys");
    }

    /** Configuration, caches, and logs of the IDE that a journey starts. */
    Path ide() {
        return cache().resolve("ide");
    }

    /** Profile and logs of the browser that a journey starts. */
    Path browser() {
        return cache().resolve("browser");
    }

    /** Logs of the window that a journey starts. */
    Path window() {
        return cache().resolve("window");
    }

    /** What the IDE keeps in a checkout. */
    Path ideSettings(String repository) {
        return checkout(repository).resolve(".idea");
    }

    /** Directory with the gate's mirrors of all repositories in {@code default}. */
    Path mirrors() {
        return poreloData.resolve("mirrors").resolve(PROJECT);
    }

    /** The gate's mirror of a repository in {@code default}. It is internal to Porelo. */
    Path mirror(String repository) {
        return mirrors().resolve(repository + ".git");
    }

    /** The file by which this account knows a project without an organization. */
    Path projectFile(String project) {
        return home.resolve(".config/porelo/projects").resolve(project).resolve("project.yml");
    }

    /** Where Porelo keeps the logs of a running task. */
    Path taskState(String container) {
        return runtime.resolve("porelo").resolve(container);
    }

    /** A command of Porelo. */
    Command poreloCommand(String... arguments) {
        return Command.of(porelo).with(arguments);
    }

    /** The container of a task in {@code default}. */
    String container(String task) {
        return "porelo-" + PROJECT + "_" + task;
    }

    /** The name that the person gave a task, from the one of its container. */
    static String shortName(String container) {
        return container.substring(container.indexOf('_') + 1);
    }
}
