package org.fuin.porelo.journeys;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.fuin.provewalk.core.Timeline;
import org.fuin.provewalk.display.Viewer;
import org.fuin.provewalk.surface.desktop.App;
import org.fuin.provewalk.surface.desktop.AppFailedException;
import org.fuin.provewalk.surface.desktop.Element;
import org.jspecify.annotations.Nullable;

/** Starts work in Porelo's window. Its controls are found by what they say, in English. */
final class WindowTasks implements WindowSurface, AutoCloseable {

    static final String NEW_WORK = "New work";

    static final String PROJECT = "Project";

    static final String TO_REPOSITORIES = "Next: the repositories";

    static final String CHOOSE_CHECKOUT = "Choose checkout";

    static final String FOLDERS = "Filter these folders, or type a path";

    /** How the list of folders marks one that Git knows. */
    static final String IS_CHECKOUT = "checkout";

    static final String USE_CHECKOUT = "Use this checkout";

    static final String PULL_REQUEST = "Pull request";

    static final String GUARDED = "Guarded";

    static final String REQUEST = "What the agent is told besides (optional)";

    /** An agent can say itself that it is done. */
    static final Set<String> FINISHED = Set.of("The run is finished: its agent ended.",
            "The run is finished: its agent said its work is done.");

    static final String FORGES = "From my forges";

    static final String SEARCH = "Search the repositories of my forges";

    static final String NAME = "Its name";

    static final String TO_TASK = "Next: the task";

    static final String CHOOSE_AGENT = "Choose an agent";

    static final String AGENT = "Claude Code";

    static final String MODEL = "Model";

    static final String USE_SSH = "Use SSH for these repositories";

    static final String CHECKING = "Wait for the machine to say whether work can start.";

    static final String TO_CHECK = "Check and start";

    static final String START = "Start it";

    static final String WORK = "Work";

    static final String TASKS = "Tasks";

    static final String LIST = "List";

    static final String MACHINES = "My machines";

    static final String ANOTHER_MACHINE = "Add a machine…";

    static final String REFRESH_MACHINES = "Refresh every machine now";

    static final String WHICH_SERVER = "Which server do I need?";

    /** The suggestion ends with the words to look for at a provider. */
    static final String LOOK_FOR = "Look for: ";

    static final String BACK_TO_MACHINES = "Back to My machines";

    static final String NEEDS_YOU = "Needs you";

    /** More steps than the page needs do no harm. */
    private static final int TO_THE_SUGGESTION = 30;

    /** Which of them a title has depends on the Flutter that the window was built with. */
    private static final Set<String> TITLE_ROLES = Set.of("header", "heading");

    private static final String BOX = "check box";

    /** How the page of a start says that the task is up. It opens no terminal. */
    static final String UP = "Finished.";

    /** It took 3 s on a virtual machine with 4 processors. */
    private static final Duration START_LIMIT = Duration.ofMinutes(1);

    /** Building the task image takes about two minutes. */
    private static final Duration BUILD_LIMIT = Duration.ofMinutes(15);

    /** A review took two and a half minutes. Porelo itself lets an agent work for up to 30 minutes. */
    private static final Duration REVIEW_LIMIT = Duration.ofMinutes(15);

    /** How the window names a pull request once it is chosen: its number, its target, and its title. */
    private static final Pattern CHOSEN_PULL_REQUEST = Pattern.compile("#\\d+ into \\S+ · (.*)");

    /** The window asked the forge for at most 9 s before it offered SSH. A forge that takes a token over https needs none. */
    private static final Duration SSH_LIMIT = Duration.ofSeconds(20);

    /** How the window says which directory a chosen repository gets. */
    private static final Pattern DIRECTORY = Pattern.compile("→ (\\S+)/$");

    /** How the window says that the list of repositories is complete. */
    private static final Pattern COUNT = Pattern.compile("\\d+ repositories");

    /** How the window says that an operation has failed. */
    private static final Pattern FAILED = Pattern.compile("\\(exit code \\d+\\)|^It ended with code \\d+\\.");

    /** How the window says that an agent has handed in something. */
    private static final Pattern WAITING = Pattern.compile("(1 commit waits|\\d+ commits wait) at the gate");

    private static final long LOOK_AGAIN_MILLIS = 300;

    private final WindowProgram program;

    private final Timeline timeline;

    private final Viewer viewer;

    private final Duration limit;

    private final SimulatedModel model;

    private @Nullable App open;

    WindowTasks(WindowProgram program, Timeline timeline, Viewer viewer, SimulatedModel model) {
        this.model = model;
        this.program = program;
        this.timeline = timeline;
        this.viewer = viewer;
        this.limit = program.limit();
    }

