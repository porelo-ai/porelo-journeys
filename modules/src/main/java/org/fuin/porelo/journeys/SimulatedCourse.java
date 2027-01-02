package org.fuin.porelo.journeys;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Outcome;

/** The course that a run with the simulated model takes: what its agents asked and handed in. Two runs must take the same. */
final class SimulatedCourse {

    /** Porelo tells an agent at rest within about ten seconds of a new file. The rest is for a slow machine. */
    private static final Duration ANSWERS_LIMIT = Duration.ofMinutes(1);

    private static final long LOOK_AGAIN_MILLIS = 300;

    private SimulatedCourse() {
    }

    /** Adds to an outcome that the agent of a task has asked for all its answers and nobody else was asked. */
    static Outcome complete(Context context, String task, Outcome outcome) {
        final SimulatedModel model = context.reader(SimulatedModel.class);
        // Later requests would make each run different, and an agent that stops too early would go unnoticed.
        final Outcome done = model.isChosen() ? outcome.and(Outcome.temporary(Condition.equal(
                "answers of the simulated model that the agent has not asked for", List.of(), () -> model.unused(task)))
                .within(ANSWERS_LIMIT)) : outcome;
        return context.reader(ModelTraffic.class).with(done);
    }

    /** Waits until the agent of a task has asked for all its answers, since what is saved before would miss some. */
    static void await(Context context, String task) throws Exception {
        final SimulatedModel model = context.reader(SimulatedModel.class);
        final long end = System.nanoTime() + ANSWERS_LIMIT.toNanos();
        while (model.isChosen() && !model.unused(task).isEmpty()) {
            if (System.nanoTime() > end) {
                throw new IllegalStateException("The agent of " + task + " has not asked for these answers of the simulated model: "
                        + model.unused(task));
            }
            Thread.sleep(LOOK_AGAIN_MILLIS);
        }
    }

    /** Saves it, if the run uses the simulated model. The results are what each task has handed in. */
    static void save(Context context, List<String> results) throws Exception {
        final SimulatedModel model = context.reader(SimulatedModel.class);
        if (model.isChosen()) {
            context.saveResult(Results.MODEL_REQUESTS, String.join("\n", model.requests()));
            context.saveResult(Results.MODEL_OUTCOMES, String.join("\n", results));
        }
    }

    /** The files of a commit that a task has handed in, without the commit's id, which has the time in it. */
    static String files(Context context, String task, Path repository, String commit) throws Exception {
        return task + ": files " + context.reader(Git.class).tree(repository, commit);
    }
}
