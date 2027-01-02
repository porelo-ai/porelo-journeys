package org.fuin.porelo.journeys;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.ModuleKind;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The new code exists, but it has not touched the person's repository. */
@Step("the change of {task} waits at the gate")
final class ChangeWaitsAtGate implements Module {

    /** Porelo tells an agent at rest within about ten seconds of a new file. The rest is for a slow machine. */
    private static final Duration ANSWERS_LIMIT = Duration.ofMinutes(1);

    private final Workstation workstation;

    private final Example example;

    /** How long the agent may still work after its answer. */
    private final Duration limit;

    ChangeWaitsAtGate(Workstation workstation, Example example, Duration limit) {
        this.workstation = workstation;
        this.example = example;
        this.limit = limit;
    }

    @Override
    public ModuleKind kind() {
        return ModuleKind.WAIT;
    }

    @Override
    public Entry entry(Context context) {
        return Entry.none();
    }

    /** Nobody acts: the change must stay where it is. If the journey begins here, later modules still need to know it. */
    @Override
    public void act(Context context) throws Exception {
        final String task = context.value("task");
        final String repository = repository(context);
        if (context.findResult(Results.repository(task)).isEmpty()) {
            context.saveResult(Results.repository(task), repository);
        }
        if (context.findResult(Results.initialCommit(repository)).isEmpty()) {
            context.saveResult(Results.initialCommit(repository), initialCommit(context, repository));
        }
    }

    private static String repository(Context context) throws Exception {
        final String task = context.value("task");
        final Optional<String> known = context.findResult(Results.repository(task));
        return known.isPresent() ? known.get() : context.reader(Porelo.class).task(task).map(Porelo.Task::repository)
                .orElseThrow(() -> new IllegalStateException("There is no task \"" + task + "\""));
    }

    private String initialCommit(Context context, String repository) {
        return context.findResult(Results.initialCommit(repository)).orElseGet(example::commit);
    }

    @Override
    public Outcome outcome(Context context) throws Exception {
        final String task = context.value("task");
        final String repository = repository(context);
        final String initial = initialCommit(context, repository);
        final Path mirror = workstation.mirror(repository);
        final Path checkout = workstation.checkout(repository);
        final Git git = context.reader(Git.class);
        final Gate gate = context.reader(Gate.class);
        final Outcome waits = Outcome.temporary("a commit waits at the gate", () -> gate.waiting(repository, task).isPresent())
                .within(limit)
                .and(Outcome.temporary("the waiting commit builds on the initial one",
                        () -> git.descends(mirror, initial, gate.waiting(repository, task).orElseThrow())))
                // How the agent solves the request is its own choice, but the class and its test are part of it.
                .and(Outcome.temporary(Condition.equal("Java files of the request that the waiting commit changes",
                        example.changed(), () -> requested(changed(git, mirror, initial, gate.waiting(repository, task))))))
                .and(Outcome.temporary(Condition.equal("files the request does not ask for that the waiting commit changes", Set.of(),
                        () -> unasked(changed(git, mirror, initial, gate.waiting(repository, task))))))
                .and(Outcome.temporary("the tests of the request passed in the container",
                        () -> context.reader(TaskContainer.class).tests(task, example.testClass())
                                .filter(tests -> tests.tests() > 0 && tests.failed() == 0).isPresent()))
                .and(Outcome.lasting(Condition.equal("commit in the checkout", initial, () -> git.head(checkout))))
                .and(Outcome.lasting(Condition.equal("changes in the checkout", StartedTask.SETUP_ADDED,
                        () -> git.changes(checkout))))
                .and(Outcome.temporary(Condition.equal("branches in the origin",
                        Map.of("refs/heads/main", initial),
                        () -> git.branches(workstation.origin(repository)))));
        final SimulatedModel model = context.reader(SimulatedModel.class);
        // Later requests would make each run different, and an agent that stops too early would go unnoticed.
        final Outcome done = model.isChosen() ? waits.and(Outcome.temporary(Condition.equal(
                "answers of the simulated model that the agent has not asked for", List.of(), () -> model.unused(task)))
                .within(ANSWERS_LIMIT)) : waits;
        return context.reader(ModelTraffic.class).with(done);
    }

    private static Set<String> changed(Git git, Path mirror, String initial, Optional<String> waiting) throws Exception {
        return git.changedFiles(mirror, initial, waiting.orElseThrow());
    }

    /** Files that belong to the request. */
    private Set<String> requested(Set<String> changed) {
        return changed.stream().filter(example.changed()::contains).collect(Collectors.toSet());
    }

    /** Files that have nothing to do with the request. */
    private static Set<String> unasked(Set<String> changed) {
        return changed.stream().filter(file -> !file.startsWith("src/") && !Example.DESCRIPTIONS.contains(file))
                .collect(Collectors.toSet());
    }
}
