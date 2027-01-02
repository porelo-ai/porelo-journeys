package org.fuin.porelo.journeys;

import java.util.List;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person reads in the report of the plan which task was stopped, and why. */
@Step(value = "the person reads in the plan's report on {surface} why the task for {issue} was stopped", surface = WindowSurface.class)
final class ReadPlanReport implements Module {

    /** What the deputy gives as its reason. The simulated model's answers say it. */
    static final String REASON = "No sign of work any more; it may hang in a command.";

    @Override
    public Entry entry(Context context) {
        return Entry.none();
    }

    @Override
    public void act(Context context) throws Exception {
        final PlannedWork work = new PlannedWork(context);
        context.surface(WindowSurface.class).plans().openReport();
        context.saveResult(Results.PLAN_COURSE, String.join("\n", context.reader(Planner.class).course(work.plan(), work.stories())));
        context.saveResult(Results.MODEL_REQUESTS, String.join("\n", context.reader(SimulatedModel.class).requests()));
    }

    @Override
    public Outcome outcome(Context context) throws Exception {
        final PlannedWork work = new PlannedWork(context);
        final String issue = work.id(context.value("issue"));
        final String story = work.storyOf(context.value("issue"));
        return Outcome.temporary("the report names one stopped task, the one for " + issue + ", with the reason of the deputy", () -> {
            context.reader(SimulatedModel.class).requireAnswers();
            final List<String> stopped = context.surface(WindowSurface.class).plans().stoppedTasks();
            return stopped.size() == 1 && stopped.get(0).contains(story + " · " + issue)
                    && stopped.get(0).contains(REASON);
        }).and(Outcome.temporary("every request of an agent had an answer",
                () -> context.reader(SimulatedModel.class).missing().isEmpty()));
    }
}
