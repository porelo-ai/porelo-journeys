package org.fuin.porelo.journeys;

import java.io.IOException;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.fuin.porelo.journeys.JourneyResult.Mark;

/**
 * The page of a run on GitHub: which journeys passed, and each with its sentences. It shows only words of this
 * repository, marks, times, and Porelo's version. What a command wrote stays in the log and the records.
 *
 * @param text The page.
 * @param confirmed Whether every journey has passed or was skipped for the reason in its file.
 */
record RunPage(String text, boolean confirmed) {

    private static final Pattern VERSION = Pattern.compile("porelo ([0-9][0-9A-Za-z.+~:-]*)");

    private static final String UNKNOWN_VERSION = "in a version that is not recorded";

    /** A journey and what is known about it. The text is missing if its file cannot be read. */
    private record Row(String id, Optional<JourneyText> journey, JourneyResult result) {
    }

    /** Writes the page to standard output, as {@link #write} describes. */
    public static void main(String[] arguments) {
        System.exit(write(List.of(arguments), new PrintStream(System.out, true, StandardCharsets.UTF_8)));
    }

    /**
     * Writes the page.
     *
     * @param arguments The folder with the feature files, how the step that ran the journeys ended, the folder with the
     *         results, the folder in which the account ran the journeys, and the journeys in their order.
     * @return The exit code: 1 if the run is green and its records do not confirm that.
     */
    static int write(List<String> arguments, PrintStream out) {
        final String outcome = arguments.get(1);
        final Path results = Path.of(arguments.get(2));
        final boolean kept = Files.isDirectory(results);
        final RunPage page = of(Path.of(arguments.get(0)), outcome, kept ? results : Path.of(arguments.get(3)), kept,
                arguments.subList(4, arguments.size()));
        out.print(page.text());
        return outcome.equals("success") && !page.confirmed() ? 1 : 0;
    }

    /**
     * Makes the page.
     *
     * @param outcome How the step that ran the journeys ended, in GitHub's words.
     * @param kept Whether the records are the results that the run has kept, and searched for secrets. Otherwise they are
     *         the account's own, of which only the runs are read.
     */
    static RunPage of(Path journeys, String outcome, Path records, boolean kept, List<String> ids) {
        final List<Row> rows = new ArrayList<>();
        for (final String id : ids) {
            rows.add(row(journeys, records, id));
        }
        final boolean confirmed = kept && rows.stream().allMatch(row -> row.result().expected())
                && rows.stream().anyMatch(row -> row.result().mark() == Mark.PASSED);

        final StringBuilder page = new StringBuilder("# Journeys\n\n");
        final boolean failed = rows.stream().anyMatch(row -> row.result().mark() == Mark.FAILED);
        page.append(verdict(outcome, confirmed, failed)).append("\n\n");
        page.append("Tested: porelo ").append(kept ? version(records) : UNKNOWN_VERSION).append("\n\n");
        if (!kept) {
            page.append("The run has kept no results. This page comes from what the account still held.\n\n");
        }
        table(page, rows);
        rows.forEach(row -> row.journey().ifPresent(journey -> steps(page, journey, row.result())));
        return new RunPage(page.toString(), confirmed);
    }

    private static Row row(Path journeys, Path records, String id) {
        try {
            final JourneyText journey = JourneyText.read(journeys, id);
            return new Row(id, Optional.of(journey), JourneyResult.of(journey, records));
        } catch (IOException ex) {
            System.err.println(ex);
            return new Row(id, Optional.empty(), JourneyResult.unreadable("Its feature file cannot be read"));
        }
    }

    private static String verdict(String outcome, boolean confirmed, boolean failed) {
        return switch (outcome) {
            case "success" -> confirmed ? "✅ Every journey that ran has passed."
                    : "❌ The run ended green, but its records do not confirm that.";
            case "cancelled" -> "❌ The run was cancelled.";
            case "failure" -> failed ? "❌ The run failed."
                    : "❌ The run failed, but not in a journey. Its log says where.";
            default -> "❌ The run ended before the first journey. Its log says why.";
        };
    }

    private static String version(Path records) {
        try {
            for (final String line : Files.readAllLines(records.resolve("packages.txt"))) {
                final Matcher version = VERSION.matcher(line);
                if (version.matches()) {
                    return "<code>" + version.group(1) + "</code>";
                }
            }
        } catch (IOException ex) {
            System.err.println("packages.txt: " + ex.getClass().getName());
        }
        return UNKNOWN_VERSION;
    }

    private static void table(StringBuilder page, List<Row> rows) {
        page.append("<table>\n<tr><th></th><th>Journey</th><th>File</th><th>Time</th><th></th></tr>\n");
        for (final Row row : rows) {
            page.append("<tr><td>").append(symbol(row.result().mark()))
                    .append("</td><td>").append(escape(row.journey().map(JourneyText::title).orElse(row.id())))
                    .append("</td><td><code>").append(escape(row.id() + JourneyText.EXTENSION))
                    .append("</code></td><td>").append(time(row.result().seconds()))
                    .append("</td><td>").append(escape(row.result().note())).append("</td></tr>\n");
        }
        page.append("</table>\n\n");
    }

    /** Folded in, except for a journey that failed. HTML throughout, since a sentence can hold Markdown's signs. */
    private static void steps(StringBuilder page, JourneyText journey, JourneyResult result) {
        page.append(result.mark() == Mark.FAILED ? "<details open>" : "<details>").append("\n<summary>")
                .append(symbol(result.mark())).append(' ').append(escape(journey.title())).append("</summary>\n");
        if (!result.note().isEmpty()) {
            page.append("<p>").append(escape(result.note())).append("</p>\n");
        }
        // A failed journey has at least the step at which it failed, or its records say nothing about any.
        final String others = result.mark() == Mark.FAILED && result.steps().isEmpty() ? "❔" : symbol(Mark.NOT_RUN);
        page.append("<table>\n");
        for (int i = 0; i < journey.sentences().size(); i++) {
            final JourneyText.Sentence sentence = journey.sentences().get(i);
            final Optional<JourneyResult.Step> step = result.steps().stream().skip(i).findFirst();
            final boolean failed = step.filter(one -> one.mark() == Mark.FAILED).isPresent();
            final String words = "<i>" + sentence.keyword() + "</i> " + escape(sentence.text());
            page.append("<tr><td>").append(step.map(one -> symbol(one.mark())).orElse(others))
                    .append("</td><td>").append(failed ? "<b>" + words + "</b>" : words)
                    .append("</td><td>").append(time(step.flatMap(JourneyResult.Step::seconds)))
                    .append("</td></tr>\n");
        }
        page.append("</table>\n</details>\n\n");
    }

    private static String symbol(Mark mark) {
        return switch (mark) {
            case PASSED -> "✅";
            case FAILED -> "❌";
            case NOT_RUN -> "⏭️";
        };
    }

    private static String time(Optional<BigDecimal> seconds) {
        return seconds.map(value -> {
            final long whole = value.setScale(0, RoundingMode.HALF_UP).longValue();
            return whole < 60 ? value.setScale(1, RoundingMode.HALF_UP) + " s" : whole / 60 + " min " + whole % 60 + " s";
        }).orElse("");
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
