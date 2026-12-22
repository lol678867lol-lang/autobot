package de.autobot;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.Minecraft;

/** Fuehrt eine Aufgabe aus und arbeitet danach die Warteschlange ab (so lassen sich Aufgaben verketten). */
public final class TaskRunner {
    private static final Deque<Task> QUEUE = new ArrayDeque<>();
    private static Task current;
    private static boolean paused;

    private TaskRunner() {}

    public static void run(Task t) {
        if (!Master.enabled) { Bot.msg("§cHauptschalter ist AUS - erst /alles an oder im Menü einschalten."); return; }
        stopAll();
        begin(t);
    }

    public static void enqueue(Task t) {
        if (!Master.enabled) { Bot.msg("§cHauptschalter ist AUS - erst /alles an oder im Menü einschalten."); return; }
        QUEUE.add(t);
        Bot.msg("In Warteschlange: " + t.name());
        if (current == null) next();
    }

    private static void begin(Task t) {
        current = t;
        Bot.msg("Start: " + t.name());
        try {
            t.start();
        } catch (Throwable e) {
            fail(t, e);
        }
    }

    private static void next() {
        current = null;
        Task n = QUEUE.poll();
        if (n != null) begin(n);
        else Bot.msg("Alle Aufgaben fertig.");
    }

    /** Ein Fehler in einer Aufgabe darf nie das Spiel zum Absturz bringen. */
    private static void fail(Task t, Throwable e) {
        Bot.msg("§cFehler in '" + t.name() + "': " + e);
        e.printStackTrace();
        stopAll();
    }

    public static void tick() {
        if (current == null || paused) return;
        var p = Minecraft.getInstance().player;
        if (p != null && p.getHealth() <= 0) {
            Bot.msg("Du bist gestorben - alle Aufgaben gestoppt.");
            stopAll();
            return;
        }
        Task t = current;
        try {
            t.tick();
            if (current != null && current.done()) {
                Bot.msg("Fertig: " + current.name());
                next();
            }
        } catch (Throwable e) {
            fail(t, e);
        }
    }

    public static void stopAll() {
        Task t = current;
        current = null;
        QUEUE.clear();
        if (paused) {
            paused = false;
            Bot.cmd("resume");
        }
        if (t != null) {
            try {
                t.stop();
            } catch (Throwable ignored) {
                // beim Stoppen nie abstuerzen
            }
        }
    }

    /** Pausiert/setzt fort: Baritone und die laufende Aufgabe stehen still, bis man erneut drueckt. */
    public static void togglePause() {
        if (current == null) {
            Bot.msg("Keine Aufgabe aktiv - nichts zu pausieren.");
            return;
        }
        paused = !paused;
        Bot.cmd(paused ? "pause" : "resume");
        Bot.msg(paused ? "§ePausiert (Taste " + Keys.pause() + " erneut = weiter)" : "§aWeiter geht's.");
    }

    public static boolean isPaused() { return paused; }

    /** Beim Verlassen der Welt: nichts mehr an Baritone schicken. */
    public static void reset() {
        current = null;
        paused = false;
        QUEUE.clear();
    }

    public static boolean isRunning() { return current != null; }

    public static String currentDetail() { return current == null ? null : current.detail(); }

    public static String currentName() { return current == null ? null : current.name(); }

    public static List<String> queueNames() {
        List<String> l = new ArrayList<>();
        for (Task t : QUEUE) l.add(t.name());
        return l;
    }

    public static void clearQueue() { QUEUE.clear(); }
}
