package de.autobot;

import baritone.api.BaritoneAPI;
import baritone.api.IBaritone;
import baritone.api.Settings;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Kleine Helfer rund um Baritone. */
public final class Bot {
    private Bot() {}

    public static IBaritone baritone() {
        return BaritoneAPI.getProvider().getPrimaryBaritone();
    }

    /** Fuehrt einen Baritone-Befehl aus (ohne Praefix), z.B. "mine 10 diamond_ore". */
    public static void cmd(String command) {
        baritone().getCommandManager().execute(command);
    }

    /** Smooth/menschliche Bewegung + Werkzeugschonung. */
    public static void configure() {
        Settings s = BaritoneAPI.getSettings();
        s.freeLook.value = false;        // Kamera dreht sich wirklich mit
        s.smoothLook.value = true;       // ...und zwar weich
        s.smoothLookTicks.value = 8;
        s.itemSaver.value = true;        // fast kaputte Werkzeuge nicht benutzen
    }

    public static boolean busy() {
        IBaritone b = baritone();
        return b.getMineProcess().isActive()
                || b.getBuilderProcess().isActive()
                || b.getFarmProcess().isActive()
                || b.getExploreProcess().isActive()
                || b.getFollowProcess().isActive()
                || b.getCustomGoalProcess().isActive()
                || b.getGetToBlockProcess().isActive()
                || b.getPathingBehavior().isPathing();
    }

    public static void msg(String text) {
        var p = Minecraft.getInstance().player;
        if (p != null) {
            p.displayClientMessage(Component.literal("§b[AutoBot] §f" + text), false);
        }
    }
}
