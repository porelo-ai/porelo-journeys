package org.fuin.porelo.journeys;

import java.net.URI;
import java.util.List;

/** Ways in which a person looks at a pull request. */
public interface BrowserSurface {

    /** Opens the page with the changed files of a pull request, where comments stand below the lines they are about. */
    void lookAtChanges(URI page) throws Exception;

    /**
     * Looks at what has happened at a pull request, down to a commit in it. A browser that is open goes there from the page
     * it shows.
     */
    void lookAtConversation(URI page, String commit) throws Exception;

    /** Whether the open page shows a comment with this text and further down the commit. */
    boolean showsAbove(String comment, String commit) throws Exception;

    /** Whether the open page names the commit. */
    boolean showsCommit(String commit) throws Exception;

    /** Goes from the open page to what a commit changes. */
    void lookAtCommit(String commit) throws Exception;

    /** The lines that the open page shows as added, without the spaces around them. */
    List<String> shownAddedLines() throws Exception;

    /** The comments on the page that is open. Each begins with the account that has written it. */
    List<String> shownComments() throws Exception;
}
