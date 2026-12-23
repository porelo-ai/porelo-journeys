package org.fuin.porelo.journeys;

/** Names of the results that modules pass on. */
final class Results {

    private Results() {
    }

    /** The commit a repository starts with. */
    static String initialCommit(String repository) {
        return repository + ".initialCommit";
    }

    /** The repository a task works on. */
    static String repository(String task) {
        return task + ".repository";
    }

    /** The change the agent of a task delivered. */
    static String change(String task) {
        return task + ".change";
    }

    /** The commit the agent of a task delivered. */
    static String deliveredCommit(String task) {
        return task + ".deliveredCommit";
    }
}
