package dev.magyul.betteruiux.core.i18n;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiDocumentLoader;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.sync.Bundle;
import dev.magyul.betteruiux.core.sync.SyncCodec;
import dev.magyul.betteruiux.core.sync.SyncMessage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 문서의 {@code {t:키}}, ui 폴더/팩의 언어 파일, 언어 전환, 번역할 문구의 전송. */
class DocumentI18nTest {
    @TempDir Path dir;
    private final String startLocale = I18n.locale();

    @AfterEach
    void restoreLocale() { I18n.setLocale(startLocale); }

    private static DrawList paint(UiDocument d) {
        DrawList l = new DrawList();
        d.paint(l, -1, -1);
        return l;
    }

    private static boolean hasText(DrawList l, String t) {
        return l.commands().stream().anyMatch(c -> c instanceof DrawCommand.DrawText d && d.text().equals(t));
    }

    private UiDocument load(String body) throws Exception {
        Files.createDirectories(dir.resolve("lang"));
        Files.writeString(dir.resolve("lang/ko_kr.json"), "{\"shop.title\": \"상점\", \"shop.coins\": \"코인 {coins}개\"}");
        Files.writeString(dir.resolve("lang/en_us.json"), "{\"shop.title\": \"Shop\", \"shop.coins\": \"{coins} coins\", \"shop.only_en\": \"English only\"}");
        Files.writeString(dir.resolve("t.uiml"), "<screen>" + body + "</screen>");
        UiDocument d = UiDocumentLoader.load(dir, "t", new FixedMetrics());
        d.layout(300, 200);
        return d;
    }

    @Test
    void tokensUseTheFoldersLangFileThenFallBackToEnglishThenTheModTable() throws Exception {
        I18n.setLocale("ko_kr");
        UiDocument d = load("<label text='{t:shop.title}'/><label text='{t:shop.only_en}'/><label text='{t:better_uiux.consent.allow}'/>"
                + "<label text='{t:no.such.key}'/><label text='{t:bad key}'/>");
        DrawList l = paint(d);
        assertTrue(hasText(l, "상점"), "ui 폴더의 lang/ko_kr.json");
        assertTrue(hasText(l, "English only"), "지금 언어에 없으면 en_us");
        assertTrue(hasText(l, "허용"), "폴더에 없는 키는 모드의 문구");
        assertTrue(hasText(l, "no.such.key"), "모르는 키는 키만 남는다");
        assertTrue(hasText(l, "{t:bad key}"), "키로 쓸 수 없는 글자는 그대로 둔다");
    }

    @Test
    void bindingsInsideATranslationAreFilledIn() throws Exception {
        I18n.setLocale("ko_kr");
        UiDocument d = load("<label text='{t:shop.coins}'/>");
        d.set("coins", 7);
        d.layout(300, 200);
        assertTrue(hasText(paint(d), "코인 7개"));
    }

    @Test
    void translatesWithoutAnyBindingAndSwitchesLanguageWhileOpen() throws Exception {
        I18n.setLocale("ko_kr");
        UiDocument d = load("<label id='a' text='{t:shop.title}'/>");
        assertTrue(hasText(paint(d), "상점"));
        int wide = d.query("#a").width();
        I18n.setLocale("en_us");
        d.layout(300, 200);
        assertTrue(hasText(paint(d), "Shop"), "언어를 바꾸면 열린 화면도 바뀐다");
        assertTrue(d.query("#a").width() != wide, "글자 폭도 다시 잰다");
    }

    @Test
    void documentWithoutALangSourceUsesTheModTable() throws Exception {
        I18n.setLocale("en_us");
        UiDocument d = UiDocument.parse("<screen><label text='{t:better_uiux.consent.allow}'/></screen>", new FixedMetrics());
        d.layout(200, 100);
        assertTrue(hasText(paint(d), "Allow"));
    }