    @Override
    public void open() throws Exception {
        if (open != null) {
            throw new IllegalStateException("The window is already open");
        }
        final App app = program.start(timeline, viewer);
        open = app;
        app.awaitReady("the page \"" + WORK + "\"", page(WORK), START_LIMIT);
        // It begins with the page that the person saw last.
        if (app.elements().stream().noneMatch(title(WORK))) {
            goTo(app, WORK);
        }
        app.await(button(NEW_WORK), Element.button(NEW_WORK), limit);
        app.read();
    }

    @Override
    public boolean showsWork() throws Exception {
        return shows(Element.button(NEW_WORK));
    }

    @Override
    public void beginTask(String project) throws Exception {
        final App app = app();
        app.click(button(NEW_WORK), Element.button(NEW_WORK), limit);
        app.await(button(PROJECT), Element.button(PROJECT), limit);
        app.read();
        // The window chooses the only project by itself.
        if (!shows(chosen(project))) {
            app.click(button(PROJECT), Element.button(PROJECT), limit);
            app.click(button(project), Element.button(project).and(Element.button(PROJECT).negate()), limit);
        }
        app.await("the project " + project, chosen(project), limit);
        app.read();
    }

    @Override
    public boolean preparesTaskIn(String project) throws Exception {
        return shows(chosen(project));
    }

    @Override
    public void chooseCheckout(String checkout) throws Exception {
        final App app = app();
        app.click(button(TO_REPOSITORIES), Element.button(TO_REPOSITORIES), limit);
        app.click(button(CHOOSE_CHECKOUT), Element.button(CHOOSE_CHECKOUT), limit);
        app.fill("the filter", Element.field(FOLDERS).or(element -> element.role().equals(Element.FIELD)
                && element.value().equals(checkout)), checkout, limit);
        app.click("the checkout " + checkout, element -> element.role().equals(Element.BUTTON)
                && element.lines().equals(List.of(checkout, IS_CHECKOUT)), limit);
        app.click(button(USE_CHECKOUT), Element.button(USE_CHECKOUT), limit);
        app.await("the field \"" + PULL_REQUEST + "\"", Element.says(PULL_REQUEST), limit);
        app.read();
    }

    @Override
    public boolean offersPullRequests() throws Exception {
        return shows(Element.says(PULL_REQUEST));
    }

    @Override
    public void choosePullRequest(String title) throws Exception {
        final App app = app();
        app.click("the field \"" + PULL_REQUEST + "\"", Element.says(PULL_REQUEST), limit);
        app.read();
        app.click("the pull request " + title, Element.button(title), limit);
        app.await("the chosen pull request", element -> pullRequest(element).equals(Optional.of(title)), limit);
        app.await("the answer \"" + GUARDED + "\"", Element.says(GUARDED), limit);
        app.read();
        app.screenshot("pull-request");
        app.read();
    }

    @Override
    public boolean reviewIsGuarded() throws Exception {
        return shows(Element.says(GUARDED).and(element -> element.states().contains("checked")));
    }

    @Override
    public String chosenPullRequest() throws Exception {
        return app().elements().stream().flatMap(element -> pullRequest(element).stream()).findFirst().orElse("");
    }

    @Override
    public void review(String request) throws Exception {
        final App app = app();
        app.click(button(TO_TASK), Element.button(TO_TASK), limit);
        chooseAgent(app);
        app.fill("what the agent is told", Element.field(REQUEST), request, limit);
        app.read();
        app.click(button(TO_CHECK), Element.button(TO_CHECK), limit);
        app.await("the request in what will be started", Element.says(request), limit);
        app.screenshot("before-the-review");
        app.read();
        app.click(button(START), Element.button(START), limit);
        app.read();
        app.pause();
        awaitEnd(app, "the end of the review", element -> element.lines().stream().anyMatch(FINISHED::contains), REVIEW_LIMIT);
        app.watch();
        app.screenshot("reviewed");
        app.read();
    }

