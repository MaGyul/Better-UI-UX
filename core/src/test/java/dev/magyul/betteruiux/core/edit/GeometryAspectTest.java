package dev.magyul.betteruiux.core.edit;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.magyul.betteruiux.core.edit.Geometry.Handle;
import dev.magyul.betteruiux.core.edit.Geometry.Rect;
import org.junit.jupiter.api.Test;

/** F10g-5: Shift 를 누른 채 크기를 바꾸면 끌기 시작 때의 비율을 지킨다. */
class GeometryAspectTest {
    private static final Rect START = new Rect(10, 20, 100, 50);   // 2:1

    private static Rect drag(Handle h, int dx, int dy) {
        return Geometry.keepAspect(START, h, Geometry.drag(START, h, dx, dy, 4, 4), 4, 4);
    }

    @Test
    void cornersFollowTheLargerChangeAndKeepTheOppositeCorner() {
        assertEquals(new Rect(10, 20, 160, 80), drag(Handle.SE, 60, 5), "width drives");
        assertEquals(new Rect(10, 20, 200, 100), drag(Handle.SE, 10, 50), "height drives");
        Rect nw = drag(Handle.NW, -40, 0);
        assertEquals(new Rect(-30, 0, 140, 70), nw, "the bottom-right corner stays");
    }

    @Test
    void edgesCenterTheOtherAxis() {
        Rect e = drag(Handle.E, 100, 0);
        assertEquals(200, e.w());
        assertEquals(100, e.h());
        assertEquals(START.centerY(), e.centerY());
        Rect s = drag(Handle.S, 0, -30);
        assertEquals(20, s.h());
        assertEquals(40, s.w());
        assertEquals(START.centerX(), s.centerX());
    }

    @Test
    void minimumSizeKeepsTheRatio() {
        Rect tiny = drag(Handle.SE, -99, -49);
        assertEquals(8, tiny.w());
        assertEquals(4, tiny.h());
    }
}
