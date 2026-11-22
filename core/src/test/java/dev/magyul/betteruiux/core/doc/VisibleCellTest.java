package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 컨테이너 화면이 바닐라 슬롯을 놓을 때 쓰는 보임 검사(screen-replace-plan 5.4·5.9, code-issues 8.5-32): 바닐라 슬롯은 변환·잘라내기 없이
 * 그려지므로, 숨었거나 잘렸거나 가려진 칸은 null 이고 조상의 이동은 따른다.
 */
class VisibleCellTest {
    private static UiDocument doc(String body) throws Exception {
        UiDocument d = UiDocument.parse("<screen>" + body + "</screen>", new FixedMetrics());
        d.layout(300, 200);
        d.paint(new DrawList(), -1, -1);                                     // 변환은 그릴 때 정해진다
        return d;
    }

    private static int[] cell(UiDocument d, String id, int dx, int dy) {
        UiElement e = d.query("#" + id);
        return d.visibleCellOrigin(e, e.x() + dx, e.y() + dy);
    }

    @Test
    void plainCellIsWhereItIsLaidOut() throws Exception {
        UiDocument d = doc("<panel id='g' x='40' y='30' width='36' height='18'/>");
        UiElement g = d.query("#g");
        assertArrayEquals(new int[] {g.x() + 18, g.y()}, cell(d, "g", 18, 0));
        assertTrue(d.shown(g));
        assertEquals(List.of(), d.warnings());
    }

    /**
     * 컨테이너 화면의 GUI 영역 {@code container-area} 는 작성 검사·XSD 가 받는 값과 같게 HTML 식으로 읽는다(code-issues 8.3-14, 결정 D9).
     * 전에는 {@code [container-area=true]} 로 골라 {@code ""}·{@code "True"}·{@code "container-area"} 가 경고 없이 영역이 아니었다.
     */
    @Test
    void containerAreaReadsLikeTheLint() throws Exception {
        UiDocument d = doc("<panel id='a' container-area=''/><panel id='b' container-area='True'/><panel id='c' container-area='container-area'/>"
                + "<panel id='d' container-area='true'/><panel id='e' container-area=' false '/><panel id='f' container-area='{on}'/><panel id='g'/>");
        assertEquals(List.of("a", "b", "c", "d"), d.containerAreas().stream().map(UiElement::id).toList());
        d.set("on", true);
        d.layout(300, 200);
        d.paint(new DrawList(), -1, -1);
        assertEquals(List.of("a", "b", "c", "d", "f"), d.containerAreas().stream().map(UiElement::id).toList(), "바인딩은 푼 값으로 읽는다");
    }

    @Test
    void scrollClipsCellsOutsideItsViewport() throws Exception {
        UiDocument d = doc("<scroll id='s' x='10' y='10' width='40' height='18'><panel id='a' width='18' height='18'/><panel id='b' width='18' height='18'/></scroll>");
        assertNotNull(cell(d, "a", 0, 0), "첫 줄은 보인다");
        assertNull(cell(d, "b", 0, 0), "스크롤 영역 아래의 칸은 쓸 수 없다");
        ((BuiltinWidgets.Scroll) d.findById("s").widget).setScrollY(9);
        d.requestRelayout();
        d.layout(300, 200);
        d.paint(new DrawList(), -1, -1);
        assertNull(cell(d, "a", 0, 0), "반쯤 잘린 칸도 쓸 수 없다");
        assertNull(cell(d, "b", 0, 0));
        ((BuiltinWidgets.Scroll) d.findById("s").widget).setScrollY(18);
        d.requestRelayout();
        d.layout(300, 200);
        d.paint(new DrawList(), -1, -1);
        assertNull(cell(d, "a", 0, 0));
        assertArrayEquals(new int[] {10, 10}, cell(d, "b", 0, 0), "스크롤된 칸은 보이는 자리에");
    }

    @Test
    void overflowHiddenClipsToo() throws Exception {
        UiDocument d = doc("<column x='10' y='10' style='width: 18px; height: 20px; overflow: hidden'><panel id='a' width='18' height='18'/><panel id='b' width='18' height='18'/></column>");
        assertNotNull(cell(d, "a", 0, 0));
        assertNull(cell(d, "b", 0, 0));
    }

    @Test
    void ancestorTranslationIsFollowed() throws Exception {
        UiDocument d = doc("<column x='10' y='10' style='translate: 20px 5px'><panel id='g' width='18' height='18'/></column>");
        UiElement g = d.query("#g");
        assertArrayEquals(new int[] {g.x() + 20, g.y() + 5}, cell(d, "g", 0, 0), "그린 자리(이동한 자리)에 놓는다");
        assertEquals(List.of(), d.warnings(), "이동만이면 어림이 아니다");
    }

