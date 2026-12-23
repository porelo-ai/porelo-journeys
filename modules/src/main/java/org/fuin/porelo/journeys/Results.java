package org.fuin.porelo.journeys;

/** Names of the results that modules pass on. */
final class Results {

    /** How Claude Code is signed in on the PC, in the words of the journey. */
    static final String SIGN_IN = "claude.signIn";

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

    /** The commit of a task that was seen waiting at the gate. */
    static String waitingCommit(String task) {
        return task + ".waitingCommit";
    }
}
