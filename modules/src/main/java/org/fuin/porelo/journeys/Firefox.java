package org.fuin.porelo.journeys;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.fuin.provewalk.core.Timeline;
import org.fuin.provewalk.display.Viewer;
import org.fuin.provewalk.surface.desktop.App;
import org.fuin.provewalk.surface.desktop.RunningApp;

/**
 * Firefox as it is installed on the PC, with a profile of its own.
 *
 * @param directory Receives the profile, and the logs of the latest start.
 * @param screenshots Receives pictures of the screen.
 */
record Firefox(Path directory, Path screenshots) implements BrowserProgram {

    /** Ubuntu's Firefox is a snap. Its command needs the session of the desktop, which the run replaces by its own. */
    private static final Path IN_SNAP = Path.of("/snap/firefox/current/usr/lib/firefox/firefox");

    private static final String PROGRAM = "firefox";

    static Firefox on(Workstation workstation) {
        return new Firefox(workstation.browser(), workstation.cache().resolve("screenshots"));
    }

    @Override
    public List<String> missing() {
        final List<String> programs = new ArrayList<>(RunningApp.programs());
        if (!Files.isExecutable(IN_SNAP)) {
            programs.add(PROGRAM);
        }
        return programs.stream().filter(program -> !Workstation.isInstalled(program)).toList();
    }

    /** It tells what a page shows only if it is asked to when it starts. */
    @Override
    public App start(URI page, Timeline timeline, Viewer viewer) throws Exception {
        final Path profile = Files.createDirectories(directory.resolve("profile"));
        return new App(RunningApp.start(List.of("env", "GNOME_ACCESSIBILITY=1", "MOZ_ENABLE_WAYLAND=0",
                Files.isExecutable(IN_SNAP) ? IN_SNAP.toString() : PROGRAM, "--no-remote", "--profile", profile.toString(),
                "--width", "1920", "--height", "900", page.toString()), directory.resolve("run"), timeline, viewer),
                timeline, screenshots, viewer);
    }
}
