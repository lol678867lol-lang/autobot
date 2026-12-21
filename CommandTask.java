package de.autobot;

import net.minecraft.client.Minecraft;

/** Aufgabe, die aus einem oder mehreren Baritone-Befehlen besteht. Sammelt danach optional alle Drops auf. */
public class CommandTask implements Task {
    private enum Phase { RUN, PICKUP, DONE }

    private final String name;
    private final String[] commands;
    private final boolean needsPickaxe;
    private final boolean pickupAfter;
    private Runnable check;   // wird einmal kurz nach dem Start ausgefuehrt (Diagnose)
    private final Runnable action; // statt Befehlen: eigener Startcode (z.B. Schematic direkt per API laden)
    private final Pickup pickup = new Pickup(s -> true);
    private Phase phase;
    private int age, idle;
    private boolean failed;

    public CommandTask(String name, boolean needsPickaxe, String... commands) {
        this(name, needsPickaxe, true, commands);
    }

    public CommandTask(String name, boolean needsPickaxe, boolean pickupAfter, String... commands) {
        this.name = name;
        this.needsPickaxe = needsPickaxe;
        this.pickupAfter = pickupAfter;
        this.commands = commands;
        this.action = null;
    }

    private CommandTask(String name, boolean needsPickaxe, boolean pickupAfter, Runnable action) {
        this.name = name;
        this.needsPickaxe = needsPickaxe;
        this.pickupAfter = pickupAfter;
        this.commands = new String[0];
        this.action = action;
    }

    /** Fuehrt kurz nach dem Start einmal eine Pruefung aus (z.B. ob Baritone wirklich arbeitet). */
    public CommandTask withCheck(Runnable r) {
        this.check = r;
        return this;
    }

    /** Aufgabe mit eigenem Startcode statt Baritone-Befehlen. */
    public static CommandTask of(String name, boolean needsPickaxe, boolean pickupAfter, Runnable action) {
        return new CommandTask(name, needsPickaxe, pickupAfter, action);
    }

    @Override public String name() { return name; }

    @Override
    public void start() {
        age = 0;
        idle = 0;
        failed = false;
        phase = Phase.RUN;
        Bot.configure();
        if (action != null) action.run();
        for (String c : commands) {
            if (!Bot.cmd(c)) Bot.msg("§eBefehl wurde von Baritone nicht angenommen: " + c);
        }
    }

    @Override
    public void tick() {
        var mc = Minecraft.getInstance();
        if (phase == Phase.PICKUP) {
            if (pickup.tick(mc)) {
                pickup.stop();
                phase = Phase.DONE;
            }
            return;
        }
        if (phase == Phase.DONE) return;

        age++;
        if (age == 30 && check != null) check.run();
        if (age > 40 && !Bot.busy()) idle++; else idle = 0;
        var p = mc.player;
        if (needsPickaxe && p != null && age % 20 == 0 && !Safety.hasUsablePickaxe(p)) {
            Bot.msg("Keine Spitzhacke mit mehr als 5% Haltbarkeit übrig - gestoppt, damit nichts kaputtgeht.");
            failed = true;
            Bot.cmd("cancel");
            return;
        }
        if (idle >= 20) {
            if (pickupAfter) {
                Bot.msg("Sammle liegengebliebene Items auf...");
                pickup.start();
                phase = Phase.PICKUP;
            } else {
                phase = Phase.DONE;
            }
        }
    }

    @Override public boolean done() { return failed || phase == Phase.DONE; }

    @Override public void stop() { Bot.cmd("cancel"); }
}
