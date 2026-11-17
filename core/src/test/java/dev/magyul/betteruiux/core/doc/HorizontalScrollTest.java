package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import java.util.List;
import org.junit.jupiter.api.Test;

/** {@code <scroll direction="horizontal">}: 가로로 놓고 휠·막대로 가로 스크롤. */
class HorizontalScrollTest {
    private static UiDocument doc() throws Exception {
        StringBuilder items = new StringBuilder();
        for (int i = 0; i < 10; i++) items.append("<panel id='p").append(i).append("' width='30' height='20'/>");
        UiDocument d = UiDocument.parse("<screen><scroll id='s' direction='horizontal' x='10' y='10' width='100' gap='2'>"
                + items + "</scroll></screen>", new FixedMetrics());
        d.layout(300, 200);
        d.paint(new DrawList(), -1, -1);
        return d;
    }

    @Test
    void childrenFlowSidewaysAndHeightFitsTheTallestChild() throws Exception {
        UiDocument d = doc();
        UiElement s = d.query("#s"), p0 = d.query("#p0"), p1 = d.query("#p1");
        assertEquals(p0.y(), p1.y(), "같은 줄");
        assertEquals(p0.x() + 32, p1.x(), "너비 30 + 간격 2");
        assertEquals(20 + BuiltinWidgets.Scroll.barSpace(d.findById("s").style), s.height(), "자식 높이 + 아래 막대 자리");
    }

    @Test
    void wheelAndBarScrollHorizontally() throws Exception {
        UiDocument d = doc();
        UiElement s = d.query("#s");
        int x0 = d.query("#p0").x();
        d.mouseScrolled(s.x() + 5, s.y() + 5, -1);                   // 휠 아래 = 오른쪽으로
        d.layout(300, 200);
        assertEquals(x0 - 12, d.query("#p0").x());
        DrawList l = new DrawList();
        d.paint(l, -1, -1);
        int barTop = s.y() + s.height() - 4;
        assertTrue(l.commands().stream().anyMatch(c -> c instanceof DrawCommand.FillRect r && r.y() == barTop && r.w() == s.width()),
                "막대 바탕이 아래 변 전체에");
        d.mousePressed(s.x() + s.width() - 1, s.y() + s.height() - 2, 0);   // 막대 오른쪽 끝을 누르면 끝까지
        d.mouseReleased(s.x() + s.width() - 1, s.y() + s.height() - 2, 0);
        d.layout(300, 200);
        UiElement last = d.query("#p9");
        assertTrue(last.x() + last.width() <= s.x() + s.width() && last.x() + last.width() >= s.x() + s.width() - 2,
                "마지막 칸이 오른쪽 끝에 보인다: " + last.x() + "+" + last.width() + " vs " + (s.x() + s.width()));
        assertEquals(List.of(), d.warnings());
    }
}
