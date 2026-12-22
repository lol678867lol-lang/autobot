package de.autobot;

import com.mojang.blaze3d.platform.InputConstants;
import de.autobot.ui.MainScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.lwjgl.glfw.GLFW;

public class AutoBotClient implements ClientModInitializer {
    public static KeyMapping MENU, MARK, STOP, PAUSE;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("autobot", "main"));
        MENU = KeyBindingHelper.registerKeyBinding(
                new KeyMapping("key.autobot.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, category));
        MARK = KeyBindingHelper.registerKeyBinding(
                new KeyMapping("key.autobot.mark", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, category));
        STOP = KeyBindingHelper.registerKeyBinding(
                new KeyMapping("key.autobot.stop", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, category));

        PAUSE = KeyBindingHelper.registerKeyBinding(
                new KeyMapping("key.autobot.pause", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_P, category));

        de.autobot.ui.Persist.load();
        net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                dispatcher.register(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("alles")
                        .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("aus").executes(c -> {
                            Master.set(false);
                            return 1;
                        }))
                        .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("an").executes(c -> {
                            Master.set(true);
                            return 1;
                        }))
                        .executes(c -> {
                            Master.toggle();
                            return 1;
                        })));
        ClientTickEvents.END_CLIENT_TICK.register(AutoBotClient::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> TaskRunner.reset());
    }

    private static void tick(Minecraft mc) {
        while (MENU.consumeClick()) {
            if (mc.player != null && mc.screen == null) mc.setScreen(new MainScreen());
        }
        while (MARK.consumeClick()) {
            mark(mc);
        }
        while (STOP.consumeClick()) {
            if (mc.player != null) {
                TaskRunner.stopAll();
                Bot.cmd("cancel");
                Bot.msg("Alles gestoppt.");
            }
        }
        while (PAUSE.consumeClick()) {
            if (mc.player != null && mc.screen == null) TaskRunner.togglePause();
        }
        if (mc.player != null && mc.level != null && Master.enabled) {
            // Jedes Teil einzeln absichern: ein Fehler darf das Spiel nie abstuerzen lassen
            try { if (TaskRunner.isRunning()) Bot.adaptSpeed(); } catch (Throwable t) { error("Tempo", t); }
            try { TaskRunner.tick(); } catch (Throwable t) { error("Aufgabe", t); }
            try { Safety.tick(mc); } catch (Throwable t) { error("Sicherheit", t); }
            try { AutoRepair.tick(mc); } catch (Throwable t) { error("Auto-Reparatur", t); }
            try { AutoBreak.tick(mc); } catch (Throwable t) { error("Auto-Brechen", t); }
            try { Defense.tick(mc); } catch (Throwable t) { error("Auto-Verteidigung", t); }
            try { AutoEat.tick(mc); } catch (Throwable t) { error("Auto-Essen", t); }
            try { Status.tick(mc); } catch (Throwable t) { error("Statusleiste", t); }
        }
    }

    private static int errorCooldown;

    private static void error(String part, Throwable t) {
        if (errorCooldown-- > 0) return;
        errorCooldown = 200;
        Bot.msg("§cFehler (" + part + "): " + t);
        t.printStackTrace();
    }

    /** Mit Stick in der Hand: Schematic-Ursprung setzen. Sonst: Abbau-Bereich Pos1/Pos2 markieren. */
    private static void mark(Minecraft mc) {
        if (mc.player == null || mc.screen != null) return;
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            Bot.msg("Kein Block im Fadenkreuz.");
            return;
        }
        BlockPos pos = hit.getBlockPos();
        if (mc.player.getMainHandItem().is(Items.STICK)) {
            Marks.origin = pos.above();
            Bot.msg("Schematic-Ursprung: " + Marks.fmt(Marks.origin));
        } else if (Marks.pos1 == null || Marks.pos2 != null) {
            Marks.pos1 = pos;
            Marks.pos2 = null;
            Bot.msg("Pos1 gesetzt: " + Marks.fmt(pos));
        } else {
            Marks.pos2 = pos;
            Bot.msg("Pos2 gesetzt: " + Marks.fmt(pos) + " - jetzt im Menü 'Autodigout' starten.");
        }
    }
}
