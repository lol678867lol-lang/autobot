package de.autobot;

import net.minecraft.client.Minecraft;

/** Aufgabe, die aus einem oder mehreren Baritone-Befehlen besteht. */
public class CommandTask implements Task {
    private final String name;
    private final String[] commands;
    private final boolean needsPickaxe;
    private int age, idle;
    private boolean failed;

    public CommandTask(String name, boolean needsPickaxe, String... commands) {
        this.name = name;
        this.needsPickaxe = needsPickaxe;
        this.commands = commands;
    }

    @Override public String name() { return name; }

    @Override
    public void start() {
        age = 0;
        idle = 0;
        failed = false;
        Bot.configure();
        for (String c : commands) {
            Bot.cmd(c);
        }
    }

    @Override
    public void tick() {
        age++;
        if (age > 40 && !Bot.busy()) idle++; else idle = 0;
        var p = Minecraft.getInstance().player;
        if (needsPickaxe && p != null && age % 20 == 0 && !Safety.hasUsablePickaxe(p)) {
            Bot.msg("Keine Spitzhacke mit mehr als 5% Haltbarkeit übrig - gestoppt, damit nichts kaputtgeht.");
            failed = true;
            Bot.cmd("cancel");
        }
    }

    @Override public boolean done() { return failed || idle >= 20; }

    @Override public void stop() { Bot.cmd("cancel"); }
}
