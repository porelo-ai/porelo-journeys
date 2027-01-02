package org.fuin.porelo.journeys;

import java.util.List;

/** The pages of Porelo's window on which the person plans and follows the work of agents. */
interface PlanPages {

    /** Begins a draft and takes the only issue of each story into it. */
    void makeDraft(String project, List<String> stories) throws Exception;

    /** Starts the analysis of the draft that is shown. It returns when the window has accepted that. */
    void startAnalysis() throws Exception;

    /** Accepts the analysis that is shown with everything in it, as soon as the window offers that. */
    void acceptAnalysis() throws Exception;

    /** Releases the draft of the analysis that is shown, with the limits that the window proposes and with a deputy. */
    void releaseWithDeputy() throws Exception;

    /** Shows what waits for the person, and waits for a question about this issue. */
    void showQuestion(String story, String issue, String reason) throws Exception;

    /** Whether what waits for the person holds this question about the issue. */
    boolean asks(String story, String issue, String reason) throws Exception;

    /** Opens the report of the only plan. */
    void openReport() throws Exception;

    /** What the report that is shown says about stopped tasks, a line for each, with its parts between {@code |}. */
    List<String> stoppedTasks() throws Exception;
}
