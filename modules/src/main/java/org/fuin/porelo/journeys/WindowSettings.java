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
        // What the person had entered for a machine that was not finished.
        if (settings.path("setupDraft").path("name").asText().equals(machine)) {
            settings.putNull("setupDraft");
        }
        Files.writeString(file, JSON.writeValueAsString(settings));
    }
}
