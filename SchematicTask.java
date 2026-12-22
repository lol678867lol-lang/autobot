package de.autobot;

import baritone.api.BaritoneAPI;
import baritone.api.pathing.goals.GoalNear;
import baritone.api.schematic.IStaticSchematic;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * Baut eine Schematic mit Baritone und kuemmert sich um alles drumherum:
 * Werkzeuge besorgen, fehlendes Material selbst abbauen/craften/schmelzen, Festhaengen loesen,
 * und am Ende pruefen, ob wirklich alles steht (nicht einfach "fertig" melden, wenn Baritone pausiert).
 */
public class SchematicTask implements Task {
    private enum S { TOOLS, BUILD, SUPPLY, VERIFY, GUARD, DONE }

    /** Nach dem Bau stehen bleiben und Schaeden (z.B. Creeper) laufend reparieren. */
    public static boolean guardAfter = false;

    private final String label;
    private final File file;          // null = Litematica-Platzierung
    private final BlockPos origin;
    private final boolean gatherMats, gatherTools;
    private int litIdx;
    private boolean farmOnly, listOnly;
    private boolean storageScanned, withdrawTried, finalDeposit, pendingDeposit, curStorage;
    private int depositLoops, throwTries;

    private IStaticSchematic schem;
    private int cells;
    private int[] cx, cy, cz, cw;
    private Block[] cb;
    private BlockState[] cs;
    private Item[] ci;

    private S state = S.DONE;
    private final Set<Item> ignored = new HashSet<>();
    private final Map<Item, Integer> fails = new HashMap<>();
    private int age, idle, stuck, buildAge, restarts, verifyRuns, emptySupply, nudgeT;
    private long lastSig;
    private boolean pausedMsg;

    // Teilschritte (Werkzeuge / Material)
    private final List<String> toolQueue = new ArrayList<>();
    private List<Step> cur;
    private int curIdx;
    private Item curItem;
    private boolean curIsTool;

    public SchematicTask(String label, File file, BlockPos origin, boolean gatherMats, boolean gatherTools) {
        this.label = label;
        this.file = file;
        this.origin = origin;
        this.gatherMats = gatherMats;
        this.gatherTools = gatherTools;
    }

    /** Nur Material besorgen und im Lager einlagern - nicht bauen. */
    public SchematicTask farmOnly(boolean v) {
        this.farmOnly = v;
        return this;
    }

    /** Nur die Materialliste in den Chat schreiben. */
    public SchematicTask listOnly(boolean v) {
        this.listOnly = v;
        return this;
    }

    private boolean useStore() { return gatherMats && Marks.base != null; }

    /** Welche Litematica-Platzierung (0 = erste) gebaut wird. */
    public SchematicTask litematicaIndex(int idx) {
        this.litIdx = Math.max(0, idx);
        return this;
    }

    @Override public String name() { return "Bauen: " + label; }

    // ---------- Start ----------

    @Override
    public void start() {
        Bot.configure();
        applySettings();
        age = 0;
        restarts = 0;
        verifyRuns = 0;
        emptySupply = 0;
        ignored.clear();
        fails.clear();
        cur = null;
        pausedMsg = false;
        schem = null;
        cells = 0;
        storageScanned = false;
        withdrawTried = false;
        finalDeposit = false;
        pendingDeposit = false;
        curStorage = false;
        depositLoops = 0;
        throwTries = 0;
        if (file != null) load();
        if (schem != null && cells > 0) printList();
        if (listOnly) {
            state = S.DONE;
            return;
        }
        if (farmOnly && (Marks.base == null || schem == null || cells == 0)) {
            Bot.msg("§eFür 'Material farmen' brauche ich eine gesetzte Basis und eine lesbare Schematic aus dem Ordner.");
            state = S.DONE;
            return;
        }
        toolQueue.clear();
        if (gatherTools) {
            toolQueue.addAll(Rules.toolOrder());
            prioritizeDirectTools(Minecraft.getInstance().player);
        }
        if (gatherTools) {
            state = S.TOOLS;
            Bot.msg("Zuerst Werkzeuge besorgen (Holz, Stein, Eisen, Diamant), danach geht es weiter.");
        } else {
            afterTools();
        }
    }

    /** Nach den Werkzeugen: mit Lager erst Material holen/besorgen, sonst direkt bauen. */
    private void afterTools() {
        if (farmOnly || (gatherMats && schem != null && cells > 0)) {
            enterSupply(Minecraft.getInstance(), Minecraft.getInstance().player);
        } else {
            startBuild();
        }
    }

