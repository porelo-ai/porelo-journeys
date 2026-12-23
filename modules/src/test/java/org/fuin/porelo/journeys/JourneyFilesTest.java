package org.fuin.porelo.journeys;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.fuin.provewalk.core.Explanations;
import org.fuin.provewalk.core.JourneyReader;
import org.junit.jupiter.api.Test;

class JourneyFilesTest {

    private static final Path JOURNEYS = Path.of("../journeys");

    @Test
    void everyJourneyAndItsExplanationsAreValid() throws Exception {
        final PoreloProject project = new PoreloProject();
        final JourneyReader reader = new JourneyReader(project.modules(), project.bindings());
        final List<Path> journeys;
        try (Stream<Path> files = Files.list(JOURNEYS)) {
            journeys = files.filter(file -> file.toString().endsWith(".feature")).sorted().toList();
        }

        assertThat(journeys).as("a wrong directory would have no journeys and pass").isNotEmpty();
        for (final Path journey : journeys) {
            Explanations.check(reader.read(journey));
        }
    }
}
