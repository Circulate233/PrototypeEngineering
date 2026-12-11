package com.circulation.prototype_eng.integration.crafttweaker;

import ae2.api.stacks.AEFluidKey;
import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.AEKey;
import com.circulation.prototype_eng.api.ResourceKeys;
import com.circulation.prototype_eng.api.persistence.ResourceKeyNbt;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenResource;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.data.IData;
import crafttweaker.api.item.IItemStack;
import crafttweaker.api.liquid.ILiquidStack;
import crafttweaker.mc1120.data.NBTConverter;
import net.minecraft.nbt.NBTTagCompound;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenGetter;
import stanhebben.zenscript.annotations.ZenMethod;

import java.util.Objects;

/**
 * Immutable AEKey identity, including addon-defined key types and secondary data.
 */
@ZenRegister
@ZenClass("mods.prototype_eng.ResourceKey")
@SuppressWarnings("unused") // ZenScript entry points.
public record ZenResourceKey(AEKey key) {
    public ZenResourceKey {
        Objects.requireNonNull(key);
    }

    @ZenMethod
    public static ZenResourceKey item(IItemStack item) {
        return new ZenResourceKey(ZenResource.item(item, 1).key());
    }

    @ZenMethod
    public static ZenResourceKey fluid(ILiquidStack fluid) {
        return new ZenResourceKey(ZenResource.fluid(fluid, 1).key());
    }

    @ZenMethod
    public static @Nullable ZenResourceKey mana() {
        var key = ResourceKeys.mana();
        return key == null ? null : new ZenResourceKey(key);
    }

    @ZenMethod
    public static @Nullable ZenResourceKey mekanismGas(String name) {
        var key = ResourceKeys.mekanismGas(name);
        return key == null ? null : new ZenResourceKey(key);
    }

    @ZenMethod
    public static @Nullable ZenResourceKey essentia(String name) {
        var key = ResourceKeys.essentia(name);
        return key == null ? null : new ZenResourceKey(key);
    }

    @ZenMethod
    public static ZenResourceKey fromTag(IData data) {
        var tag = NBTConverter.from(data);
        if (!(tag instanceof NBTTagCompound compound))
            throw new IllegalArgumentException("Resource key requires a compound");
        return new ZenResourceKey(ResourceKeyNbt.INSTANCE.decode(compound));
    }

    @ZenMethod
    public IData toTag() {
        return NBTConverter.from(ResourceKeyNbt.INSTANCE.encode(key), true);
    }

    @ZenMethod
    public boolean sameKey(ZenResourceKey other) {
        return key.equals(other.key);
    }

    @ZenMethod
    public ZenResource withAmount(long amount) {
        return new ZenResource(key, amount);
    }

    @ZenGetter("type")
    public String type() {
        return key.getType().getId().toString();
    }

    @ZenGetter("id")
    public String id() {
        var id = key.getId();
        return id == null ? "" : id.toString();
    }

    @ZenGetter("isItem")
    public boolean isItem() {
        return key instanceof AEItemKey;
    }

    @ZenGetter("isFluid")
    public boolean isFluid() {
        return key instanceof AEFluidKey;
    }

}
