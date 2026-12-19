package de.autobot.ui;

import de.autobot.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;

public class MainScreen extends Screen {
    private static final int[] HP_STEPS = {0, 4, 6, 8, 10};
    private Button logoutButton;

    public MainScreen() {
        super(Component.literal("AutoBot"));
    }

    @Override public boolean isPauseScreen() { return false; }

    private void add(int col, int row, String text, Runnable action) {
        int w = 150;
        int x = col == 0 ? this.width / 2 - w - 4 : this.width / 2 + 4;
        int y = 34 + row * 24;
        this.addRenderableWidget(Button.builder(Component.literal(text), b -> action.run()).bounds(x, y, w, 20).build());
    }

    @Override
    protected void init() {
        add(0, 0, "Schematic bauen", () -> minecraft.setScreen(new SchematicScreen(this)));
        add(1, 0, "Autominer (Erze)", () -> minecraft.setScreen(mineScreen()));
        add(0, 1, "Autodigout (Bereich)", () -> minecraft.setScreen(new DigOutScreen(this)));
        add(1, 1, "Autotree (Bäume)", () -> minecraft.setScreen(treeScreen()));
        add(0, 2, "Blockfarm (Block suchen)", () -> minecraft.setScreen(farmScreen()));
        add(1, 2, "Mobkill", () -> minecraft.setScreen(mobScreen()));
        add(0, 3, "Basefinder", () -> {
            TaskRunner.run(new FinderTask("Base", Detectors::baseWeight, 8));
            minecraft.setScreen(null);
        });
        add(1, 3, "Structurefinder", () -> minecraft.setScreen(structureScreen()));
        add(0, 4, "Warteschlange", () -> minecraft.setScreen(new QueueScreen(this)));
        add(1, 4, "§cSTOP", () -> {
            TaskRunner.stopAll();
            Bot.cmd("cancel");
            Bot.msg("Alles gestoppt.");
        });
        logoutButton = Button.builder(Component.literal(logoutText()), b -> {
            int idx = 0;
            for (int i = 0; i < HP_STEPS.length; i++) if (HP_STEPS[i] == Safety.logoutHp) idx = i;
            Safety.logoutHp = HP_STEPS[(idx + 1) % HP_STEPS.length];
            b.setMessage(Component.literal(logoutText()));
        }).bounds(this.width / 2 - 154, 34 + 5 * 24, 308, 20).build();
        this.addRenderableWidget(logoutButton);
    }

    private static String logoutText() {
        return Safety.logoutHp <= 0
                ? "Auto-Logout: AUS"
                : "Auto-Logout bei " + (Safety.logoutHp / 2.0) + " Herzen (ohne Totem)";
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float dt) {
        super.render(g, mx, my, dt);
        g.drawCenteredString(this.font, this.title, this.width / 2, 15, 0xFFFFFFFF);
        String cur = TaskRunner.currentName();
        g.drawCenteredString(this.font, cur == null ? "Keine Aufgabe aktiv" : "Aktiv: " + cur,
                this.width / 2, 34 + 6 * 24 + 4, 0xFFAAAAAA);
    }

    // ---------- Auswahl-Bildschirme ----------

    private Screen mineScreen() {
        List<PickScreen.Option> o = List.of(
                new PickScreen.Option("diamond_ore deepslate_diamond_ore", "Diamant"),
                new PickScreen.Option("ancient_debris", "Netherite (Ancient Debris)"),
                new PickScreen.Option("iron_ore deepslate_iron_ore", "Eisen"),
                new PickScreen.Option("gold_ore deepslate_gold_ore nether_gold_ore", "Gold"),
                new PickScreen.Option("copper_ore deepslate_copper_ore", "Kupfer"),
                new PickScreen.Option("coal_ore deepslate_coal_ore", "Kohle"),
                new PickScreen.Option("redstone_ore deepslate_redstone_ore", "Redstone"),
                new PickScreen.Option("lapis_ore deepslate_lapis_ore", "Lapis"),
                new PickScreen.Option("emerald_ore deepslate_emerald_ore", "Smaragd"),
                new PickScreen.Option("nether_quartz_ore", "Nether-Quarz"));
        return new PickScreen(this, "Autominer - Erze wählen", o, true, false, true, 64, r -> {
            String blocks = String.join(" ", r.ids());
            String cmd = "mine " + (r.count() > 0 ? r.count() + " " : "") + blocks;
            return new CommandTask("Mine " + r.ids().size() + " Erz-Typ(en)", true, cmd);
        });
    }

