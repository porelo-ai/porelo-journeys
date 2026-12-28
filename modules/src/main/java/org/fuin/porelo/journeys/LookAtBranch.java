package org.fuin.porelo.journeys;

import java.nio.file.Path;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person looks at the new branch among their own ones. */
@Step(value = "the person looks at the branch of {task} on {surface}", surface = ReviewSurface.class)
final class LookAtBranch implements Module {

    /** How many characters of a commit the IDE shows. */
    private static final int SHOWN = 8;

    private final Workstation workstation;

    LookAtBranch(Workstation workstation) {
        this.workstation = workstation;
    }

    /** It only looks. */
    @Override
    public boolean repeatable() {
        return true;
    }

    @Override
    public Entry entry(Context context) {
        return Entry.require("the branch " + branch(context) + " exists in the checkout",
                () -> context.reader(Git.class).branch(checkout(context), branch(context)).isPresent());
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(ReviewSurface.class).lookAtBranch(checkout(context), branch(context));
    }

    @Override
    public Outcome outcome(Context context) throws Exception {
        final Git git = context.reader(Git.class);
        return Outcome.temporary("the branches shown are those that Git names",
                        () -> context.surface(ReviewSurface.class).shownBranches()
                                .equals(git.branchNames(checkout(context))))
                .and(Outcome.temporary("the commit shown is the one that Git names for " + branch(context), () -> {
                    final String commit = git.branch(checkout(context), branch(context)).orElseThrow();
                    return context.surface(ReviewSurface.class).shownCommit().equals(commit.substring(0, SHOWN));
                }))
                .and(Outcome.lasting(Condition.equal("branch that is checked out",
                        context.findResult(Results.workingBranch(context.result(Results.repository(context.value("task")))))
                                .orElse("main"),
                        () -> git.currentBranch(checkout(context)))));
    }

    private static String branch(Context context) {
        return Review.branch(context.value("task"));
    }

    private Path checkout(Context context) {
        return workstation.checkout(context.result(Results.repository(context.value("task"))));
    }
}
