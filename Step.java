package de.autobot;

import net.minecraft.client.Minecraft;

/** Ein kleiner Arbeitsschritt bei der Materialbeschaffung (abbauen, craften, schmelzen). */
public interface Step {
    String name();

    void start();

    /** true = Schritt ist zu Ende (egal ob geklappt oder nicht - siehe failed()). */
    boolean tick(Minecraft mc);

    boolean failed();

    void stop();
}
