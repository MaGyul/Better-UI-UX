package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UiConfigTest {
    @TempDir Path dir;

    private final List<String> warnings = new ArrayList<>();

    @AfterEach
    void tearDown() {
        UiConfig.setWarningSink(null);
        System.clearProperty("betteruiux.cfgTest.camelKey");
        System.clearProperty("betteruiux.cfgtest.camelkey");
        System.clearProperty("betteruiux.cfgtest.loweronly");
    }

    private UiConfig config(String text) throws IOException {
        Path file = dir.resolve("config.toml");
        Files.writeString(file, text, StandardCharsets.UTF_8);
        UiConfig.setWarningSink(warnings::add);
        return UiConfig.load(file);
    }

    // 4-jvm-keys: -Dbetteruiux.<섹션>.<키> 를 원래 대소문자로도, 소문자로도 받는다
    @Test
    void jvmOverrideAcceptsOriginalCaseAndLowercase() throws IOException {
        UiConfig cfg = config("[cfgTest]\ncamelKey = false\nlowerOnly = false\n");
        assertNull(UiConfig.overrideProperty("cfgTest.camelKey"));
        assertEquals("false", cfg.get("cfgTest.camelKey"));

        System.setProperty("betteruiux.cfgTest.camelKey", "true");
        assertEquals("true", cfg.get("cfgTest.camelKey"), "원래 대소문자 속성");
        assertEquals("betteruiux.cfgTest.camelKey", UiConfig.overrideProperty("cfgTest.camelKey"));

        System.setProperty("betteruiux.cfgtest.loweronly", "true");
        assertTrue(cfg.bool("cfgTest.lowerOnly", false), "소문자 속성");
        assertEquals("betteruiux.cfgtest.loweronly", UiConfig.overrideProperty("cfgTest.lowerOnly"));

        System.setProperty("betteruiux.cfgtest.camelkey", "false");
        assertEquals("true", cfg.get("cfgTest.camelKey"), "둘 다 있으면 원래 대소문자가 우선");
    }

    // 4-quoted-hash: 따옴표 안의 " #" 은 주석이 아니다
    @Test
    void hashInsideQuotesIsNotAComment() {
        Map<String, String> m = UiConfig.parse("""
                [server]
                scriptsMessage = "See #rules" # 주석
                plain = "See #rules"
                escaped = "say \\" #hi\\"" # 주석
                ids = hud_demo # 주석
                path = "C:\\dir\\"
                """);
        assertEquals("See #rules", m.get("server.scriptsMessage"));
        assertEquals("See #rules", m.get("server.plain"));
        assertEquals("say \\\" #hi\\\"", m.get("server.escaped"), "\\\" 는 닫는 따옴표가 아니다(이스케이프는 풀지 않는다)");
        assertEquals("hud_demo", m.get("server.ids"), "따옴표 없는 값은 예전처럼 \" #\" 에서 자른다");
        assertEquals("C:\\dir\\", m.get("server.path"), "닫히지 않으면 예전처럼 바깥 따옴표만 벗긴다");
    }

    /**
     * 닫는 따옴표 뒤에 주석이 아닌 글이 있으면 그 글을 버리지 않는다(예전 값 그대로). 버리면 {@code "*" -uiux:chat} 이 {@code *} 가 되어
     * 막은 모듈까지 전부 허용되고, 따옴표로 묶은 경로로 시작하는 편집기 명령 템플릿은 인자를 잃는다.
     */
    @Test
    void textAfterClosingQuoteIsKept() {
        Map<String, String> m = UiConfig.parse("""
                [scripting]
                modules = "*" -uiux:chat
                listHabit = "*", "-uiux:chat"
                [editor]
                externalEditor = "C:\\Program Files\\Microsoft VS Code\\Code.exe" -g {file}:{line}
                linkedPacks = "D:\\a\\" # see "notes"
                commented = "a b"   # 주석
                tight = "a"#b
                [server]
                requireModMessage = ""Install it" from site"
                """);
        assertEquals("\"*\" -uiux:chat", m.get("scripting.modules"));
        assertFalse(dev.magyul.betteruiux.core.script.api.ModulePolicy.parse(m.get("scripting.modules")).configAllows("uiux:chat"),
                "막은 모듈은 계속 막힌다");
        assertFalse(dev.magyul.betteruiux.core.script.api.ModulePolicy.parse(m.get("scripting.listHabit")).configAllows("uiux:chat"));
        assertEquals("\"C:\\Program Files\\Microsoft VS Code\\Code.exe\" -g {file}:{line}", m.get("editor.externalEditor"), "템플릿은 통째로");
        assertEquals("D:\\a\\", m.get("editor.linkedPacks"), "\\\" 로 끝나는 경로 뒤의 주석이 값에 들어가지 않는다");
        assertEquals("a b", m.get("editor.commented"));
        assertEquals("\"a\"#b", m.get("editor.tight"), "공백 없는 # 은 주석으로 보지 않는다(예전 규칙)");
        assertEquals("\"Install it\" from site", m.get("server.requireModMessage"));
    }

    /** 설정 화면이 저장하는 형식(따옴표로 묶은 글)으로 쓰고 다시 읽으면 같은 값이고, 다시 저장해도 파일이 그대로다. */
    @Test
    void savedTextWithHashRoundTrips() {
        String once = UiConfig.applyChanges(UiConfig.DEFAULT_TEXT, Map.of("server.scriptsMessage", "\"See #rules on example.org\""));
        assertEquals("See #rules on example.org", UiConfig.parse(once).get("server.scriptsMessage"));
        String twice = UiConfig.applyChanges(once, Map.of("server.scriptsMessage", "\"" + UiConfig.parse(once).get("server.scriptsMessage") + "\""));
        assertEquals(once, twice);
    }

    // 4-bool(D12)
    @Test
    void booleanWordsAndUnknownValueFallsBackWithOneWarning() throws IOException {
        UiConfig cfg = config("""
                [b]
                t1 = true
                t2 = On
                t3 = " yes "
                t4 = 1
                f1 = FALSE
                f2 = off
                f3 = no
                f4 = 0
                bad = maybe
                """);
        for (String k : List.of("b.t1", "b.t2", "b.t3", "b.t4")) assertTrue(cfg.bool(k, false), k);
        for (String k : List.of("b.f1", "b.f2", "b.f3", "b.f4")) assertFalse(cfg.bool(k, true), k);
        assertTrue(cfg.bool("b.missing", true), "없으면 기본값");
        assertTrue(warnings.isEmpty(), warnings.toString());

        assertTrue(cfg.bool("b.bad", true), "모르는 값은 기본값");
        assertFalse(cfg.bool("b.bad", false));
        assertEquals(2, warnings.size(), "기본값마다 경고 한 번: " + warnings);
        cfg.bool("b.bad", true);
        assertEquals(2, warnings.size(), "같은 경고는 다시 보내지 않는다");
        assertTrue(warnings.get(0).contains("b.bad") && warnings.get(0).contains("maybe"), warnings.get(0));
    }

    // 4-trim: media.remote, screens.foreignWidgets, server.policy 같은 낱말 값
    @Test
    void choiceTrimsAndLowercasesAndWarnsOnUnknown() throws IOException {
        UiConfig cfg = config("""
                [media]
                remote = " Off "
                [screens]
                foreignWidgets = "Hide"
                [server]
                policy = "Local-First"
                [x]
                blank = ""
                bad = "sometimes"
                """);
        assertEquals("off", cfg.choice("media.remote", "pinned", List.of("pinned", "on", "off")));
        assertEquals("hide", cfg.choice("screens.foreignWidgets", "overlay", List.of("overlay", "vanilla", "hide")));
        assertEquals("local-first", cfg.choice("server.policy", "server-first", List.of("server-first", "local-first")));
        assertEquals("d", cfg.choice("x.blank", "d", List.of("a")));
        assertEquals("d", cfg.choice("x.missing", "d", List.of("a")));
        assertTrue(warnings.isEmpty(), warnings.toString());
        assertEquals("d", cfg.choice("x.bad", "d", List.of("a", "b")));
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).contains("x.bad") && warnings.get(0).contains("sometimes"), warnings.get(0));
    }

    @Test void integerClampsAndFallsBack() throws IOException {
        UiConfig c = config("[displays]\nmaxFps = 30\nmaxVisible = 9999\nmaxScripted = -3\nscale = big\nmaxTextureMB = \"64\"\n");
        assertEquals(30, c.integer("displays.maxFps", 1, 1, 240));
        assertEquals(256, c.integer("displays.maxVisible", 32, 1, 256));
        assertEquals(0, c.integer("displays.maxScripted", 8, 0, 64));
        assertEquals(2, c.integer("displays.scale", 2, 1, 4), "숫자가 아니면 기본값");
        assertEquals(64, c.integer("displays.maxTextureMB", 128, 1, 2048), "따옴표로 묶어도 된다");
        assertEquals(7, c.integer("displays.none", 7, 1, 9), "없으면 기본값");
    }
}
