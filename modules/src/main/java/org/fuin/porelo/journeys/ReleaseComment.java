package org.fuin.porelo.journeys;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person lets exactly the comment go out that they have reworded. */
@Step(value = "the person releases the reworded comment of {task} on {surface}", surface = ReviewSurface.class)
final class ReleaseComment implements Module {

    private final Workstation workstation;

    /** How long the forge may need until it shows something new. */
    private final Duration limit;

    ReleaseComment(Workstation workstation, Duration limit) {
        this.limit = limit;
        this.workstation = workstation;
    }

    /** The entry shows that the comment has not gone out yet. */
    @Override
    public boolean repeatable() {
        return true;
    }

    @Override
    public Entry entry(Context context) {
        return Entry.require("the reworded comment waits", () -> reworded(context).isPresent())
                .and(Condition.equal("comments at the pull request", List.of(),
                        () -> PullRequests.comments(context, checkout(context))));
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(ReviewSurface.class).release(checkout(context), reworded(context).orElseThrow());
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.lasting(Condition.equal("comments at the pull request",
                        List.of(context.result(Results.rewordedComment(context.value("task")))),
                        () -> PullRequests.comments(context, checkout(context)))).within(limit)
                .and(Outcome.lasting("the comment no longer waits", () -> reworded(context).isEmpty()));
    }

    private static Optional<HeldComment> reworded(Context context) throws Exception {
        final String shown = context.result(Results.rewordedComment(context.value("task")));
        return context.reader(Porelo.class).heldComments(context.value("task")).stream()
                .filter(comment -> comment.shown().equals(shown)).findFirst();
    }

    private Path checkout(Context context) {
        return workstation.checkout(context.result(Results.repository(context.value("task"))));
    }
}
