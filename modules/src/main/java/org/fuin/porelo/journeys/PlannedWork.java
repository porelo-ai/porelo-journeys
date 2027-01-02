package org.fuin.porelo.journeys;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.fuin.provewalk.core.Context;

/** What the modules of a plan share: the plan of this run and its issues. */
final class PlannedWork {

    private final Context context;

    PlannedWork(Context context) {
        this.context = context;
    }

    String project() {
        return context.result(Results.PLANNED_PROJECT);
    }

    PlanStart start() throws Exception {
        return PlanStart.of(project());
    }

    /** Repository and number that an issue or a story got in this run. */
    String id(String title) {
        return context.result(Results.issue(title));
    }

    /** The story of an issue, as {@link #id} names it. */
    String storyOf(String issue) throws Exception {
        return id(Objects.requireNonNull(start().issue(issue).story(), issue + " belongs to no story"));
    }

    /** The titles of the stories by the names they got in this run. */
    Map<String, String> stories() throws Exception {
        return start().issues().stream().filter(issue -> issue.story() == null)
                .collect(Collectors.toMap(issue -> id(issue.title()), PlanStart.Issue::title));
    }

    /** The plans of the project that have not ended, which are none or one in a run. The planner also keeps those of earlier runs. */
    List<Planner.Plan> plans() throws Exception {
        return context.reader(Planner.class).plans().stream().filter(plan -> plan.project().equals(project()) && !plan.hasEnded()).toList();
    }

    /** The plan of this run as it is now. */
    Planner.Plan plan() throws Exception {
        final String id = context.result(Results.PLAN);
        return context.reader(Planner.class).plans().stream().filter(plan -> plan.id().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalStateException("The planner does not know the plan " + id + " any more"));
    }

    /** What has happened in the plan. Nothing can happen any more once an agent got no answer. */
    List<Planner.Event> events() throws Exception {
        context.reader(SimulatedModel.class).requireAnswers();
        return context.reader(Planner.class).events(plan());
    }

    /** What has happened with an issue, of one kind. */
    List<Planner.Event> events(String kind, String issue) throws Exception {
        return events().stream().filter(event -> event.kind().equals(kind) && event.concerns(issue)).toList();
    }

    /** All tasks of the project. */
    List<Porelo.Task> tasks() throws Exception {
        return context.reader(Porelo.class).tasks().stream().filter(task -> task.project().equals(project())).toList();
    }
}
