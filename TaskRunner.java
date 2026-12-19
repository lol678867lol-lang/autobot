package de.autobot;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** Fuehrt eine Aufgabe aus und arbeitet danach die Warteschlange ab (so lassen sich Aufgaben verketten). */
public final class TaskRunner {
    private static final Deque<Task> QUEUE = new ArrayDeque<>();
    private static Task current;

    private TaskRunner() {}

    public static void run(Task t) {
        stopAll();
        begin(t);
    }

    public static void enqueue(Task t) {
        QUEUE.add(t);
        Bot.msg("In Warteschlange: " + t.name());
        if (current == null) next();
    }

    private static void begin(Task t) {
        current = t;
        Bot.msg("Start: " + t.name());
        t.start();
    }

    private static void next() {
        current = null;
        Task n = QUEUE.poll();
        if (n != null) begin(n);
        else Bot.msg("Alle Aufgaben fertig.");
    }

    public static void tick() {
        if (current == null) return;
        current.tick();
        if (current != null && current.done()) {
            Bot.msg("Fertig: " + current.name());
            next();
        }
    }

    public static void stopAll() {
        if (current != null) current.stop();
        current = null;
        QUEUE.clear();
    }

    /** Beim Verlassen der Welt: nichts mehr an Baritone schicken. */
    public static void reset() {
        current = null;
        QUEUE.clear();
    }

    public static boolean isRunning() { return current != null; }

    public static String currentName() { return current == null ? null : current.name(); }

    public static List<String> queueNames() {
        List<String> l = new ArrayList<>();
        for (Task t : QUEUE) l.add(t.name());
        return l;
    }

    public static void clearQueue() { QUEUE.clear(); }
}
