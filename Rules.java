package de.autobot;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Wie kommt man an welches Item: abbauen, schmelzen oder craften (Rezepte stehen hier fest eingebaut). */
public final class Rules {
    private Rules() {}

    private static Map<String, Item> items;
    private static Set<String> logIds;

    public static Item item(String path) {
        if (items == null) {
            items = new HashMap<>();
            for (Item it : BuiltInRegistries.ITEM) {
                items.put(BuiltInRegistries.ITEM.getKey(it).getPath(), it);
            }
        }
        return items.get(path);
    }

    public static String path(Item it) {
        return BuiltInRegistries.ITEM.getKey(it).getPath();
    }

    public static Set<String> logIds() {
        if (logIds == null) {
            logIds = new HashSet<>();
            for (Item it : BuiltInRegistries.ITEM) {
                if (it.getDefaultInstance().is(ItemTags.LOGS)) logIds.add(path(it));
            }
        }
        return logIds;
    }

    // ---------- Abbauen ----------

    /** blocks = Bloecke, die dieses Item droppen; tier = noetige Spitzhacke (-1 keine, 0 Holz, 1 Stein, 2 Eisen); ore = unterirdisch suchen. */
    public record Mine(Set<String> blocks, int tier, boolean ore) {}

    public static Mine mine(String p) {
        switch (p) {
            case "dirt": return new Mine(Set.of("dirt", "grass_block"), -1, false);
            case "sand": return new Mine(Set.of("sand"), -1, false);
            case "red_sand": return new Mine(Set.of("red_sand"), -1, false);
            case "gravel": return new Mine(Set.of("gravel"), -1, false);
            case "cobblestone": return new Mine(Set.of("stone", "cobblestone"), 0, false);
            case "cobbled_deepslate": return new Mine(Set.of("deepslate", "cobbled_deepslate"), 0, false);
            case "coal": return new Mine(Set.of("coal_ore", "deepslate_coal_ore"), 0, true);
            case "raw_iron": return new Mine(Set.of("iron_ore", "deepslate_iron_ore"), 1, true);
            case "diamond": return new Mine(Set.of("diamond_ore", "deepslate_diamond_ore"), 2, true);
            case "raw_copper": return new Mine(Set.of("copper_ore", "deepslate_copper_ore"), 1, true);
            case "raw_gold": return new Mine(Set.of("gold_ore", "deepslate_gold_ore"), 2, true);
            case "clay_ball": return new Mine(Set.of("clay"), -1, false);
            case "quartz": return new Mine(Set.of("nether_quartz_ore"), 0, false);
            case "lapis_lazuli": return new Mine(Set.of("lapis_ore", "deepslate_lapis_ore"), 1, true);
            case "redstone": return new Mine(Set.of("redstone_ore", "deepslate_redstone_ore"), 2, true);
            case "emerald": return new Mine(Set.of("emerald_ore", "deepslate_emerald_ore"), 2, true);
            case "ancient_debris": return new Mine(Set.of("ancient_debris"), 3, true);
            case "obsidian": return new Mine(Set.of("obsidian"), 3, false);
            case "soul_sand": case "soul_soil": case "magma_block": return new Mine(Set.of(p), -1, false);
            case "netherrack": case "andesite": case "diorite": case "granite": case "tuff":
            case "blackstone": case "basalt": case "end_stone": case "calcite": case "dripstone_block":
                return new Mine(Set.of(p), 0, false);
            default:
                break;
        }
        if (p.endsWith("_log") || p.endsWith("_stem")) return new Mine(Set.of(p), -1, false);
        return null;
    }

    // ---------- Schmelzen ----------

    /** Name des Items, das in den Ofen muss, oder null. */
    public static String smeltInput(String p) {
        switch (p) {
            case "stone": return "cobblestone";
            case "smooth_stone": return "stone";
            case "glass": return "sand";
            case "iron_ingot": return "raw_iron";
            case "copper_ingot": return "raw_copper";
            case "gold_ingot": return "raw_gold";
            case "brick": return "clay_ball";
            case "nether_brick": return "netherrack";
            case "deepslate": return "cobbled_deepslate";
            case "cracked_stone_bricks": return "stone_bricks";
            case "cracked_nether_bricks": return "nether_bricks";
            case "cracked_deepslate_bricks": return "deepslate_bricks";
            case "cracked_deepslate_tiles": return "deepslate_tiles";
            case "smooth_quartz": return "quartz_block";
            case "netherite_scrap": return "ancient_debris";
            case "terracotta": return "clay";
            case "smooth_sandstone": return "sandstone";
            case "smooth_red_sandstone": return "red_sandstone";
            default: return null;
        }
    }

