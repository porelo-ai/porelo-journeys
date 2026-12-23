package org.fuin.porelo.journeys;

import java.nio.file.Path;
import java.time.Duration;
import org.fuin.provewalk.core.Timeline;
import org.fuin.provewalk.surface.cli.Command;
import org.fuin.provewalk.surface.cli.CommandLine;

/** Works with tasks on the command line. */
final class CliTasks implements TaskSurface {

    /** Includes building the task image. Porelo's own acceptance tests allow the same time for it. */
    private static final Duration START_LIMIT = Duration.ofMinutes(10);

    private final CommandLine commandLine;

    private final Workstation workstation;

    CliTasks(Timeline timeline, Workstation workstation) {
        this.commandLine = CommandLine.recordedIn(timeline);
        this.workstation = workstation;
    }

    /**
     * A person types only {@code porelo task start <task>}. The options select the scripted agent, return without
     * opening a session, and block unexpected connections without asking.
     */
    @Override
    public void start(String task, Path checkout) throws Exception {
        commandLine.run(Command.of(workstation.porelo(), "task", "start", task,
                "--agent", EnvironmentIsReady.AGENT, "--detach", "--clearance", "deny")
                .in(checkout).within(START_LIMIT)).orThrow();
    }
}
