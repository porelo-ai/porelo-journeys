package org.fuin.porelo.journeys;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.fuin.provewalk.surface.cli.Command;
import org.fuin.provewalk.surface.cli.CommandFailedException;
import org.fuin.provewalk.surface.cli.CommandLine;
import org.fuin.provewalk.surface.cli.Session;
import org.jspecify.annotations.Nullable;

/**
 * Notices what makes a wait of the journey pointless: that the simulated model has no answer for the agent, and, in Porelo's
 * step log, that a start waits for a person while the journey waits for something else. Porelo writes a
 * line to the account's journal when such a wait begins, and another when it ends.
 */
final class StepLogWaits {

    /** What a journey waits for. */
    @FunctionalInterface
    interface Wait {

        void await() throws Exception;
    }

    /** An answer that is on its way ends its line well within this time. */
    static final Duration GRACE = Duration.ofSeconds(5);

    private static final long LOOK_AGAIN_MILLIS = 1000;

    private static final Pattern LINE = Pattern.compile("\\S+ (?<program>[a-z-]+\\[(?<pid>[0-9]{1,18})\\] step=[0-9]+) "
            + "task=(?<task>\\S+) wait-(?<kind>question|passphrase|secret|sign-in|clearance|certificate) (?<edge>start|end)\\b.*");

    /** Waits that another process of Porelo begins for a task, so that only the task tells whose they are. */
    private static final List<String> OF_THE_TASK = List.of("clearance", "certificate");

    private final CommandLine commandLine = CommandLine.unrecorded();

    private final Workstation workstation;

    private final String container;

    private final Instant begin;

    private final Duration grace;

    private final SimulatedModel model;

    private volatile @Nullable String unexpected;

    private volatile @Nullable String unreadable;

    private volatile @Nullable String unanswered;

    /**
     * Creates the watch of one start.
     *
     * @param workstation Machine on which the start runs.
     * @param container Container of its task.
     * @param begin When the start began. Older lines do not count.
     * @param grace How long a wait may be open.
     * @param model What may answer the agent.
     */
    StepLogWaits(Workstation workstation, String container, Instant begin, Duration grace, SimulatedModel model) {
        this.workstation = workstation;
        this.container = container;
        this.begin = begin;
        this.grace = grace;
        this.model = model;
    }

    /**
     * Waits, and closes the terminal as soon as Porelo waits for a person instead. Without a readable step log it only
     * waits, and says so if that takes too long.
     */
    void during(Session session, Wait wait) throws Exception {
        final CountDownLatch over = new CountDownLatch(1);
        // Whoever is first decides, so that a terminal is never closed after the wait has succeeded.
        final AtomicBoolean decided = new AtomicBoolean();
        final Thread watch = Thread.ofVirtual().name("step-log").start(() -> watch(session, over, decided));
        Exception failure = null;
        try {
            wait.await();
            decided.set(true);
        } catch (Exception ex) {
            failure = ex;
        } finally {
            // Never interrupted: that would also break off closing the terminal.
            over.countDown();
            watch.join();
        }
        final String request = unanswered;
        if (request != null) {
            throw new IllegalStateException(request, failure);
        }
        final String line = unexpected;
        if (line != null) {
            throw new IllegalStateException("Porelo waits for a person, which the journey does not expect: " + line, failure);
        }
        if (failure == null) {
            return;
        }
        final String reason = unreadable;
        if (reason != null && session.isOpen()) {
            throw new IllegalStateException(failure.getMessage() + "\nWhether Porelo waited for a person is unknown, since its "
                    + "step log could not be read: " + reason, failure);
        }
        throw failure;
    }

    /** An error here would only end this watch, and the wait would go on. */
    private Optional<String> missing() {
        try {
            return model.missing();
        } catch (IOException ex) {
            return Optional.of("The simulated model's results cannot be read: " + ex);
        }
    }

    private void watch(Session session, CountDownLatch over, AtomicBoolean decided) {
        final Map<String, Long> seen = new HashMap<>();
        try {
            do {
                final Optional<String> missing = missing();
                if (missing.isPresent() && decided.compareAndSet(false, true)) {
                    unanswered = missing.get();
                    session.close();
                    return;
                }
                final Optional<String> line = tooLong(seen);
                if (line.isPresent() && decided.compareAndSet(false, true)) {
                    unexpected = line.get();
                    session.close();
                    return;
                }
            } while (!over.await(LOOK_AGAIN_MILLIS, TimeUnit.MILLISECONDS));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (IOException ex) {
            throw new UncheckedIOException("Cannot close the terminal", ex);
        }
    }

    /** The line of a wait that has been open for longer than the grace since this watch first saw it. */
    private Optional<String> tooLong(Map<String, Long> seen) throws InterruptedException {
        final Map<String, String> open;
        try {
            open = open(commandLine.run(Command.of(workstation.journalctl(), "--user", "--identifier=porelo-steps",
                    "--output=cat", "--no-pager", "--quiet",
                    "--since=@" + begin.getEpochSecond() + "." + "%06d".formatted(begin.getNano() / 1000)))
                    .orThrow().out());
            unreadable = null;
        } catch (IOException | CommandFailedException ex) {
            unreadable = ex.getMessage();
            return Optional.empty();
        }
        seen.keySet().retainAll(open.keySet());
        final long now = System.nanoTime();
        return open.entrySet().stream()
                .filter(wait -> now - seen.computeIfAbsent(wait.getKey(), key -> now) >= grace.toNanos())
                .map(Map.Entry::getValue).findFirst();
    }

    /** The waits of this start that have begun and not ended, by program and number of the step. */
    private Map<String, String> open(String log) {
        final Map<String, String> open = new LinkedHashMap<>();
        for (final String line : log.lines().toList()) {
            final Matcher matcher = LINE.matcher(line);
            if (!matcher.matches()) {
                continue;
            }
            if (matcher.group("edge").equals("end")) {
                open.remove(matcher.group("program"));
            } else if (isOfThisStart(matcher)) {
                open.put(matcher.group("program"), line);
            }
        }
        return open;
    }

    /** Other starts may run at the same time, and a start does not know its task until it has read its project. */
    private boolean isOfThisStart(Matcher line) {
        if (OF_THE_TASK.contains(line.group("kind"))) {
            return line.group("task").equals(container);
        }
        final ProcessHandle self = ProcessHandle.current();
        Optional<ProcessHandle> process = ProcessHandle.of(Long.parseLong(line.group("pid")));
        while (process.isPresent() && !process.get().equals(self)) {
            process = process.get().parent();
        }
        return process.isPresent();
    }
}
