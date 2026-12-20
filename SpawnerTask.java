package de.autobot;

import baritone.api.BaritoneAPI;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Sammelt Spawner: sucht den naechsten passenden Spawner, wechselt auf die Silk-Touch-Spitzhacke,
 * baut ihn ab, sammelt ihn auf. Ist das Inventar voll, wird alles ausser Spawnern (und Werkzeug/Totem) gedroppt.
 */
public class SpawnerTask implements Task {
    private enum S { SEARCH, MINE, PICKUP, DROP }

    private static final Pattern ID = Pattern.compile("minecraft:([a-z0-9_]+)");

    private final Set<String> wanted; // leer = alle Typen
    private final String label;
    private final int count;          // 0 = unbegrenzt
    private final AreaScan scan = new AreaScan(st -> st.getBlock() == Blocks.SPAWNER ? 1 : 0, 40, 24);
    private final Pickup pickup = new Pickup(s -> s.is(Items.SPAWNER));
    private final Set<BlockPos> skipped = new HashSet<>();

    private S state;
    private BlockPos target;
    private int age, stateAge, retries, collected, spawnersBefore;
    private boolean noneMsg, pendingPickup, failed;

    public SpawnerTask(String label, Set<String> wanted, int count) {
        this.label = label;
        this.wanted = wanted;
        this.count = count;
    }

    @Override public String name() { return "Spawner sammeln: " + label + (count > 0 ? " x" + count : ""); }

    @Override
    public void start() {
        Bot.configure();
        BaritoneAPI.getSettings().preferSilkTouch.value = true;
        scan.reset();
        skipped.clear();
        age = 0;
        collected = 0;
        noneMsg = false;
        pendingPickup = false;
        failed = false;
        enter(S.SEARCH);
        Bot.cmd("explore");
    }

    private void enter(S s) {
        state = s;
        stateAge = 0;
    }

