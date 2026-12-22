package de.autobot;

import java.util.ArrayList;
import java.util.List;

/** Liest (ueber Reflection, ohne feste Abhaengigkeit) die Namen der in Litematica geladenen Platzierungen. */
public final class LitematicaLink {
    private LitematicaLink() {}

    /** Datei + Ursprung einer Platzierung (nur wenn unverdreht/unGespiegelt), sonst null. */
    public record Placement(java.io.File file, net.minecraft.core.BlockPos origin) {}

    public static Placement placement(int idx) {
        try {
            Class<?> dm = Class.forName("fi.dy.masa.litematica.data.DataManager");
            Object mgr = dm.getMethod("getSchematicPlacementManager").invoke(null);
            Object all = mgr.getClass().getMethod("getAllSchematicsPlacements").invoke(mgr);
            if (!(all instanceof List<?> l) || idx >= l.size()) return null;
            Object pl = l.get(idx);
            String rot = String.valueOf(pl.getClass().getMethod("getRotation").invoke(pl));
            String mir = String.valueOf(pl.getClass().getMethod("getMirror").invoke(pl));
            if (!rot.contains("NONE") || !mir.contains("NONE")) return null;
            Object f = pl.getClass().getMethod("getSchematicFile").invoke(pl);
            Object o = pl.getClass().getMethod("getOrigin").invoke(pl);
            if (!(f instanceof java.io.File file) || !file.isFile() || !(o instanceof net.minecraft.core.BlockPos bp)) return null;
            return new Placement(file, bp);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Namen aller Platzierungen in Litematica; leer, wenn Litematica fehlt oder nichts geladen ist. */
    public static List<String> names() {
        List<String> out = new ArrayList<>();
        try {
            Class<?> dm = Class.forName("fi.dy.masa.litematica.data.DataManager");
            Object mgr = dm.getMethod("getSchematicPlacementManager").invoke(null);
            Object all = mgr.getClass().getMethod("getAllSchematicsPlacements").invoke(mgr);
            if (all instanceof List<?> l) {
                for (Object pl : l) {
                    String n;
                    try {
                        n = String.valueOf(pl.getClass().getMethod("getName").invoke(pl));
                    } catch (Throwable e) {
                        n = "Platzierung " + (out.size() + 1);
                    }
                    out.add(n);
                }
            }
        } catch (Throwable ignored) {
            // Litematica nicht da oder andere Version - dann bleibt die Liste leer
        }
        return out;
    }
}
