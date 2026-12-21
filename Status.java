package de.autobot;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Zeigt in der Actionbar (ueber der Hotbar), was die Mod gerade tut. */
public final class Status {
    public static boolean enabled = true;
    private static int ticks;

    private Status() {}

    public static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        String cur = TaskRunner.currentName();
        if (!enabled || p == null || cur == null) return;
        if (++ticks % 20 != 0) return;

        int totems = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.is(Items.TOTEM_OF_UNDYING)) totems += s.getCount();
        }
        if (p.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) totems++;
        String queue = TaskRunner.queueNames().isEmpty() ? "" : "  | Queue: " + TaskRunner.queueNames().size();
        String detail = TaskRunner.currentDetail();
        String txt = (TaskRunner.isPaused() ? "§e[PAUSE] " : "§a[AutoBot] ") + "§f" + cur
                + (detail == null ? "" : " §7> §f" + detail)
                + "  §7| Totems: " + totems + queue;
        p.displayClientMessage(Component.literal(txt), true);
    }
}
