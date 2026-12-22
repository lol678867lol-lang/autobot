package de.autobot;

import java.net.URI;
import java.util.Locale;

/** Ein Eintrag in der Liste: entweder ein GitHub-Repo (aufklappbar) oder eine einzelne DlSchematic-Datei. */
final class DlEntry {
    enum Kind { REPO, FILE }

    final Kind kind;
    final String name;
    final String description;
    final String iconUrl;      // Logo (kann null sein)
    final String downloadUrl;  // nur bei FILE
    final String repo;         // nur bei REPO: "owner/name"
    final String branch;       // nur bei REPO
    final String keywords;     // klein geschrieben, fuer die lokale Suche

    DlEntry(Kind kind, String name, String description, String iconUrl, String downloadUrl,
          String repo, String branch, String keywords) {
        this.kind = kind;
        this.name = name == null || name.isBlank() ? "?" : name;
        this.description = description == null ? "" : description;
        this.iconUrl = iconUrl;
        this.downloadUrl = downloadUrl;
        this.repo = repo;
        this.branch = branch;
        this.keywords = (keywords == null ? "" : keywords).toLowerCase(Locale.ROOT);
    }

    /** Dateiname fuer den Download (mit Endung). */
    String fileName() {
        String n = null;
        try {
            if (downloadUrl != null) {
                String p = URI.create(downloadUrl).getPath();
                if (p != null && p.contains("/")) n = p.substring(p.lastIndexOf('/') + 1);
            }
        } catch (Exception ignored) {}
        if (n == null || !hasKnownExt(n)) n = name + ".litematic";
        return n.replaceAll("[^a-zA-Z0-9._ -]", "_");
    }

    static boolean hasKnownExt(String n) {
        String l = n.toLowerCase(Locale.ROOT);
        return l.endsWith(".litematic") || l.endsWith(".schem") || l.endsWith(".schematic") || l.endsWith(".nbt");
    }
}
