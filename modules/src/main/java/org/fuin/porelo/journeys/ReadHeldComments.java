package org.fuin.porelo.journeys;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person reads what the agent would like to write at the pull request. */
@Step(value = "the person reads the waiting comments of {task} on {surface}", surface = ReviewSurface.class)
final class ReadHeldComments implements Module {

    private final Workstation workstation;

    ReadHeldComments(Workstation workstation) {
        this.workstation = workstation;
    }

    /** It only looks. */
    @Override
    public boolean repeatable() {
        return true;
    }

    @Override
    public Entry entry(Context context) {
        return Entry.require("at least two comments wait", () -> comments(context).size() > 1);
    }

    @Override
    public void act(Context context) throws Exception {
        final String task = context.value("task");
        final List<HeldComment> comments = comments(context);
        final List<HeldComment> least = comments.stream().sorted(Comparator.comparingInt(ReadHeldComments::importance)).toList();
        context.saveResult(Results.needlessComment(task), least.get(0).id());
        context.saveResult(Results.undecidedComments(task), least.stream().skip(1).map(HeldComment::id)
                .collect(Collectors.joining(" ")));
        context.surface(ReviewSurface.class).readHeldComments(
                workstation.checkout(context.result(Results.repository(task))), comments);
    }

    @Override
    public Outcome outcome(Context context) throws Exception {
        return Outcome.temporary(Condition.equal("number of comments shown", comments(context).size(),
                () -> context.surface(ReviewSurface.class).shownHeldComments()));
    }

    /** The person needs what is said about the discount most, and least what is about none of the mistakes. */
    private static int importance(HeldComment comment) {
        return Fault.DISCOUNT.isAt(comment) ? 2 : Stream.of(Fault.values()).anyMatch(fault -> fault.isAt(comment)) ? 1 : 0;
    }

    private static List<HeldComment> comments(Context context) throws Exception {
        return context.reader(Porelo.class).heldComments(context.value("task"));
    }
}
