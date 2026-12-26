package org.fuin.porelo.journeys;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * What an agent did, out of the transcript that Claude Code keeps: its commands, their outputs, and its answers. These
 * are published with a run that has stopped. The texts with which Claude Code and Porelo instruct the agent stay out.
 */
final class TaskTranscript {

    /** Enough for the end of a build, which is what says why it failed. */
    static final int LONGEST_ENTRY = 4000;

    static final int LONGEST_TEXT = 200_000;

    private static final ObjectMapper JSON = new ObjectMapper();

    /** Claude Code adds these to outputs. */
    private static final Pattern REMINDER =
            Pattern.compile("<system-reminder>.*?(</system-reminder>|\\z)", Pattern.DOTALL);

    private TaskTranscript() {
    }

    /** Reads a transcript from standard input and writes what the agent did to standard output. */
    public static void main(String[] arguments) throws IOException {
        final String transcript = new String(System.in.readAllBytes(), StandardCharsets.UTF_8);
        new PrintStream(System.out, true, StandardCharsets.UTF_8).print(of(transcript.lines().toList()));
    }

    /**
     * Picks out what the agent did. Of a long output the beginning is left out, and so is that of a long text.
     *
     * @throws IOException If a line other than the last cannot be read. The agent may still be writing the last one.
     */
    static String of(List<String> lines) throws IOException {
        final Deque<String> entries = new ArrayDeque<>();
        int length = 0;
        boolean cut = false;
        for (int i = 0; i < lines.size(); i++) {
            final Optional<JsonNode> line = read(lines.get(i), i == lines.size() - 1);
            for (final String entry : line.map(TaskTranscript::entries).orElse(List.of())) {
                entries.addLast(entry);
                length += entry.length();
            }
            while (length > LONGEST_TEXT) {
                length -= entries.removeFirst().length();
                cut = true;
            }
        }
        return (cut ? "[the beginning is left out]\n" : "") + String.join("", entries);
    }

    private static Optional<JsonNode> read(String line, boolean last) throws IOException {
        try {
            return Optional.of(JSON.readTree(line));
        } catch (JsonProcessingException ex) {
            if (last) {
                return Optional.empty();
            }
            // The message of the exception would show the line.
            throw new IOException("The transcript has a line that is no JSON");
        }
    }

    private static List<String> entries(JsonNode line) {
        final String type = line.path("type").asText();
        final List<String> entries = new ArrayList<>();
        for (final JsonNode part : line.path("message").path("content")) {
            final String kind = part.path("type").asText();
            if (type.equals("assistant") && kind.equals("text")) {
                entries.add(entry("ANSWER", part.path("text").asText()));
            } else if (type.equals("assistant") && kind.equals("tool_use")) {
                entries.add(entry("COMMAND " + part.path("name").asText(), part.path("input").toString()));
            } else if (type.equals("user") && kind.equals("tool_result")) {
                entries.add(entry(part.path("is_error").asBoolean() ? "OUTPUT, an error" : "OUTPUT",
                        output(part.path("content"))));
            }
        }
        return entries;
    }

    private static String output(JsonNode content) {
        if (content.isTextual()) {
            return content.asText();
        }
        final StringBuilder text = new StringBuilder();
        content.forEach(part -> text.append(part.path("text").asText()));
        return text.toString();
    }

    private static String entry(String title, String text) {
        final String said = REMINDER.matcher(text).replaceAll("").strip();
        final String end = said.length() <= LONGEST_ENTRY ? said
                : "[the beginning is left out]" + said.substring(said.length() - LONGEST_ENTRY);
        return "== " + title + "\n" + end + "\n\n";
    }
}