    @Override
    public void chooseRepositories(List<String> repositories) throws Exception {
        final App app = app();
        app.click(button(TO_REPOSITORIES), Element.button(TO_REPOSITORIES), limit);
        app.click(button(FORGES), Element.button(FORGES), limit);
        // The search shows its label only while it is empty.
        final Predicate<Element> search = Element.field(SEARCH).or(element -> element.role().equals(Element.FIELD)
                && !element.lines().contains(NAME) && repositories.contains(element.value()));
        app.pause();
        // The list is long, and a repository further down is not there before somebody searches for it.
        app.await("the list of repositories", element -> element.lines().stream().anyMatch(COUNT.asMatchPredicate()), limit);
        app.watch();
        for (final String repository : repositories) {
            app.fill("the search", search, repository, limit);
            app.click("the repository " + repository, box(repository), limit);
            app.await("the chosen repository " + repository,
                    element -> directory(element).equals(Optional.of(repository)), limit);
        }
        // The window first asks every forge whether it can be reached without SSH.
        app.pause();
        // Nothing in the window says that it has asked and needs no SSH, so this ends only with the time.
        final boolean sshOffered = appears(Element.button(USE_SSH), limit.compareTo(SSH_LIMIT) < 0 ? limit : SSH_LIMIT);
        app.watch();
        app.read();
        if (sshOffered) {
            app.click(button(USE_SSH), Element.button(USE_SSH), limit);
            app.awaitGone(button(USE_SSH), Element.says(USE_SSH), limit);
        }
        app.screenshot("repositories");
        app.read();
    }

    /** Whether the window shows at least one such element within the limit. */
    private boolean appears(Predicate<Element> wanted, Duration within) throws Exception {
        final long end = System.nanoTime() + within.toNanos();
        while (app().elements().stream().noneMatch(wanted)) {
            if (System.nanoTime() > end) {
                return false;
            }
            Thread.sleep(LOOK_AGAIN_MILLIS);
        }
        return true;
    }

    @Override
    public Set<String> chosenRepositories() throws Exception {
        final Set<String> chosen = new TreeSet<>();
        app().elements().forEach(element -> directory(element).ifPresent(chosen::add));
        return chosen;
    }

    @Override
    public void nameCheckout(String name) throws Exception {
        final App app = app();
        app.fill("the name of the checkout", Element.field(NAME), name, limit);
        app.read();
    }

    @Override
    public String checkoutName() throws Exception {
        return app().await("the name of the checkout", Element.field(NAME), limit).value();
    }

    /** The last page is read before the start, so that nothing else is started than what the journey says. */
    @Override
    public void startTask(String task) throws Exception {
        final App app = app();
        app.click(button(TO_TASK), Element.button(TO_TASK), limit);
        chooseAgent(app);
        if (program.model().isPresent()) {
            app.fill("the model", Element.field(MODEL), program.model().get(), limit);
        }
        app.read();
        app.pause();
        app.awaitGone("the check before the start", Element.says(CHECKING), limit);
        app.watch();
        app.click(button(TO_CHECK), Element.button(TO_CHECK), limit);
        app.await("the task " + task + " in what will be started", element -> element.lines().equals(List.of("Name", task)),
                limit);
        app.screenshot("before-the-start");
        app.read();
        app.click(button(START), Element.button(START), limit);
        app.read();
        app.pause();
        awaitEnd(app, "the running task " + task, Element.says(UP), BUILD_LIMIT);
        app.watch();
        app.read();
        app.screenshot("running-task");
    }

    /** The page opens with the terminals if the person saw them last. */
    @Override
    public void showTasks() throws Exception {
        final App app = app();
        app.comeBack();
        goTo(app, TASKS);
        app.click(button(LIST), Element.button(LIST), limit);
        if (!appears(WindowTasks::isTask, limit)) {
            throw new AppFailedException("No task in the list. Screenshot: " + app.screenshot("stopped"));
        }
        app.read();
        app.screenshot("tasks");
    }

    @Override
    public Set<String> shownTasks() throws Exception {
        final Set<String> shown = new TreeSet<>();
        app().elements().stream().filter(WindowTasks::isTask).forEach(element -> shown.add(element.value()));
        return shown;
    }

    @Override
    public void showMachines() throws Exception {
        final App app = app();
        goTo(app, MACHINES);
        app.await(button(REFRESH_MACHINES), Element.button(REFRESH_MACHINES), limit);
        app.read();
        app.screenshot("machines");
    }

    @Override
    public boolean offersAnotherMachine() throws Exception {
        // A button with the same name stands at the top of every page.
        return shows(Element.button(REFRESH_MACHINES))
                && app().elements().stream().filter(Element.button(ANOTHER_MACHINE)).count() == 2;
    }

    @Override
    public void suggestServer() throws Exception {
        final App app = app();
        app.click(button(WHICH_SERVER), Element.button(WHICH_SERVER), limit);
        app.await("the suggested server", element -> element.label().contains(LOOK_FOR), limit);
        app.read();
        // The questions stand above the suggestion, and together they can be longer than the window.
        app.turnWheel("the page of the suggestion", Element.says(WHICH_SERVER), TO_THE_SUGGESTION, limit);
        app.read();
        app.screenshot("suggested-server");
        app.click(button(BACK_TO_MACHINES), Element.button(BACK_TO_MACHINES), limit);
        app.await(button(REFRESH_MACHINES), Element.button(REFRESH_MACHINES), limit);
    }

