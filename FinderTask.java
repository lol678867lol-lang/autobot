package de.autobot;

import baritone.api.BaritoneAPI;
import baritone.api.pathing.goals.GoalNear;
import java.util.List;
import java.util.function.ToIntFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Erkundet per Baritone und scannt parallel. Sobald etwas gefunden wird, sucht sich die Mod das
 * NAECHSTE Ziel aus, bleibt bei genau diesem und geht dorthin - bei abbaubaren Zielen (z.B. Spawner)
 * baut sie es ab und sammelt es auf. Neu starten = neu suchen.
 */
public class FinderTask implements Task {
    private enum S { SEARCH, GOTO, APPROACH, MINE, PICKUP, DONE }

    private final String label;
    private final AreaScan scan;
    private final int threshold;
    private final boolean mine;
    private final Pickup pickup = new Pickup(s -> true);

    private S state;
    private BlockPos lock;
    private Block lockBlock;
    private int age, stateAge, retries;
    private int[] heading = {1, 0};

    public FinderTask(String label, ToIntFunction<BlockState> weigher, int threshold, boolean mine) {
        this.label = label;
        this.scan = new AreaScan(weigher, 40, 24);
        this.threshold = threshold;
        this.mine = mine;
    }

    @Override public String name() { return label + " suchen"; }

    @Override
    public void start() {
        age = 0;
        retries = 0;
        lock = null;
        scan.reset();
        enter(S.SEARCH);
        Bot.configure();
        var pl = Minecraft.getInstance().player;
        if (pl != null) {
            heading = Bot.heading(pl);
            Bot.walkStraight(pl, heading);
        }
    }

    private void enter(S s) {
        state = s;
        stateAge = 0;
    }

    @Override
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return;
        age++;
        stateAge++;

        switch (state) {
            case SEARCH -> {
                AreaScan.Result r = scan.step(mc);
                if (r != null && r.score() >= threshold && !r.hits().isEmpty()) {
                    lock = nearest(p, r.hits());
                    lockBlock = mc.level.getBlockState(lock).getBlock();
                    retries = 0;
                    Bot.cmd("cancel");
                    Bot.msg("§aGefunden: " + label + " bei " + Marks.fmt(lock) + " - gehe hin.");
                    startApproach();
                } else if (age > 60 && !Bot.busy()) {
                    Bot.walkStraight(p, heading); // weiter in dieselbe Richtung
                }
            }
            case GOTO -> {
                if (p.blockPosition().distSqr(lock) <= 36) {
                    Bot.msg("§aAngekommen bei " + label + " (" + Marks.fmt(lock) + ").");
                    Bot.cmd("cancel");
                    enter(S.DONE);
                } else if (stateAge > 100 && !Bot.busy()) {
                    retry();
                }
            }
            case APPROACH -> {
                
                boolean near = p.getEyePosition().distanceTo(net.minecraft.world.phys.Vec3.atCenterOf(lock)) <= 4.5;
                if (near || (stateAge > 60 && !Bot.busy()) || stateAge > 1500) {
                    Bot.cmd("cancel");
                    Bot.baritone().getBuilderProcess().clearArea(lock, lock);
                    enter(S.MINE);
                }
            }
            case MINE -> {
                if (lockBlock == Blocks.SPAWNER && stateAge % 10 == 0 && !SpawnerTask.hasSilk(p.getMainHandItem())) {
                    SpawnerTask.equipSilk(mc, p);
                }
                if (!mc.level.getBlockState(lock).is(lockBlock)) {
                    Bot.msg("Abgebaut - sammle auf...");
                    pickup.start();
                    enter(S.PICKUP);
                } else if (stateAge > 100 && !Bot.busy()) {
                    retry();
                }
            }
            case PICKUP -> {
                if (pickup.tick(mc)) {
                    pickup.stop();
                    enter(S.DONE);
                }
            }
            case DONE -> { }
        }
    }

    private static BlockPos nearest(LocalPlayer p, List<BlockPos> hits) {
        BlockPos best = hits.get(0);
        double bestD = Double.MAX_VALUE;
        for (BlockPos h : hits) {
            double d = p.blockPosition().distSqr(h);
            if (d < bestD) {
                bestD = d;
                best = h;
            }
        }
        return best;
    }

    private void startApproach() {
        if (mine) {
            if (lockBlock == Blocks.SPAWNER) {
                var mc = Minecraft.getInstance();
                if (SpawnerTask.silkSlot(mc.player) < 0) {
                    Bot.msg("§cKeine Spitzhacke mit Behutsamkeit (Silk Touch) - Spawner wird nicht abgebaut, nur angelaufen.");
                    Bot.baritone().getCustomGoalProcess().setGoalAndPath(new GoalNear(lock, 3));
                    enter(S.GOTO);
                    return;
                }
                BaritoneAPI.getSettings().preferSilkTouch.value = true;
                SpawnerTask.equipSilk(mc, mc.player);
            }
            Bot.baritone().getCustomGoalProcess().setGoalAndPath(new GoalNear(lock, 2));
            enter(S.APPROACH);
        } else {
            Bot.baritone().getCustomGoalProcess().setGoalAndPath(new GoalNear(lock, 3));
            enter(S.GOTO);
        }
    }

    private void retry() {
        if (++retries > 5) {
            Bot.msg("§eZiel nicht erreichbar - Suche beendet.");
            Bot.cmd("cancel");
            enter(S.DONE);
        } else {
            startApproach();
        }
    }

    @Override public boolean done() { return state == S.DONE; }

    @Override public void stop() { Bot.cmd("cancel"); }
}
