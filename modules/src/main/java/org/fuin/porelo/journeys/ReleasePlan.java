package org.fuin.porelo.journeys;

import java.time.Duration;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person releases the plan. Porelo starts its tasks from now on, and a deputy watches them for the person. */
@Step(value = "the person releases the plan with a deputy on {surface}", surface = WindowSurface.class)
final class ReleasePlan implements Module {

    private static final Duration LIMIT = Duration.ofSeconds(30);

    @Override
    public Entry entry(Context context) {
        return Entry.require(Condition.equal("state of the plan", "DRAFT", () -> new PlannedWork(context).plan().state()));
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(WindowSurface.class).plans().releaseWithDeputy();
    }

    @Override
    public Outcome outcome(Context context) {
        final PlannedWork work = new PlannedWork(context);
        return Outcome.temporary(Condition.equal("state of the plan", "RUNNING", () -> work.plan().state())).within(LIMIT)
                .and(Outcome.temporary("its deputy is switched on", () -> context.reader(Planner.class).hasDeputy(work.plan())));
    }
}
