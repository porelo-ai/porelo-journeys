package org.fuin.porelo.journeys;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.ModuleKind;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** Another agent of the same plan does its work, and nobody stops it. */
@Step("the work on {issue} is done and was never stopped")
final class WorkIsNotStopped implements Module {

    /** Porelo writes a request into its log after the answer has passed. */
    private static final Duration LOG_LIMIT = Duration.ofSeconds(10);

    /** How the name begins that the planner gives the task of a deputy. */
    private static final String DEPUTY = "deputy.";

    private final Duration limit;

    WorkIsNotStopped(Duration limit) {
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
        final PlanStart.File landed = Objects.requireNonNull(work.start().issue(context.value("issue")).landed(),
                "nothing says what the work on the issue changes");
        final String text = Objects.requireNonNull(landed.text());
        final SimulatedModel model = context.reader(SimulatedModel.class);
        final ModelTraffic traffic = context.reader(ModelTraffic.class);
        return Outcome.temporary("the work has landed", () -> !work.events("WORK_LANDED", issue).isEmpty()).within(limit)
                // The planner's word alone would not show that the change has reached the forge.
                .and(Outcome.temporary(Condition.equal(landed.path() + " on the work's own branch, the only one beside main", text, () -> {
                    model.requireAnswers();
                    final Map<String, String> found = context.reader(PlanBoard.class).landed(landed);
                    return List.copyOf(found.values()).equals(List.of(text)) ? text : found.toString();
                })).within(limit))
                .and(Outcome.temporary(Condition.equal("state of the issue in the GitHub project", "Review", () -> {
                    model.requireAnswers();
                    return context.reader(PlanBoard.class).status(issue);
                })).within(limit))
                .and(Outcome.temporary(Condition.equal("stops of its tasks", List.of(), () -> work.events("TASK_STOPPED", issue))))
                // The deputy also asks the planner, and Porelo logs that in the same way, so its requests cannot be counted.
                .and(Outcome.temporary("the simulated model received exactly the requests that Porelo passed on for the other tasks",
                        () -> traffic.passedOn(work.tasks().stream().filter(task -> !task.caller().startsWith(DEPUTY))
                                .map(Porelo.Task::container).toList())
                                == model.requests().stream().filter(request -> !request.startsWith("deputy ")).count())
                        .within(limit.plus(LOG_LIMIT)))
                .and(Outcome.temporary(Condition.equal("what the tasks asked elsewhere than the simulated model", List.of(), () -> {
                    final List<String> elsewhere = new ArrayList<>();
                    for (final Porelo.Task task : work.tasks()) {
                        elsewhere.addAll(traffic.elsewhere(task.container()));
                    }
                    return elsewhere;
                })))
                .and(Outcome.temporary("every request of an agent had an answer", () -> model.missing().isEmpty()));
    }
}
