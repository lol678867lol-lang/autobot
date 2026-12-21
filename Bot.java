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
        s.cancelOnGoalInvalidation.value = false; // einmal gewaehlten Weg zu Ende gehen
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
