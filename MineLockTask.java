package de.autobot;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import baritone.api.pathing.goals.GoalNear;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;

/**
 * Abbauen mit festem Ziel: waehlt GENAU einen Block (den naechsten passenden), geht nur dorthin,
 * baut ihn ab und sammelt die Drops auf - erst danach wird der naechste Block gewaehlt.
 * Der Weg aendert sich dazwischen nie.
 */
public class MineLockTask implements Task {
    private enum S { SEARCH, APPROACH, MINE, MANUAL, PICKUP }

    private final String label;
    private final Set<String> ids;       // Block-Namen ohne "minecraft:", z.B. "diamond_ore"
    private final int count;             // 0 = unbegrenzt
    private final boolean needsPickaxe;
    private final AreaScan scan;
    private final Pickup pickup = new Pickup(s -> true).quick();
    private final Set<BlockPos> skipped = new HashSet<>();

    private S state;
    private BlockPos target;
    private Block targetBlock;
    private int age, stateAge, retries, mined;
    private boolean noneMsg, failed, finished, inRange;
    private int[] heading = {1, 0};
    private final Set<BlockPos> triedManual = new HashSet<>();

    public MineLockTask(String label, Set<String> ids, int count, boolean needsPickaxe) {
        this.label = label;
        this.ids = ids;
        this.count = count;
        this.needsPickaxe = needsPickaxe;
        final Set<String> set = ids;
        this.scan = new AreaScan(st -> set.contains(BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath()) ? 1 : 0, 32, 20);
    }

    @Override public String name() { return "Abbauen: " + label + (count > 0 ? " x" + count : ""); }

    @Override
    public void start() {
        Bot.configure();
        scan.reset();
        if (Minecraft.getInstance().player != null) heading = Bot.heading(Minecraft.getInstance().player);
        skipped.clear();
        triedManual.clear();
        age = 0;
        mined = 0;
        noneMsg = false;
        failed = false;
        finished = false;
        enter(S.SEARCH);
    }

    private void enter(S s) {
        if (state == S.MANUAL) Inv.attack(Minecraft.getInstance(), false);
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

        if (needsPickaxe && age % 20 == 0 && !Safety.hasUsablePickaxe(p)) {
            Bot.msg("Keine Spitzhacke mit mehr als 5% Haltbarkeit übrig - gestoppt, damit nichts kaputtgeht.");
            Bot.cmd("cancel");
            failed = true;
            return;
        }

        switch (state) {
            case SEARCH -> search(mc, p);
            case APPROACH -> approach(mc, p);
            case MINE -> mine(mc);
            case MANUAL -> manual(mc, p);
            case PICKUP -> {
                if (pickup.tick(mc)) {
                    pickup.stop();
                    if (count > 0 && mined >= count) finished = true;
                    else enter(S.SEARCH);
                }
            }
        }
    }

    private void search(Minecraft mc, LocalPlayer p) {
        AreaScan.Result r = scan.step(mc);
        if (r == null) return;
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (BlockPos pos : r.hits()) {
            if (skipped.contains(pos)) continue;
            double d = p.blockPosition().distSqr(pos);
            if (d < bestD) {
                bestD = d;
                best = pos;
            }
        }
        if (best != null) {
            target = best;
            targetBlock = mc.level.getBlockState(best).getBlock();
            retries = 0;
            noneMsg = false;
            Bot.cmd("cancel");
            // Erst festen Weg zum Ziel gehen (ein Ziel, kein Umplanen), erst dort abbauen
            Bot.baritone().getCustomGoalProcess().setGoalAndPath(new GoalNear(best, 2));
            enter(S.APPROACH);
            return;
        }
        if (!noneMsg) {
            Bot.msg("Nichts Passendes in Reichweite - erkunde weiter...");
            noneMsg = true;
        }
        if (!Bot.busy()) Bot.walkStraight(p, heading); // immer in dieselbe Richtung weitersuchen
    }

    private void approach(Minecraft mc, LocalPlayer p) {
        if (!mc.level.getBlockState(target).is(targetBlock)) {
            enter(S.SEARCH);
            return;
        }
        boolean near = p.getEyePosition().distanceTo(Vec3.atCenterOf(target)) <= 4.5;
        if (near || (stateAge > 60 && !Bot.busy()) || stateAge > 1500) {
            Bot.cmd("cancel");
            Bot.baritone().getBuilderProcess().clearArea(target, target);
            enter(S.MINE);
        }
    }

    private void mine(Minecraft mc) {
        if (!mc.level.getBlockState(target).is(targetBlock)) {
            mined++;
            if (mined % 10 == 0 || (count > 0 && mined >= count)) {
                Bot.msg("Abgebaut: " + mined + (count > 0 ? "/" + count : ""));
            }
            pickup.start();
            enter(S.PICKUP);
            return;
        }
        boolean stuck = stateAge > 100 && !Bot.busy();
        if (stuck || stateAge > 1200) {
            if (++retries > 4 || stateAge > 1200) {
                Bot.cmd("cancel");
                if (triedManual.add(target)) {
                    // Baritone traut sich nicht (z.B. Block grenzt an Wasser) - dann laufe ich hin und baue ihn selbst ab
                    Bot.msg("Baritone baut den Block bei " + Marks.fmt(target) + " nicht ab (Wasser?) - ich baue ihn selbst ab.");
                    inRange = false;
                    enter(S.MANUAL);
                } else {
                    Bot.msg("§eBlock bei " + Marks.fmt(target) + " nicht erreichbar - überspringe ihn.");
                    skipped.add(target);
                    enter(S.SEARCH);
                }
            } else {
                Bot.baritone().getBuilderProcess().clearArea(target, target);
                stateAge = 0;
            }
        }
    }

    /** Notfall: selbst hinlaufen und den Block von Hand abbauen (klappt auch an/unter Wasser). */
    private void manual(Minecraft mc, LocalPlayer p) {
        var st = mc.level.getBlockState(target);
        if (!st.is(targetBlock)) {
            mined++;
            pickup.start();
            enter(S.PICKUP);
            return;
        }
        if (stateAge > 900 || mc.gameMode == null) {
            Bot.msg("§eAuch von Hand nicht abbaubar - überspringe den Block.");
            skipped.add(target);
            Bot.cmd("cancel");
            enter(S.SEARCH);
            return;
        }
        Vec3 c = Vec3.atCenterOf(target);
        if (p.getEyePosition().distanceTo(c) > 4.2) {
            inRange = false;
            if (stateAge % 20 == 1 || (stateAge % 20 == 0 && !Bot.busy())) {
                Bot.baritone().getCustomGoalProcess().setGoalAndPath(new GoalNear(target, 2));
            }
            return;
        }
        if (!inRange) {
            inRange = true;
            Bot.cmd("cancel");
        }
        p.lookAt(EntityAnchorArgument.Anchor.EYES, c);
        Inv.holdBest(mc, p, st);
        Inv.attack(mc, true); // Angriffstaste halten: das Spiel baut den Block im Fadenkreuz ab
    }

    @Override public boolean done() { return failed || finished; }

    @Override
    public void stop() {
        Inv.attack(Minecraft.getInstance(), false);
        Bot.cmd("cancel");
    }
}
