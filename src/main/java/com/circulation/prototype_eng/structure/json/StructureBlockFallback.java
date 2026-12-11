package com.circulation.prototype_eng.structure.json;

import com.circulation.prototype_eng.api.structure.json.StructureJsonParameters;
import net.minecraft.util.ResourceLocation;

final class StructureBlockFallback {
    static final ResourceLocation BEDROCK = new ResourceLocation("minecraft", "bedrock");
    private static final System.Logger LOGGER = System.getLogger("prototype_eng/structures");

    private StructureBlockFallback() {
    }

    static void report(StructureJsonParameters location, ResourceLocation block, RuntimeException failure) {
        LOGGER.log(System.Logger.Level.WARNING, location.source() + " " + location.path()
            + ": Cannot resolve block " + block + "; replacing it with minecraft:bedrock", failure);
    }
}
