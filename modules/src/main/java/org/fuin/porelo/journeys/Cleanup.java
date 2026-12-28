package org.fuin.porelo.journeys;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import org.fuin.provewalk.surface.cli.CommandFailedException;
import org.fuin.provewalk.surface.cli.CommandLine;

/** Removes what a journey created. Everything may already be gone. */
final class Cleanup {

    private final Workstation workstation;

    private final Porelo porelo;

    private final Forge forge;

    Cleanup(Workstation workstation, Porelo porelo, Forge forge) {
        this.forge = forge;
        this.workstation = workstation;
        this.porelo = porelo;
    }

    void removeTask(String task) throws IOException, InterruptedException, CommandFailedException {
        if (porelo.task(task).isPresent()) {
            // What waits at the gate would otherwise keep the task.
            run("task", "remove", workstation.container(task), "--force");
        }
    }

    /** Porelo keeps the mirror when a repository is removed, so it is deleted here. */
    void removeRepository(String repository) throws IOException, InterruptedException, CommandFailedException {
        if (porelo.repositories().contains(repository)) {
            run("project", Workstation.PROJECT, "remove", repository);
        }
        delete(workstation.mirror(repository));
    }

    void removeIde() throws IOException {
        delete(workstation.ide());
    }

    void removeBrowser() throws IOException {
        delete(workstation.browser());
    }

    void removeWindow() throws IOException {
        delete(workstation.window());
    }

    void removeNewCheckout(String name) throws IOException {
        delete(workstation.newCheckout(name));
    }

    void removeIdeSettings(String repository) throws IOException {
        delete(workstation.ideSettings(repository));
    }

    void removeCheckout(String repository) throws IOException {
        delete(workstation.checkout(repository));
    }

    void removePrivateFile(String file) throws IOException {
        Files.deleteIfExists(workstation.home().resolve(file));
    }

    void removeOrigin(String repository) throws IOException {
        delete(workstation.origin(repository));
    }

    void removeForgeRepository(String repository) throws IOException, InterruptedException {
        forge.delete(repository);
    }

    private void run(String... arguments) throws IOException, InterruptedException, CommandFailedException {
        CommandLine.unrecorded().run(workstation.poreloCommand(arguments)).orThrow();
    }

    /** Deletes a directory with its content. Links are deleted, not followed. */
    private static void delete(Path directory) throws IOException {
        if (!Files.exists(directory, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        final List<Path> all;
        try (Stream<Path> files = Files.walk(directory)) {
            all = files.sorted(Comparator.reverseOrder()).toList();
        }
        for (final Path file : all) {
            Files.delete(file);
        }
    }
}
