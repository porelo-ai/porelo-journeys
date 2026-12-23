package org.fuin.porelo.journeys;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.util.Objects;
import org.fuin.provewalk.core.Call;
import org.fuin.provewalk.core.Journey;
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
        void show() throws IOException, InterruptedException, CommandFailedException;
    }

    private final VisibleTerminal terminal;

    private final CommandLine commandLine;

    private final Workstation workstation;

    Scenes(VisibleTerminal terminal, Workstation workstation) {
        this.terminal = terminal;
        this.commandLine = CommandLine.unrecorded().visibleIn(terminal);
        this.workstation = workstation;
    }

    @Override
    public void runStarted(String run, Journey journey, Variant variant) {
        terminal.clear();
    }

    @Override
    public void modulePassed(Call call, Duration duration) {
        if (call.module() instanceof ExistingRepository) {
            play(() -> commandLine.run(Command.of("ls")
                    .in(workstation.checkout(Objects.requireNonNull(call.values().get("repository"))))).orThrow());
        } else if (call.module() instanceof PrivateFile) {
            play(() -> commandLine.run(Command.of("cat", Objects.requireNonNull(call.values().get("file")))
                    .in(workstation.home())).orThrow());
        } else if (call.module() instanceof AskAgent) {
            play(terminal::read);
        } else if (call.module() instanceof LeaveConsole) {
            play(() -> commandLine.run(Command.of(workstation.porelo(), "task", "list")).orThrow());
        } else if (call.module() instanceof ChangeWaitsAtGate) {
            play(() -> {
                commandLine.run(Command.of(workstation.porelo(), "gate", "pending")).orThrow();
                commandLine.run(Command.of("git", "status")).orThrow();
            });
        }
    }

    /** A scene that fails ends the presentation: what the viewer sees would no longer be true. */
    private static void play(Scene scene) {
        try {
            scene.show();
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
