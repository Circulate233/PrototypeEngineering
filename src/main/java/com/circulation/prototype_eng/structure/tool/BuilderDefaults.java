package com.circulation.prototype_eng.structure.tool;

import ae2.api.orientation.BlockOrientation;
import com.circulation.prototype_eng.api.structure.StructureTransform;
import com.circulation.prototype_eng.util.BlockPos2ObjectMap;

import com.circulation.prototype_eng.api.structure.StructureDisplay;
import net.minecraft.util.math.BlockPos;
import java.util.List;
import java.util.Map;

public final class BuilderDefaults {
    public static final BuilderDefaults EMPTY = new BuilderDefaults(Map.of(), List.of());
    private final Map<String, String> materials;
    private final List<Cell> cells;
    private final BlockOrientation orientation;

    public BuilderDefaults(Map<String, String> materials, List<Cell> cells) {
        this(materials, cells, BlockOrientation.NORTH_UP);
    }
    public BuilderDefaults(Map<String, String> materials, List<Cell> cells, BlockOrientation orientation) {
        this.orientation = java.util.Objects.requireNonNull(orientation);
        this.materials = Map.copyOf(materials);
        this.cells = List.copyOf(cells);
        validate();
    }

    public Map<String, String> materials() { return materials; }
    public List<Cell> cells() { return cells; }
    public String orientation() { return orientation.name(); }

    private void validate() {
        materials.forEach((key, option) -> {
            if (key == null || key.isEmpty() || option == null || option.isEmpty())
                throw new IllegalArgumentException("Invalid builder material default");
        });
        for (var cell : cells)
            if (cell == null || cell.material == null || cell.material.isEmpty() || cell.option == null || cell.option.isEmpty())
                throw new IllegalArgumentException("Invalid builder cell default");
    }

    public Selection selection(BlockOrientation actual) {
        if (materials.isEmpty() && cells.isEmpty()) return Selection.EMPTY;
        var rotation = StructureTransform.between(
            orientation, actual);
        BlockPos2ObjectMap<Cell> local = cells.isEmpty() ? BlockPos2ObjectMap.emptyMap() : new BlockPos2ObjectMap<>(cells.size());
        for (var cell : cells) {
            if (local.putIfAbsent(rotation.apply(cell.position), cell) != null)
                throw new IllegalArgumentException("Duplicate client builder cell default");
        }
        return new Selection(materials, local);
    }

    public static final class Selection {
        public static final Selection EMPTY = new Selection(Map.of(), BlockPos2ObjectMap.emptyMap());
        private final Map<String, String> materials;
        private final BlockPos2ObjectMap<Cell> cells;
        private Selection(Map<String, String> materials, BlockPos2ObjectMap<Cell> cells) {
            this.materials = materials; this.cells = cells;
        }
        public boolean hasCells() { return !cells.isEmpty(); }
        public StructureDisplay.BlockOption choice(StructureDisplay display, BlockPos position) {
            var local = position == null ? null : cells.get(position);
            if (local != null && !local.material.equals(display.key()))
                throw new IllegalArgumentException("Client builder cell does not match the structure material: " + position);
            String key = local == null ? materials.get(display.key()) : local.option;
            if (key == null) return display.options().getFirst();
            int index = BuilderState.optionIndex(display, key);
            if (index < 0) throw new IllegalArgumentException("Client builder default is not in structure alternatives: " + display.key());
            return display.options().get(index);
        }
    }

    public static final class Cell {
        private final long position;
        private final String material;
        private final String option;
        public Cell(BlockPos position, String material, String option) {
            this.position = position.toLong(); this.material = material; this.option = option;
        }
        public long position() { return position; }
        public String material() { return material; }
        public String option() { return option; }
    }
}
