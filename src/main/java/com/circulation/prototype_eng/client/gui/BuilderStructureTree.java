package com.circulation.prototype_eng.client.gui;

import ae2.api.orientation.BlockOrientation;
import ae2.api.stacks.AEFluidKey;
import ae2.api.stacks.AmountFormat;
import ae2.api.stacks.GenericStack;
import ae2.core.localization.LocalizationEnum;
import com.circulation.prototype_eng.api.client.structure.StructurePreviewSettings;
import com.circulation.prototype_eng.api.structure.StructureCatalogView;
import com.circulation.prototype_eng.api.structure.StructureDisplay;
import com.circulation.prototype_eng.api.structure.StructurePreviewProvider;
import com.circulation.prototype_eng.api.structure.StructureTransform;
import com.circulation.prototype_eng.client.render.GuiItemLighting;
import com.circulation.prototype_eng.container.ContainerStructureTool;
import com.circulation.prototype_eng.localization.StructureTitle;
import com.circulation.prototype_eng.localization.StructureToolText;
import com.circulation.prototype_eng.structure.StructurePickWorld;
import com.circulation.prototype_eng.structure.tool.BuilderState;
import com.circulation.prototype_eng.structure.tool.StructureBuildPlan;
import com.circulation.prototype_eng.structure.tool.StructureToolExport;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.objects.Object2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2LongLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectIntBiConsumer;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.Fluid;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * PM's clipped tree: original row slices, connections, material chooser and slice sliders.
 */
final class BuilderStructureTree {
    private static final int HEIGHT = 130;
    private final ContainerStructureTool container;
    private final Consumer<Set<BlockPos>> highlight;
    private final Object2BooleanOpenHashMap<String> expanded = new Object2BooleanOpenHashMap<>();
    private final List<Hit> hits = new ObjectArrayList<>();
    private final ObjectArrayList<Row> drawRows = new ObjectArrayList<>();
    private final IntArrayList drawDepths = new IntArrayList();
    private final GuiClip clip = new GuiClip();
    private final Map<ItemChoice, ItemStack> itemChoices = new Object2ObjectLinkedOpenHashMap<>();
    private Consumer<StructureDisplay> materialReplacement = _ -> {
    };
    private Supplier<StructurePreviewSettings> selections = () -> null;
    private StructurePreviewSettings displayedSelections;
    private Supplier<LocalizationEnum> machineTitle = () -> null;
    private ObjectIntBiConsumer<String> sliceChanged = (_, _) -> {
    };
    private List<StructureBuildPlan.Cell> cells = List.of();
    private StructureCatalogView catalog;
    private NBTTagCompound displayedData;
    private ResourceLocation displayedId;
    private String selected, pressed;
    private Row root;
    private float panX, panY, scale = 1;
    private String viewRoot, initializedRoot, highlightedPath;
    private StructureDisplay highlightedDisplay;
    private float mouseX, mouseY;
    private int dragButton = -1, lastX, lastY;
    private Hit slider;
    private BlockOrientation itemBase = BlockOrientation.NORTH_UP, itemOrientation = BlockOrientation.NORTH_UP;
    private Object itemWorld;
    private boolean materialsPending;
    private String lastMaterialClick;
    private StructureDisplay lastMaterialDisplay;
    private StructureCatalogView lastMaterialCatalog;
    private long lastMaterialClickTime;
    private float drawnPanX, drawnPanY, drawnScale = 1;

    BuilderStructureTree(ContainerStructureTool container, Consumer<Set<BlockPos>> highlight) {
        this.container = container;
        this.highlight = highlight;
    }

    private static String offset(BlockPos pos) {
        return StructureToolText.BuildInstrumentOffset.getLocal(pos.getX(), pos.getY(), pos.getZ());
    }

    private static void texturedState() {
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.color(1, 1, 1, 1);
    }

    private static void border(int x, int y, int width, int color) {
        Gui.drawRect(x, y, x + width, y + 1, color);
        Gui.drawRect(x, y + 13, x + width, y + 14, color);
        Gui.drawRect(x, y, x + 1, y + 14, color);
        Gui.drawRect(x + width - 1, y, x + width, y + 14, color);
    }