    // ---------- Craften ----------

    /** Eine Zutat: ein bestimmtes Item oder "irgendwelche Bretter" / "irgendein Stamm". */
    public static final class Ing {
        public final Item item;
        public final int kind; // 0 = Item, 1 = beliebige Bretter, 2 = beliebiger Stamm

        public Ing(Item item, int kind) {
            this.item = item;
            this.kind = kind;
        }

        public Predicate<ItemStack> pred() {
            if (kind == 1) return s -> s.is(ItemTags.PLANKS);
            if (kind == 2) return s -> s.is(ItemTags.LOGS);
            final Item i = item;
            return s -> s.is(i);
        }
    }

    public static final Ing PLANKS = new Ing(null, 1);
    public static final Ing LOGS = new Ing(null, 2);

    public record Spec(int w, int h, String[] rows, Map<Character, Ing> ing, int yield) {}

    private static Ing it(String path) {
        Item i = item(path);
        return i == null ? null : new Ing(i, 0);
    }

    private static Spec spec(int yield, String[] rows, Object... kv) {
        Map<Character, Ing> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            Ing g = (Ing) kv[i + 1];
            if (g == null) return null;
            m.put((Character) kv[i], g);
        }
        int w = 0;
        for (String r : rows) w = Math.max(w, r.length());
        return new Spec(w, rows.length, rows, m, yield);
    }

    private static String firstItem(String... paths) {
        for (String s : paths) {
            if (item(s) != null) return s;
        }
        return null;
    }

    /** Grundmaterial einer Familie: "oak" -> oak_planks, "stone_brick" -> stone_bricks, "cobblestone" -> cobblestone. */
    private static Item base(String prefix) {
        switch (prefix) {
            case "quartz": return item("quartz_block");
            case "purpur": return item("purpur_block");
            default: break;
        }
        String f = firstItem(prefix + "_planks", prefix, prefix + "s", prefix + "_block");
        return f == null ? null : item(f);
    }

    public static Spec craft(String p) {
        if (item(p) == null) return null;
        switch (p) {
            case "stick": return spec(4, new String[] {"P", "P"}, 'P', PLANKS);
            case "crafting_table": return spec(1, new String[] {"PP", "PP"}, 'P', PLANKS);
            case "furnace": return spec(1, new String[] {"CCC", "C.C", "CCC"}, 'C', it("cobblestone"));
            case "chest": return spec(1, new String[] {"PPP", "P.P", "PPP"}, 'P', PLANKS);
            case "torch": return spec(4, new String[] {"C", "S"}, 'C', it("coal"), 'S', it("stick"));
            case "ladder": return spec(3, new String[] {"S.S", "SSS", "S.S"}, 'S', it("stick"));
            case "stone_bricks": return spec(4, new String[] {"SS", "SS"}, 'S', it("stone"));
            case "sandstone": return spec(1, new String[] {"SS", "SS"}, 'S', it("sand"));
            case "red_sandstone": return spec(1, new String[] {"SS", "SS"}, 'S', it("red_sand"));
            case "cut_sandstone": return spec(4, new String[] {"SS", "SS"}, 'S', it("sandstone"));
            case "glass_pane": return spec(16, new String[] {"GGG", "GGG"}, 'G', it("glass"));
            case "iron_bars": return spec(16, new String[] {"III", "III"}, 'I', it("iron_ingot"));
            case "end_stone_bricks": return spec(4, new String[] {"SS", "SS"}, 'S', it("end_stone"));
            case "deepslate_bricks": return spec(4, new String[] {"SS", "SS"}, 'S', it("polished_deepslate"));
            case "deepslate_tiles": return spec(4, new String[] {"SS", "SS"}, 'S', it("deepslate_bricks"));
            case "quartz_block": return spec(1, new String[] {"QQ", "QQ"}, 'Q', it("quartz"));
            case "iron_nugget": return spec(9, new String[] {"I"}, 'I', it("iron_ingot"));
            case "gold_nugget": return spec(9, new String[] {"I"}, 'I', it("gold_ingot"));
            case "lapis_block": return spec(1, new String[] {"III", "III", "III"}, 'I', it("lapis_lazuli"));
            case "redstone_block": return spec(1, new String[] {"III", "III", "III"}, 'I', it("redstone"));
            case "emerald_block": return spec(1, new String[] {"III", "III", "III"}, 'I', it("emerald"));
            case "netherite_ingot": return spec(1, new String[] {"SSG", "SSG", "GG."}, 'S', it("netherite_scrap"), 'G', it("gold_ingot"));
            case "netherite_block": return spec(1, new String[] {"III", "III", "III"}, 'I', it("netherite_ingot"));
            case "observer": return spec(1, new String[] {"CCC", "RRQ", "CCC"}, 'C', it("cobblestone"), 'R', it("redstone"), 'Q', it("quartz"));
            case "piston": return spec(1, new String[] {"PPP", "CIC", "CRC"}, 'P', PLANKS, 'C', it("cobblestone"), 'I', it("iron_ingot"), 'R', it("redstone"));
            case "dropper": return spec(1, new String[] {"CCC", "C.C", "CRC"}, 'C', it("cobblestone"), 'R', it("redstone"));
            case "hopper": return spec(1, new String[] {"I.I", "ICI", ".I."}, 'I', it("iron_ingot"), 'C', it("chest"));
            case "redstone_torch": return spec(1, new String[] {"R", "S"}, 'R', it("redstone"), 'S', it("stick"));
            case "repeater": return spec(1, new String[] {"TRT", "SSS"}, 'T', it("redstone_torch"), 'R', it("redstone"), 'S', it("stone"));
            case "comparator": return spec(1, new String[] {".T.", "TQT", "SSS"}, 'T', it("redstone_torch"), 'Q', it("quartz"), 'S', it("stone"));
            case "lever": return spec(1, new String[] {"S", "C"}, 'S', it("stick"), 'C', it("cobblestone"));
            case "bucket": return spec(1, new String[] {"I.I", ".I."}, 'I', it("iron_ingot"));
            case "iron_door": return spec(3, new String[] {"II", "II", "II"}, 'I', it("iron_ingot"));
            case "iron_trapdoor": return spec(1, new String[] {"II", "II"}, 'I', it("iron_ingot"));
            case "cauldron": return spec(1, new String[] {"I.I", "I.I", "III"}, 'I', it("iron_ingot"));
            case "chain": return spec(1, new String[] {"N", "I", "N"}, 'N', it("iron_nugget"), 'I', it("iron_ingot"));
            case "lantern": return spec(1, new String[] {"NNN", "NTN", "NNN"}, 'N', it("iron_nugget"), 'T', it("torch"));
            case "blast_furnace": return spec(1, new String[] {"III", "IFI", "SSS"}, 'I', it("iron_ingot"), 'F', it("furnace"), 'S', it("smooth_stone"));
            case "smoker": return spec(1, new String[] {".L.", "LFL", ".L."}, 'L', LOGS, 'F', it("furnace"));
            case "stonecutter": return spec(1, new String[] {".I.", "SSS"}, 'I', it("iron_ingot"), 'S', it("stone"));
            case "smithing_table": return spec(1, new String[] {"II", "PP", "PP"}, 'I', it("iron_ingot"), 'P', PLANKS);
            case "note_block": return spec(1, new String[] {"PPP", "PRP", "PPP"}, 'P', PLANKS, 'R', it("redstone"));
            case "nether_bricks": return spec(1, new String[] {"BB", "BB"}, 'B', it("nether_brick"));
            case "clay": return spec(1, new String[] {"CC", "CC"}, 'C', it("clay_ball"));
            case "bricks": return spec(1, new String[] {"BB", "BB"}, 'B', it("brick"));
            case "iron_block": return spec(1, new String[] {"III", "III", "III"}, 'I', it("iron_ingot"));
            case "gold_block": return spec(1, new String[] {"III", "III", "III"}, 'I', it("gold_ingot"));
            case "copper_block": return spec(1, new String[] {"III", "III", "III"}, 'I', it("copper_ingot"));
            case "coal_block": return spec(1, new String[] {"III", "III", "III"}, 'I', it("coal"));
            case "diamond_block": return spec(1, new String[] {"III", "III", "III"}, 'I', it("diamond"));
            default: break;
        }

        // Werkzeuge
        String[][] mats = {{"wooden_", "0"}, {"stone_", "1"}, {"iron_", "2"}, {"diamond_", "3"}};
        for (String[] m : mats) {
            if (!p.startsWith(m[0])) continue;
            String kind = p.substring(m[0].length());
            Ing mat = switch (m[1]) {
                case "0" -> PLANKS;
                case "1" -> it("cobblestone");
                case "2" -> it("iron_ingot");
                default -> it("diamond");
            };
            String[] rows = switch (kind) {
                case "pickaxe" -> new String[] {"MMM", ".S.", ".S."};
                case "axe" -> new String[] {"MM", "MS", ".S"};
                case "shovel" -> new String[] {"M", "S", "S"};
                case "sword" -> new String[] {"M", "M", "S"};
                case "hoe" -> new String[] {"MM", ".S", ".S"};
                default -> null;
            };
            if (rows != null) return spec(1, rows, 'M', mat, 'S', it("stick"));
        }

        // Holzfamilie
        if (p.endsWith("_planks")) {
            String w = p.substring(0, p.length() - 7);
            String log = firstItem(w + "_log", w + "_stem", w + "_block");
            return log == null ? null : spec(4, new String[] {"L"}, 'L', it(log));
        }
        if (p.endsWith("_wood")) {
            String w = p.substring(0, p.length() - 5);
            String log = firstItem(w + "_log", w + "_stem");
            return log == null ? null : spec(3, new String[] {"LL", "LL"}, 'L', it(log));
        }

        // Stufen, Treppen, Mauern, Zaeune ... aus ihrem Grundmaterial
        String[] suffixes = {"_slab", "_stairs", "_wall", "_fence_gate", "_fence", "_door", "_trapdoor", "_button", "_pressure_plate", "_sign"};
        for (String sfx : suffixes) {
            if (!p.endsWith(sfx) || p.contains("hanging")) continue;
            String prefix = p.substring(0, p.length() - sfx.length());
            Item b = base(prefix);
            if (b == null) return null;
            Ing bi = new Ing(b, 0);
            return switch (sfx) {
                case "_slab" -> spec(6, new String[] {"BBB"}, 'B', bi);
                case "_stairs" -> spec(4, new String[] {"B..", "BB.", "BBB"}, 'B', bi);
                case "_wall" -> spec(6, new String[] {"BBB", "BBB"}, 'B', bi);
                case "_fence_gate" -> spec(1, new String[] {"SBS", "SBS"}, 'B', bi, 'S', it("stick"));
                case "_fence" -> spec(3, new String[] {"BSB", "BSB"}, 'B', bi, 'S', it("stick"));
                case "_door" -> spec(3, new String[] {"BB", "BB", "BB"}, 'B', bi);
                case "_trapdoor" -> spec(2, new String[] {"BBB", "BBB"}, 'B', bi);
                case "_button" -> spec(1, new String[] {"B"}, 'B', bi);
                case "_pressure_plate" -> spec(1, new String[] {"BB"}, 'B', bi);
                default -> spec(3, new String[] {"BBB", "BBB", ".S."}, 'B', bi, 'S', it("stick"));
            };
        }
        if (p.startsWith("polished_")) {
            String rest = p.substring(9);
            String b = firstItem(rest, "cobbled_" + rest);
            return b == null ? null : spec(4, new String[] {"BB", "BB"}, 'B', it(b));
        }
        return null;
    }

    /** Gibt es dieses Item nur im Nether? */
    public static boolean netherOnly(String p) {
        switch (p) {
            case "netherrack": case "blackstone": case "basalt": case "soul_sand": case "soul_soil":
            case "quartz": case "crimson_stem": case "warped_stem": case "magma_block": case "ancient_debris":
                return true;
            default:
                return false;
        }
    }

    /** Gibt es dieses Item praktisch nur im End? */
    public static boolean endOnly(String p) {
        return p.equals("end_stone") || p.equals("obsidian");
    }

    public static List<String> toolOrder() {
        return List.of("wooden_pickaxe", "stone_pickaxe", "stone_axe", "stone_shovel", "iron_pickaxe",
                "iron_axe", "iron_shovel", "iron_sword", "diamond_pickaxe", "diamond_axe", "diamond_shovel", "diamond_sword");
    }
}
