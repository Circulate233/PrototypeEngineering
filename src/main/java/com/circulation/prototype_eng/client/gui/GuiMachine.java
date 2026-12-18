package com.circulation.prototype_eng.client.gui;

import ae2.client.Point;
import ae2.client.gui.AEBaseGui;
import ae2.client.gui.widgets.ITooltip;
import ae2.client.gui.widgets.Scrollbar;
import com.circulation.prototype_eng.api.machine.ControllerInventory;
import com.circulation.prototype_eng.api.machine.workslot.WorkSlotStatus;
import com.circulation.prototype_eng.container.ContainerMachine;
import com.circulation.prototype_eng.container.MachineGuiInfo;
import com.circulation.prototype_eng.container.MachineGuiSnapshot;
import com.circulation.prototype_eng.localization.MachineGuiText;
import com.circulation.prototype_eng.localization.NetworkCenterGuiText;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiUtilRenderComponents;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.translation.LanguageMap;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.input.Mouse;

import java.awt.Rectangle;
import java.io.IOException;
import java.util.List;

/**
 * Default controller status and process roster in the original PM panel geometry.
 */
public final class GuiMachine extends AEBaseGui<ContainerMachine> {
    private static final ResourceLocation MAIN = GuiAtlas.texture("gui_controller_a");
    private static final ResourceLocation PROGRESS = GuiAtlas.texture("gui_controller_states");
    private static final int LIST_X = 27, LIST_Y = 8, ROW_HEIGHT = 33, LIST_HEIGHT = 238;
    private static final int SCROLL_X = 120, SCROLL_WIDTH = 13;
    private static final int INFO_X = 144, INFO_Y = 27, INFO_ROW_HEIGHT = 13, INFO_VISIBLE_ROWS = 10;
    private static final int INFO_SCROLL_X = 365, INFO_SCROLL_WIDTH = 7;
    private static final int INFO_HEIGHT = INFO_VISIBLE_ROWS * INFO_ROW_HEIGHT;
    private static final int INFO_WIDTH = INFO_SCROLL_X - INFO_X - 4;
    private final InfoScrollbar infoScrollbar = new InfoScrollbar();
    private final ITextComponent[] messages = new ITextComponent[MachineGuiSnapshot.MAX_ROWS];
    private final String[] statuses = new String[MachineGuiSnapshot.MAX_ROWS];
    private MachineGuiSnapshot displayed = MachineGuiSnapshot.EMPTY;
    private long translationTime;
    private MachineGuiInfo laidOutInfo = MachineGuiInfo.EMPTY;
    private int networkRows;
    private @Nullable String networkBlock;
    private List<String> extraInfo = List.of();
    private int scrollIndex;
    private int requestedOffset = -1;
    private boolean dragging;
    private int dragOffset;

    public GuiMachine(ContainerMachine container, InventoryPlayer player) {
        super(container, player);
        xSize = 384;
        ySize = 256;
        widgets.add("mainPage", new PageTab(0, 0, 0), new Point(0, 0));
        widgets.add("infoScroll", infoScrollbar);
    }

    @Override
    public void initGui() {
        super.initGui();
        translationTime = -1;
        updateView();
    }

    private int maxScroll() {
        return Math.max(0, container.snapshot.totalSlots() - MachineGuiSnapshot.MAX_ROWS);
    }

    private void updateView() {
        scrollIndex = Math.clamp(scrollIndex, 0, maxScroll());
        if (scrollIndex != requestedOffset) {
            requestedOffset = scrollIndex;
            container.requestView(scrollIndex, MachineGuiSnapshot.MAX_ROWS);
        }
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        updateView();
    }

    @Override
    protected void updateBeforeRender() {
        super.updateBeforeRender();
        long current = LanguageMap.instance.getLastUpdateTimeInMilliseconds();
        boolean translated = current != translationTime;
        translationTime = current;
        updateMessages(translated);
        if (translated) container.consumption.invalidateText();
        var info = container.guiInfo();
        if (translated || info != laidOutInfo) {
            var lines = info.lines();
            if (lines.isEmpty()) {
                extraInfo = List.of();
            } else {
                var wrapped = new ObjectArrayList<String>(lines.size());
                for (int i = 0; i < lines.size(); i++) {
                    var split = GuiUtilRenderComponents.splitText(lines.get(i), INFO_WIDTH, fontRenderer, true, true);
                    for (int row = 0; row < split.size(); row++) wrapped.add(split.get(row).getFormattedText());
                }
                extraInfo = wrapped;
            }
            laidOutInfo = info;
        }
        var snapshot = container.snapshot;
        int standard = 1 + (snapshot.formed() || snapshot.details().mismatchPosition() != null ? 1 : 0)
            + (snapshot.active() ? 2 : 0);
        var blocked = NetworkCenterGuiText.blocked(container.networkState, container.networkRequired, snapshot.overallStatus());
        networkBlock = blocked == null ? null : blocked.getLocal();
        networkRows = !container.networkRequired && container.networkState == null ? 0
            : container.networkName.isEmpty() ? 1 : 3 + container.consumption.rows().size();
        infoScrollbar.showRows(standard + networkRows + extraInfo.size());
    }