    static boolean sameSelectionData(@Nullable NBTTagCompound previous, NBTTagCompound current) {
        return previous == current || previous != null
            && Objects.equals(previous.getTag("MaterialSelections"), current.getTag("MaterialSelections"))
            && Objects.equals(previous.getTag("CellMaterialSelections"), current.getTag("CellMaterialSelections"))
            && Objects.equals(previous.getTag("SliceSelections"), current.getTag("SliceSelections"));
    }

    void onMaterialReplacement(Consumer<StructureDisplay> listener) {
        materialReplacement = listener;
    }

    void selections(Supplier<StructurePreviewSettings> current) {
        selections = current;
    }

    void onSliceChanged(ObjectIntBiConsumer<String> listener) {
        sliceChanged = listener;
    }

    void machineTitle(Supplier<LocalizationEnum> title) {
        machineTitle = title;
    }

    void openMaterials() {
        materialsPending = true;
        expandMaterials();
    }

    private void expandMaterials() {
        if (!materialsPending || root == null) return;
        var pending = new ObjectArrayList<Row>();
        pending.add(root);
        while (!pending.isEmpty()) {
            var row = pending.removeLast();
            if (row.kind == 0 || row.kind == 1) expanded.put(row.id, true);
            pending.addAll(row.children);
        }
        materialsPending = false;
    }

    private ItemStack stack(@Nullable StructureDisplay.BlockOption option, @Nullable String tileNbt) {
        var mc = Minecraft.getMinecraft();
        if (option == null || mc.world == null || mc.player == null || !Block.REGISTRY.containsKey(option.blockId()))
            return ItemStack.EMPTY;
        if (itemWorld != mc.world) {
            itemWorld = mc.world;
            itemChoices.clear();
        }
        var key = new ItemChoice(option, tileNbt);
        var cached = itemChoices.get(key);
        if (cached != null) return cached;
        var block = Block.REGISTRY.getObject(option.blockId());
        @SuppressWarnings("deprecation") var state = option.resolveProperties(block.getStateFromMeta(option.meta()));
        if (state == null) return ItemStack.EMPTY;
        state = StructureToolExport.rotateState(state, StructureTransform.between(itemBase, itemOrientation));
        ItemStack picked;
        try (var world = new StructurePickWorld(mc.world, position -> mc.world.isBlockLoaded(position, false)
            ? mc.world.getBlockState(position) : Blocks.AIR.getDefaultState())) {
            picked = world.pick(state, BuilderState.position(container.snapshot()), mc.player, tileNbt);
        }
        itemChoices.put(key, picked);
        return picked;
    }

    private String name(StructureDisplay.BlockOption option, @Nullable String tileNbt) {
        var stack = stack(option, tileNbt);
        return stack.isEmpty() ? option.blockId().toString() : stack.getDisplayName();
    }

    private boolean open(Row row) {
        return expanded.getOrDefault(row.id, row.kind == 0);
    }

