package de.autobot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Plant, wie man ein Item beschafft: rekursiv (z.B. Eisenspitzhacke -> Eisenbarren -> Roheisen abbauen,
 * Ofen, Brennstoff, Stoecke, Werkbank ...) und liefert die Schritte in der richtigen Reihenfolge.
 */
public final class Planner {
    private static final Item[] PICKS = {Items.WOODEN_PICKAXE, Items.STONE_PICKAXE, Items.IRON_PICKAXE, Items.DIAMOND_PICKAXE};

    private final Map<Item, Integer> sim = new HashMap<>();
    private final List<Step> steps = new ArrayList<>();
    private final Set<Item> visiting = new HashSet<>();

    /** Wo der Bot im Plan gerade ist: 0 = Basis/hier, 1 = per /rtp eu, 2 = Nether per /rtp, 3 = End per /rtp, 4 = Nether per Portal. */
    private int loc;
    private final boolean rtp = ServerCmds.rtpUsable(Minecraft.getInstance());

    private void goTo(int want) {
        if (want == loc) return;
        if (want == 0) {
            if (loc == 4) steps.add(new PortalStep(false));
            else steps.add(new TeleportStep(TeleportStep.Kind.HOME));
        } else {
            if (loc != 0 && loc != 4 && want == 4) return; // gemischt - nicht moeglich
            switch (want) {
                case 1 -> steps.add(new TeleportStep(TeleportStep.Kind.EU));
                case 2 -> steps.add(new TeleportStep(TeleportStep.Kind.NETHER));
                case 3 -> steps.add(new TeleportStep(TeleportStep.Kind.END));
                default -> steps.add(new PortalStep(true));
            }
        }
        loc = want;
    }

    private Planner(LocalPlayer p) {
        for (int i = 0; i < 36; i++) add(p.getInventory().getItem(i));
        add(p.getOffhandItem());
    }

    private void add(ItemStack s) {
        if (s.isEmpty()) return;
        if (s.isDamageableItem() && Safety.durability(s) <= 0.05) return; // fast kaputte Werkzeuge zaehlen nicht
        sim.merge(s.getItem(), s.getCount(), Integer::sum);
    }

    /** Schritte, um "amount" von item zu besorgen - oder null, wenn ich das nicht selbst kann. */
    public static List<Step> plan(LocalPlayer p, Item item, int amount) {
        Planner pl = new Planner(p);
        if (!pl.need(item, amount)) return null;
        pl.goTo(0); // am Ende zurueck zur Basis
        return pl.steps;
    }

    /** Kann ich dieses Item grundsaetzlich selbst beschaffen? */
    public static boolean canObtain(LocalPlayer p, Item item) {
        return plan(p, item, 1) != null;
    }

    // ---------- Zaehlen ----------

    private boolean isPlank(Item i) { return i.getDefaultInstance().is(ItemTags.PLANKS); }

    private boolean isLog(Item i) { return i.getDefaultInstance().is(ItemTags.LOGS); }

    private int simSum(boolean planks) {
        int n = 0;
        for (Map.Entry<Item, Integer> e : sim.entrySet()) {
            if (planks ? isPlank(e.getKey()) : isLog(e.getKey())) n += e.getValue();
        }
        return n;
    }

    private void takeAny(boolean planks, int n) {
        for (Map.Entry<Item, Integer> e : sim.entrySet()) {
            if (n <= 0) return;
            if (planks ? isPlank(e.getKey()) : isLog(e.getKey())) {
                int t = Math.min(n, e.getValue());
                e.setValue(e.getValue() - t);
                n -= t;
            }
        }
    }

    private void give(Item it, int n) { sim.merge(it, n, Integer::sum); }

    private void take(Item it, int n) { sim.merge(it, -n, Integer::sum); }

    // ---------- Bedarf ----------

    private boolean needPlanks(int n) {
        int have = simSum(true);
        if (have >= n) return true;
        int logs = (n - have + 3) / 4;
        if (!needLogs(logs)) return false;
        Rules.Spec sp = Rules.craft("oak_planks");
        if (sp == null) return false;
        Rules.Spec any = new Rules.Spec(1, 1, new String[] {"L"}, Map.of('L', Rules.LOGS), 4);
        steps.add(new CraftStep(any, s -> s.is(ItemTags.PLANKS), logs, "Bretter"));
        takeAny(false, logs);
        give(Items.OAK_PLANKS, logs * 4);
        return true;
    }

