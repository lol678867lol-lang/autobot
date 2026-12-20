package de.autobot;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Isst automatisch, wenn der Hunger unter die Schwelle faellt (nimmt keine schlechten/wertvollen Items). */
public final class AutoEat {
    public static boolean enabled = true;
    /** Essen ab diesem Hungerwert (20 = voll, 14 = 7 Keulen). */
    private static final int HUNGER_BELOW = 14;

    private static int eating, cooldown;
    private static boolean pausedByUs;

    private AutoEat() {}

    public static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null || mc.gameMode == null) return;

        if (eating > 0) {
            eating--;
            mc.options.keyUse.setDown(true);
            if (eating == 0 || (eating < 36 && !p.isUsingItem())) finish(mc);
            return;
        }
        if (!enabled || AutoRepair.active() || mc.screen != null || p.containerMenu != p.inventoryMenu) return;
        if (cooldown > 0) {
            cooldown--;
            return;
        }
        if (p.getFoodData().getFoodLevel() > HUNGER_BELOW) return;

        int slot = foodSlot(p);
        if (slot < 0) {
            cooldown = 400; // kein Essen da - nicht staendig neu suchen
            return;
        }
        if (slot < 9) {
            p.getInventory().setSelectedSlot(slot);
        } else {
            int hotbar = p.getInventory().getSelectedSlot();
            mc.gameMode.handleInventoryMouseClick(p.inventoryMenu.containerId, slot, hotbar, ClickType.SWAP, p);
        }
        // Baritone kurz anhalten, damit es die Hand nicht waehrend des Essens wechselt
        if (TaskRunner.isRunning() && !TaskRunner.isPaused()) {
            Bot.cmd("pause");
            pausedByUs = true;
        }
        mc.gameMode.useItem(p, InteractionHand.MAIN_HAND);
        eating = 45;
    }

    private static void finish(Minecraft mc) {
        eating = 0;
        cooldown = 20;
        mc.options.keyUse.setDown(false);
        if (pausedByUs) {
            pausedByUs = false;
            Bot.cmd("resume");
        }
    }

    private static int foodSlot(LocalPlayer p) {
        for (int i = 0; i < 36; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.isEmpty() || s.get(DataComponents.FOOD) == null) continue;
            if (s.is(Items.ROTTEN_FLESH) || s.is(Items.SPIDER_EYE) || s.is(Items.POISONOUS_POTATO)
                    || s.is(Items.PUFFERFISH) || s.is(Items.CHORUS_FRUIT)
                    || s.is(Items.GOLDEN_APPLE) || s.is(Items.ENCHANTED_GOLDEN_APPLE)) continue;
            return i;
        }
        return -1;
    }
}
