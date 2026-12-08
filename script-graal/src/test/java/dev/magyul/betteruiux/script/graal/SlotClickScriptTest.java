package dev.magyul.betteruiux.script.graal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** F11e: slotclick 의 e.item / e.carried / e.setCarried / e.setItem, document.slotCursor, preventDefault 가 기본 동작을 막는다. */
class SlotClickScriptTest {
    Harness h;

    @BeforeEach
    void open() throws Exception {
        h = new Harness("<screen><item-grid id=\"g\" items=\"{shop.items}\" columns=\"3\"/></screen>");
        h.start();
    }

    @AfterEach
    void close() { h.close(); }

    @Test
    void scriptMovesAnItemFromTheCellToTheCursor() throws Exception {
        h.load("var seen = [];"
                + " document.data.shop = {items: ['minecraft:apple', {id: 'minecraft:stone', count: 5}]};"
                + " document.getElementById('g').addEventListener('slotclick', function (e) {"
                + "   seen.push(e.index + ':' + JSON.stringify(e.item) + ':' + JSON.stringify(e.carried));"
                + "   var was = e.item; e.setItem(e.carried); e.setCarried(was);"
                + "   seen.push(JSON.stringify(e.item) + ':' + JSON.stringify(e.carried));"
                + " });"
                + " function log() { return seen.join(' | '); }");
        var grid = h.doc.query("#g").node();
        h.doc.fireSlotClick(grid, 1, 0, h.doc.evaluate("shop.items.1"));
        assertEquals(Map.of("id", "minecraft:stone", "count", 5.0), h.doc.slotCursor());
        assertEquals(Arrays.asList("minecraft:apple", null), h.doc.evaluate("shop.items"));
        h.doc.fireSlotClick(grid, 0, 0, "minecraft:apple");
        assertEquals("minecraft:apple", h.doc.slotCursor());
        assertEquals(List.of(Map.of("id", "minecraft:stone", "count", 5.0)), ((List<?>) h.doc.evaluate("shop.items")).subList(0, 1));
        assertEquals("1:{\"id\":\"minecraft:stone\",\"count\":5}:null | null:{\"id\":\"minecraft:stone\",\"count\":5}"
                + " | 0:\"minecraft:apple\":{\"id\":\"minecraft:stone\",\"count\":5} | {\"id\":\"minecraft:stone\",\"count\":5}:\"minecraft:apple\"", h.call("log"));
    }

    @Test
    void documentSlotCursorReadsAndWrites() throws Exception {
        assertEquals("true|minecraft:dirt|true", h.eval("(function () { var a = document.slotCursor;"
                + " document.slotCursor = 'minecraft:dirt'; var b = document.slotCursor; document.slotCursor = null;"
                + " return [a === null, b, document.slotCursor === null].join('|'); })()"));
        assertNull(h.doc.slotCursor());
    }

    @Test
    void preventDefaultSkipsTheDefaultPickup() throws Exception {
        h.load("document.data.shop = {items: ['minecraft:apple']};"
                + " document.getElementById('g').addEventListener('slotclick', function (e) { if (e.button === 2) e.preventDefault(); });");
        var grid = h.doc.query("#g").node();
        AtomicInteger defaults = new AtomicInteger();
        h.doc.fireSlotClick(grid, 0, 0, "minecraft:apple", defaults::incrementAndGet);
        h.doc.pumpDefaults();
        assertEquals(1, defaults.get(), "왼쪽: 기본 동작이 돈다");
        h.doc.fireSlotClick(grid, 0, 2, "minecraft:apple", defaults::incrementAndGet);
        h.advance(1000);
        h.doc.pumpDefaults();
        assertEquals(1, defaults.get(), "preventDefault 한 오른쪽 클릭은 기본 동작이 돌지 않는다");
    }

    @Test
    void slotDragGivesIndicesAndCarriedAndCanBeCancelled() throws Exception {
        h.load("var seen = [];"
                + " document.getElementById('g').addEventListener('slotdrag', function (e) {"
                + "   seen.push(e.type + ':' + Array.isArray(e.indices) + ':' + e.indices.join(',') + ':' + e.button + ':' + e.carried);"
                + "   if (e.button === 2) { e.setCarried('minecraft:dirt'); e.preventDefault(); }"
                + " });"
                + " document.getElementById('g').addEventListener('slotclick', function (e) { seen.push('click:' + e.detail); });"
                + " function log() { return seen.join(' | '); }");
        var grid = h.doc.query("#g").node();
        h.doc.setSlotCursor("minecraft:apple");
        AtomicInteger defaults = new AtomicInteger();
        h.doc.fireSlotDrag(grid, new int[] {3, 1}, 0, defaults::incrementAndGet);
        h.doc.pumpDefaults();
        assertEquals(1, defaults.get(), "왼쪽 끌기: 나누기가 돈다");
        h.doc.fireSlotDrag(grid, new int[] {0, 2}, 2, defaults::incrementAndGet);
        h.advance(1000);
        h.doc.pumpDefaults();
        assertEquals(1, defaults.get(), "preventDefault 한 끌기는 나누지 않는다");
        assertEquals("minecraft:dirt", h.doc.slotCursor());
        h.doc.fireSlotClick(grid, 0, 0, null, 2, null);
        assertEquals("slotdrag:true:3,1:0:minecraft:apple | slotdrag:true:0,2:2:minecraft:apple | click:2", h.call("log"));
    }
}
