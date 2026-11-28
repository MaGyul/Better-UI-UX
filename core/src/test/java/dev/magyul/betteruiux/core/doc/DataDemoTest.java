package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.diag.Diagnostics;
import dev.magyul.betteruiux.core.doc.source.UiPacks;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.script.Json;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 기본 제공 API 데모의 데이터 바인딩 페이지(better_uiux:api_demo/data.uiml)가 스크립트 없이 데이터만으로 움직이는지. */
class DataDemoTest {
    private UiDocument d;

    @BeforeEach
    void open() throws Exception {
        UiPacks.rescan(null, List.of(new UiPacks.ModRoot("better_uiux", Path.of("../backend-mc26/src/main/resources/uiux"))));
        d = UiDocumentLoader.load(UiPacks.locate("better_uiux:api_demo/data.uiml"), new FixedMetrics());
        // data.uijs 의 onInit 과 같은 값
        d.setScriptData("quests", Json.parse("[{\"id\":1,\"name\":\"나무\",\"progress\":100,\"done\":true},"
                + "{\"id\":2,\"name\":\"곡괭이\",\"progress\":40,\"done\":false},{\"id\":3,\"name\":\"철\",\"progress\":10,\"done\":false}]"));
        d.setScriptData("draft", "");
        d.setScriptData("coins", 1234567.0);
        d.setScriptData("goal", 50.0);
        d.layout(480, 300);
    }

    @AfterEach
    void close() { UiPacks.rescan(null, List.of()); }

    @Test
    void loadsWithoutXmlWarnings() {
        List<String> xml = d.diagnostics().stream().map(Diagnostics.Entry::diagnostic)
                .filter(x -> x.kind() == dev.magyul.betteruiux.core.diag.UiDiagnostic.Kind.XML).map(x -> x.message()).toList();
        assertEquals(List.of(), xml);
    }

    @Test
    void rowsFollowTheDataAndCheckboxesWriteBack() {
        List<UiElement> rows = d.queryAll(".quest");
        assertEquals(3, rows.size());
        assertTrue(rows.get(0).hasClass("done"));
        assertTrue(!rows.get(1).hasClass("done"));
        assertEquals("2", d.resolveText(rows.get(1).query("button").attr("data-id")), "삭제 버튼은 자기 줄의 id 를 안다");

        rows.get(1).query("checkbox").setAttr("checked", "true");          // 사용자가 둘째 줄을 체크
        assertEquals(true, d.data("quests.1.done"));
        d.layout(480, 300);
        assertTrue(d.queryAll(".quest").get(1).hasClass("done"));
        assertTrue(d.queryAll("label").stream().anyMatch(l -> d.interpolate(l.attr("text")).contains("2 / 3")), "완료 수 요약(count 필터)");

        d.queryAll(".quest").get(2).query("checkbox").setAttr("checked", "true");
        d.layout(480, 300);
        assertNotNull(d.query(".result"), "모두 끝내면 <if> 가 축하 글자를 보인다");
    }

    @Test
    void barActuallyResizesAndRecolorsAfterTheTransition() {
        long[] now = {1_000};
        d.setClock(new UiClock() {
            @Override public long nowMillis() { return now[0]; }
        });
        d.layout(480, 300);
        d.paint(new dev.magyul.betteruiux.api.DrawList(), -1, -1);
        UiElement track = d.query(".goal-track"), fill = d.query(".goal-fill");
        int half = fill.width();
        assertTrue(Math.abs(half - track.width() / 2) <= 1, "처음 막대는 절반: " + half + " / " + track.width());
        d.query("slider").setAttr("value", "100");
        for (int i = 0; i < 30; i++) {                                  // 전환(0.15s, 0.2s)이 끝날 때까지 프레임을 돌린다
            now[0] += 20;
            d.paint(new dev.magyul.betteruiux.api.DrawList(), -1, -1);
        }
        assertEquals(track.width(), d.query(".goal-fill").width(), "전환이 끝나면 막대가 꽉 찬다");
        assertEquals("#4CAF50FF", d.query(".goal-fill").style("background"), "high 클래스의 색");
    }

    @Test
    void sliderDrivesTheBar() {
        UiElement fill = d.query(".goal-fill");
        assertTrue(fill.attr("style").contains("width: 50%"), fill.attr("style"));
        assertNull(fill.attr("class").contains("high") ? "high" : null);
        d.query("slider").setAttr("value", "90");
        d.layout(480, 300);
        assertTrue(fill.attr("style").contains("width: 90%"), fill.attr("style"));
        assertTrue(fill.hasClass("high"));
    }
}
