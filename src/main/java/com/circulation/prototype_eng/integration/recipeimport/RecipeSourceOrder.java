package com.circulation.prototype_eng.integration.recipeimport;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.*;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.FluidStack;
import java.util.*;

/** Borrowed source values and tag key indexes live only for one import sort. */
public final class RecipeSourceOrder {
    private final IdentityHashMap<NBTTagCompound, String[]> names = new IdentityHashMap<>();

    public Key key(Object... values) { return new Key(values); }

    public List<ItemStack> stacks(Collection<ItemStack> values) {
        var sorted = new ArrayList<ItemStack>(values.size());
        for (var stack : values) if (stack != null && !stack.isEmpty()) sorted.add(stack);
        sorted.sort(this::compareStacks);
        return sorted;
    }

    public int compareStacks(ItemStack a, ItemStack b) {
        if (a == b) return 0;
        int result = compare(a.getItem().getRegistryName(), b.getItem().getRegistryName());
        if (result == 0) result = Integer.compare(a.getMetadata(), b.getMetadata());
        if (result == 0) result = Integer.compare(a.getCount(), b.getCount());
        return result == 0 ? tags(a.getTagCompound(), b.getTagCompound()) : result;
    }

    private int compare(Object a, Object b) {
        if (a == b) return 0;
        if (a == null) return -1;
        if (b == null) return 1;
        if (a instanceof Key x && b instanceof Key y) return x.compareTo(y);
        if (a instanceof ItemStack x && b instanceof ItemStack y) return compareStacks(x, y);
        if (a instanceof FluidStack x && b instanceof FluidStack y) {
            int result = x.getFluid().getName().compareTo(y.getFluid().getName());
            if (result == 0) result = Integer.compare(x.amount, y.amount);
            return result == 0 ? tags(x.tag, y.tag) : result;
        }
        if (a instanceof NBTBase x && b instanceof NBTBase y) return tags(x, y);
        if (a instanceof List<?> x && b instanceof List<?> y) {
            for (int i = 0; i < Math.min(x.size(), y.size()); i++) {
                int result = compare(x.get(i), y.get(i));
                if (result != 0) return result;
            }
            return Integer.compare(x.size(), y.size());
        }
        if (a instanceof Object[] x && b instanceof Object[] y) return arrays(x, y);
        if (a instanceof int[] x && b instanceof int[] y) return Arrays.compare(x, y);
        if (a instanceof float[] x && b instanceof float[] y) return Arrays.compare(x, y);
        if (a instanceof String x && b instanceof String y) return x.compareTo(y);
        if (a instanceof ResourceLocation x && b instanceof ResourceLocation y) return x.compareTo(y);
        if (a instanceof Enum<?> x && b instanceof Enum<?> y) return x.name().compareTo(y.name());
        if (a instanceof Boolean x && b instanceof Boolean y) return Boolean.compare(x, y);
        if (a instanceof Number x && b instanceof Number y) {
            if (x.getClass() != y.getClass()) return x.getClass().getName().compareTo(y.getClass().getName());
            return x instanceof Double || x instanceof Float ? Double.compare(x.doubleValue(), y.doubleValue())
                : Long.compare(x.longValue(), y.longValue());
        }
        throw new IllegalArgumentException("Unsupported recipe order values: " + a.getClass() + " / " + b.getClass());
    }

    private int arrays(Object[] a, Object[] b) {
        for (int i = 0; i < Math.min(a.length, b.length); i++) {
            int result = compare(a[i], b[i]);
            if (result != 0) return result;
        }
        return Integer.compare(a.length, b.length);
    }

    private int tags(NBTBase a, NBTBase b) {
        if (a == b) return 0;
        if (a == null) return -1;
        if (b == null) return 1;
        int type = Byte.compare(a.getId(), b.getId());
        if (type != 0) return type;
        return switch (a.getId()) {
            case 0 -> 0;
            case 1, 2, 3, 4 -> Long.compare(((NBTPrimitive) a).getLong(), ((NBTPrimitive) b).getLong());
            case 5, 6 -> Double.compare(((NBTPrimitive) a).getDouble(), ((NBTPrimitive) b).getDouble());
            case 7 -> Arrays.compare(((NBTTagByteArray) a).getByteArray(), ((NBTTagByteArray) b).getByteArray());
            case 8 -> ((NBTTagString) a).getString().compareTo(((NBTTagString) b).getString());
            case 9 -> {
                var x = (NBTTagList) a;
                var y = (NBTTagList) b;
                int result = Integer.compare(x.getTagType(), y.getTagType());
                for (int i = 0; result == 0 && i < Math.min(x.tagCount(), y.tagCount()); i++) result = tags(x.get(i), y.get(i));
                yield result == 0 ? Integer.compare(x.tagCount(), y.tagCount()) : result;
            }
            case 10 -> {
                var x = (NBTTagCompound) a;
                var y = (NBTTagCompound) b;
                var xn = names.computeIfAbsent(x, RecipeSourceOrder::names);
                var yn = names.computeIfAbsent(y, RecipeSourceOrder::names);
                int result = 0;
                for (int i = 0; result == 0 && i < Math.min(xn.length, yn.length); i++) {
                    result = xn[i].compareTo(yn[i]);
                    if (result == 0) result = tags(x.getTag(xn[i]), y.getTag(yn[i]));
                }
                yield result == 0 ? Integer.compare(xn.length, yn.length) : result;
            }
            case 11 -> Arrays.compare(((NBTTagIntArray) a).getIntArray(), ((NBTTagIntArray) b).getIntArray());
            case 12 -> Arrays.compare(((NBTTagLongArray) a).data, ((NBTTagLongArray) b).data);
            default -> throw new IllegalArgumentException("Unsupported recipe NBT type: " + a.getId());
        };
    }

