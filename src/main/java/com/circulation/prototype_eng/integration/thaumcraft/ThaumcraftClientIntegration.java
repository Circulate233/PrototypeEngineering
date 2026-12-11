package com.circulation.prototype_eng.integration.thaumcraft;

import ae2.api.client.AEKeyRenderHandler;
import ae2.api.client.AEKeyRendering;
import ae2.api.stacks.AEItemKey;
import net.minecraft.client.Minecraft;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.world.World;
import thaumcraft.api.aspects.Aspect;
import thaumcraft.common.items.consumables.ItemPhial;

import java.util.IdentityHashMap;
import java.util.Objects;

public final class ThaumcraftClientIntegration {
    private ThaumcraftClientIntegration() {
    }

    public static void registerRendering() {
        if (!ThaumcraftIntegration.hasThaumicEnergistics())
            AEKeyRendering.register(EssentiaKey.TYPE, EssentiaKey.class, new PhialRenderer());
    }

    private static final class PhialRenderer implements AEKeyRenderHandler<EssentiaKey> {
        private final IdentityHashMap<Aspect, AEItemKey> icons = new IdentityHashMap<>();

        private AEItemKey icon(EssentiaKey key) {
            return icons.computeIfAbsent(key.aspect(), aspect -> Objects.requireNonNull(AEItemKey.of(ItemPhial.makeFilledPhial(aspect))));
        }

        @Override
        public void drawInGui(Minecraft minecraft, int x, int y, EssentiaKey key) {
            AEKeyRendering.drawInGui(minecraft, x, y, icon(key));
        }

        @Override
        public void drawOnBlockFace(EssentiaKey key, float scale, int combinedLight, World world) {
            AEKeyRendering.drawOnBlockFace(icon(key), scale, combinedLight, world);
        }

        @Override
        public ITextComponent getDisplayName(EssentiaKey key) {
            return key.getDisplayName();
        }
    }
}
