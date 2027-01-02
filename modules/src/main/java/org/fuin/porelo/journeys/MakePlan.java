package org.fuin.porelo.journeys;

import java.util.List;
import java.util.stream.Stream;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person makes a plan of two stories. It is a draft, and nothing runs yet. */
@Step(value = "the person makes a plan of the stories {first} and {second} on {surface}", surface = WindowSurface.class)
final class MakePlan implements Module {

    @Override
    public Entry entry(Context context) {
        return Entry.require(Condition.equal("plans of the project", List.of(), () -> new PlannedWork(context).plans()));
    }

    @Override
    public void act(Context context) throws Exception {
        final PlannedWork work = new PlannedWork(context);
        context.surface(WindowSurface.class).plans().makeDraft(work.project(),
                stories(context).map(work::id).toList());
        context.saveResult(Results.PLAN, onlyPlan(work).id());
    }

    @Override
    public Outcome outcome(Context context) throws Exception {
        final PlannedWork work = new PlannedWork(context);
        final PlanStart start = work.start();
        final List<String> issues = stories(context).map(title -> work.id(start.issueOf(title).title())).sorted().toList();
        return Outcome.temporary(Condition.equal("state of the plan", "DRAFT", () -> onlyPlan(work).state()))
                .and(Outcome.temporary(Condition.equal("issues of the plan", issues,
                        () -> context.reader(Planner.class).draft(onlyPlan(work)).issues())))
                .and(Outcome.temporary(Condition.equal("tasks of the project", List.of(), work::tasks)));
    }

    private static Planner.Plan onlyPlan(PlannedWork work) throws Exception {
        final List<Planner.Plan> plans = work.plans();
        if (plans.size() != 1) {
            throw new IllegalStateException("The planner has " + plans.size() + " plans instead of one: " + plans);
        }
        return plans.get(0);
    }

    private static Stream<String> stories(Context context) {
        return Stream.of(context.value("first"), context.value("second"));
    }
}
