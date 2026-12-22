package de.autobot;

import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

final class DlSaver {
    private DlSaver() {}

    /** Zielordner: .minecraft/schematics (Standardordner von Litematica). */
    static Path dir() {
        return FabricLoader.getInstance().getGameDir().resolve("schematics");
    }

    static boolean exists(String fileName) {
        return Files.exists(dir().resolve(fileName));
    }

    static Path save(String fileName, byte[] data) throws Exception {
        Path dir = dir();
        Files.createDirectories(dir);
        Path target = dir.resolve(fileName);
        if (Files.exists(target)) {
            int dot = fileName.lastIndexOf('.');
            String base = dot > 0 ? fileName.substring(0, dot) : fileName;
            String ext = dot > 0 ? fileName.substring(dot) : "";
            for (int i = 1; ; i++) {
                target = dir.resolve(base + " (" + i + ")" + ext);
                if (!Files.exists(target)) break;
            }
        }
        Files.write(target, data);
        return target;
    }
}