    @Test
    void scriptsTranslateThroughTheDocument() throws Exception {
        I18n.setLocale("ko_kr");
        UiDocument d = load("<label text='x'/>");
        var dom = new dev.magyul.betteruiux.core.script.ScriptDom(d, null, null);
        assertEquals("상점", dom.translate("shop.title", new String[0]), "팩의 언어 파일이 먼저");
        assertEquals("3개 파일을 발행했습니다", dom.translate("better_uiux.sync.publish.done", new String[] {"3"}));
    }

    @Test
    void selectKeepsItsValueWhenLabelsAreTranslated() throws Exception {
        I18n.setLocale("ko_kr");
        Files.createDirectories(dir.resolve("lang"));
        UiDocument d = load("<select id='s' x='20' y='20' width='80' options='{t:shop.title},B' values='shop,b' value='shop'/>");
        UiElement s = d.query("#s");
        assertTrue(hasText(paint(d), "상점"), "닫힌 상자에는 지금 값의 문구가 보인다");
        d.mousePressed(s.x() + 5, s.y() + 5, 0);
        d.mouseReleased(s.x() + 5, s.y() + 5, 0);
        DrawCommand.DrawText b = paint(d).commands().stream().filter(c -> c instanceof DrawCommand.DrawText t && t.text().equals("B"))
                .map(c -> (DrawCommand.DrawText) c).findFirst().orElseThrow();
        d.mousePressed(b.x() + 2, b.y() + 2, 0);
        d.mouseReleased(b.x() + 2, b.y() + 2, 0);
        assertEquals("b", s.attr("value"), "값은 문구가 아니라 values 의 것");
    }

    @Test
    void messagesTravelAsKeyAndArguments() throws Exception {
        Msg sent = I18n.msg("better_uiux.sync.publish.done", 3);
        SyncMessage.PublishResult back = (SyncMessage.PublishResult) SyncCodec.decode(SyncCodec.encode(new SyncMessage.PublishResult(1, true, sent)));
        assertEquals(sent, back.message());
        I18n.setLocale("en_us");
        assertEquals("Published 3 file(s)", back.message().text());
        I18n.setLocale("ko_kr");
        assertEquals("3개 파일을 발행했습니다", back.message().text());
        assertEquals("Published 3 file(s)", back.message().english());

        Msg empty = ((SyncMessage.PublishResult) SyncCodec.decode(SyncCodec.encode(new SyncMessage.PublishResult(0, true, new Msg("", List.of()))))).message();
        assertTrue(empty.isEmpty());
        assertEquals("", empty.text());

        Msg longArg = I18n.msg("better_uiux.sync.publish.save_failed", "가".repeat(2000));
        Msg clipped = ((SyncMessage.PublishResult) SyncCodec.decode(SyncCodec.encode(new SyncMessage.PublishResult(1, false, longArg)))).message();
        assertTrue(clipped.args().get(0).endsWith("..."), "긴 인자는 잘라 보낸다");
    }

    @Test
    void bundlesMayCarryLangFilesButNoOtherJson() {
        assertNull(Bundle.checkPath("lang/ko_kr.json"));
        assertNull(Bundle.checkPath("shop/lang/en_us.json"));
        assertNull(Bundle.checkPath("_packs/mymod/shop/lang/ja_jp.json"));
        assertNotNull(Bundle.checkPath("lang/sub/ko_kr.json"));
        assertNotNull(Bundle.checkPath("data/ko_kr.json"));
        assertNotNull(Bundle.checkPath("lang/KO.json"));
        assertFalse(Bundle.checkPath("x.exe").isEmpty());
    }

    @Test
    void sourceLangTablesAreReadPerLocale() throws Exception {
        UiDocument d = load("<label text='x'/>");
        assertNotNull(d);
        var source = new dev.magyul.betteruiux.core.doc.source.LegacyDirSource(dir);
        assertEquals(Map.of("shop.title", "상점", "shop.coins", "코인 {coins}개"), source.lang("ko_kr"));
        assertTrue(source.lang("ja_jp").isEmpty());
        assertTrue(source.lang("../x").isEmpty());
    }
}
