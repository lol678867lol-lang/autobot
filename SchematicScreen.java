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
    private static String selected; // bleibt erhalten, bis man sie nochmal anklickt
    private int page, pages = 1, perPage, stepIdx;
    private Button stepButton, originButton;
    private static boolean autoOrigin = true;
    static boolean gatherMats = true, gatherTools = true;
    private static int litIdx;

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

        this.addRenderableWidget(Button.builder(Component.literal(matText()), b -> {
            gatherMats = !gatherMats; Persist.save();
            b.setMessage(Component.literal(matText()));
        }).bounds(cx - 138, y + 46, 136, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal(toolText()), b -> {
            gatherTools = !gatherTools; Persist.save();
            b.setMessage(Component.literal(toolText()));
        }).bounds(cx + 2, y + 46, 136, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("Basis & Material-Lager ..."), b -> this.minecraft.setScreen(new BaseScreen(this)))
                .bounds(cx - 138, y - 44, 276, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal(litText()), b -> {
            int n = Math.max(1, LitematicaLink.names().size());
            litIdx = (litIdx + 1) % n;
            b.setMessage(Component.literal(litText()));
        }).bounds(cx - 138, y - 22, 136, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("Aus Litematica bauen"), b -> goLitematica(false))
                .bounds(cx + 2, y - 22, 136, 18).build());

        int y2 = this.height - 28;
        this.addRenderableWidget(Button.builder(Component.literal("Start"), b -> go(false)).bounds(cx - 105, y2, 70, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("+ Queue"), b -> go(true)).bounds(cx - 31, y2, 70, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Zurück"), b -> onClose()).bounds(cx + 43, y2, 62, 20).build());

        perPage = Math.max(2, (this.height - 32 - 180) / 22);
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
        if (selected != null && !files.contains(selected)) selected = null; // Datei gibt es nicht mehr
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
                selected = name.equals(selected) ? null : name;
                Persist.save();
                fileButtons.forEach((bb, n) -> bb.setMessage(Component.literal(label(n))));
            }).bounds(this.width / 2 - 130, 32 + (i - from) * 22, 260, 20).build();
            fileButtons.put(b, name);
            this.addRenderableWidget(b);
        }
    }

    private String label(String name) {
        return (name.equals(selected) ? "§a[x] " : "§7[ ] §f") + name;
    }

    /** Name der gewaehlten Schematic (oder null). */
    public static String selectedName() { return selected; }

    public static void setSelected(String name) { selected = name; }

    public static java.io.File fileOf(String name) {
        return FabricLoader.getInstance().getGameDir().resolve("schematics").resolve(name).toFile();
    }

    /** Ursprung, wie ihn "Start" benutzen wuerde. */
    public static BlockPos currentOrigin(net.minecraft.client.Minecraft mc) {
        return autoOrigin || Marks.origin == null ? mc.player.blockPosition() : Marks.origin;
    }

    private static String litText() {
        var names = LitematicaLink.names();
        if (litIdx >= names.size()) litIdx = 0;
        String n = names.isEmpty() ? "" : " " + names.get(litIdx);
        if (n.length() > 14) n = n.substring(0, 13) + "…";
        return "Platzierung #" + (litIdx + 1) + n;
    }

    private static String matText() {
        return "Material selbst: " + (gatherMats ? "§aAN" : "§cAUS");
    }

    private static String toolText() {
        return "Werkzeuge zuerst: " + (gatherTools ? "§aAN" : "§cAUS");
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

    private static Runnable buildCheck() {
        return () -> {
            var b = Bot.baritone().getBuilderProcess();
            if (!b.isActive()) {
                Bot.msg("§eBaritone baut nicht. Mögliche Gründe: Datei nicht lesbar oder keine Blöcke im Inventar - "
                        + "lies die [Baritone]-Meldungen im Chat. Tipp: Schematic in Litematica laden und 'Aus Litematica bauen' nutzen.");
            } else if (b.getApproxPlaceable().isEmpty()) {
                Bot.msg("§eDu hast keine platzierbaren Blöcke im Inventar. Baritone baut nur mit Material, das du dabei hast - "
                        + "nimm die Blöcke der Schematic mit (Hotbar oder Inventar).");
            } else {
                Bot.msg("Baritone baut. Fehlt Material, meldet Baritone es im Chat und hält an.");
            }
        };
    }

    /** Baut die in Litematica geladene Schematic (Platzierung 1) - umgeht Dateiformat-Probleme komplett. */
    private void goLitematica(boolean queue) {
        var pl = LitematicaLink.placement(litIdx);
        Task t;
        if (pl != null) {
            Bot.msg("Litematica-Platzierung gefunden: " + pl.file().getName() + " bei " + Marks.fmt(pl.origin())
                    + " - mit Materialplanung (Werkzeuge/Material selbst besorgen laut Schaltern).");
            t = new SchematicTask(pl.file().getName(), pl.file(), pl.origin(), gatherMats, gatherTools);
        } else {
            Bot.msg("§eDatei/Ursprung der Platzierung nicht lesbar (oder gedreht/gespiegelt) - baue ohne Materialplanung.");
            t = new SchematicTask("Litematica-Platzierung " + (litIdx + 1), null, this.minecraft.player.blockPosition(), false, false)
                    .litematicaIndex(litIdx);
        }
        if (queue) TaskRunner.enqueue(t); else TaskRunner.run(t);
        this.minecraft.setScreen(null);
    }

    private void go(boolean queue) {
        if (selected == null) {
            Bot.msg("Erst eine Schematic wählen (Dateien in .minecraft/schematics).");
            return;
        }
        // Datei direkt an Baritone geben - Leerzeichen und Sonderzeichen im Namen sind dadurch kein Problem
        final java.io.File f = FabricLoader.getInstance().getGameDir().resolve("schematics").resolve(selected).toFile();
        final BlockPos o = autoOrigin ? this.minecraft.player.blockPosition() : Marks.origin;
        Task t = new SchematicTask(selected, f, o, gatherMats, gatherTools);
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
                : "Ursprung: " + Marks.fmt(Marks.origin) + "   (Stick in die Hand + Taste " + Keys.mark() + " = auf Block setzen)",
                cx, this.height - 162, 0xFFAAAAAA);
        g.drawCenteredString(this.font, "Seite " + (page + 1) + "/" + pages, cx, 32 + perPage * 22 + 6, 0xFFAAAAAA);
    }
}
