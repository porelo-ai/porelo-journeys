package org.fuin.porelo.journeys;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.fuin.provewalk.core.Timeline;
import org.fuin.provewalk.display.Viewer;
import org.fuin.provewalk.surface.desktop.App;
import org.fuin.provewalk.surface.desktop.RunningApp;

/**
 * The window as it is installed on the PC.
 *
 * @param places Library that tells where something is in the window. It belongs to Provewalk and is only used here.
 * @param directory Receives logs of the latest start.
 * @param screenshots Receives pictures of the screen.
 */
record ControlTower(Path places, Path directory, Path screenshots) implements WindowProgram {

    private static final String PROGRAM = "porelo-frontend";

    private static final String SERVICES = "systemd-run";

    /** Podman lets a program into a container only from a session of the service manager, as a desktop starts its programs. */
    private static final List<String> COMMAND = List.of(SERVICES, "--user", "--scope", "--quiet", PROGRAM);

    static ControlTower on(Workstation workstation) {
        return new ControlTower(workstation.cache().resolve("atk-place.so"), workstation.window(),
                workstation.cache().resolve("screenshots"));
    }

    @Override
    public List<String> missing() {
        final List<String> missing = new ArrayList<>();
        if (Files.notExists(places)) {
            missing.add(places.toString());
        }
        final List<String> programs = new ArrayList<>(RunningApp.programs());
        programs.add(SERVICES);
        programs.add(PROGRAM);
        programs.stream().filter(program -> !Workstation.isInstalled(program)).forEach(missing::add);
        return missing;
    }

    @Override
    public App start(Timeline timeline, Viewer viewer) throws Exception {
        return new App(RunningApp.start(COMMAND, places, directory, timeline, viewer), timeline, screenshots, viewer);
    }
}
