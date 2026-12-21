package de.autobot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

/** Das Lager an der Basis: Kisten, Fässer und (aufgestellte) Shulkerkisten im Umkreis der Basis. */
public final class Storage {
    private Storage() {}

    /** Zuletzt gesehener Gesamtinhalt aller Behaelter an der Basis. */
    public static final Map<Item, Integer> index = new HashMap<>();
    public static boolean scanned;

    public static int count(Item it) {
        return index.getOrDefault(it, 0);
    }

    public static void reset() {
        index.clear();
        scanned = false;
    }

    public static boolean isMenu(AbstractContainerMenu m) {
        return m instanceof ChestMenu || m instanceof ShulkerBoxMenu;
    }

    /** Alle Behaelter im Umkreis der Basis, nahe zuerst. */
    public static List<BlockPos> containers(Minecraft mc, LocalPlayer p) {
        List<BlockPos> out = new ArrayList<>();
        BlockPos b = Marks.base;
        if (b == null || mc.level == null) return out;
        int r = Marks.baseRadius;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                for (int y = -4; y <= 5; y++) {
                    m.set(b.getX() + x, b.getY() + y, b.getZ() + z);
                    if (!mc.level.hasChunkAt(m)) continue;
                    BlockState st = mc.level.getBlockState(m);
                    Block bl = st.getBlock();
                    if (!(bl instanceof ChestBlock || bl instanceof BarrelBlock || bl instanceof ShulkerBoxBlock)) continue;
                    // Doppelkiste nur einmal (linke Haelfte) - beide Haelften oeffnen dasselbe Inventar
                    if (st.hasProperty(ChestBlock.TYPE) && st.getValue(ChestBlock.TYPE) == ChestType.RIGHT) continue;
                    out.add(m.immutable());
                }
            }
        }
        out.sort((a, c) -> Double.compare(a.distSqr(p.blockPosition()), c.distSqr(p.blockPosition())));
        return out;
    }
}