    private Screen treeScreen() {
        List<PickScreen.Option> o = new ArrayList<>();
        for (String s : new String[]{"oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak"}) {
            o.add(new PickScreen.Option(s + "_log", s + " (Holz)"));
        }
        o.add(new PickScreen.Option("crimson_stem", "crimson (Nether)"));
        o.add(new PickScreen.Option("warped_stem", "warped (Nether)"));
        return new PickScreen(this, "Autotree - Baumart wählen", o, true, false, true, 64, r -> {
            String cmd = "mine " + (r.count() > 0 ? r.count() + " " : "") + String.join(" ", r.ids());
            return new CommandTask("Bäume fällen", false, cmd);
        });
    }

    private Screen farmScreen() {
        List<PickScreen.Option> o = new ArrayList<>();
        for (var key : net.minecraft.core.registries.BuiltInRegistries.BLOCK.keySet()) {
            String path = key.getPath();
            if (key.getNamespace().equals("minecraft") && !path.contains("air")) {
                o.add(new PickScreen.Option(path, path));
            }
        }
        o.sort((a, b) -> a.id().compareTo(b.id()));
        return new PickScreen(this, "Blockfarm - Block suchen & wählen", o, false, true, true, 64, r -> {
            String cmd = "mine " + (r.count() > 0 ? r.count() + " " : "") + r.ids().get(0);
            return new CommandTask("Blockfarm " + r.ids().get(0), false, cmd);
        });
    }

    private Screen mobScreen() {
        List<PickScreen.Option> o = List.of(
                new PickScreen.Option("all", "Alle feindlichen Mobs"),
                new PickScreen.Option("zombie", "Zombie"),
                new PickScreen.Option("skeleton", "Skelett"),
                new PickScreen.Option("spider", "Spinne"),
                new PickScreen.Option("creeper", "Creeper"),
                new PickScreen.Option("witch", "Hexe"),
                new PickScreen.Option("enderman", "Enderman (Vorsicht!)"));
        return new PickScreen(this, "Mobkill - Ziel wählen", o, false, false, true, 16, r -> {
            String id = r.ids().get(0);
            Set<EntityType<?>> types = switch (id) {
                case "zombie" -> Set.of(EntityType.ZOMBIE);
                case "skeleton" -> Set.of(EntityType.SKELETON);
                case "spider" -> Set.of(EntityType.SPIDER, EntityType.CAVE_SPIDER);
                case "creeper" -> Set.of(EntityType.CREEPER);
                case "witch" -> Set.of(EntityType.WITCH);
                case "enderman" -> Set.of(EntityType.ENDERMAN);
                default -> null;
            };
            return new MobKillTask(id, types, r.count());
        });
    }

    private Screen structureScreen() {
        List<PickScreen.Option> o = new ArrayList<>();
        for (Detectors.Structure s : Detectors.STRUCTURES) o.add(new PickScreen.Option(s.name(), s.name()));
        return new PickScreen(this, "Structurefinder - Struktur wählen", o, false, false, false, 0, r -> {
            Detectors.Structure st = Detectors.STRUCTURES.stream()
                    .filter(s -> s.name().equals(r.ids().get(0))).findFirst().orElseThrow();
            return new FinderTask(st.name(), s -> st.blocks().contains(s.getBlock()) ? 1 : 0, st.min());
        });
    }
}
