package de.autobot;

import net.minecraft.client.Minecraft;

/** Hauptschalter: AUS = der Bot macht gar nichts mehr (keine Aufgaben, kein Totem, Essen, Reparieren, Verteidigen ...). */
public final class Master {
    private Master() {}

    public static boolean enabled = true;

    public static void set(boolean on) {
        if (enabled == on) {
            Bot.msg("Hauptschalter ist schon " + (on ? "§aAN" : "§cAUS") + "§f.");
            return;
        }
        enabled = on;
        if (!on) {
            try {
                TaskRunner.stopAll();
                Bot.cmd("cancel");
                Inv.attack(Minecraft.getInstance(), false);
            } catch (Throwable ignored) {
                // beim Ausschalten nie scheitern
            }
        }
        Bot.msg("Hauptschalter: " + (on ? "§aALLES AN" : "§cALLES AUS - ich mache nichts mehr (/alles an schaltet wieder ein)"));
        try { de.autobot.ui.Persist.save(); } catch (Throwable ignored) { }
    }

    public static void toggle() { set(!enabled); }
}
