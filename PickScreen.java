package de.autobot.ui;

import de.autobot.Bot;
import de.autobot.Task;
import de.autobot.TaskRunner;
import java.util.*;
import java.util.function.Function;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Allgemeiner Auswahl-Bildschirm: Liste (optional mit Suche), Anzahl, Start / Warteschlange. */
public class PickScreen extends Screen {
    public record Option(String id, String label) {}

    public record Result(List<String> ids, int count) {}

    private static final int[] COUNTS = {0, 1, 4, 8, 16, 32, 64, 128, 256, 512};

    private final Screen parent;
    private final List<Option> all;
    private final boolean multi, searchable, showCount;
    private final Function<Result, Task> factory;
    // Auswahl und Anzahl bleiben pro Menue erhalten - auch nach Stopp, Start oder erneutem Oeffnen
    static final Map<String, Set<String>> MEMORY = new HashMap<>();
    static final Map<String, Integer> COUNT_MEMORY = new HashMap<>();
    private final String memKey;
    private final Set<String> selected;
    private final Map<Button, Option> listButtons = new LinkedHashMap<>();
    private int countIdx = 6;
    private int page;
    private String filter = "";
    private int listTop, perPage, pages = 1;
    private Button countButton;

    public PickScreen(Screen parent, String title, List<Option> options, boolean multi,
                      boolean searchable, boolean showCount, int defaultCount, Function<Result, Task> factory) {
        super(Component.literal(title));
        this.memKey = title;
        this.selected = MEMORY.computeIfAbsent(title, k -> new LinkedHashSet<>());
        this.parent = parent;
        this.all = options;
        this.multi = multi;
        this.searchable = searchable;
        this.showCount = showCount;
        this.factory = factory;
        for (int i = 0; i < COUNTS.length; i++) if (COUNTS[i] == defaultCount) countIdx = i;
        Integer savedCount = COUNT_MEMORY.get(title);
        if (savedCount != null) countIdx = savedCount;
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    protected void init() {
        int cx = this.width / 2;
        listTop = 32;
        if (searchable) {
            EditBox box = new EditBox(this.font, cx - 100, 28, 200, 18, Component.literal("Suche"));
            box.setHint(Component.literal("Suchen..."));
            box.setResponder(s -> {
                filter = s.toLowerCase(Locale.ROOT);
                page = 0;
                refreshList();
            });
            this.addRenderableWidget(box);
            listTop = 52;
        }
        perPage = Math.max(3, (this.height - listTop - 62) / 22);

        int y1 = this.height - 54;
        this.addRenderableWidget(Button.builder(Component.literal("<"), b -> {
            if (page > 0) { page--; refreshList(); }
        }).bounds(cx - 100, y1, 40, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal(">"), b -> {
            if (page < pages - 1) { page++; refreshList(); }
        }).bounds(cx + 60, y1, 40, 20).build());

        int y2 = this.height - 28;
        int x = cx - 146;
        if (showCount) {
            countButton = Button.builder(Component.literal(countText()), b -> {
                countIdx = (countIdx + 1) % COUNTS.length;
                COUNT_MEMORY.put(memKey, countIdx);
                Persist.save();
                b.setMessage(Component.literal(countText()));
            }).bounds(x, y2, 80, 20).build();
            this.addRenderableWidget(countButton);
        }
        this.addRenderableWidget(Button.builder(Component.literal("Start"), b -> go(false)).bounds(x + 84, y2, 70, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("+ Queue"), b -> go(true)).bounds(x + 158, y2, 70, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Zurück"), b -> onClose()).bounds(x + 232, y2, 60, 20).build());

        refreshList();
    }

    private String countText() {
        return "Anzahl: " + (COUNTS[countIdx] == 0 ? "∞" : COUNTS[countIdx]);
    }

    private List<Option> filtered() {
        if (filter.isEmpty()) return all;
        List<Option> out = new ArrayList<>();
        for (Option o : all) if (o.label().toLowerCase(Locale.ROOT).contains(filter)) out.add(o);
        return out;
    }

    private void refreshList() {
        for (Button b : listButtons.keySet()) this.removeWidget(b);
        listButtons.clear();
        List<Option> list = filtered();
        pages = Math.max(1, (list.size() + perPage - 1) / perPage);
        if (page >= pages) page = pages - 1;
        int from = page * perPage;
        int to = Math.min(list.size(), from + perPage);
        int w = 240;
        for (int i = from; i < to; i++) {
            Option o = list.get(i);
            int y = listTop + (i - from) * 22;
            Button b = Button.builder(Component.literal(label(o)), btn -> {
                // Anklicken waehlt, nochmal anklicken hebt die Auswahl wieder auf
                if (selected.contains(o.id())) {
                    selected.remove(o.id());
                } else {
                    if (!multi) selected.clear();
                    selected.add(o.id());
                }
                Persist.save();
                updateLabels();
            }).bounds(this.width / 2 - w / 2, y, w, 20).build();
            listButtons.put(b, o);
            this.addRenderableWidget(b);
        }
    }

    private String label(Option o) {
        return (selected.contains(o.id()) ? "§a[x] " : "§7[ ] §f") + o.label();
    }

    private void updateLabels() {
        listButtons.forEach((b, o) -> b.setMessage(Component.literal(label(o))));
    }

    private void go(boolean queue) {
        if (selected.isEmpty()) {
            Bot.msg("Nichts ausgewählt.");
            return;
        }
        Task t = factory.apply(new Result(new ArrayList<>(selected), COUNTS[countIdx]));
        if (queue) TaskRunner.enqueue(t); else TaskRunner.run(t);
        this.minecraft.setScreen(null);
    }

    @Override public void onClose() { this.minecraft.setScreen(parent); }

    @Override
    public void render(GuiGraphics g, int mx, int my, float dt) {
        super.render(g, mx, my, dt);
        g.drawCenteredString(this.font, this.title, this.width / 2, 12, 0xFFFFFFFF);
        g.drawCenteredString(this.font, "Seite " + (page + 1) + "/" + pages + "  |  gewählt: " + selected.size(),
                this.width / 2, this.height - 48, 0xFFAAAAAA);
    }
}
