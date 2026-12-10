package com.circulation.prototype_eng.integration.mekanism;

import ae2.api.stacks.AEKey;
import ae2.api.stacks.AEKeyType;
import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.PrototypeEngineering;
import mekanism.api.gas.Gas;
import mekanism.api.gas.GasStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;

final class GasKey extends AEKey {
    static final AEKeyType TYPE = new Type();

    private final Gas gas;
    private final ResourceLocation id;

    GasKey(Gas gas) {
        this.gas = gas;
        id = new ResourceLocation("mekanism", gas.getName());
    }

    static @Nullable GasKey of(@Nullable GasStack stack) {
        if (stack == null || stack.amount <= 0) return null;
        Gas gas = stack.getGas();
        return gas == null ? null : new GasKey(gas);
    }

    static @Nullable GenericStack toGeneric(@Nullable GasStack stack) {
        GasKey key = of(stack);
        return key == null ? null : new GenericStack(key, stack.amount);
    }

    static int nativeAmount(long amount) {
        return Math.clamp(amount, 0, Integer.MAX_VALUE);
    }

    GasStack stack(long amount) {
        return new GasStack(gas, nativeAmount(amount));
    }

    Gas gas() {
        return gas;
    }

    @Override
    public AEKeyType getType() {
        return TYPE;
    }

    @Override
    public GasKey dropSecondary() {
        return this;
    }

    @Override
    public NBTTagCompound toTag() {
        return stack(1).write(new NBTTagCompound());
    }

    @Override
    public Gas getPrimaryKey() {
        return gas;
    }

    @Override
    public ResourceLocation getId() {
        return id;
    }

    @Override
    public void writeToPacket(PacketBuffer buffer) {
        buffer.writeCompoundTag(toTag());
    }

    @Override
    public GasStack getReadOnlyStack() {
        return stack(1);
    }

    @Override
    protected ITextComponent computeDisplayName() {
        String name = gas.getLocalizedName();
        return new TextComponentString(name == null || name.isEmpty() ? gas.getName() : name);
    }

    @Override
    public @Nullable NBTBase get(String key) {
        return null;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof GasKey key && gas == key.gas;
    }

    @Override
    public int hashCode() {
        return gas.hashCode();
    }

    @Override
    public String toString() {
        return id.toString();
    }

    private static final class Type extends AEKeyType {
        private Type() {
            super(new ResourceLocation("mekeng", "gas"), GasKey.class, new TextComponentTranslation("gui.gas"));
        }

        @Override
        public int getAmountPerOperation() {
            return 125;
        }

        @Override
        public int getAmountPerByte() {
            return 8000;
        }

        @Override
        public int getAmountPerUnit() {
            return 1000;
        }

        @Override
        public String getUnitSymbol() {
            return "B";
        }

        @Override
        public @Nullable AEKey readFromPacket(PacketBuffer buffer) {
            try {
                var tag = buffer.readCompoundTag();
                return tag == null ? null : loadKeyFromTag(tag);
            } catch (IOException failure) {
                throw new IllegalArgumentException("Could not read Mekanism gas key", failure);
            }
        }

        @Override
        public @Nullable AEKey loadKeyFromTag(NBTTagCompound tag) {
            GasKey key = of(GasStack.readFromNBT(tag));
            if (key == null) PrototypeEngineering.LOGGER.warn("Invalid or unavailable Mekanism gas key: {}", tag);
            return key;
        }
    }
}
