package org.fuin.porelo.journeys;

import java.nio.file.Path;
import java.time.Duration;
import org.fuin.provewalk.surface.cli.Command;
import org.fuin.provewalk.surface.cli.CommandLine;

/** Works with tasks on the command line. */
final class CliTasks implements TaskSurface {

    /** Enough for the request of the journeys, and inexpensive. */
    static final String MODEL = "claude-haiku-5-5";

    /** Building the task image and the agent's work take about two minutes. The rest is for a slow machine or model. */
    private static final Duration LIMIT = Duration.ofMinutes(15);

    private final CommandLine commandLine;

    private final Workstation workstation;

    CliTasks(CommandLine commandLine, Workstation workstation) {
        this.commandLine = commandLine;
        this.workstation = workstation;
    }

    /** A person may leave out the model. Unexpected connections are blocked without asking. */
    @Override
    public void start(String task, Path checkout, String request) throws Exception {
        commandLine.run(Command.of(workstation.porelo(), "task", "start", task,
                "--agent", EnvironmentIsReady.AGENT, "--model", MODEL, "--clearance", "deny", "--prompt", request)
                .in(checkout).within(LIMIT).answering("start in 'default'? [Y/n]", "y")).orThrow();
    }
}
