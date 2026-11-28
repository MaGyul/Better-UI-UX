package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.script.Json;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 바인딩 원시 값과 경로({@code {a.0.b}}), 스크립트 데이터(document.data 의 Java 쪽). */
class BindingDataTest {
    private static UiDocument doc(String body) throws Exception {
        UiDocument d = UiDocument.parse("<screen>" + body + "</screen>", new FixedMetrics());
        d.layout(200, 100);
        return d;
    }

    private static String text(UiDocument d, String id) {
        d.layout(200, 100);
        return d.interpolate(d.query("#" + id).attr("text"));
    }

    @Test
    void scriptDataFillsBindingsAndPaths() throws Exception {
        UiDocument d = doc("<label id='a' text='{coins} / {quests.0.name} ({quests.length}) {quests.1.done} {shop.title}'/>");
        assertTrue(d.setScriptData("coins", 120.0));
        assertTrue(d.setScriptData("quests", Json.parse("[{\"name\":\"나무\",\"done\":false},{\"name\":\"돌\",\"done\":true}]")));
        assertTrue(d.setScriptData("shop", Map.of("title", "상점")));
        assertEquals("120 / 나무 (2) true 상점", text(d, "a"));
    }

    @Test
    void numbersObjectsAndMissingPaths() throws Exception {
        UiDocument d = doc("<label id='a' text='[{x}] [{x.nope}] [{obj}] [{half}] [{unknown}] [{arr.9}]'/>");
        d.setScriptData("x", 3.0);
        d.setScriptData("obj", Json.parse("{\"a\":1}"));
        d.setScriptData("half", 0.5);
        d.setScriptData("arr", List.of());
        assertEquals("[3] [] [{\"a\":1}] [0.5] [{unknown}] []", text(d, "a"), "앞 이름이 있으면 빈 글자, 아예 모르는 이름은 원문 그대로");
    }

    @Test
    void javaBindingsKeepTheirTextAndExposeRawValuesForPaths() throws Exception {
        UiDocument d = doc("<label id='a' text='{hp} {inv} {inv.1} {inv.length}'/>");
        List<String> inv = new ArrayList<>(List.of("검", "방패"));
        d.bind("hp", () -> 20.0);
        d.bind("inv", () -> inv);
        assertEquals("20.0 [검, 방패] 방패 2", text(d, "a"), "Java 값 자체는 예전처럼 String.valueOf");
        inv.add("활");                                              // 제자리에서 고친 목록도 다음 그리기에 반영된다
        assertEquals("20.0 [검, 방패, 활] 방패 3", text(d, "a"));
        assertEquals("활", d.data("inv.2"));
    }

    @Test
    void dottedJavaNamesStillMatchFirst() throws Exception {
        UiDocument d = doc("<label id='a' text='{player.health}|{player.extra}'/>");
        d.bind("player.health", () -> 18);
        assertTrue(d.setScriptData("player", Map.of("health", 999.0, "extra", "x")));
        assertEquals("18|x", text(d, "a"), "기본 제공 값(player.health)이 스크립트 값보다 앞선다");
    }

    @Test
    void scriptCannotOverrideJavaBindings() throws Exception {
        UiDocument d = doc("<label id='a' text='{player.health}|{coins}'/>");
        d.bind("player.health", () -> 18);
        d.bind("coins", () -> 5);
        assertFalse(d.setScriptData("player.health", 999.0));
        assertFalse(d.setScriptData("coins.extra", 1.0), "Java 바인딩 아래 경로도 막는다");
        assertFalse(d.setScriptData("coins", 1.0));
        assertEquals("18|5", text(d, "a"));
        long shadowWarnings = d.warnings().stream().filter(w -> w.contains("document.data")).count();
        assertEquals(3, shadowWarnings, "이름마다 한 번");
        d.setScriptData("coins", 2.0);
        assertEquals(3, d.warnings().stream().filter(w -> w.contains("document.data")).count(), "같은 이름은 다시 경고하지 않는다");
    }

    @Test
    void removeAndReplaceUpdateText() throws Exception {
        UiDocument d = doc("<label id='a' text='{msg}'/>");
        d.setScriptData("msg", "안녕");
        assertEquals("안녕", text(d, "a"));
        d.setScriptData("msg", "잘가");
        assertEquals("잘가", text(d, "a"));
        d.removeScriptData("msg");
        assertEquals("{msg}", text(d, "a"));
        assertNull(d.data("msg"));
    }

    @Test
    void jsonInRichTextIsLeftAlone() throws Exception {
        UiDocument d = doc("<label id='a' text='{\"text\":\"Hi\"}'/>");
        d.setScriptData("text", "X");
        assertEquals("{\"text\":\"Hi\"}", text(d, "a"));
    }
}
