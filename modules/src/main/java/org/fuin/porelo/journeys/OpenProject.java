package org.fuin.porelo.journeys;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person opens their own checkout in the IDE. */
@Step(value = "the person opens {repository} on {surface}", surface = ReviewSurface.class)
final class OpenProject implements Module {

    private final Workstation workstation;

    private final IdeProgram ide;

    OpenProject(Workstation workstation, IdeProgram ide) {
        this.workstation = workstation;
        this.ide = ide;
    }

    /** An IDE never outlives the run that opened it. */
    @Override
    public boolean repeatable() {
        return true;
    }

    @Override
    public Entry entry(Context context) {
        return Entry.require("the checkout exists", () -> Files.isDirectory(checkout(context)))
                .and(Condition.equal("missing for the IDE", List.of(), ide::missing));
    }

    @Override
    public void act(Context context) throws Exception {
        final String repository = context.value("repository");
        context.creates(PoreloProject.IDE, repository);
        if (Files.notExists(workstation.ideSettings(repository))) {
            context.creates(PoreloProject.IDE_SETTINGS, repository);
        }
        context.surface(ReviewSurface.class).openProject(checkout(context));
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.temporary("the project is open, and no question waits",
                        () -> context.surface(ReviewSurface.class).projectIsOpen())
                .and(Outcome.lasting(Condition.equal("changes in the checkout",
                        context.findResult(Results.changes(context.value("repository"))).orElse(StartedTask.SETUP_ADDED),
                        () -> context.reader(Git.class).changes(checkout(context)))));
    }

    private Path checkout(Context context) {
        return workstation.checkout(context.value("repository"));
    }
}
