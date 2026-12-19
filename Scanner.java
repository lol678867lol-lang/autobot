package de.autobot;

import java.util.function.ToIntFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Scannt die geladene Umgebung scheibchenweise (wenige Tausend Bloecke pro Tick). */
public final class Scanner {
    public record Hit(BlockPos pos, int score) {}

    private static final int R = 32;       // Radius horizontal
    private static final int H = 20;       // Radius vertikal
    private static final int BUDGET = 12000;

    private final ToIntFunction<BlockState> weigher;
    private final int threshold;
    private BlockPos center;
    private long idx;
    private int score;
    private BlockPos firstHit;

    public Scanner(ToIntFunction<BlockState> weigher, int threshold) {
        this.weigher = weigher;
        this.threshold = threshold;
    }

    public void reset() {
        center = null;
        idx = 0;
        score = 0;
        firstHit = null;
    }

    public Hit step(Minecraft mc) {
        if (mc.player == null || mc.level == null) return null;
        if (center == null) {
            center = mc.player.blockPosition();
            idx = 0;
            score = 0;
            firstHit = null;
        }
        int side = 2 * R + 1;
        int height = 2 * H + 1;
        long total = (long) side * side * height;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();

        for (int n = 0; n < BUDGET && idx < total; n++, idx++) {
            int i = (int) idx;
            int dx = i % side - R;
            int dz = (i / side) % side - R;
            int dy = i / (side * side) - H;
            m.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
            BlockState st = mc.level.getBlockState(m);
            if (st.isAir()) continue;
            int w = weigher.applyAsInt(st);
            if (w != 0) {
                score += w;
                if (w > 0 && firstHit == null) firstHit = m.immutable();
            }
        }
        if (idx >= total) {
            Hit result = (score >= threshold && firstHit != null) ? new Hit(firstHit, score) : null;
            center = null;
            return result;
        }
        return null;
    }
}
