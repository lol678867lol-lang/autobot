package de.autobot;

import java.util.Arrays;

/** Einfacher Software-DlRenderer (isometrische Ansicht, drehbar). Liefert ARGB-Pixel, 0 = transparent. */
final class DlRenderer {
    private DlRenderer() {}

    private static final int[][] FACE = {
            {2, 3, 7, 6},   // oben  (+y)
            {1, 3, 7, 5},   // +x
            {0, 2, 6, 4},   // -x
            {4, 5, 7, 6},   // +z
            {0, 1, 3, 2}    // -z
    };
    private static final int[][] NORMAL = {{0, 1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}};

    static int[] render(DlSchematic s, float yaw, int size) {
        int[] px = new int[size * size];
        final float phi = (float) Math.toRadians(30);
        final float cosP = (float) Math.cos(phi), sinP = (float) Math.sin(phi);
        final float cs = (float) Math.cos(yaw), sn = (float) Math.sin(yaw);
        final int sx = s.sx, sy = s.sy, sz = s.sz;

        float radius = 0.5f * (float) Math.sqrt((double) sx * sx + (double) sy * sy + (double) sz * sz);
        float scale = Math.min(14f, (size / 2f - 6f) / Math.max(1f, radius));
        float cx = size / 2f, cy = size / 2f;

        float[] ox = new float[8], oy = new float[8];
        for (int c = 0; c < 8; c++) {
            int dx = c & 1, dy = (c >> 1) & 1, dz = (c >> 2) & 1;
            float xr = dx * cs - dz * sn;
            float zr = dx * sn + dz * cs;
            ox[c] = scale * xr;
            oy[c] = scale * (-dy * cosP + zr * sinP);
        }

        boolean[] visible = new boolean[5];
        float[] shade = new float[5];
        for (int f = 0; f < 5; f++) {
            int nx = NORMAL[f][0], ny = NORMAL[f][1], nz = NORMAL[f][2];
            float nxr = nx * cs - nz * sn;
            float nzr = nx * sn + nz * cs;
            visible[f] = ny * sinP + nzr * cosP > 0.001f;
            shade[f] = f == 0 ? 1f : Math.max(0.4f, Math.min(0.95f, 0.62f + 0.22f * nzr + 0.12f * nxr));
        }

        long[] keys = new long[Math.max(1, s.blockCount)];
        int n = 0;
        int[] data = s.data;
        for (int y = 0; y < sy; y++) {
            for (int z = 0; z < sz; z++) {
                for (int x = 0; x < sx; x++) {
                    int i = x + sx * (z + sz * y);
                    if (data[i] < 0) continue;
                    boolean any = false;
                    for (int f = 0; f < 5 && !any; f++) {
                        if (visible[f] && air(s, x + NORMAL[f][0], y + NORMAL[f][1], z + NORMAL[f][2])) any = true;
                    }
                    if (!any || n >= keys.length) continue;
                    float X = x - sx / 2f, Y = y - sy / 2f, Z = z - sz / 2f;
                    float zr = X * sn + Z * cs;
                    float depth = zr * cosP + Y * sinP;
                    keys[n++] = ((long) (int) ((depth + 4096f) * 64f) << 32) | (i & 0xFFFFFFFFL);
                }
            }
        }
        Arrays.sort(keys, 0, n);

        float[] xs = new float[4], ys = new float[4];
        int layer = sx * sz;
        for (int k = 0; k < n; k++) {
            int i = (int) (keys[k] & 0xFFFFFFFFL);
            int y = i / layer;
            int rem = i - y * layer;
            int z = rem / sx;
            int x = rem - z * sx;
            float X = x - sx / 2f, Y = y - sy / 2f, Z = z - sz / 2f;
            float xr = X * cs - Z * sn;
            float zr = X * sn + Z * cs;
            float bx = cx + scale * xr;
            float by = cy + scale * (-Y * cosP + zr * sinP);

            int base = s.paletteColors[data[i]];
            int h = (x * 73856093) ^ (y * 19349663) ^ (z * 83492791);
            float var = 1f + (((h >>> 8) & 15) - 8) * 0.006f;
            for (int f = 0; f < 5; f++) {
                if (!visible[f]) continue;
                if (!air(s, x + NORMAL[f][0], y + NORMAL[f][1], z + NORMAL[f][2])) continue;
                float m = shade[f] * var;
                int r = clamp(((base >> 16) & 0xFF) * m);
                int g = clamp(((base >> 8) & 0xFF) * m);
                int b = clamp((base & 0xFF) * m);
                for (int c = 0; c < 4; c++) {
                    xs[c] = bx + ox[FACE[f][c]];
                    ys[c] = by + oy[FACE[f][c]];
                }
                fillQuad(px, size, size, xs, ys, 0xFF000000 | (r << 16) | (g << 8) | b);
            }
        }
        return px;
    }

    private static int clamp(float v) {
        return v < 0 ? 0 : (v > 255 ? 255 : (int) v);
    }

    private static boolean air(DlSchematic s, int x, int y, int z) {
        if (x < 0 || y < 0 || z < 0 || x >= s.sx || y >= s.sy || z >= s.sz) return true;
        return s.data[x + s.sx * (z + s.sz * y)] < 0;
    }

    private static void fillQuad(int[] px, int w, int h, float[] xs, float[] ys, int color) {
        float minY = Math.min(Math.min(ys[0], ys[1]), Math.min(ys[2], ys[3]));
        float maxY = Math.max(Math.max(ys[0], ys[1]), Math.max(ys[2], ys[3]));
        int y0 = Math.max(0, (int) Math.floor(minY));
        int y1 = Math.min(h - 1, (int) Math.ceil(maxY));
        for (int y = y0; y <= y1; y++) {
            float yc = y + 0.5f;
            float xl = Float.MAX_VALUE, xr = -Float.MAX_VALUE;
            for (int e = 0; e < 4; e++) {
                float ax = xs[e], ay = ys[e], bx = xs[(e + 1) & 3], by = ys[(e + 1) & 3];
                if ((ay <= yc && by > yc) || (by <= yc && ay > yc)) {
                    float x = ax + (yc - ay) * (bx - ax) / (by - ay);
                    if (x < xl) xl = x;
                    if (x > xr) xr = x;
                }
            }
            if (xl > xr) continue;
            int a = Math.max(0, (int) Math.floor(xl));
            int b = Math.min(w - 1, (int) Math.ceil(xr));
            int row = y * w;
            for (int x = a; x <= b; x++) px[row + x] = color;
        }
    }
}
