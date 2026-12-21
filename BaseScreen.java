package de.autobot.ui;

import de.autobot.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Basis mit Kisten/Fässern/Shulkern: Lager lesen, Materialliste, Material farmen und einlagern. */
public class BaseScreen extends Screen {
    private static final int[] RADII = {6, 10, 12, 16, 24};

    private final Screen parent;

    public BaseScreen(Screen parent) {
        super(Component.literal("Basis & Material-Lager"));
        this.parent = parent;
    }

    @Override public boolean isPauseScreen() { return false; }

    private static String baseText() {
        return Marks.base == null ? "Basis: §cnicht gesetzt§r (hier setzen)" : "Basis: " + Marks.fmt(Marks.base) + " (hier neu setzen)";
    }

    private static String rtpText() {
        return "/rtp + /home benutzen: " + (ServerCmds.useRtp ? "§aAN" : "§cAUS");
    }

    private static String portalText() {
        return Marks.portal == null ? "Nether-Portal: §cnicht markiert§r (nah ans Portal, klicken)" : "Nether-Portal: " + Marks.fmt(Marks.portal) + " (neu markieren)";
    }

    private static String radiusText() {
        return "Suchradius um die Basis: " + Marks.baseRadius;
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int y = 36;
        this.addRenderableWidget(Button.builder(Component.literal(baseText()), b -> {
            if (this.minecraft.player == null) return;
            Marks.base = this.minecraft.player.blockPosition();
            Storage.reset();
            var mc0 = this.minecraft;
            Bot.msg(ServerCmds.report(mc0));
            if (ServerCmds.has(mc0, "sethome")) {
                ServerCmds.send(mc0, ServerCmds.SETHOME);
                ServerCmds.homeSet = true;
                Bot.msg("Home 'base' gesetzt - der Bot kommt mit /home base immer hierher zurück.");
            } else {
                ServerCmds.homeSet = false;
            }
            Persist.save();
            b.setMessage(Component.literal(baseText()));
            Bot.msg("Basis gesetzt: " + Marks.fmt(Marks.base) + ". Stelle Kisten, Fässer oder Shulker im Umkreis von " + Marks.baseRadius + " Blöcken auf.");
        }).bounds(cx - 150, y, 300, 20).build());
        y += 24;
        this.addRenderableWidget(Button.builder(Component.literal(radiusText()), b -> {
            int i = 0;
            for (int k = 0; k < RADII.length; k++) if (RADII[k] == Marks.baseRadius) i = k;
            Marks.baseRadius = RADII[(i + 1) % RADII.length];
            Storage.reset();
            Persist.save();
            b.setMessage(Component.literal(radiusText()));
        }).bounds(cx - 150, y, 300, 20).build());
        y += 24;
        this.addRenderableWidget(Button.builder(Component.literal(portalText()), b -> {
            if (this.minecraft.player == null || this.minecraft.level == null) return;
            var pp = Inv.findBlock(this.minecraft, this.minecraft.player, net.minecraft.world.level.block.Blocks.NETHER_PORTAL, 8);
            if (pp == null) {
                Bot.msg("§eKein Nether-Portal in 8 Blöcken. Geh nah an ein Portal (nicht hinein) und klicke nochmal.");
                return;
            }
            Marks.portal = pp;
            Persist.save();
            b.setMessage(Component.literal(portalText()));
            Bot.msg("Nether-Portal markiert: " + Marks.fmt(pp) + ". Für Netherrack, Quarz usw. geht der Bot jetzt dort hinein.");
        }).bounds(cx - 150, y, 300, 20).build());
        y += 24;
        this.addRenderableWidget(Button.builder(Component.literal(rtpText()), b -> {
            ServerCmds.useRtp = !ServerCmds.useRtp;
            Persist.save();
            b.setMessage(Component.literal(rtpText()));
        }).bounds(cx - 150, y, 300, 20).build());
        y += 32;
        this.addRenderableWidget(Button.builder(Component.literal("Lager lesen (was liegt in den Kisten?)"), b -> {
            if (!needBase()) return;
            TaskRunner.run(new StepTask(StorageStep.scan()));
            this.minecraft.setScreen(null);
        }).bounds(cx - 150, y, 300, 20).build());
        y += 24;
        this.addRenderableWidget(Button.builder(Component.literal("Mein Inventar einlagern (Werkzeug/Essen bleibt)"), b -> {
            if (!needBase()) return;
            TaskRunner.run(new StepTask(StorageStep.deposit()));
            this.minecraft.setScreen(null);
        }).bounds(cx - 150, y, 300, 20).build());
        y += 32;
        this.addRenderableWidget(Button.builder(Component.literal("Materialliste der gewählten Schematic"), b -> {
            Task t = schematicTask(false, true);
            if (t == null) return;
            TaskRunner.run(t);
            this.minecraft.setScreen(null);
        }).bounds(cx - 150, y, 300, 20).build());
        y += 24;
        this.addRenderableWidget(Button.builder(Component.literal("Material farmen + im Lager einlagern"), b -> {
            if (!needBase()) return;
            Task t = schematicTask(true, false);
            if (t == null) return;
            TaskRunner.run(t);
            this.minecraft.setScreen(null);
        }).bounds(cx - 150, y, 300, 20).build());
        y += 36;
        this.addRenderableWidget(Button.builder(Component.literal("Zurück"), b -> onClose()).bounds(cx - 50, y, 100, 20).build());
    }

    private boolean needBase() {
        if (Marks.base == null) {
            Bot.msg("Erst die Basis setzen (oben im Menü, stehend dort, wo die Kisten sind).");
            return false;
        }
        return true;
    }

    private Task schematicTask(boolean farm, boolean list) {
        String name = SchematicScreen.selectedName();
        if (name == null) {
            Bot.msg("Erst im Schematic-Menü eine Datei wählen.");
            return null;
        }
        java.io.File f = SchematicScreen.fileOf(name);
        return new SchematicTask(name, f, SchematicScreen.currentOrigin(this.minecraft), true, farm)
                .farmOnly(farm)
                .listOnly(list);
    }

    @Override public void onClose() { this.minecraft.setScreen(parent); }

    @Override
    public void render(GuiGraphics g, int mx, int my, float dt) {
        super.render(g, mx, my, dt);
        int cx = this.width / 2;
        g.drawCenteredString(this.font, this.title, cx, 14, 0xFFFFFFFF);
        g.drawCenteredString(this.font, this.minecraft == null ? "" : ServerCmds.report(this.minecraft)
                + (ServerCmds.homeSet ? "  |  Home 'base' ist gesetzt" : "  |  Home noch nicht gesetzt"), cx, this.height - 54, 0xFF88CC88);
        g.drawCenteredString(this.font, "Der Bot holt fehlendes Material aus den Kisten der Basis und lagert Gefarmtes dort ein.",
                cx, this.height - 40, 0xFFAAAAAA);
        g.drawCenteredString(this.font, "Normal bauen (Start im Schematic-Menü) nutzt das Lager automatisch, sobald eine Basis gesetzt ist.",
                cx, this.height - 28, 0xFFAAAAAA);
    }
}
