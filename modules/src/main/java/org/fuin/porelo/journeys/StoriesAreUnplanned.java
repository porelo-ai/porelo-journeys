package org.fuin.porelo.journeys;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.ModuleKind;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/**
 * Makes two new stories in a project at the forge and gives the project to this account. New ones, since Porelo's planner does
 * not build an issue again that it has built once.
 * <p>
 * The credentials are compared with the names that Porelo's lists of the vault and of the credentials give. Neither list names
 * the password of a Matrix account, so a Matrix account that does not belong here goes unnoticed.
 */
@Step("the stories {first} and {second} of the project {project} are not planned yet")
final class StoriesAreUnplanned implements Module {

    /** The forge at which the project lies, as Porelo names it. */
    private static final String INSTANCE = "github@https://github.com/";

    /** The planner knew a new project, as it is now, after about fifteen seconds. */
    private static final Duration LIMIT = Duration.ofMinutes(2);

    private static final long LOOK_AGAIN_MILLIS = 1000;

    private final Workstation workstation;

    private final PlanBoard board;

    StoriesAreUnplanned(Workstation workstation, PlanBoard board) {
        this.workstation = workstation;
        this.board = board;
    }

    @Override
    public ModuleKind kind() {
        return ModuleKind.ENVIRONMENT;
    }

    @Override
    public Entry entry(Context context) throws Exception {
        final PlanStart start = start(context);
        final Porelo porelo = context.reader(Porelo.class);
        return Entry.require("the simulated model answers the agents, as " + SimulatedModel.VARIABLE + "=yes chooses",
                        context.reader(SimulatedModel.class)::isChosen)
                // No key of a real provider may be in reach of the simulated agents, and no credential is replaced.
                .and(Condition.equal("credentials of this account", Set.of(SimulatedModel.CREDENTIAL), porelo::allCredentials))
                .and(Condition.equal("plans of this account that have not ended", List.of(),
                        () -> context.reader(Planner.class).plans().stream().filter(plan -> !plan.hasEnded()).toList()))
                .and(Condition.that("Porelo does not know the project yet",
                        () -> !Files.exists(workstation.projectFile(start.project()))))
                .and(Condition.equal("why the GitHub project cannot take these stories", List.of(),
                        () -> board.strange(start)));
    }

    @Override
    public void act(Context context) throws Exception {
        final PlanStart start = start(context);
        final String project = start.project();
        // What was created last goes first, and the end of a plan still needs the token.
        context.creates(PoreloProject.FORGE_TOKEN, project);
        giveToken(project);
        final Map<String, String> made = new TreeMap<>();
        for (final PlanStart.Issue issue : start.issues()) {
            final String name = board.newName(issue);
            context.creates(PoreloProject.PLANNED_ISSUE, name);
            final String id = board.create(issue, made, name);
            context.saveResult(Results.issue(issue.title()), id);
            made.put(issue.title(), id);
        }
        context.reader(SimulatedModel.class).nameIssues(made);
        context.creates(PoreloProject.PLANNED_PROJECT, board.address() + " " + project);
        board.putBack(start);
        final Path file = workstation.projectFile(project);
        Workstation.createDirectoryOf(file);
        Files.writeString(file, start.content(start.files().stream().filter(each -> each.path().equals("project.yml"))
                .findFirst().orElseThrow(), board.owner(), board.address()));
        awaitStart(context.reader(Planner.class), project, issues(context, start, made::get));
        context.saveResult(Results.PLANNED_PROJECT, project);
    }

    @Override
    public Outcome outcome(Context context) throws Exception {
        final PlanStart start = start(context);
        return Outcome.temporary(Condition.equal("what the forge has that the start has not", List.of(),
                        () -> board.differences(start))).within(LIMIT)
                .and(Outcome.temporary(Condition.equal("issues that only the GitHub project or only the planner has", List.of(),
                        () -> differences(context, start))).within(LIMIT))
                .and(Outcome.lasting(Condition.equal("credentials of this account", Set.of(SimulatedModel.CREDENTIAL, start.project()),
                        context.reader(Porelo.class)::allCredentials)));
    }

    /**
     * The planner first shows what its GitHub adapter has kept of an earlier run, and reads GitHub only when it is asked to. What
     * it still lacks at the end, the outcome names.
     */
    private static void awaitStart(Planner planner, String project, List<String> issues) throws Exception {
        final long end = System.nanoTime() + LIMIT.toNanos();
        while (!(planner.refresh(project) && planner.candidates(project).equals(issues)) && System.nanoTime() < end) {
            Thread.sleep(LOOK_AGAIN_MILLIS);
        }
    }

    /** What a plan can take is read anew with each look, and so is the GitHub project, which does not list a new issue at once. */
    private List<String> differences(Context context, PlanStart start) throws Exception {
        final Map<String, String> made = board.issues();
        final List<String> wanted = issues(context, start, title -> made.getOrDefault(title, "no issue \"" + title + "\""));
        return differences(wanted, context.reader(Planner.class).candidates(start.project()));
    }

    /** One that is offered twice is a difference, too. */
    static List<String> differences(List<String> wanted, List<String> offered) {
        final List<String> atGitHub = new ArrayList<>(wanted);
        offered.forEach(atGitHub::remove);
        final List<String> inPlanner = new ArrayList<>(offered);
        wanted.forEach(inPlanner::remove);
        return Stream.concat(atGitHub.stream().map(issue -> issue + " only at GitHub"),
                inPlanner.stream().map(issue -> issue + " only in the planner")).toList();
    }

    /** The issues of both stories by the names that they got in this run. */
    private static List<String> issues(Context context, PlanStart start, UnaryOperator<String> nameOf) {
        return Stream.of("first", "second").map(each -> start.issueOf(context.value(each)).title()).map(nameOf).sorted().toList();
    }

    private static PlanStart start(Context context) throws IOException {
        return PlanStart.of(context.value("project"));
    }

    /** The token goes through standard input, so that no list of processes shows it. */
    private void giveToken(String name) throws Exception {
        final Process declare = new ProcessBuilder(workstation.poreloCommand("credentials", "declare", "--id=" + name,
                "--holder=PERSON", "--kind=token", "--instance=" + INSTANCE, "--json").words())
                .redirectErrorStream(true).start();
        try {
            declare.getOutputStream().write(board.token().getBytes(StandardCharsets.UTF_8));
            declare.getOutputStream().close();
            if (!declare.waitFor(LIMIT.toSeconds(), TimeUnit.SECONDS)) {
                throw new IllegalStateException("Porelo does not take the token of the forge");
            }
            if (declare.exitValue() != 0) {
                throw new IllegalStateException("Porelo refuses the token of the forge: "
                        + new String(declare.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip());
            }
        } finally {
            // Otherwise it could store the token once the clean-up is through.
            final List<ProcessHandle> all = Stream.concat(declare.descendants(), Stream.of(declare.toHandle())).toList();
            all.forEach(ProcessHandle::destroyForcibly);
            all.forEach(each -> each.onExit().join());
        }
    }
}
