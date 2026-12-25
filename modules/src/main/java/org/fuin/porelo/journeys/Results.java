package org.fuin.porelo.journeys;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Names of the results that modules pass on. */
final class Results {

    /** How Claude Code is signed in on the PC, in the words of the journey. */
    static final String SIGN_IN = "claude.signIn";

    /** The repositories chosen in a window, by name. */
    static final String CHOSEN = "window.chosen";

    private Results() {
    }

    /** The directories of a task's checkout that holds several repositories. A task of one repository has none. */
    static String directories(String task) {
        return task + ".directories";
    }

    /** The single names of a result that holds several. */
    static Set<String> names(String result) {
        return new TreeSet<>(List.of(result.split(" ")));
    }

    /** The commit a repository starts with. */
    static String initialCommit(String repository) {
        return repository + ".initialCommit";
    }

    /** The commit of a task that the person has read. */
    static String reviewedCommit(String task) {
        return task + ".reviewedCommit";
    }

    /** The repository a task works on. */
    static String repository(String task) {
        return task + ".repository";
    }
}
