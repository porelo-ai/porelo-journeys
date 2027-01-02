package org.fuin.porelo.journeys;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.fuin.provewalk.surface.cli.CommandFailedException;
import org.fuin.provewalk.surface.cli.CommandLine;
import org.fuin.provewalk.surface.cli.CommandResult;

/** Reads Porelo's state through its JSON output. */
public final class Porelo {

    /**
     * A task on this machine.
     *
     * @param container Name of its container.
     * @param project Its project.
     * @param repository Repository it works on.
     * @param running Whether it is running.
     * @param activity What its agent is doing, in Porelo's words.
     * @param caller What the program that started it calls it, or nothing if a person did.
     */
    public record Task(String container, String project, String repository, boolean running,
            String activity, String caller) {

        /** Whether the agent of an unattended task has come to its end. A dead container does not say so. */
        boolean agentHasFinished() {
            return activity.equals("ENDED") || activity.equals("DONE");
        }

        /** Whether the agent waits at its prompt for the next request. */
        boolean agentIsAtRest() {
            return activity.equals("AT_REST");
        }
    }

    private static final ObjectMapper JSON = new ObjectMapper();

    private final CommandLine commandLine = CommandLine.unrecorded();

    private final Workstation workstation;

    Porelo(Workstation workstation) {
        this.workstation = workstation;
    }

    /** Installed version. */
    String version() throws IOException, InterruptedException, CommandFailedException {
        return run("--version").orThrow().out().strip();
    }

    /** Whether the daemon of this account answers. */
    boolean daemonAnswers() throws IOException, InterruptedException, CommandFailedException {
        run("host", "whoami", "--json").orThrow();
        return true;
    }

    /** Whether the vault exists and is open. */
    boolean vaultIsOpen() throws IOException, InterruptedException, CommandFailedException {
        // The exit code of a shut vault is not zero either.
        return answer("open", "vault", "status", "--json").asBoolean();
    }

    /** Whether an agent is installed and the vault holds its credential. */
    boolean agentIsSignedIn(String agent) throws IOException, InterruptedException, CommandFailedException {
        for (final JsonNode entry : required(json("agents", "--json"), "agents")) {
            if (required(entry, "name").asText().equals(agent)) {
                return required(entry, "signed_in").asBoolean();
            }
        }
        return false;
    }

    /** Whether an adapter that recognizes projects of this build tool is installed and accepted by Porelo. */
    boolean recognizes(String buildTool) throws IOException, InterruptedException, CommandFailedException {
        for (final JsonNode entry : required(json("ecosystems", "--json"), "ecosystems")) {
            if (required(entry, "name").asText().equals(buildTool)) {
                return required(entry, "refusal").isNull();
            }
        }
        return false;
    }

    /** Types of the credentials that the vault holds for a provider. */
    List<String> storedTypes(String provider) throws IOException, InterruptedException, CommandFailedException {
        final List<String> types = new ArrayList<>();
        for (final JsonNode entry : json("vault", "list", "--json")) {
            final String type = required(entry, "type").asText();
            if (required(entry, "name").asText().equals(provider + "-" + type)) {
                types.add(type);
            }
        }
        return types;
    }

    /** Names of everything that the vault holds. */
    List<String> credentials() throws IOException, InterruptedException, CommandFailedException {
        final List<String> names = new ArrayList<>();
        for (final JsonNode entry : json("vault", "list", "--json")) {
            names.add(required(entry, "name").asText());
        }
        return names;
    }

    /** Names of everything that the vault holds and of every credential that Porelo knows, since neither list has all. */
    Set<String> allCredentials() throws IOException, InterruptedException, CommandFailedException {
        final Set<String> names = new TreeSet<>(credentials());
        for (final JsonNode entry : json("credentials", "list", "--json")) {
            names.add(required(entry, "name").asText());
        }
        return names;
    }

