package de.autobot;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

final class DlColors {
    private DlColors() {}

    /** Grobe Blockfarbe (ARGB) ueber die Kartenfarbe des Blocks. */
    static int of(String blockName) {
        String base = blockName;
        int b = base.indexOf('[');
        if (b >= 0) base = base.substring(0, b);
        try {
            Identifier id = Identifier.tryParse(base);
            if (id == null) return 0xFF8A8A8A;
            var opt = BuiltInRegistries.BLOCK.getOptional(id);
            if (opt.isEmpty()) return 0xFF8A8A8A;
            Object mc = opt.get().getClass().getMethod("defaultMapColor").invoke(opt.get());
            int c = ((Number) mc.getClass().getField("col").get(mc)).intValue();
            if (c == 0) c = 0x8A8A8A;
            return 0xFF000000 | c;
        } catch (Throwable t) {
            return 0xFF8A8A8A;
        }
    }
}
