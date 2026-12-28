package org.fuin.porelo.journeys;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/** Ways in which a person reviews what an agent hands in. */
public interface ReviewSurface {

    /** Opens the person's checkout and waits until they can work with it. */
    void openProject(Path checkout) throws Exception;

    /** Whether the checkout is open and nothing waits for an answer of the person. */
    boolean projectIsOpen() throws Exception;

    /** Opens the review of a waiting change and turns to the difference in its most important file. */
    void openReview(Review review) throws Exception;

    /** The changed files that the open review lists. */
    Set<String> shownFiles() throws Exception;

    /** The text of the difference that the open review shows. */
    String shownDifference() throws Exception;

    /** Approves the change of the open review, onto the branch that Porelo suggests. */
    void approve(Review review) throws Exception;

    /** Reads comments that an agent has written and that wait for the person. */
    void readHeldComments(Path checkout, List<HeldComment> comments) throws Exception;

    /** How many waiting comments are shown. */
    int shownHeldComments() throws Exception;

    /** Gives a waiting comment another text. It is not sent. */
    void reword(Path checkout, HeldComment comment, String text) throws Exception;

    /** Lets a waiting comment go to the pull request. */
    void release(Path checkout, HeldComment comment) throws Exception;

    /** Drops a waiting comment. */
    void refuse(Path checkout, HeldComment comment) throws Exception;

    /** Looks at a branch of the checkout and the commit on it. Nothing is changed. */
    void lookAtBranch(Path checkout, String branch) throws Exception;

    /** Merges a branch of the checkout into the one that is checked out. */
    void merge(Path checkout, String branch) throws Exception;

    /** Pushes the branch that is checked out to where it came from. */
    void push(Path checkout, String branch) throws Exception;

    /** The branches of the checkout, without those of its remote, that are shown. */
    Set<String> shownBranches() throws Exception;

    /** The first characters of the commit that is shown. */
    String shownCommit() throws Exception;
}
