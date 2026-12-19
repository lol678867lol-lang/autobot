package de.autobot;

import java.util.function.ToIntFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.state.BlockState;

/** Erkundet per Baritone ("explore") und scannt parallel, bis etwas gefunden wird. */
public class FinderTask implements Task {
    private final String label;
    private final Scanner scanner;
    private int age;
    private Scanner.Hit found;

    public FinderTask(String label, ToIntFunction<BlockState> weigher, int threshold) {
        this.label = label;
        this.scanner = new Scanner(weigher, threshold);
    }

    @Override public String name() { return label + " suchen"; }

    @Override
    public void start() {
        age = 0;
        found = null;
        scanner.reset();
        Bot.configure();
        Bot.cmd("explore");
    }

    @Override
    public void tick() {
        age++;
        if (found != null) return;
        Scanner.Hit hit = scanner.step(Minecraft.getInstance());
        if (hit != null) {
            found = hit;
            Bot.cmd("cancel");
            Bot.msg("§aGefunden: " + label + " bei " + Marks.fmt(hit.pos()) + " (Score " + hit.score() + ")");
            Bot.msg("Hingehen mit: #goto " + Marks.fmt(hit.pos()));
        } else if (age > 60 && !Bot.busy()) {
            Bot.cmd("explore"); // Erkunden neu anstossen, falls Baritone fertig war
        }
    }

    @Override public boolean done() { return found != null; }

    @Override public void stop() { Bot.cmd("cancel"); }
}
