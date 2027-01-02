package org.fuin.porelo.journeys;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.fuin.provewalk.surface.cli.Command;
import org.fuin.provewalk.surface.cli.CommandFailedException;
import org.fuin.provewalk.surface.cli.CommandLine;

/**
 * The test program that answers the agents with fixed answers in place of a real model. It is a process of its own, so that
 * it goes on answering after a run has stopped and until the run is cleaned up. Porelo takes it for the provider
 * {@link #PROVIDER}, since the account gets a file for that provider with the program's address.
 */
final class SimulatedModel {

    /** Chooses the simulated model when it says {@code yes}. */
    static final String VARIABLE = "PORELO_JOURNEYS_SIMULATED";

    /** The agent's own provider. The agent, Porelo's window and a review then need no other choice. */
    static final String PROVIDER = "anthropic";

    /** How the vault names the invented key. */
    static final String CREDENTIAL = PROVIDER + "-api-key";

    /** Claude Code's documented switches that end its contacts with its maker besides the requests to the model. */
    static final Map<String, String> SWITCHES = Map.of(
            "CLAUDE_CODE_DISABLE_NONESSENTIAL_TRAFFIC", "1",
            "CLAUDE_CODE_DISABLE_OFFICIAL_MARKETPLACE_AUTOINSTALL", "1");

    /** The fixed answers of all journeys. */
    private static final List<String> ANSWERS = List.of("work-with-agent.answers.yml", "deputy.answers.yml",
            "start-in-window.answers.yml", "review-pull-request.answers.yml");

    private static final String MAIN = "org.fuin.porelo.simulated.model.Main";

    /** It opens no door, since no real provider knows it. */
    private static final String INVENTED_KEY = "invented-key-of-the-simulated-model";

    /** It starts in about a second. The rest is for a slow machine. */
    private static final Duration LIMIT = Duration.ofSeconds(30);

    private static final long LOOK_AGAIN_MILLIS = 100;

    private static final ObjectMapper JSON = new ObjectMapper();

    private static final YAMLMapper YAML = new YAMLMapper();

    private final Workstation workstation;

    private final Porelo porelo;

    private final boolean chosen;

    SimulatedModel(Workstation workstation, boolean chosen) {
        this.workstation = workstation;
        this.porelo = new Porelo(workstation);
        this.chosen = chosen;
    }

    /** Reads the choice from the environment. */
    static boolean chosen(Map<String, String> environment) {
        final String value = Optional.ofNullable(environment.get(VARIABLE)).orElse("");
        if (value.isBlank()) {
            return false;
        }
        if (!value.equals("yes")) {
            throw new IllegalArgumentException(VARIABLE + " must be \"yes\" or not set, but is \"" + value + "\"");
        }
        for (final String other : List.of(AgentModel.MODEL_VARIABLE, AgentModel.PROVIDER_VARIABLE)) {
            if (!Optional.ofNullable(environment.get(other)).orElse("").isBlank()) {
                throw new IllegalArgumentException(other + " chooses a real model, but " + VARIABLE + " the simulated one");
            }
        }
        return true;
    }

    /** Whether this run uses the simulated model. */
    boolean isChosen() {
        return chosen;
    }

    /** Whether nothing of a simulated model is left in the account. */
    boolean isGone() {
        return !Files.exists(folder(), LinkOption.NOFOLLOW_LINKS);
    }