    private static String stacks(int n) {
        return n >= 64 ? n + " (" + (n / 64) + " Stacks + " + (n % 64) + ")" : String.valueOf(n);
    }

    private void printList() {
        Map<Item, Integer> tot = new HashMap<>();
        long sum = 0;
        for (int i = 0; i < cells; i++) {
            tot.merge(ci[i], cw[i], Integer::sum);
            sum += cw[i];
        }
        List<Map.Entry<Item, Integer>> l = new ArrayList<>(tot.entrySet());
        l.sort((a, c) -> Integer.compare(c.getValue(), a.getValue()));
        int lines = (listOnly || farmOnly) ? 45 : 8;
        Bot.msg("Materialliste (" + l.size() + " Arten, " + sum + " Blöcke):");
        for (int i = 0; i < Math.min(lines, l.size()); i++) {
            Bot.msg("  " + stacks(l.get(i).getValue()) + "x " + Rules.path(l.get(i).getKey()));
        }
        if (l.size() > lines) Bot.msg("  ... und " + (l.size() - lines) + " weitere Arten");
    }

    /** Alles abschalten, was Ausrichtungen veraendern/ignorieren wuerde: Observer, Treppen usw. bleiben wie in der Schematic. */
    private void applySettings() {
        var s = BaritoneAPI.getSettings();
        s.buildIgnoreDirection.value = false;
        s.buildIgnoreExisting.value = false;
        s.okIfWater.value = false;                 // Wasser im Baubereich wird entfernt (Block reinsetzen und wieder abbauen)
        s.allowPlaceInFluidsSource.value = true;
        s.allowPlaceInFluidsFlow.value = true;
        s.buildIgnoreProperties.value = new ArrayList<String>();
        s.buildSkipBlocks.value = new ArrayList<Block>();
        s.buildSchematicRotation.value = Rotation.NONE;
        s.buildSchematicMirror.value = Mirror.NONE;
        s.schematicOrientationX.value = false;
        s.schematicOrientationY.value = false;
        s.schematicOrientationZ.value = false;
        s.buildInLayers.value = false;
        s.buildRepeat.value = new net.minecraft.core.Vec3i(0, 0, 0);
    }

    private void load() {
        try {
            var fmt = BaritoneAPI.getProvider().getSchematicSystem().getByFile(file);
            if (fmt.isEmpty()) {
                Bot.msg("§eDateiformat nicht erkannt - ich baue ohne Materialplanung.");
                return;
            }
            try (InputStream in = new FileInputStream(file)) {
                schem = fmt.get().parse(in);
            }
        } catch (Throwable e) {
            Bot.msg("§eSchematic konnte ich nicht selbst lesen (" + e + ") - ich baue ohne Materialplanung.");
            schem = null;
            return;
        }
        int w = schem.widthX(), h = schem.heightY(), l = schem.lengthZ();
        long total = (long) w * h * l;
        if (total > 6_000_000L) {
            Bot.msg("§eSchematic sehr groß (" + total + " Blöcke) - ohne Materialplanung.");
            schem = null;
            return;
        }
        int cap = (int) total;
        cx = new int[cap];
        cy = new int[cap];
        cz = new int[cap];
        cw = new int[cap];
        cb = new Block[cap];
        cs = new BlockState[cap];
        ci = new Item[cap];
        int n = 0;
        for (int y = 0; y < h; y++) {
            for (int z = 0; z < l; z++) {
                for (int x = 0; x < w; x++) {
                    BlockState st = schem.getDirect(x, y, z);
                    if (st == null || st.isAir()) continue;
                    Item it = itemFor(st);
                    if (it == null) continue;
                    int weight = 1;
                    if (st.getBlock() instanceof SlabBlock && st.getValue(SlabBlock.TYPE) == SlabType.DOUBLE) weight = 2;
                    cx[n] = x;
                    cy[n] = y;
                    cz[n] = z;
                    cw[n] = weight;
                    cb[n] = st.getBlock();
                    cs[n] = st;
                    ci[n] = it;
                    n++;
                }
            }
        }
        cells = n;
        Bot.msg("Schematic gelesen: " + w + "x" + h + "x" + l + ", " + n + " Blöcke zu setzen.");
    }

