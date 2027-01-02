package org.fuin.porelo.journeys;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import org.fuin.provewalk.surface.cli.Command;
import org.fuin.provewalk.surface.cli.CommandFailedException;
import org.fuin.provewalk.surface.cli.CommandLine;

/** Removes what a journey created. Everything may already be gone. */
final class Cleanup {

    /** A start of a task took up to half a minute. */
    private static final Duration CLEAR_LIMIT = Duration.ofMinutes(1);

    private static final long LOOK_AGAIN_MILLIS = 2000;

    private final Workstation workstation;

    private final Porelo porelo;

    private final Forge forge;

    private final PlanBoard board;

    private final Planner planner;

    Cleanup(Workstation workstation, Porelo porelo, Forge forge, PlanBoard board, Planner planner) {
        this.board = board;
        this.planner = planner;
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

    /**
     * Ends the work on a planned project and takes it off this account. Its tasks go first, so that nothing is written to the
     * forge any more when its repositories are put back. Porelo's planner goes on keeping the ended plan.
     *
     * @param name The address of its GitHub project and its own name.
     */
    void removePlannedProject(String name) throws Exception {
        final String[] words = name.split(" ");
        board.requireAddress(words[0]);
        final String project = words[1];
        if (Files.exists(workstation.projectFile(project))) {
            planner.end(project, board.stories());
            clearProject(project);
        }
        board.putBack(PlanStart.of(project));
    }

    void removeIssue(String name) throws IOException, InterruptedException {
        board.remove(name);
    }

    /**
     * Porelo does not clear a project while a start of a task is unfinished, as after the end of a plan that was starting one,
     * and wants that task removed by itself. The start may still go on for a moment.
     */
    private void clearProject(String project) throws Exception {
        final long end = System.nanoTime() + CLEAR_LIMIT.toNanos();
        while (true) {
            try {
                for (final Porelo.Task task : porelo.tasks()) {
                    if (task.project().equals(project)) {
                        run("task", "remove", task.container(), "--force");
                    }
                }
                run("project", "clear", project, "--yes", "--force");
                return;
            } catch (CommandFailedException ex) {
                if (System.nanoTime() > end) {
                    throw ex;
                }
                Thread.sleep(LOOK_AGAIN_MILLIS);
            }
        }
    }

    /** Porelo forgets a credential without deleting its value, so that is removed as well. */
    void removeForgeToken(String name) throws IOException, InterruptedException, CommandFailedException {
        if (porelo.allCredentials().contains(name)) {
            run("credentials", "forget", name);
        }
        final String value = "credential/" + name;
        if (porelo.credentials().contains(value)) {
            run("vault", "remove", value);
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

    /** Removes what the reader of the server has kept. */
    void removeServerKeys() throws IOException {
        Files.deleteIfExists(workstation.serverKeys());
        Files.deleteIfExists(workstation.serverPackages());
    }

    /** Takes the server out of SSH's files, and what the person had entered for it out of the window. */
    void forgetServer() throws IOException, InterruptedException {
        final Server server = new Server(workstation, "ssh");
        // Without the file nobody knows any more which address it was.
        if (server.isKnown()) {
            new KnownServers(workstation.ssh()).forget(server.address());
            new WindowSettings(workstation.windowSettings()).forgetEntered(server.address());
        }
    }

    /** Takes the machine out of the window. What was done on the machine itself stays there. */
    void removeMachine(String machine) throws IOException {
        new WindowSettings(workstation.windowSettings()).forget(machine);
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
