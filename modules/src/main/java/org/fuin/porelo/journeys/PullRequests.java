package org.fuin.porelo.journeys;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;

/** What modules read at the forge about the pull request of a checkout. */
final class PullRequests {

    /** Porelo writes a backslash before characters that could be read as markup. The forge does not show it. */
    private static final Pattern ESCAPE = Pattern.compile("\\\\(\\p{Punct})");

    private PullRequests() {
    }

    /** The name of the repository at the forge. */
    static String forgeName(Context context, Path checkout) throws Exception {
        return context.reader(Forge.class).name(context.reader(Git.class).origin(checkout));
    }

    /** The comments at the pull request with their places, as a reader sees them. */
    static List<String> comments(Context context, Path checkout) throws Exception {
        return context.reader(Forge.class).comments(forgeName(context, checkout)).stream()
                .map(text -> ESCAPE.matcher(text).replaceAll("$1").strip()).toList();
    }

    /** What a comment says, without its place. */
    static String text(String shown) {
        return shown.split(": ", 2)[1];
    }

    /** Nobody has pushed: the forge has the two branches with the commits from the beginning. */
    static Condition nothingPushed(Context context, String repository, Path checkout) {
        return branches(context, repository, checkout, context.result(Results.initialCommit(repository)));
    }

    /** The forge has the two branches, and this commit is the newest of the pull request. */
    static Condition branches(Context context, String repository, Path checkout, String newest) {
        final Map<String, String> expected = new TreeMap<>(Map.of(
                "main", context.result(Results.mainCommit(repository)),
                Fault.BRANCH, newest));
        return Condition.equal("branches at the forge", expected,
                () -> context.reader(Forge.class).branches(forgeName(context, checkout)));
    }
}