    private void refresh(StructureCatalogView current, ResourceLocation id, BlockOrientation orientation) {
        var tag = container.snapshot();
        var settings = selections.get();
        if (current == catalog && Objects.equals(id, displayedId) && orientation == itemOrientation
            && Objects.equals(settings, displayedSelections) && sameSelectionData(displayedData, tag)) {
            displayedData = tag;
            return;
        }
        var slices = BuilderState.sliceCounts(tag);
        if (settings != null)
            for (var entry : settings.sliceCounts().object2IntEntrySet())
                slices.put(BuilderState.sliceKey(entry.getKey()), entry.getIntValue());
        displayedData = tag;
        displayedId = id;
        displayedSelections = settings;
        catalog = current;
        itemChoices.clear();
        itemOrientation = orientation;
        itemBase = current == null || id == null || !current.entries().containsKey(id) ? BlockOrientation.NORTH_UP
            : current.nodes().get(current.entries().get(id).node()).orientation();
        root = null;
        viewRoot = String.valueOf(id);
        if (current == null || id == null || !current.entries().containsKey(id)) return;
        var plan = StructureBuildPlan.expand(current, id, orientation, slices);
        cells = plan.cells();
        var rows = new Object2ObjectLinkedOpenHashMap<String, Row>();
        var elements11 = plan.nodes();
        for (int index11 = 0; index11 < elements11.size(); index11++) {
            var instance = elements11.get(index11);
            var node = current.nodes().get(instance.index());
            var entry = current.entries().get(node.id());
            String label = entry == null || entry.translationKey() == null ? node.id().toString() : new StructureTitle(entry.translationKey()).getLocal();
            if (instance.path().equals("0") && (entry == null || entry.translationKey() == null) && machineTitle.get() != null)
                label = machineTitle.get().getLocal();
            if (node.kind() == StructurePreviewProvider.Kind.SLICE)
                label += StructureToolText.BuildInstrumentSliceSuffix.getLocal(node.minCount(), node.maxCount(), offset(node.sliceOffset()));
            if (!instance.path().equals("0"))
                label = StructureToolText.BuildInstrumentSubstructureLabel.getLocal(label, offset(node.offset()));
            var row = new Row(instance.path(), label, 0, null, instance.path(), 0, 0, 0);
            rows.put(instance.path(), row);
            if (root == null) root = row;
            else {
                var parent = rows.get(instance.path().substring(0, instance.path().lastIndexOf('/')));
                parent.children.add(row);
            }
            if (node.kind() == StructurePreviewProvider.Kind.SLICE)
                row.children.add(new Row(instance.path() + "/slice", StructureToolText.BuildInstrumentSliceSlider.getLocal(instance.count(), node.maxCount()), 3, null, instance.path(), node.minCount(), node.maxCount(), instance.count()));
            var counts = new Object2LongLinkedOpenHashMap<MaterialChoice>();
            var elements = plan.cells();
            String descendant = instance.path() + "/";
            for (int i = 0; i < elements.size(); i++) {
                var cell = elements.get(i);
                var display = cell.display();
                if (display == null || !(cell.path().equals(instance.path()) || cell.path().startsWith(descendant))) continue;
                StructureDisplay.BlockOption choice;
                if (settings == null) choice = BuilderState.choice(tag, display, cell.position(), orientation);
                else {
                    var local = settings.cellOptions().get(cell.position());
                    int option = local != null && display.equals(local.display()) ? local.option() : settings.displayOptions().getOrDefault(display, 0);
                    choice = display.options().get(option);
                }
                counts.addTo(new MaterialChoice(display, choice), 1);
            }
            if (counts.isEmpty()) continue;
            var materials = new Row(instance.path() + "/materials", StructureToolText.BuildInstrumentMaterialsTitleWithCount.getLocal(counts.size()), 1, null, instance.path(), 0, 0, 0);
            row.children.add(materials);
            int index = 0;
            var materialsByCount = new ObjectArrayList<>(counts.object2LongEntrySet());
            materialsByCount.sort((a, b) -> Long.compare(b.getLongValue(), a.getLongValue()));
            for (int index8 = 0; index8 < materialsByCount.size(); index8++) {
                var count = materialsByCount.get(index8);
                var display = count.getKey().display;
                var choice = count.getKey().option;
                boolean alternatives = display.options().size() > 1;
                var item = stack(choice, display.tileNbt());
                var fluid = GenericStack.unwrapItemStack(item);
                var amount = fluid != null && fluid.what() instanceof AEFluidKey
                    ? fluid.what().formatAmount(Math.multiplyExact(count.getLongValue(), Fluid.BUCKET_VOLUME), AmountFormat.FULL)
                    : Long.toString(count.getLongValue());
                var materialName = fluid != null && fluid.what() instanceof AEFluidKey ? fluid.what().getDisplayName().getFormattedText() : name(choice, display.tileNbt());
                var material = new Row(materials.id + "/" + index++, (alternatives ? StructureToolText.BuildInstrumentMaterialAnyofEntry : StructureToolText.BuildInstrumentMaterialEntry).getLocal(materialName, amount), 2, display, instance.path(), 0, 0, 0);
                material.option = choice;
                materials.children.add(material);
            }
        }
        expandMaterials();
        updateHighlight();
    }

    private void updateHighlight() {
        if (highlightedPath == null) return;
        var positions = new ObjectOpenHashSet<BlockPos>();
        for (int index5 = 0; index5 < cells.size(); index5++) {
            var cell = cells.get(index5);
            if ((cell.path().equals(highlightedPath) || cell.path().startsWith(highlightedPath + "/"))
                && (highlightedDisplay == null || highlightedDisplay.equals(cell.display())))
                positions.add(cell.position());
        }
        highlight.accept(positions);
    }

