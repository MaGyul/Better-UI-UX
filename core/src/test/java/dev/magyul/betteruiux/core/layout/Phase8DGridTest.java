package dev.magyul.betteruiux.core.layout;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.style.Stylesheet;
import java.util.List;
import org.junit.jupiter.api.Test;

/** CSS3 2차 계획 8D: grid 보강(영역, 자동 배치 방향, 저절로 생기는 트랙, 줄 이름, 칸 정렬, auto-fill/auto-fit, display: grid). */
class Phase8DGridTest {
    private static UiDocument doc(String css, String body) throws Exception {
        UiDocument d = UiDocument.parse("<screen><style>" + css + "</style>" + body + "</screen>", new FixedMetrics());
        d.layout(400, 300);
        assertEquals(List.of(), d.warnings());
        return d;
    }

    private static int[] rect(UiDocument d, String id) {
        LayoutBox b = d.findById(id);
        return new int[] {b.x, b.y, b.w, b.h};
    }

    private static String cells(String... ids) {
        StringBuilder sb = new StringBuilder();
        for (String id : ids) sb.append("<panel id='").append(id).append("' class='c'/>");
        return sb.toString();
    }

    @Test
    void templateAreasPlaceItemsByName() throws Exception {
        UiDocument d = doc("#g { width: 300; height: 120; grid-template-columns: 100px 1fr; grid-template-rows: 20px 1fr 30px;"
                + " grid-template-areas: 'head head' 'side main' 'foot foot' } .c { width: fill; height: fill }"
                + " #h { grid-area: head } #s { grid-area: side } #m { grid-area: main } #f { grid-area: foot }",
                "<grid id='g'>" + cells("m", "f", "h", "s") + "</grid>");
        assertArrayEquals(new int[] {0, 0, 300, 20}, rect(d, "h"));
        assertArrayEquals(new int[] {0, 20, 100, 70}, rect(d, "s"));
        assertArrayEquals(new int[] {100, 20, 200, 70}, rect(d, "m"));
        assertArrayEquals(new int[] {0, 90, 300, 30}, rect(d, "f"));
        assertEquals(java.util.Set.of("head", "side", "main", "foot"), LayoutEngine.parseAreaRects("'head head' 'side main' 'foot foot'").keySet());
    }

    @Test
    void areasAloneDefineTheColumnCountAndDotsAreEmptyCells() throws Exception {
        UiDocument d = doc("#g { grid-template-areas: \"a . b\" \"a c c\" } .c { width: 20; height: 10 } #a { grid-area: a } #b { grid-area: b } #c { grid-area: c }",
                "<grid id='g'>" + cells("a", "b", "c") + "</grid>");
        assertArrayEquals(new int[] {0, 0, 20, 10}, rect(d, "a"));
        assertEquals(20, d.findById("b").x, "세 번째 열(가운데 열은 비어 있어 폭 0)");
        assertEquals(20, d.findById("c").x, "둘째 줄 가운데부터");
        assertEquals(10, d.findById("c").y);
    }

    @Test
    void gridAreaWithLineNumbersAndStartEndLonghands() throws Exception {
        UiDocument d = doc("#g { grid-template-columns: repeat(4, 50px); grid-template-rows: repeat(3, 20px) } .c { width: fill; height: fill }"
                + " #a { grid-area: 2 / 2 / 4 / 4 } #b { grid-column-start: 3; grid-column-end: 5; grid-row-start: 1 } #c { grid-column: 1 / -1; grid-row: 3 }"
                + " #e { grid-column-end: 2; grid-row: 2 }",
                "<grid id='g'>" + cells("a", "b", "c", "e") + "</grid>");
        assertArrayEquals(new int[] {50, 20, 100, 40}, rect(d, "a"));
        assertArrayEquals(new int[] {100, 0, 100, 20}, rect(d, "b"));
        assertArrayEquals(new int[] {0, 40, 200, 20}, rect(d, "c"), "-1 = 마지막 줄");
        assertArrayEquals(new int[] {0, 20, 50, 20}, rect(d, "e"), "끝 줄만 주면 그 앞 칸");
        assertEquals("3 / 5", d.findById("b").style.get("grid-column"));
    }

    @Test
    void namedLines() throws Exception {
        UiDocument d = doc("#g { grid-template-columns: [side] 60px [main] 1fr [end]; width: 200 } .c { height: 10; width: fill } #a { grid-column: main / end } #b { grid-column: side }",
                "<grid id='g'>" + cells("a", "b") + "</grid>");
        assertArrayEquals(new int[] {60, 0, 140, 10}, rect(d, "a"));
        assertEquals(0, d.findById("b").x);
        assertNull(Stylesheet.lint("grid-template-columns", "[side] 60px [main] 1fr [end]"));
    }

    @Test
    void autoFlowColumnFillsColumnsFirst() throws Exception {
        UiDocument d = doc("#g { grid-template-rows: 20px 20px; grid-auto-flow: column; grid-auto-columns: 40px } .c { width: fill; height: fill }",
                "<grid id='g'>" + cells("a", "b", "c", "e", "f") + "</grid>");
        assertArrayEquals(new int[] {0, 0, 40, 20}, rect(d, "a"));
        assertArrayEquals(new int[] {0, 20, 40, 20}, rect(d, "b"));
        assertArrayEquals(new int[] {40, 0, 40, 20}, rect(d, "c"));
        assertArrayEquals(new int[] {80, 0, 40, 20}, rect(d, "f"), "열이 저절로 늘어난다");
        assertEquals(120, d.findById("g").w, "저절로 생긴 열까지 포함한 폭");
    }

