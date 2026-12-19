package de.autobot.ui;

import de.autobot.Bot;
import de.autobot.TaskRunner;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class QueueScreen extends Screen {
    private final Screen parent;

    public QueueScreen(Screen parent) {
        super(Component.literal("Warteschlange (Aufgaben verketten)"));
        this.parent = parent;
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int y = this.height - 28;
        this.addRenderableWidget(Button.builder(Component.literal("Queue leeren"), b -> TaskRunner.clearQueue())
                .bounds(cx - 154, y, 100, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("§cStopp"), b -> {
            TaskRunner.stopAll();
            Bot.cmd("cancel");
        }).bounds(cx - 50, y, 100, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Zurück"), b -> onClose())
                .bounds(cx + 54, y, 100, 20).build());
    }

    @Override public void onClose() { this.minecraft.setScreen(parent); }

    @Override
    public void render(GuiGraphics g, int mx, int my, float dt) {
        super.render(g, mx, my, dt);
        int cx = this.width / 2;
        g.drawCenteredString(this.font, this.title, cx, 12, 0xFFFFFFFF);
        String cur = TaskRunner.currentName();
        g.drawCenteredString(this.font, cur == null ? "Läuft: -" : "Läuft: " + cur, cx, 36, 0xFF55FF55);
        List<String> q = TaskRunner.queueNames();
        int y = 56;
        if (q.isEmpty()) {
            g.drawCenteredString(this.font, "Warteschlange leer", cx, y, 0xFFAAAAAA);
        }
        for (int i = 0; i < q.size() && y < this.height - 40; i++, y += 12) {
            g.drawCenteredString(this.font, (i + 1) + ". " + q.get(i), cx, y, 0xFFFFFFFF);
        }
    }
}
