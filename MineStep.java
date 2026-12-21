package de.autobot;

import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;

/** Baut so lange Bloecke ab, bis eine bestimmte Menge eines Items im Inventar ist. */
public final class MineStep implements Step {
    private final String label;
    private final Set<String> ids;
    private final Predicate<ItemStack> counter;
    private final int add;
    private final boolean ore;
    private final boolean needsPickaxe;

    private MineLockTask inner;
    private Pickup pu;
    private int goal, age, rounds, idle;
    private boolean started, fail;

    public MineStep(String label, Set<String> ids, Predicate<ItemStack> counter, int add, boolean ore, boolean needsPickaxe) {
        this.label = label;
        this.ids = ids;
        this.counter = counter;
        this.add = add;
        this.ore = ore;
        this.needsPickaxe = needsPickaxe;
    }

    @Override public String name() { return "Abbauen: " + label + " x" + add; }

    @Override
    public void start() {
        var p = Minecraft.getInstance().player;
        goal = (p == null ? 0 : Inv.count(p, counter)) + add;
        age = 0;
        rounds = 0;
        idle = 0;
        started = false;
        fail = false;
        inner = null;
        pu = null;
    }

    @Override
    public boolean tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return false;
        age++;
        if (age > 14000) {
            Bot.msg("§eZu lange für " + label + " gebraucht - gebe auf.");
            fail = true;
            stop();
            return true;
        }
        int have = Inv.count(p, counter);
        if (have >= goal) {
            stop();
            return true;
        }
        if (Inv.freeSlots(p) == 0) {
            Bot.msg("§eInventar voll - kann " + label + " nicht weiter sammeln.");
            fail = true;
            stop();
            return true;
        }
        if (ore) return tickOre(mc, have);

        if (inner == null) {
            if (++rounds > 6) {
                fail = true;
                return true;
            }
            inner = new MineLockTask(label, ids, goal - have, needsPickaxe);
            inner.start();
        }
        inner.tick();
        if (inner.done()) inner = null;
        return false;
    }

    private boolean tickOre(Minecraft mc, int have) {
        if (!started) {
            if (++rounds > 8) {
                Bot.msg("§eKeine Erze von " + label + " gefunden - gebe auf.");
                fail = true;
                return true;
            }
            Bot.configure();
            Bot.cmd("mine " + (goal - have) + " " + String.join(" ", ids));
            started = true;
            idle = 0;
            return false;
        }
        if (pu != null) {
            if (pu.tick(mc)) {
                pu.stop();
                pu = null;
                started = false;
            }
            return false;
        }
        if (Bot.busy()) {
            idle = 0;
        } else if (++idle >= 40) {
            pu = new Pickup(s -> true).quick();
            pu.start();
        }
        return false;
    }

    @Override public boolean failed() { return fail; }

    @Override
    public void stop() {
        if (inner != null) inner.stop();
        if (pu != null) pu.stop();
        Bot.cmd("cancel");
    }
}
