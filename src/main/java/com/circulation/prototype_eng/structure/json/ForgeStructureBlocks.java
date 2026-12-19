package com.circulation.prototype_eng.structure.json;

import com.circulation.prototype_eng.api.structure.StructureDisplay;
import com.circulation.prototype_eng.api.structure.StructurePredicate;
import com.circulation.prototype_eng.api.structure.StructurePredicates;
import com.circulation.prototype_eng.api.structure.json.StructureBlockResolver;
import com.circulation.prototype_eng.api.structure.json.StructureResolution;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.ResourceLocation;

import java.util.*;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Pattern;

public final class ForgeStructureBlocks implements StructureBlockResolver {
    private final Function<ResourceLocation, Block> lookup;
    private final Supplier<List<ResourceLocation>> registryIds;
    private Cache cache;

    public ForgeStructureBlocks() {
        this(id -> Block.REGISTRY.containsKey(id) ? Block.REGISTRY.getObject(id) : null,
            () -> new ArrayList<>(Block.REGISTRY.getKeys()));
    }

    ForgeStructureBlocks(Function<ResourceLocation, Block> lookup, Supplier<List<ResourceLocation>> registryIds) {
        this.lookup = lookup;
        this.registryIds = registryIds;
    }

    private <T> T isolated(Supplier<T> action) {
        try (var _ = StructureResolution.open(this)) {
            return action.get();
        }
    }

    private Cache cache() {
        if (cache == null) cache = new Cache();
        return cache;
    }

    @Override
    public void resolutionFinished() {
        cache = null;
    }

    private static <K, V> V cached(Map<K, Result<V>> cache, K key, Supplier<V> resolve) {
        var result = cache.get(key);
        if (result == null) {
            result = new Result<>(resolve);
            cache.put(key, result);
        }
        return result.get();
    }

    private Block findBlock(ResourceLocation id) {
        return cached(cache().blocks, id, () -> lookup.apply(id));
    }

    Block nativeBlock(ResourceLocation id) {
        var block = findBlock(id);
        if (block == null) throw new IllegalArgumentException("Unknown block ID: " + id);
        return block;
    }

    @SuppressWarnings("deprecation")
    private IBlockState baseState(ResourceLocation id, int meta) {
        return cached(cache().baseStates, new MetaKey(id, meta), () -> {
            if (meta < 0 || meta > 15) throw new IllegalArgumentException("Block metadata must be in 0..15");
            var block = nativeBlock(id);
            var state = block.getStateFromMeta(meta);
            if (block.getMetaFromState(state) != meta)
                throw new IllegalArgumentException("Metadata " + meta + " is not representable by block " + id);
            return state;
        });
    }

    private IBlockState nativeState(ResourceLocation id, int meta, Map<String, String> properties) {
        if (properties.isEmpty()) return baseState(id, meta);
        return cached(cache().states, new StateKey(id, meta, properties), () ->
            new StructureDisplay.BlockOption(id, meta, Map.of(), properties).applyProperties(baseState(id, meta)));
    }

    @Override
    public StructurePredicate block(ResourceLocation id) {
        if (StructureResolution.current() != this) return isolated(() -> block(id));
        return cached(cache().blockPredicates, id, () -> membership(List.of(nativeBlock(id))));
    }

    @Override
    public StructurePredicate state(IBlockState state) {
        if (StructureResolution.current() != this) return isolated(() -> state(state));
        return cached(cache().nativePredicates, state, () -> StructurePredicates.state(state));
    }

    @Override
    public StructurePredicate state(ResourceLocation id, int meta, Map<String, String> nbt) {
        return state(id, meta, nbt, Map.of());
    }

    @Override
    public StructurePredicate state(ResourceLocation id, int meta, Map<String, String> nbt, Map<String, String> properties) {
        if (StructureResolution.current() != this) return isolated(() -> state(id, meta, nbt, properties));
        var state = nativeState(id, meta, properties);
        if (nbt.isEmpty()) return state(state);
        return cached(cache().predicates, new NativeKey(state, nbt),
            () -> StructurePredicates.all(List.of(state(state), StructurePredicates.nbt(nbt))));
    }

    @Override
    public StructurePredicate resolveState(ResourceLocation id, int meta, Map<String, String> nbt, Map<String, String> properties) {
        return state(id, meta, nbt, properties);
    }

    @Override
    public StructureDisplay.BlockOption displayState(ResourceLocation id, int meta, Map<String, String> nbt) {
        return displayState(id, meta, nbt, Map.of());
    }

    @Override
    public StructureDisplay.BlockOption displayState(ResourceLocation id, int meta, Map<String, String> nbt, Map<String, String> properties) {
        if (StructureResolution.current() != this) return isolated(() -> displayState(id, meta, nbt, properties));
        var state = nativeState(id, meta, properties);
        return cached(cache().displays, new NativeKey(state, nbt), () -> StructureDisplay.BlockOption.of(state, nbt));
    }

