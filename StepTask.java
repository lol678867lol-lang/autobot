package de.autobot;

import net.minecraft.client.Minecraft;

/** Macht aus einem einzelnen Schritt eine eigene Aufgabe (z.B. "Lager lesen" per Knopf). */
public final class StepTask implements Task {
    private final Step step;
    private boolean done;

    public StepTask(Step step) { this.step = step; }

    @Override public String name() { return step.name(); }

    @Override public void start() { done = false; step.start(); }

    @Override
    public void tick() {
        if (done) return;
        if (step.tick(Minecraft.getInstance())) {
            done = true;
            Bot.msg(step.failed() ? "§e" + step.name() + ": nicht komplett geklappt." : step.name() + ": fertig.");
            if (step instanceof StorageStep && !step.failed()) {
                Bot.msg("Lager enthält " + Storage.index.size() + " verschiedene Items.");
            }
        }
    }

    @Override public boolean done() { return done; }

    @Override public void stop() { step.stop(); }
}
