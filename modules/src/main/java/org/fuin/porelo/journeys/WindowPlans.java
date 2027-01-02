package org.fuin.porelo.journeys;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import org.fuin.provewalk.surface.desktop.App;
import org.fuin.provewalk.surface.desktop.AppFailedException;
import org.fuin.provewalk.surface.desktop.Element;

/** Works on the plans in Porelo's window. Its controls are found by what they say, in English. */
final class WindowPlans implements PlanPages {

    static final String PLANS = "Plans";

    static final String NEW_PLAN = "+ New plan";

    /** How the line below the list of plans begins. It is there only once the list has been read. */
    static final String LIST_READ = "Read from the planner of ";

    static final String ADD = "Add stories and issues";

    /** The box of a story in the list, before the name of the story. */
    static final String PICK = "Pick the ready issues of ";

    static final String OPEN_ANALYSIS = "Open analysis";

    static final String START_ANALYSIS = "Start analysis";

    /** It stays there until the person has accepted the analysis. */
    static final String RUNS = "Analysis running";

    static final String ACCEPT_ANALYSIS = "Accept analysis";

    /** Asked for when the person has not decided every point. */
    static final String ACCEPT_ALL = "Yes, accept ";

    static final String ACCEPTED = "Accepted. The accepted points are written into the issues, and the agents have ended.";

    static final String SHOW_DRAFT = "View the whole plan";

    static final String RELEASE = "Release";

    static final String LIMITS = "You release";

    static final String DEPUTY_ON = "Deputy on";

    static final String RELEASED = "Released into the plan ";

    static final String NEEDS_YOU = "Needs you";

    /** How the line about an issue ends that waits for the person. */
    static final String ASKS = " needs you";

    static final String RUNNING = "Running";

    static final String OPEN = "Open";

    static final String UNFOLD = "Unfold";

    /** How the line begins that unfolds into the report. */
    static final String SINCE = "Since ";

    static final String STOPPED = "Tasks stopped";

    /** How the window says why it did not do what the person asked for. */
    private static final Set<String> REFUSED = Set.of("The draft was not released: ", "No SSH agent answers on this computer");

    private static final String BOX = "check box";

    private static final String PANEL = "panel";

    /** How the limit on the tokens of a plan is written. It is the field before the switch for the deputy. */
    private static final String TOKENS = "[0-9]{1,3}(,[0-9]{3})+";

    /** The start of the analysis is the start of a task. It took up to 67 s, and longer while the computer was busy. */
    private static final Duration ANALYSIS_LIMIT = Duration.ofMinutes(5);

    /** An accepted analysis was written into the two issues within 10 s. */
    private static final Duration ACCEPT_LIMIT = Duration.ofMinutes(2);

    private final App app;

    private final Duration limit;

    WindowPlans(App app, Duration limit) {
        this.app = app;
        this.limit = limit;
    }

    @Override
    public void makeDraft(String project, List<String> stories) throws Exception {
        openPlans();
        click(NEW_PLAN);
        // With several projects on this computer the window asks for the one.
        final Predicate<Element> choice = element -> element.role().equals(PANEL) && element.label().equals(project);
        if (choice.test(app.await("the new draft or the choice of its project", choice.or(Element.button(ADD)), limit))) {
            app.click("the project " + project, choice, limit);
        }
        click(ADD);
        for (final String story : stories) {
            app.click("the box of " + story, element -> element.role().equals(BOX) && element.label().equals(PICK + story), limit);
        }
        app.read();
        click("Add " + stories.size() + " issues");
        app.await(button(OPEN_ANALYSIS), Element.button(OPEN_ANALYSIS), limit);
        app.read();
        app.screenshot("draft");
    }

    @Override
    public void startAnalysis() throws Exception {
        click(OPEN_ANALYSIS);
        app.await(button(START_ANALYSIS), Element.button(START_ANALYSIS), limit);
        app.read();
        click(START_ANALYSIS);
        awaitDone("the running analysis", Element.says(RUNS), ANALYSIS_LIMIT);
    }

    @Override
    public void acceptAnalysis() throws Exception {
        click(ACCEPT_ANALYSIS);
        app.read();
        app.click("the button \"" + ACCEPT_ALL + "...\"",
                element -> element.role().equals(Element.BUTTON) && element.label().startsWith(ACCEPT_ALL), limit);
        awaitDone("the accepted analysis", Element.says(ACCEPTED), ACCEPT_LIMIT);
        app.read();
        app.screenshot("accepted");
    }

