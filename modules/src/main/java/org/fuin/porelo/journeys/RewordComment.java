package org.fuin.porelo.journeys;

import java.util.List;
import java.util.stream.Stream;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person says in their own words what the agent has found. */
@Step(value = "the person rewords the comment about the {mistake} of {task} as {text} on {surface}",
        surface = ReviewSurface.class)
final class RewordComment implements Module {

    private final Workstation workstation;

    RewordComment(Workstation workstation) {
        this.workstation = workstation;
    }

    /** The same text a second time changes nothing. */
    @Override
    public boolean repeatable() {
        return true;
    }

    @Override
    public Entry entry(Context context) {
        return Entry.require("a comment about the " + context.value("mistake") + " waits",
                () -> about(context).findFirst().isPresent());
    }

    @Override
    public void act(Context context) throws Exception {
        final String task = context.value("task");
        final HeldComment comment = about(context).findFirst().orElseThrow();
        context.saveResult(Results.rewordedComment(task),
                HeldComment.shown(comment.path(), comment.endLine(), context.value("text")));
        context.surface(ReviewSurface.class).reword(
                workstation.checkout(context.result(Results.repository(task))), comment, context.value("text"));
    }

    @Override
    public Outcome outcome(Context context) {
        final String text = context.value("text");
        final Fault fault = Fault.named(context.value("mistake"));
        return Outcome.temporary(Condition.equal("waiting comments that the person has changed", List.of(text),
                () -> context.reader(Porelo.class).heldComments(context.value("task")).stream()
                        .filter(HeldComment::edited)
                        .map(comment -> fault.isAt(comment) ? comment.text() : "another one: " + comment.shown()).toList()));
    }

    private static Stream<HeldComment> about(Context context) throws Exception {
        final Fault fault = Fault.named(context.value("mistake"));
        return context.reader(Porelo.class).heldComments(context.value("task")).stream().filter(fault::isAt);
    }
}
