package org.fuin.porelo.journeys;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The hosts in the person's settings of SSH.
 *
 * @param directory The directory {@code .ssh}.
 */
record SshHosts(Path directory) {

    /** How the window names the public key by which SSH finds the person's key in the agent. */
    private static final String PERSON_KEY = "porelo-person-";

    /** A line that begins a block. SSH allows spaces before it, and any case. */
    private static final Pattern BLOCK = Pattern.compile("^\\s*(host|match)[\\s=]", Pattern.CASE_INSENSITIVE);

    /** How the window names the host of a machine. */
    static String name(String machine) {
        return "porelo-" + machine;
    }

    /** The user as whom SSH reaches a host, if the settings have the host. */
    Optional<String> user(String name) throws IOException {
        return value(block(name), "User");
    }

    /** The address of a host, if the settings have the host. */
    Optional<String> address(String name) throws IOException {
        return value(block(name), "HostName");
    }

    private List<String> block(String name) throws IOException {
        final Path file = directory.resolve("config");
        if (!Files.exists(file)) {
            return List.of();
        }
        final List<String> block = new ArrayList<>();
        boolean inside = false;
        for (final String line : Files.readAllLines(file)) {
            if (BLOCK.matcher(line).find()) {
                inside = isHost(line, name);
            }
            if (inside) {
                block.add(line);
            }
        }
        return block;
    }

    /** Whether the settings have the host. */
    boolean has(String name) throws IOException {
        final Path file = directory.resolve("config");
        return Files.exists(file) && Files.readAllLines(file).stream().anyMatch(line -> isHost(line, name));
    }

    private static boolean isHost(String line, String name) {
        return line.strip().equalsIgnoreCase("Host " + name);
    }

    /** Removes the block of a host, and its public key if no other host uses it. */
    void remove(String name) throws IOException {
        final Path file = directory.resolve("config");
        if (!Files.exists(file)) {
            return;
        }
        final List<String> kept = new ArrayList<>();
        final List<String> removed = new ArrayList<>();
        boolean inside = false;
        for (final String line : Files.readAllLines(file)) {
            if (BLOCK.matcher(line).find()) {
                inside = isHost(line, name);
            }
            (inside ? removed : kept).add(line);
        }
        if (removed.isEmpty()) {
            return;
        }
        Files.write(file, kept);
        final Optional<Path> key = value(removed, "IdentityFile").map(Path::of);
        if (key.isPresent() && String.valueOf(key.get().getFileName()).startsWith(PERSON_KEY)
                && kept.stream().noneMatch(line -> line.contains(key.get().toString()))) {
            Files.deleteIfExists(key.get());
        }
    }

    private static Optional<String> value(List<String> block, String key) {
        return block.stream().map(String::strip).filter(line -> line.startsWith(key + " "))
                .map(line -> line.substring(key.length()).strip()).findFirst();
    }
}