    private static String[] names(NBTTagCompound tag) {
        var keys = tag.getKeySet().toArray(String[]::new);
        Arrays.sort(keys);
        return keys;
    }

    private void hash(com.google.common.hash.Hasher out, Object value) {
        if (value == null) { out.putByte((byte) 0); return; }
        if (value instanceof Key key) { out.putByte((byte) 1); hash(out, key.values); return; }
        if (value instanceof ItemStack stack) {
            out.putByte((byte) 2); hash(out, stack.getItem().getRegistryName());
            out.putInt(stack.getMetadata()).putInt(stack.getCount()); hash(out, stack.getTagCompound()); return;
        }
        if (value instanceof FluidStack fluid) {
            out.putByte((byte) 3); hash(out, fluid.getFluid().getName()); out.putInt(fluid.amount); hash(out, fluid.tag); return;
        }
        if (value instanceof NBTBase tag) {
            out.putByte((byte) 4).putByte(tag.getId());
            switch (tag.getId()) {
                case 0 -> { }
                case 1, 2, 3, 4 -> out.putLong(((NBTPrimitive) tag).getLong());
                case 5 -> out.putInt(Float.floatToIntBits(((NBTPrimitive) tag).getFloat()));
                case 6 -> out.putLong(Double.doubleToLongBits(((NBTPrimitive) tag).getDouble()));
                case 7 -> { var bytes = ((NBTTagByteArray) tag).getByteArray(); out.putInt(bytes.length).putBytes(bytes); }
                case 8 -> hash(out, ((NBTTagString) tag).getString());
                case 9 -> {
                    var list = (NBTTagList) tag; out.putInt(list.getTagType()).putInt(list.tagCount());
                    for (int i = 0; i < list.tagCount(); i++) hash(out, list.get(i));
                }
                case 10 -> {
                    var compound = (NBTTagCompound) tag;
                    var keys = names.computeIfAbsent(compound, RecipeSourceOrder::names); out.putInt(keys.length);
                    for (var name : keys) { hash(out, name); hash(out, compound.getTag(name)); }
                }
                case 11 -> { var data = ((NBTTagIntArray) tag).getIntArray(); out.putInt(data.length); for (int n : data) out.putInt(n); }
                case 12 -> { var data = ((NBTTagLongArray) tag).data; out.putInt(data.length); for (long n : data) out.putLong(n); }
                default -> throw new IllegalArgumentException("Unsupported recipe NBT type: " + tag.getId());
            }
            return;
        }
        if (value instanceof String text) { out.putByte((byte) 5).putInt(text.length()).putUnencodedChars(text); return; }
        if (value instanceof ResourceLocation id) { out.putByte((byte) 6); hash(out, id.getNamespace()); hash(out, id.getPath()); return; }
        if (value instanceof Enum<?> item) { out.putByte((byte) 7); hash(out, item.getDeclaringClass().getName()); hash(out, item.name()); return; }
        if (value instanceof Boolean flag) { out.putByte((byte) 8).putBoolean(flag); return; }
        if (value instanceof Number number) {
            out.putByte((byte) 9); hash(out, number.getClass().getName());
            if (number instanceof Double || number instanceof Float) out.putDouble(number.doubleValue()); else out.putLong(number.longValue()); return;
        }
        if (value instanceof Collection<?> list) { out.putByte((byte) 10).putInt(list.size()); for (var child : list) hash(out, child); return; }
        if (value instanceof Object[] list) { out.putByte((byte) 11).putInt(list.length); for (var child : list) hash(out, child); return; }
        if (value instanceof int[] list) { out.putByte((byte) 12).putInt(list.length); for (int child : list) out.putInt(child); return; }
        if (value instanceof float[] list) { out.putByte((byte) 13).putInt(list.length); for (float child : list) out.putFloat(child); return; }
        throw new IllegalArgumentException("Unsupported recipe identity value: " + value.getClass());
    }

    public final class Key implements Comparable<Key> {
        private final Object[] values;
        private Key(Object[] values) { this.values = values; }
        public String fingerprint() {
            var out = com.google.common.hash.Hashing.sha256().newHasher();
            hash(out, values);
            return out.hash().toString();
        }
        @Override public int compareTo(Key other) { return arrays(values, other.values); }
    }
}