    /** The switch for the deputy takes no click beside it, so the person goes there with the keyboard. */
    @Override
    public void releaseWithDeputy() throws Exception {
        click(SHOW_DRAFT);
        click(RELEASE);
        app.await("the limits of the plan", Element.says(LIMITS), limit);
        app.click("the limit on the tokens", element -> element.role().equals(Element.FIELD) && element.value().matches(TOKENS),
                limit);
        app.press("Tab");
        // The window moves the focus only with its next picture, and a key pressed before that is lost.
        app.await("the focus on the switch for the deputy",
                element -> element.states().contains("focused") && !element.role().equals(Element.FIELD), limit);
        app.press("space");
        app.await("the deputy that is switched on", Element.says(DEPUTY_ON), limit);
        app.read();
        app.screenshot("release");
        click(RELEASE);
        awaitDone("the released plan", element -> element.label().startsWith(RELEASED), limit);
        app.read();
    }

    @Override
    public void showQuestion(String story, String issue, String reason) throws Exception {
        app.click("the page \"" + NEEDS_YOU + "\"", entry(NEEDS_YOU), limit);
        app.await("the question about " + issue, question(story, reason), limit);
        app.await("the issue that asks", about(issue), limit);
        app.read();
        app.screenshot("question");
    }

    @Override
    public boolean asks(String story, String issue, String reason) throws Exception {
        final List<Element> elements = app.elements();
        return elements.stream().filter(question(story, reason)).count() == 1 && elements.stream().anyMatch(about(issue));
    }

    @Override
    public void openReport() throws Exception {
        openPlans();
        // The list also holds the ended plans of earlier runs. A plan says as well that it is running, but takes no click there.
        app.click("the running plans", Element.says(RUNNING).and(element -> element.states().contains(Element.CLICKABLE)), limit);
        click(OPEN);
        app.click("the report of the plan", element -> element.label().startsWith(SINCE) && element.lines().contains(UNFOLD), limit);
        app.await("the stopped tasks in the report", Element.says(STOPPED), limit);
        app.read();
        app.screenshot("report");
    }

    /** The title of a part reaches over the whole width, as do those of the other parts. The menu is left of them. */
    @Override
    public List<String> stoppedTasks() throws Exception {
        final List<Element> elements = app.elements();
        final List<Element> titles = elements.stream().filter(Element.says(STOPPED)).toList();
        if (titles.size() != 1) {
            return List.of();
        }
        final var title = titles.get(0).bounds();
        final int end = elements.stream().map(Element::bounds)
                .filter(bounds -> bounds.x == title.x && bounds.width == title.width && bounds.y > title.y)
                .mapToInt(bounds -> bounds.y).min().orElse(Integer.MAX_VALUE);
        final Map<Integer, Map<Integer, String>> rows = new TreeMap<>();
        elements.stream().filter(element -> element.bounds().y > title.y && element.bounds().y < end)
                .filter(element -> element.bounds().x >= title.x && !element.label().isEmpty())
                .forEach(element -> rows.computeIfAbsent(Integer.valueOf(element.bounds().y), row -> new TreeMap<>())
                        .put(Integer.valueOf(element.bounds().x), element.label()));
        return rows.values().stream().map(row -> String.join(" | ", row.values())).toList();
    }

    /** The list moves the button above it when it comes, and a click just before that goes beside it. */
    private void openPlans() throws Exception {
        app.click("the page \"" + PLANS + "\"", entry(PLANS), limit);
        app.await("the end of the list of plans", element -> element.label().startsWith(LIST_READ), limit);
    }

    private void click(String name) throws Exception {
        app.click(button(name), Element.button(name), limit);
    }

    /** Waits for what the person has asked for. The window says it when it refuses that. */
    private void awaitDone(String what, Predicate<Element> wanted, Duration within) throws Exception {
        final Predicate<Element> refused = element -> REFUSED.stream().anyMatch(element.label()::startsWith);
        final Element end = app.await(what, refused.or(wanted), within);
        if (refused.test(end)) {
            throw new AppFailedException("The window did not bring " + what + ": " + end.label() + " Screenshot: "
                    + app.screenshot("stopped"));
        }
    }

    /** An entry of the menu at the side. It may also say how much is on its page. */
    private static Predicate<Element> entry(String page) {
        return Element.button(page).and(element -> element.lines().size() > 1);
    }

    /** The window names the story beside the reason, and the issue above them. */
    private static Predicate<Element> question(String story, String reason) {
        return element -> element.lines().contains(reason) && element.lines().stream().anyMatch(line -> line.startsWith(story + " "));
    }

    private static Predicate<Element> about(String issue) {
        return element -> element.label().startsWith(issue + " ") && element.label().endsWith(ASKS);
    }

    private static String button(String name) {
        return "the button \"" + name + "\"";
    }
}
