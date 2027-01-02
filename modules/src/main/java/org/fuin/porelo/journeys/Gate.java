package org.fuin.porelo.journeys;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.fuin.provewalk.surface.cli.CommandFailedException;

/**
 * Reads what waits at the gate from the gate's own mirror. {@code porelo gate pending} has no JSON output, and Porelo's
 * acceptance tests read the mirror in the same way.
 */
public final class Gate {

    private final Workstation workstation;

    private final Git git;

    private final SimulatedModel model;

    Gate(Workstation workstation, Git git, SimulatedModel model) {
        this.workstation = workstation;
        this.model = model;
        this.git = git;
    }

    /** The commit of a task that waits for a decision. */
    Optional<String> waiting(String repository, String task)
            throws IOException, InterruptedException, CommandFailedException {
        model.requireAnswers();
        final Path mirror = workstation.mirror(repository);
        return Files.isDirectory(mirror) ? git.ref(mirror, "refs/porelo/incoming/" + task) : Optional.empty();
    }

    /** Names of the mirrors in {@code default}. */
    List<String> mirrors() throws IOException {
        if (!Files.isDirectory(workstation.mirrors())) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(workstation.mirrors())) {
            return files.map(file -> String.valueOf(file.getFileName())).sorted().toList();
        }
    }
}
