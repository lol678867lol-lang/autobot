package de.autobot;

import baritone.api.BaritoneAPI;
import baritone.api.IBaritone;
import baritone.api.Settings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Kleine Helfer rund um Baritone. */
public final class Bot {
    private Bot() {}

    public static IBaritone baritone() {
        return BaritoneAPI.getProvider().getPrimaryBaritone();
    }

    /** Fuehrt einen Baritone-Befehl aus (ohne Praefix), z.B. "mine 10 diamond_ore". */
    public static boolean cmd(String command) {
        try {
            return baritone().getCommandManager().execute(command);
        } catch (Throwable t) {
            msg("§cBaritone-Fehler bei '" + command + "': " + t);
            return false;
        }
    }

    /** Smooth/menschliche Bewegung + Werkzeugschonung + alles erlauben, was zum Arbeiten noetig ist. */
    public static void configure() {
        Settings s = BaritoneAPI.getSettings();
        s.freeLook.value = false;        // Kamera dreht sich wirklich mit
        s.smoothLook.value = true;       // ...und zwar weich
        s.smoothLookTicks.value = 12;    // weiche, langsamere Kopfdrehung
        s.itemSaver.value = true;        // fast kaputte Werkzeuge nicht benutzen
        s.allowBreak.value = true;       // Bloecke abbauen erlaubt
        s.allowPlace.value = true;       // Bloecke setzen erlaubt
        s.allowParkourPlace.value = false;
        s.allowSprint.value = true;
        s.allowParkour.value = false;    // keine wilden Spruenge - ruhiger und sicherer
        s.allowInventory.value = true;   // Werkzeug auch aus dem Inventar in die Hotbar holen
        s.autoTool.value = true;         // immer das passende Werkzeug waehlen
        s.mineScanDroppedItems.value = true; // abgebaute Items aufsammeln
        s.allowPlaceInFluidsSource.value = true; // Bloecke auch ins Wasser setzen
        s.allowPlaceInFluidsFlow.value = true;
        s.sprintInWater.value = true;            // im Wasser schnell schwimmen
        s.allowWaterBucketFall.value = true;
        s.followRadius.value = 1;        // bei Mobkill direkt an den Mob heranlaufen
        s.mineGoalUpdateInterval.value = 40;      // Ziel seltener neu waehlen -> nicht staendig zwischen Bloecken wechseln
        try {
            var pl = Minecraft.getInstance().player;
            double range = 4.5;
            if (pl != null) {
                Object o = pl.getClass().getMethod("blockInteractionRange").invoke(pl);
                if (o instanceof Number n) range = n.doubleValue();
            }
            s.blockReachDistance.value = (float) Math.max(2.5, Math.min(4.5, range - 0.4)); // nie ausserhalb der echten Reichweite abbauen/setzen
        } catch (Throwable t) {
            s.blockReachDistance.value = 4.0f;
        }
        lastRate = tickRate();
        applySpeed();
        s.backtrackCostFavoringCoefficient.value = 1.0; // nicht auf alte Wege zurueckspringen
        s.cancelOnGoalInvalidation.value = false; // einmal gewaehlten Weg zu Ende gehen
    }

    /** Feste Suchrichtung (Himmelsrichtung, in die man schaut) - der Bot laeuft dann geradeaus statt wild zu erkunden. */
    public static int[] heading(LocalPlayer p) {
        var d = p.getDirection();
        return new int[] {d.getStepX(), d.getStepZ()};
    }

    public static void walkStraight(LocalPlayer p, int[] h) {
        baritone().getCustomGoalProcess().setGoalAndPath(
                new baritone.api.pathing.goals.GoalXZ(p.getBlockX() + h[0] * 300, p.getBlockZ() + h[1] * 300));
    }

    private static float lastRate = 20f;

    /** Aktuelle Tick-Geschwindigkeit der Welt (20 = normal, /tick rate 100 = 5x so schnell). */
    public static float tickRate() {
        try {
            var lvl = Minecraft.getInstance().level;
            if (lvl != null) {
                Object mgr = lvl.getClass().getMethod("tickRateManager").invoke(lvl);
                Object r = mgr.getClass().getMethod("tickrate").invoke(mgr);
                if (r instanceof Number n && n.floatValue() >= 1f) return n.floatValue();
            }
        } catch (Throwable ignored) {
            // alte/andere Version: normal annehmen
        }
        return 20f;
    }

    /** Wie viel schneller als normal die Welt laeuft (mindestens 1). */
    public static float speed() { return Math.max(1f, tickRate() / 20f); }

    /** Bei geaendertem Tickrate die Baritone-Planung anpassen (der Bot selbst laeuft dank Client-Ticks automatisch schneller). */
    public static void adaptSpeed() {
        float r = tickRate();
        if (Math.abs(r - lastRate) < 0.5f) return;
        lastRate = r;
        applySpeed();
        if (r > 20.5f) msg("Welt läuft mit " + Math.round(r) + " Ticks/s (" + String.format("%.1f", r / 20f) + "x) - ich arbeite entsprechend schneller.");
        else if (r < 19.5f) msg("Welt läuft mit " + Math.round(r) + " Ticks/s - ich arbeite langsamer mit.");
    }

    private static void applySpeed() {
        Settings s = BaritoneAPI.getSettings();
        float f = speed();
        // pro Tick bleibt weniger Zeit zum Planen: weiter voraus planen, Pfade fruehzeitig kuerzen
        s.planningTickLookahead.value = Math.min(1500, Math.round(150 * f));
        s.pathCutoffMinimumLength.value = Math.min(300, Math.round(30 * f));
        s.primaryTimeoutMS.value = 500L;
        s.planAheadPrimaryTimeoutMS.value = Math.min(4000L, Math.round(4000 * Math.min(1f, f / 4f) + 1500));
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

    /** Kein einziger freier Slot mehr (Hotbar + Inventar). */
    public static boolean inventoryFull(LocalPlayer p) {
        for (int i = 0; i < 36; i++) {
            if (p.getInventory().getItem(i).isEmpty()) return false;
        }
        return true;
    }

    /** Passt dieses Item noch ins Inventar (freier Slot oder nicht volle Gleiche-Item-Stapel)? */
    public static boolean hasRoomFor(LocalPlayer p, ItemStack stack) {
        for (int i = 0; i < 36; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.isEmpty()) return true;
            if (s.is(stack.getItem()) && s.getCount() < s.getMaxStackSize()) return true;
        }
        return false;
    }

    public static void msg(String text) {
        var p = Minecraft.getInstance().player;
        if (p != null) {
            p.displayClientMessage(Component.literal("§b[AutoBot] §f" + text), false);
        }
    }
}