    private boolean needLogs(int n) {
        int have = simSum(false);
        if (have >= n) return true;
        int miss = n - have;
        goTo(rtp ? 1 : 0);
        steps.add(new MineStep("Holz", Rules.logIds(), s -> s.is(ItemTags.LOGS), miss, false, false));
        give(Items.OAK_LOG, miss);
        return true;
    }

    private int bestPick() {
        int best = -1;
        for (int i = 0; i < PICKS.length; i++) {
            if (sim.getOrDefault(PICKS[i], 0) > 0) best = i;
        }
        return best;
    }

    private boolean needTool(int tier) {
        if (bestPick() >= tier) return true;
        return need(PICKS[Math.min(tier, 3)], 1);
    }

    private boolean needStation(Item st) {
        if (sim.getOrDefault(st, 0) >= 1) return true;
        return need(st, 1);
    }

    private boolean need(Item it, int n) {
        int have = sim.getOrDefault(it, 0);
        if (have >= n) return true;
        if (!visiting.add(it)) return false;
        try {
            return obtain(it, n - have);
        } finally {
            visiting.remove(it);
        }
    }

    private boolean obtain(Item it, int miss) {
        String path = Rules.path(it);

        Rules.Mine m = Rules.mine(path);
        if (m != null) {
            boolean nether = Rules.netherOnly(path);
            boolean end = Rules.endOnly(path);
            if (end && !rtp) return false;                                   // Ende geht nur per /rtp end
            if (nether && !rtp && Marks.portal == null) return false;        // Nether: /rtp oder markiertes Portal
            if (m.tier() >= 0 && !needTool(m.tier())) return false;
            goTo(nether ? (rtp ? 2 : 4) : end ? 3 : (rtp ? 1 : 0));
            steps.add(new MineStep(path, m.blocks(), s -> s.is(it), miss, m.ore(), m.tier() >= 0));
            give(it, miss);
            return true;
        }

        String in = Rules.smeltInput(path);
        if (in != null) {
            Item src = Rules.item(in);
            if (src == null || !need(src, miss)) return false;
            if (!needStation(Items.FURNACE)) return false;
            if (sim.getOrDefault(Items.COAL, 0) >= (miss + 7) / 8) {
                take(Items.COAL, (miss + 7) / 8);
            } else {
                int fuel = (2 * miss) / 3 + 2;
                if (!needPlanks(fuel)) return false;
                takeAny(true, fuel);
            }
            steps.add(new SmeltStep(src, it, miss));
            take(src, miss);
            give(it, miss);
            return true;
        }

        Rules.Spec sp = Rules.craft(path);
        if (sp == null) return false;
        int crafts = (miss + sp.yield() - 1) / sp.yield();
        Map<Rules.Ing, Integer> per = new LinkedHashMap<>();
        for (String row : sp.rows()) {
            for (char ch : row.toCharArray()) {
                if (ch == '.') continue;
                Rules.Ing g = sp.ing().get(ch);
                if (g != null) per.merge(g, crafts, Integer::sum);
            }
        }
        if (sp.w() > 2 || sp.h() > 2) {
            if (!needStation(Items.CRAFTING_TABLE)) return false;
        }
        for (Map.Entry<Rules.Ing, Integer> e : per.entrySet()) {
            Rules.Ing g = e.getKey();
            int cnt = e.getValue();
            boolean ok = g.kind == 1 ? needPlanks(cnt) : g.kind == 2 ? needLogs(cnt) : need(g.item, cnt);
            if (!ok) return false;
        }
        for (Map.Entry<Rules.Ing, Integer> e : per.entrySet()) {
            Rules.Ing g = e.getKey();
            if (g.kind == 1) takeAny(true, e.getValue());
            else if (g.kind == 2) takeAny(false, e.getValue());
            else take(g.item, e.getValue());
        }
        steps.add(new CraftStep(sp, s -> s.is(it), crafts, path));
        give(it, crafts * sp.yield());
        return true;
    }
}
