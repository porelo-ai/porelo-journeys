package org.fuin.porelo.journeys;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.fuin.provewalk.core.Timeline;
import org.fuin.provewalk.display.Viewer;
import org.fuin.provewalk.surface.desktop.App;

/** The window of Porelo. */
interface WindowProgram {

    /** What is not installed but needed. */
    List<String> missing();

    /** What is not installed but needed to paste into it. */
    List<String> missingForPasting();

    /** How long it may take until it shows what a person waits for. Asking the forge took at most 9 s. */
    default Duration limit() {
        return Duration.ofSeconds(60);
    }

    /** How long it may take until an agent that has been asked for a change hands it in. */
    default Duration changeLimit() {
        return Duration.ofMinutes(5);
    }

    /** The model that the person types for the agent, if not the one the window proposes. */
    default Optional<String> model() {
        return AgentModel.named(System.getenv());
    }

    /** Starts it for somebody who watches. The caller ends it. */
    App start(Timeline timeline, Viewer viewer) throws Exception;
}
