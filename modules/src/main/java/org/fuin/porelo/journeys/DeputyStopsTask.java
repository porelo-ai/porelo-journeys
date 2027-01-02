package org.fuin.porelo.journeys;

import java.time.Duration;
import java.util.List;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.ModuleKind;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** An agent makes no progress any more. The deputy reports it, and the planner stops the task and asks the person. */
@Step("the planner stops the task for {issue} on the report of the deputy")
final class DeputyStopsTask implements Module {

    private static final String DEPUTY = "deputy";

    private final Duration limit;

    DeputyStopsTask(Duration limit) {
        this.limit = limit;
    }

    @Override
    public ModuleKind kind() {
        return ModuleKind.WAIT;
    }

    @Override
    public Entry entry(Context context) {
        return Entry.none();
    }

    @Override
    public void act(Context context) {
        // Nobody acts: the person waits.
    }

    @Override
    public Outcome outcome(Context context) throws Exception {
        final PlannedWork work = new PlannedWork(context);
        final String issue = work.id(context.value("issue"));
        return Outcome.temporary(Condition.equal("who stopped the task and why", List.of("deputy STALLED"),
                        () -> work.events("TASK_STOPPED", issue).stream().map(stop -> stop.maker() + " " + stop.reason()).toList()))
                .within(limit)
                .and(Outcome.temporary("the task had shown no sign of work for longer than it may", () -> {
                    final var change = stop(work, issue).change();
                    return Integer.parseInt(change.get("measured")) > Integer.parseInt(change.get("bound"));
                }))
                .and(Outcome.temporary(Condition.equal("why the issue asks the person", List.of(DEPUTY + " STOPPED_ON_REPORT"),
                        () -> work.events("ATTENTION_RAISED", issue).stream()
                                .map(event -> event.maker() + " " + event.reason()).toList())))
                .and(Outcome.temporary("Porelo has stopped the task as well", () -> {
                    final String offer = stop(work, issue).change().get("offer");
                    final List<Porelo.Task> tasks = work.tasks().stream().filter(task -> task.caller().equals(offer)).toList();
                    return tasks.size() == 1 && !tasks.get(0).running();
                }).within(limit.plusSeconds(10)));
    }

    private static Planner.Event stop(PlannedWork work, String issue) throws Exception {
        return work.events("TASK_STOPPED", issue).get(0);
    }
}
