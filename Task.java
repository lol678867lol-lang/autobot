package de.autobot;

public interface Task {
    String name();

    void start();

    default void tick() {}

    boolean done();

    void stop();

    /** Was gerade genau passiert (fuer die Statusleiste), oder null. */
    default String detail() { return null; }
}