    private void updateMessages(boolean translated) {
        var snapshot = container.snapshot;
        if (snapshot == displayed && !translated) return;
        var previous = displayed.entries();
        var entries = snapshot.entries();
        for (int row = 0; row < entries.size(); row++) {
            var entry = entries.get(row);
            if (!translated && row < previous.size()) {
                var old = previous.get(row);
                if (old.status() == entry.status() && old.messageJson().equals(entry.messageJson())) continue;
            }
            var component = entry.message();
            messages[row] = component;
            statuses[row] = MachineGuiText.reason(entry, component);
        }
        for (int row = entries.size(); row < previous.size(); row++) {
            messages[row] = null;
            statuses[row] = null;
        }
        displayed = snapshot;
    }

    @Override
    public void drawBG(int x, int y, int mouseX, int mouseY, float partialTicks) {
        GuiAtlas.draw(MAIN, x + 19, y, 19, 0, 365, 256, 384, 256);
        GuiAtlas.draw(MAIN, x, y, 0, 0, 19, 22, 384, 256);
        drawRect(x + 140, y + 9, x + 376, y + 165, 0x4c424242);
        if (infoScrollbar.isVisible())
            drawRect(x + INFO_SCROLL_X, y + INFO_Y, x + INFO_SCROLL_X + INFO_SCROLL_WIDTH, y + INFO_Y + INFO_HEIGHT, 0x3f000000);
        for (int row = 0; row < container.snapshot.entries().size(); row++) {
            int top = y + LIST_Y + row * ROW_HEIGHT;
            GuiAtlas.draw(PROGRESS, x + LIST_X, top, 0, 0, 89, ROW_HEIGHT, 256, 256);
            int filled = container.snapshot.entries().get(row).percent() * 89 / 100;
            if (filled > 0) GuiAtlas.draw(PROGRESS, x + LIST_X, top, 0, 34, filled, ROW_HEIGHT, 256, 256);
        }
    }

    @Override
    @SuppressWarnings("DataFlowIssue") // The container constructor sets its AE title before this GUI opens.
    public void drawFG(int x, int y, int mouseX, int mouseY) {
        GuiLabel.draw(fontRenderer, container.getGuiTitle().getFormattedText(), 144, 13, 228, 10, 0xffffff, true);
        var snapshot = container.snapshot;
        drawInfo(snapshot);
        for (int row = 0; row < snapshot.entries().size(); row++) {
            var entry = snapshot.entries().get(row);
            int top = LIST_Y + row * ROW_HEIGHT;
            boolean idle = entry.recipe().isEmpty();
            boolean error = entry.status() == WorkSlotStatus.FAILED || entry.status() == WorkSlotStatus.BLOCKED;
            String label = I18n.format(entry.name());
            fontRenderer.drawString(fontRenderer.trimStringToWidth(label, idle ? 81 : 51), LIST_X + 4, top + 4, 0xffffff);
            if (!idle) {
                String percent = entry.percent() + "%";
                fontRenderer.drawString(percent, LIST_X + 85 - fontRenderer.getStringWidth(percent), top + 4, error ? 0xff5555 : 0x55ff55);
            }
            boolean waiting = networkBlock != null && entry.status() == WorkSlotStatus.IDLE;
            String status = waiting ? networkBlock : statuses[row];
            fontRenderer.drawString(fontRenderer.trimStringToWidth(status, 81), LIST_X + 4, top + 16,
                error || waiting ? 0xff5555 : idle ? 0xaaaaaa : 0xffffff);
        }
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        for (int slot = 0; slot < ControllerInventory.CAPACITY; slot++)
            if (!container.isControllerSlotAvailable(slot)) {
                int left = ContainerMachine.inventoryX(slot);
                int top = ContainerMachine.inventoryY(slot);
                drawRect(left, top, left + 16, top + 16, 0xa0ffffff);
            }
        GlStateManager.enableDepth();
        GlStateManager.enableLighting();
        if (maxScroll() > 0) {
            int handleY = handleY();
            boolean hover = isPointInRegion(SCROLL_X, handleY, SCROLL_WIDTH, 15, mouseX, mouseY);
            mc.getTextureManager().bindTexture(GuiAtlas.STATES);
            GlStateManager.color(1, 1, 1, 1);
            Gui.drawScaledCustomSizeModalRect(SCROLL_X, handleY, dragging ? 172 : hover ? 159 : 146, 1,
                13, 15, SCROLL_WIDTH, 15, 256, 256);
        }
    }

