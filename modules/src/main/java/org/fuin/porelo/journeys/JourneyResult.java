package org.fuin.porelo.journeys;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.fuin.provewalk.core.Checkpoint;
import org.fuin.provewalk.core.RunFiles;
import org.fuin.provewalk.core.RunStatus;

/**
 * What the records of a run prove about one journey. A journey has passed only if its records say so without a gap;
 * everything else is a failure. Nothing here is a text out of the records, because they can hold what a command wrote.
 *
 * @param mark Whether it passed.
 * @param seconds How long it took, as far as this is recorded.
 * @param note What the mark does not say, or empty.
 * @param expected Whether the run may be green with this result.
 * @param steps One result per sentence. A sentence without one was not reached, or nothing is known about it.
 */
record JourneyResult(Mark mark, Optional<BigDecimal> seconds, String note, boolean expected, List<Step> steps) {

    static final String RUNS = "runs";

    static final String SKIPPED = "skipped.txt";

    private static final Set<String> ENDS = Set.of("passed", "stopped");

    private static final ObjectMapper JSON = new ObjectMapper();

    /** What happened to a journey or a sentence. */
    enum Mark {
        PASSED, FAILED, NOT_RUN
    }

    /** The result of a sentence and how long it took, as far as this is recorded. */
    record Step(Mark mark, Optional<BigDecimal> seconds) {
    }

    /** One module in the timeline. The last event is its end only if the module has passed or stopped. */
    private record Played(String module, BigDecimal from, BigDecimal to, String last) {

        BigDecimal seconds() {
            return to.subtract(from);
        }
    }

    /**
     * Reads what the folder with the records says about a journey.
     *
     * @param number Which run of this journey is meant, counted from 0 in the order of their times.
     * @param planned How often the journey was to run.
     * @param ordered The model that was to answer its agents, which the record must confirm. Empty if it asks none.
     */
    static JourneyResult of(JourneyText journey, Path records, int number, int planned, Optional<String> ordered) {
        try {
            final List<Path> runs = runs(journey.id(), records.resolve(RUNS));
            final boolean skipped = skipped(journey, records.resolve(SKIPPED));
            if (runs.size() <= number && !(skipped && !runs.isEmpty())) {
                final String note = journey.disabled().map(reason -> "Skipped: " + reason)
                        .orElse("Not run: the run ended before it");
                return new JourneyResult(Mark.NOT_RUN, Optional.empty(), note, skipped, List.of());
            }
            if (runs.size() > planned || skipped) {
                return unreadable("The records hold more than one answer about this journey");
            }
            final RunFiles files = new RunFiles(runs.get(number));
            final Checkpoint checkpoint = files.readCheckpoint();
            if (ordered.isPresent() && !checkpoint.completed().isEmpty() && !model(checkpoint).equals(ordered)) {
                return unreadable("The records do not show that its model was " + ordered.get());
            }
            return of(journey, checkpoint, files.timeline());
        } catch (IOException | RuntimeException ex) {
            // The message can quote the record, so only its kind is told.
            System.err.println(journey.id() + ": " + ex.getClass().getName());
            return unreadable("The records of this journey cannot be read");
        }
    }

    static JourneyResult unreadable(String note) {
        return new JourneyResult(Mark.FAILED, Optional.empty(), note, false, List.of());
    }

