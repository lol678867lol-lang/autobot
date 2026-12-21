package de.autobot.ui;

import de.autobot.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class DigOutScreen extends Screen {
    private final Screen parent;

    public DigOutScreen(Screen parent) {
        super(Component.literal("Autodigout - Bereich abbauen"));
        this.parent = parent;
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    protected void init() {
        int cx = this.width / 2;
        this.addRenderableWidget(Button.builder(Component.literal("Pos1 = meine Position"), b -> {
            Marks.pos1 = this.minecraft.player.blockPosition();
        }).bounds(cx - 154, 60, 150, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Pos2 = meine Position"), b -> {
            Marks.pos2 = this.minecraft.player.blockPosition();
        }).bounds(cx + 4, 60, 150, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Markierung löschen"), b -> {
            Marks.pos1 = null;
            Marks.pos2 = null;
        }).bounds(cx - 75, 86, 150, 20).build());

        int y = this.height - 28;
        this.addRenderableWidget(Button.builder(Component.literal("Start"), b -> go(false)).bounds(cx - 105, y, 70, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("+ Queue"), b -> go(true)).bounds(cx - 31, y, 70, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Zurück"), b -> onClose()).bounds(cx + 43, y, 62, 20).build());
    }

    private void go(boolean queue) {
        if (Marks.pos1 == null || Marks.pos2 == null) {
            Bot.msg("Erst Pos1 und Pos2 setzen (Taste " + Keys.mark() + " auf Blöcke zielen).");
            return;
        }
        var a = Marks.pos1;
        var b = Marks.pos2;
        Task t = new CommandTask("Digout " + Marks.fmt(a) + " -> " + Marks.fmt(b), true,
                "sel clear",
                "sel pos1 " + a.getX() + " " + a.getY() + " " + a.getZ(),
                "sel pos2 " + b.getX() + " " + b.getY() + " " + b.getZ(),
                "sel cleararea");
        if (queue) TaskRunner.enqueue(t); else TaskRunner.run(t);
        this.minecraft.setScreen(null);
    }

    @Override public void onClose() { this.minecraft.setScreen(parent); }

    @Override
    public void render(GuiGraphics g, int mx, int my, float dt) {
        super.render(g, mx, my, dt);
        int cx = this.width / 2;
        g.drawCenteredString(this.font, this.title, cx, 12, 0xFFFFFFFF);
        g.drawCenteredString(this.font, "Menü schließen, auf Block zielen, Taste " + Keys.mark() + " drücken (1. = Pos1, 2. = Pos2)", cx, 32, 0xFFAAAAAA);
        g.drawCenteredString(this.font, "Pos1: " + Marks.fmt(Marks.pos1) + "   Pos2: " + Marks.fmt(Marks.pos2), cx, 114, 0xFFFFFFFF);
    }
}
