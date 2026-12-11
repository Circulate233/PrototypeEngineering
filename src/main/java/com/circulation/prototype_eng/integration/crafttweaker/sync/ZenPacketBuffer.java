package com.circulation.prototype_eng.integration.crafttweaker.sync;

import ae2.text.TextComponents;
import com.circulation.prototype_eng.integration.crafttweaker.text.ZenText;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.data.IData;
import crafttweaker.api.item.IItemStack;
import crafttweaker.api.minecraft.CraftTweakerMC;
import crafttweaker.mc1120.data.NBTConverter;
import io.netty.buffer.Unpooled;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenGetter;
import stanhebben.zenscript.annotations.ZenMethod;

import java.io.IOException;
import java.util.Objects;
import java.util.UUID;

@ZenRegister
@ZenClass("mods.prototype_eng.sync.Buffer")
@SuppressWarnings("unused")
public final class ZenPacketBuffer implements AutoCloseable {
    private final PacketBuffer buffer;
    private final boolean writing;
    private final boolean owned;
    private boolean closed;

    private ZenPacketBuffer(PacketBuffer buffer, boolean writing) {
        this(buffer, writing, true);
    }

    private ZenPacketBuffer(PacketBuffer buffer, boolean writing, boolean owned) {
        this.buffer = buffer;
        this.writing = writing;
        this.owned = owned;
    }

    static ZenPacketBuffer writing() {
        return new ZenPacketBuffer(new PacketBuffer(Unpooled.buffer()), true);
    }

    static ZenPacketBuffer reading(byte[] bytes) {
        return new ZenPacketBuffer(new PacketBuffer(Unpooled.wrappedBuffer(bytes)), false);
    }

    public static ZenPacketBuffer borrowReading(PacketBuffer buffer) {
        return new ZenPacketBuffer(buffer, false, false);
    }

    public static ZenPacketBuffer borrowWriting(PacketBuffer buffer) {
        return new ZenPacketBuffer(buffer, true, false);
    }

    private PacketBuffer access(boolean write) {
        if (closed) throw new IllegalStateException("Packet buffer callback already ended");
        if (writing != write) throw new IllegalStateException("Incorrect packet buffer operation");
        return buffer;
    }

    byte[] bytes() {
        var source = access(true);
        var bytes = new byte[source.writerIndex()];
        source.getBytes(0, bytes);
        return bytes;
    }

    @ZenGetter("remaining")
    public int remaining() {
        return access(false).readableBytes();
    }

    @ZenMethod
    public boolean readBoolean() {
        return access(false).readBoolean();
    }

    @ZenMethod
    public byte readByte() {
        return access(false).readByte();
    }

    @ZenMethod
    public int readUnsignedByte() {
        return access(false).readUnsignedByte();
    }

    @ZenMethod
    public short readShort() {
        return access(false).readShort();
    }

    @ZenMethod
    public int readUnsignedShort() {
        return access(false).readUnsignedShort();
    }

    @ZenMethod
    public int readInt() {
        return access(false).readInt();
    }

    @ZenMethod
    public long readLong() {
        return access(false).readLong();
    }

    @ZenMethod
    public float readFloat() {
        return access(false).readFloat();
    }

    @ZenMethod
    public double readDouble() {
        return access(false).readDouble();
    }

    @ZenMethod
    public int readVarInt() {
        return access(false).readVarInt();
    }

    @ZenMethod
    public long readVarLong() {
        return access(false).readVarLong();
    }

    @ZenMethod
    public String readString(int maxLength) {
        return access(false).readString(maxLength);
    }

    @ZenMethod
    public String readString() {
        return readString(32767);
    }

    @ZenMethod
    public String readUuid() {
        return access(false).readUniqueId().toString();
    }

    @ZenMethod
    public String readResourceId() {
        return access(false).readResourceLocation().toString();
    }

    @ZenMethod
    public int[] readPosition() {
        var p = access(false).readBlockPos();
        return new int[]{
            p.getX(), p.getY(), p.getZ()
        }
            ;
    }

    @ZenMethod
    public byte[] readBytes(int maximum) {
        return access(false).readByteArray(maximum);
    }

    @ZenMethod
    public int[] readInts(int maximum) {
        return access(false).readVarIntArray(maximum);
    }

    @ZenMethod
    public long[] readLongs(int maximum) {
        return access(false).readLongArray(null, maximum);
    }

    @ZenMethod
    public void skip(int count) {
        access(false).skipBytes(count);
    }

    @ZenMethod
    public ZenText readText() {
        return new ZenText(Objects.requireNonNull(TextComponents.readFromPacket(access(false)), "Text component"));
    }

    @ZenMethod
    public IData readNbt() {
        try {
            return NBTConverter.from(access(false).readCompoundTag(), true);
        } catch (IOException failure) {
            throw new IllegalArgumentException("Invalid NBT", failure);
        }
    }

    @ZenMethod
    public IItemStack readItem() {
        try {
            return CraftTweakerMC.getIItemStack(access(false).readItemStack());
        } catch (IOException failure) {
            throw new IllegalArgumentException("Invalid item stack", failure);
        }
    }

    @ZenMethod
    public void writeBoolean(boolean value) {
        access(true).writeBoolean(value);
    }

    @ZenMethod
    public void writeByte(int value) {
        access(true).writeByte(value);
    }

    @ZenMethod
    public void writeShort(int value) {
        access(true).writeShort(value);
    }

    @ZenMethod
    public void writeInt(int value) {
        access(true).writeInt(value);
    }

    @ZenMethod
    public void writeLong(long value) {
        access(true).writeLong(value);
    }

    @ZenMethod
    public void writeFloat(float value) {
        access(true).writeFloat(value);
    }

    @ZenMethod
    public void writeDouble(double value) {
        access(true).writeDouble(value);
    }

    @ZenMethod
    public void writeVarInt(int value) {
        access(true).writeVarInt(value);
    }

    @ZenMethod
    public void writeVarLong(long value) {
        access(true).writeVarLong(value);
    }

    @ZenMethod
    public void writeString(String value) {
        access(true).writeString(value);
    }

    @ZenMethod
    public void writeUuid(String value) {
        access(true).writeUniqueId(UUID.fromString(value));
    }

    @ZenMethod
    public void writeResourceId(String value) {
        access(true).writeResourceLocation(new ResourceLocation(value));
    }

    @ZenMethod
    public void writePosition(int x, int y, int z) {
        access(true).writeBlockPos(new BlockPos(x, y, z));
    }

    @ZenMethod
    public void writeBytes(byte[] value) {
        access(true).writeByteArray(value);
    }

    @ZenMethod
    public void writeInts(int[] value) {
        access(true).writeVarIntArray(value);
    }

    @ZenMethod
    public void writeLongs(long[] value) {
        access(true).writeLongArray(value);
    }

    @ZenMethod
    public void writeText(ZenText value) {
        TextComponents.writeToPacket(access(true), value.value());
    }

    @ZenMethod
    public void writeItem(IItemStack value) {
        access(true).writeItemStack(CraftTweakerMC.getItemStack(value));
    }

    @ZenMethod
    public void writeNbt(IData value) {
        var tag = value == null ? null : NBTConverter.from(value);
        if (tag != null && !(tag instanceof NBTTagCompound))
            throw new IllegalArgumentException("Packet NBT must be a compound");
        access(true).writeCompoundTag((NBTTagCompound) tag);
    }

    @Override
    public void close() {
        if (!closed) {
            closed = true;
            if (owned) buffer.release();
        }
    }
}
