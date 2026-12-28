package org.fuin.porelo.journeys;

import java.nio.file.Path;
import java.util.List;
import org.fuin.provewalk.core.Condition;
import org.fuin.provewalk.core.Context;
import org.fuin.provewalk.core.Entry;
import org.fuin.provewalk.core.Module;
import org.fuin.provewalk.core.Outcome;
import org.fuin.provewalk.core.Step;

/** The person sees the changed lines as the colleague sees them. */
@Step(value = "the person looks at the changed lines of the repair of {task} on {surface}", surface = BrowserSurface.class)
final class LookAtRepair implements Module {

    private final Workstation workstation;

    LookAtRepair(Workstation workstation) {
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
        final BrowserSurface browser = context.surface(BrowserSurface.class);
        // A resumed run has no browser, and the person goes there again.
        if (!browser.showsCommit(commit(context))) {
            final Path checkout = workstation.checkout(context.result(Results.repository(context.value("task"))));
            context.creates(PoreloProject.BROWSER, "profile");
            browser.lookAtConversation(
                    context.reader(Forge.class).conversationPage(PullRequests.forgeName(context, checkout)), commit(context));
        }
        browser.lookAtCommit(commit(context));
    }

    @Override
    public Outcome outcome(Context context) throws Exception {
        final String repository = context.result(Results.repository(context.value("task")));
        final Path checkout = workstation.checkout(repository);
        final List<String> added = context.reader(Git.class).addedLines(checkout,
                context.result(Results.initialCommit(repository)), commit(context), Fault.FILE).stream()
                .map(line -> line.strip().replaceAll("\\s+", " ")).filter(line -> !line.isEmpty()).toList();
        return Outcome.temporary(Condition.equal("added lines that the page does not show", List.of(), () -> {
            final List<String> shown = context.surface(BrowserSurface.class).shownAddedLines();
            return added.stream().filter(line -> !shown.contains(line)).toList();
        }));
    }

    private static String commit(Context context) {
        return context.result(Results.reviewedCommit(context.value("task")));
    }
}
