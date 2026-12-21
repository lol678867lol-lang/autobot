package de.autobot;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Auto-Brechen: baut automatisch den Block ab, auf den du schaust (wie dauerhaft Linksklick halten).
 * Nimmt dafuer immer das schnellste Werkzeug. Spawner nur mit Silk-Touch-Spitzhacke, Bedrock/unzerstoerbares nie.
 * Laeuft nur, wenn keine Aufgabe aktiv ist und kein Menue offen ist.
 */
public final class AutoBreak {
    public static boolean enabled = false;

    private static boolean pressed;
    private static BlockPos last;
    private static boolean spawnerMsg;

    private AutoBreak() {}

    public static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || mc.gameMode == null) return;
        if (!enabled || mc.screen != null || p.containerMenu != p.inventoryMenu
                || TaskRunner.isRunning() || AutoRepair.active()) {
            release(mc);
            return;
        }
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            release(mc);
            return;
        }
        BlockPos pos = hit.getBlockPos();
        BlockState st = mc.level.getBlockState(pos);
        if (st.isAir() || st.getDestroySpeed(mc.level, pos) < 0) {
            release(mc);
            return;
        }
        if (st.is(Blocks.SPAWNER)) {
            if (!SpawnerTask.hasSilk(p.getMainHandItem())) SpawnerTask.equipSilk(mc, p);
            if (!SpawnerTask.hasSilk(p.getMainHandItem())) {
                if (!spawnerMsg) {
                    Bot.msg("§eSpawner im Fadenkreuz, aber keine Silk-Touch-Spitzhacke - ich lasse ihn stehen.");
                    spawnerMsg = true;
                }
                release(mc);
                return;
            }
        } else {
            spawnerMsg = false;
            if (!pos.equals(last)) Inv.holdBest(mc, p, st); // nur beim Zielwechsel das Werkzeug wechseln
        }
        last = pos;
        Inv.attack(mc, true);
        pressed = true;
    }

    private static void release(Minecraft mc) {
        if (pressed) {
            Inv.attack(mc, false);
            pressed = false;
        }
        last = null;
    }

    public static void toggle() {
        enabled = !enabled;
        Bot.msg("Auto-Brechen " + (enabled ? "§aAN§f - ich baue ab, worauf du schaust." : "§cAUS"));
        if (!enabled) release(Minecraft.getInstance());
    }
}
