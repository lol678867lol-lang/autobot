package de.autobot;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Quellen: eigene JSON-Indexe + GitHub-Suche. */
final class DlSources {
    private DlSources() {}

    /** page beginnt bei 1. Eigene Index-Eintraege kommen nur auf Seite 1. */
    static List<DlEntry> suggestions(int page) throws Exception {
        return search("", page);
    }

    static List<DlEntry> search(String q, int page) throws Exception {
        String low = q.toLowerCase(Locale.ROOT).trim();
        List<DlEntry> out = new ArrayList<>();
        if (page == 1) {
            for (DlEntry e : FEATURED) {
                if (low.isEmpty() || e.name.toLowerCase(Locale.ROOT).contains(low) || e.keywords.contains(low)) out.add(e);
            }
            for (DlEntry e : indexEntries()) {
                if (low.isEmpty() || e.name.toLowerCase(Locale.ROOT).contains(low) || e.keywords.contains(low)) out.add(e);
            }
        }
        if (DlConfig.get().githubSearch) {
            Exception err = null;
            // Mit Token: direkt einzelne Dateien finden (GitHub-Code-Suche)
            String token = DlConfig.get().githubToken;
            if (token != null && !token.isBlank()) {
                try { out.addAll(codeFiles(q, page)); } catch (Exception e) { err = e; }
            }
            try {
                out.addAll(githubRepos(q, page));
            } catch (Exception e) {
                if (out.isEmpty()) throw e;
            }
        }
        // Doppelte (z.B. empfohlenes Repo + Suchtreffer) entfernen, Reihenfolge behalten
        Set<String> seen = new HashSet<>();
        List<DlEntry> unique = new ArrayList<>();
        for (DlEntry e : out) {
            if (seen.add(e.name + "|" + e.downloadUrl)) unique.add(e);
        }
        return unique;
    }

    /** Empfohlene Repos (geprueft: enthalten wirklich DlSchematic-Dateien). */
    private static DlEntry featured(String full, String branch, String desc) {
        String user = full.substring(0, full.indexOf('/'));
        return new DlEntry(DlEntry.Kind.REPO, full, "Empfohlen - " + desc,
                "https://github.com/" + user + ".png?size=64", null, full, branch, desc);
    }

    private static final List<DlEntry> FEATURED = List.of(
            featured("IfNullThenVoid/minecraft-litematica-schematics", "main", "ca. 80 Litematica-Schematics (Geb\u00e4ude, Farmen)"),
            featured("Greaby/minecraft-circles-schematics", "main", "64 Kreis-Schematics von 1x1 bis 64x64"),
            featured("sargon2/minecraft_schematics", "master", "ca. 38 Farmen und Technik (XP, Kaktus, Gold ...)"),
            featured("mmkk20158/MinecraftSchematics", "main", "Smelter, Villager-Hallen und mehr"),
            featured("papubhaipapu285-ops/minecraft-schematics", "main", "Java-Schematics, u.a. mittelalterliche Burg"),
            featured("silvicky/litematics", "master", "ca. 170 Schematics (Redstone, Server-Builds)"),
            featured("dg01d/Litematics", "main", "ca. 20 Farmen und Dupers (Witch Farm, Sand Duper ...)"),
            featured("MasterToster/RandomLitematicaSchematics", "main", "Handelshallen und Farmen"),
            featured("Mindstormman06/litematics", "main", "Gro\u00dfes Archiv: Builds, Farmen, Noteblock-Songs (300+ Dateien)"),
            featured("unibonicolovenieri/Litematics", "main", "14 Builds, u.a. Burgen und H\u00e4user")
    );

    /** Einzelne Dateien ueber die Code-Suche (braucht Token). */
    private static List<DlEntry> codeFiles(String q, int page) throws Exception {
        List<DlEntry> out = new ArrayList<>();
        String term = q.isBlank() ? "minecraft" : q;
        for (String ext : new String[]{"litematic", "schem"}) {
            try {
                String url = "https://api.github.com/search/code?q="
                        + URLEncoder.encode(term + " extension:" + ext, StandardCharsets.UTF_8)
                        + "&per_page=100&page=" + page;
                JsonObject root = JsonParser.parseString(DlNet.getString(url)).getAsJsonObject();
                for (JsonElement el : root.getAsJsonArray("items")) {
                    JsonObject o = el.getAsJsonObject();
                    String path = str(o, "path");
                    if (path == null || !o.has("repository")) continue;
                    JsonObject repo = o.getAsJsonObject("repository");
                    String full = str(repo, "full_name");
                    if (full == null) continue;
                    String avatar = null;
                    if (repo.has("owner") && repo.get("owner").isJsonObject()) {
                        avatar = str(repo.getAsJsonObject("owner"), "avatar_url");
                        if (avatar != null) avatar += (avatar.contains("?") ? "&" : "?") + "s=64";
                    }
                    String raw = new URI("https", "raw.githubusercontent.com",
                            "/" + full + "/HEAD/" + path, null).toASCIIString();
                    String file = path.substring(path.lastIndexOf('/') + 1);
                    out.add(new DlEntry(DlEntry.Kind.FILE, file, full + " - " + path, avatar, raw, null, null, full + " " + path));
                }
            } catch (Exception ignored) {
                // Code-Suche optional
            }
        }
        return out;
    }

    // ---------- eigene Index-Dateien ----------