    private void clampView() {
        if (hits.isEmpty()) return;
        float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
        for (int index4 = 0; index4 < hits.size(); index4++) {
            var hit = hits.get(index4);
            minX = Math.min(minX, hit.x() - 4);
            minY = Math.min(minY, hit.y() - 2);
            maxX = Math.max(maxX, hit.x() + hit.width() + 4);
            maxY = Math.max(maxY, hit.y() + 16);
        }
        if (!Objects.equals(initializedRoot, viewRoot)) {
            initializedRoot = viewRoot;
            panX = 2 - minX * scale;
            panY = 21 - minY * scale;
        }
        float width = (maxX - minX) * scale, height = (maxY - minY) * scale;
        float minPanX = width + 8 <= 185 ? (185 - width) / 2 - minX * scale : 181 - maxX * scale;
        float maxPanX = width + 8 <= 185 ? minPanX : 4 - minX * scale;
        float minPanY = height + 25 <= HEIGHT ? 21 - minY * scale : HEIGHT - 4 - maxY * scale;
        float maxPanY = height + 25 <= HEIGHT ? minPanY : 21 - minY * scale;
        panX = Math.clamp(panX, minPanX, maxPanX);
        panY = Math.clamp(panY, minPanY, maxPanY);
    }

    void draw(StructureCatalogView current, ResourceLocation id, BlockOrientation orientation, int mx, int my) {
        refresh(current, id, orientation);
        hits.clear();
        drawnPanX = panX;
        drawnPanY = panY;
        drawnScale = scale;
        mouseX = (mx - drawnPanX) / drawnScale;
        mouseY = (my - drawnPanY) / drawnScale;
        texturedState();
        if (root == null) {
            clip.draw(0, 0, 185, HEIGHT, () -> Minecraft.getMinecraft().fontRenderer.drawStringWithShadow(StructureToolText.NoStructureData.getLocal(), 4, 23, 0xff9e9e9e));
            return;
        }
        clip.draw(0, 0, 185, HEIGHT, () -> {
            GlStateManager.pushMatrix();
            try {
                GlStateManager.translate(panX, panY, 0);
                GlStateManager.scale(scale, scale, 1);
                drawRows.clear();
                drawDepths.clear();
                drawRows.add(root);
                drawDepths.add(0);
                int y = 19;
                while (!drawRows.isEmpty()) {
                    var row = drawRows.removeLast();
                    int depth = drawDepths.popInt();
                    int x = depth * 12;
                    drawRow(row, x, y);
                    if (x > 0) {
                        Gui.drawRect(x - 1, y + 6, x, y + 8, 0xfff2f2f2);
                        Gui.drawRect(x - 1, y + 8, x, y + 9, 0xff696d88);
                    }
                    y += 16;
                    if (open(row)) for (int i = row.children.size() - 1; i >= 0; i--) {
                        drawRows.add(row.children.get(i));
                        drawDepths.add(depth + 1);
                    }
                }
                for (int index7 = 0; index7 < hits.size(); index7++) {
                    var hit = hits.get(index7);
                    if (open(hit.row()) && !hit.row().children.isEmpty()) {
                        int last = hit.y() + 14;
                        for (int index6 = 0; index6 < hit.row().children.size(); index6++) {
                            var child = hit.row().children.get(index6).hit;
                            last = child.y() + 7;
                            Gui.drawRect(hit.x() + 5, last - 1, child.x() - 1, last + 1, 0xfff2f2f2);
                            Gui.drawRect(hit.x() + 5, last + 1, child.x() - 1, last + 2, 0xff696d88);
                        }
                        Gui.drawRect(hit.x() + 5, hit.y() + 14, hit.x() + 7, last, 0xfff2f2f2);
                        Gui.drawRect(hit.x() + 7, hit.y() + 14, hit.x() + 8, last, 0xff696d88);
                        for (int index2 = 0; index2 < hit.row().children.size(); index2++) {
                            var child = hit.row().children.get(index2).hit;
                            Gui.drawRect(hit.x() + 5, child.y() + 6, hit.x() + 8, child.y() + 8, 0xfff2f2f2);
                        }
                    }
                }
            } finally {
                GlStateManager.popMatrix();
            }
        });
        clampView();
        texturedState();
    }

