package de.autobot;

import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Inventar- und Platzier-Helfer fuer Craften, Schmelzen und Materialbeschaffung. */
public final class Inv {
    private Inv() {}

    public static int count(LocalPlayer p, Predicate<ItemStack> f) {
        int n = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (!s.isEmpty() && f.test(s)) n += s.getCount();
        }
        ItemStack o = p.getOffhandItem();
        if (!o.isEmpty() && f.test(o)) n += o.getCount();
        return n;
    }

    public static int count(LocalPlayer p, Item it) {
        return count(p, s -> s.is(it));
    }

    public static int freeSlots(LocalPlayer p) {
        int n = 0;
        for (int i = 0; i < 36; i++) {
            if (p.getInventory().getItem(i).isEmpty()) n++;
        }
        return n;
    }

    /** Inventarplatz (0-35) des groessten passenden Stapels, sonst -1. */
    public static int slotOf(LocalPlayer p, Predicate<ItemStack> f) {
        int best = -1, bc = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (!s.isEmpty() && f.test(s) && s.getCount() > bc) {
                bc = s.getCount();
                best = i;
            }
        }
        return best;
    }

    /** Holt ein passendes Item in die Haupthand. */
    public static boolean hold(Minecraft mc, LocalPlayer p, Predicate<ItemStack> f) {
        int slot = slotOf(p, f);
        if (slot < 0) return false;
        if (slot < 9) {
            p.getInventory().setSelectedSlot(slot);
            return true;
        }
        if (p.containerMenu == p.inventoryMenu && mc.gameMode != null) {
            int hotbar = p.getInventory().getSelectedSlot();
            click(mc, p, p.inventoryMenu, slot, hotbar, ClickType.SWAP);
            return true;
        }
        return false;
    }

    /** Holt das Werkzeug in die Hand, das diesen Block am schnellsten abbaut (fast kaputte werden ignoriert). */
    public static void holdBest(Minecraft mc, LocalPlayer p, BlockState state) {
        int best = -1;
        float bs = 1.0f;
        for (int i = 0; i < 36; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.isEmpty() || Safety.durability(s) <= 0.05) continue;
            float sp = s.getDestroySpeed(state);
            if (sp > bs) {
                bs = sp;
                best = i;
            }
        }
        if (best < 0) return;
        if (best < 9) {
            p.getInventory().setSelectedSlot(best);
        } else if (p.containerMenu == p.inventoryMenu && mc.gameMode != null) {
            click(mc, p, p.inventoryMenu, best, p.getInventory().getSelectedSlot(), ClickType.SWAP);
        }
    }

    /** Angriffstaste (Linksklick) halten bzw. loslassen - so baut das Spiel selbst Bloecke ab. */
    public static void attack(Minecraft mc, boolean down) {
        mc.options.keyAttack.setDown(down);
    }

    public static void click(Minecraft mc, LocalPlayer p, AbstractContainerMenu m, int slot, int button, ClickType t) {
        mc.gameMode.handleInventoryMouseClick(m.containerId, slot, button, t, p);
    }

    /** Menue-Slot (nur Spieler-Inventar-Slots 0-35) des groessten passenden Stapels, sonst -1. */
    public static int menuSlot(LocalPlayer p, AbstractContainerMenu m, Predicate<ItemStack> f) {
        int best = -1, bc = 0;
        for (int i = 0; i < m.slots.size(); i++) {
            Slot s = m.slots.get(i);
            if (s.container != p.getInventory() || s.getContainerSlot() >= 36) continue;
            ItemStack st = s.getItem();
            if (st.isEmpty() || !f.test(st)) continue;
            if (st.getCount() > bc) {
                bc = st.getCount();
                best = i;
            }
        }
        return best;
    }

    /** Naechster Block dieser Art im Umkreis r (Wuerfel), sonst null. */
    public static BlockPos findBlock(Minecraft mc, LocalPlayer p, Block b, int r) {
        BlockPos c = p.blockPosition();
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    m.set(c.getX() + dx, c.getY() + dy, c.getZ() + dz);
                    if (mc.level.getBlockState(m).is(b)) {
                        double d = dx * dx + dy * dy + dz * dz;
                        if (d < bd) {
                            bd = d;
                            best = m.immutable();
                        }
                    }
                }
            }
        }
        return best;
    }

    /** Setzt den Block aus der Hand auf freien Boden neben dem Spieler. Gibt die Position zurueck oder null. */
    public static BlockPos placeNear(Minecraft mc, LocalPlayer p, Predicate<ItemStack> f) {
        if (mc.gameMode == null || mc.level == null) return null;
        BlockPos c = p.blockPosition();
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (dx == 0 && dz == 0) continue;
                BlockPos t = c.offset(dx, 0, dz);
                var here = mc.level.getBlockState(t);
                var below = mc.level.getBlockState(t.below());
                if (!here.isAir() || below.isAir() || !below.getFluidState().isEmpty()) continue;
                if (!mc.level.getBlockState(t.above()).isAir()) continue;
                double d = dx * dx + dz * dz;
                if (d < bd) {
                    bd = d;
                    best = t;
                }
            }
        }
        if (best == null || !hold(mc, p, f)) return null;
        BlockPos ground = best.below();
        BlockHitResult hit = new BlockHitResult(new Vec3(best.getX() + 0.5, best.getY(), best.getZ() + 0.5), Direction.UP, ground, false);
        mc.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, hit);
        p.swing(InteractionHand.MAIN_HAND);
        return best;
    }

    /** Rechtsklick auf einen Block (Werkbank/Ofen oeffnen). */
    public static void useBlock(Minecraft mc, LocalPlayer p, BlockPos pos) {
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        mc.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, hit);
        p.swing(InteractionHand.MAIN_HAND);
    }
}