    @Override
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || mc.gameMode == null) return;
        age++;
        stateAge++;
        switch (state) {
            case SEARCH -> search(mc, p);
            case MINE -> mine(mc, p);
            case PICKUP -> {
                if (pickup.tick(mc)) {
                    boolean blocked = pickup.wasBlocked();
                    pickup.stop();
                    int now = countSpawners(p);
                    if (now <= spawnersBefore && !blocked) {
                        Bot.msg("§eKein Spawner-Item erhalten - der Spawner ist verloren gegangen.");
                    } else {
                        Bot.msg("Spawner im Inventar: " + now);
                    }
                    if (blocked) {
                        pendingPickup = true;
                        enter(S.DROP);
                    } else {
                        enter(S.SEARCH);
                        Bot.cmd("explore");
                    }
                }
            }
            case DROP -> drop(mc, p);
        }
    }

    // ---------- Suchen ----------

    private void search(Minecraft mc, LocalPlayer p) {
        if (Bot.inventoryFull(p)) {
            Bot.cmd("cancel");
            enter(S.DROP);
            return;
        }
        AreaScan.Result r = scan.step(mc);
        if (r != null) {
            BlockPos best = null;
            double bestD = Double.MAX_VALUE;
            for (BlockPos pos : r.hits()) {
                if (skipped.contains(pos) || !matches(mc, pos)) continue;
                double d = p.blockPosition().distSqr(pos);
                if (d < bestD) {
                    bestD = d;
                    best = pos;
                }
            }
            if (best != null) {
                if (silkSlot(p) < 0) {
                    Bot.msg("§cKeine Spitzhacke mit Behutsamkeit (Silk Touch) im Inventar - gestoppt, sonst geht der Spawner verloren.");
                    Bot.cmd("cancel");
                    failed = true;
                    return;
                }
                target = best;
                noneMsg = false;
                retries = 0;
                Bot.cmd("cancel");
                Bot.msg("§aSpawner gefunden (" + typeOf(mc, best) + ") bei " + Marks.fmt(best));
                startMining(mc, p);
                return;
            }
            if (!noneMsg) {
                Bot.msg("Kein passender Spawner in Reichweite - erkunde weiter...");
                noneMsg = true;
            }
        }
        if (age > 60 && state == S.SEARCH && !Bot.busy()) Bot.cmd("explore");
    }

    private boolean matches(Minecraft mc, BlockPos pos) {
        if (wanted.isEmpty()) return true;
        return wanted.contains(typeOf(mc, pos));
    }

    /** Liest den Mob-Typ aus den Blockdaten des Spawners (z.B. "zombie"). Leer = unbekannt. */
    private static String typeOf(Minecraft mc, BlockPos pos) {
        BlockEntity be = mc.level.getBlockEntity(pos);
        if (be == null) return "";
        String s = be.saveWithoutMetadata(mc.level.registryAccess()).toString();
        int from = Math.max(0, s.indexOf("SpawnData"));
        Matcher m = ID.matcher(s);
        return m.find(from) ? m.group(1) : "";
    }

    // ---------- Abbauen ----------

    private void startMining(Minecraft mc, LocalPlayer p) {
        equipSilk(mc, p);
        spawnersBefore = countSpawners(p);
        Bot.baritone().getBuilderProcess().clearArea(target, target);
        enter(S.MINE);
    }

    private void mine(Minecraft mc, LocalPlayer p) {
        if (!mc.level.getBlockState(target).is(Blocks.SPAWNER)) {
            collected++;
            Bot.msg("Spawner abgebaut (" + collected + (count > 0 ? "/" + count : "") + ")");
            pickup.start();
            enter(S.PICKUP);
            return;
        }
        // Silk-Touch-Spitzhacke in der Hand halten (Baritone wuerde sonst evtl. wechseln)
        if (stateAge % 10 == 0 && !hasSilk(p.getMainHandItem())) equipSilk(mc, p);
        if (stateAge > 100 && !Bot.busy()) {
            if (++retries > 4) {
                Bot.msg("§eSpawner nicht erreichbar - überspringe ihn.");
                skipped.add(target);
                enter(S.SEARCH);
                Bot.cmd("explore");
            } else {
                Bot.baritone().getBuilderProcess().clearArea(target, target);
                stateAge = 0;
            }
        }
    }

    // ---------- Silk Touch ----------

    static boolean hasSilk(ItemStack s) {
        if (s.isEmpty() || !s.is(ItemTags.PICKAXES) || Safety.durability(s) <= 0.05) return false;
        var ench = s.get(DataComponents.ENCHANTMENTS);
        return ench != null && ench.toString().contains("silk_touch");
    }

    /** Inventarplatz (0-35) einer brauchbaren Silk-Touch-Spitzhacke, sonst -1. */
    static int silkSlot(LocalPlayer p) {
        Inventory inv = p.getInventory();
        for (int i = 0; i < 36; i++) {
            if (hasSilk(inv.getItem(i))) return i;
        }
        return -1;
    }

    /** Holt die Silk-Touch-Spitzhacke in die Hand (aus dem Inventar in den aktiven Hotbar-Slot, falls noetig). */
    static void equipSilk(Minecraft mc, LocalPlayer p) {
        int slot = silkSlot(p);
        if (slot < 0) return;
        if (slot < 9) {
            p.getInventory().setSelectedSlot(slot);
        } else if (p.containerMenu == p.inventoryMenu && mc.gameMode != null) {
            int hotbar = p.getInventory().getSelectedSlot();
            mc.gameMode.handleInventoryMouseClick(p.inventoryMenu.containerId, slot, hotbar, ClickType.SWAP, p);
        }
    }

    // ---------- Inventar leeren ----------

    private static int countSpawners(LocalPlayer p) {
        int n = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.is(Items.SPAWNER)) n += s.getCount();
        }
        return n;
    }

    private static boolean keep(ItemStack s) {
        return s.is(Items.SPAWNER) || s.is(ItemTags.PICKAXES) || s.is(ItemTags.SWORDS)
                || s.is(Items.TOTEM_OF_UNDYING);
    }

    private void drop(Minecraft mc, LocalPlayer p) {
        if (p.containerMenu != p.inventoryMenu) return; // Inventar/Kiste offen - warten
        int dropped = 0;
        for (int i = 0; i < 36 && dropped < 3; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.isEmpty() || keep(s)) continue;
            int menuSlot = i < 9 ? 36 + i : i;
            mc.gameMode.handleInventoryMouseClick(p.inventoryMenu.containerId, menuSlot, 1, ClickType.THROW, p);
            dropped++;
        }
        if (dropped > 0) return;
        if (Bot.inventoryFull(p)) {
            Bot.msg("§cInventar ist nur noch mit Spawnern/Werkzeug voll - gestoppt.");
            failed = true;
            return;
        }
        Bot.msg("Inventar aufgeräumt (alles ausser Spawnern, Spitzhacken, Schwertern und Totems gedroppt).");
        if (pendingPickup) {
            pendingPickup = false;
            pickup.start();
            enter(S.PICKUP);
        } else {
            enter(S.SEARCH);
            Bot.cmd("explore");
        }
    }

    @Override public boolean done() { return failed || (count > 0 && collected >= count && state != S.PICKUP); }

    @Override public void stop() { Bot.cmd("cancel"); }
}
