package de.autobot.ui;

import de.autobot.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

public class SchematicScreen extends Screen {
    private static final int[] STEPS = {1, 5, 20};

    private final Screen parent;
    private final List<String> files = new ArrayList<>();
    private final Map<Button, String> fileButtons = new LinkedHashMap<>();
    private String selected;
    private int page, pages = 1, perPage, stepIdx;
    private Button stepButton, originButton;
    private static boolean autoOrigin = true;

    public SchematicScreen(Screen parent) {
        super(Component.literal("Schematic bauen"));
        this.parent = parent;
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    protected void init() {
        loadFiles();
        if (Marks.origin == null && this.minecraft.player != null) Marks.origin = this.minecraft.player.blockPosition();
        int cx = this.width / 2;

        // Ursprung verschieben
        int y = this.height - 104;
        String[] labels = {"X-", "X+", "Y-", "Y+", "Z-", "Z+"};
        for (int i = 0; i < 6; i++) {
            final int axis = i / 2;
            final int dir = i % 2 == 0 ? -1 : 1;
            this.addRenderableWidget(Button.builder(Component.literal(labels[i]), b -> shift(axis, dir))
                    .bounds(cx - 138 + i * 46, y, 42, 20).build());
        }
        originButton = Button.builder(Component.literal(originText()), b -> {
            autoOrigin = !autoOrigin;
            if (!autoOrigin) Marks.origin = this.minecraft.player.blockPosition();
            b.setMessage(Component.literal(originText()));
        }).bounds(cx - 138, y + 24, 180, 20).build();
        this.addRenderableWidget(originButton);
        stepButton = Button.builder(Component.literal("Schritt: " + STEPS[stepIdx]), b -> {
            stepIdx = (stepIdx + 1) % STEPS.length;
            b.setMessage(Component.literal("Schritt: " + STEPS[stepIdx]));
        }).bounds(cx + 46, y + 24, 92, 20).build();
        this.addRenderableWidget(stepButton);

        int y2 = this.height - 28;
        this.addRenderableWidget(Button.builder(Component.literal("Start"), b -> go(false)).bounds(cx - 105, y2, 70, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("+ Queue"), b -> go(true)).bounds(cx - 31, y2, 70, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Zurück"), b -> onClose()).bounds(cx + 43, y2, 62, 20).build());

        perPage = Math.max(2, (this.height - 32 - 130) / 22);
        this.addRenderableWidget(Button.builder(Component.literal("<"), b -> { if (page > 0) { page--; refreshList(); } })
                .bounds(cx - 138, 32 + perPage * 22 + 2, 40, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal(">"), b -> { if (page < pages - 1) { page++; refreshList(); } })
                .bounds(cx + 98, 32 + perPage * 22 + 2, 40, 18).build());
        refreshList();
    }

    private void loadFiles() {
        files.clear();
        Path dir = FabricLoader.getInstance().getGameDir().resolve("schematics");
        try {
            Files.createDirectories(dir);
            try (var s = Files.list(dir)) {
                s.map(p -> p.getFileName().toString())
                        .filter(n -> {
                            String l = n.toLowerCase(Locale.ROOT);
                            return l.endsWith(".litematic") || l.endsWith(".schem") || l.endsWith(".schematic") || l.endsWith(".nbt");
                        })
                        .sorted().forEach(files::add);
            }
        } catch (IOException e) {
            Bot.msg("Konnte den Ordner 'schematics' nicht lesen.");
        }
    }

    private void refreshList() {
        for (Button b : fileButtons.keySet()) this.removeWidget(b);
        fileButtons.clear();
        pages = Math.max(1, (files.size() + perPage - 1) / perPage);
        if (page >= pages) page = pages - 1;
        int from = page * perPage;
        int to = Math.min(files.size(), from + perPage);
        for (int i = from; i < to; i++) {
            String name = files.get(i);
            Button b = Button.builder(Component.literal(label(name)), btn -> {
                selected = name;
                fileButtons.forEach((bb, n) -> bb.setMessage(Component.literal(label(n))));
            }).bounds(this.width / 2 - 130, 32 + (i - from) * 22, 260, 20).build();
            fileButtons.put(b, name);
            this.addRenderableWidget(b);
        }
    }

    private String label(String name) {
        return (name.equals(selected) ? "§a[x] " : "§7[ ] §f") + name;
    }

    private static String originText() {
        return autoOrigin ? "Ursprung: §aAUTO (meine Position)" : "Ursprung: manuell";
    }

    private void shift(int axis, int dir) {
        if (autoOrigin) {
            autoOrigin = false;
            if (originButton != null) originButton.setMessage(Component.literal(originText()));
        }
        BlockPos o = Marks.origin;
        int d = dir * STEPS[stepIdx];
        Marks.origin = switch (axis) {
            case 0 -> o.offset(d, 0, 0);
            case 1 -> o.offset(0, d, 0);
            default -> o.offset(0, 0, d);
        };
    }

    private void go(boolean queue) {
        if (selected == null) {
            Bot.msg("Erst eine Schematic wählen (Dateien in .minecraft/schematics).");
            return;
        }
        // Datei direkt an Baritone geben - Leerzeichen und Sonderzeichen im Namen sind dadurch kein Problem
        final String file = selected;
        final java.io.File f = FabricLoader.getInstance().getGameDir().resolve("schematics").resolve(file).toFile();
        final BlockPos o = autoOrigin ? this.minecraft.player.blockPosition() : Marks.origin;
        Task t = CommandTask.of("Bauen: " + file, true, true, () -> {
            if (!Bot.baritone().getBuilderProcess().build(file, f, o)) {
                Bot.msg("§cSchematic konnte nicht geladen werden: " + file);
            }
        });
        if (queue) TaskRunner.enqueue(t); else TaskRunner.run(t);
        this.minecraft.setScreen(null);
    }

    @Override public void onClose() { this.minecraft.setScreen(parent); }

    @Override
    public void render(GuiGraphics g, int mx, int my, float dt) {
        super.render(g, mx, my, dt);
        int cx = this.width / 2;
        g.drawCenteredString(this.font, this.title, cx, 12, 0xFFFFFFFF);
        if (files.isEmpty()) {
            g.drawCenteredString(this.font, "Keine Dateien in .minecraft/schematics (.litematic/.schem/.nbt)", cx, 50, 0xFFFF5555);
        }
        g.drawCenteredString(this.font, autoOrigin
                ? "Ursprung: automatisch deine Position beim Start - nur Schematic wählen und Start drücken"
                : "Ursprung: " + Marks.fmt(Marks.origin) + "   (Stick in die Hand + Taste G = auf Block setzen)",
                cx, this.height - 118, 0xFFAAAAAA);
        g.drawCenteredString(this.font, "Seite " + (page + 1) + "/" + pages, cx, 32 + perPage * 22 + 6, 0xFFAAAAAA);
    }
}
