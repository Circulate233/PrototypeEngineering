package com.circulation.prototype_eng.integration.thaumcraft;

import ae2.api.stacks.AEKey;
import ae2.api.stacks.AEKeyType;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import thaumcraft.api.aspects.Aspect;

import java.util.List;

final class EssentiaKey extends AEKey {
    static final AEKeyType TYPE = new AEKeyType(new ResourceLocation("thaumicenergistics", "essentia"),
        EssentiaKey.class, new TextComponentTranslation("resource.prototype_eng.essentia")) {
        @Override
        public AEKey readFromPacket(PacketBuffer input) {
            return new EssentiaKey(requireAspect(input.readString(Short.MAX_VALUE)));
        }

        @Override
        public AEKey loadKeyFromTag(NBTTagCompound tag) {
            return new EssentiaKey(requireAspect(tag.getString("Aspect")));
        }
    };

    private final Aspect aspect;
    private final String tag;

    EssentiaKey(Aspect aspect) {
        this.aspect = aspect;
        tag = aspect.getTag();
    }

    static Aspect requireAspect(String tag) {
        Aspect aspect = Aspect.getAspect(tag);
        if (aspect == null) throw new IllegalArgumentException("Unknown Thaumcraft aspect: " + tag);
        return aspect;
    }

    Aspect aspect() {
        return aspect;
    }

    @Override
    public AEKeyType getType() {
        return TYPE;
    }

    @Override
    public AEKey dropSecondary() {
        return this;
    }

    @Override
    public Object getPrimaryKey() {
        return tag;
    }

    @Override
    public ResourceLocation getId() {
        return new ResourceLocation("thaumcraft", tag);
    }

    @Override
    public Object getReadOnlyStack() {
        return aspect;
    }

    @Override
    public void writeToPacket(PacketBuffer data) {
        data.writeString(tag);
    }

    @Override
    protected ITextComponent computeDisplayName() {
        return new TextComponentTranslation(aspect.getName());
    }

    @Override
    public void addDrops(long amount, List<ItemStack> drops, World world, BlockPos pos) {
    }

    @Override
    public @Nullable NBTBase get(String name) {
        return null;
    }

    @Override
    public NBTTagCompound toTag() {
        var nbt = new NBTTagCompound();
        nbt.setString("Aspect", tag);
        return nbt;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof EssentiaKey key && tag.equals(key.tag);
    }

    @Override
    public int hashCode() {
        return tag.hashCode();
    }
}
