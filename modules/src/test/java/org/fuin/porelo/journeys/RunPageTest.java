package org.fuin.porelo.journeys;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.fuin.provewalk.core.Bindings;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.JourneyReader;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.ModuleCatalog;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.RunListener;
import org.fuin.provewalk.core.Runner;
import org.fuin.provewalk.core.Step;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Harm: a journey that is shown green although it was not, and the output of a command on the page. The green run is one
 * from GitHub as it was kept. The others are made here by Provewalk itself.
 */
class RunPageTest {

    private static final Path KEPT = Path.of("src/test/resources/kept-run");

    private static final List<String> NIGHT =
            List.of("install", "work-with-agent", "review-in-intellij", "start-in-window");

    private static final String OUTPUT = "token-of-the-person";

    private static final String WALK = """
            Feature: Walk <through> the door

              Scenario: One way
                Given the door is there
                When the door is opened
                And the door is closed
            """;

    @TempDir
    private Path directory;

    private Path journeys;

    private Path records;

    /** What the first sentence saves as the model, if anything. */
    private String model = "";

    @BeforeEach
    void createFolders() throws IOException {
        journeys = Files.createDirectory(directory.resolve("journeys"));
        records = Files.createDirectory(directory.resolve("records"));
        Files.writeString(journeys.resolve("walk.feature"), WALK);
    }

    @Test
    void showsAKeptRunWithTheJourneyThatItSkipped() {
        final RunPage page = RunPage.of(KEPT.resolve("journeys"), "success", KEPT, true, NIGHT);

        assertThat(page.confirmed()).as("the records confirm the green run").isTrue();
        assertThat(marks(page)).as("the marks of the four journeys").containsExactly("✅", "✅", "✅", "⏭️");
        assertThat(page.text()).as("what was tested, how long, and why one did not run").contains(
                "✅ Every journey that ran has passed.", "<code>0.5.1~snapshot.738</code>",
                "<code>work-with-agent.feature</code></td><td>–</td><td>5 min 52 s</td>",
                "Skipped: it needs an SSH key and a token for GitHub",
                "<i>When</i> the person opens the console of task &quot;console&quot;");
        assertThat(page.text()).as("what only the records hold").doesNotContain("apt install", "snapshot.142",
                "850325566e0909d5cd093ac67a0cf840c243af7d");
    }

    @Test
    void showsWhereAJourneyFailedAndNothingOfWhatACommandWrote() throws Exception {
        play(() -> {
            throw new IOException("exit code 1, standard error: " + OUTPUT);
        });
        Files.writeString(journeys.resolve("walk-later.feature"), WALK);

        final RunPage page = page("failure", "walk", "walk-later");

        assertThat(page.confirmed()).as("a failed run").isFalse();
        assertThat(marks(page)).as("the failed journey and the one after it").containsExactly("❌", "⏭️");
        assertThat(steps(page)).as("the marks of all sentences").containsExactly("✅", "❌", "⏭️", "⏭️", "⏭️", "⏭️");
        assertThat(page.text()).as("the place at once, without folding out").contains("<details open>",
                "Failed at step 2 of 3, while it was carried out", "<b><i>When</i> the door is opened</b>",
                "Walk &lt;through&gt; the door", "Not run: the run ended before it");
        assertThat(page.text()).as("the output of the command").doesNotContain(OUTPUT);
        assertThat(Files.readString(run().resolve("checkpoint.json"))).as("the record does hold it").contains(OUTPUT);
    }

    @Test
    void showsAJourneyThatWasKilledAsFailedAtItsRunningStep() throws Exception {
        // What a killed process leaves is what lies there while the step runs.
        final Path left = directory.resolve("left");
        play(() -> copy(records, left));

        final RunPage page = RunPage.of(journeys, "failure", left, true, List.of("walk"));

        assertThat(marks(page)).as("the mark of the journey").containsExactly("❌");
        assertThat(steps(page)).as("the marks of its sentences").containsExactly("✅", "❌", "⏭️");
        assertThat(page.text()).as("that it did not fail by itself").contains("Ended from outside during step 2 of 3");
    }

    @Test
    void doesNotConfirmAGreenRunOfWhichAJourneyIsMissing() throws Exception {
        final RunPage page = page("success", "walk");

        assertThat(page.confirmed()).as("no record at all").isFalse();
        assertThat(marks(page)).as("the mark of the journey").containsExactly("⏭️");
        assertThat(page.text()).as("the verdict").contains("❌ The run ended green, but its records do not confirm that.")
                .doesNotContain("✅");
    }

    @Test
    void doesNotTakeASkipWithoutTheReasonInTheFileForOne() throws Exception {
        Files.writeString(records.resolve("skipped.txt"), "walk: " + OUTPUT + "\n");

        final RunPage page = page("success", "walk");

        assertThat(page.confirmed()).as("nobody has disabled the journey").isFalse();
        assertThat(page.text()).as("a text out of the records").doesNotContain(OUTPUT);
    }

