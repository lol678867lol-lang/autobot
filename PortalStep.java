package de.autobot;

import baritone.api.pathing.goals.GoalBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** Geht durch das markierte Nether-Portal hinein (toNether) oder durch das Ankunfts-Portal im Nether zurueck. */
public final class PortalStep implements Step {
    private final boolean toNether;
    private int age;
    private boolean fail;

    public PortalStep(boolean toNether) { this.toNether = toNether; }

    @Override public String name() { return toNether ? "In den Nether gehen" : "Zurück in die Oberwelt"; }

    @Override
    public void start() {
        age = 0;
        fail = false;
    }

    @Override
    public boolean tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return false;
        boolean inNether = mc.level.dimension().equals(Level.NETHER);
        BlockPos target;
        if (toNether) {
            if (inNether) {
                Marks.netherArrival = p.blockPosition();
                Bot.cmd("cancel");
                return true;
            }
            target = Marks.portal;
        } else {
            if (!inNether) {
                Bot.cmd("cancel");
                return true;
            }
            target = Marks.netherArrival;
        }
        if (target == null) {
            Bot.msg("§eKein Portal bekannt (in der Basis-Maske 'Portal markieren' benutzen).");
            fail = true;
            return true;
        }
        if (++age > 3600) {
            Bot.msg("§eKomme nicht durch das Portal - gebe auf.");
            fail = true;
            Bot.cmd("cancel");
            return true;
        }
        if (age % 40 == 1) Bot.baritone().getCustomGoalProcess().setGoalAndPath(new GoalBlock(target));
        return false;
    }

    @Override public boolean failed() { return fail; }

    @Override public void stop() { Bot.cmd("cancel"); }
}
