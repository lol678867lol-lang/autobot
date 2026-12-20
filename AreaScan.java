package de.autobot;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Scannt die geladene Umgebung scheibchenweise und sammelt ALLE passenden Bloecke (nicht nur den ersten). */
public final class AreaScan {
    public record Result(List<BlockPos> hits, int score) {}

    private static final int BUDGET = 12000;

    private final ToIntFunction<BlockState> weigher;
    private final int rh, rv;
    private final List<BlockPos> hits = new ArrayList<>();
    private BlockPos center;
    private long idx;
    private int score;

    public AreaScan(ToIntFunction<BlockState> weigher, int horizontalRadius, int verticalRadius) {
        this.weigher = weigher;
        this.rh = horizontalRadius;
        this.rv = verticalRadius;
    }

    public void reset() {
        center = null;
        idx = 0;
        score = 0;
        hits.clear();
    }

    /** null = Scan laeuft noch, sonst das Ergebnis einer kompletten Runde. */
    public Result step(Minecraft mc) {
        if (mc.player == null || mc.level == null) return null;
        if (center == null) {
            center = mc.player.blockPosition();
            idx = 0;
            score = 0;
            hits.clear();
        }
        int side = 2 * rh + 1;
        int height = 2 * rv + 1;
        long total = (long) side * side * height;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();

        for (int n = 0; n < BUDGET && idx < total; n++, idx++) {
            int i = (int) idx;
            int dx = i % side - rh;
            int dz = (i / side) % side - rh;
            int dy = i / (side * side) - rv;
            m.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
            BlockState st = mc.level.getBlockState(m);
            if (st.isAir()) continue;
            int w = weigher.applyAsInt(st);
            if (w != 0) {
                score += w;
                if (w > 0) hits.add(m.immutable());
            }
        }
        if (idx >= total) {
            Result r = new Result(new ArrayList<>(hits), score);
            center = null;
            return r;
        }
        return null;
    }
}
