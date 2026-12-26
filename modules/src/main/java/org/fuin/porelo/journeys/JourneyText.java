package org.fuin.porelo.journeys;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The words of a journey's feature file, with the keywords that Provewalk leaves out.
 *
 * @param id Name of the file without its extension.
 * @param title Title of the feature.
 * @param disabled Why the journey does not run at night, or empty.
 * @param sentences Its sentences in their order.
 */
record JourneyText(String id, String title, Optional<String> disabled, List<Sentence> sentences) {

    static final String EXTENSION = ".feature";

    private static final String DISABLED = "# Disabled at night: ";

    private static final String FEATURE = "Feature: ";

    private static final Pattern SENTENCE = Pattern.compile("(Given|When|Then|And|But) (.+)");

    /** A sentence, such as {@code Given} and {@code the environment is ready}. */
    record Sentence(String keyword, String text) {
    }

    /**
     * Reads a feature file with one plain scenario, the only kind that this repository has.
     *
     * @throws IOException The file cannot be read, or it holds anything else, which would be missing on the page.
     */
    static JourneyText read(Path directory, String id) throws IOException {
        String title = "";
        Optional<String> disabled = Optional.empty();
        final List<Sentence> sentences = new ArrayList<>();
        for (final String line : Files.readAllLines(directory.resolve(id + EXTENSION))) {
            final String content = line.strip();
            final Matcher sentence = SENTENCE.matcher(content);
            if (content.startsWith(DISABLED)) {
                disabled = Optional.of(content.substring(DISABLED.length()));
            } else if (content.startsWith(FEATURE)) {
                title = content.substring(FEATURE.length());
            } else if (sentence.matches()) {
                sentences.add(new Sentence(sentence.group(1), sentence.group(2)));
            } else if (!content.isEmpty() && !content.startsWith("#") && !content.startsWith("Scenario: ")) {
                throw new IOException(id + EXTENSION + " holds a line that the page cannot show: " + content);
            }
        }
        if (title.isEmpty() || sentences.isEmpty()) {
            throw new IOException(id + EXTENSION + " has no title or no sentences");
        }
        return new JourneyText(id, title, disabled, List.copyOf(sentences));
    }
}
