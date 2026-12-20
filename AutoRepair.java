package de.autobot;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Repariert Mending-Ausruestung mit XP-Flaschen: wirft sie nach unten auf die eigenen Fuesse.
 * Ruestung wird direkt repariert; beschaedigte Mending-Werkzeuge aus dem Inventar werden dafuer
 * kurz in die Zweithand gelegt und danach wieder zurueckgetauscht.
 */
public final class AutoRepair {
    public static boolean enabled = true;

    /** Reparatur starten, wenn Haltbarkeit (Anteil) <= diesem Wert. */
    private static final double START_BELOW = 0.5;
    /** Aufhoeren, wenn alle Ziele >= diesem Wert. */
    private static final double STOP_ABOVE = 0.95;
    private static final EquipmentSlot[] ARMOR = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private enum S { IDLE, THROW, RESTORE }

    private static S state = S.IDLE;
    private static int cooldown, timer, thrown, toolSlot, bottleSlot, prevSelected;
    private static boolean pausedByUs, bottleSwapped, toolSwapped;

    private AutoRepair() {}

    /** Waehrend der Reparatur duerfen Auto-Totem und Auto-Essen die Hand nicht anfassen. */
    public static boolean active() { return state != S.IDLE; }

    public static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null || mc.gameMode == null) return;

        switch (state) {
            case IDLE -> idle(mc, p);
            case THROW -> throwing(mc, p);
            case RESTORE -> restore(mc, p);
        }
    }

    // ---------- Start ----------

    private static void idle(Minecraft mc, LocalPlayer p) {
        if (!enabled || mc.screen != null || p.containerMenu != p.inventoryMenu) return;
        if (cooldown > 0) {
            cooldown--;
            return;
        }
        cooldown = 40;
        if (findBottle(p) < 0) return;

        boolean armorNeeds = false;
        for (EquipmentSlot e : ARMOR) {
            if (needs(p.getItemBySlot(e), START_BELOW)) armorNeeds = true;
        }
        int tool = -1;
        if (!armorNeeds && p.getHealth() >= 16) tool = findTool(p);
        if (!armorNeeds && tool < 0) return;

        prevSelected = p.getInventory().getSelectedSlot();
        toolSwapped = false;
        bottleSwapped = false;
        toolSlot = tool;
        if (tool >= 0) {
            click(mc, p, tool, 40); // Werkzeug <-> Zweithand
            toolSwapped = true;
        }
        bottleSlot = findBottle(p);
        if (bottleSlot < 0) {
            state = S.RESTORE;
            return;
        }
        if (bottleSlot < 9) {
            p.getInventory().setSelectedSlot(bottleSlot);
        } else {
            click(mc, p, bottleSlot, prevSelected); // Flaschen in den aktiven Hotbar-Slot tauschen
            bottleSwapped = true;
        }
        if (TaskRunner.isRunning() && !TaskRunner.isPaused()) {
            Bot.cmd("pause");
            pausedByUs = true;
        }
        timer = 0;
        thrown = 0;
        state = S.THROW;
        Bot.msg("Repariere Ausrüstung mit XP-Flaschen...");
    }

    // ---------- Werfen ----------

    private static void throwing(Minecraft mc, LocalPlayer p) {
        timer++;
        if (timer > 600 || thrown >= 48 || !p.getMainHandItem().is(Items.EXPERIENCE_BOTTLE)) {
            state = S.RESTORE;
            return;
        }
        if (timer % 5 != 0) return;
        if (allRepaired(p)) {
            state = S.RESTORE;
            return;
        }
        p.setXRot(90f); // nach unten werfen, die Orbs landen bei den Fuessen
        mc.gameMode.useItem(p, InteractionHand.MAIN_HAND);
        p.swing(InteractionHand.MAIN_HAND);
        thrown++;
    }

    private static boolean allRepaired(LocalPlayer p) {
        for (EquipmentSlot e : ARMOR) {
            if (needs(p.getItemBySlot(e), STOP_ABOVE)) return false;
        }
        return !(toolSwapped && needs(p.getOffhandItem(), STOP_ABOVE));
    }

    // ---------- Aufraeumen ----------

    private static void restore(Minecraft mc, LocalPlayer p) {
        if (bottleSwapped) click(mc, p, bottleSlot, prevSelected);
        if (toolSwapped) click(mc, p, toolSlot, 40);
        p.getInventory().setSelectedSlot(prevSelected);
        bottleSwapped = false;
        toolSwapped = false;
        if (pausedByUs) {
            pausedByUs = false;
            Bot.cmd("resume");
        }
        Bot.msg("Reparatur beendet (" + thrown + " Flaschen benutzt).");
        cooldown = 200;
        state = S.IDLE;
    }

    // ---------- Hilfen ----------

    /** Klick im Inventar-Menue mit "Tauschen" (button = Hotbar-Slot 0-8 oder 40 = Zweithand). */
    private static void click(Minecraft mc, LocalPlayer p, int invSlot, int button) {
        int menuSlot = invSlot < 9 ? 36 + invSlot : invSlot;
        mc.gameMode.handleInventoryMouseClick(p.inventoryMenu.containerId, menuSlot, button, ClickType.SWAP, p);
    }

    private static int findBottle(LocalPlayer p) {
        for (int i = 0; i < 36; i++) {
            if (p.getInventory().getItem(i).is(Items.EXPERIENCE_BOTTLE)) return i;
        }
        return -1;
    }

    /** Inventarplatz des am staerksten beschaedigten Mending-Werkzeugs, sonst -1. */
    private static int findTool(LocalPlayer p) {
        int best = -1;
        double bestD = START_BELOW;
        for (int i = 0; i < 36; i++) {
            ItemStack s = p.getInventory().getItem(i);
            boolean tool = s.is(ItemTags.PICKAXES) || s.is(ItemTags.AXES) || s.is(ItemTags.SHOVELS) || s.is(ItemTags.SWORDS);
            if (tool && needs(s, START_BELOW) && Safety.durability(s) <= bestD) {
                bestD = Safety.durability(s);
                best = i;
            }
        }
        return best;
    }

    /** Hat Mending und ist (anteilig) mindestens so stark beschaedigt, dass die Haltbarkeit <= limit ist. */
    private static boolean needs(ItemStack s, double limit) {
        if (s.isEmpty() || !s.isDamageableItem()) return false;
        var ench = s.get(DataComponents.ENCHANTMENTS);
        if (ench == null || !ench.toString().contains("mending")) return false;
        return Safety.durability(s) <= limit;
    }
}