    private void drawRow(Row row, int x, int y) {
        var mc = Minecraft.getMinecraft();
        boolean toggle = !row.children.isEmpty();
        int width = Math.max(31, 14 + (row.display == null ? 0 : 14) + mc.fontRenderer.getStringWidth(row.label) + 20 + (toggle ? 17 : 0) + (row.kind == 3 ? 72 : 0));
        var hit = row.hit;
        hit.x = x;
        hit.y = y;
        hit.width = width;
        hits.add(hit);
        if (row.id.equals(selected)) border(x, y, width, 0xff2e6bff);
        if (row.kind == 0)
            StructureToolDraw.horizontal("gui_build_instrument/tree_diagram", x, y, width, 14, 32, 13, 14, 16, 16);
        else {
            Gui.drawRect(x, y, x + width, y + 14, row.kind == 1 ? 0x1effffff : row.kind == 2 ? 0x12000000 : 0x16000000);
            if (row.kind == 1) border(x, y, width, open(row) ? 0x99a6abc6 : 0x66999db5);
        }
        texturedState();
        if (toggle) {
            boolean hover = mouseX >= x + width - 15 && mouseY >= y + 1 && mouseX < x + width - 4 && mouseY < y + 13;
            StructureToolDraw.image("gui_build_instrument/button/" + (open(row) ? "withdraw" : "expand") + "_" + (row.id.equals(pressed) ? "pressed" : hover ? "selected" : "default"), x + width - 15, y + 1, 11, 12);
        }
        if (row.display != null) {
            var icon = stack(row.option, row.display.tileNbt());
            int lighting = GuiItemLighting.capture();
            GlStateManager.pushMatrix();
            try {
                GlStateManager.translate(x + 2, y + 1, 0);
                GlStateManager.scale(.75f, .75f, 1);
                RenderHelper.enableGUIStandardItemLighting();
                mc.getRenderItem().renderItemAndEffectIntoGUI(icon, 0, 0);
                RenderHelper.disableStandardItemLighting();
            } finally {
                GlStateManager.popMatrix();
                GuiItemLighting.restore(lighting);
            }
        }
        GlStateManager.enableTexture2D();
        mc.fontRenderer.drawStringWithShadow(row.label, x + (row.display == null ? 14 : 16), y + 4, row.kind == 2 ? 0xffe6e6e6 : 0xffffffff);
        if (row.kind == 3) {
            int sx = x + width - 76;
            StructureToolDraw.horizontal("gui_states/slider/s/normal/lr_base_expand", sx, y + 2, 72, 10, 14, 5, 6, 8, 6);
            int handle = sx + 1 + (int) (63 * Math.clamp((row.value - row.min) / (double) Math.max(1L, (long) row.max - row.min), 0, 1));
            StructureToolDraw.image("gui_states/slider/s/lr_" + (slider != null && slider.row().id.equals(row.id) ? "pressed" : mouseX >= handle && mouseX <= handle + 7 && mouseY >= y + 3 && mouseY <= y + 11 ? "selected" : "default"), handle, y + 3, 7, 8);
        }
    }

    boolean press(int x, int y, int button) {
        if (x < 0 || y < 0 || x >= 185 || y >= HEIGHT) return false;
        if (button == 1 || button == 0 && y < 19) {
            lastMaterialClick = null;
            dragButton = button;
            lastX = x;
            lastY = y;
            return true;
        }
        if (button != 0) return false;
        float tx = (x - drawnPanX) / drawnScale, ty = (y - drawnPanY) / drawnScale;
        for (int index9 = 0; index9 < hits.size(); index9++) {
            var hit = hits.get(index9);
            if (hit.contains(tx, ty)) {
                var row = hit.row();
                if (hit.toggle(tx, ty)) {
                    lastMaterialClick = null;
                    pressed = row.id;
                } else if (row.kind == 3 && tx >= hit.x() + hit.width() - 76) {
                    lastMaterialClick = null;
                    slider = hit;
                    adjustSlider(tx);
                } else {
                    selected = row.id;
                    if (row != root && (row.kind == 0 || row.kind == 2)) {
                        highlightedPath = row.path;
                        highlightedDisplay = row.display;
                        updateHighlight();
                    }
                    if (row.display != null && row.display.options().size() > 1) {
                        long now = Minecraft.getSystemTime();
                        boolean twice = row.id.equals(lastMaterialClick) && row.display.equals(lastMaterialDisplay) && catalog == lastMaterialCatalog
                            && now >= lastMaterialClickTime && now - lastMaterialClickTime < 250;
                        lastMaterialClick = twice ? null : row.id;
                        lastMaterialDisplay = row.display;
                        lastMaterialCatalog = catalog;
                        lastMaterialClickTime = now;
                        if (twice) materialReplacement.accept(row.display);
                    } else lastMaterialClick = null;
                }
                return true;
            }
        }
        if (selected == null) return false;
        selected = null;
        highlightedPath = null;
        highlightedDisplay = null;
        lastMaterialClick = null;
        highlight.accept(Set.of());
        return true;
    }

