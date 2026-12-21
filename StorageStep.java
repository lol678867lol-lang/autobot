package de.autobot;

import baritone.api.pathing.goals.GoalNear;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.phys.Vec3;

/** Geht zu den Kisten der Basis und liest sie (SCAN), holt Material heraus (WITHDRAW) oder lagert ein (DEPOSIT). */
public final class StorageStep implements Step {
    public enum Mode { SCAN, WITHDRAW, DEPOSIT }

    private enum Ph { NEXT, GO, OPEN, WORK }

    private final Mode mode;
    private final Map<Item, Integer> want; // nur WITHDRAW: was noch fehlt

    private List<BlockPos> list;
    private int idx, age, delay, tries, wait;
    private Ph ph;
    private BlockPos pos;
    private AbstractContainerMenu menu;
    private boolean fail, full;
    private final Map<Item, Integer> seen = new HashMap<>();

    // letzte Aktion (damit wir die tatsaechlich bewegte Menge verbuchen koennen)
    private int pendingSlot;
    private Item pendingItem;
    private int pendingBefore;
    private final Set<Integer> failedSlots = new HashSet<>();

    private StorageStep(Mode mode, Map<Item, Integer> want) {
        this.mode = mode;
        this.want = want;
    }

    public static StorageStep scan() { return new StorageStep(Mode.SCAN, null); }

    public static StorageStep withdraw(Map<Item, Integer> want) { return new StorageStep(Mode.WITHDRAW, new HashMap<>(want)); }

    public static StorageStep deposit() { return new StorageStep(Mode.DEPOSIT, null); }

    /** Stimmt, wenn beim Einlagern mangels Platz etwas uebrig blieb. */
    public boolean wasFull() { return full; }

    @Override
    public String name() {
        return switch (mode) {
            case SCAN -> "Lager lesen";
            case WITHDRAW -> "Aus dem Lager holen";
            case DEPOSIT -> "Im Lager einlagern";
        };
    }

    @Override
    public void start() {
        var mc = Minecraft.getInstance();
        list = mc.player == null ? List.of() : Storage.containers(mc, mc.player);
        idx = 0;
        age = 0;
        delay = 0;
        ph = Ph.NEXT;
        fail = false;
        full = false;
        pendingSlot = -1;
        seen.clear();
        if (mode == Mode.SCAN) {
            Storage.index.clear();
        }
        if (list.isEmpty()) {
            Bot.msg("§eKeine Kisten, Fässer oder Shulker in " + Marks.baseRadius + " Blöcken um die Basis gefunden.");
            fail = true;
        }
    }