    /** Welches Item braucht man fuer diesen Block (null = nicht noetig, z.B. Wasser oder obere Tuerhaelfte). */
    private static Item itemFor(BlockState st) {
        Block b = st.getBlock();
        if (st.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && st.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) return null;
        if (st.hasProperty(BlockStateProperties.BED_PART) && st.getValue(BlockStateProperties.BED_PART) == BedPart.HEAD) return null;
        if (b == Blocks.GRASS_BLOCK || b == Blocks.DIRT_PATH || b == Blocks.FARMLAND || b == Blocks.PODZOL || b == Blocks.MYCELIUM) return Items.DIRT;
        Item it = b.asItem();
        return it == Items.AIR ? null : it;
    }

    private static boolean sameBlock(Block a, Block b) {
        if (a == b) return true;
        return dirtLike(a) && dirtLike(b);
    }

    private static boolean dirtLike(Block b) {
        return b == Blocks.DIRT || b == Blocks.GRASS_BLOCK || b == Blocks.DIRT_PATH || b == Blocks.FARMLAND
                || b == Blocks.PODZOL || b == Blocks.MYCELIUM || b == Blocks.COARSE_DIRT;
    }

    // ---------- Bauen starten ----------

    private void startBuild() {
        if (ensureThrowaway(Minecraft.getInstance(), Minecraft.getInstance().player)) return;
        state = S.BUILD;
        buildAge = 0;
        idle = 0;
        stuck = 0;
        nudgeT = 0;
        lastSig = Long.MIN_VALUE;
        pausedMsg = false;
        Bot.cmd("cancel");
        applySettings();
        var b = Bot.baritone().getBuilderProcess();
        if (file != null) {
            if (!b.build(file.getName(), file, origin)) {
                Bot.msg("§cSchematic konnte nicht geladen werden: " + file.getName()
                        + " (Format nicht lesbar? Dann in Litematica neu speichern oder als .schem/.nbt exportieren)");
                state = S.DONE;
            }
        } else {
            try {
                b.buildOpenLitematic(litIdx);
            } catch (Throwable e) {
                Bot.msg("§cLitematica-Platzierung #" + (litIdx + 1) + " konnte nicht geladen werden (Litematica installiert und Schematic geladen?): " + e);
                state = S.DONE;
                return;
            }
        }
        if (b.isPaused()) b.resume();
        // fehlende, nicht beschaffbare Bloecke ueberspringen
        updateSkip();
    }

    /** Baritone braucht Wegwerf-Bloecke (Cobble/Dirt) zum Bruecken- und Hochbauen: mindestens 64 dabeihaben. */
    private boolean ensureThrowaway(Minecraft mc, LocalPlayer p) {
        if (p == null || !gatherMats || farmOnly || listOnly || throwTries >= 3) return false;
        int cobble = Inv.count(p, Items.COBBLESTONE);
        int have = cobble + Inv.count(p, Items.DIRT);
        if (have >= 64) return false;
        throwTries++;
        List<Step> plan = Planner.plan(p, Items.COBBLESTONE, cobble + 64 - have);
        if (plan == null || plan.isEmpty()) {
            throwTries = 3;
            return false;
        }
        Bot.msg("Besorge Wegwerf-Blöcke (Cobblestone) für Brücken und Gerüste...");
        state = S.SUPPLY;
        curItem = Items.COBBLESTONE;
        curIsTool = false;
        beginSteps(plan);
        return true;
    }

    private void updateSkip() {
        List<Block> l = new ArrayList<>();
        for (Item it : ignored) {
            Block bl = Block.byItem(it);
            if (bl != Blocks.AIR) l.add(bl);
        }
        BaritoneAPI.getSettings().buildSkipBlocks.value = l;
    }

    // ---------- Tick ----------

