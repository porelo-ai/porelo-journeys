package org.fuin.porelo.journeys;

import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import org.fuin.provewalk.core.Reading;
import org.fuin.provewalk.surface.cli.Command;
import org.fuin.provewalk.surface.cli.CommandLine;
import org.fuin.provewalk.surface.cli.Session;

/** Works with an agent on the command line. */
final class CliTasks implements TaskSurface {

    /** Enough for the requests of the journeys, and inexpensive. */
    static final String MODEL = "claude-haiku-5-5";

    /** Building the task image takes about two minutes. The rest is for a slow machine or connection. */
    private static final Duration LIMIT = Duration.ofMinutes(15);

    /** The last line of Claude Code's console, which it writes once it takes requests. */
    private static final String READY = "bypass permissions on";

    private static final Duration QUIET = Duration.ofSeconds(1);

    private static final long LOOK_AGAIN_MILLIS = 1000;

    private final CommandLine commandLine;

    private final Workstation workstation;

    private final Map<String, Session> consoles = new HashMap<>();

    CliTasks(CommandLine commandLine, Workstation workstation) {
        this.commandLine = commandLine;
        this.workstation = workstation;
    }

    /** A person may leave out the model. Unexpected connections are blocked without asking. */
    @Override
    public void openConsole(String task, Path checkout) throws Exception {
        final Session console = commandLine.open(start(task).in(checkout).within(LIMIT));
        consoles.put(task, console);
        console.await("start in 'default'? [Y/n]");
        console.type("y");
        awaitReady(console);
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

    /** Porelo shows its work until the agent has finished. Ctrl+C gives the terminal back, and the agent goes on. */
    @Override
    public void startUnattended(String task, Path checkout, String request) throws Exception {
        try (Session start = commandLine.open(start(task, "--prompt", request).in(checkout).within(LIMIT))) {
            start.await("running " + EnvironmentIsReady.AGENT);
            start.press(Session.CTRL_C);
            start.end();
        }
    }

    @Override
    public void followLog(String task, Reading<Boolean> finished) throws Exception {
        try (Session log = commandLine.open(
                Command.of(workstation.porelo(), "task", "logs", task, "task.log", "--follow").within(LIMIT))) {
            final long end = System.nanoTime() + LIMIT.toNanos();
            while (!finished.read() && log.isOpen() && System.nanoTime() < end) {
                Thread.sleep(LOOK_AGAIN_MILLIS);
            }
            if (log.isOpen()) {
                log.press(Session.CTRL_C);
            }
            log.end();
        }
    }

    private Command start(String task, String... more) {
        final String[] words = new String[9 + more.length];
        System.arraycopy(new String[] {workstation.porelo(), "task", "start", task, "--agent", EnvironmentIsReady.AGENT,
            "--model", MODEL, "--clearance=deny"}, 0, words, 0, 9);
        System.arraycopy(more, 0, words, 9, more.length);
        return Command.of(words);
    }

    /** The open console. After a resumed run there is none, and the person goes back into the task. */
    private Session console(String task) throws Exception {
        final Session open = consoles.get(task);
        if (open != null && open.isOpen()) {
            return open;
        }
        final Session again = commandLine.open(Command.of(workstation.porelo(), "task", "attach", task).within(LIMIT));
        consoles.put(task, again);
        awaitReady(again);
        return again;
    }

    private static void awaitReady(Session console) throws Exception {
        console.await(READY);
        console.awaitQuiet(QUIET);
    }
}
