package org.fuin.porelo.journeys;

import java.time.Duration;
import java.util.List;
import org.fuin.provewalk.core.Timeline;
import org.fuin.provewalk.display.Viewer;
import org.fuin.provewalk.surface.desktop.App;

/** The window of Porelo. */
interface WindowProgram {

    /** What is not installed but needed. */
    List<String> missing();

    /** How long it may take until it shows what a person waits for. Asking the forge took at most 9 s. */
    default Duration limit() {
        return Duration.ofSeconds(60);
    }

    /** Starts it for somebody who watches. The caller ends it. */
    App start(Timeline timeline, Viewer viewer) throws Exception;
}