    private static final Pattern LITERAL_ID = Pattern.compile("[a-z0-9_-]+:[a-z0-9/_-]+");

    private List<Block> literalChoices(String expression) {
        int start = expression.startsWith("^") ? 1 : 0;
        int end = expression.endsWith("$") ? expression.length() - 1 : expression.length();
        if (expression.startsWith("(?:", start) && end > start + 3 && expression.charAt(end - 1) == ')') {
            start += 3;
            end--;
        }
        var matcher = LITERAL_ID.matcher(expression);
        var ids = new ArrayList<ResourceLocation>();
        while (true) {
            int separator = expression.indexOf('|', start);
            int limit = separator < 0 ? end : separator;
            if (!matcher.region(start, limit).matches()) return null;
            ids.add(new ResourceLocation(expression.substring(start, limit)));
            if (separator < 0) break;
            start = separator + 1;
        }
        ids.sort(null);
        var result = new ArrayList<Block>(ids.size());
        ResourceLocation previous = null;
        for (var id : ids) {
            if (!id.equals(previous)) {
                var block = findBlock(id);
                if (block != null && block != Blocks.AIR) result.add(block);
                previous = id;
            }
        }
        return result;
    }

    private List<Block> expand(String expression) {
        return cached(cache().regexBlocks, expression, () -> {
            var literals = literalChoices(expression);
            if (literals != null) return literals;
            var matcher = Pattern.compile(expression).matcher("");
            var result = new ArrayList<Block>();
            if (cache().sortedIds == null) {
                var ids = registryIds.get();
                ids.sort(Comparator.naturalOrder());
                cache().sortedIds = ids;
                cache().idStrings = new String[ids.size()];
                for (int i = 0; i < ids.size(); i++) cache().idStrings[i] = ids.get(i).toString();
            }
            var cached = cache();
            for (int i = 0; i < cached.sortedIds.size(); i++) {
                if (matcher.reset(cached.idStrings[i]).matches()) {
                    var block = nativeBlock(cached.sortedIds.get(i));
                    if (block != Blocks.AIR) result.add(block);
                }
            }
            return result;
        });
    }

    StructurePredicate membership(List<Block> blocks) {
        return cached(cache().memberships, blocks, () -> StructurePredicates.blocks(blocks));
    }

    @Override
    public StructurePredicate regex(String expression) {
        if (StructureResolution.current() != this) return isolated(() -> regex(expression));
        return cached(cache().regexPredicates, expression, () -> membership(expand(expression)));
    }

    @Override
    public List<StructureDisplay.BlockOption> displayRegex(String expression) {
        if (StructureResolution.current() != this) return isolated(() -> displayRegex(expression));
        return cached(cache().regexDisplays, expression, () -> {
            var result = new ArrayList<StructureDisplay.BlockOption>();
            var blocks = expand(expression);
            for (int i = 0; i < Math.min(blocks.size(), 32); i++)
                result.add(displayState(blocks.get(i).getRegistryName(), 0, Map.of()));
            return Collections.unmodifiableList(result);
        });
    }

    private record MetaKey(ResourceLocation id, int meta) {}
    private record StateKey(ResourceLocation id, int meta, Map<String, String> properties) {}
    private record NativeKey(IBlockState state, Map<String, String> nbt) {}

    private static final class Result<T> {
        private T value;
        private RuntimeException failure;
        Result(Supplier<T> resolve) {
            try { value = resolve.get(); }
            catch (RuntimeException problem) { failure = problem; }
        }
        T get() {
            if (failure != null) throw failure;
            return value;
        }
    }

    private static final class Cache {
        final Map<ResourceLocation, Result<Block>> blocks = new HashMap<>();
        final Map<MetaKey, Result<IBlockState>> baseStates = new HashMap<>();
        final Map<StateKey, Result<IBlockState>> states = new HashMap<>();
        final Map<List<Block>, Result<StructurePredicate>> memberships = new HashMap<>();
        final Map<ResourceLocation, Result<StructurePredicate>> blockPredicates = new HashMap<>();
        final Map<IBlockState, Result<StructurePredicate>> nativePredicates = new IdentityHashMap<>();
        final Map<NativeKey, Result<StructurePredicate>> predicates = new HashMap<>();
        final Map<NativeKey, Result<StructureDisplay.BlockOption>> displays = new HashMap<>();
        final Map<String, Result<List<Block>>> regexBlocks = new HashMap<>();
        final Map<String, Result<StructurePredicate>> regexPredicates = new HashMap<>();
        final Map<String, Result<List<StructureDisplay.BlockOption>>> regexDisplays = new HashMap<>();
        List<ResourceLocation> sortedIds;
        String[] idStrings;
    }
}
