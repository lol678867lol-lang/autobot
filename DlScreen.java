package de.autobot;

import de.autobot.ui.MainScreen;
import de.autobot.ui.Persist;
import de.autobot.ui.SchematicScreen;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Schematic-Browser im AutoBot: suchen, Vorschau in 3D (drehbar), herunterladen und direkt vom Bot bauen lassen.
 * Quellen: GitHub-Sammlungen + eigene Listen (config/schematicdl.json), dazu "Meine Dateien" aus .minecraft/schematics.
 */
public class DlScreen extends Screen {
    private static final ExecutorService POOL = Executors.newFixedThreadPool(4, r -> {
        Thread t = new Thread(r, "AutoBot-Schematics");
        t.setDaemon(true);
        return t;
    });

    private final Screen parent;

    // Zustand (bleibt beim Groessenaendern des Fensters erhalten)
    private volatile List<DlEntry> entries = List.of();
    private final ArrayDeque<List<DlEntry>> backStack = new ArrayDeque<>();
    private volatile boolean dirty = true;
    private volatile String status = "";
    private int selected = -1, listPage;
    private String lastQuery = "";
    private String curQuery = "";
    private int apiPage = 1;
    private volatile boolean loadingMore, bulkRunning, started;
    private boolean localMode;

    private volatile DlSchematic schem;
    private volatile DlEntry previewEntry;
    private volatile byte[] previewBytes;
    private volatile String previewMsg = "Schematic anklicken = 3D-Vorschau";
    private volatile int[] runs = new int[0]; // y, x0, x1, farbe
    private volatile int runCount;
    private volatile float yaw = 0.6f;
    private volatile boolean rendering, renderPending;
    private boolean autoSpin = true;
    private long lastSpin;

    private int listX, listY, listW, perPage, prevX, prevY, prevSize, panelX, panelW;
    private EditBox search;
    private final List<Button> rowButtons = new ArrayList<>();
    private int pages = 1;

