package de.autobot;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** config/schematicdl.json */
final class DlConfig {
    /** URLs zu JSON-Listen mit Schematics (Format siehe README). */
    List<String> indexUrls = new ArrayList<>();
    /** GitHub-Repo-Suche nach Schematics verwenden. */
    boolean githubSearch = true;
    /** Repos mit Programmiersprache (Tools, Mods, Viewer) in der Suche ausblenden. */
    boolean hideToolRepos = true;
    /** Optional: GitHub-Token (mehr Anfragen pro Stunde). */
    String githubToken = "";

    private static DlConfig instance;

    static synchronized DlConfig get() {
        if (instance != null) return instance;
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        Path file = FabricLoader.getInstance().getConfigDir().resolve("schematicdl.json");
        DlConfig c = null;
        try {
            if (Files.exists(file)) c = gson.fromJson(Files.readString(file), DlConfig.class);
        } catch (Exception ignored) {}
        if (c == null) {
            c = new DlConfig();
            try { Files.writeString(file, gson.toJson(c)); } catch (Exception ignored) {}
        }
        if (c.indexUrls == null) c.indexUrls = new ArrayList<>();
        if (c.githubToken == null) c.githubToken = "";
        instance = c;
        return c;
    }
}
