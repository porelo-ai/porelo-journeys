package org.fuin.porelo.journeys;

import java.time.Duration;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** A person watches what an unattended agent does. */
@Step(value = "the person follows the log of {task} in a second terminal on {surface} until the agent has finished",
        surface = TaskSurface.class)
final class FollowLog implements Module {

    /** Porelo says so only after the log has been quiet for a while. */
    private static final Duration LIMIT = Duration.ofMinutes(1);

    @Override
    public Entry entry(Context context) {
        return Entry.none();
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(TaskSurface.class).followLog(context.value("task"));
    }

    @Override
    public Outcome outcome(Context context) {
        final Porelo porelo = context.reader(Porelo.class);
        return Outcome.temporary("the agent has finished",
                        () -> porelo.task(context.value("task")).filter(Porelo.Task::agentHasFinished).isPresent())
                .within(LIMIT);
    }
}
