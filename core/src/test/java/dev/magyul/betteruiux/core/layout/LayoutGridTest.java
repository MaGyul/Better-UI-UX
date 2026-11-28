package dev.magyul.betteruiux.core.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import dev.magyul.betteruiux.core.doc.UiDocument;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class LayoutGridTest {
    private static UiDocument doc(String xml) throws Exception {
        UiDocument d = UiDocument.parse(xml, new FixedMetrics());
        d.layout(400, 200);
        return d;
    }

    private static LayoutBox box(UiDocument d, String id) { return d.findById(id); }

    @Test
    void legacyColumnsStillWork() throws Exception {
        UiDocument d = doc("""
            <screen>
              <grid columns='2' gap='2'>
                <panel id='a' width='10' height='5'/><panel id='b' width='20' height='8'/>
                <panel id='c' width='15' height='5'/>
              </grid>
            </screen>""");
        assertEquals(0, box(d, "a").x);
        assertEquals(17, box(d, "b").x);                     // 열 0 폭 = max(10, 15) = 15, gap 2
        assertEquals(0, box(d, "c").x);
        assertEquals(10, box(d, "c").y);                     // 첫 행 높이 8 + gap 2
    }

    @Test
    void frTracksShareTheRemainingWidth() throws Exception {
        UiDocument d = doc("""
            <screen>
              <grid id='g' width='300' grid-template-columns='60px 1fr 2fr' gap='3'>
                <panel id='a' height='5'/><panel id='b' height='5'/><panel id='c' height='5'/>
              </grid>
            </screen>""");
        // 300 - 60 - 2*3 = 234 → 78 / 156
        assertEquals(0, box(d, "a").x);
        assertEquals(63, box(d, "b").x);
        assertEquals(63 + 78 + 3, box(d, "c").x);
    }

    @Test
    void fillChildrenStretchToTheCell() throws Exception {
        UiDocument d = doc("""
            <screen>
              <grid width='200' grid-template-columns='repeat(2, 1fr)' gap='10'>
                <panel id='a' width='fill' height='5'/><panel id='b' width='fill' height='5'/>
              </grid>
            </screen>""");
        assertEquals(95, box(d, "a").w);
        assertEquals(105, box(d, "b").x);
    }

    @Test
    void spanAndExplicitPlacement() throws Exception {
        UiDocument d = doc("""
            <screen>
              <grid width='300' grid-template-columns='repeat(3, 1fr)' row-gap='4'>
                <panel id='a' width='fill' height='10' grid-column='span 2'/>
                <panel id='b' width='fill' height='10'/>
                <panel id='c' width='fill' height='10' grid-column='2 / span 2'/>
                <panel id='d' width='fill' height='10' grid-column='1' grid-row='3'/>
              </grid>
            </screen>""");
        assertEquals(200, box(d, "a").w);
        assertEquals(200, box(d, "b").x);
        assertEquals(14, box(d, "c").y);
        assertEquals(100, box(d, "c").x);
        assertEquals(200, box(d, "c").w);
        assertEquals(28, box(d, "d").y);
        assertEquals(0, box(d, "d").x);
    }

    @Test
    void rowTemplateAndSelfAlignment() throws Exception {
        UiDocument d = doc("""
            <screen>
              <grid width='100' height='100' grid-template-columns='50px 50px' grid-template-rows='20px 1fr'>
                <panel id='a' width='10' height='10' justify-self='center' align-self='end'/>
                <panel id='b' width='10' height='10'/>
                <panel id='c' width='10' height='10'/>
              </grid>
            </screen>""");
        assertEquals(20, box(d, "a").x);
        assertEquals(10, box(d, "a").y);
        assertEquals(20, box(d, "c").y);                     // 둘째 행은 20 에서 시작
    }

    @Test
    void trackParser() {
        assertEquals(3, LayoutEngine.parseTracks("1fr 2fr 100px").size());
        assertEquals(6, LayoutEngine.parseTracks("repeat(3, 1fr 20px)").size());
        assertEquals('f', LayoutEngine.parseTracks("minmax(10px, 1fr)").get(0).kind());
        assertEquals(0, LayoutEngine.parseTracks("1fr nonsense").size());
        assertEquals(2, LayoutEngine.gridLine("2 / span 2")[1]);
        assertEquals(2, LayoutEngine.gridLine("1 / 3")[1]);
        assertEquals(0, LayoutEngine.gridLine("span 3")[0]);
    }

    @Test
    void lineNumbersAndSpansAreClamped() {
        int max = LayoutEngine.MAX_GRID_LINE;
        assertEquals(max, LayoutEngine.gridLine("1000000")[0]);
        assertEquals(max, LayoutEngine.gridLine("99999999999")[0]);          // int 를 넘어도 자동 배치로 떨어지지 않고 잘린다
        assertEquals(max, LayoutEngine.gridLine("span 100000000")[1]);
        assertEquals(max, LayoutEngine.gridLine("span 99999999999")[1]);
        assertEquals(max, LayoutEngine.gridLine("2 / span 100000000")[1]);
        assertEquals(max - 1, LayoutEngine.gridLine("1 / 100000000")[1]);
        assertEquals(1, LayoutEngine.gridLine("-1000000", null, 3)[0]);
        assertEquals(1, LayoutEngine.gridLine("-99999999999", null, 3)[0]);
        assertEquals(3, LayoutEngine.gridLine("-2", null, 3)[0]);            // 음수 줄은 그대로 끝에서부터
    }

    @Test
    void hugeRowAndSpanStayBounded() throws Exception {
        UiDocument d = doc("""
            <screen>
              <grid id='g' grid-template-columns='10px' grid-auto-rows='1px'>
                <panel id='a' width='fill' height='1' grid-row='1000000'/>
              </grid>
              <grid id='h' grid-template-columns='10px' grid-auto-rows='1px'>
                <panel id='b' width='fill' height='1' grid-row='span 100000000'/>
              </grid>
            </screen>""");
        assertEquals(LayoutEngine.MAX_GRID_LINE - 1, box(d, "a").y - box(d, "g").y);
        assertEquals(LayoutEngine.MAX_GRID_LINE, box(d, "h").h);
    }

    @Test
    void trackListsAreCapped() {
        int max = LayoutEngine.MAX_GRID_LINE;
        assertEquals(max, LayoutEngine.parseTracks("repeat(64, repeat(64, repeat(64, 1px)))").size());   // 겹친 repeat() 도 합쳐서 자른다
        assertEquals(max, LayoutEngine.parseTracks("1px ".repeat(1500)).size());
        assertEquals(128, LayoutEngine.parseTracks("repeat(64, 1px 2px)").size());
        StringBuilder row = new StringBuilder();
        for (int i = 0; i < 1500; i++) row.append(" a").append(i);
        assertEquals(max, LayoutEngine.parseAreaRects("\"" + row + "\"").size());
        assertEquals(max, LayoutEngine.parseAreaRects("\"a\" ".repeat(1500)).get("a")[2]);
    }

    @Test
    void columnsAttributeIsCapped() throws Exception {
        UiDocument d = doc("""
            <screen>
              <grid id='g' columns='200000000' grid-auto-columns='1px'><panel width='1' height='1'/></grid>
            </screen>""");
        assertEquals(LayoutEngine.MAX_GRID_LINE, box(d, "g").w);
    }

    @Test
    void manyAutoPlacedSpansKeepTheGridBounded() throws Exception {
        int max = LayoutEngine.MAX_GRID_LINE;
        UiDocument d = doc("<screen><grid id='g' grid-auto-rows='1px' grid-template-columns='" + "repeat(64, 1px) ".repeat(16) + "'>"
                + "<panel width='fill' height='1' grid-row='span 9999' grid-column='span 9999'/>".repeat(200) + "</grid></screen>");
        assertEquals(max, box(d, "g").w);                    // 열도 1024 가 아니라 1000
        assertEquals(max, box(d, "g").h);                    // 칸마다 1000 줄씩 늘지 않는다
    }

    @Test
    void fixedColumnSpansKeepTheGridBounded() throws Exception {
        int max = LayoutEngine.MAX_GRID_LINE;
        UiDocument d = doc("<screen><grid id='g' grid-auto-rows='1px'>"
                + "<panel width='1' height='1' grid-column='1' grid-row='span 9999'/>".repeat(500)
                + "<panel id='last' width='1' height='1' grid-column='2' grid-row='span 9999'/></grid></screen>");
        assertEquals(max, box(d, "g").h);
        assertEquals(box(d, "g").y, box(d, "last").y);       // 빈 둘째 열에는 그대로 처음부터
    }

    @Test
    void autoPlacementInAFullGridStaysInside() throws Exception {
        int max = LayoutEngine.MAX_GRID_LINE;
        UiDocument d = doc("<screen><grid id='g' grid-auto-rows='1px' grid-template-columns='repeat(2, 1px)' grid-auto-flow='row dense'>"
                + "<panel width='1' height='1' grid-row='span 9999' grid-column='span 2'/>"
                + "<panel width='1' height='1' grid-row='span 3'/>".repeat(300) + "<panel id='last' width='1' height='1'/></grid></screen>");
        assertEquals(max, box(d, "g").h);
        assertEquals(box(d, "g").y + max - 1, box(d, "last").y);   // 자리가 없으면 마지막 줄에 겹쳐 놓는다
    }

    @Test
    void deeplyNestedTrackFunctionsAreInvalid() {
        assertEquals(0, LayoutEngine.parseTracks("repeat(2, ".repeat(3000) + "1px" + ")".repeat(3000)).size());   // 스택이 넘치지 않고 무효
        assertEquals(0, LayoutEngine.parseTracks("minmax(0, ".repeat(3000) + "1px" + ")".repeat(3000)).size());
        assertEquals(0, LayoutEngine.parseTracks("repeat(2, ".repeat(9) + "1px" + ")".repeat(9)).size());
        assertEquals(256, LayoutEngine.parseTracks("repeat(2, ".repeat(8) + "1px" + ")".repeat(8)).size());       // 8 겹까지는 그대로
        assertEquals('f', LayoutEngine.parseTracks("repeat(2, minmax(0, minmax(0, 1fr)))").get(1).kind());
    }

    /** 1000 열(repeat 64 x 15 + 40). */
    private static final String THOUSAND_COLUMNS = "repeat(64, 1px) ".repeat(15) + "repeat(40, 1px)";

    @Test
    void densePlacementInACrowdedGridIsBounded() {
        int max = LayoutEngine.MAX_GRID_LINE;
        UiDocument d = assertTimeoutPreemptively(Duration.ofSeconds(2), () -> doc(
                "<screen><grid id='g' grid-auto-rows='1px' grid-auto-flow='row dense' grid-template-columns='" + THOUSAND_COLUMNS + "'>"
                + "<panel width='1' height='1' grid-row='500' grid-column='1 / span 1000'/>"
                + "<panel width='1' height='1' grid-row='1000' grid-column='1 / span 1000'/>"
                + "<panel width='1' height='1' grid-row='span 500'/>".repeat(100)
                + "<panel id='last' width='1' height='1' grid-row='span 500'/></grid></screen>"));
        assertEquals(max, box(d, "g").h);
        assertEquals(box(d, "g").y + max - 500, box(d, "last").y);   // 500 줄 빈자리가 없으니 마지막 자리에 겹친다
        StringBuilder evenColumns = new StringBuilder();
        for (int k = 1; k <= 500; k++) evenColumns.append("<panel width='1' height='1' grid-row='span 1000' grid-column='").append(2 * k).append("'/>");
        UiDocument e = assertTimeoutPreemptively(Duration.ofSeconds(2), () -> doc(
                "<screen><grid id='g' grid-auto-rows='1px' grid-auto-flow='row dense' grid-template-columns='" + THOUSAND_COLUMNS + "'>"
                + evenColumns + "<panel width='1' height='1' grid-column='span 2'/>".repeat(500)
                + "<panel id='last' width='1' height='1' grid-column='span 2'/></grid></screen>"));
        assertEquals(box(e, "g").x, box(e, "last").x);
        assertEquals(box(e, "g").y + max - 1, box(e, "last").y);
    }

    @Test
    void explicitRowsBehindAFullRowAreBounded() {
        UiDocument d = assertTimeoutPreemptively(Duration.ofSeconds(2), () -> doc(
                "<screen><grid id='g' grid-auto-rows='1px' grid-template-columns='" + THOUSAND_COLUMNS + "'>"
                + "<panel width='1' height='1' grid-row='1000' grid-column='1 / span 1000'/>"
                + "<panel width='1' height='1' grid-row='1 / span 1000'/>".repeat(2000)
                + "<panel id='last' width='1' height='1' grid-row='1 / span 1000'/></grid></screen>"));
        assertEquals(box(d, "g").x, box(d, "last").x);        // 들어갈 열이 없으면 첫 열에 겹친다
        assertEquals(box(d, "g").y, box(d, "last").y);
    }
}
