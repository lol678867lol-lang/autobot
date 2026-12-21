package de.autobot;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.Items;

/** Craftet per Klick im 2x2-Inventarraster oder an einer Werkbank (3x3). */
public final class CraftStep extends StationStep {
    private enum C { FILL, OPS, RESULT, CLEAR }

    private final String label;
    private final Rules.Spec spec;
    private final Predicate<ItemStack> out;
    private final int crafts;
    private final boolean table;
    private final List<Predicate<ItemStack>> cells = new ArrayList<>(); // Zellen im Raster (null = leer), Breite gw
    private final Deque<Runnable> ops = new ArrayDeque<>();
    private final int gw;

    private C c;
    private int remaining, batch, before, wait, bad;
    private boolean abort;

    public CraftStep(Rules.Spec spec, Predicate<ItemStack> out, int crafts, String label) {
        super(spec.w() > 2 || spec.h() > 2 ? Blocks.CRAFTING_TABLE : null, Items.CRAFTING_TABLE);
        this.spec = spec;
        this.out = out;
        this.crafts = crafts;
        this.label = label;
        this.table = spec.w() > 2 || spec.h() > 2;
        this.gw = table ? 3 : 2;
        for (int y = 0; y < gw; y++) {
            for (int x = 0; x < gw; x++) {
                Predicate<ItemStack> pr = null;
                if (y < spec.h() && x < spec.rows()[y].length()) {
                    char ch = spec.rows()[y].charAt(x);
                    Rules.Ing ing = spec.ing().get(ch);
                    if (ch != '.' && ing != null) pr = ing.pred();
                }
                cells.add(pr);
            }
        }
    }

    @Override public String name() { return "Craften: " + label + " x" + crafts; }

    @Override
    protected void reset() {
        c = C.FILL;
        remaining = crafts;
        wait = 0;
        bad = 0;
        abort = false;
        ops.clear();
    }

    @Override protected boolean menuOpen(LocalPlayer p) { return p.containerMenu instanceof CraftingMenu; }

    @Override
    protected boolean work(Minecraft mc, LocalPlayer p) {
        switch (c) {
            case FILL -> {
                if (remaining <= 0) return true;
                before = Inv.count(p, out);
                Map<Predicate<ItemStack>, Integer> uses = new IdentityHashMap<>();
                for (Predicate<ItemStack> pr : cells) {
                    if (pr != null) uses.merge(pr, 1, Integer::sum);
                }
                int b = Math.min(remaining, 16);
                for (Map.Entry<Predicate<ItemStack>, Integer> e : uses.entrySet()) {
                    int slot = Inv.menuSlot(p, menu, e.getKey());
                    if (slot < 0) {
                        fail = true;
                        return true;
                    }
                    b = Math.min(b, menu.getSlot(slot).getItem().getCount() / e.getValue());
                }
                if (b <= 0) {
                    fail = true;
                    return true;
                }
                ops.clear();
                for (int i = 0; i < cells.size(); i++) {
                    Predicate<ItemStack> pr = cells.get(i);
                    if (pr == null) continue;
                    final int src = Inv.menuSlot(p, menu, pr);
                    final int target = 1 + i;
                    ops.add(() -> Inv.click(mc, p, menu, src, 0, ClickType.PICKUP));
                    for (int k = 0; k < b; k++) ops.add(() -> Inv.click(mc, p, menu, target, 1, ClickType.PICKUP));
                    ops.add(() -> Inv.click(mc, p, menu, src, 0, ClickType.PICKUP));
                }
                batch = b;
                c = C.OPS;
                return false;
            }
            case OPS -> {
                Runnable r = ops.poll();
                if (r == null) {
                    c = C.RESULT;
                    wait = 0;
                    return false;
                }
                r.run();
                return false;
            }
            case RESULT -> {
                ItemStack res = menu.getSlot(0).getItem();
                if (res.isEmpty() || !out.test(res)) {
                    if (++wait > 25) {
                        abort = true;
                        c = C.CLEAR;
                    }
                    return false;
                }
                Inv.click(mc, p, menu, 0, 0, ClickType.QUICK_MOVE);
                c = C.CLEAR;
                wait = 0;
                return false;
            }
            case CLEAR -> {
                if (++wait < 6) return false;
                for (int i = 1; i <= gw * gw; i++) {
                    if (!menu.getSlot(i).getItem().isEmpty()) {
                        Inv.click(mc, p, menu, i, 0, ClickType.QUICK_MOVE);
                        return false;
                    }
                }
                if (!menu.getCarried().isEmpty()) {
                    int free = -1;
                    for (int i = 0; i < menu.slots.size(); i++) {
                        var s = menu.getSlot(i);
                        if (s.container == p.getInventory() && s.getContainerSlot() < 36 && s.getItem().isEmpty()) {
                            free = i;
                            break;
                        }
                    }
                    if (free >= 0) Inv.click(mc, p, menu, free, 0, ClickType.PICKUP);
                }
                int got = Inv.count(p, out) - before;
                if (abort || got <= 0) {
                    if (++bad > 1 || abort) {
                        fail = true;
                        return true;
                    }
                } else {
                    remaining -= batch;
                }
                c = C.FILL;
                return remaining <= 0;
            }
        }
        return false;
    }
}
