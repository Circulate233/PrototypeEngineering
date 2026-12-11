package com.circulation.prototype_eng.integration.botania;

import ae2.api.stacks.AEKey;
import ae2.api.stacks.AEKeyType;
import ae2.api.stacks.AmountFormat;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import org.jetbrains.annotations.Nullable;

import java.text.NumberFormat;

final class ManaKey extends AEKey {
    static final ManaKey INSTANCE = new ManaKey();
    static final ITextComponent NAME = new TextComponentTranslation("gui.prototype_eng.mana");
    static final AEKeyType TYPE = new Type();
    private static final ResourceLocation ID = new ResourceLocation("botania", "mana");

    private ManaKey() {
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
    public NBTTagCompound toTag() {
        return new NBTTagCompound();
    }

    @Override
    public Object getPrimaryKey() {
        return this;
    }

    @Override
    public ResourceLocation getId() {
        return ID;
    }

    @Override
    public void writeToPacket(PacketBuffer buffer) {
    }

    @Override
    protected ITextComponent computeDisplayName() {
        return NAME;
    }

    @Override
    public @Nullable Object getReadOnlyStack() {
        return null;
    }

    @Override
    public @Nullable NBTBase get(String key) {
        return null;
    }

    @Override
    public String formatAmount(long amount, AmountFormat format) {
        if (format != AmountFormat.FULL) return super.formatAmount(amount, format);
        var pools = (double) amount / TYPE.getAmountPerUnit();
        return NumberFormat.getNumberInstance().format(pools) + (pools == 1 ? " pool" : " pools");
    }

    private static final class Type extends AEKeyType {
        private Type() {
            super(new ResourceLocation("appbot", "mana"), ManaKey.class, NAME);
        }

        @Override
        public AEKey readFromPacket(PacketBuffer buffer) {
            return INSTANCE;
        }

        @Override
        public AEKey loadKeyFromTag(NBTTagCompound tag) {
            return INSTANCE;
        }

        @Override
        public int getAmountPerOperation() {
            return 500;
        }

        @Override
        public int getAmountPerByte() {
            return 500;
        }

        @Override
        public int getAmountPerUnit() {
            return 1_000_000;
        }

        @Override
        public String getUnitSymbol() {
            return "pool";
        }
    }
}
