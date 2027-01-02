package org.fuin.porelo.journeys;

import java.time.Duration;
import java.util.List;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person lets an agent work out how each issue of the plan is built. */
@Step(value = "the person lets an agent analyze the plan on {surface}", surface = WindowSurface.class)
final class AnalyzePlan implements Module {

    /** The simulated agent was ready after 50 s, most of which is the start of its task. */
    private static final Duration LIMIT = Duration.ofMinutes(5);

    @Override
    public Entry entry(Context context) {
        return Entry.require(Condition.equal("state of the analysis", "MADE", () -> state(context)));
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(WindowSurface.class).plans().startAnalysis();
    }

    @Override
    public Outcome outcome(Context context) throws Exception {
        final PlannedWork work = new PlannedWork(context);
        final List<String> issues = work.start().issues().stream().filter(issue -> issue.story() != null)
                .map(issue -> work.id(issue.title())).sorted().toList();
        return Outcome.temporary(Condition.equal("state of the analysis", "READY", () -> {
            context.reader(SimulatedModel.class).requireAnswers();
            return state(context);
        })).within(LIMIT)
                .and(Outcome.temporary(Condition.equal("issues that the analysis has a plan for", issues,
                        () -> context.reader(Planner.class).analyzed(work.project(), analysis(context)))));
    }

    static String state(Context context) throws Exception {
        return context.reader(Planner.class).analysis(context.result(Results.PLANNED_PROJECT), analysis(context));
    }

    private static String analysis(Context context) throws Exception {
        return context.reader(Planner.class).draft(new PlannedWork(context).plan()).analysis();
    }
}
