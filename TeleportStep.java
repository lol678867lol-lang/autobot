package de.autobot;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** Teleportiert per Serverbefehl: /rtp eu, /rtp nether, /rtp end oder zurueck mit /home base. */
public final class TeleportStep implements Step {
    public enum Kind { EU, NETHER, END, HOME }

    private final Kind kind;
    private int age, tries, settle, sentAt;
    private BlockPos startPos;
    private boolean startedOverworld, fail;

    public TeleportStep(Kind kind) { this.kind = kind; }

    @Override
    public String name() {
        return switch (kind) {
            case EU -> "/rtp eu";
            case NETHER -> "/rtp nether";
            case END -> "/rtp end";
            case HOME -> "/home base";
        };
    }

    private String command() {
        return switch (kind) {
            case EU -> ServerCmds.RTP_EU;
            case NETHER -> ServerCmds.RTP_NETHER;
            case END -> ServerCmds.RTP_END;
            case HOME -> ServerCmds.HOME;
        };
    }

    @Override
    public void start() {
        var mc = Minecraft.getInstance();
        age = 0;
        tries = 0;
        settle = 0;
        sentAt = -1000;
        fail = false;
        if (mc.player != null && mc.level != null) {
            startPos = mc.player.blockPosition();
            startedOverworld = mc.level.dimension().equals(Level.OVERWORLD);
        }
    }

    private boolean arrived(Minecraft mc, LocalPlayer p) {
        var dim = mc.level.dimension();
        boolean over = dim.equals(Level.OVERWORLD);
        return switch (kind) {
            case NETHER -> dim.equals(Level.NETHER);
            case END -> dim.equals(Level.END);
            case EU -> over && (!startedOverworld || horizontal(p.blockPosition(), startPos) > 100);
            case HOME -> over && Marks.base != null && horizontal(p.blockPosition(), Marks.base) <= 15;
        };
    }

    private static double horizontal(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX(), dz = a.getZ() - b.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    @Override
    public boolean tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return false;
        age++;
        if (arrived(mc, p)) {
            if (settle == 0) Bot.cmd("cancel");
            return ++settle >= 60; // 3 Sekunden warten, bis die Chunks da sind
        }
        if (age < 5) return false;
        if (age - sentAt >= 260) {
            if (++tries > 5) {
                Bot.msg("§e" + name() + " hat nicht geklappt (Cooldown oder Befehl nicht erlaubt) - gebe auf.");
                fail = true;
                return true;
            }
            Bot.cmd("cancel");
            if (p.containerMenu != p.inventoryMenu) p.closeContainer();
            Bot.msg("Sende " + name() + " (Versuch " + tries + "/5) - bleibe stehen und warte.");
            ServerCmds.send(mc, command());
            sentAt = age;
        }
        return false;
    }

    @Override public boolean failed() { return fail; }

    @Override public void stop() { Bot.cmd("cancel"); }
}