    private void drawInfo(MachineGuiSnapshot snapshot) {
        var details = snapshot.details();
        int index = 0;
        drawInfoLabel(index++, MachineGuiText.Structure.getLocal((snapshot.formed() ? MachineGuiText.Formed : MachineGuiText.NotFormed).getLocal()),
            snapshot.formed() ? 0x55ff55 : 0xff5555);
        var mismatch = details.mismatchPosition();
        if (!snapshot.formed() && mismatch != null)
            drawInfoLabel(index++, MachineGuiText.StructureMismatch.getLocal(mismatch.getX(), mismatch.getY(), mismatch.getZ()), 0xff5555);
        if (snapshot.formed())
            drawInfoLabel(index++, MachineGuiText.Status.getLocal(machineStatus(snapshot)), 0xe0e0e0);
        if (snapshot.active()) {
            drawInfoLabel(index++, details.crossRecipe() ? MachineGuiText.Recipes.getLocal(details.running())
                : MachineGuiText.Threads.getLocal(details.running(), details.threadLimit()), 0xe0e0e0);
            drawInfoLabel(index++, MachineGuiText.Parallelism.getLocal(details.usedParallelism(), details.parallelismLimit()), 0xe0e0e0);
        }
        if (networkRows != 0) {
            var state = NetworkCenterGuiText.status(container.networkState);
            if (container.networkName.isEmpty()) {
                drawInfoLabel(index++, MachineGuiText.Network.getLocal(state.getLocal()), 0xff5555);
            } else {
                drawInfoLabel(index++, MachineGuiText.Network.getLocal(container.networkName), 0xe0e0e0);
                drawInfoLabel(index++, MachineGuiText.NetworkLevel.getLocal(container.networkLevel), 0xe0e0e0);
                drawInfoLabel(index++, MachineGuiText.NetworkConcurrency.getLocal(container.concurrencyUsed, container.concurrency),
                    state == NetworkCenterGuiText.NoConcurrency ? 0xff5555 : 0xe0e0e0);
                var resources = container.consumption.rows();
                for (int i = 0; i < resources.size(); i++) {
                    var row = resources.get(i);
                    drawInfoLabel(index++, MachineGuiText.NetworkConsumption.getLocal(row.name(), row.capacityText()), 0xe0e0e0);
                }
            }
        }
        int first = infoScrollbar.getCurrentScroll();
        int end = Math.min(extraInfo.size(), first + INFO_VISIBLE_ROWS - index);
        for (int i = Math.max(0, first - index); i < end; i++) {
            int row = index + i - first;
            fontRenderer.drawString(extraInfo.get(i), INFO_X, INFO_Y + row * INFO_ROW_HEIGHT + 1, 0xe0e0e0);
        }
    }

    private String machineStatus(MachineGuiSnapshot snapshot) {
        if (!snapshot.active()) return MachineGuiText.Inactive.getLocal();
        if (networkBlock != null) return networkBlock;
        return MachineGuiText.status(snapshot.overallStatus()).getLocal();
    }

    private void drawInfoLabel(int index, String text, int color) {
        int row = index - infoScrollbar.getCurrentScroll();
        if (row >= 0 && row < INFO_VISIBLE_ROWS)
            GuiLabel.draw(fontRenderer, text, INFO_X, INFO_Y + row * INFO_ROW_HEIGHT, INFO_WIDTH, 10, color, false);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        super.drawScreen(mouseX, mouseY, partialTicks);
        if (isPointInRegion(LIST_X, LIST_Y, 89, LIST_HEIGHT, mouseX, mouseY)) {
            int row = (mouseY - guiTop - LIST_Y) / ROW_HEIGHT;
            if (row < container.snapshot.entries().size()) {
                var entry = container.snapshot.entries().get(row);
                var lines = new ObjectArrayList<String>(3);
                String reason = networkBlock != null && entry.status() == WorkSlotStatus.IDLE ? networkBlock : statuses[row];
                if (fontRenderer.getStringWidth(reason) > 81) lines.add(reason);
                if (!entry.recipe().isEmpty()) lines.add(entry.recipe());
                if (entry.parallelism() > 0) lines.add(MachineGuiText.RecipeParallelism.getLocal(entry.parallelism()));
                if (!lines.isEmpty()) drawHoveringText(lines, mouseX, mouseY);
            }
        }
        var component = messageAt(mouseX, mouseY);
        if (component != null) handleComponentHover(component, mouseX, mouseY);
    }

