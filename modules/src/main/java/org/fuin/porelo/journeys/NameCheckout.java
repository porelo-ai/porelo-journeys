package org.fuin.porelo.journeys;

import java.nio.file.Files;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person names the directory that will hold the chosen repositories. */
@Step(value = "the person names the new checkout {checkout} on {surface}", surface = WindowSurface.class)
final class NameCheckout implements Module {

    private final Workstation workstation;

    NameCheckout(Workstation workstation) {
        this.workstation = workstation;
    }

    /** Porelo keeps the gate of a repository that was removed, and refuses its name. */
    @Override
    public Entry entry(Context context) {
        final String checkout = context.value("checkout");
        return Entry.require("there is no such checkout", () -> Files.notExists(workstation.newCheckout(checkout)))
                .and(Condition.that("the gate knows no repository with this name",
                        () -> Files.notExists(workstation.mirror(checkout))));
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(WindowSurface.class).nameCheckout(context.value("checkout"));
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.temporary(Condition.equal("name of the new checkout", context.value("checkout"),
                () -> context.surface(WindowSurface.class).checkoutName()));
    }
}
