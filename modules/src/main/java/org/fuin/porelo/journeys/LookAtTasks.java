package org.fuin.porelo.journeys;

import java.util.Set;
import java.util.TreeSet;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person sees in the window every task of this PC, wherever it was started. */
@Step(value = "the person looks at the tasks of this computer on {surface}", surface = WindowSurface.class)
final class LookAtTasks implements Module {

    @Override
    public Entry entry(Context context) {
        return Entry.require("there is a task", () -> !tasks(context).isEmpty());
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(WindowSurface.class).showTasks();
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.temporary(Condition.that("the window lists exactly the tasks that Porelo has",
                () -> context.surface(WindowSurface.class).shownTasks().equals(tasks(context))));
    }

    private static Set<String> tasks(Context context) throws Exception {
        final Set<String> names = new TreeSet<>();
        context.reader(Porelo.class).tasks().forEach(task -> names.add(Workstation.shortName(task.container())));
        return names;
    }
}
