package org.fuin.porelo.journeys;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person chooses three repositories for one task. */
@Step(value = "the person chooses the repositories {first}, {second} and {third} on {surface}", surface = WindowSurface.class)
final class ChooseRepositories implements Module {

    @Override
    public Entry entry(Context context) {
        return Entry.require(Condition.equal("chosen repositories", Set.of(),
                () -> context.surface(WindowSurface.class).chosenRepositories()));
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(WindowSurface.class).chooseRepositories(repositories(context));
        context.saveResult(Results.CHOSEN, String.join(" ", repositories(context)));
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.temporary(Condition.equal("chosen repositories", new TreeSet<>(repositories(context)),
                () -> context.surface(WindowSurface.class).chosenRepositories()));
    }

    private static List<String> repositories(Context context) {
        return List.of(context.value("first"), context.value("second"), context.value("third"));
    }
}
