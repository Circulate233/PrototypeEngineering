package com.circulation.prototype_eng.network;

import com.circulation.prototype_eng.network.clientbound.ConstructionEffectPacket;
import com.circulation.prototype_eng.network.clientbound.CustomClientPacket;
import com.circulation.prototype_eng.network.clientbound.HatchConfigurationPacket;
import com.circulation.prototype_eng.network.clientbound.ResearchViewPacket;
import com.circulation.prototype_eng.storage.HatchConfigurationSnapshot;
import com.circulation.prototype_eng.structure.tool.effect.ConstructionEffectPayload;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.function.Consumer;

public final class InitNetwork {
    private static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel("pe_structures");
    private static boolean registered;
    private static int nextPacketId;

    private InitNetwork() {
    }

    public static void init() {
        if (registered) throw new IllegalStateException("Structure network already registered");
        registerClientbound(HatchConfigurationPacket.class);
        CHANNEL.registerMessage(ResearchOverviewOpenPacket.Handler.class, ResearchOverviewOpenPacket.class, nextPacketId++, Side.SERVER);
        registerClientbound(ResearchViewPacket.class);
        CHANNEL.registerMessage(ResearchOverviewEditPacket.Handler.class, ResearchOverviewEditPacket.class, nextPacketId++, Side.SERVER);
        registerClientbound(ConstructionEffectPacket.class);
        registerClientbound(CustomClientPacket.class);
        CHANNEL.registerMessage(CustomServerPacket.Handler.class, CustomServerPacket.class, nextPacketId++, Side.SERVER);
        CHANNEL.registerMessage(BuilderTaskTransferPacket.Handler.class, BuilderTaskTransferPacket.class, nextPacketId++, Side.SERVER);
        registered = true;
    }

    public static void requestQuickBuilder(BuilderTaskRequest request) {
        requestBuilderTask(-1, request);
    }

    public static void requestBuilderTask(int window, BuilderTaskRequest request) {
        ResearchViewTransfer.send(request::toBytes, part -> CHANNEL.sendToServer(new BuilderTaskTransferPacket(window, part)));
    }

    @SideOnly(Side.CLIENT)
    public static void requestResearchOverview() {
        CHANNEL.sendToServer(new ResearchOverviewOpenPacket());
    }

    public static void sendResearchView(EntityPlayerMP player, int kind, int window, Consumer<ByteBuf> encoder) {
        sendResearchView(player, kind, window, kind != ResearchViewPacket.EDIT_RESULT, encoder);
    }

    public static void sendResearchView(EntityPlayerMP player, int kind, int window, boolean segmented, Consumer<ByteBuf> encoder) {
        ResearchViewTransfer.send(segmented, encoder, part -> CHANNEL.sendTo(new ResearchViewPacket(kind, window, part), player));
    }

    public static void sendResearchLayout(EntityPlayerMP player, int window, ResearchViewTransfer.StreamWriter encoder) {
        ResearchViewTransfer.sendStream(encoder, part -> CHANNEL.sendTo(new ResearchViewPacket(ResearchViewPacket.LAYOUT, window, part), player));
    }

    public static void editResearch(int window, Consumer<ByteBuf> encoder) {
        ResearchViewTransfer.send(encoder, part -> CHANNEL.sendToServer(new ResearchOverviewEditPacket(window, part)));
    }

    public static void sendCustomToServer(ResourceLocation id, byte[] payload) {
        CHANNEL.sendToServer(new CustomServerPacket(new CustomPacketPayload(id, payload)));
    }

    public static void sendCustomTo(EntityPlayerMP player, ResourceLocation id, byte[] payload) {
        CHANNEL.sendTo(new CustomClientPacket(new CustomPacketPayload(id, payload)), player);
    }

    public static void sendCustomToAll(ResourceLocation id, byte[] payload) {
        CHANNEL.sendToAll(new CustomClientPacket(new CustomPacketPayload(id, payload)));
    }

    public static void sendCustomToDimension(int dimension, ResourceLocation id, byte[] payload) {
        CHANNEL.sendToDimension(new CustomClientPacket(new CustomPacketPayload(id, payload)), dimension);
    }

    public static void sendCustomAround(NetworkRegistry.TargetPoint target, ResourceLocation id, byte[] payload) {
        CHANNEL.sendToAllAround(new CustomClientPacket(new CustomPacketPayload(id, payload)), target);
    }

    public static void sendCustomTracking(Entity entity, ResourceLocation id, byte[] payload) {
        CHANNEL.sendToAllTracking(new CustomClientPacket(new CustomPacketPayload(id, payload)), entity);
    }

    public static void sendConstructionEffect(EntityPlayerMP player, ConstructionEffectPayload payload) {
        CHANNEL.sendTo(new ConstructionEffectPacket(payload), player);
    }

    private static <T extends ConnectionClientboundPacket> void registerClientbound(Class<T> packetClass) {
        CHANNEL.registerMessage(new ClientboundPayloadHandler<>(), packetClass, nextPacketId++, Side.CLIENT);
    }

    @SuppressWarnings("unused") // Direct publication for callers without a cached configuration.
    public static void sendHatchConfiguration(HatchConfigurationSnapshot snapshot, byte[] payload, EntityPlayerMP player) {
        sendHatchConfiguration(HatchConfigurationPacket.split(snapshot, payload), player);
    }

    public static void sendHatchConfiguration(HatchConfigurationPacket[] packets, EntityPlayerMP player) {
        for (var packet : packets) CHANNEL.sendTo(packet, player);
    }
}
