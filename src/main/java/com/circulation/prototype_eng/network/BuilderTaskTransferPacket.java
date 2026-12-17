package com.circulation.prototype_eng.network;

import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.Tags;
import com.circulation.prototype_eng.container.ContainerStructureTool;
import com.circulation.prototype_eng.item.BuilderInstrumentItem;
import com.circulation.prototype_eng.structure.tool.BuilderState;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.network.simpleimpl.*;
import java.util.*;

@Mod.EventBusSubscriber(modid = Tags.MOD_ID)
public final class BuilderTaskTransferPacket implements IMessage {
    private static final Map<UUID, Pending> PENDING = new HashMap<>();
    private int window;
    private ResearchViewTransfer.Part part;
    public BuilderTaskTransferPacket() {}
    BuilderTaskTransferPacket(int window, ResearchViewTransfer.Part part) { this.window = window; this.part = part; }
    @Override public void fromBytes(ByteBuf data) { window = data.readInt(); part = ResearchViewTransfer.Part.read(data); }
    @Override public void toBytes(ByteBuf data) { data.writeInt(window); part.write(data); }

    private static boolean authorized(EntityPlayerMP player, int window) {
        if (!player.isEntityAlive() || !player.connection.netManager.isChannelOpen()) return false;
        if (window >= 0)
            return player.openContainer instanceof ContainerStructureTool container && container.windowId == window
                && container.builder() && container.canInteractWith(player);
        return player.openContainer == player.inventoryContainer &&
            (player.getHeldItemMainhand().getItem() instanceof BuilderInstrumentItem && BuilderState.quickMode(player.getHeldItemMainhand().getTagCompound())
                || player.getHeldItemOffhand().getItem() instanceof BuilderInstrumentItem && BuilderState.quickMode(player.getHeldItemOffhand().getTagCompound()));
    }

    private void accept(EntityPlayerMP player) {
        var id = player.getUniqueID();
        if (!authorized(player, window)) { PENDING.remove(id); return; }
        var pending = PENDING.get(id);
        if (part.index() == 0) {
            pending = new Pending(player.world, player.openContainer, window, new ResearchViewTransfer.Assembly());
            PENDING.put(id, pending);
        }
        if (pending == null) return;
        if (pending.world != player.world || pending.container != player.openContainer || pending.window != window) {
            PENDING.remove(id);
            return;
        }
        var assembly = pending.assembly;
        if (part.last()) PENDING.remove(id);
        assembly.accept(part, data -> {
            var request = new BuilderTaskRequest();
            request.fromBytes(data);
            request.execute(player, window);
        });
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) { PENDING.remove(event.player.getUniqueID()); }
    @SubscribeEvent public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) { PENDING.remove(event.player.getUniqueID()); }

    public static void cancel(net.minecraft.entity.player.EntityPlayer player, int window) {
        var pending = PENDING.get(player.getUniqueID());
        if (pending != null && pending.window == window) PENDING.remove(player.getUniqueID());
    }

    public static void clear() { PENDING.clear(); }
    private record Pending(Object world, Object container, int window, ResearchViewTransfer.Assembly assembly) {}

    public static final class Handler implements IMessageHandler<BuilderTaskTransferPacket, IMessage> {
        @Override public IMessage onMessage(BuilderTaskTransferPacket message, MessageContext context) {
            var player = context.getServerHandler().player;
            player.getServerWorld().addScheduledTask(() -> {
                try { message.accept(player); }
                catch (RuntimeException failure) {
                    PENDING.remove(player.getUniqueID());
                    PrototypeEngineering.LOGGER.error("Cannot receive builder task from {}", player.getUniqueID(), failure);
                }
            });
            return null;
        }
    }
}