    private static List<DlEntry> indexEntries() {
        List<DlEntry> out = new ArrayList<>();
        for (String url : DlConfig.get().indexUrls) {
            try {
                JsonElement root = JsonParser.parseString(DlNet.getString(url));
                JsonArray arr = root.isJsonArray() ? root.getAsJsonArray()
                        : root.getAsJsonObject().getAsJsonArray("schematics");
                for (JsonElement el : arr) {
                    JsonObject o = el.getAsJsonObject();
                    String name = str(o, "name");
                    String dl = str(o, "url");
                    if (name == null || dl == null) continue;
                    String author = str(o, "author");
                    String desc = str(o, "description");
                    StringBuilder kw = new StringBuilder();
                    if (desc != null) kw.append(desc).append(' ');
                    if (author != null) kw.append(author).append(' ');
                    if (o.has("tags") && o.get("tags").isJsonArray()) {
                        for (JsonElement t : o.getAsJsonArray("tags")) kw.append(t.getAsString()).append(' ');
                    }
                    String shown = (author != null ? author + " - " : "") + (desc == null ? "" : desc);
                    out.add(new DlEntry(DlEntry.Kind.FILE, name, shown, str(o, "icon"), dl, null, null, kw.toString()));
                }
            } catch (Exception ignored) {
                // kaputte Index-URL ueberspringen
            }
        }
        return out;
    }

    // ---------- GitHub ----------

    private static List<DlEntry> githubRepos(String q, int page) throws Exception {
        List<String> queries = new ArrayList<>();
        if (q.isBlank()) {
            queries.add("litematic in:name,description,topics");
            queries.add("minecraft schematics in:name,description,topics");
            queries.add("schem minecraft in:name,description,topics");
            queries.add("minecraft builds in:name,description,topics");
            queries.add("topic:litematica");
            queries.add("topic:minecraft-schematics");
        } else {
            queries.add(q + " litematic in:name,description,topics");
            queries.add(q + " schematic in:name,description,topics");
            queries.add(q + " schem minecraft in:name,description,topics");
            queries.add(q + " minecraft build in:name,description,topics");
            queries.add(q + " topic:litematica");
            queries.add(q + " topic:minecraft-schematics");
        }
        Map<String, DlEntry> byName = new LinkedHashMap<>();
        Exception first = null;
        for (String query : queries) {
            try {
                String url = "https://api.github.com/search/repositories?q="
                        + URLEncoder.encode(query, StandardCharsets.UTF_8)
                        + "&sort=stars&order=desc&per_page=100&page=" + page;
                JsonObject root = JsonParser.parseString(DlNet.getString(url)).getAsJsonObject();
                for (JsonElement el : root.getAsJsonArray("items")) {
                    JsonObject o = el.getAsJsonObject();
                    String full = str(o, "full_name");
                    if (full == null || byName.containsKey(full)) continue;
                    if (DlConfig.get().hideToolRepos && str(o, "language") != null) continue;
                    String desc = str(o, "description");
                    int stars = o.has("stargazers_count") ? o.get("stargazers_count").getAsInt() : 0;
                    String avatar = null;
                    if (o.has("owner") && o.get("owner").isJsonObject()) {
                        avatar = str(o.getAsJsonObject("owner"), "avatar_url");
                        if (avatar != null) avatar += (avatar.contains("?") ? "&" : "?") + "s=64";
                    }
                    String branch = str(o, "default_branch");
                    byName.put(full, new DlEntry(DlEntry.Kind.REPO, full,
                            "\u2605 " + stars + (desc == null ? "" : " - " + desc),
                            avatar, null, full, branch == null ? "main" : branch, desc));
                }
            } catch (Exception e) {
                if (first == null) first = e;
            }
        }
        if (byName.isEmpty() && first != null) throw first;
        return new ArrayList<>(byName.values());
    }

    /** Alle DlSchematic-Dateien eines Repos (per Git-Tree-API). */
    static List<DlEntry> repoFiles(DlEntry repo) throws Exception {
        String url = "https://api.github.com/repos/" + repo.repo + "/git/trees/"
                + URLEncoder.encode(repo.branch, StandardCharsets.UTF_8) + "?recursive=1";
        JsonObject root = JsonParser.parseString(DlNet.getString(url)).getAsJsonObject();
        List<DlEntry> out = new ArrayList<>();
        for (JsonElement el : root.getAsJsonArray("tree")) {
            JsonObject o = el.getAsJsonObject();
            if (!"blob".equals(str(o, "type"))) continue;
            String path = str(o, "path");
            if (path == null || !DlEntry.hasKnownExt(path)) continue;
            long size = o.has("size") ? o.get("size").getAsLong() : 0;
            if (size > DlNet.MAX_FILE) continue;
            String raw = new URI("https", "raw.githubusercontent.com",
                    "/" + repo.repo + "/" + repo.branch + "/" + path, null).toASCIIString();
            String file = path.substring(path.lastIndexOf('/') + 1);
            out.add(new DlEntry(DlEntry.Kind.FILE, file, path + " (" + Math.max(1, size / 1024) + " KB)",
                    repo.iconUrl, raw, null, null, path));
            if (out.size() >= 300) break;
        }
        return out;
    }

    private static String str(JsonObject o, String key) {
        if (o == null || !o.has(key) || o.get(key).isJsonNull()) return null;
        String s = o.get(key).getAsString();
        return s.isBlank() ? null : s;
    }
}
