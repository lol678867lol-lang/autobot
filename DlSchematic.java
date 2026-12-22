package de.autobot;

import java.util.*;

/** Gemeinsame Voxel-Darstellung fuer .litematic und .schem. Index: x + sx*(z + sz*y). */
final class DlSchematic {
    final int sx, sy, sz;
    final int[] data;          // Palettenindex, -1 = Luft
    final int[] paletteColors; // ARGB
    final int blockCount;

    private DlSchematic(int sx, int sy, int sz, int[] data, int[] colors, int count) {
        this.sx = sx; this.sy = sy; this.sz = sz;
        this.data = data; this.paletteColors = colors; this.blockCount = count;
    }

    private static final class Region {
        int ox, oy, oz, w, h, l;
        String[] names;
        int[] idx;
    }

    static DlSchematic parse(byte[] bytes) throws Exception {
        Map<String, Object> root = DlNbt.map(DlNbt.read(bytes));
        List<Region> regions = new ArrayList<>();
        if (root.containsKey("Regions")) {
            for (Object r : DlNbt.map(root.get("Regions")).values()) regions.add(litematicRegion(DlNbt.map(r)));
        } else {
            Map<String, Object> s = root.containsKey("DlSchematic") ? DlNbt.map(root.get("DlSchematic")) : root;
            regions.add(spongeRegion(s));
        }
        if (regions.isEmpty()) throw new IllegalStateException("Keine Daten gefunden");
        return merge(regions);
    }

    // ---------- Litematica ----------

