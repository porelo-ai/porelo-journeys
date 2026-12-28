package org.fuin.porelo.journeys;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.fuin.provewalk.core.Call;
import org.fuin.provewalk.core.Journey;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.RunListener;
import org.fuin.provewalk.core.Variant;
import org.fuin.provewalk.surface.cli.Command;
import org.fuin.provewalk.surface.cli.CommandFailedException;
import org.fuin.provewalk.surface.cli.CommandLine;
import org.fuin.provewalk.surface.cli.VisibleTerminal;

/** What a viewer sees around the modules: the project at the start, and what waits at the end. */
final class Scenes implements RunListener {

    @FunctionalInterface
    private interface Scene {
        void show(Call call) throws IOException, InterruptedException, CommandFailedException;
    }

    private final VisibleTerminal terminal;

    private final CommandLine commandLine;

    private final Workstation workstation;

    /** What the viewer sees after a module has passed. Most modules show enough while they act. */
    private final Map<Class<? extends Module>, Scene> scenes = Map.of(
            ExistingRepository.class, this::checkout,
            OpenPullRequest.class, this::pullRequest,
            PrivateFile.class, this::privateFile,
            AskAgent.class, this::answer,
            NewServer.class, this::allTasks,
            KeyIsOnServer.class, this::keys,
            LeaveConsole.class, this::runningTasks,
            ChangeWaitsAtGate.class, this::waitingChange);

    private List<Call> calls = List.of();

    Scenes(VisibleTerminal terminal, Workstation workstation) {
        this.terminal = terminal;
        this.commandLine = CommandLine.unrecorded().visibleIn(terminal);
        this.workstation = workstation;
    }

    @Override
    public void runStarted(String run, Journey journey, Variant variant) {
        terminal.clear();
        calls = variant.calls();
    }

    @Override
    public void modulePassed(Call call, Duration duration) {
        final Scene scene = scenes.get(call.module().getClass());
        if (scene != null) {
            play(scene, call);
        }
    }

    private void checkout(Call call) throws IOException, InterruptedException, CommandFailedException {
        show(Command.of("ls").in(workstation.checkout(value(call, "repository"))));
    }

    private void pullRequest(Call call) throws IOException, InterruptedException, CommandFailedException {
        show(Command.of("cat", Fault.FILE).in(workstation.checkout(value(call, "repository"))));
    }

    private void privateFile(Call call) throws IOException, InterruptedException, CommandFailedException {
        show(Command.of("cat", value(call, "file")).in(workstation.home()));
    }

    private void answer(Call call) throws InterruptedException {
        terminal.read();
    }

    /** Before the first server, all work runs on the PC. */
    private void allTasks(Call call) throws IOException, InterruptedException, CommandFailedException {
        show(workstation.poreloCommand("task", "list"));
    }

    /** Only the names: nobody shows a private key. */
    private void keys(Call call) throws IOException, InterruptedException, CommandFailedException {
        final String key = ".ssh/" + value(call, "key");
        show(Command.of("ls", "-l", key, key + ".pub").in(workstation.home()));
    }

    private void runningTasks(Call call) throws IOException, InterruptedException, CommandFailedException {
        // Somebody who goes on in the window sees the tasks there.
        final int next = calls.indexOf(call) + 1;
        if (next == calls.size() || calls.get(next).surface() != WindowSurface.class) {
            show(workstation.poreloCommand("task", "list"));
        }
    }

    private void waitingChange(Call call) throws IOException, InterruptedException, CommandFailedException {
        show(workstation.poreloCommand("gate", "pending"));
        // A journey can begin with this step, before the person has gone to the checkout.
        final String repository = new Porelo(workstation).task(value(call, "task")).orElseThrow().repository();
        show(Command.of("git", "status").in(workstation.checkout(repository)));
    }

    private void show(Command command) throws IOException, InterruptedException, CommandFailedException {
        commandLine.run(command).orThrow();
    }

    private static String value(Call call, String parameter) {
        return Objects.requireNonNull(call.values().get(parameter), parameter);
    }

    /** A scene that fails ends the presentation: what the viewer sees would no longer be true. */
    private static void play(Scene scene, Call call) {
        try {
            scene.show(call);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("The presentation was interrupted", ex);
        } catch (CommandFailedException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
