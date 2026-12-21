package de.autobot;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Schmilzt Items im Ofen (Ofen wird bei Bedarf selbst aufgestellt und danach wieder mitgenommen). */
public final class SmeltStep extends StationStep {
    private enum Sm { LOAD, OPS, WAIT, TAKE }

    private final Item in, outItem;
    private final int n;
    private final Predicate<ItemStack> out;
    private final Deque<Runnable> ops = new ArrayDeque<>();

    private Sm s;
    private int target, before, waitT, takeIdx;

    public SmeltStep(Item in, Item outItem, int n) {
        super(Blocks.FURNACE, Items.FURNACE);
        this.in = in;
        this.outItem = outItem;
        this.n = n;
        this.out = st -> st.is(outItem);
    }

    @Override public String name() { return "Schmelzen: " + Rules.path(outItem) + " x" + n; }

    @Override
    protected void reset() {
        s = Sm.LOAD;
        ops.clear();
        waitT = 0;
        takeIdx = 0;
    }

    @Override protected int maxAge() { return n * 230 + 1500; }

    @Override protected boolean menuOpen(LocalPlayer p) { return p.containerMenu instanceof FurnaceMenu; }

    @Override
    protected boolean work(Minecraft mc, LocalPlayer p) {
        switch (s) {
            case LOAD -> {
                before = Inv.count(p, out);
                final int src = Inv.menuSlot(p, menu, st -> st.is(in));
                if (src < 0) {
                    fail = true;
                    return true;
                }
                target = Math.min(n, menu.getSlot(src).getItem().getCount());
                ops.add(() -> Inv.click(mc, p, menu, src, 0, ClickType.PICKUP));
                for (int i = 0; i < target; i++) ops.add(() -> Inv.click(mc, p, menu, 0, 1, ClickType.PICKUP));
                ops.add(() -> Inv.click(mc, p, menu, src, 0, ClickType.PICKUP));

                int fuelSlot = Inv.menuSlot(p, menu, st -> st.is(ItemTags.COALS));
                int fuelCount = (target + 7) / 8;
                if (fuelSlot < 0) {
                    fuelSlot = Inv.menuSlot(p, menu, st -> st.is(ItemTags.PLANKS));
                    fuelCount = (2 * target) / 3 + 2;
                }
                if (fuelSlot < 0) {
                    fuelSlot = Inv.menuSlot(p, menu, st -> st.is(ItemTags.LOGS));
                    fuelCount = (2 * target) / 3 + 2;
                }
                if (fuelSlot < 0) {
                    Bot.msg("§eKein Brennstoff zum Schmelzen.");
                    fail = true;
                    return true;
                }
                final int fs = fuelSlot;
                fuelCount = Math.min(fuelCount, menu.getSlot(fs).getItem().getCount());
                ops.add(() -> Inv.click(mc, p, menu, fs, 0, ClickType.PICKUP));
                for (int i = 0; i < fuelCount; i++) ops.add(() -> Inv.click(mc, p, menu, 1, 1, ClickType.PICKUP));
                ops.add(() -> Inv.click(mc, p, menu, fs, 0, ClickType.PICKUP));
                s = Sm.OPS;
                return false;
            }
            case OPS -> {
                Runnable r = ops.poll();
                if (r == null) {
                    s = Sm.WAIT;
                    waitT = 0;
                    return false;
                }
                r.run();
                return false;
            }
            case WAIT -> {
                waitT++;
                if (waitT % 10 == 0 && !menu.getSlot(2).getItem().isEmpty()) {
                    Inv.click(mc, p, menu, 2, 0, ClickType.QUICK_MOVE);
                }
                int produced = Inv.count(p, out) - before;
                if (produced >= target || waitT > target * 215 + 300) {
                    if (produced <= 0) fail = true;
                    s = Sm.TAKE;
                    takeIdx = 0;
                }
                return false;
            }
            case TAKE -> {
                if (!menu.getSlot(2).getItem().isEmpty()) {
                    Inv.click(mc, p, menu, 2, 0, ClickType.QUICK_MOVE);
                    return false;
                }
                if (takeIdx < 2) {
                    if (!menu.getSlot(takeIdx).getItem().isEmpty()) Inv.click(mc, p, menu, takeIdx, 0, ClickType.QUICK_MOVE);
                    takeIdx++;
                    return false;
                }
                return true;
            }
        }
        return false;
    }
}