    @Test
    void autoFlowDenseBackfillsHoles() throws Exception {
        String css = "#g { grid-template-columns: repeat(3, 30px); grid-auto-rows: 10px; FLOW } .c { width: fill; height: fill } #a { grid-column: span 2 } #b { grid-column: span 2 }";
        UiDocument sparse = doc(css.replace("FLOW", ""), "<grid id='g'>" + cells("a", "b", "c") + "</grid>");
        UiDocument dense = doc(css.replace("FLOW", "grid-auto-flow: dense"), "<grid id='g'>" + cells("a", "b", "c") + "</grid>");
        assertArrayEquals(new int[] {60, 10, 30, 10}, rect(sparse, "c"), "기본: 뒤로만 간다");
        assertArrayEquals(new int[] {60, 0, 30, 10}, rect(dense, "c"), "dense: 앞의 빈 칸을 채운다");
        assertEquals(20, sparse.findById("g").h, "grid-auto-rows 크기의 줄 둘");
    }

    @Test
    void autoFillAndAutoFitFollowTheContainerWidth() throws Exception {
        String css = "#g { width: WIDTH; grid-template-columns: repeat(KIND, minmax(100px, 1fr)); gap: 10 } .c { width: fill; height: 10 }";
        UiDocument wide = doc(css.replace("WIDTH", "330").replace("KIND", "auto-fill"), "<grid id='g'>" + cells("a", "b", "c", "e") + "</grid>");
        assertArrayEquals(new int[] {0, 0, 103, 10}, rect(wide, "a"), "330px 에 100px 짜리 3칸(간격 10)");
        assertEquals(0, wide.findById("e").x, "네 번째는 다음 줄");
        UiDocument narrow = doc(css.replace("WIDTH", "215").replace("KIND", "auto-fill"), "<grid id='g'>" + cells("a", "b", "c", "e") + "</grid>");
        assertEquals(0, narrow.findById("c").x, "215px 에는 2칸");
        UiDocument fill = doc(css.replace("WIDTH", "400").replace("KIND", "auto-fill"), "<grid id='g'>" + cells("a", "b") + "</grid>");
        UiDocument fit = doc(css.replace("WIDTH", "400").replace("KIND", "auto-fit"), "<grid id='g'>" + cells("a", "b") + "</grid>");
        assertEquals(127, fill.findById("a").w, "auto-fill: 빈 칸도 자리를 차지한다(3칸)");
        assertEquals(195, fit.findById("a").w, "auto-fit: 빈 칸을 접어 있는 항목이 넓어진다");
        assertNull(Stylesheet.lint("grid-template-columns", "repeat(auto-fill, minmax(100px, 1fr))"));
        assertNotNull(Stylesheet.lint("grid-template-columns", "repeat(some, 1fr)"));
    }

    @Test
    void cellAlignmentDefaultsAndPlaceShorthands() throws Exception {
        String items = "<panel id='a' class='k'/>";
        UiDocument tag = doc("#g { grid-template-columns: 100px; grid-template-rows: 50px } .k { min-width: 10; min-height: 10 }", "<grid id='g'>" + items + "</grid>");
        assertArrayEquals(new int[] {0, 0, 10, 10}, rect(tag, "a"), "<grid> 태그는 예전대로 start");
        UiDocument div = doc("#g { display: grid; grid-template-columns: 100px; grid-template-rows: 50px } .k { min-width: 10; min-height: 10 }", "<panel id='g'>" + items + "</panel>");
        assertArrayEquals(new int[] {0, 0, 100, 50}, rect(div, "a"), "display: grid 는 CSS 처럼 stretch");
        UiDocument centered = doc("#g { display: grid; grid-template-columns: 100px; grid-template-rows: 50px; place-items: center } .k { width: 20; height: 10 }",
                "<panel id='g'>" + items + "</panel>");
        assertArrayEquals(new int[] {40, 20, 20, 10}, rect(centered, "a"));
        UiDocument self = doc("#g { display: grid; grid-template-columns: 100px; grid-template-rows: 50px; justify-items: end } .k { width: 20; height: 10; place-self: end center }",
                "<panel id='g'>" + items + "</panel>");
        assertArrayEquals(new int[] {40, 40, 20, 10}, rect(self, "a"), "place-self: 세로 end, 가로 center");
    }

    @Test
    void placeContentDistributesTracksInsideALargerContainer() throws Exception {
        UiDocument d = doc("#g { width: 200; height: 100; grid-template-columns: 40px 40px; grid-template-rows: 20px 20px; place-content: center space-between }"
                + " .c { width: fill; height: fill }", "<grid id='g'>" + cells("a", "b", "c", "e") + "</grid>");
        assertArrayEquals(new int[] {0, 30, 40, 20}, rect(d, "a"), "세로 가운데(남는 60 의 절반), 가로는 양 끝");
        assertArrayEquals(new int[] {160, 30, 40, 20}, rect(d, "b"));
        assertArrayEquals(new int[] {160, 50, 40, 20}, rect(d, "e"));
    }

    @Test
    void displayGridOnAGenericElementLaysOutAsAGrid() throws Exception {
        UiDocument d = doc("#g { display: grid; grid-template-columns: 1fr 2fr; width: 300; gap: 0 } .c { height: 10 }", "<panel id='g'>" + cells("a", "b", "c") + "</panel>");
        assertArrayEquals(new int[] {0, 0, 100, 10}, rect(d, "a"));
        assertArrayEquals(new int[] {100, 0, 200, 10}, rect(d, "b"));
        assertArrayEquals(new int[] {0, 10, 100, 10}, rect(d, "c"));
        assertEquals(20, d.findById("g").h, "내용 높이");
    }
}
