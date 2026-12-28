package org.fuin.porelo.journeys;

import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person chooses the checkout on their own computer that the task is about. */
@Step(value = "the person chooses the checkout {repository} on {surface}", surface = WindowSurface.class)
final class ChooseCheckout implements Module {

    /** The project every installation has. */
    private static final String PROJECT = "Default";

    @Override
    public Entry entry(Context context) {
        return Entry.require("the window prepares a task in the project",
                () -> context.surface(WindowSurface.class).preparesTaskIn(PROJECT));
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(WindowSurface.class).chooseCheckout(context.value("repository"));
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.temporary(Condition.that("the window asks for a pull request of the checkout",
                () -> context.surface(WindowSurface.class).offersPullRequests()));
    }
}