    /** Starts the program and makes Porelo use it. Nothing may be left of an earlier start, and the vault must be empty. */
    void start(String owner) throws Exception {
        Files.createDirectories(folder().getParent());
        Files.createDirectory(folder(), PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
        Files.writeString(file("owner"), owner);
        makeCertificate();
        final String address = startProgram(Map.of(), "0");
        final String authorities = Files.exists(authority()) ? Files.readString(authority()) + "\n" : "";
        replace(authority(), authorities + Files.readString(file("cert.pem")));
        replace(provider(), ownProvider(address));
        // The last one, since a key belongs to a provider at its address.
        Files.createFile(file("key-stored"));
        storeKey();
    }

    /**
     * Starts the program anew with the names that issues have got in this run, which the answers give as titles between two
     * {@code @}. Nobody may have asked it anything yet. Its address stays.
     */
    void nameIssues(Map<String, String> issues) throws Exception {
        if (!received().isEmpty()) {
            throw new IllegalStateException("The simulated model was asked something before the issues got their names: " + requests());
        }
        final String port = address().substring(address().lastIndexOf(':') + 1);
        endProgram();
        deleteAll(results());
        for (final String name : ANSWERS) {
            Files.delete(file(name));
        }
        startProgram(issues, port);
    }

    /**
     * Removes the invented key, puts the files back and ends the program. What is done already is left out. What belongs to
     * another owner is left alone: a clean-up can be repeated after the next run has begun.
     */
    void stop(String owner) throws Exception {
        if (isGone() || Files.exists(file("owner")) && !Files.readString(file("owner")).equals(owner)) {
            return;
        }
        if (Files.exists(file("key-stored")) && porelo.credentials().contains(CREDENTIAL)) {
            CommandLine.unrecorded().run(workstation.poreloCommand("vault", "remove", PROVIDER)).orThrow();
        }
        // A key that comes later is not the invented one.
        Files.deleteIfExists(file("key-stored"));
        putBack(provider());
        putBack(authority());
        endProgram();
        deleteAll(folder());
    }

    private static void deleteAll(Path folder) throws IOException {
        try (Stream<Path> files = Files.walk(folder)) {
            for (final Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(file);
            }
        }
    }

    /** Whether the program is running and nobody has changed its address for Porelo. */
    boolean answers() throws IOException {
        return isRunning() && Files.exists(provider())
                && Files.readString(provider()).lines().anyMatch(("upstream: " + address())::equals);
    }

    /** Where the program answers. */
    String address() throws IOException {
        return Files.readString(results().resolve("address")).strip();
    }

    /** Why no agent gets an answer any more: the program's sentence on the first request without one, or its own end. */
    Optional<String> missing() throws IOException {
        if (!chosen) {
            return Optional.empty();
        }
        final Path missing = results().resolve("missing.json");
        if (Files.exists(missing)) {
            return Optional.of(JSON.readTree(missing.toFile()).path("message").asText());
        }
        return isRunning() ? Optional.empty()
                : Optional.of("The simulated model has ended: " + Files.readString(file("output.txt")).strip());
    }

    /** Fails if an agent has asked something that has no answer. Nothing that a journey waits for can happen then. */
    void requireAnswers() throws IOException {
        final Optional<String> missing = missing();
        if (missing.isPresent()) {
            throw new IllegalStateException(missing.get());
        }
    }

    /**
     * Each request with the name of its answer, without anything that differs between two runs. Conversations side by side
     * mix in another order each time, so they are sorted.
     */
    List<String> requests() throws IOException {
        return received().stream()
                .sorted(Comparator.comparing((JsonNode request) -> request.path("conversation").asText("-"))
                        .thenComparing(request -> request.path("number").asInt())
                        .thenComparing(request -> request.path("answer").asText()))
                .map(request -> request.path("conversation").asText("-") + " " + request.path("number").asInt() + ": "
                        + request.path("answer").asText("no answer"))
                .toList();
    }

    /** The answers for a task that its agent has not asked for yet. Empty once it has done all that they let it do. */
    List<String> unused(String task) throws IOException {
        requireAnswers();
        final List<String> unused = new ArrayList<>();
        boolean known = false;
        for (final String name : ANSWERS) {
            for (final JsonNode conversation : YAML.readTree(file(name).toFile()).path("conversations")) {
                if (conversation.path("name").asText().equals(task)) {
                    known = true;
                    conversation.path("answers").forEach(answer -> unused.add(answer.path("name").asText()));
                }
            }
        }
        if (!known) {
            throw new IllegalStateException("The simulated model has no conversation \"" + task + "\"");
        }
        received().stream().filter(request -> request.path("conversation").asText("").equals(task))
                .forEach(request -> unused.remove(request.path("answer").asText("")));
        return unused;
    }

    private List<JsonNode> received() throws IOException {
        final List<JsonNode> requests = new ArrayList<>();
        for (final String line : Files.readAllLines(results().resolve("requests.jsonl"))) {
            requests.add(JSON.readTree(line));
        }
        return requests;
    }

    private void makeCertificate() throws Exception {
        CommandLine.unrecorded().run(Command.of("openssl", "req", "-x509", "-newkey", "rsa:2048", "-nodes", "-days", "2",
                "-subj", "/CN=simulated-model", "-addext", "subjectAltName=IP:127.0.0.1", "-keyout", file("key.pem").toString(),
                "-out", file("cert.pem").toString())).orThrow();
    }

    /** The port {@code 0} lets the program choose one. */
    private String startProgram(Map<String, String> issues, String port) throws Exception {
        // A terminal that closes or a Ctrl+C there must not end it, so it gets a session of its own.
        final List<String> words = new ArrayList<>(List.of("setsid", Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                MAIN, "--results", results().toString()));
        for (final String name : ANSWERS) {
            final Path copy = file(name);
            try (InputStream answers = SimulatedModel.class.getResourceAsStream(name)) {
                if (answers == null) {
                    throw new IllegalStateException("The answers " + name + " are missing on the class path");
                }
                String text = new String(answers.readAllBytes(), StandardCharsets.UTF_8);
                for (final Map.Entry<String, String> issue : issues.entrySet()) {
                    text = text.replace("@" + issue.getKey() + "@", issue.getValue());
                }
                Files.writeString(copy, text);
            }
            words.addAll(List.of("--answers", copy.toString()));
        }
        words.addAll(List.of("--certificate", file("cert.pem").toString(), "--key", file("key.pem").toString(), "--port", port));
        final File output = file("output.txt").toFile();
        final ProcessBuilder builder = new ProcessBuilder(words).redirectErrorStream(true).redirectOutput(output);
        // Not among the arguments, where its length would hide the ones by which the program is found.
        builder.environment().put("CLASSPATH", System.getProperty("java.class.path"));
        final Process program = builder.start();
        program.getOutputStream().close();
        final long end = System.nanoTime() + LIMIT.toNanos();
        while (!Files.exists(results().resolve("address"))) {
            if (!program.isAlive() || System.nanoTime() > end) {
                throw new IllegalStateException("The simulated model does not start: " + Files.readString(output.toPath()).strip());
            }
            Thread.sleep(LOOK_AGAIN_MILLIS);
        }
        return address();
    }

    /** The program, found by its arguments. So it is found as well after a stop between its start and a note of its number. */
    private List<ProcessHandle> program() {
        final String arguments = MAIN + " --results " + results() + " ";
        return ProcessHandle.allProcesses()
                .filter(process -> process.info().commandLine().orElse("").contains(arguments)).toList();
    }

    private boolean isRunning() {
        return !program().isEmpty();
    }

    private void endProgram() throws Exception {
        for (final ProcessHandle program : program()) {
            program.destroy();
            program.onExit().get(LIMIT.toSeconds(), TimeUnit.SECONDS);
        }
    }

    /** What Porelo brings for this provider, with another address. */
    private String ownProvider(String address) throws IOException {
        final Path source = Files.exists(provider()) ? provider() : workstation.packaged().resolve("providers").resolve(PROVIDER + ".yaml");
        final List<String> lines = new ArrayList<>(Files.readAllLines(source));
        final List<Integer> upstream = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).startsWith("upstream:")) {
                upstream.add(i);
            }
        }
        if (upstream.size() != 1) {
            throw new IllegalStateException(source + " names " + upstream.size() + " addresses instead of one");
        }
        lines.set(upstream.get(0), "upstream: " + address);
        return String.join("\n", lines) + "\n";
    }

    private void storeKey() throws Exception {
        final Path output = file("vault.txt");
        final Process put = new ProcessBuilder(workstation.poreloCommand("vault", "put", PROVIDER, "--type", "api-key").words())
                .redirectErrorStream(true).redirectOutput(output.toFile()).start();
        put.getOutputStream().write(INVENTED_KEY.getBytes(StandardCharsets.UTF_8));
        put.getOutputStream().close();
        if (!put.waitFor(LIMIT.toSeconds(), TimeUnit.SECONDS)) {
            put.destroy();
            throw new IllegalStateException("Porelo does not take the invented key: " + Files.readString(output).strip());
        }
        if (put.exitValue() != 0) {
            throw new IllegalStateException("Porelo refuses the invented key: " + Files.readString(output).strip());
        }
    }

    /** Writes a file of the account after keeping the one that is there, or that there is none. */
    private void replace(Path file, String content) throws IOException {
        if (Files.isSymbolicLink(file)) {
            throw new IllegalStateException(file + " is a link, which a run does not replace");
        }
        if (Files.exists(file)) {
            // Moved into place as a whole, so that half a copy is never put back.
            final Path part = file(file.getFileName() + ".part");
            Files.copy(file, part, StandardCopyOption.COPY_ATTRIBUTES);
            Files.move(part, kept(file), StandardCopyOption.ATOMIC_MOVE);
        } else {
            Workstation.createDirectoryOf(file);
            Files.createFile(wasAbsent(file));
            Files.createFile(file, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        }
        Files.writeString(file, content);
    }

    private void putBack(Path file) throws IOException {
        if (Files.exists(kept(file))) {
            Files.copy(kept(file), file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
        } else if (Files.exists(wasAbsent(file))) {
            Files.deleteIfExists(file);
        }
    }

    private Path kept(Path file) {
        return file(file.getFileName() + ".kept");
    }

    private Path wasAbsent(Path file) {
        return file(file.getFileName() + ".absent");
    }

    /** The authorities that Porelo's own connections trust besides the usual ones. */
    private Path authority() {
        return workstation.home().resolve(".config/porelo/ca-certificates.pem");
    }

    /** The account's own file for the provider, which comes before the one of the package. */
    private Path provider() {
        return workstation.poreloData().resolve("providers").resolve(PROVIDER + ".yaml");
    }

    private Path folder() {
        return workstation.cache().resolve("simulated-model");
    }

    private Path results() {
        return file("results");
    }

    private Path file(String name) {
        return folder().resolve(name);
    }
}
