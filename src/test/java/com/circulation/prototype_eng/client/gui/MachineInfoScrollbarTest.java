package com.circulation.prototype_eng.client.gui;

import ae2.client.Point;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MachineInfoScrollbarTest {
    @Test
    void overflowingInformationScrollsByWheelAndDragAndResetsWhenRowsDisappear() {
        var bar = new GuiMachine.InfoScrollbar();
        var track = bar.getBounds();
        var thumb = new Point(track.x + 1, track.y + 1);
        var body = new Point(track.x - 30, track.y + 1);
        bar.showRows(1);
        assertFalse(bar.isVisible());
        assertFalse(bar.onMouseWheel(body, -1));

        bar.showRows(35);
        assertTrue(bar.isVisible());
        bar.setCurrentScroll(Integer.MAX_VALUE);
        int last = bar.getCurrentScroll();
        assertTrue(last > 1);
        bar.setCurrentScroll(0);
        assertFalse(bar.onMouseWheel(new Point(40, track.y + 1), -1));
        assertTrue(bar.onMouseWheel(body, -1));
        assertEquals(1, bar.getCurrentScroll());
        bar.setCurrentScroll(0);
        assertTrue(bar.onMouseDown(thumb, 0));
        assertTrue(bar.onMouseDrag(new Point(thumb.x(), track.y + track.height), 0));
        assertEquals(last, bar.getCurrentScroll());

        bar.showRows(1);
        assertFalse(bar.isVisible());
        assertEquals(0, bar.getCurrentScroll());
        bar.showRows(35);
        assertFalse(bar.onMouseDrag(thumb, 0));
    }
}
