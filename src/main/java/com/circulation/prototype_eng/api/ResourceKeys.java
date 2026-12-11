package com.circulation.prototype_eng.api;

import ae2.api.stacks.AEKey;
import com.circulation.prototype_eng.integration.botania.BotaniaIntegration;
import com.circulation.prototype_eng.integration.mekanism.MekanismIntegration;
import com.circulation.prototype_eng.integration.thaumcraft.ThaumcraftIntegration;
import net.minecraftforge.fml.common.Loader;
import org.jetbrains.annotations.Nullable;

public final class ResourceKeys {
    private ResourceKeys() {
    }

    /**
     * Returns the active Botania mana key, or null when Botania is absent.
     */
    public static @Nullable AEKey mana() {
        return Loader.isModLoaded("botania") ? BotaniaIntegration.manaKey() : null;
    }

    /**
     * Accepts a Mekanism gas name such as oxygen or mekanism:oxygen.
     */
    public static @Nullable AEKey mekanismGas(String name) {
        return Loader.isModLoaded("mekanism") ? MekanismIntegration.gasKey(name) : null;
    }

    /**
     * Accepts a Thaumcraft aspect tag such as aer or thaumcraft:aer.
     */
    public static @Nullable AEKey essentia(String name) {
        return Loader.isModLoaded("thaumcraft") ? ThaumcraftIntegration.essentiaKey(name) : null;
    }
}