    @Override
    public boolean tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || mc.gameMode == null) return false;
        if (fail) return true;
        if (++age > 6000) {
            fail = true;
            closeIfOpen(p);
            return true;
        }
        if (delay > 0) {
            delay--;
            return false;
        }
        switch (ph) {
            case NEXT -> {
                if (idx >= list.size()) {
                    if (mode == Mode.SCAN) Storage.scanned = true;
                    return true;
                }
                if (mode == Mode.WITHDRAW && want.values().stream().allMatch(v -> v <= 0)) return true;
                pos = list.get(idx);
                ph = Ph.GO;
                tries = 0;
                wait = 0;
            }
            case GO -> {
                double d = p.getEyePosition().distanceTo(Vec3.atCenterOf(pos));
                if (d <= 4.0) {
                    Bot.cmd("cancel");
                    ph = Ph.OPEN;
                    tries = 0;
                    return false;
                }
                if (wait % 40 == 0) Bot.baritone().getCustomGoalProcess().setGoalAndPath(new GoalNear(pos, 2));
                if (++wait > 900) {
                    Bot.msg("§eKomme nicht an die Kiste bei " + Marks.fmt(pos) + " heran - überspringe sie.");
                    Bot.cmd("cancel");
                    idx++;
                    ph = Ph.NEXT;
                }
            }
            case OPEN -> {
                if (Storage.isMenu(p.containerMenu)) {
                    menu = p.containerMenu;
                    failedSlots.clear();
                    pendingSlot = -1;
                    ph = Ph.WORK;
                    return false;
                }
                if (++tries > 10) {
                    idx++;
                    ph = Ph.NEXT;
                    return false;
                }
                Inv.useBlock(mc, p, pos);
                delay = 10;
            }
            case WORK -> {
                if (!Storage.isMenu(p.containerMenu)) {
                    idx++;
                    ph = Ph.NEXT;
                    return false;
                }
                if (work(mc, p)) {
                    p.closeContainer();
                    idx++;
                    ph = Ph.NEXT;
                    delay = 4;
                } else {
                    delay = 1;
                }
            }
        }
        return false;
    }

    private void settle() {
        if (pendingSlot < 0) return;
        ItemStack now = menu.getSlot(pendingSlot).getItem();
        int after = (!now.isEmpty() && now.getItem() == pendingItem) ? now.getCount() : 0;
        int moved = pendingBefore - after;
        if (moved > 0) {
            if (mode == Mode.DEPOSIT) {
                Storage.index.merge(pendingItem, moved, Integer::sum);
            } else {
                Storage.index.merge(pendingItem, -moved, Integer::sum);
            }
        } else {
            failedSlots.add(pendingSlot);
            if (mode == Mode.DEPOSIT) full = true;
        }
        pendingSlot = -1;
    }

    private boolean work(Minecraft mc, LocalPlayer p) {
        if (mode == Mode.SCAN) {
            for (Slot s : menu.slots) {
                if (s.container == p.getInventory()) continue;
                ItemStack st = s.getItem();
                if (!st.isEmpty()) Storage.index.merge(st.getItem(), st.getCount(), Integer::sum);
            }
            return true;
        }
        settle();
        if (mode == Mode.WITHDRAW) {
            if (Inv.freeSlots(p) == 0) return true;
            for (int i = 0; i < menu.slots.size(); i++) {
                Slot s = menu.slots.get(i);
                if (s.container == p.getInventory() || failedSlots.contains(i)) continue;
                ItemStack st = s.getItem();
                if (st.isEmpty()) continue;
                int w = want.getOrDefault(st.getItem(), 0);
                if (w <= 0) continue;
                pendingSlot = i;
                pendingItem = st.getItem();
                pendingBefore = st.getCount();
                want.put(st.getItem(), w - st.getCount());
                Inv.click(mc, p, menu, i, 0, ClickType.QUICK_MOVE);
                return false;
            }
            return true;
        }
        // DEPOSIT
        Map<Item, Integer> keptThrow = new HashMap<>();
        for (int i = 0; i < menu.slots.size(); i++) {
            Slot s = menu.slots.get(i);
            if (s.container != p.getInventory() || s.getContainerSlot() >= 36 || failedSlots.contains(i)) continue;
            ItemStack st = s.getItem();
            if (st.isEmpty() || keep(st)) continue;
            if (st.is(Items.COBBLESTONE) || st.is(Items.DIRT)) {
                int before = keptThrow.getOrDefault(st.getItem(), 0);
                keptThrow.put(st.getItem(), before + st.getCount());
                if (before < 64) continue; // die ersten 64 als Bau-/Brueckenbloecke behalten
            }
            pendingSlot = i;
            pendingItem = st.getItem();
            pendingBefore = st.getCount();
            Inv.click(mc, p, menu, i, 0, ClickType.QUICK_MOVE);
            return false;
        }
        return true;
    }

    /** Das bleibt immer beim Spieler: Werkzeug, Waffen, Ruestung, Essen, Totems, XP-Flaschen, Werkbank/Ofen. */
    private static boolean keep(ItemStack s) {
        return s.isDamageableItem()
                || s.is(ItemTags.PICKAXES) || s.is(ItemTags.AXES) || s.is(ItemTags.SHOVELS) || s.is(ItemTags.SWORDS)
                || s.is(Items.TOTEM_OF_UNDYING) || s.is(Items.EXPERIENCE_BOTTLE)
                || s.is(Items.CRAFTING_TABLE) || s.is(Items.FURNACE) || s.is(Items.WATER_BUCKET)
                || s.get(DataComponents.FOOD) != null;
    }

    private void closeIfOpen(LocalPlayer p) {
        if (p.containerMenu != p.inventoryMenu) p.closeContainer();
    }

    @Override public boolean failed() { return fail; }

    @Override
    public void stop() {
        var p = Minecraft.getInstance().player;
        if (p != null) closeIfOpen(p);
        Bot.cmd("cancel");
    }
}
