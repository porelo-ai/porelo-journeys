package org.fuin.porelo.journeys;

import java.nio.file.Path;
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

    private final Workstation workstation;

    private final Example example;

    ChangeWaitsAtGate(Workstation workstation, Example example) {
        this.workstation = workstation;
        this.example = example;
    }

    @Override
    public ModuleKind kind() {
        return ModuleKind.WAIT;
    }

    @Override
    public Entry entry(Context context) {
        return Entry.none();
    }

    @Override
    public void act(Context context) throws Exception {
        // Nobody acts: the change must stay where it is. Later modules need to know which commit was seen here.
        final String task = context.value("task");
        final Optional<String> waiting =
                context.reader(Gate.class).waiting(context.result(Results.repository(task)), task);
        if (waiting.isPresent()) {
            context.saveResult(Results.waitingCommit(task), waiting.get());
        }
    }

    @Override
    public Outcome outcome(Context context) throws Exception {
        final String task = context.value("task");
        final String repository = context.result(Results.repository(task));
        final String initial = context.result(Results.initialCommit(repository));
        final Path mirror = workstation.mirror(repository);
        final Path checkout = workstation.checkout(repository);
        final Git git = context.reader(Git.class);
        final Gate gate = context.reader(Gate.class);
        return Outcome.temporary("a commit waits at the gate", () -> gate.waiting(repository, task).isPresent())
                .and(Outcome.temporary("the waiting commit builds on the initial one",
                        () -> git.descends(mirror, initial, gate.waiting(repository, task).orElseThrow())))
                // How the agent solves the request is its own choice, but the class and its test are part of it.
                .and(Outcome.temporary(Condition.equal("Java files of the request that the waiting commit changes",
                        example.changed(), () -> changed(git, mirror, initial, gate.waiting(repository, task), true))))
                .and(Outcome.temporary(Condition.equal("files the request does not ask for that the waiting commit changes", Set.of(),
                        () -> changed(git, mirror, initial, gate.waiting(repository, task), false))))
                .and(Outcome.temporary("the tests of the request passed in the container",
                        () -> context.reader(TaskContainer.class).tests(task, example.testClass())
                                .filter(tests -> tests.tests() > 0 && tests.failed() == 0).isPresent()))
                .and(Outcome.lasting(Condition.equal("commit in the checkout", initial, () -> git.head(checkout))))
                .and(Outcome.lasting(Condition.equal("changes in the checkout", "?? " + StartedTask.SETUP,
                        () -> git.changes(checkout))))
                .and(Outcome.temporary(Condition.equal("branches in the origin",
                        Map.of("refs/heads/main", initial),
                        () -> git.branches(workstation.origin(repository)))));
    }

    /** Changed files that belong to the request, or those that it does not ask for. */
    private Set<String> changed(Git git, Path mirror, String initial, Optional<String> waiting, boolean expected)
            throws Exception {
        return git.changedFiles(mirror, initial, waiting.orElseThrow()).stream()
                .filter(file -> expected
                        ? example.changed().contains(file)
                        : !file.startsWith("src/") && !Example.DESCRIPTIONS.contains(file))
                .collect(Collectors.toSet());
    }
}
