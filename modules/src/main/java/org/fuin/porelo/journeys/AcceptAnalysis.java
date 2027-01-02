package org.fuin.porelo.journeys;

import java.time.Duration;
import java.util.List;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person accepts what the agent worked out. It is written into the issues, and the plan can be released. */
@Step(value = "the person accepts the analysis on {surface}", surface = WindowSurface.class)
final class AcceptAnalysis implements Module {

    /** The planner read the changed issues within seconds. */
    private static final Duration LIMIT = Duration.ofMinutes(2);

    @Override
    public Entry entry(Context context) {
        return Entry.require(Condition.equal("state of the analysis", "READY", () -> AnalyzePlan.state(context)));
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(WindowSurface.class).plans().acceptAnalysis();
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.temporary(Condition.equal("state of the analysis", "ACCEPTED", () -> AnalyzePlan.state(context)))
                .and(Outcome.temporary(Condition.equal("what keeps the plan from its release", List.of(),
                        () -> context.reader(Planner.class).draft(new PlannedWork(context).plan()).checks())).within(LIMIT));
    }
}
