package org.fuin.porelo.journeys;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.fuin.provewalk.core.RunResult;

/** What the tests of several journeys need to play them with the real program of the simulated model. */
final class SimulatedRun {

    private SimulatedRun() {
    }

    /** Lets the packages bring the provider that the simulated model replaces. */
    static void installProvider(Path fake) throws IOException {
        final Path provider = fake.resolve("packaged/providers/anthropic.yaml");
        Workstation.createDirectoryOf(provider);
        Files.writeString(provider, "name: anthropic\nupstream: https://api.anthropic.com\n");
    }

    /** Ends the program that a test has left. */
    static void endProgram(Workstation workstation) throws Exception {
        final Path owner = workstation.cache().resolve("simulated-model/owner");
        if (Files.exists(owner)) {
            new SimulatedModel(workstation, true).stop(Files.readString(owner));
        }
    }

    /** A result that one of the modules has saved. */
    static String saved(RunResult result, String name) throws IOException {
        return result.files().readCheckpoint().completed().stream().map(each -> each.results().get(name))
                .filter(value -> value != null).findFirst().orElseThrow();
    }
}
