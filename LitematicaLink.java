package de.autobot;

import java.util.ArrayList;
import java.util.List;

/** Liest (ueber Reflection, ohne feste Abhaengigkeit) die Namen der in Litematica geladenen Platzierungen. */
public final class LitematicaLink {
    private LitematicaLink() {}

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
