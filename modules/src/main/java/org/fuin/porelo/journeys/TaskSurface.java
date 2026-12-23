package org.fuin.porelo.journeys;

import java.nio.file.Path;

/** Ways in which a person works with tasks. */
public interface TaskSurface {

    /** Starts a new task on the repository that is checked out in the directory, and lets the agent finish the request. */
    void start(String task, Path checkout, String request) throws Exception;
}