    private @Nullable ITextComponent messageAt(int mouseX, int mouseY) {
        if (!isPointInRegion(LIST_X + 4, LIST_Y, 81, LIST_HEIGHT, mouseX, mouseY)) return null;
        int row = (mouseY - guiTop - LIST_Y) / ROW_HEIGHT;
        if (row >= container.snapshot.entries().size() || (mouseY - guiTop - LIST_Y) % ROW_HEIGHT < 16) return null;
        updateMessages(false);
        var message = messages[row];
        if (message == null) return null;
        int target = mouseX - guiLeft - LIST_X - 4 - fontRenderer.getStringWidth(MachineGuiText.ErrorWithMessage.getLocal(""));
        if (target < 0) return null;
        int width = 0;
        for (var part : message) {
            width += fontRenderer.getStringWidth(part.getStyle().getFormattingCode() + part.getUnformattedComponentText());
            if (target < width) return part;
        }
        return null;
    }

    private int handleY() {
        return LIST_Y + (int) Math.round(223.0 * scrollIndex / Math.max(1, maxScroll()));
    }

    @Override
    protected void actionPerformed(@NotNull GuiButton button) throws IOException {
        if (button instanceof PageTab) {
            dragging = false;
        } else super.actionPerformed(button);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) throws IOException {
        var component = messageAt(mouseX, mouseY);
        if (button == 0 && component != null && handleComponentClick(component)) return;
        if (button == 0 && maxScroll() > 0 && isPointInRegion(SCROLL_X, handleY(), SCROLL_WIDTH, 15, mouseX, mouseY)) {
            dragging = true;
            dragOffset = mouseY - guiTop - handleY();
            mc.getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(SoundEvents.UI_BUTTON_CLICK, 1));
            return;
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int button, long elapsed) {
        if (dragging && button == 0) {
            scrollIndex = (int) Math.round(Math.clamp(mouseY - guiTop - LIST_Y - dragOffset, 0, 223) / 223.0 * maxScroll());
            updateView();
            return;
        }
        super.mouseClickMove(mouseX, mouseY, button, elapsed);
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int button) {
        if (button == 0) dragging = false;
        super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        int mouseX = Mouse.getEventX() * width / mc.displayWidth;
        int mouseY = height - Mouse.getEventY() * height / mc.displayHeight - 1;
        if (wheel != 0 && isPointInRegion(LIST_X, LIST_Y, SCROLL_X + SCROLL_WIDTH - LIST_X, LIST_HEIGHT, mouseX, mouseY)) {
            scrollIndex -= Integer.signum(wheel);
            updateView();
        }
    }

    static final class InfoScrollbar extends Scrollbar {
        private static final Point TRACK = new Point(INFO_SCROLL_X, INFO_Y);

        InfoScrollbar() {
            super(Scrollbar.SMALL);
            setPosition(TRACK);
            setHeight(INFO_HEIGHT);
            setVisible(false);
        }

        void showRows(int count) {
            int max = Math.max(0, count - INFO_VISIBLE_ROWS);
            setRange(0, max, 1);
            if (max == 0 && isVisible()) onMouseUp(TRACK, 0);
            setVisible(max > 0);
        }

        @Override
        public boolean onMouseWheel(Point mouse, double delta) {
            return mouse.x() >= INFO_X && mouse.x() < INFO_SCROLL_X + INFO_SCROLL_WIDTH
                && mouse.y() >= INFO_Y && mouse.y() < INFO_Y + INFO_HEIGHT && super.onMouseWheel(mouse, delta);
        }
    }

    private static final class PageTab extends GuiButton implements ITooltip {
        private PageTab(int id, int x, int y) {
            super(id, x, y, 21, 22, "");
        }

        @Override
        public @NotNull List<ITextComponent> getTooltipMessage() {
            return List.of(new TextComponentString(MachineGuiText.MainPage.getLocal()));
        }

        @Override
        public Rectangle getTooltipArea() {
            return new Rectangle(x, y, width, height);
        }

        @Override
        public boolean isTooltipAreaVisible() {
            return visible;
        }

        @Override
        public void drawButton(@NotNull Minecraft minecraft, int mouseX, int mouseY, float partialTicks) {
            hovered = mouseX >= x && mouseY >= y && mouseX < x + width && mouseY < y + height;
            GuiAtlas.state(x, y, 233, 182, 21, 22);
        }
    }
}