    @Override
    public PlanPages plans() {
        return new WindowPlans(app(), limit);
    }

    @Override
    public MachineSetup machineSetup() {
        return new WindowMachineSetup(app(), limit);
    }

    @Override
    public void showWaiting(String task) throws Exception {
        final App app = app();
        goTo(app, NEEDS_YOU);
        app.pause();
        app.await("the waiting commit of " + task, waiting(task), program.changeLimit());
        app.watch();
        app.read();
        app.screenshot("needs-you");
    }

    @Override
    public boolean showsWaiting(String task) throws Exception {
        return shows(waiting(task));
    }

    /** Ends the window, also if the run has stopped. The task goes on. */
    @Override
    public void close() throws Exception {
        if (open != null) {
            open.close();
            open = null;
        }
    }

    private void chooseAgent(App app) throws Exception {
        // Screen readers are told that the field is a button only for a review.
        app.click("the field \"" + CHOOSE_AGENT + "\"", Element.says(CHOOSE_AGENT), limit);
        app.click("the agent " + AGENT, element -> element.role().equals(Element.BUTTON)
                && element.label().startsWith(AGENT + " "), limit);
    }

    /** Waits for what the person started. The window says it when that has failed, but not that an agent got no answer. */
    private void awaitEnd(App app, String what, Predicate<Element> wanted, Duration within) throws Exception {
        final Predicate<Element> failed = element -> FAILED.matcher(element.label()).find();
        final Predicate<Element> ended = failed.or(wanted);
        final long limitEnd = System.nanoTime() + within.toNanos();
        while (app.elements().stream().noneMatch(ended) && System.nanoTime() < limitEnd) {
            model.requireAnswers();
            Thread.sleep(LOOK_AGAIN_MILLIS);
        }
        // The agent may have ended because of it.
        model.requireAnswers();
        final Element end = app.await(what, ended, limit);
        if (failed.test(end)) {
            throw new AppFailedException("The window could not bring " + what + ": " + end.label() + ". Screenshot: "
                    + app.screenshot("stopped"));
        }
    }

    private boolean shows(Predicate<Element> wanted) throws Exception {
        return open != null && open.elements().stream().filter(wanted).count() == 1;
    }

    /** A resumed run has no window, and what was chosen in it is gone. */
    private App app() {
        if (open == null) {
            throw new IllegalStateException("The window is not open. Run the journey again from its beginning");
        }
        return open;
    }

    private static String button(String name) {
        return "the button \"" + name + "\"";
    }

    /** Opens a page from the menu at the side, where every entry says its name twice. */
    private void goTo(App app, String page) throws Exception {
        app.click("the page \"" + page + "\"", page(page), limit);
        app.await("the title \"" + page + "\"", title(page), limit);
    }

    private static Predicate<Element> page(String name) {
        return element -> element.role().equals(Element.BUTTON)
                && element.lines().stream().filter(name::equals).count() == 2;
    }

    private static Predicate<Element> title(String page) {
        return element -> TITLE_ROLES.contains(element.role()) && element.label().equals(page);
    }

    private static Optional<String> pullRequest(Element element) {
        return element.lines().contains(PULL_REQUEST)
                ? element.lines().stream().map(CHOSEN_PULL_REQUEST::matcher).filter(Matcher::matches).map(found -> found.group(1))
                        .findFirst()
                : Optional.empty();
    }

    /** A row of the list has the name of its task as its value. The only other field there is the filter, which is empty. */
    private static boolean isTask(Element element) {
        return element.role().equals(Element.FIELD) && !element.value().isEmpty();
    }

    private static Predicate<Element> waiting(String task) {
        return element -> element.lines().stream().anyMatch(line -> line.startsWith(task + ": ")
                && WAITING.matcher(line.substring(task.length() + 2)).matches());
    }

    private static Predicate<Element> chosen(String project) {
        return Element.button(PROJECT).and(Element.says(project));
    }

    /** The box of a repository that is not chosen yet. */
    private static Predicate<Element> box(String repository) {
        return Element.says(repository).and(element -> element.role().equals(BOX) && !element.states().contains("checked"));
    }

    private static Optional<String> directory(Element element) {
        return element.lines().stream().flatMap(line -> {
            final Matcher directory = DIRECTORY.matcher(line);
            return directory.find() ? Stream.of(directory.group(1)) : Stream.empty();
        }).findFirst();
    }
}
