package org.fuin.porelo.journeys;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import org.fuin.provewalk.core.Timeline;
import org.fuin.provewalk.display.Viewer;
import org.fuin.provewalk.surface.desktop.App;

/** The browser of the person. */
interface BrowserProgram {

    /** What is not installed but needed. */
    List<String> missing();

    /** How long it may take until it shows a page. A first start took 6 s. */
    default Duration limit() {
        return Duration.ofSeconds(60);
    }

    /** Starts it with a page for somebody who watches. The caller ends it. */
    App start(URI page, Timeline timeline, Viewer viewer) throws Exception;
}
