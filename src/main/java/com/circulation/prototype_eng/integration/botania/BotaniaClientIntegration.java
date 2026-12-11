package com.circulation.prototype_eng.integration.botania;

import ae2.api.client.AEKeyRenderHandler;
import ae2.api.client.AEKeyRendering;
import ae2.api.stacks.AEItemKey;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Loader;
import org.jetbrains.annotations.NotNull;
import vazkii.botania.common.item.ModItems;

import java.util.Objects;

public final class BotaniaClientIntegration {
    private BotaniaClientIntegration() {
    }

    public static void registerRendering() {
        var renderer = new ManaHatchRenderer();
        ClientRegistry.bindTileEntitySpecialRenderer(ManaHatchTile.class, renderer);
        MinecraftForge.EVENT_BUS.register(renderer);
        if (!Loader.isModLoaded("appbot")) AEKeyRendering.register(ManaKey.TYPE, ManaKey.class, new ManaRenderer());
    }

    private static final class Icon {
        private static final @NotNull AEItemKey KEY = Objects.requireNonNull(AEItemKey.of(new ItemStack(ModItems.manaResource, 1, 1)));
    }

    private static final class ManaRenderer implements AEKeyRenderHandler<ManaKey> {
        @Override
        public void drawInGui(Minecraft minecraft, int x, int y, ManaKey key) {
            AEKeyRendering.drawInGui(minecraft, x, y, Icon.KEY);
        }

        @Override
        public void drawOnBlockFace(ManaKey key, float scale, int combinedLight, World world) {
            AEKeyRendering.drawOnBlockFace(Icon.KEY, scale, combinedLight, world);
        }

        @Override
        public ITextComponent getDisplayName(ManaKey key) {
            return ManaKey.NAME;
        }
    }
}
