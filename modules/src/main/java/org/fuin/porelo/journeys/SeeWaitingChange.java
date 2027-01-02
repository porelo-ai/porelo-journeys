package org.fuin.porelo.journeys;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person sees in the window that the work on several repositories waits for them. Git says what waits. */
@Step(value = "the person sees on {surface} that the change of {task} waits at the gate", surface = WindowSurface.class)
final class SeeWaitingChange implements Module {

    private final Workstation workstation;

    SeeWaitingChange(Workstation workstation) {
        this.workstation = workstation;
    }

    @Override
    public Entry entry(Context context) {
        final String task = context.value("task");
        return Entry.require("Porelo has the task", () -> context.reader(Porelo.class).task(task).isPresent());
    }

    /** The agent may still be at work, so the person waits in front of the window. */
    @Override
    public void act(Context context) throws Exception {
        final String task = context.value("task");
        context.surface(WindowSurface.class).showWaiting(task);
        SimulatedCourse.await(context, task);
        if (context.reader(SimulatedModel.class).isChosen()) {
            SimulatedCourse.save(context, List.of(SimulatedCourse.files(context, task, workstation.mirror(task),
                    waiting(context, task).orElseThrow())));
        }
    }

    /** The request is about the README of every repository. */
    @Override
    public Outcome outcome(Context context) throws Exception {
        final String task = context.value("task");
        final Path mirror = workstation.mirror(task);
        final Path checkout = workstation.newCheckout(task);
        final Git git = context.reader(Git.class);
        final String initial = git.head(checkout);
        final Set<String> readmes = Results.names(context.result(Results.directories(task))).stream()
                .map(directory -> directory + "/README.md").collect(Collectors.toSet());
        return SimulatedCourse.complete(context, task, Outcome.temporary("the window says that a commit waits",
                        () -> context.surface(WindowSurface.class).showsWaiting(task))
                .and(Outcome.temporary("the waiting commit builds on the checkout",
                        () -> git.descends(mirror, initial, waiting(context, task).orElseThrow())))
                .and(Outcome.temporary(Condition.equal("files that the waiting commit changes", readmes,
                        () -> git.changedFiles(mirror, initial, waiting(context, task).orElseThrow()))))
                .and(Outcome.lasting(Condition.equal("changes in the checkout", "", () -> git.changes(checkout)))));
    }

    private static Optional<String> waiting(Context context, String task) throws Exception {
        return context.reader(Gate.class).waiting(task, task);
    }
}
