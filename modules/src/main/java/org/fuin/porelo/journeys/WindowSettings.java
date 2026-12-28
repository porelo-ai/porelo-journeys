package org.fuin.porelo.journeys;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;

/**
 * What Porelo's window keeps for its next start.
 *
 * @param file Its file, which it writes itself.
 */
record WindowSettings(Path file) {

    private static final ObjectMapper JSON = new ObjectMapper();

    /** Whether it draws a block in place of every address and key. */
    boolean hidesAddresses() throws IOException {
        return Files.exists(file) && JSON.readTree(file.toFile()).path("hideAddresses").asBoolean();
    }

    /** Takes a machine out of the list. The window must not be open. */
    void forget(String machine) throws IOException {
        if (!Files.exists(file)) {
            return;
        }
        final ObjectNode settings = (ObjectNode) JSON.readTree(file.toFile());
        final Iterator<JsonNode> machines = settings.withArray("machines").iterator();
        while (machines.hasNext()) {
            if (machines.next().path("name").asText().equals(machine)) {
                machines.remove();
            }
        }
        Files.writeString(file, JSON.writeValueAsString(settings));
    }

    /** Whether the person has entered something for a machine at this address and not finished. */
    boolean hasEntered(String address) throws IOException {
        return Files.exists(file) && JSON.readTree(file.toFile()).path("setupDraft").path("host").asText().equals(address);
    }

    /** Takes out what the person had entered for a machine at this address and not finished. The window must not be open. */
    void forgetEntered(String address) throws IOException {
        if (hasEntered(address)) {
            final ObjectNode settings = (ObjectNode) JSON.readTree(file.toFile());
            settings.putNull("setupDraft");
            Files.writeString(file, JSON.writeValueAsString(settings));
        }
    }
}