    /** What Porelo's own check says is missing for running a task. */
    List<String> missing() throws IOException, InterruptedException, CommandFailedException {
        final List<String> missing = new ArrayList<>();
        // The exit code is not zero if something is missing, and the answer says what.
        for (final JsonNode finding : answer("findings", "doctor", "--json")) {
            if (required(finding, "state").asText().equals("MISSING")) {
                missing.add(required(finding, "check").asText());
            }
        }
        return missing;
    }

    /** All tasks of this account, running or not. */
    List<Task> tasks() throws IOException, InterruptedException, CommandFailedException {
        final List<Task> tasks = new ArrayList<>();
        for (final JsonNode entry : required(json("task", "list", "--json"), "tasks")) {
            tasks.add(new Task(required(entry, "name").asText(), required(entry, "project").asText(),
                    entry.path("repository").asText(), required(entry, "running").asBoolean(),
                    required(entry, "activity").asText(), entry.path("callerKey").asText()));
        }
        return tasks;
    }

    /** The task with this short name in {@code default}. */
    Optional<Task> task(String name) throws IOException, InterruptedException, CommandFailedException {
        return tasks().stream().filter(task -> task.container().equals(workstation.container(name))).findFirst();
    }

    /** The directories of a checkout of several repositories, each with the address of its repository. */
    Map<String, String> subtrees(Path checkout) throws IOException, InterruptedException, CommandFailedException {
        final Map<String, String> subtrees = new TreeMap<>();
        for (final JsonNode entry : required(json("task", "subtrees", "--json", "-C", checkout.toString()), "subtrees")) {
            subtrees.put(required(entry, "directory").asText(), required(entry, "address").asText());
        }
        return subtrees;
    }

    /** The comments of a task that Porelo holds back until the person decides. */
    List<HeldComment> heldComments(String task) throws IOException, InterruptedException, CommandFailedException {
        final List<HeldComment> comments = new ArrayList<>();
        for (final JsonNode entry : json("gate", "held", task, "--json")) {
            if (required(entry, "direction").asText().equals("outgoing") && required(entry, "operation").asText().equals("comment")) {
                comments.add(new HeldComment(required(entry, "id").asText(), required(entry, "path").asText(),
                        required(entry, "startLine").asInt(), required(entry, "endLine").asInt(),
                        // Porelo leaves the field out if the person has not changed the text.
                        required(entry, "text").asText(), entry.path("edited").asBoolean()));
            }
        }
        return comments;
    }

    /** Names of the repositories in {@code default}. */
    List<String> repositories() throws IOException, InterruptedException, CommandFailedException {
        final List<String> names = new ArrayList<>();
        for (final JsonNode entry : json("project", "default", "list", "--json")) {
            names.add(required(entry, "name").asText());
        }
        return names;
    }

    /** A field of an answer that may come with an exit code other than zero. Without the field, Porelo has failed. */
    private JsonNode answer(String field, String... arguments)
            throws IOException, InterruptedException, CommandFailedException {
        final CommandResult result = run(arguments);
        final JsonNode answer;
        try {
            answer = JSON.readTree(result.out());
        } catch (JsonProcessingException ex) {
            result.orThrow();
            throw ex;
        }
        if (!answer.has(field)) {
            result.orThrow();
        }
        return required(answer, field);
    }

    private JsonNode json(String... arguments) throws IOException, InterruptedException, CommandFailedException {
        return JSON.readTree(run(arguments).orThrow().out());
    }

    /** A renamed field must fail here instead of being read as "no". */
    private static JsonNode required(JsonNode node, String field) throws IOException {
        final JsonNode value = node.get(field);
        if (value == null) {
            throw new IOException("Porelo's answer has no field \"" + field + "\"");
        }
        return value;
    }

    private CommandResult run(String... arguments) throws IOException, InterruptedException, CommandFailedException {
        return commandLine.run(workstation.poreloCommand(arguments));
    }
}
