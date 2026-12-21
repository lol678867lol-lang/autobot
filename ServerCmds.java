package de.autobot;

import net.minecraft.client.Minecraft;

/** Serverbefehle: erkennt, ob /rtp, /home und /sethome existieren, und sendet sie. */
public final class ServerCmds {
    private ServerCmds() {}

    /** Master-Schalter: /rtp und /home ueberhaupt benutzen. */
    public static boolean useRtp = true;
    /** /sethome base wurde auf diesem Server gesendet. */
    public static boolean homeSet;

    public static final String RTP_EU = "rtp eu";
    public static final String RTP_NETHER = "rtp nether";
    public static final String RTP_END = "rtp end";
    public static final String HOME = "home base";
    public static final String SETHOME = "sethome base";

    /** Kennt der Server diesen Befehl? (Der Server schickt dem Spieler seine Befehlsliste.) */
    public static boolean has(Minecraft mc, String name) {
        try {
            var c = mc.getConnection();
            return c != null && c.getCommands().getRoot().getChild(name) != null;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Alles da, damit der Bot per /rtp wegteleportieren und per /home base zurueckkommen kann. */
    public static boolean rtpUsable(Minecraft mc) {
        return useRtp && homeSet && Marks.base != null && has(mc, "rtp") && has(mc, "home");
    }

    public static void send(Minecraft mc, String cmd) {
        var c = mc.getConnection();
        if (c != null) c.sendCommand(cmd);
    }

    public static String report(Minecraft mc) {
        return "Server-Befehle: /rtp " + (has(mc, "rtp") ? "ja" : "nein")
                + ", /home " + (has(mc, "home") ? "ja" : "nein")
                + ", /sethome " + (has(mc, "sethome") ? "ja" : "nein");
    }
}
