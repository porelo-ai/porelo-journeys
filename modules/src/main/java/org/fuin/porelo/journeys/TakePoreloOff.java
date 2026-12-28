package org.fuin.porelo.journeys;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person needs the server for Porelo no longer. It gets rid of everything that the setup has added. */
@Step(value = "the person takes Porelo off {machine} on {surface}", surface = WindowSurface.class)
final class TakePoreloOff implements Module {

    private final Workstation workstation;

    TakePoreloOff(Workstation workstation) {
        this.workstation = workstation;
    }

    @Override
    public Entry entry(Context context) {
        return Entry.require("the window shows the machine",
                () -> context.surface(WindowSurface.class).machineSetup().showsReadyMachine());
    }

    @Override
    public void act(Context context) throws Exception {
        context.surface(WindowSurface.class).machineSetup().takeOff();
    }

    @Override
    public Outcome outcome(Context context) {
        final Server server = context.reader(Server.class);
        return Outcome.lasting(Condition.equal("what Porelo has left on the server", List.of(), server::traces))
                .and(Outcome.lasting(Condition.equal("packages that were not there before", List.of(),
                        () -> without(server.packages(), before()))))
                .and(Outcome.lasting(Condition.equal("packages that are gone", List.of(),
                        () -> without(before(), server.packages()))))
                // The person has not asked to open the server again.
                .and(Outcome.lasting(Condition.equal("answer to somebody without a key", Server.ONLY_KEYS,
                        () -> server.answerWithoutKey(Server.ROOT))))
                .and(Outcome.lasting(Condition.equal("ways past the firewall", List.of(), server::openings)))
                .and(Outcome.temporary("the window has forgotten the machine", () -> !context.surface(WindowSurface.class)
                        .machineSetup().machines().contains(context.value("machine"))));
    }

    private List<String> before() throws IOException {
        return Files.readAllLines(workstation.serverPackages());
    }

    private static List<String> without(List<String> packages, List<String> others) {
        return packages.stream().filter(name -> !others.contains(name)).toList();
    }
}
