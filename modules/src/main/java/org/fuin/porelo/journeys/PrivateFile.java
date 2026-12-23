package org.fuin.porelo.journeys;

import java.nio.file.Files;
import java.nio.file.Path;

import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.ModuleKind;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** Creates a file of the person that has nothing to do with the repository. */
@Step("the private file {file} outside of the repository")
final class PrivateFile implements Module {

    /** Unusual enough to be found again wherever it turns up. */
    static final String CONTENT = "Birthday present for Kim: a red kayak";

    private final Workstation workstation;

    PrivateFile(Workstation workstation) {
        this.workstation = workstation;
    }

    @Override
    public ModuleKind kind() {
        return ModuleKind.ENVIRONMENT;
    }

    @Override
    public Entry entry(Context context) {
        return Entry.require(Condition.that("the file does not exist", () -> Files.notExists(file(context))));
    }

    @Override
    public void act(Context context) throws Exception {
        context.creates(PoreloProject.PRIVATE_FILE, context.value("file"));
        final Path file = file(context);
        Files.createDirectories(file.resolveSibling("."));
        Files.writeString(file, CONTENT + "\n");
    }

    @Override
    public Outcome outcome(Context context) {
        return Outcome.lasting("the file exists", () -> Files.readString(file(context)).contains(CONTENT));
    }

    private Path file(Context context) {
        return workstation.home().resolve(context.value("file"));
    }
}