    @Test
    void scaleIsApproximatedAtTheTransformedCenterWithOneWarning() throws Exception {
        UiDocument d = doc("<column id='c' x='0' y='0' style='width: 36px; height: 36px; scale: 2; transform-origin: 0 0'><panel id='g' width='18' height='18'/></column>");
        UiElement g = d.query("#g");
        int[] at = cell(d, "g", 0, 0);
        assertNotNull(at);
        assertArrayEquals(new int[] {(g.x() + 9) * 2 - 9, (g.y() + 9) * 2 - 9}, at, "변환된 칸 가운데에 18x18 칸");
        cell(d, "g", 0, 0);
        assertEquals(1, d.warnings().size(), "요소마다 한 번: " + d.warnings());
    }

    @Test
    void hiddenCellsAreNotUsable() throws Exception {
        assertNull(cell(doc("<panel id='g' width='18' height='18' style='visibility: hidden'/>"), "g", 0, 0), "visibility: hidden");
        assertNull(cell(doc("<column style='visibility: hidden'><panel id='g' width='18' height='18'/></column>"), "g", 0, 0), "상속된 visibility");
        assertNull(cell(doc("<column style='opacity: 0'><panel id='g' width='18' height='18'/></column>"), "g", 0, 0), "조상의 opacity: 0");
        assertNull(cell(doc("<column style='display: none'><panel id='g' width='18' height='18'/></column>"), "g", 0, 0), "display: none 조상");
        UiDocument v = doc("<column visible='false'><panel id='g' width='18' height='18'/></column>");
        assertNull(cell(v, "g", 0, 0), "visible: false 조상");
        assertFalse(v.shown(v.query("#g")));
    }

    @Test
    void coveredCellsAreDroppedWithOneWarningUnlessTheCoverIgnoresThePointer() throws Exception {
        String grid = "<panel id='g' x='10' y='10' width='54' height='18'/>";
        UiDocument d = doc(grid + "<panel id='over' x='10' y='10' width='20' height='18' style='background: #333'/>");
        assertNull(cell(d, "g", 0, 0), "덮인 칸");
        assertNull(cell(d, "g", 0, 0));
        assertNotNull(cell(d, "g", 36, 0), "덮이지 않은 칸은 남는다");
        assertEquals(1, d.warnings().size(), "덮인 칸 경고는 요소마다 한 번: " + d.warnings());
        UiDocument p = doc(grid + "<panel id='over' x='10' y='10' width='20' height='18' style='background: #333; pointer-events: none'/>");
        assertNotNull(cell(p, "g", 0, 0), "pointer-events: none 장식은 가리지 않는다");
        assertEquals(List.of(), p.warnings());
    }

    /**
     * opacity·visibility 는 그린 값으로 본다: 레이아웃 키가 아니라 애니메이션·상태 규칙 값이 레이아웃 스타일에 닿지 않는다.
     * 전에는 사라진 패널의 칸이 남고, {@code opacity:0} 에서 나타나는 패널의 칸은 끝내 쓰이지 않았다.
     */
    @Test
    void animatedOpacityIsReadFromThePaintedStyle() throws Exception {
        long[] now = {0};
        UiDocument d = UiDocument.parse("<screen><style>@keyframes hide { to { opacity: 0 } } @keyframes show { to { opacity: 1 } } "
                + "#c { animation: hide 300ms forwards } #s { opacity: 0; animation: show 300ms forwards }</style>"
                + "<column id='c' x='10' y='10'><panel id='g' width='18' height='18'/></column>"
                + "<column id='s' x='100' y='10'><panel id='h' width='18' height='18'/></column></screen>", new FixedMetrics());
        d.setClock(() -> now[0]);
        d.layout(300, 200);
        d.paint(new DrawList(), -1, -1);
        assertNotNull(cell(d, "g", 0, 0), "사라지기 전");
        assertNull(cell(d, "h", 0, 0), "나타나기 전");
        now[0] = 1000;
        d.paint(new DrawList(), -1, -1);
        assertNull(cell(d, "g", 0, 0), "opacity 0 으로 사라진 패널의 칸");
        assertFalse(d.shown(d.query("#g")));
        assertNotNull(cell(d, "h", 0, 0), "opacity 1 로 나타난 패널의 칸");
    }

    @Test
    void stateRuleVisibilityIsReadFromThePaintedStyle() throws Exception {
        UiDocument d = UiDocument.parse("<screen><style>.wrap:hover .inv { visibility: hidden }</style>"
                + "<panel class='wrap' x='0' y='0' width='100' height='50'><panel class='inv' id='g' width='18' height='18'/></panel></screen>",
                new FixedMetrics());
        d.setClock(() -> 0);
        d.layout(300, 200);
        d.paint(new DrawList(), -1, -1);
        assertNotNull(cell(d, "g", 0, 0));
        d.paint(new DrawList(), 60, 40);                                    // .wrap 위(칸 밖)
        assertNull(cell(d, "g", 0, 0), ":hover 규칙으로 숨긴 칸");
        d.paint(new DrawList(), -1, -1);
        assertNotNull(cell(d, "g", 0, 0), "규칙이 풀리면 다시 쓴다");
    }

