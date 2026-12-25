package org.fuin.porelo.journeys;

import java.nio.file.Path;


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
     * Starts a new task in which the agent finishes a request on its own. It returns as soon as the agent works.
     *
     * @param checkout Where the repository is checked out.
     */
    void startUnattended(String task, Path checkout, String request) throws Exception;

    /**
     * Follows in a second terminal what the agent of an unattended task writes, and then looks at the result in the
     * first one.
     */
    void followLog(String task) throws Exception;

    /**
     * Shows the setup that Porelo has written for a repository.
     *
     * @param checkout Where the repository is checked out.
     */
    void showSetup(Path checkout) throws Exception;

    /** Shows all tasks of this PC. */
    void listTasks() throws Exception;

    /** Shows which repositories a checkout is made of. */
    void showSubtrees(Path checkout) throws Exception;
}
