package org.fuin.porelo.journeys;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.fuin.provewalk.surface.cli.Command;
import org.fuin.provewalk.surface.cli.CommandFailedException;
import org.fuin.provewalk.surface.cli.CommandLine;
import org.fuin.provewalk.surface.cli.CommandResult;

/** Reads what is on the person's PC, without the help of Porelo. */
public final class Pc {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final CommandLine commandLine = CommandLine.unrecorded();

    private final Workstation workstation;

    private final Installer installer;

    Pc(Workstation workstation, Installer installer) {
        this.workstation = workstation;
        this.installer = installer;
    }

    /** Installed packages of Porelo. */
    List<String> packages() throws IOException, InterruptedException, CommandFailedException {
        final List<String> words = new ArrayList<>(installer.query());
        words.add("porelo*");
        final CommandResult result = commandLine.run(Command.of(words.toArray(String[]::new)));
        // 1 says that no package has such a name.
        if (result.exitCode() != 1) {
            result.orThrow();
        }
        return result.out().lines()
                .map(line -> line.split(" ")).filter(parts -> parts[1].equals("installed")).map(parts -> parts[0])
                .sorted().toList();
    }

    /** Whether this account has ever used Porelo. */
    boolean usedPorelo() {
        return Files.exists(workstation.poreloData());
    }

    /**
     * How Claude Code is signed in: with the subscription in its credentials file, which it prefers, or with the API key
     * that a Console sign-in leaves in its account file. The value itself is never passed on.
     */
    Optional<SignIn> claudeSignIn() throws IOException {
        if (!field(workstation.home().resolve(".claude/.credentials.json"), "claudeAiOauth").isMissingNode()) {
            return Optional.of(SignIn.SUBSCRIPTION);
        }
        return field(workstation.home().resolve(".claude.json"), "primaryApiKey").isMissingNode()
                ? Optional.empty()
                : Optional.of(SignIn.API_KEY);
    }

    private static JsonNode field(Path file, String name) throws IOException {
        return JSON.readTree(Files.exists(file) ? Files.readString(file) : "{}").path(name);
    }
}
