package de.autobot;

import java.util.List;
import java.util.Set;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Block-Heuristiken fuer Basefinder und Structurefinder. */
public final class Detectors {
    private Detectors() {}

    public record Structure(String name, Set<Block> blocks, int min, boolean mine) {}

    public static final List<Structure> STRUCTURES = List.of(
            new Structure("Spawner / Dungeon", Set.of(Blocks.SPAWNER), 1, true),
            new Structure("Dorf (Glocke)", Set.of(Blocks.BELL), 1, false),
            new Structure("Festung / Stronghold", Set.of(Blocks.END_PORTAL_FRAME), 1, false),
            new Structure("Nether-Festung", Set.of(Blocks.NETHER_BRICK_FENCE), 6, false),
            new Structure("Bastion", Set.of(Blocks.GILDED_BLACKSTONE), 2, false),
            new Structure("Ancient City", Set.of(Blocks.SCULK_SHRIEKER, Blocks.REINFORCED_DEEPSLATE), 1, false),
            new Structure("Trial Chamber", Set.of(Blocks.TRIAL_SPAWNER, Blocks.VAULT), 1, false),
            new Structure("Mineshaft", Set.of(Blocks.RAIL, Blocks.COBWEB), 20, false),
            new Structure("Ozeanmonument", Set.of(Blocks.PRISMARINE_BRICKS, Blocks.SEA_LANTERN), 30, false),
            new Structure("Ruined Portal", Set.of(Blocks.CRYING_OBSIDIAN), 1, false),
            new Structure("Archäologie-Fundort", Set.of(Blocks.SUSPICIOUS_SAND, Blocks.SUSPICIOUS_GRAVEL), 1, false)
    );

    /** Gewicht eines Blocks fuer "ist das eine Spielerbase?". Dorf-Glocke zieht stark ab. */
    public static int baseWeight(BlockState s) {
        Block b = s.getBlock();
        if (b == Blocks.BELL) return -1000; // Dorf, keine Spielerbase
        if (b == Blocks.HOPPER || b == Blocks.DISPENSER || b == Blocks.DROPPER || b == Blocks.OBSERVER
                || b == Blocks.PISTON || b == Blocks.STICKY_PISTON || b == Blocks.REPEATER
                || b == Blocks.COMPARATOR || b == Blocks.BEACON || b == Blocks.ENCHANTING_TABLE
                || b == Blocks.ENDER_CHEST || b == Blocks.ANVIL || b instanceof ShulkerBoxBlock) {
            return 3;
        }
        if (b == Blocks.CHEST || b == Blocks.TRAPPED_CHEST || b == Blocks.BARREL || b == Blocks.FURNACE
                || b == Blocks.BLAST_FURNACE || b == Blocks.SMOKER || b == Blocks.CRAFTING_TABLE
                || b instanceof BedBlock) {
            return 1;
        }
        return 0;
    }
}
