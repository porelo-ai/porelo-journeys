package org.fuin.porelo.journeys;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person drops a comment that they do not need. */
@Step(value = "the person refuses another comment of {task} on {surface}", surface = ReviewSurface.class)
final class RefuseComment implements Module {

    private final Workstation workstation;

    RefuseComment(Workstation workstation) {
        this.workstation = workstation;
    }

    /** The entry shows that the comment still waits. */
    @Override
    public boolean repeatable() {
        return true;
    }

    @Override
    public Entry entry(Context context) {
        return Entry.require("the comment that the person does not need waits", () -> needless(context).isPresent());
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(ReviewSurface.class).refuse(
                workstation.checkout(context.result(Results.repository(context.value("task")))),
                needless(context).orElseThrow());
    }

    /** The reworded one was released before, and all others still wait. */
    @Override
    public Outcome outcome(Context context) {
        final String task = context.value("task");
        final Set<String> undecided = Results.names(context.result(Results.undecidedComments(task)));
        return Outcome.lasting("the comment no longer waits", () -> needless(context).isEmpty())
                .and(Outcome.lasting(Condition.equal("number of other comments that no longer wait", 1L, () -> {
                    final List<String> waiting = context.reader(Porelo.class).heldComments(task).stream().map(HeldComment::id)
                            .toList();
                    return undecided.stream().filter(id -> !waiting.contains(id)).count();
                })));
    }

    private static Optional<HeldComment> needless(Context context) throws Exception {
        final String id = context.result(Results.needlessComment(context.value("task")));
        return context.reader(Porelo.class).heldComments(context.value("task")).stream()
                .filter(comment -> comment.id().equals(id)).findFirst();
    }
}