    @Test
    void neverShowsAJourneyGreenWhoseRecordsHaveAGap() throws Exception {
        play(() -> {
        });
        assertThat(marks(page("success", "walk"))).as("the untouched records").containsExactly("✅");
        final Path checkpoint = run().resolve("checkpoint.json");
        final Path timeline = run().resolve("timeline.jsonl");
        final String saved = Files.readString(checkpoint);
        final String events = Files.readString(timeline);

        for (final String broken : List.of("", "{", saved.replace("PASSED", "RUNNING"), saved.replace("PASSED", "CLEANED"),
                saved.replace("the door is opened", "the window is opened"), saved.replace("\"walk\"", "\"other\""),
                saved.replace("\"resumed\" : false", "\"resumed\" : true"),
                saved.replaceFirst("(?s), \\{\\s+\"module\" : \"close-door\".*?\\} \\]", " ]"))) {
            assertThat(broken).as("the change took place").isNotEqualTo(saved);
            Files.writeString(checkpoint, broken);
            assertNotGreen(broken);
        }
        Files.writeString(checkpoint, saved);
        for (final String broken : List.of("", events.substring(0, events.length() - 20),
                events.replaceFirst("(?m)^.*\"open-door\",\"event\":\"passed\".*\n", ""))) {
            assertThat(broken).as("the change took place").isNotEqualTo(events);
            Files.writeString(timeline, broken);
            assertNotGreen(broken);
        }
        Files.delete(timeline);
        assertNotGreen("no timeline");
    }

    @Test
    void doesNotChooseBetweenTwoRunsOfAJourney() throws Exception {
        play(() -> {
        });
        copy(run(), records.resolve("runs/20000101-000000-walk"));

        assertThat(marks(page("success", "walk"))).as("one of them could have failed").containsExactly("❌");
    }

    @Test
    void showsEachRunOfAJourneyWithItsModel() throws Exception {
        model = Results.SIMULATED;
        play(() -> {
        });
        Files.move(run(), records.resolve("runs/20000101-000000-walk"));
        model = Results.REAL;
        play(() -> {
        });

        final RunPage page = page("success", "walk=simulated", "walk=real");

        assertThat(page.confirmed()).as("both runs passed with the model that was ordered").isTrue();
        assertThat(models(page)).as("the models").containsExactly("simulated", "real");
        assertThat(page("success", "walk=simulated", "walk=simulated").confirmed()).as("the other model was ordered").isFalse();
        assertThat(marks(page("success", "walk=simulated", "walk=real", "walk=simulated"))).as("a run is missing")
                .containsExactly("✅", "✅", "⏭️");
    }

    @Test
    void doesNotConfirmAModelThatTheRecordDoesNotName() throws Exception {
        play(() -> {
        });

        final RunPage page = page("success", "walk=simulated");

        assertThat(page.confirmed()).as("nobody knows which model it was").isFalse();
        assertThat(page.text()).as("the reason").contains("The records do not show that its model was simulated");
    }

    @Test
    void isRedIfTheRunFailedOutsideOfAJourney() throws Exception {
        Files.writeString(journeys.resolve("walk-later.feature"), WALK);
        play(() -> {
        });

        assertThat(page("failure", "walk").text()).as("the verdict").contains("❌ The run failed, but not in a journey.");
        assertThat(page("failure", "walk", "walk-later").text()).as("the verdict with a journey that was not reached")
                .contains("❌ The run failed, but not in a journey.");
        assertThat(page("cancelled", "walk").text()).as("the verdict").contains("❌ The run was cancelled.");
        assertThat(page("skipped", "walk").text()).as("the verdict").contains("❌ The run ended before the first journey.");
    }

    @Test
    void readsOnlyTheRunsOfAnAccountWhoseResultsWereNotKept() throws Exception {
        Files.writeString(journeys.resolve("later.feature"), "# Disabled at night: no key\n" + WALK);
        play(() -> {
        });
        Files.writeString(records.resolve("packages.txt"), "porelo 1:" + OUTPUT + "\n");

        final RunPage page = RunPage.of(journeys, "cancelled", records, false, List.of("walk", "later"));

        assertThat(marks(page)).as("the journey that ran and the disabled one").containsExactly("✅", "⏭️");
        assertThat(page.text()).as("why the second one did not run").contains("Skipped: no key", "no results");
        assertThat(page.text()).as("a file that nobody has searched").doesNotContain(OUTPUT);
        assertThat(page.confirmed()).as("a run without results").isFalse();
    }

    @Test
    void endsWithAnErrorIfAGreenRunIsNotConfirmed() throws Exception {
        final String none = directory.resolve("none").toString();
        assertThat(exitCode("success", records.toString(), none)).as("green without a record").isOne();
        assertThat(exitCode("failure", records.toString(), none)).as("the run is red already").isZero();
        play(() -> {
        });
        assertThat(exitCode("success", records.toString(), none)).as("green with its records").isZero();
        assertThat(exitCode("success", none, records.toString())).as("green, but nothing kept").isOne();
    }

