package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.xml.UiNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 가상 스크롤 {@code <list>}: 보이는 줄만 만들고 위아래는 빈 자리로 채운다. */
class VirtualListTest {
    private static UiDocument doc(int n) throws Exception {
        UiDocument d = UiDocument.parse("<screen><list id='l' each='rows' as='r' index='i' item-height='10' x='0' y='0' width='100' height='100'>"
                + "<label class='row' text='{i}:{r.name}'/></list></screen>", new FixedMetrics());
        List<Object> rows = new ArrayList<>();
        for (int i = 0; i < n; i++) rows.add(Map.of("name", "n" + i));
        d.setScriptData("rows", rows);
        frame(d);
        return d;
    }

    private static void frame(UiDocument d) {
        for (int i = 0; i < 3; i++) {                                    // 범위 계산 → 배치 → 다시 범위(스크롤 위치가 정해진 뒤)
            d.layout(300, 200);
            d.paint(new DrawList(), -1, -1);
        }
    }

    private static List<String> rows(UiDocument d) {
        List<String> out = new ArrayList<>();
        for (UiElement e : d.queryAll(".row")) out.add(d.resolveText(e.attr("text")));
        return out;
    }

    private static BuiltinWidgets.Scroll scroll(UiDocument d) { return (BuiltinWidgets.Scroll) d.findById("l").widget; }

    @Test
    void onlyVisibleRowsAreBuilt() throws Exception {
        UiDocument d = doc(1000);
        List<String> r = rows(d);
        assertTrue(r.size() >= 10 && r.size() <= 16, "보이는 10줄 + 여유: " + r.size());
        assertEquals("0:n0", r.get(0));
        assertTrue(scroll(d).canScroll(), "전체 높이(1000 × 10)로 스크롤된다");
        assertEquals(String.valueOf((1000 - r.size()) * 10), d.query("[data-list-spacer=bottom]").attr("height"), "아래 빈 자리 = 남은 줄 × 높이");
    }

    @Test
    void scrollingMovesTheWindowAndReusesRows() throws Exception {
        UiDocument d = doc(1000);
        UiNode row5 = d.queryAll(".row").get(5).node();
        scroll(d).setScrollY(20);                                       // 두 줄 내림: 5번 줄은 여전히 보인다
        frame(d);
        assertTrue(d.queryAll(".row").stream().anyMatch(e -> e.node() == row5), "겹치는 줄은 같은 노드");
        scroll(d).setScrollY(5000);
        frame(d);
        List<String> r = rows(d);
        assertTrue(r.contains("500:n500") && !r.contains("0:n0"), "가운데로 옮겨진다: " + r);
        UiElement first = d.queryAll(".row").get(0);
        String top = d.query("[data-list-spacer=top]").attr("height");
        assertEquals(String.valueOf(Integer.parseInt(r.get(0).split(":")[0]) * 10), top, "위 빈 자리 = 앞 줄 수 × 높이");
        assertTrue(first.y() >= -40 && first.y() < 10, "보이는 자리 근처에 놓인다: " + first.y());
    }

    @Test
    void largeListsAreNotCapped() throws Exception {
        UiDocument d = doc(20_000);
        scroll(d).setScrollY(10 * 19_990);
        frame(d);
        assertTrue(rows(d).contains("19999:n19999"), rows(d).toString());
        assertEquals(List.of(), d.warnings().stream().filter(w -> w.contains("1000")).toList(), "<for> 의 1,000개 상한이 없다");
    }

    @Test
    void itemValuesUpdateInPlace() throws Exception {
        UiDocument d = doc(50);
        UiNode r0 = d.queryAll(".row").get(0).node();
        List<Object> rows = new ArrayList<>();
        for (int i = 0; i < 50; i++) rows.add(Map.of("name", i == 0 ? "changed" : "n" + i));
        d.setScriptData("rows", rows);
        frame(d);
        assertEquals("0:changed", rows(d).get(0));
        assertSame(r0, d.queryAll(".row").get(0).node());
    }
}
