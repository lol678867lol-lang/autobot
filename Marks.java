package de.autobot;

import net.minecraft.core.BlockPos;

/** Vom Spieler markierte Positionen. */
public final class Marks {
    public static BlockPos pos1, pos2, origin;
    /** Basis mit Kisten/Fässern/Shulkern, aus denen der Bot Material holt und in die er einlagert. */
    public static BlockPos base;
    public static int baseRadius = 12;
    /** Markiertes Nether-Portal (Oberwelt) und Ankunftsort im Nether. */
    public static BlockPos portal, netherArrival;

    private Marks() {}

    public static String fmt(BlockPos p) {
        return p == null ? "-" : p.getX() + " " + p.getY() + " " + p.getZ();
    }
}
