package org.fuin.porelo.journeys;

import java.nio.file.Path;

import org.fuin.provewalk.core.Reading;

/** Ways in which a person works with an agent in a task. */
public interface TaskSurface {

    /**
     * Starts a new task on a repository that Porelo sees for the first time, accepts the setup it proposes, and waits
     * until the agent's console is ready. It stays open.
     *
     * @param checkout Where the repository is checked out.
     */
    void openConsole(String task, Path checkout) throws Exception;

    /** Gives the agent a request in its console. It returns before the agent has answered. */
    void ask(String task, String request) throws Exception;

    /** Leaves the console. The task goes on. */
    void leaveConsole(String task) throws Exception;

    /**
     * Starts a new task in which the agent finishes a request on its own, and leaves it alone as soon as the agent
     * works.
     *
     * @param checkout Where the repository is checked out.
     */
    void startUnattended(String task, Path checkout, String request) throws Exception;

    /**
     * Follows what the agent writes.
     *
     * @param finished Whether the person has seen enough.
     */
    void followLog(String task, Reading<Boolean> finished) throws Exception;
}
