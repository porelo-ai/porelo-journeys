package org.fuin.porelo.journeys;

import java.nio.file.Path;
import java.util.List;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person sees the released comment as the colleague sees it. */
@Step(value = "the person looks at the released comment of {task} at the pull request on {surface}",
        surface = BrowserSurface.class)
final class LookAtComment implements Module {

    private final Workstation workstation;

    private final BrowserProgram browser;

    LookAtComment(Workstation workstation, BrowserProgram browser) {
        this.workstation = workstation;
        this.browser = browser;
    }

    /** It only looks. */
    @Override
    public boolean repeatable() {
        return true;
    }

    @Override
    public Entry entry(Context context) {
        return Entry.require(Condition.equal("missing for the browser", List.of(), browser::missing))
                .and(Condition.equal("comments at the pull request", List.of(released(context)),
                        () -> PullRequests.comments(context, checkout(context))));
    }

    @Override
    public void act(Context context) throws Exception {
        context.creates(PoreloProject.BROWSER, "profile");
        context.surface(BrowserSurface.class).lookAtChanges(
                context.reader(Forge.class).changesPage(PullRequests.forgeName(context, checkout(context))));
    }

    @Override
    public Outcome outcome(Context context) {
        // The page shows the place by where the comment stands, not in its text.
        final String text = PullRequests.text(released(context));
        return Outcome.temporary(Condition.equal("comments on the page", List.of(Forge.PERSON + ": " + text),
                () -> context.surface(BrowserSurface.class).shownComments()));
    }

    private static String released(Context context) {
        return context.result(Results.rewordedComment(context.value("task")));
    }

    private Path checkout(Context context) {
        return workstation.checkout(context.result(Results.repository(context.value("task"))));
    }
}
