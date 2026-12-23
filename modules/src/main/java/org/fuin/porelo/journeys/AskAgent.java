package org.fuin.porelo.journeys;

import java.time.Duration;
import java.util.Optional;

import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** A person types a request into the agent's console, and the agent finishes its answer. */
@Step(value = "the person asks the agent of {task} on {surface}: {request}", surface = TaskSurface.class)
final class AskAgent implements Module {

    /** Changing code and testing it takes about a minute. The rest is for a slow model. */
    private static final Duration LIMIT = Duration.ofMinutes(10);

    @Override
    public Entry entry(Context context) {
        return Entry.require(Condition.equal("answer to this request", Optional.empty(), () -> answer(context)));
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(TaskSurface.class).ask(context.value("task"), context.value("request"));
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.temporary("the agent has answered", () -> answer(context).isPresent()).within(LIMIT);
    }

    private static Optional<String> answer(Context context) throws Exception {
        return context.reader(TaskContainer.class).answer(context.value("task"), context.value("request"));
    }
}
