package de.autobot;

import net.minecraft.core.BlockPos;

/** Vom Spieler markierte Positionen. */
public final class Marks {
    public static BlockPos pos1, pos2, origin;

    private Marks() {}

    public static String fmt(BlockPos p) {
        return p == null ? "-" : p.getX() + " " + p.getY() + " " + p.getZ();
    }
}
