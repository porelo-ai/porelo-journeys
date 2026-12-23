package org.fuin.porelo.journeys;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.fuin.provewalk.core.Timeline;
import org.fuin.provewalk.surface.intellij.Ide;
import org.fuin.provewalk.surface.intellij.IdeInstallation;
import org.fuin.provewalk.surface.intellij.RunningIde;
import org.fuin.provewalk.surface.intellij.Viewer;

/**
 * IntelliJ IDEA as it is installed on the PC, with a configuration of its own for every start.
 *
 * @param installation The IDE.
 * @param plugin ZIP file of Porelo's plugin.
 * @param directory Receives configuration, caches, and logs of the latest start.
 * @param screenshots Receives pictures of the screen.
 */
record IntelliJ(IdeInstallation installation, Path plugin, Path directory, Path screenshots) implements IdeProgram {

    /** The list of changed files needs little room, so that the difference gets the rest. */
    private static final Map<String, String> REMEMBERED = Map.of("porelo.review.split", "0.15");

    static IntelliJ on(Workstation workstation) {
        return new IntelliJ(new IdeInstallation(Path.of("/opt/idea")), workstation.cache().resolve("porelo-intellij.zip"),
                workstation.ide(), workstation.cache().resolve("screenshots"));
    }

    @Override
    public List<String> missing() {
        final List<String> missing = new ArrayList<>();
        installation.missing().map(Path::toString).ifPresent(missing::add);
        if (Files.notExists(plugin)) {
            missing.add(plugin.toString());
        }
        RunningIde.programs().stream().filter(program -> !isInstalled(program)).forEach(missing::add);
        return missing;
    }

    @Override
    public Ide start(Path project, Timeline timeline, Viewer viewer) throws Exception {
        return new Ide(RunningIde.start(installation, List.of(plugin), REMEMBERED, project, directory, timeline, viewer), timeline,
                screenshots, viewer);
    }

    private static boolean isInstalled(String program) {
        return Stream.of(Optional.ofNullable(System.getenv("PATH")).orElse("").split(":"))
                .anyMatch(directory -> Files.isExecutable(Path.of(directory, program)));
    }
}
