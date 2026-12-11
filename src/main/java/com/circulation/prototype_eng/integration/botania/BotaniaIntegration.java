package com.circulation.prototype_eng.integration.botania;

import ae2.api.behaviors.ContainerItemStrategy;
import ae2.api.behaviors.ExternalStorageStrategy;
import ae2.api.behaviors.GenericSlotCapacities;
import ae2.api.behaviors.StackExportStrategy;
import ae2.api.behaviors.StackImportStrategy;
import ae2.api.stacks.AEKey;
import ae2.api.stacks.AEKeyTypes;
import appbot.ae2.AEManaKey;
import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.Tags;
import net.minecraft.util.EnumHand;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import vazkii.botania.common.item.ItemTwigWand;

import java.io.File;

@SuppressWarnings("UnstableApiUsage") // Optional AE container and storage handlers.
public final class BotaniaIntegration {
    private static final int[] DEFAULT_CAPACITIES = {10_000, 1_000_000, 10_000_000, 100_000_000};
    private static int[] capacities = DEFAULT_CAPACITIES;

    private BotaniaIntegration() {
    }

    public static AEKey manaKey() {
        return Loader.isModLoaded("appbot") ? AEManaKey.KEY : ManaKey.INSTANCE;
    }

    public static int capacity(int tier) {
        return capacities[tier - 1];
    }

    public static void preInit(File directory) {
        var config = new Configuration(new File(directory, Tags.MOD_ID + "/mana_hatches.cfg"));
        config.load();
        var values = new int[DEFAULT_CAPACITIES.length];
        for (int i = 0; i < values.length; i++) {
            values[i] = config.getInt("capacity", "tier" + (i + 1), DEFAULT_CAPACITIES[i], 1, Integer.MAX_VALUE,
                "Capacity in raw Botania mana units.");
        }
        if (config.hasChanged()) config.save();
        capacities = values;
        MinecraftForge.EVENT_BUS.register(WandFeedback.class);
        if (!Loader.isModLoaded("appbot")) {
            AEKeyTypes.register(ManaKey.TYPE);
            GenericSlotCapacities.register(ManaKey.TYPE, DEFAULT_CAPACITIES[1]);
            ContainerItemStrategy.register(ManaKey.TYPE, ManaKey.class, new ManaItemStrategy());
            PrototypeEngineering.LOGGER.info("Registered Botania mana handlers for appbot:mana");
        }
    }

    public static void postInit() {
        if (Loader.isModLoaded("appbot")) return;
        StackImportStrategy.register(ManaKey.TYPE, (world, pos, _) -> new ManaWorldBehaviors(world, pos));
        StackExportStrategy.register(ManaKey.TYPE, (world, pos, _) -> new ManaWorldBehaviors(world, pos));
        ExternalStorageStrategy.register(ManaKey.TYPE, (world, pos, _) -> new ManaWorldBehaviors(world, pos));
    }

    public static final class WandFeedback {
        private WandFeedback() {
        }

        @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
        public static void onWandUse(PlayerInteractEvent.RightClickBlock event) {
            if (event.getWorld().isRemote || !(event.getItemStack().getItem() instanceof ItemTwigWand)) return;
            if (event.getHand() == EnumHand.OFF_HAND && event.getEntityPlayer().getHeldItemMainhand().getItem() instanceof ItemTwigWand)
                return;
            if (event.getWorld().getTileEntity(event.getPos()) instanceof ManaHatchTile tile) {
                event.getEntityPlayer().sendMessage(new TextComponentTranslation("chat.prototype_eng.mana_hatch.amount",
                    tile.getCurrentMana(), tile.configuredCapacity()));
            }
        }
    }
}
