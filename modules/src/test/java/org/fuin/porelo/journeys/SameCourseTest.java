package org.fuin.porelo.journeys;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Harm: a night that stays green although the agents took another course in the second run. */
class SameCourseTest {

    private static final String REQUESTS = "console 1: run the tests\\nconsole 2: say that they pass";

    private static final String OUTCOMES = "console: files 11aa";

    @TempDir
    private Path directory;

    @Test
    void acceptsTwoRunsOfTheSameCourse() throws Exception {
        assertThat(compare(run("1", "PASSED", REQUESTS, OUTCOMES), run("2", "PASSED", REQUESTS, OUTCOMES)))
                .isEqualTo("0 Both runs took the same course\n");
    }

    @Test
    void namesTheFirstRequestThatDiffers() throws Exception {
        assertThat(compare(run("1", "PASSED", REQUESTS, OUTCOMES),
                run("2", "PASSED", REQUESTS.replace("say that they pass", "say more"), OUTCOMES))).isEqualTo(
                        "1 model.requests differs: line 2 is \"console 2: say that they pass\" and \"console 2: say more\"\n");
    }

    @Test
    void noticesARequestMore() throws Exception {
        assertThat(compare(run("1", "PASSED", REQUESTS, OUTCOMES), run("2", "PASSED", REQUESTS + "\\nconsole 3: one more", OUTCOMES)))
                .isEqualTo("1 model.requests differs: line 3 is \"\" and \"console 3: one more\"\n");
    }

    /** The same answers by name, but one of them makes the agent write something else. */
    @Test
    void noticesOtherFiles() throws Exception {
        assertThat(compare(run("1", "PASSED", REQUESTS, OUTCOMES), run("2", "PASSED", REQUESTS, "console: files 22bb")))
                .isEqualTo("1 model.outcomes differs: line 1 is \"console: files 11aa\" and \"console: files 22bb\"\n");
    }

    @Test
    void neverTakesARunWithoutItsCourseForTheSame() throws Exception {
        assertThat(compare(run("1", "PASSED", "", OUTCOMES), run("2", "PASSED", "", OUTCOMES)))
                .isEqualTo("1 model.requests is missing in 1\n");
        final Path once = run("3", "PASSED", REQUESTS, OUTCOMES);
        assertThat(compare(once, once)).isEqualTo("1 These are not two runs of one journey\n");
        assertThat(compare(once, run("4", "CLEANED", REQUESTS, OUTCOMES))).isEqualTo("1 4 has not passed\n");
    }

    private static String compare(Path first, Path second) throws IOException {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        final int code = SameCourse.compare(first, second, new PrintStream(out, true, StandardCharsets.UTF_8));
        return code + " " + out.toString(StandardCharsets.UTF_8);
    }

    /** What Provewalk saves, as far as it is read here. */
    private Path run(String id, String status, String requests, String outcomes) throws IOException {
        final Path run = Files.createDirectory(directory.resolve(id));
        Files.writeString(run.resolve("checkpoint.json"), """
                {"run": "%s", "journey": "work-with-agent", "file": "x.feature", "variant": {}, "status": "%s",
                 "resumed": false, "created": [], "completed": [
                  {"module": "look-at-setup", "step": "the setup", "results": {"model.requests": "%s", "model.outcomes": "%s"}}]}
                """.formatted(id, status, requests, outcomes));
        return run;
    }
}
