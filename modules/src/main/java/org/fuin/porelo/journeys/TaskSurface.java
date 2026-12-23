package org.fuin.porelo.journeys;

import java.nio.file.Path;

/** Ways in which a person works with tasks. */
public interface TaskSurface {

    /**
     * Starts a new task on a repository that Porelo sees for the first time, accepts the setup it proposes, and lets the
     * agent finish the request.
     *
     * @param checkout Where the repository is checked out.
     */
    void start(String task, Path checkout, String request) throws Exception;
}