    @Override
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return;
        age++;
        switch (state) {
            case TOOLS -> tickTools(mc, p);
            case BUILD -> tickBuild(mc, p);
            case SUPPLY -> tickSupply(mc, p);
            case VERIFY -> verify(mc, p);
            case GUARD -> tickGuard(mc, p);
            case DONE -> {}
        }
    }

    // ----- Werkzeuge -----

    private boolean hasTier(LocalPlayer p, String toolPath) {
        String[] tiers = {"wooden_", "stone_", "iron_", "diamond_", "netherite_"};
        int idx = -1;
        for (int i = 0; i < tiers.length; i++) {
            if (toolPath.startsWith(tiers[i])) idx = i;
        }
        if (idx < 0) return false;
        String kind = toolPath.substring(tiers[idx].length());
        for (int t = idx; t < tiers.length; t++) {
            Item it = Rules.item(tiers[t] + kind);
            if (it == null) continue;
            if (Inv.count(p, s -> s.is(it) && Safety.durability(s) > 0.05) > 0) return true;
        }
        return false;
    }

    private void tickTools(Minecraft mc, LocalPlayer p) {
        if (cur != null) {
            int r = runSteps(mc);
            if (r == 0) return;
            if (r == 2) {
                Bot.msg("§eWerkzeug '" + Rules.path(curItem) + "' hat nicht geklappt - weiter mit dem Nächsten.");
                if (Rules.path(curItem).startsWith("diamond_")) toolQueue.removeIf(t -> t.startsWith("diamond_")); // keine Diamanten gefunden
            }
            else Bot.msg("Werkzeug fertig: " + Rules.path(curItem));
            cur = null;
            return;
        }
        while (!toolQueue.isEmpty()) {
            String path = toolQueue.remove(0);
            Item it = Rules.item(path);
            if (it == null || hasTier(p, path)) continue;
            List<Step> plan = Planner.plan(p, it, 1);
            if (plan == null) {
                Bot.msg("§eKann " + path + " nicht selbst herstellen - übersprungen.");
                continue;
            }
            curItem = it;
            curIsTool = true;
            Bot.msg("Besorge: " + path);
            beginSteps(plan);
            return;
        }
        Bot.msg("Werkzeuge fertig.");
        afterTools();
    }

    // ----- Bauen -----

    private void tickBuild(Minecraft mc, LocalPlayer p) {
        var b = Bot.baritone().getBuilderProcess();
        buildAge++;

        if (nudgeT > 0) {
            nudgeT--;
            if (nudgeT == 0 || (nudgeT < 40 && !Bot.busy())) {
                nudgeT = 0;
                startBuild();
            }
            return;
        }
        if (buildAge < 30) return;

        // Baritone hat pausiert = es kann nicht weiter (meist fehlt Material)
        if (b.isPaused()) {
            if (schem != null && gatherMats && cells > 0) {
                Bot.msg("Baritone pausiert - prüfe, welches Material fehlt...");
                enterSupply(mc, p);
            } else if (!pausedMsg) {
                pausedMsg = true;
                Bot.msg("§eBaritone hat pausiert (vermutlich fehlt Material). Lege die fehlenden Blöcke ins Inventar und starte 'Aus Litematica bauen' nochmal - er macht dann genau dort weiter, wo etwas fehlt.");
                state = S.DONE;
            }
            return;
        }

        if (!b.isActive()) {
            if (++idle >= 20) {
                state = S.VERIFY;
            }
            return;
        }
        idle = 0;

        // Festhaengen erkennen (z.B. "will Block setzen, auf dem ich stehe")
        if (buildAge % 20 == 0) {
            long sig = p.blockPosition().asLong() * 31L + Inv.count(p, s -> s.getItem() instanceof BlockItem);
            if (sig == lastSig) stuck += 20; else stuck = 0;
            lastSig = sig;
            if (stuck >= 300) {
                stuck = 0;
                restarts++;
                if (restarts > 40) {
                    Bot.msg("§eIch hänge zu oft fest - abgebrochen.");
                    state = S.DONE;
                    Bot.cmd("cancel");
                    return;
                }
                nudge(p);
            }
        }
    }

    /** Hat man schon Eisen/Diamanten im Inventar, werden diese Werkzeuge zuerst und direkt gecraftet. */
    private void prioritizeDirectTools(LocalPlayer p) {
        if (p == null) return;
        Map<String, Integer> left = new HashMap<>();
        left.put("diamond_", Inv.count(p, Items.DIAMOND));
        left.put("iron_", Inv.count(p, Items.IRON_INGOT));
        String[][] kinds = {{"pickaxe", "3"}, {"sword", "2"}, {"axe", "3"}, {"shovel", "1"}};
        List<String> first = new ArrayList<>();
        for (String tier : new String[] {"diamond_", "iron_"}) {
            for (String[] k : kinds) {
                String path = tier + k[0];
                int cost = Integer.parseInt(k[1]);
                if (hasTier(p, path) || left.get(tier) < cost) continue;
                left.merge(tier, -cost, Integer::sum);
                first.add(path);
            }
        }
        if (first.isEmpty()) return;
        toolQueue.removeAll(first);
        toolQueue.addAll(0, first);
        Bot.msg("Eisen/Diamanten im Inventar - baue direkt: " + String.join(", ", first));
    }

    private void nudge(LocalPlayer p) {
        int[][] dirs = {{3, 0}, {0, 3}, {-3, 0}, {0, -3}};
        int[] d = dirs[restarts % 4];
        Bot.msg("Hänge fest - gehe kurz zur Seite und baue dann weiter.");
        Bot.cmd("cancel");
        Bot.baritone().getCustomGoalProcess().setGoalAndPath(new GoalNear(p.blockPosition().offset(d[0], 0, d[1]), 1));
        nudgeT = 80;
    }

    // ----- Material -----

    private Map<Item, Integer> missing(Minecraft mc, LocalPlayer p) {
        Map<Item, Integer> need = new HashMap<>();
        var lvl = mc.level;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int i = 0; i < cells; i++) {
            Item it = ci[i];
            if (ignored.contains(it)) continue;
            m.set(origin.getX() + cx[i], origin.getY() + cy[i], origin.getZ() + cz[i]);
            if (lvl.hasChunkAt(m) && sameBlock(lvl.getBlockState(m).getBlock(), cb[i])) continue;
            need.merge(it, cw[i], Integer::sum);
        }
        List<Map.Entry<Item, Integer>> list = new ArrayList<>();
        for (Map.Entry<Item, Integer> e : need.entrySet()) {
            int have = Inv.count(p, e.getKey()) + (farmOnly ? Storage.count(e.getKey()) : 0);
            if (have < e.getValue()) list.add(Map.entry(e.getKey(), e.getValue() - have));
        }
        list.sort((a, c) -> Integer.compare(c.getValue(), a.getValue()));
        Map<Item, Integer> out = new LinkedHashMap<>();
        for (Map.Entry<Item, Integer> e : list) out.put(e.getKey(), e.getValue());
        return out;
    }

    private void enterSupply(Minecraft mc, LocalPlayer p) {
        state = S.SUPPLY;
        cur = null;
        withdrawTried = false;
        Bot.cmd("cancel");
    }

    private void beginStorage(Step st) {
        curStorage = true;
        curItem = null;
        beginSteps(new ArrayList<>(List.of(st)));
    }

    private void tickSupply(Minecraft mc, LocalPlayer p) {
        if (cur != null) {
            Step first = cur.isEmpty() ? null : cur.get(0);
            int r = runSteps(mc);
            if (r == 0) return;
            if (curStorage) {
                curStorage = false;
                cur = null;
                if (r == 2) Bot.msg("§eLager-Zugriff hat nicht ganz geklappt.");
                if (farmOnly && first instanceof StorageStep ss && ss.wasFull()) {
                    Bot.msg("§eDas Lager ist voll - ich höre auf. Stelle weitere Kisten in der Basis auf.");
                    state = S.DONE;
                }
                return;
            }
            if (r == 2) {
                int f = fails.merge(curItem, 1, Integer::sum);
                Bot.msg("§eBeschaffung von " + Rules.path(curItem) + " hat nicht geklappt (" + f + "/2).");
                if (f >= 2) {
                    ignored.add(curItem);
                    Bot.msg("§e" + Rules.path(curItem) + " wird beim Bauen übersprungen.");
                }
            } else if (farmOnly) {
                pendingDeposit = true;
            }
            cur = null;
            return;
        }
        boolean store = useStore();
        if (store && !Storage.scanned && !storageScanned) {
            storageScanned = true;
            Bot.msg("Lese das Lager an der Basis...");
            beginStorage(StorageStep.scan());
            return;
        }
        if (farmOnly && pendingDeposit) {
            pendingDeposit = false;
            beginStorage(StorageStep.deposit());
            return;
        }
        Map<Item, Integer> miss = missing(mc, p);
        if (store && !farmOnly && !miss.isEmpty() && !withdrawTried) {
            withdrawTried = true;
            Map<Item, Integer> want = new HashMap<>();
            for (Map.Entry<Item, Integer> e : miss.entrySet()) {
                int inStore = Storage.count(e.getKey());
                if (inStore > 0) want.put(e.getKey(), Math.min(inStore, e.getValue()));
            }
            if (!want.isEmpty()) {
                Bot.msg("Hole Material aus dem Lager...");
                beginStorage(StorageStep.withdraw(want));
                return;
            }
        }
        if (miss.isEmpty() || Inv.freeSlots(p) < 5) {
            if (farmOnly) {
                if (miss.isEmpty()) {
                    if (!finalDeposit) {
                        finalDeposit = true;
                        beginStorage(StorageStep.deposit());
                        return;
                    }
                    Bot.msg("§aAlle Materialien liegen im Lager (oder sind übersprungen).");
                    state = S.DONE;
                    return;
                }
                if (++depositLoops > 8) {
                    Bot.msg("§eInventar bleibt voll, obwohl ich einlagere - ich höre auf.");
                    state = S.DONE;
                    return;
                }
                beginStorage(StorageStep.deposit());
                return;
            }
            if (miss.isEmpty()) {
                if (++emptySupply > 3) {
                    Bot.msg("§eBaritone pausiert, aber mir fehlt kein Material. Prüfe, ob alles steht...");
                    state = S.VERIFY;
                    return;
                }
            }
            restarts++;
            if (restarts > 60) {
                state = S.DONE;
                Bot.msg("§eZu viele Durchläufe - abgebrochen.");
                return;
            }
            startBuild();
            return;
        }
        for (Map.Entry<Item, Integer> e : miss.entrySet()) {
            Item it = e.getKey();
            if (ignored.contains(it)) continue;
            int amount = Math.min(e.getValue(), 192);
            List<Step> plan = Planner.plan(p, it, amount);
            if (plan == null) {
                if (Rules.netherOnly(Rules.path(it)) && Marks.portal == null) {
                    Bot.msg("§e" + Rules.path(it) + " gibt es nur im Nether - markiere im Basis-Menü ein Nether-Portal, dann hole ich es.");
                }
                Bot.msg("§eKann " + Rules.path(it) + " nicht selbst beschaffen (fehlt: " + e.getValue()
                        + ") - wird übersprungen. Lege es selbst ins Inventar oder ins Lager, wenn du es drin haben willst.");
                ignored.add(it);
                updateSkip();
                continue;
            }
            curItem = it;
            curIsTool = false;
            Bot.msg("Besorge " + amount + "x " + Rules.path(it) + " (fehlt insgesamt " + e.getValue() + ")");
            beginSteps(plan);
            return;
        }
        // alles Fehlende ist uebersprungen
        updateSkip();
        if (farmOnly) {
            state = S.DONE;
            Bot.msg("Fertig - der Rest ist nicht beschaffbar.");
        } else {
            startBuild();
        }
    }

    // ----- Schritte ausfuehren -----

    private void beginSteps(List<Step> plan) {
        cur = plan;
        curIdx = 0;
        if (!plan.isEmpty()) {
            Bot.msg("  Schritt 1/" + plan.size() + ": " + plan.get(0).name());
            plan.get(0).start();
        }
    }

    /** 0 = laeuft, 1 = alles fertig, 2 = ein Schritt ist gescheitert. */
    private int runSteps(Minecraft mc) {
        if (cur.isEmpty() || curIdx >= cur.size()) return 1;
        Step s = cur.get(curIdx);
        if (!s.tick(mc)) return 0;
        if (s.failed()) {
            s.stop();
            return 2;
        }
        curIdx++;
        if (curIdx >= cur.size()) return 1;
        Step n = cur.get(curIdx);
        Bot.msg("  Schritt " + (curIdx + 1) + "/" + cur.size() + ": " + n.name());
        n.start();
        return 0;
    }

    // ----- Pruefen -----

    private void verify(Minecraft mc, LocalPlayer p) {
        if (schem == null || cells == 0) {
            Bot.msg("Baritone ist fertig. (Ohne eigene Prüfung, weil ich die Datei nicht selbst lesen konnte.)");
            state = S.DONE;
            return;
        }
        var lvl = mc.level;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int wrong = 0, wrongState = 0, skippedUnloaded = 0, ign = 0;
        BlockPos firstWrong = null;
        for (int i = 0; i < cells; i++) {
            if (ignored.contains(ci[i])) {
                ign++;
                continue;
            }
            m.set(origin.getX() + cx[i], origin.getY() + cy[i], origin.getZ() + cz[i]);
            if (!lvl.hasChunkAt(m)) {
                skippedUnloaded++;
                continue;
            }
            BlockState w = lvl.getBlockState(m);
            if (!sameBlock(w.getBlock(), cb[i])) {
                wrong++;
                if (firstWrong == null) firstWrong = m.immutable();
            } else if (w.getBlock() == cb[i] && !w.equals(cs[i])) {
                wrongState++;
            }
        }
        // Wasser/Lava, wo Luft sein soll (Baubereich muss trocken sein)
        int wet = 0;
        int sw = schem.widthX(), sh = schem.heightY(), sl = schem.lengthZ();
        for (int y = 0; y < sh; y++) {
            for (int z = 0; z < sl; z++) {
                for (int x = 0; x < sw; x++) {
                    BlockState des = schem.getDirect(x, y, z);
                    if (des != null && !des.isAir()) continue;
                    m.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
                    if (!lvl.hasChunkAt(m)) continue;
                    if (!lvl.getBlockState(m).getFluidState().isEmpty()) {
                        wet++;
                        if (firstWrong == null) firstWrong = m.immutable();
                    }
                }
            }
        }
        wrong += wet;
        verifyRuns++;
        if (wrong == 0) {
            String extra = "";
            if (wrongState > 0) extra += " " + wrongState + " Blöcke haben eine andere Ausrichtung/Eigenschaft als geplant (z.B. Observer/Treppen).";
            if (ign > 0) extra += " " + ign + " Blöcke wurden übersprungen (Material nicht beschaffbar).";
            if (skippedUnloaded > 0) extra += " " + skippedUnloaded + " Blöcke liegen in nicht geladenen Chunks.";
            Bot.msg("§aSchematic fertig geprüft - alles steht." + extra);
            if (guardAfter) {
                Bot.msg("Ich bleibe hier und repariere Schäden (z.B. durch Creeper). Beenden mit der Stopp-Taste (" + Keys.stop() + ").");
                state = S.GUARD;
            } else {
                state = S.DONE;
            }
            return;
        }
        if (verifyRuns >= 5) {
            Bot.msg("§eNach " + verifyRuns + " Versuchen fehlen noch " + wrong + " Blöcke (erster bei " + Marks.fmt(firstWrong)
                    + "; davon " + wet + " mit Wasser/Lava im Baubereich). Vermutlich nicht erreichbar oder Material nicht beschaffbar.");
            state = S.DONE;
            return;
        }
        Bot.msg("Es fehlen noch " + wrong + " Blöcke - mache weiter (Versuch " + verifyRuns + ").");
        emptySupply = 0;
        if (gatherMats && !missing(mc, p).isEmpty()) {
            enterSupply(mc, p);
        } else {
            startBuild();
        }
    }

    private int countWrong(Minecraft mc) {
        var lvl = mc.level;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int wrong = 0;
        for (int i = 0; i < cells; i++) {
            if (ignored.contains(ci[i])) continue;
            m.set(origin.getX() + cx[i], origin.getY() + cy[i], origin.getZ() + cz[i]);
            if (lvl.hasChunkAt(m) && !sameBlock(lvl.getBlockState(m).getBlock(), cb[i])) wrong++;
        }
        return wrong;
    }

    private void tickGuard(Minecraft mc, LocalPlayer p) {
        if (age % 100 != 0 || schem == null || cells == 0) return;
        int wrong = countWrong(mc);
        if (wrong <= 0) return;
        Bot.msg("§eSchaden entdeckt: " + wrong + " Blöcke fehlen - ich repariere.");
        verifyRuns = 0;
        emptySupply = 0;
        restarts = 0;
        if (gatherMats && !missing(mc, p).isEmpty()) enterSupply(mc, p);
        else startBuild();
    }

    @Override
    public String detail() {
        if (cur != null && curIdx < cur.size()) return cur.get(curIdx).name();
        return switch (state) {
            case BUILD -> nudgeT > 0 ? "weiche aus" : "baue";
            case VERIFY -> "prüfe";
            case GUARD -> "bewache den Bau";
            case TOOLS, SUPPLY -> "plane";
            case DONE -> null;
        };
    }

    @Override public boolean done() { return state == S.DONE; }

    @Override
    public void stop() {
        if (cur != null && curIdx < cur.size()) cur.get(curIdx).stop();
        Bot.cmd("cancel");
        try {
            var b = Bot.baritone().getBuilderProcess();
            if (b.isPaused()) b.resume();
        } catch (Throwable ignoredEx) {
            // egal
        }
    }
}