    private static Region litematicRegion(Map<String, Object> r) {
        Map<String, Object> pos = DlNbt.map(r.get("Position"));
        Map<String, Object> size = DlNbt.map(r.get("Size"));
        int px = DlNbt.i(pos.get("x")), py = DlNbt.i(pos.get("y")), pz = DlNbt.i(pos.get("z"));
        int rx = DlNbt.i(size.get("x")), ry = DlNbt.i(size.get("y")), rz = DlNbt.i(size.get("z"));
        Region g = new Region();
        g.w = Math.abs(rx); g.h = Math.abs(ry); g.l = Math.abs(rz);
        g.ox = px + (rx < 0 ? rx + 1 : 0);
        g.oy = py + (ry < 0 ? ry + 1 : 0);
        g.oz = pz + (rz < 0 ? rz + 1 : 0);
        long vol = (long) g.w * g.h * g.l;
        if (vol <= 0 || vol > 40_000_000L) throw new IllegalStateException("DlSchematic zu gross fuer die Vorschau");

        List<Object> pal = DlNbt.list(r.get("BlockStatePalette"));
        g.names = new String[Math.max(1, pal.size())];
        for (int k = 0; k < pal.size(); k++) {
            Object n = DlNbt.map(pal.get(k)).get("Name");
            g.names[k] = n instanceof String ? (String) n : "minecraft:air";
        }
        if (pal.isEmpty()) g.names[0] = "minecraft:air";

        int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(g.names.length - 1));
        long mask = (1L << bits) - 1L;
        long[] arr = r.get("BlockStates") instanceof long[] ? (long[]) r.get("BlockStates") : new long[0];
        g.idx = new int[(int) vol];
        for (int i = 0; i < g.idx.length; i++) {
            int v = unpack(arr, bits, mask, i);
            g.idx[i] = v < g.names.length ? v : 0;
        }
        return g;
    }

    static int unpack(long[] arr, int bits, long mask, long index) {
        long start = index * bits;
        int a = (int) (start >>> 6);
        int b = (int) (((index + 1) * bits - 1) >>> 6);
        int off = (int) (start & 63);
        if (a >= arr.length) return 0;
        if (a == b) return (int) ((arr[a] >>> off) & mask);
        if (b >= arr.length) return (int) ((arr[a] >>> off) & mask);
        return (int) (((arr[a] >>> off) | (arr[b] << (64 - off))) & mask);
    }

    // ---------- Sponge .schem (v2 + v3) ----------

    private static Region spongeRegion(Map<String, Object> s) {
        Region g = new Region();
        g.w = DlNbt.i(s.get("Width")); g.h = DlNbt.i(s.get("Height")); g.l = DlNbt.i(s.get("Length"));
        long vol = (long) g.w * g.h * g.l;
        if (vol <= 0 || vol > 40_000_000L) throw new IllegalStateException("Ungueltige oder zu grosse DlSchematic");

        Map<String, Object> pal;
        byte[] blockData;
        if (s.containsKey("Blocks")) {
            Map<String, Object> b = DlNbt.map(s.get("Blocks"));
            pal = DlNbt.map(b.get("Palette"));
            blockData = b.get("Data") instanceof byte[] ? (byte[]) b.get("Data") : new byte[0];
        } else {
            pal = DlNbt.map(s.get("Palette"));
            blockData = s.get("BlockData") instanceof byte[] ? (byte[]) s.get("BlockData") : new byte[0];
        }
        int max = 0;
        for (Object v : pal.values()) max = Math.max(max, DlNbt.i(v));
        g.names = new String[max + 1];
        Arrays.fill(g.names, "minecraft:air");
        for (Map.Entry<String, Object> e : pal.entrySet()) g.names[DlNbt.i(e.getValue())] = e.getKey();

        g.idx = new int[(int) vol];
        int p = 0;
        for (int i = 0; i < g.idx.length && p < blockData.length; i++) {
            int val = 0, shift = 0;
            while (p < blockData.length) {
                int bt = blockData[p++] & 0xFF;
                val |= (bt & 0x7F) << shift;
                if ((bt & 0x80) == 0) break;
                shift += 7;
            }
            g.idx[i] = val < g.names.length ? val : 0;
        }
        return g;
    }

    // ---------- zusammenfuehren ----------

    private static boolean isAir(String name) {
        String n = name;
        int b = n.indexOf('[');
        if (b >= 0) n = n.substring(0, b);
        return n.endsWith("air") || n.endsWith("structure_void");
    }

    private static DlSchematic merge(List<Region> regions) {
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (Region r : regions) {
            minX = Math.min(minX, r.ox); minY = Math.min(minY, r.oy); minZ = Math.min(minZ, r.oz);
            maxX = Math.max(maxX, r.ox + r.w); maxY = Math.max(maxY, r.oy + r.h); maxZ = Math.max(maxZ, r.oz + r.l);
        }
        int sx = maxX - minX, sy = maxY - minY, sz = maxZ - minZ;
        long vol = (long) sx * sy * sz;
        if (vol <= 0 || vol > 60_000_000L) throw new IllegalStateException("DlSchematic zu gross fuer die Vorschau");

        int[] data = new int[(int) vol];
        Arrays.fill(data, -1);
        Map<String, Integer> global = new HashMap<>();
        List<Integer> colors = new ArrayList<>();
        int count = 0;
        for (Region r : regions) {
            int[] map = new int[r.names.length];
            for (int k = 0; k < r.names.length; k++) {
                if (isAir(r.names[k])) { map[k] = -1; continue; }
                Integer gi = global.get(r.names[k]);
                if (gi == null) {
                    gi = colors.size();
                    global.put(r.names[k], gi);
                    colors.add(DlColors.of(r.names[k]));
                }
                map[k] = gi;
            }
            for (int y = 0; y < r.h; y++) {
                for (int z = 0; z < r.l; z++) {
                    for (int x = 0; x < r.w; x++) {
                        int g = map[r.idx[x + r.w * (z + r.l * y)]];
                        if (g < 0) continue;
                        int gx = r.ox - minX + x, gy = r.oy - minY + y, gz = r.oz - minZ + z;
                        int di = gx + sx * (gz + sz * gy);
                        if (data[di] < 0) count++;
                        data[di] = g;
                    }
                }
            }
        }
        int[] pc = new int[colors.size()];
        for (int i = 0; i < pc.length; i++) pc[i] = colors.get(i);
        return new DlSchematic(sx, sy, sz, data, pc, count);
    }
}