    void drag(int x, int y, int button) {
        if (dragButton == button) {
            panX += x - lastX;
            panY += y - lastY;
            lastX = x;
            lastY = y;
            clampView();
        }
        if (slider != null) adjustSlider((x - drawnPanX) / drawnScale);
    }

    private void adjustSlider(float tx) {
        var row = slider.row();
        double fraction = Math.clamp((tx - slider.x() - slider.width() + 75) / 63d, 0, 1);
        sliceChanged.accept(row.path, Math.toIntExact(row.min + Math.round(((long) row.max - row.min) * fraction)));
    }

    void release(int x, int y, int button) {
        if (button == 0 && pressed != null) for (int index1 = 0; index1 < hits.size(); index1++) {
            var hit = hits.get(index1);
            if (hit.row().id.equals(pressed) && hit.toggle((x - drawnPanX) / drawnScale, (y - drawnPanY) / drawnScale))
                expanded.put(pressed, !open(hit.row()));
        }
        pressed = null;
        slider = null;
        if (dragButton == button) dragButton = -1;
    }

    boolean wheel(int x, int y, int delta) {
        if (x < 0 || y < 0 || x >= 185 || y >= HEIGHT) return false;
        lastMaterialClick = null;
        int direction = Integer.signum(delta);
        if (GuiScreen.isCtrlKeyDown()) scale = Math.clamp(scale + direction * .1f, .5f, 2f);
        else if (GuiScreen.isShiftKeyDown()) panX += direction * 12;
        else panY += direction * 12;
        clampView();
        return true;
    }

    List<String> tooltip(int x, int y) {
        if (x < 0 || y < 0 || x >= 185 || y >= HEIGHT) return List.of();
        float tx = (x - drawnPanX) / drawnScale, ty = (y - drawnPanY) / drawnScale;
        for (int index3 = 0; index3 < hits.size(); index3++) {
            var hit = hits.get(index3);
            if (hit.contains(tx, ty) && hit.row().display != null && hit.row().display.options().size() > 1)
                return List.of(StructureToolText.BuildInstrumentDoubleClickReplaceAll.getLocal());
        }
        return List.of();
    }

    private record ItemChoice(StructureDisplay.BlockOption option, @Nullable String tileNbt) {
    }

    private record MaterialChoice(StructureDisplay display, StructureDisplay.BlockOption option) {
    }

    static final class Row {
        final String id, label;
        final int kind;
        final StructureDisplay display;
        final String path;
        final int min, max, value;
        final List<Row> children = new ObjectArrayList<>();
        final Hit hit = new Hit(this);
        StructureDisplay.BlockOption option;

        Row(String id, String label, int kind, StructureDisplay display, String path, int min, int max, int value) {
            this.id = id;
            this.label = label;
            this.kind = kind;
            this.display = display;
            this.path = path;
            this.min = min;
            this.max = max;
            this.value = value;
        }
    }

    private static final class Hit {
        private final Row row;
        private int x, y, width;

        private Hit(Row row) {
            this.row = row;
        }

        Row row() {
            return row;
        }

        int x() {
            return x;
        }

        int y() {
            return y;
        }

        int width() {
            return width;
        }

        boolean contains(float px, float py) {
            return px >= x && py >= y && px <= x + width && py <= y + 14;
        }

        boolean toggle(float px, float py) {
            return !row.children.isEmpty() && px >= x + width - 15 && px <= x + width - 4 && py >= y + 1 && py <= y + 13;
        }

    }

}