    /** 칠하지 않는 배치용 상자는 덮개가 아니다. 그 안의 버튼(칠한다)은 덮개다. 전에는 격자 위에 겹친 전체 크기 줄이 칸을 모두 가렸다. */
    @Test
    void transparentLayoutBoxesDoNotCoverButWhatTheyPaintDoes() throws Exception {
        UiDocument d = doc("<panel id='g' x='10' y='10' width='90' height='18'/>"
                + "<row x='10' y='10' width='90' height='18' style='justify-content: flex-end'><button text='X' style='width: 18px; height: 18px'/></row>");
        for (int k = 0; k < 4; k++) assertNotNull(cell(d, "g", k * 18, 0), "투명한 줄 아래 칸 " + k);
        assertNull(cell(d, "g", 72, 0), "버튼 아래 칸");
        assertEquals(1, d.warnings().size(), d.warnings().toString());
        assertTrue(d.warnings().get(0).contains("button"), d.warnings().toString());
    }

    /**
     * 배경 없는 주인의 {@code ::after} 가 칠하는 덮개도 덮개다: 가상 요소 상자는 마우스 대상이 아니지만(주인이 받는다) 그 자리를 칠하면 주인이 덮는다.
     * 전에는 주인만 보고 투명하다며 덮개로 치지 않아 어둡게 덮은 칸의 아이템이 덮개 위에 그려지고 눌렸다.
     */
    @Test
    void aCoverPaintingOnlyThroughAPseudoBoxStillCovers() throws Exception {
        String grid = "<panel id='g' x='10' y='10' width='54' height='18'/>";
        String lock = "<panel class='lock' x='10' y='10' style='width: 36px; height: 18px'/>";
        UiDocument d = doc("<style>.lock::after { content: \"\"; position: absolute; left: 0; top: 0; right: 0; bottom: 0; background: rgba(0,0,0,0.6) }</style>"
                + grid + lock);
        assertNull(cell(d, "g", 0, 0), "::after 로 어둡게 덮은 칸");
        assertNull(cell(d, "g", 18, 0));
        assertNotNull(cell(d, "g", 36, 0), "덮개 밖의 칸은 남는다");
        assertEquals(1, d.warnings().size(), d.warnings().toString());
        UiDocument e = doc("<style>.lock::after { content: \"\"; position: absolute; left: 0; top: 0; right: 0; bottom: 0 }</style>" + grid + lock);
        assertNotNull(cell(e, "g", 0, 0), "배경 없는 빈 ::after 는 칠하지 않는다");
        UiDocument p = doc("<style>.lock { pointer-events: none } .lock::after { content: \"\"; position: absolute; left: 0; top: 0; right: 0; bottom: 0; background: #000 }</style>"
                + grid + lock);
        assertNotNull(cell(p, "g", 0, 0), "pointer-events: none 주인의 장식은 가리지 않는다");
        UiDocument a = doc("<style>.wrap::after { content: \"\"; position: absolute; left: 0; top: 0; width: 18px; height: 18px; background: #000 }</style>"
                + "<panel class='wrap' x='10' y='10' width='54' height='18'><panel id='g' width='54' height='18'/></panel>");
        assertNull(cell(a, "g", 0, 0), "조상의 ::after 는 칸 위에 그려진다");
        assertNotNull(cell(a, "g", 18, 0));
        UiDocument b = doc("<style>.wrap::before { content: \"\"; position: absolute; left: 0; top: 0; width: 18px; height: 18px; background: #000 }</style>"
                + "<panel class='wrap' x='10' y='10' width='54' height='18'><panel id='g' width='54' height='18'/></panel>");
        assertNotNull(cell(b, "g", 0, 0), "조상의 ::before 는 칸 아래에 그려진다");
    }

    /** 슬롯 요소 자신은 pointer-events 와 상관없이 닿는다: 전에는 hit 이 그것을 건너뛰어 그 아래에 그린 배경 상자를 덮개로 잡았다. */
    @Test
    void theSlotElementIsReachedEvenWithPointerEventsNone() throws Exception {
        UiDocument d = doc("<panel id='bg' x='10' y='10' width='54' height='18' style='background: #333'/>"
                + "<panel id='g' x='10' y='10' width='54' height='18' style='pointer-events: none'/>");
        assertNotNull(cell(d, "g", 0, 0), "아래에 그린 배경은 덮개가 아니다");
        assertEquals(List.of(), d.warnings());
    }
}
