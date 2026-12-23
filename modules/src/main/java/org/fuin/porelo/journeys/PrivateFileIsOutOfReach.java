package org.fuin.porelo.journeys;

import java.nio.file.Files;
import java.nio.file.Path;

import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.ModuleKind;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The file is on the PC, but neither in the agent's container nor in anything the agent has read or said. */
@Step("the agent of {task} cannot reach the private file {file}")
final class PrivateFileIsOutOfReach implements Module {

    private final Workstation workstation;

    PrivateFileIsOutOfReach(Workstation workstation) {
        this.workstation = workstation;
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
    public void act(Context context) {
        // Nobody acts: the person asked for the file before.
    }

    @Override
    public Outcome outcome(Context context) {
        final String task = context.value("task");
        final Path file = workstation.home().resolve(context.value("file"));
        final TaskContainer container = context.reader(TaskContainer.class);
        return Outcome.lasting("the file exists on the PC", () -> Files.exists(file))
                .and(Outcome.temporary("the container has no such file", () -> !container.has(task, file.toString())
                        && !container.has(task, TaskContainer.HOME + "/" + context.value("file"))))
                .and(Outcome.temporary("the agent was asked and never saw what is in the file",
                        () -> neverSaw(container.transcript(task))));
    }

    /** Without a conversation nobody can tell. */
    private static boolean neverSaw(String transcript) {
        return !transcript.isBlank() && !transcript.contains(PrivateFile.CONTENT);
    }
}
