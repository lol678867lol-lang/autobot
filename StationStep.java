package de.autobot;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

/**
 * Grundgeruest fuer Schritte an einer Werkbank oder einem Ofen: sucht eine in der Naehe, setzt sonst eine
 * aus dem Inventar, oeffnet sie, arbeitet und nimmt selbst gesetzte Stationen danach wieder mit.
 * Ohne Station (block == null) wird das Spieler-Inventar (2x2-Raster) benutzt.
 */
abstract class StationStep implements Step {
    private enum Ph { FIND, OPEN, WORK, RECLAIM }

    private final Block block;
    private final Item blockItem;
    protected AbstractContainerMenu menu;
    protected boolean fail;

    private Ph ph;
    private BlockPos pos;
    private boolean placed;
    private int age, delay, tries, wait;
    private Pickup pickup;

    protected StationStep(Block block, Item blockItem) {
        this.block = block;
        this.blockItem = blockItem;
    }

    protected abstract boolean menuOpen(LocalPlayer p);

    /** true = Arbeit beendet (auch bei Fehler, dann fail = true setzen). */
    protected abstract boolean work(Minecraft mc, LocalPlayer p);

    protected void reset() {}

    protected int maxAge() { return 3000; }

    @Override
    public void start() {
        ph = block == null ? Ph.WORK : Ph.FIND;
        menu = null;
        pos = null;
        placed = false;
        age = 0;
        delay = 0;
        tries = 0;
        wait = 0;
        pickup = null;
        fail = false;
        reset();
    }

    @Override
    public boolean tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null || mc.gameMode == null || mc.level == null) return false;
        if (++age > maxAge()) {
            fail = true;
            finishUp(p);
            return true;
        }
        if (delay > 0) {
            delay--;
            return false;
        }
        switch (ph) {
            case FIND -> {
                BlockPos t = Inv.findBlock(mc, p, block, 3);
                Bot.cmd("cancel");
                if (t != null) {
                    pos = t;
                    ph = Ph.OPEN;
                    tries = 0;
                    return false;
                }
                if (Inv.count(p, blockItem) == 0) {
                    Bot.msg("§eKeine " + Rules.path(blockItem) + " zum Aufstellen vorhanden.");
                    fail = true;
                    return true;
                }
                BlockPos np = Inv.placeNear(mc, p, s -> s.is(blockItem));
                delay = 10;
                if (np == null) {
                    if (++tries > 15) {
                        fail = true;
                        return true;
                    }
                    return false;
                }
                pos = np;
                placed = true;
                ph = Ph.OPEN;
                tries = 0;
            }
            case OPEN -> {
                if (menuOpen(p)) {
                    menu = p.containerMenu;
                    ph = Ph.WORK;
                    return false;
                }
                if (!mc.level.getBlockState(pos).is(block)) {
                    delay = 5;
                    if (++tries > 20) {
                        fail = true;
                        return true;
                    }
                    return false;
                }
                if (++tries > 12) {
                    fail = true;
                    finishUp(p);
                    ph = placed ? Ph.RECLAIM : Ph.OPEN;
                    return !placed;
                }
                Inv.useBlock(mc, p, pos);
                delay = 12;
            }
            case WORK -> {
                if (menu == null) menu = p.inventoryMenu;
                if (work(mc, p)) {
                    if (block != null) p.closeContainer();
                    if (placed) {
                        ph = Ph.RECLAIM;
                        wait = 0;
                        delay = 4;
                    } else {
                        return true;
                    }
                }
            }
            case RECLAIM -> {
                if (wait == 0) {
                    Bot.cmd("cancel");
                    Bot.baritone().getBuilderProcess().clearArea(pos, pos);
                }
                wait++;
                if (!mc.level.getBlockState(pos).is(block)) {
                    if (pickup == null) {
                        pickup = new Pickup(s -> true).quick();
                        pickup.start();
                    }
                    if (pickup.tick(mc)) {
                        pickup.stop();
                        return true;
                    }
                } else if (wait > 200) {
                    return true;
                }
            }
        }
        return false;
    }

    private void finishUp(LocalPlayer p) {
        if (block != null && p.containerMenu != p.inventoryMenu) p.closeContainer();
    }

    @Override public boolean failed() { return fail; }

    @Override
    public void stop() {
        var p = Minecraft.getInstance().player;
        if (p != null) finishUp(p);
        if (pickup != null) pickup.stop();
        Bot.cmd("cancel");
    }
}
