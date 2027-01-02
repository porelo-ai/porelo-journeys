package org.fuin.porelo.journeys;

import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person finds out that an issue waits for them, and why. */
@Step(value = "the person sees on {surface} that {issue} asks them, since its task was stopped on a report of the deputy",
        surface = WindowSurface.class)
final class SeeStoppedTask implements Module {

    static final String REASON = "its task was stopped on a report of the deputy";

    @Override
    public Entry entry(Context context) {
        return Entry.none();
    }

    @Override
    public void act(Context context) throws Exception {
        final PlannedWork work = new PlannedWork(context);
        final String issue = context.value("issue");
        context.surface(WindowSurface.class).plans().showQuestion(work.storyOf(issue), work.id(issue), REASON);
    }

    @Override
    public Outcome outcome(Context context) throws Exception {
        final PlannedWork work = new PlannedWork(context);
        final String story = work.storyOf(context.value("issue"));
        final String issue = work.id(context.value("issue"));
        return Outcome.temporary("the window asks the person about " + issue,
                () -> {
                    context.reader(SimulatedModel.class).requireAnswers();
                    return context.surface(WindowSurface.class).plans().asks(story, issue, REASON);
                });
    }
}