    private static JourneyResult of(JourneyText journey, Checkpoint checkpoint, Path timeline) throws IOException {
        final List<String> sentences = journey.sentences().stream().map(JourneyText.Sentence::text).toList();
        final List<String> passed = checkpoint.completed().stream().map(Checkpoint.Completed::step).toList();
        final int reached = passed.size();
        final boolean complete = reached == sentences.size();
        if (!checkpoint.journey().equals(journey.id()) || reached > sentences.size()
                || !passed.equals(sentences.subList(0, reached))) {
            return unreadable("The records do not match the sentences of this journey");
        }
        final RunStatus status = checkpoint.status();
        final Checkpoint.Stopped stopped = checkpoint.stopped();
        final Checkpoint.Current current = checkpoint.current();
        final boolean consistent = !checkpoint.resumed() && switch (status) {
            case PASSED -> complete && stopped == null && current == null;
            case STOPPED -> !complete && stopped != null && stopped.step().equals(sentences.get(reached));
            case RUNNING -> stopped == null
                    && (current == null || !complete && current.step().equals(sentences.get(reached)));
            case CLEANED -> false;
        };
        if (!consistent) {
            return unreadable("The records of this journey contradict themselves");
        }

        final List<Played> played = played(timeline, status == RunStatus.PASSED);
        final List<Step> steps = new ArrayList<>();
        for (int i = 0; i < reached; i++) {
            final Optional<BigDecimal> seconds = seconds(played, i, checkpoint.completed().get(i).module(), "passed");
            if (seconds.isEmpty() && status == RunStatus.PASSED) {
                return unreadable("The timeline of this journey does not show that every step has passed");
            }
            steps.add(new Step(Mark.PASSED, seconds));
        }
        final Optional<BigDecimal> total = played.isEmpty()
                ? Optional.empty() : Optional.of(played.get(played.size() - 1).to());
        if (status == RunStatus.PASSED) {
            return new JourneyResult(Mark.PASSED, total, "", true, List.copyOf(steps));
        }
        final String note;
        if (stopped != null) {
            steps.add(new Step(Mark.FAILED, seconds(played, reached, stopped.module(), "stopped")));
            note = "Failed at step " + (reached + 1) + " of " + sentences.size() + ", " + switch (stopped.phase()) {
                case ENTRY -> "before it began: what it needs was not there";
                case ACTION -> "while it was carried out";
                case OUTCOME -> "in the check of its result";
            };
        } else if (complete) {
            note = "Ended after the last step, before the journey was reported as passed";
        } else {
            steps.add(new Step(Mark.FAILED, Optional.empty()));
            note = "Ended from outside during step " + (reached + 1) + " of " + sentences.size()
                    + ", such as by its time limit";
        }
        return new JourneyResult(Mark.FAILED, total, note, false, List.copyOf(steps));
    }

    private static Optional<String> model(Checkpoint checkpoint) {
        return checkpoint.completed().stream().map(each -> each.results().get(Results.MODEL))
                .filter(value -> value != null).findFirst();
    }

    /** The folders of a journey's runs in the order of their times. Their names are a time and the journey. */
    private static List<Path> runs(String id, Path directory) throws IOException {
        if (Files.notExists(directory)) {
            return List.of();
        }
        final Pattern name = Pattern.compile("\\d{8}-\\d{6}-" + Pattern.quote(id) + "(-\\d+)?");
        try (Stream<Path> entries = Files.list(directory)) {
            return entries.filter(entry -> name.matcher(String.valueOf(entry.getFileName())).matches()).sorted().toList();
        }
    }

    /** Whether the run has skipped the journey for the reason in its feature file. */
    private static boolean skipped(JourneyText journey, Path file) throws IOException {
        if (Files.notExists(file)) {
            return false;
        }
        final List<String> lines = Files.readAllLines(file);
        return journey.disabled().filter(reason -> lines.contains(journey.id() + ": " + reason)).isPresent();
    }

    private static Optional<BigDecimal> seconds(List<Played> played, int index, String module, String end) {
        return played.stream().skip(index).findFirst()
                .filter(one -> one.module().equals(module) && one.last().equals(end)).map(Played::seconds);
    }

    /**
     * Splits the timeline into its modules. Each begins with the event {@code entry}. What a surface records after the
     * end of one, such as when it closes, belongs to none.
     *
     * @param whole Whether every line must be readable. A run that was killed can leave half a line.
     */
    private static List<Played> played(Path timeline, boolean whole) throws IOException {
        final List<Played> played = new ArrayList<>();
        if (!whole && Files.notExists(timeline)) {
            return played;
        }
        for (final String line : Files.readAllLines(timeline)) {
            final JsonNode event;
            try {
                event = JSON.readTree(line);
            } catch (IOException ex) {
                if (whole) {
                    throw ex;
                }
                break;
            }
            final BigDecimal at = event.path("at").decimalValue();
            final String kind = event.path("event").asText();
            if (kind.equals("entry")) {
                played.add(new Played(event.path("module").asText(), at, at, kind));
            } else if (!played.isEmpty() && !ENDS.contains(played.get(played.size() - 1).last())) {
                final Played last = played.remove(played.size() - 1);
                played.add(new Played(last.module(), last.from(), at, kind));
            }
        }
        return played;
    }
}