    private int exitCode(String outcome, String results, String account) {
        return RunPage.write(List.of(journeys.toString(), outcome, results, account, "walk"),
                new PrintStream(OutputStream.nullOutputStream()));
    }

    @Test
    void doesNotCallAStepNotRunIfTheRecordsCannotBeRead() throws Exception {
        play(() -> {
        });
        Files.writeString(run().resolve("checkpoint.json"), "{");

        assertThat(steps(page("failure", "walk"))).as("nothing is known").containsExactly("❔", "❔", "❔");
    }

    @Test
    void doesNotNameAFailedStepThatContradictsTheJourney() throws Exception {
        play(() -> {
            throw new IOException(OUTPUT);
        });
        final Path checkpoint = run().resolve("checkpoint.json");
        Files.writeString(checkpoint, Files.readString(checkpoint).replace("the door is opened", OUTPUT));

        assertThat(page("failure", "walk").text()).as("a sentence that the journey does not have")
                .contains("contradict themselves").doesNotContain(OUTPUT);
    }

    @Test
    void acceptsAnEventThatFollowsTheEndOfAStep() throws Exception {
        play(() -> {
        });
        final Path timeline = run().resolve("timeline.jsonl");
        Files.writeString(timeline, Files.readString(timeline)
                + "{\"at\":9.000,\"module\":\"close-door\",\"event\":\"command-ended\",\"exitCode\":0}\n");

        assertThat(marks(page("success", "walk"))).as("a surface that closes late").containsExactly("✅");
    }

    @Test
    void canShowEveryJourneyOfThisRepository() throws IOException {
        final Path all = Path.of("../journeys");
        final List<String> ids;
        try (Stream<Path> files = Files.list(all)) {
            ids = files.map(file -> file.getFileName().toString()).filter(name -> name.endsWith(".feature"))
                    .map(name -> name.replace(".feature", "")).toList();
        }

        assertThat(ids).as("a wrong folder would have none and pass").containsAll(NIGHT);
        for (final String id : ids) {
            assertThat(JourneyText.read(all, id).sentences()).as(id).isNotEmpty();
        }
    }

    private void assertNotGreen(String broken) {
        final RunPage page = page("success", "walk");
        assertThat(page.confirmed()).as("confirmed with: %s", broken).isFalse();
        assertThat(marks(page)).as("the mark with: %s", broken).containsExactly("❌");
    }

    private RunPage page(String outcome, String... ids) {
        return RunPage.of(journeys, outcome, records, true, List.of(ids));
    }

    /** The first column of the table with the journeys. */
    private static List<String> marks(RunPage page) {
        return all("<tr><td>([^<]+)</td>", page);
    }

    /** The fourth column of the table with the journeys. */
    private static List<String> models(RunPage page) {
        return all("</code></td><td>([^<]*)</td>", page);
    }

    /** What stands before each sentence in the cells of the journeys. */
    private static List<String> steps(RunPage page) {
        return all("(?:</summary>|<br>)(\\S+) ", page);
    }

    private static List<String> all(String pattern, RunPage page) {
        return Pattern.compile(pattern).matcher(page.text()).results().map(found -> found.group(1)).toList();
    }

    private Path run() throws IOException {
        try (Stream<Path> runs = Files.list(records.resolve("runs"))) {
            return runs.findFirst().orElseThrow();
        }
    }

    private static void copy(Path from, Path to) throws IOException {
        try (Stream<Path> files = Files.walk(from)) {
            for (final Path file : files.toList()) {
                Files.copy(file, to.resolve(from.relativize(file).toString()));
            }
        }
    }

    private void play(Action opening) throws Exception {
        final ModuleCatalog modules = ModuleCatalog.of(new SeeDoor(model), new OpenDoor(opening), new CloseDoor());
        final Bindings bindings = Bindings.builder().build();
        new Runner(bindings, records.resolve("runs"), new RunListener() {
        }).run(new JourneyReader(modules, bindings).read(journeys.resolve("walk.feature")));
    }

    /** What happens while the door is opened. */
    private interface Action {
        void run() throws Exception;
    }

    /** A module that finds and leaves everything in order. */
    private abstract static class Quiet implements Module {

        @Override
        public Entry entry(Context context) {
            return Entry.none();
        }

        @Override
        public void act(Context context) throws Exception {
            // Nothing to do.
        }

        @Override
        public Outcome outcome(Context context) {
            return Outcome.lasting("in order", () -> true);
        }
    }

    @Step("the door is there")
    private static final class SeeDoor extends Quiet {

        private final String model;

        SeeDoor(String model) {
            this.model = model;
        }

        @Override
        public void act(Context context) {
            if (!model.isEmpty()) {
                context.saveResult(Results.MODEL, model);
            }
        }
    }

    @Step("the door is opened")
    private static final class OpenDoor extends Quiet {

        private final Action action;

        OpenDoor(Action action) {
            this.action = action;
        }

        @Override
        public void act(Context context) throws Exception {
            action.run();
        }
    }

    @Step("the door is closed")
    private static final class CloseDoor extends Quiet {
    }
}
