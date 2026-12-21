package de.autobot;

import baritone.api.BaritoneAPI;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Auto-Totem (immer aktiv, abschaltbar), Auto-Logout bei Lebensgefahr (nur ohne Totem) und Werkzeugschutz. */
public final class Safety {
    /** Logout-Schwelle in Lebenspunkten (2 = 1 Herz). 0 = aus. */
    public static int logoutHp = 6;
    /** Totem automatisch in die Zweithand legen - laeuft immer, nicht nur bei Aufgaben. */
    public static boolean autoTotem = true;
    private static final double MIN_DURABILITY = 0.05; // 5 %

    private static int ticks, totemCooldown;
    private static boolean loggingOut;

    private Safety() {}

    public static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return;

        // Auto-Totem: immer aktiv (wenn eingeschaltet). Jeden Tick pruefen, damit nach einem Totem-Einsatz
        // sofort der naechste in die Zweithand kommt. Auch bei offenem Inventar, solange nichts am Cursor haengt.
        if (autoTotem && !AutoRepair.active() && p.containerMenu == p.inventoryMenu && p.containerMenu.getCarried().isEmpty()) {
            if (totemCooldown > 0) {
                totemCooldown--;
            } else if (!p.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) {
                totemCooldown = tryEquipTotem(mc, p) ? 2 : 10;
            }
        }

        if (!TaskRunner.isRunning()) {
            loggingOut = false;
            return;
        }
        ticks++;
        if (ticks % 20 == 0) updateItemSaver(p);
        if (logoutHp <= 0 || loggingOut) return;

        float hp = p.getHealth() + p.getAbsorptionAmount();
        if (hp > logoutHp) return;
        if (hasTotemInHand(p)) return;       // Totem rettet uns
        if (autoTotem && tryEquipTotem(mc, p)) return; // Totem wird gerade in die Hand geholt

        loggingOut = true;
        Bot.msg("Lebensgefahr und kein Totem - Auto-Logout!");
        TaskRunner.stopAll();
        Bot.cmd("cancel");
        var conn = mc.getConnection();
        if (conn != null) {
            conn.getConnection().disconnect(Component.literal("AutoBot: Auto-Logout (Lebensgefahr, kein Totem)"));
        }
    }

    private static boolean hasTotemInHand(LocalPlayer p) {
        return p.getOffhandItem().is(Items.TOTEM_OF_UNDYING) || p.getMainHandItem().is(Items.TOTEM_OF_UNDYING);
    }

    /** Holt ein Totem aus dem Inventar in die Zweithand. true = Versuch wurde gemacht. */
    private static boolean tryEquipTotem(Minecraft mc, LocalPlayer p) {
        if (mc.gameMode == null) return false;
        Inventory inv = p.getInventory();
        for (int i = 0; i < 36; i++) {
            if (inv.getItem(i).is(Items.TOTEM_OF_UNDYING)) {
                int menuSlot = i < 9 ? 36 + i : i; // Hotbar liegt im Menue bei 36-44
                mc.gameMode.handleInventoryMouseClick(p.inventoryMenu.containerId, menuSlot, 40, ClickType.SWAP, p);
                return true;
            }
        }
        return false;
    }

    public static double durability(ItemStack s) {
        if (!s.isDamageableItem()) return 1.0;
        return (double) (s.getMaxDamage() - s.getDamageValue()) / s.getMaxDamage();
    }

    public static boolean hasUsablePickaxe(LocalPlayer p) {
        Inventory inv = p.getInventory();
        for (int i = 0; i < 36; i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(ItemTags.PICKAXES) && durability(s) > MIN_DURABILITY) return true;
        }
        return false;
    }

    /**
     * Baritone vergleicht eine feste Haltbarkeits-Schwelle (Punkte). Wir setzen sie auf 5 % des
     * robustesten mitgefuehrten Werkzeugs; Baritone nimmt dann automatisch das naechstbeste.
     */
    private static void updateItemSaver(LocalPlayer p) {
        int threshold = 0;
        Inventory inv = p.getInventory();
        for (int i = 0; i < 36; i++) {
            ItemStack s = inv.getItem(i);
            if (s.isDamageableItem() && (s.is(ItemTags.PICKAXES) || s.is(ItemTags.AXES) || s.is(ItemTags.SHOVELS))) {
                threshold = Math.max(threshold, (int) Math.ceil(s.getMaxDamage() * MIN_DURABILITY));
            }
        }
        BaritoneAPI.getSettings().itemSaver.value = true;
        BaritoneAPI.getSettings().itemSaverThreshold.value = Math.max(threshold, 5);
    }
}
