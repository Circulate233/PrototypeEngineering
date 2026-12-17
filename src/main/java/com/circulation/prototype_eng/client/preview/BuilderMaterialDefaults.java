package com.circulation.prototype_eng.client.preview;

import com.circulation.prototype_eng.api.client.structure.*;
import com.circulation.prototype_eng.api.structure.*;
import com.circulation.prototype_eng.structure.tool.*;
import it.unimi.dsi.fastutil.ints.*;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import java.util.*;

public final class BuilderMaterialDefaults {
    private final StructurePreviews service;
    private final StructureCatalogView generation;
    private final StructurePreviewSettings choices;
    private IntArrayList nodes = new IntArrayList();
    private IntOpenHashSet visited = new IntOpenHashSet();
    private Map<String, String> materials = new HashMap<>();
    private Map<StructureDisplay.BlockOption, String> keys = new HashMap<>();
    private Iterator<StructureCatalogView.Entry> definitions;
    private Int2ObjectOpenHashMap<StructureCatalogView.Entry> byNode = new Int2ObjectOpenHashMap<>();
    private StructureCatalogView.Entry definition;
    private StructureCatalogView.Node node;
    private int cursor, child, cell;
    private BuilderDefaults result;

    public BuilderMaterialDefaults(StructurePreviews service, ResourceLocation structure, StructurePreviewSettings choices) {
        this.service = service;
        this.generation = Objects.requireNonNull(service.catalogView());
        this.choices = choices;
        var root = Objects.requireNonNull(generation.entries().get(structure), "Unknown construction structure: " + structure);
        definitions = generation.entries().values().iterator();
        nodes.add(root.node());
        visited.add(root.node());
    }

    public boolean complete() { return result != null; }
    public BuilderDefaults result() {
        if (!complete()) throw new IllegalStateException("Builder defaults are not ready");
        if (service.catalogView() != generation) throw new IllegalStateException("Builder defaults catalog changed");
        return result;
    }

    public void advance(int budget) {
        if (service.catalogView() != generation) throw new IllegalStateException("Builder defaults catalog changed");
        while (budget-- > 0 && result == null) {
            if (definitions.hasNext()) {
                var entry = definitions.next();
                byNode.put(entry.node(), entry);
            } else if (node != null && cell < node.cells().size()) {
                var position = node.cells().get(cell++);
                var display = definition == null ? node.displays().get(position)
                    : definition.displays().getOrDefault(position, node.displays().get(position));
                if (display == null || display.options().size() < 2 || materials.containsKey(display.key())) continue;
                int option = choices.displayOptions().getInt(display);
                materials.put(display.key(), keys.computeIfAbsent(display.options().get(option), BuilderState::optionKey));
            } else if (node != null && child < node.children().size()) {
                int index = node.children().getInt(child++);
                if (visited.add(index)) nodes.add(index);
            } else if (cursor < nodes.size()) {
                int index = nodes.getInt(cursor++);
                node = generation.nodes().get(index);
                definition = byNode.get(index);
                child = cell = 0;
            } else {
                var cells = new ArrayList<BuilderDefaults.Cell>();
                for (var entries = choices.cellOptions().fastIterator(); entries.hasNext();) {
                    var entry = entries.next();
                    var selected = entry.getValue();
                    cells.add(new BuilderDefaults.Cell(BlockPos.fromLong(entry.getLongKey()), selected.display().key(),
                        keys.computeIfAbsent(selected.display().options().get(selected.option()), BuilderState::optionKey)));
                }
                var slices = new it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap<String>();
                for (var entry : choices.sliceCounts().object2IntEntrySet())
                    slices.put(BuilderState.sliceKey(entry.getKey()), entry.getIntValue());
                result = new BuilderDefaults(materials, cells, choices.orientation(), slices);
                materials = null; keys = null; nodes = null; visited = null; byNode = null; definitions = null; definition = null; node = null;
            }
        }
    }
}
