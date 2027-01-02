package org.fuin.porelo.journeys;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import org.fuin.provewalk.surface.cli.Command;
import org.fuin.provewalk.surface.cli.CommandLine;
import org.fuin.provewalk.surface.cli.Session;

/** Works with an agent on the command line. */
final class CliTasks implements TaskSurface, AutoCloseable {

    /** Building the task image takes about two minutes. The rest is for a slow machine or connection. */
    private static final Duration LIMIT = Duration.ofMinutes(15);

    /** A console that is ready has built up its screen. */
    private static final Duration QUIET = Duration.ofSeconds(1);

    private static final long LOOK_AGAIN_MILLIS = 1000;

    private final CommandLine commandLine;

    private final Workstation workstation;

    private final Porelo porelo;

    private final Map<String, Session> consoles = new HashMap<>();

    /** Starts of unattended tasks whose agent is still working. */
    private final Map<String, Session> starts = new HashMap<>();

    private final SimulatedModel model;

    CliTasks(CommandLine commandLine, Workstation workstation, SimulatedModel model) {
        this.commandLine = commandLine;
        this.workstation = workstation;
        this.porelo = new Porelo(workstation);
        this.model = model;
    }

    /** A person may leave out the model. Unexpected connections are blocked without asking. */
    @Override
    public void openConsole(String task, Path checkout) throws Exception {
        final StepLogWaits waits = waits(task);
        final Session console = commandLine.open(start(task).in(checkout).within(LIMIT));
        consoles.put(task, console);
        waits.during(console, () -> console.await("start in 'default'? [Y/n]"));
        console.type("y");
        waits.during(console, () -> awaitReady(task, console));
    }

    @Override
    public void ask(String task, String request) throws Exception {
        console(task).type(request);
    }

    @Override
    public void leaveConsole(String task) throws Exception {
        final Session console = console(task);
        console.press(Session.CTRL_B, "d");
        console.end().orThrow();
        consoles.remove(task);
    }

    /** The command shows Porelo's own steps, and what the agent did once it has finished. Ctrl+C would end the agent. */
    @Override
    public void startUnattended(String task, Path checkout, String request) throws Exception {
        final StepLogWaits waits = waits(task);
        final Session start = commandLine.open(start(task).with("--prompt", request).in(checkout).within(LIMIT));
        starts.put(task, start);
        waits.during(start, () -> start.await("running " + EnvironmentIsReady.AGENT));
    }

    @Override
    public void followLog(String task) throws Exception {
        final Session start = starts.get(task);
        if (start == null) {
            throw new IllegalStateException("The start of \"" + task + "\" is gone, and its agent with it");
        }
        start.turnAway("In a second terminal");
        try (Session log = commandLine.open(
                workstation.poreloCommand("task", "logs", task, "task.log", "--follow").within(LIMIT))) {
            final long end = System.nanoTime() + LIMIT.toNanos();
            // The start ends together with its agent.
            while (start.isOpen() && log.isOpen() && System.nanoTime() < end) {
                model.requireAnswers();
                Thread.sleep(LOOK_AGAIN_MILLIS);
            }
            if (log.isOpen()) {
                log.press(Session.CTRL_C);
            }
            log.end();
        }
        // The agent may have ended because of it.
        model.requireAnswers();
        start.backTo("Back in the first terminal");
        start.end().orThrow();
        starts.remove(task);
    }

    @Override
    public void showSetup(Path checkout) throws Exception {
        commandLine.run(Command.of("cat", Setup.FILE).in(checkout)).orThrow();
    }

    @Override
    public void listTasks() throws Exception {
        commandLine.run(workstation.poreloCommand("task", "list")).orThrow();
    }

    @Override
    public void showSubtrees(Path checkout) throws Exception {
        commandLine.run(workstation.poreloCommand("task", "subtrees").in(checkout)).orThrow();
    }

    /** Closes the terminals that a stopped run leaves open. The task of a console goes on; an unattended agent ends. */
    @Override
    public void close() throws Exception {
        for (final Session session : consoles.values()) {
            session.close();
        }
        for (final Session session : starts.values()) {
            session.close();
        }
    }

    private Command start(String task) {
        return workstation.poreloCommand("task", "start", task, "--agent", EnvironmentIsReady.AGENT)
                .with(AgentModel.of(System.getenv()).options().toArray(String[]::new)).with("--clearance=deny");
    }

    /** The open console. After a resumed run there is none, and the person goes back into the task. */
    private Session console(String task) throws Exception {
        final Session open = consoles.get(task);
        if (open != null && open.isOpen()) {
            return open;
        }
        final StepLogWaits waits = waits(task);
        final Session again = commandLine.open(workstation.poreloCommand("task", "attach", task).within(LIMIT));
        consoles.put(task, again);
        waits.during(again, () -> awaitReady(task, again));
        return again;
    }

    /** Created before the command starts, so that no line of it is missed. */
    private StepLogWaits waits(String task) {
        return new StepLogWaits(workstation, workstation.container(task), Instant.now(), StepLogWaits.GRACE, model);
    }

    /** Porelo knows whether the agent takes requests, whatever its console looks like. */
    private void awaitReady(String task, Session console) throws Exception {
        final long end = System.nanoTime() + LIMIT.toNanos();
        while (!porelo.task(task).map(Porelo.Task::agentIsAtRest).orElse(false)) {
            if (!console.isOpen()) {
                console.end().orThrow();
                throw new IllegalStateException("The console of \"" + task + "\" has ended before its agent was ready");
            }
            if (System.nanoTime() > end) {
                throw new IllegalStateException("The agent of \"" + task + "\" is not ready after " + LIMIT.toMinutes()
                        + " minutes. Porelo says: " + porelo.task(task).map(Porelo.Task::activity).orElse("no such task"));
            }
            Thread.sleep(LOOK_AGAIN_MILLIS);
        }
        console.awaitQuiet(QUIET);
    }
}
