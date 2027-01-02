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

    /** What answers the agents of a run: {@link #SIMULATED} or {@link #REAL}. */
    static final String MODEL = "model";

    /** The fixed answers of the simulated model. */
    static final String SIMULATED = "simulated";

    /** A real provider's model. */
    static final String REAL = "real";

    /** What the agents asked the simulated model, to compare two runs. */
    static final String MODEL_REQUESTS = "model.requests";

    /** What the agents have handed in, to compare two runs. */
    static final String MODEL_OUTCOMES = "model.outcomes";

    /** The project whose stories are planned. */
    static final String PLANNED_PROJECT = "plan.project";

    /** The plan, as the planner names it. */
    static final String PLAN = "plan.id";

    /** What has happened in each story of the plan, to compare two runs. */
    static final String PLAN_COURSE = "plan.course";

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

    /** An issue or story by its title, with the repository and the number that it got in this run. */
    static String issue(String title) {
        return "plan.issue." + title;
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

    /** The commit on {@code main} before anybody worked. */
    static String mainCommit(String repository) {
        return repository + ".mainCommit";
    }

    /** The changed file that matters most, if it is not the one of the example. */
    static String mainFile(String repository) {
        return repository + ".mainFile";
    }

    /** The branch the person works on, if it is not {@code main}. */
    static String workingBranch(String repository) {
        return repository + ".workingBranch";
    }

    /** The changes in the checkout, as Git names them, if they are not the setup that Porelo writes there. */
    static String changes(String repository) {
        return repository + ".changes";
    }

    /** The comment that the person has reworded, with its place. */
    static String rewordedComment(String task) {
        return task + ".rewordedComment";
    }

    /** The names of all comments besides the needless one. */
    static String undecidedComments(String task) {
        return task + ".undecidedComments";
    }

    /** The comment that the person does not need. */
    static String needlessComment(String task) {
        return task + ".needlessComment";
    }
}
