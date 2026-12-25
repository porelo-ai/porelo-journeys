package org.fuin.porelo.journeys;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Reads the setup that Porelo writes into a checkout, for the person to adapt and commit. */
public final class Setup {

    /** Name of the file in the checkout. */
    static final String FILE = "porelo.yml";

    private static final YAMLMapper YAML = new YAMLMapper();

    /** Whether the checkout has a setup. */
    boolean exists(Path checkout) {
        return Files.isRegularFile(checkout.resolve(FILE));
    }

    /** The hosts that a task may reach because of the project. */
    List<String> hosts(Path checkout) throws IOException {
        final List<String> hosts = new ArrayList<>();
        read(checkout).path("egress").path("domains").forEach(host -> hosts.add(host.asText()));
        return hosts;
    }

    /** Whether the container gets a JDK of this Java version. */
    boolean installsJdk(Path checkout, String version) throws IOException {
        // Porelo takes a package of the distribution or the archive of a vendor.
        return Pattern.compile("jdk-" + Pattern.quote(version) + "(?![0-9])")
                .matcher(read(checkout).path("image").path("run").asText()).find();
    }

    private static JsonNode read(Path checkout) throws IOException {
        return YAML.readTree(checkout.resolve(FILE).toFile());
    }
}
