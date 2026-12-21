package de.autobot;

import net.minecraft.client.KeyMapping;

/** Aktuelle Tastenbelegung als Text fuer Menues und Chat-Meldungen (richtet sich nach den Minecraft-Steuerungs-Einstellungen). */
public final class Keys {
    private Keys() {}

    private static String name(KeyMapping k) {
        try {
            return k == null ? "?" : k.getTranslatedKeyMessage().getString();
        } catch (Throwable t) {
            return "?";
        }
    }

    public static String stop() { return name(AutoBotClient.STOP); }

    public static String mark() { return name(AutoBotClient.MARK); }

    public static String pause() { return name(AutoBotClient.PAUSE); }

    public static String menu() { return name(AutoBotClient.MENU); }
}
