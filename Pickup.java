package de.autobot;

import baritone.api.pathing.goals.GoalNear;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

/** Laeuft zu herumliegenden Items und sammelt sie auf (nur die gewuenschten). */
public final class Pickup {
    private final Predicate<ItemStack> wanted;
    private ItemEntity target;
    private int age, none, repath;
    private boolean blocked;
    private int waitNone = 30;
    private int radius = 14;

    public Pickup(Predicate<ItemStack> wanted) {
        this.wanted = wanted;
    }

    /** Kurzer Modus fuer zwischendurch: wartet weniger und sucht nur nahe Items. */
    public Pickup quick() {
        waitNone = 10;
        radius = 7;
        return this;
    }

    public void start() {
        age = 0;
        none = 0;
        repath = 0;
        target = null;
        blocked = false;
    }

    /** true, wenn ein gewuenschtes Item wegen vollem Inventar liegen bleiben musste. */
    public boolean wasBlocked() { return blocked; }

    /** true = fertig (nichts mehr da, Zeit abgelaufen oder Inventar voll). */
    public boolean tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return true;
        age++;
        if (age > 300) return true;

        if (target == null || !target.isAlive() || target.isRemoved()) {
            target = nearest(mc, p);
            if (target == null) {
                if (blocked) return true;
                return ++none >= waitNone; // kurz warten, Drops brauchen einen Moment
            }
            none = 0;
            repath = 0;
            go();
        } else if (++repath >= 20) {
            repath = 0;
            // Weg nur neu berechnen, wenn Baritone gar keinen mehr hat - sonst beim gewaehlten Weg bleiben
            if (!Bot.busy()) go();
        }
        return false;
    }

    private void go() {
        Bot.baritone().getCustomGoalProcess().setGoalAndPath(new GoalNear(target.blockPosition(), 1));
    }

    private ItemEntity nearest(Minecraft mc, LocalPlayer p) {
        List<ItemEntity> list = mc.level.getEntitiesOfClass(ItemEntity.class,
                p.getBoundingBox().inflate(radius), e -> e.isAlive() && wanted.test(e.getItem()));
        ItemEntity best = null;
        double bestD = Double.MAX_VALUE;
        boolean noRoom = false;
        for (ItemEntity e : list) {
            if (!Bot.hasRoomFor(p, e.getItem())) {
                noRoom = true;
                continue;
            }
            double d = e.distanceToSqr(p);
            if (d < bestD) {
                bestD = d;
                best = e;
            }
        }
        blocked = best == null && noRoom;
        return best;
    }

    public void stop() { Bot.cmd("cancel"); }
}
