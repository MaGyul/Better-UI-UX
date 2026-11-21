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
}
