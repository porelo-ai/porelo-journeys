package org.fuin.porelo.journeys;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.fuin.provewalk.surface.cli.Command;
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
     */
    public record Task(String container, String project, String repository, boolean running) {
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
        return run("host", "whoami", "--json").exitCode() == 0;
    }

    /** Whether the vault exists and is open. */
    boolean vaultIsOpen() throws IOException, InterruptedException, CommandFailedException {
        // The exit code says the same, but a missing command would not be told apart from a shut vault.
        return required(JSON.readTree(run("vault", "status", "--json").out()), "open").asBoolean();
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

    /** What Porelo's own check says is missing for running a task. */
    List<String> missing() throws IOException, InterruptedException, CommandFailedException {
        final List<String> missing = new ArrayList<>();
        // The exit code is not zero if something is missing, and the answer says what.
        for (final JsonNode finding : required(JSON.readTree(run("doctor", "--json").out()), "findings")) {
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
                    entry.path("repository").asText(), required(entry, "running").asBoolean()));
        }
        return tasks;
    }

    /** The task with this short name in {@code default}. */
    Optional<Task> task(String name) throws IOException, InterruptedException, CommandFailedException {
        return tasks().stream().filter(task -> task.container().equals(workstation.container(name))).findFirst();
    }

    /** Whether the agent of an unattended task has finished its request. */
    boolean agentHasFinished(String name) throws IOException, InterruptedException, CommandFailedException {
        for (final JsonNode entry : required(json("task", "list", "--json"), "tasks")) {
            if (required(entry, "name").asText().equals(workstation.container(name))) {
                return required(entry, "activity").asText().equals("ENDED");
            }
        }
        return false;
    }

    /** Names of the repositories in {@code default}. */
    List<String> repositories() throws IOException, InterruptedException, CommandFailedException {
        final List<String> names = new ArrayList<>();
        for (final JsonNode entry : json("project", "default", "list", "--json")) {
            names.add(required(entry, "name").asText());
        }
        return names;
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
        final List<String> words = new ArrayList<>(List.of(workstation.porelo()));
        words.addAll(List.of(arguments));
        return commandLine.run(Command.of(words.toArray(String[]::new)));
    }
}
