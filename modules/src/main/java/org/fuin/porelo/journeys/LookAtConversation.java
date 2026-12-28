package org.fuin.porelo.journeys;

import java.nio.file.Path;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person sees at the pull request both what they said and the repair. */
@Step(value = "the person looks at the comment and the repair of {task} at the pull request on {surface}",
        surface = BrowserSurface.class)
final class LookAtConversation implements Module {

    private final Workstation workstation;

    LookAtConversation(Workstation workstation) {
        this.workstation = workstation;
    }

    /** It only looks. */
    @Override
    public boolean repeatable() {
        return true;
    }

    @Override
    public Entry entry(Context context) {
        final String repository = context.result(Results.repository(context.value("task")));
        return Entry.require(PullRequests.branches(context, repository, workstation.checkout(repository), commit(context)));
    }

    @Override
    public void act(Context context) throws Exception {
        final Path checkout = workstation.checkout(context.result(Results.repository(context.value("task"))));
        context.creates(PoreloProject.BROWSER, "profile");
        context.surface(BrowserSurface.class).lookAtConversation(
                context.reader(Forge.class).conversationPage(PullRequests.forgeName(context, checkout)), commit(context));
    }

    @Override
    public Outcome outcome(Context context) {
        final String text = PullRequests.text(context.result(Results.rewordedComment(context.value("task"))));
        return Outcome.temporary("the page shows the comment and below it the repair",
                () -> context.surface(BrowserSurface.class).showsAbove(text, commit(context)));
    }

    private static String commit(Context context) {
        return context.result(Results.reviewedCommit(context.value("task")));
    }
}
