package org.fuin.porelo.journeys;

import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person chooses what an agent shall review. The window finds the pull request by the branch of the checkout. */
@Step(value = "the person chooses the pull request {title} of {repository} on {surface}", surface = WindowSurface.class)
final class ChoosePullRequest implements Module {

    @Override
    public Entry entry(Context context) {
        return Entry.require("the window asks for a pull request of the checkout",
                () -> context.surface(WindowSurface.class).offersPullRequests());
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(WindowSurface.class).choosePullRequest(context.value("title"));
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.temporary(Condition.equal("pull request that is chosen", context.value("title"),
                        () -> context.surface(WindowSurface.class).chosenPullRequest()))
                .and(Outcome.temporary("what the agent writes and changes waits for the person",
                        () -> context.surface(WindowSurface.class).reviewIsGuarded()));
    }
}
