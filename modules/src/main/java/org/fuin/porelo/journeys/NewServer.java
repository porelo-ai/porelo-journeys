package org.fuin.porelo.journeys;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.ModuleKind;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person has just rented a server. Somebody else has put their SSH key there, as a provider does. */
@Step("a new server with nothing but Ubuntu")
final class NewServer implements Module {

    private final Workstation workstation;

    private final WindowProgram window;

    NewServer(Workstation workstation, WindowProgram window) {
        this.workstation = workstation;
        this.window = window;
    }

    @Override
    public ModuleKind kind() {
        return ModuleKind.ENVIRONMENT;
    }

    /** It only reads. If a setup has been there meanwhile, the outcome says so. */
    @Override
    public boolean repeatable() {
        return true;
    }

    @Override
    public Entry entry(Context context) {
        return Entry.require(Condition.equal("missing for a server", List.of(), () -> missing(context.reader(Server.class))));
    }

    @Override
    public void act(Context context) throws Exception {
        // The person has done everything at the provider.
        context.creates(PoreloProject.SERVER_KEYS, "server");
        // A result of the run could be missing after a stop right here, and nobody would notice before the end.
        Files.deleteIfExists(workstation.serverPackages());
        Files.write(workstation.serverPackages(), context.reader(Server.class).packages());
    }

    @Override
    public Outcome outcome(Context context) {
        final Server server = context.reader(Server.class);
        return Outcome.temporary(Condition.equal("system of the server", "ubuntu 26.04", server::system))
                .and(Outcome.temporary(Condition.equal("what Porelo has left on the server", List.of(), server::tracesOfAnySetup)))
                .and(Outcome.lasting("the packages of the server are noted",
                        () -> Files.isReadable(workstation.serverPackages())));
    }

    /** The address is typed later. A window that does not hide it would show it in every picture and video. */
    private List<String> missing(Server server) throws Exception {
        final List<String> missing = new ArrayList<>(window.missingForPasting());
        if (!server.isKnown()) {
            missing.add("the file " + workstation.serverAddress());
        }
        if (!server.namesItsKey()) {
            missing.add("the file " + workstation.serverFingerprint());
        }
        if (!new WindowSettings(workstation.windowSettings()).hidesAddresses()) {
            missing.add("the option \"Hide addresses\" of the window");
        }
        return missing;
    }
}