    public DlScreen(Screen parent) {
        super(Component.literal("Schematic-Browser"));
        this.parent = parent;
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    protected void init() {
        listX = 10;
        listY = 36;
        listW = (int) ((width - 30) * 0.52);
        perPage = Math.max(3, (height - listY - 62) / 22);
        panelX = listX + listW + 10;
        panelW = width - panelX - 10;
        prevSize = Math.max(48, Math.min(panelW - 12, Math.min(150, height - 150)));
        prevX = panelX + (panelW - prevSize) / 2;
        prevY = 64;

        search = new EditBox(this.font, 10, 8, width - 235, 18, Component.literal("Suche"));
        search.setMaxLength(100);
        search.setHint(Component.literal("Schematic suchen (castle, house, farm ...)"));
        search.setValue(lastQuery);
        this.addRenderableWidget(search);
        this.addRenderableWidget(Button.builder(Component.literal("Suchen"), b -> doSearch()).bounds(width - 220, 7, 60, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Vorschläge"), b -> {
            search.setValue("");
            lastQuery = "";
            loadSuggestions();
        }).bounds(width - 156, 7, 76, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Meine Dateien"), b -> loadLocal()).bounds(width - 76, 7, 66, 20).build());

        int y = height - 52;
        this.addRenderableWidget(Button.builder(Component.literal("<"), b -> { if (listPage > 0) { listPage--; dirty = true; } }).bounds(10, y, 24, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal(">"), b -> { if (listPage < pages - 1) { listPage++; dirty = true; } }).bounds(38, y, 24, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Zurück"), b -> goBack()).bounds(66, y, 50, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Mehr laden"), b -> loadMore()).bounds(120, y, 70, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Alle laden"), b -> downloadAll()).bounds(194, y, 66, 20).build());

        int bw = (panelW - 18) / 2;
        this.addRenderableWidget(Button.builder(Component.literal("Download"), b -> download(false)).bounds(panelX + 6, height - 52, bw, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("§aMit AutoBot bauen"), b -> download(true)).bounds(panelX + 12 + bw, height - 52, bw, 20).build());
        int b4 = (panelW - 24) / 3;
        this.addRenderableWidget(Button.builder(Component.literal("<"), b -> rotate(-0.4f)).bounds(panelX + 6, height - 28, b4, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal(">"), b -> rotate(0.4f)).bounds(panelX + 12 + b4, height - 28, b4, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Schließen"), b -> onClose()).bounds(panelX + 18 + 2 * b4, height - 28, b4, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Drehen: AN/AUS"), b -> autoSpin = !autoSpin).bounds(10, height - 28, 110, 20).build());

        if (!started) {
            started = true;
            loadSuggestions();
        }
        dirty = true;
        if (schem != null) renderPreview();
    }

    // ------------------------------------------------------------ Listen

    private void setEntries(List<DlEntry> list, boolean resetStack) {
        Minecraft.getInstance().execute(() -> {
            if (resetStack) backStack.clear();
            entries = list;
            selected = -1;
            listPage = 0;
            dirty = true;
            status = list.size() + " Ergebnisse";
        });
    }

    private void loadSuggestions() {
        status = "Lade Vorschläge ...";
        localMode = false;
        apiPage = 1;
        curQuery = "";
        POOL.submit(() -> {
            try {
                setEntries(DlSources.suggestions(1), true);
            } catch (Exception e) {
                status = "Fehler: " + e.getMessage();
            }
        });
    }

    private void doSearch() {
        String q = search.getValue().trim();
        lastQuery = q;
        if (q.isEmpty()) {
            loadSuggestions();
            return;
        }
        status = "Suche nach \"" + q + "\" ...";
        localMode = false;
        apiPage = 1;
        curQuery = q;
        POOL.submit(() -> {
            try {
                setEntries(DlSources.search(q, 1), true);
            } catch (Exception e) {
                status = "Fehler: " + e.getMessage();
            }
        });
    }

    private void loadLocal() {
        localMode = true;
        status = "Lese Ordner schematics ...";
        POOL.submit(() -> {
            List<DlEntry> out = new ArrayList<>();
            try (Stream<Path> s = Files.walk(DlSaver.dir(), 4)) {
                s.filter(Files::isRegularFile).filter(p -> DlEntry.hasKnownExt(p.getFileName().toString())).sorted().forEach(p -> {
                    String rel = DlSaver.dir().relativize(p).toString().replace('\\', '/');
                    long kb = 1;
                    try { kb = Math.max(1, Files.size(p) / 1024); } catch (Exception ignored) { }
                    out.add(new DlEntry(DlEntry.Kind.FILE, rel, kb + " KB (lokal)", null, p.toUri().toString(), null, null, rel));
                });
            } catch (Exception e) {
                status = "Fehler: " + e.getMessage();
            }
            setEntries(out, true);
            if (out.isEmpty()) status = "Keine Schematics in .minecraft/schematics";
        });
    }

    private void loadMore() {
        if (loadingMore || !backStack.isEmpty() || localMode) return;
        loadingMore = true;
        final int next = apiPage + 1;
        final String q = curQuery;
        status = "Lade Seite " + next + " ...";
        POOL.submit(() -> {
            try {
                List<DlEntry> more = q.isEmpty() ? DlSources.suggestions(next) : DlSources.search(q, next);
                Minecraft.getInstance().execute(() -> {
                    Set<String> seen = new HashSet<>();
                    List<DlEntry> merged = new ArrayList<>();
                    for (DlEntry e : entries) if (seen.add(e.name + "|" + e.downloadUrl)) merged.add(e);
                    int before = merged.size();
                    for (DlEntry e : more) if (seen.add(e.name + "|" + e.downloadUrl)) merged.add(e);
                    entries = merged;
                    apiPage = next;
                    dirty = true;
                    status = merged.size() + " Ergebnisse (+" + (merged.size() - before) + ")";
                });
            } catch (Exception ex) {
                status = "Fehler: " + ex.getMessage();
            } finally {
                loadingMore = false;
            }
        });
    }

    private void goBack() {
        if (backStack.isEmpty()) return;
        entries = backStack.pop();
        selected = -1;
        listPage = 0;
        dirty = true;
        status = entries.size() + " Ergebnisse";
    }

    private void refreshList() {
        for (Button b : rowButtons) this.removeWidget(b);
        rowButtons.clear();
        List<DlEntry> list = entries;
        pages = Math.max(1, (list.size() + perPage - 1) / perPage);
        if (listPage >= pages) listPage = pages - 1;
        int from = listPage * perPage;
        int to = Math.min(list.size(), from + perPage);
        for (int i = from; i < to; i++) {
            final int idx = i;
            DlEntry e = list.get(i);
            String icon = e.kind == DlEntry.Kind.REPO ? "§e[Sammlung] §f" : (i == selected ? "§a> §f" : "§f");
            String label = icon + e.name;
            Button b = Button.builder(Component.literal(clip(label, listW - 10)), btn -> activate(idx))
                    .bounds(listX, listY + (i - from) * 22, listW, 20).build();
            rowButtons.add(b);
            this.addRenderableWidget(b);
        }
    }

    private String clip(String s, int px) {
        if (this.font.width(s) <= px) return s;
        while (s.length() > 4 && this.font.width(s + "...") > px) s = s.substring(0, s.length() - 1);
        return s + "...";
    }

    private void activate(int i) {
        List<DlEntry> list = entries;
        if (i < 0 || i >= list.size()) return;
        DlEntry e = list.get(i);
        if (e.kind == DlEntry.Kind.REPO) {
            status = "Lade Dateien von " + e.name + " ...";
            POOL.submit(() -> {
                try {
                    List<DlEntry> files = DlSources.repoFiles(e);
                    Minecraft.getInstance().execute(() -> {
                        backStack.push(list);
                        entries = files;
                        selected = -1;
                        listPage = 0;
                        dirty = true;
                        status = files.isEmpty() ? "Keine Schematic-Dateien in diesem Repo" : files.size() + " Dateien in " + e.name;
                    });
                } catch (Exception ex) {
                    status = "Fehler: " + ex.getMessage();
                }
            });
        } else {
            selected = i;
            dirty = true;
            loadPreview(e);
        }
    }

    // ------------------------------------------------------------ Vorschau

    private static byte[] fetch(DlEntry e) throws Exception {
        if (e.downloadUrl != null && e.downloadUrl.startsWith("file:")) {
            return Files.readAllBytes(Path.of(java.net.URI.create(e.downloadUrl)));
        }
        return DlNet.get(e.downloadUrl, DlNet.MAX_FILE);
    }

    private void loadPreview(DlEntry e) {
        status = "Lade Vorschau ...";
        previewMsg = "Lade ...";
        schem = null;
        runCount = 0;
        POOL.submit(() -> {
            try {
                byte[] bytes = fetch(e);
                String low = e.fileName().toLowerCase(Locale.ROOT);
                previewEntry = e;
                previewBytes = bytes;
                if (!low.endsWith(".litematic") && !low.endsWith(".schem")) {
                    previewMsg = "Keine Vorschau für dieses Format (Download geht trotzdem)";
                    status = "Bereit";
                    return;
                }
                DlSchematic s = DlSchematic.parse(bytes);
                previewMsg = s.sx + " x " + s.sy + " x " + s.sz + " - " + s.blockCount + " Blöcke";
                schem = s;
                status = "Vorschau geladen";
                renderPreview();
            } catch (Throwable ex) {
                previewMsg = "Vorschau nicht möglich";
                status = "Fehler: " + ex.getMessage();
            }
        });
    }

    private void rotate(float d) {
        yaw += d;
        renderPreview();
    }

    private void renderPreview() {
        final DlSchematic s = schem;
        if (s == null) return;
        if (rendering) {
            renderPending = true;
            return;
        }
        rendering = true;
        final int size = prevSize;
        POOL.submit(() -> {
            try {
                do {
                    renderPending = false;
                    int[] px = DlRenderer.render(s, yaw, size);
                    pack(px, size);
                } while (renderPending);
            } catch (Throwable t) {
                status = "Render-Fehler: " + t.getMessage();
            } finally {
                rendering = false;
            }
        });
    }

    /** Pixel zu waagerechten Streifen gleicher Farbe zusammenfassen (viel weniger Zeichenaufrufe). */
    private void pack(int[] px, int size) {
        int[] r = new int[Math.max(16, size * size / 2) * 4];
        int n = 0;
        for (int y = 0; y < size; y++) {
            int x = 0;
            while (x < size) {
                int c = px[y * size + x];
                if (c == 0) { x++; continue; }
                int x2 = x + 1;
                while (x2 < size && px[y * size + x2] == c) x2++;
                if ((n + 1) * 4 > r.length) r = Arrays.copyOf(r, r.length * 2);
                r[n * 4] = y; r[n * 4 + 1] = x; r[n * 4 + 2] = x2; r[n * 4 + 3] = c;
                n++;
                x = x2;
            }
        }
        runs = r;
        runCount = n;
    }

    // ------------------------------------------------------------ Download

    private DlEntry current() {
        List<DlEntry> list = entries;
        return (selected >= 0 && selected < list.size()) ? list.get(selected) : null;
    }

    private void download(boolean build) {
        DlEntry e = current();
        if (e == null || e.kind != DlEntry.Kind.FILE) {
            status = "Wähle zuerst eine Schematic-Datei aus (Sammlungen öffnen sich per Klick).";
            return;
        }
        final boolean local = localMode || (e.downloadUrl != null && e.downloadUrl.startsWith("file:"));
        final byte[] cached = (e == previewEntry) ? previewBytes : null;
        status = local ? "Wähle aus ..." : "Lade herunter ...";
        POOL.submit(() -> {
            try {
                String name;
                if (local) {
                    name = e.name; // liegt schon im Ordner schematics
                } else {
                    byte[] data = cached != null ? cached : fetch(e);
                    name = DlSaver.save(e.fileName(), data).getFileName().toString();
                    status = "Gespeichert: schematics/" + name;
                }
                final String fin = name;
                if (build) {
                    Minecraft.getInstance().execute(() -> {
                        SchematicScreen.setSelected(fin);
                        Persist.save();
                        Bot.msg("§aSchematic gewählt: " + fin + " - Ursprung setzen und 'Bauen' drücken.");
                        Minecraft.getInstance().setScreen(new SchematicScreen(new MainScreen()));
                    });
                } else if (local) {
                    status = "Das liegt schon in schematics/";
                }
            } catch (Exception ex) {
                status = "Fehler: " + ex.getMessage();
            }
        });
    }

    private void downloadAll() {
        if (bulkRunning || localMode) return;
        final List<DlEntry> files = new ArrayList<>();
        for (DlEntry e : entries) if (e.kind == DlEntry.Kind.FILE) files.add(e);
        if (files.isEmpty()) return;
        bulkRunning = true;
        POOL.submit(() -> {
            int ok = 0, skipped = 0, failed = 0, i = 0;
            try {
                for (DlEntry e : files) {
                    i++;
                    status = "Lade " + i + "/" + files.size() + ": " + e.fileName();
                    if (DlSaver.exists(e.fileName())) { skipped++; continue; }
                    try {
                        DlSaver.save(e.fileName(), fetch(e));
                        ok++;
                    } catch (Exception ex) {
                        failed++;
                    }
                }
            } finally {
                bulkRunning = false;
            }
            status = "Fertig: " + ok + " neu, " + skipped + " schon da, " + failed + " Fehler";
        });
    }

    // ------------------------------------------------------------ Anzeige

    @Override
    public void tick() {
        if (dirty) {
            dirty = false;
            refreshList();
        }
        if (autoSpin && schem != null && !rendering) {
            long now = System.currentTimeMillis();
            if (now - lastSpin > 120) {
                lastSpin = now;
                yaw += 0.05f;
                renderPreview();
            }
        }
    }

    @Override public void onClose() { this.minecraft.setScreen(parent); }

    @Override
    public void render(GuiGraphics g, int mx, int my, float dt) {
        super.render(g, mx, my, dt);
        // Vorschau
        g.fill(prevX - 2, prevY - 2, prevX + prevSize + 2, prevY + prevSize + 2, 0xFF202020);
        int[] r = runs;
        int n = runCount;
        for (int k = 0; k < n; k++) {
            int y = r[k * 4];
            g.fill(prevX + r[k * 4 + 1], prevY + y, prevX + r[k * 4 + 2], prevY + y + 1, r[k * 4 + 3]);
        }
        DlEntry cur = current();
        g.drawString(this.font, clip(cur == null ? "Nichts gewählt" : cur.name, panelW - 8), panelX + 4, 36, 0xFFFFFFFF);
        g.drawString(this.font, clip(cur == null ? "" : cur.description, panelW - 8), panelX + 4, 48, 0xFFAAAAAA);
        g.drawString(this.font, clip(previewMsg, panelW - 8), panelX + 4, prevY + prevSize + 6, 0xFFCCCCCC);
        g.drawString(this.font, "Seite " + (listPage + 1) + "/" + pages, 10, height - 64, 0xFFAAAAAA);
        g.drawString(this.font, clip(status, width - 20), 90, height - 64, 0xFFFFDD66);
    }
}
