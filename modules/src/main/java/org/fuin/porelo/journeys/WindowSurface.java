package org.fuin.porelo.journeys;

import java.util.List;
import java.util.Set;

/** Ways in which a person starts work in a window. What they choose is kept nowhere until the task starts. */
public interface WindowSurface {

    /** Opens the window and waits until it shows the work on this computer. */
    void open() throws Exception;

    /** Whether the window shows the work on this computer. */
    boolean showsWork() throws Exception;

    /** Begins a new task on this computer in a project, by the name that the window shows. */
    void beginTask(String project) throws Exception;

    /** Whether a new task is being prepared in this project. */
    boolean preparesTaskIn(String project) throws Exception;

    /** Chooses repositories of the person's forges by their names, and lets Porelo use SSH for them. */
    void chooseRepositories(List<String> repositories) throws Exception;

    /** The repositories that are chosen, by the directories they get in the new checkout. */
    Set<String> chosenRepositories() throws Exception;

    /** Names the checkout that Porelo makes for the chosen repositories. */
    void nameCheckout(String name) throws Exception;

    /** The name that the new checkout gets. */
    String checkoutName() throws Exception;

    /** Chooses a checkout on this computer and a pull request that is open from its branch, by its title. */
    void chooseCheckout(String checkout) throws Exception;

    /** Whether the window asks which pull request of the chosen checkout it is about. */
    boolean offersPullRequests() throws Exception;

    void choosePullRequest(String title) throws Exception;

    /** The title of the chosen pull request, or empty if none is. */
    String chosenPullRequest() throws Exception;

    /** Whether everything of the review waits for the person, as the window proposes. */
    boolean reviewIsGuarded() throws Exception;

    /** Lets the agent review the chosen pull request. It returns when the agent has finished. */
    void review(String request) throws Exception;

    /** Chooses the agent, checks everything, and starts. It returns once the task runs. */
    void startTask(String task) throws Exception;

    /** Comes back to the window and shows the tasks of this PC. */
    void showTasks() throws Exception;

    /** Names of the tasks in the list. */
    Set<String> shownTasks() throws Exception;

    /** Shows the machines on which work can run. */
    void showMachines() throws Exception;

    /** Whether the person could add another machine. */
    boolean offersAnotherMachine() throws Exception;

    /** Lets the window suggest which server to rent, and comes back to the machines, which must be shown. */
    void suggestServer() throws Exception;

    /** The pages on which the person plans and follows the work of agents. */
    PlanPages plans() throws Exception;

    /** The pages on which the person sets up a new machine. */
    MachineSetup machineSetup() throws Exception;

    /** Shows what waits for the person. */
    void showWaiting(String task) throws Exception;

    /** Whether a commit of the task is among what waits. */
    boolean showsWaiting(String task) throws Exception;
}
