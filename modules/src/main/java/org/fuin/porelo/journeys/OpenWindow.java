package org.fuin.porelo.journeys;

import java.util.List;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person opens Porelo's window. */
@Step(value = "the person opens the window of Porelo on {surface}", surface = WindowSurface.class)
final class OpenWindow implements Module {

    private final WindowProgram window;

    OpenWindow(WindowProgram window) {
        this.window = window;
    }

    /** A window never outlives the run that opened it. */
    @Override
    public boolean repeatable() {
        return true;
    }

    @Override
    public Entry entry(Context context) {
        return Entry.require(Condition.equal("missing for the window", List.of(), window::missing));
    }

    @Override
    public void act(Context context) throws Exception {
        context.creates(PoreloProject.WINDOW, "logs");
        context.surface(WindowSurface.class).open();
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.temporary("the window shows the work", () -> context.surface(WindowSurface.class).showsWork());
    }
}
