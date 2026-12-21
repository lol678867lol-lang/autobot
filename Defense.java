package de.autobot;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Monster;

/**
 * Auto-Verteidigung: Solange eine Aufgabe laeuft, schlaegt der Bot feindliche Monster in Reichweite,
 * damit sie ihn nicht beim Bauen stoeren. Creeper werden schon frueher angegriffen, bevor sie explodieren.
 * Neutrale Mobs (Endermen, Zombie-Piglins, Woelfe ...) werden nie angegriffen.
 */
public final class Defense {
    public static boolean enabled = true;

    private Defense() {}

    public static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (!enabled || p == null || mc.level == null || mc.gameMode == null || mc.screen != null) return;
        if (!TaskRunner.isRunning() || p.containerMenu != p.inventoryMenu) return;
        if (p.getAttackStrengthScale(0.5f) < 1.0f) return;

        Monster target = null;
        double best = Double.MAX_VALUE;
        for (Monster m : mc.level.getEntitiesOfClass(Monster.class, p.getBoundingBox().inflate(4.0))) {
            if (!m.isAlive() || m instanceof NeutralMob) continue;
            double reach = m instanceof Creeper ? 3.6 : 3.0;
            double d = p.distanceTo(m);
            if (d > reach || d >= best || !p.hasLineOfSight(m)) continue;
            best = d;
            target = m;
        }
        if (target == null) return;
        if (!Inv.hold(mc, p, s -> s.is(ItemTags.SWORDS) && Safety.durability(s) > 0.05)) {
            Inv.hold(mc, p, s -> s.is(ItemTags.AXES) && Safety.durability(s) > 0.05);
        }
        p.lookAt(EntityAnchorArgument.Anchor.EYES, target.getEyePosition());
        mc.gameMode.attack(p, target);
        p.swing(InteractionHand.MAIN_HAND);
    }

    public static void toggle() {
        enabled = !enabled;
        Bot.msg("Auto-Verteidigung " + (enabled ? "§aAN" : "§cAUS"));
    }
}
