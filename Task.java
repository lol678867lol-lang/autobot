package de.autobot;

public interface Task {
    String name();

    void start();

    default void tick() {}

    boolean done();

    void stop();
}
