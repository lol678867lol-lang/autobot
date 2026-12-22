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
    private Button logoutButton, totemButton, eatButton, statusButton, repairButton;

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
            TaskRunner.run(new FinderTask("Base", Detectors::baseWeight, 8, false));
            minecraft.setScreen(null);
        });
        add(1, 3, "Structurefinder", () -> minecraft.setScreen(structureScreen()));
        add(0, 4, "Spawner sammeln", () -> minecraft.setScreen(spawnerScreen()));
        add(1, 4, "Warteschlange", () -> minecraft.setScreen(new QueueScreen(this)));
        this.addRenderableWidget(Button.builder(Component.literal("Schematic-Browser (suchen, Vorschau, laden)"), b -> minecraft.setScreen(new DlScreen(this)))
                .bounds(this.width / 2 - 154, 34 + 12 * 24, 308, 20).build());
        totemButton = Button.builder(Component.literal(totemText()), b -> {
            Safety.autoTotem = !Safety.autoTotem; Persist.save();
            b.setMessage(Component.literal(totemText()));
        }).bounds(this.width / 2 - 154, 34 + 5 * 24, 150, 20).build();
        this.addRenderableWidget(totemButton);
        add(1, 5, "§cSTOP (Taste " + Keys.stop() + ")", () -> {
            TaskRunner.stopAll();
            Bot.cmd("cancel");
            Bot.msg("Alles gestoppt.");
        });
        logoutButton = Button.builder(Component.literal(logoutText()), b -> {
            int idx = 0;
            for (int i = 0; i < HP_STEPS.length; i++) if (HP_STEPS[i] == Safety.logoutHp) idx = i;
            Safety.logoutHp = HP_STEPS[(idx + 1) % HP_STEPS.length];
            b.setMessage(Component.literal(logoutText()));
        }).bounds(this.width / 2 - 154, 34 + 6 * 24, 308, 20).build();
        this.addRenderableWidget(logoutButton);
        eatButton = Button.builder(Component.literal(eatText()), b -> {
            AutoEat.enabled = !AutoEat.enabled;
            b.setMessage(Component.literal(eatText()));
        }).bounds(this.width / 2 - 154, 34 + 7 * 24, 150, 20).build();
        this.addRenderableWidget(eatButton);
        statusButton = Button.builder(Component.literal(statusText()), b -> {
            Status.enabled = !Status.enabled;
            b.setMessage(Component.literal(statusText()));
        }).bounds(this.width / 2 + 4, 34 + 7 * 24, 150, 20).build();
        this.addRenderableWidget(statusButton);
        repairButton = Button.builder(Component.literal(repairText()), b -> {
            AutoRepair.enabled = !AutoRepair.enabled; Persist.save();
            b.setMessage(Component.literal(repairText()));
        }).bounds(this.width / 2 - 154, 34 + 8 * 24, 150, 20).build();
        this.addRenderableWidget(repairButton);
        this.addRenderableWidget(Button.builder(Component.literal(breakText()), b -> {
            AutoBreak.toggle(); Persist.save();
            b.setMessage(Component.literal(breakText()));
        }).bounds(this.width / 2 + 4, 34 + 8 * 24, 150, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal(defText()), b -> {
            Defense.toggle(); Persist.save();
            b.setMessage(Component.literal(defText()));
        }).bounds(this.width / 2 - 154, 34 + 9 * 24, 150, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal(masterText()), b -> {
            Master.toggle();
            b.setMessage(Component.literal(masterText()));
        }).bounds(this.width / 2 - 154, 34 + 10 * 24, 308, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal(guardText()), b -> {
            SchematicTask.guardAfter = !SchematicTask.guardAfter; Persist.save();
            b.setMessage(Component.literal(guardText()));
        }).bounds(this.width / 2 + 4, 34 + 9 * 24, 150, 20).build());
    }

    private static String masterText() {
        return "HAUPTSCHALTER (alles): " + (Master.enabled ? "§aAN" : "§cAUS") + "  /alles an|aus";
    }

    private static String repairText() {
        return "Auto-Reparatur: " + (AutoRepair.enabled ? "§aAN" : "§cAUS");
    }

    private static String defText() {
        return "Verteidigung: " + (Defense.enabled ? "§aAN" : "§cAUS");
    }

    private static String guardText() {
        return "Bau bewachen: " + (SchematicTask.guardAfter ? "§aAN" : "§cAUS");
    }

    private static String breakText() {
        return "Auto-Brechen: " + (AutoBreak.enabled ? "§aAN" : "§cAUS");
    }

    private static String eatText() {
        return "Auto-Essen: " + (AutoEat.enabled ? "§aAN" : "§cAUS");
    }

    private static String statusText() {
        return "Statusleiste: " + (Status.enabled ? "§aAN" : "§cAUS");
    }

    private static String totemText() {
        return "Auto-Totem: " + (Safety.autoTotem ? "§aAN" : "§cAUS");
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
                this.width / 2, 34 + 13 * 24 + 4, 0xFFAAAAAA);
    }

    /** Zerlegt Eintraege wie "diamond_ore deepslate_diamond_ore" in einzelne Block-Namen. */
    private static Set<String> split(List<String> ids) {
        Set<String> out = new java.util.LinkedHashSet<>();
        for (String id : ids) {
            for (String part : id.trim().split("\\s+")) {
                if (!part.isEmpty()) out.add(part);
            }
        }
        return out;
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
            return new MineLockTask(r.ids().size() + " Erz-Typ(en)", split(r.ids()), r.count(), true);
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
            return new MineLockTask("Bäume", split(r.ids()), r.count(), false);
        });
    }

    private Screen farmScreen() {
        List<PickScreen.Option> o = new ArrayList<>();
        List<String> ores = new ArrayList<>();
        List<String> logs = new ArrayList<>();
        for (var key : net.minecraft.core.registries.BuiltInRegistries.BLOCK.keySet()) {
            String path = key.getPath();
            if (key.getNamespace().equals("minecraft") && !path.contains("air")) {
                o.add(new PickScreen.Option(path, path));
                if (path.endsWith("_ore") || path.equals("ancient_debris")) ores.add(path);
                if ((path.endsWith("_log") || path.endsWith("_stem")) && !path.startsWith("stripped_")) logs.add(path);
            }
        }
        o.sort((a, b) -> a.id().compareTo(b.id()));
        o.add(0, new PickScreen.Option("#logs", "§6>> ALLE Holzarten (Logs)"));
        o.add(0, new PickScreen.Option("#ores", "§6>> ALLE Erze"));
        return new PickScreen(this, "Blockfarm - mehrere Blöcke wählen (Suche oben)", o, true, true, true, 64, r -> {
            List<String> blocks = new ArrayList<>();
            for (String id : r.ids()) {
                if (id.equals("#ores")) blocks.addAll(ores);
                else if (id.equals("#logs")) blocks.addAll(logs);
                else blocks.add(id);
            }
            return new MineLockTask(blocks.size() + " Block-Typen", split(blocks), r.count(), false);
        });
    }

    private Screen spawnerScreen() {
        List<PickScreen.Option> o = List.of(
                new PickScreen.Option("all", "ALLE Spawner"),
                new PickScreen.Option("zombie", "Zombie-Spawner"),
                new PickScreen.Option("skeleton", "Skelett-Spawner"),
                new PickScreen.Option("spider", "Spinnen-Spawner"),
                new PickScreen.Option("cave_spider", "Höhlenspinnen-Spawner"),
                new PickScreen.Option("blaze", "Blaze-Spawner"),
                new PickScreen.Option("silverfish", "Silberfisch-Spawner"),
                new PickScreen.Option("magma_cube", "Magmawürfel-Spawner"),
                new PickScreen.Option("slime", "Schleim-Spawner"));
        return new PickScreen(this, "Spawner sammeln - Typ wählen (Silk Touch nötig)", o, true, false, true, 0, r -> {
            Set<String> types = new java.util.LinkedHashSet<>(r.ids());
            boolean all = types.contains("all");
            if (all) types.clear();
            return new SpawnerTask(all ? "alle" : String.join("/", types), types, r.count());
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
            return new FinderTask(st.name(), s -> st.blocks().contains(s.getBlock()) ? 1 : 0, st.min(), st.mine());
        });
    }
}
