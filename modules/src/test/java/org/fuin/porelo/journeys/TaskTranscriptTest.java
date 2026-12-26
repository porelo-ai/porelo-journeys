package org.fuin.porelo.journeys;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class TaskTranscriptTest {

    private static final String COMMAND = "{\"type\":\"assistant\",\"message\":{\"content\":[{\"type\":\"tool_use\",\"name\":\"Bash\","
            + "\"input\":{\"command\":\"mvn test\",\"run_in_background\":true}}]}}";

    private static final String ANSWER = "{\"type\":\"assistant\",\"message\":{\"stop_reason\":\"end_turn\",\"content\":"
            + "[{\"type\":\"text\",\"text\":\"The tests are running.\"}]}}";

    @Test
    void keepsWhatTheAgentDidAndNoTextThatInstructsIt() throws Exception {
        final String text = TaskTranscript.of(List.of(
                "{\"type\":\"user\",\"message\":{\"content\":\"guide in a request\"}}",
                "{\"type\":\"user\",\"message\":{\"content\":[{\"type\":\"text\",\"text\":\"guide in a part\"}]}}",
                "{\"type\":\"attachment\",\"attachment\":{\"content\":\"guide in an attachment\"}}",
                "{\"type\":\"api-request-blob\",\"message\":{\"role\":\"user\",\"content\":[{\"type\":\"text\",\"text\":\"guide in a blob\"},"
                        + "{\"type\":\"tool_result\",\"content\":\"guide in its result\"}]}}",
                "{\"type\":\"assistant\",\"message\":{\"content\":[{\"type\":\"thinking\",\"thinking\":\"guide in a thought\"}]}}",
                COMMAND, output("it <system-reminder>guide in\\na reminder</system-reminder>started"), ANSWER));

        assertThat(text).as("what the agent did, in its order").isEqualTo("""
                == COMMAND Bash
                {"command":"mvn test","run_in_background":true}

                == OUTPUT
                it started

                == ANSWER
                The tests are running.

                """);
    }

    @Test
    void refusesATranscriptThatItCannotReadWithoutShowingIt() {
        assertThatThrownBy(() -> TaskTranscript.of(List.of("unreadable", ANSWER)))
                .as("a line in the middle").isInstanceOf(IOException.class).hasMessageNotContaining("unreadable");
    }

    @Test
    void acceptsALastLineThatTheAgentIsStillWriting() throws Exception {
        assertThat(TaskTranscript.of(List.of(ANSWER, "{\"type\":\"assis"))).as("the lines before").contains("running");
    }

    @Test
    void keepsTheEndOfWhatIsTooLong() throws Exception {
        final List<String> lines = new ArrayList<>(Collections.nCopies(100, output("x".repeat(9000) + "end of the build")));
        lines.add(ANSWER);

        final String text = TaskTranscript.of(lines);

        assertThat(text).as("a bounded text").hasSizeLessThan(TaskTranscript.LONGEST_TEXT + 100)
                .startsWith("[the beginning is left out]").contains("end of the build").endsWith("running.\n\n");
        assertThat(text).as("a bounded output").doesNotContain("x".repeat(TaskTranscript.LONGEST_ENTRY));
    }

    private static String output(String text) {
        return "{\"type\":\"user\",\"message\":{\"content\":[{\"type\":\"tool_result\",\"content\":\"" + text + "\"}]}}";
    }
}
