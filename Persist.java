package de.autobot.ui;

import de.autobot.AutoBreak;
import de.autobot.AutoRepair;
import de.autobot.Defense;
import de.autobot.Marks;
import de.autobot.Master;
import de.autobot.SchematicTask;
import de.autobot.Safety;
import de.autobot.ServerCmds;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;

/** Speichert Auswahl, gewaehlte Schematic, Basis und Portal in config/autobot-auswahl.properties - bleibt auch nach Neustart. */
public final class Persist {
    private Persist() {}

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("autobot-auswahl.properties");
    }

    private static String pos(BlockPos p) {
        return p == null ? "" : p.getX() + "," + p.getY() + "," + p.getZ();
    }

    private static BlockPos parse(String v) {
        try {
            if (v == null || v.isBlank()) return null;
            String[] a = v.split(",");
            return new BlockPos(Integer.parseInt(a[0].trim()), Integer.parseInt(a[1].trim()), Integer.parseInt(a[2].trim()));
        } catch (Exception e) {
            return null;
        }
    }

    public static void load() {
        Properties pr = new Properties();
        try (InputStream in = Files.newInputStream(file())) {
            pr.load(in);
        } catch (Exception e) {
            return; // noch keine Datei - kein Problem
        }
        try {
            for (String k : pr.stringPropertyNames()) {
                String v = pr.getProperty(k);
                if (k.startsWith("pick.")) {
                    Set<String> set = new LinkedHashSet<>();
                    for (String id : v.split(";")) if (!id.isBlank()) set.add(id);
                    PickScreen.MEMORY.put(k.substring(5), set);
                } else if (k.startsWith("count.")) {
                    PickScreen.COUNT_MEMORY.put(k.substring(6), Integer.parseInt(v));
                }
            }
            String sch = pr.getProperty("schem");
            SchematicScreen.setSelected(sch == null || sch.isBlank() ? null : sch);
            Marks.base = parse(pr.getProperty("base"));
            Marks.portal = parse(pr.getProperty("portal"));
            ServerCmds.homeSet = "true".equals(pr.getProperty("homeSet"));
            ServerCmds.useRtp = !"false".equals(pr.getProperty("useRtp"));
            if (pr.getProperty("autoTotem") != null) Safety.autoTotem = "true".equals(pr.getProperty("autoTotem"));
            if (pr.getProperty("autoRepair") != null) AutoRepair.enabled = "true".equals(pr.getProperty("autoRepair"));
            if (pr.getProperty("defense") != null) Defense.enabled = "true".equals(pr.getProperty("defense"));
            if (pr.getProperty("autoBreak") != null) AutoBreak.enabled = "true".equals(pr.getProperty("autoBreak"));
            if (pr.getProperty("guard") != null) SchematicTask.guardAfter = "true".equals(pr.getProperty("guard"));
            if (pr.getProperty("gatherMats") != null) SchematicScreen.gatherMats = "true".equals(pr.getProperty("gatherMats"));
            if (pr.getProperty("gatherTools") != null) SchematicScreen.gatherTools = "true".equals(pr.getProperty("gatherTools"));
            Master.enabled = !"false".equals(pr.getProperty("master"));
            String r = pr.getProperty("baseRadius");
            if (r != null) Marks.baseRadius = Integer.parseInt(r.trim());
        } catch (Exception ignored) {
            // kaputte Datei: einfach ignorieren
        }
    }

    public static void save() {
        Properties pr = new Properties();
        for (Map.Entry<String, Set<String>> e : PickScreen.MEMORY.entrySet()) {
            List<String> ids = new ArrayList<>(e.getValue());
            pr.setProperty("pick." + e.getKey(), String.join(";", ids));
        }
        for (Map.Entry<String, Integer> e : PickScreen.COUNT_MEMORY.entrySet()) {
            pr.setProperty("count." + e.getKey(), String.valueOf(e.getValue()));
        }
        String sel = SchematicScreen.selectedName();
        pr.setProperty("schem", sel == null ? "" : sel);
        pr.setProperty("base", pos(Marks.base));
        pr.setProperty("portal", pos(Marks.portal));
        pr.setProperty("baseRadius", String.valueOf(Marks.baseRadius));
        pr.setProperty("autoTotem", String.valueOf(Safety.autoTotem));
        pr.setProperty("autoRepair", String.valueOf(AutoRepair.enabled));
        pr.setProperty("defense", String.valueOf(Defense.enabled));
        pr.setProperty("autoBreak", String.valueOf(AutoBreak.enabled));
        pr.setProperty("guard", String.valueOf(SchematicTask.guardAfter));
        pr.setProperty("gatherMats", String.valueOf(SchematicScreen.gatherMats));
        pr.setProperty("gatherTools", String.valueOf(SchematicScreen.gatherTools));
        pr.setProperty("master", String.valueOf(Master.enabled));
        pr.setProperty("homeSet", String.valueOf(ServerCmds.homeSet));
        pr.setProperty("useRtp", String.valueOf(ServerCmds.useRtp));
        try {
            Path f = file();
            Files.createDirectories(f.getParent());
            try (OutputStream out = Files.newOutputStream(f)) {
                pr.store(out, "AutoBot: gemerkte Auswahl");
            }
        } catch (Exception ignored) {
            // Speichern ist nur Komfort
        }
    }
}
