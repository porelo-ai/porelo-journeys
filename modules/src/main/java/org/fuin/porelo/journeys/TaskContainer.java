package org.fuin.porelo.journeys;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.fuin.provewalk.surface.cli.Command;
import org.fuin.provewalk.surface.cli.CommandFailedException;
import org.fuin.provewalk.surface.cli.CommandLine;
import org.fuin.provewalk.surface.cli.CommandResult;

/** Looks into and acts in a task's container as the user {@code agent}. */
public final class TaskContainer {

    private final Workstation workstation;

    TaskContainer(Workstation workstation) {
        this.workstation = workstation;
    }

    /** The commit checked out in the task's workspace, or empty while there is no workspace yet. */
    Optional<String> workspaceHead(String task) throws IOException, InterruptedException, CommandFailedException {
        final CommandResult result = CommandLine.unrecorded()
                .run(command(task, false, "git", "-C", "/workspace", "rev-parse", "HEAD"));
        return result.exitCode() == 0 ? Optional.of(result.out().strip()) : Optional.empty();
    }

    /** Runs a shell script that reads the given input. The first command that fails ends it. */
    String script(CommandLine commandLine, String task, String script, String input)
            throws IOException, InterruptedException, CommandFailedException {
        return commandLine.run(command(task, true, "sh", "-ec", script).reading(input)).orThrow().out();
    }

    private Command command(String task, boolean interactive, String... words) {
        final List<String> all = new ArrayList<>(List.of(workstation.podman(), "exec"));
        if (interactive) {
            all.add("--interactive");
        }
        all.addAll(List.of("--user", "agent", workstation.container(task)));
        all.addAll(List.of(words));
        return Command.of(all.toArray(String[]::new));
    }
}
