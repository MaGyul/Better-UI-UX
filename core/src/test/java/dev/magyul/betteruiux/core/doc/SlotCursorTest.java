package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.xml.UiNode;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** F11e: 데이터 칸의 가상 커서와 칸 값 바꾸기({@code slotclick} 의 setCarried / setItem, preventDefault, 기본 동작). */
class SlotCursorTest {
    private static UiDocument doc(String items) throws Exception {
        UiDocument d = UiDocument.parse("<screen><item-grid id=\"g\" items=\"" + items + "\" columns=\"3\"/></screen>", new FixedMetrics());
        d.layout(320, 200);
        return d;
    }

    @Test
    void cursorHoldsAnyValueAndClearsOnNullOrBlank() throws Exception {
        UiDocument d = doc("{shop.items}");
        assertNull(d.slotCursor());
        d.setSlotCursor(Map.of("id", "minecraft:apple", "count", 3.0));
        assertEquals(Map.of("id", "minecraft:apple", "count", 3.0), d.slotCursor());
        d.setSlotCursor("");
        assertNull(d.slotCursor());
    }

    @Test
    void setSlotItemReplacesTheScriptDataListAndPadsWithEmptyCells() throws Exception {
        UiDocument d = doc("{shop.items}");
        d.setScriptData("shop", Map.of("items", List.of("minecraft:apple", "minecraft:stone")));
        UiNode grid = d.query("#g").node();
        assertTrue(d.setSlotItem(grid, 1, "minecraft:dirt"));
        assertEquals(List.of("minecraft:apple", "minecraft:dirt"), d.evaluate("shop.items"));
        assertTrue(d.setSlotItem(grid, 4, Map.of("id", "minecraft:diamond", "count", 2.0)));
        assertEquals(Arrays.asList("minecraft:apple", "minecraft:dirt", null, null, Map.of("id", "minecraft:diamond", "count", 2.0)), d.evaluate("shop.items"));
        assertTrue(d.setSlotItem(grid, 0, null));
        assertNull(((List<?>) d.evaluate("shop.items")).get(0));
        assertFalse(d.setSlotItem(grid, 1024, "minecraft:dirt"), "1024 칸을 넘지 않는다");
    }

    @Test
    void setSlotItemOnJavaBindings() throws Exception {
        UiDocument d = doc("{inv}");
        List<Object> live = new ArrayList<>(List.of("minecraft:apple"));
        d.set("inv", live);
        assertTrue(d.setSlotItem(d.query("#g").node(), 2, "minecraft:stone"), "바꿀 수 있는 Java 목록은 제자리에서");
        assertEquals(Arrays.asList("minecraft:apple", null, "minecraft:stone"), live);

        UiDocument fixed = doc("{inv}");
        fixed.set("inv", List.of("minecraft:apple"));
        assertFalse(fixed.setSlotItem(fixed.query("#g").node(), 0, "minecraft:stone"), "바꿀 수 없는 목록");

        UiDocument computed = doc("{a ? b : c}");
        assertFalse(computed.setSlotItem(computed.query("#g").node(), 0, "minecraft:stone"), "계산식은 쓸 곳이 없다");
    }

    @Test
    void javaHandlerReadsAndChangesCellAndCursorAndCanPreventTheDefault() throws Exception {
        UiDocument d = doc("{shop.items}");
        d.setScriptData("shop", Map.of("items", List.of("minecraft:apple")));
        UiElement grid = d.query("#g");
        AtomicInteger defaults = new AtomicInteger();
        Runnable stop = grid.on(UiEvent.Type.SLOT_CLICK, e -> {
            assertEquals("minecraft:apple", e.item());
            assertNull(e.carried());
            e.setCarried(e.item());
            assertTrue(e.setItem(null));
            assertNull(e.item());
        });
        d.fireSlotClick(grid.node(), 0, 0, "minecraft:apple", defaults::incrementAndGet);
        assertEquals("minecraft:apple", d.slotCursor());
        assertEquals(Arrays.asList((Object) null), d.evaluate("shop.items"));
        assertEquals(1, defaults.get(), "막지 않으면 기본 동작이 돈다");

        stop.run();
        grid.on(UiEvent.Type.SLOT_CLICK, UiEvent::preventDefault);
        d.fireSlotClick(grid.node(), 0, 0, null, defaults::incrementAndGet);
        assertEquals(1, defaults.get(), "preventDefault 면 기본 동작을 건너뛴다");
    }

    @Test
    void slotDragAndDoubleClickReachJavaHandlers() throws Exception {
        UiDocument d = doc("{shop.items}");
        UiElement grid = d.query("#g");
        AtomicInteger defaults = new AtomicInteger();
        List<String> seen = new ArrayList<>();
        Runnable stop = grid.on(UiEvent.Type.SLOT_DRAG, e -> seen.add(Arrays.toString(e.slots()) + ":" + e.button()));
        grid.on(UiEvent.Type.SLOT_CLICK, e -> seen.add("click " + e.slot() + " x" + e.detail()));
        d.fireSlotDrag(grid.node(), new int[] {2, 0, 4}, 0, defaults::incrementAndGet);
        d.fireSlotClick(grid.node(), 1, 0, null, 2, defaults::incrementAndGet);
        d.fireSlotClick(grid.node(), 1, 0, null, defaults::incrementAndGet);
        assertEquals(List.of("[2, 0, 4]:0", "click 1 x2", "click 1 x1"), seen);
        assertEquals(3, defaults.get());

        stop.run();
        grid.on(UiEvent.Type.SLOT_DRAG, UiEvent::preventDefault);
        d.fireSlotDrag(grid.node(), new int[] {0, 1}, 2, defaults::incrementAndGet);
        assertEquals(3, defaults.get(), "preventDefault 면 나누지 않는다");
    }
}
