package dev.magyul.betteruiux.core.script;

import static org.junit.jupiter.api.Assertions.*;

import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.xml.UiNode;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 스크립트 스레드에서 부른 재생 조작: 렌더 스레드가 처리하기 전에도 결과가 상태에 미리 보인다. */
class ScriptDomMediaTest {
    @Test void pendingControlsAreOverlaidUntilTheRenderThreadRuns() throws Exception {
        UiDocument doc = UiDocument.parse("<screen><audio id=\"a\" src=\"file:x.ogg\"/><label id=\"l\"/></screen>", new FixedMetrics());
        doc.layout(200, 100);
        UiNode a = doc.query("#a").node();
        List<String> calls = new ArrayList<>();
        UiDocument.MediaState[] st = {new UiDocument.MediaState(true, false, false, false, false, false, 1_000, 60_000, false, 1, null)};
        doc.setMediaHost(new UiDocument.MediaHost() {
            @Override public void frame(UiDocument d) { }

            @Override public String texture(UiNode node, String src) { return src; }

            @Override public UiDocument.MediaState state(UiNode node) { return node == a ? st[0] : null; }

            @Override public void control(UiNode node, String action, double value) { calls.add(action + ":" + Math.round(value)); }
        });
        ScriptDom dom = new ScriptDom(doc, CommandPolicy.denyAll(), null);
        ArrayDeque<Runnable> render = new ArrayDeque<>();
        dom.setRenderThread(render::add);
        int uid = dom.handle(a);

        double[] m = dom.media(uid);
        assertEquals(1, m[ScriptDom.M_IS_MEDIA]);
        assertEquals(0, m[ScriptDom.M_PLAYING]);
        assertEquals(60_000, m[ScriptDom.M_DUR_MS]);
        assertEquals(4, m[ScriptDom.M_READY_STATE]);

        dom.mediaControl(uid, "play", 0);
        dom.mediaControl(uid, "seek", 30_000);
        m = dom.media(uid);
        assertEquals(1, m[ScriptDom.M_PLAYING], "play() 직후 paused=false");
        assertEquals(30_000, m[ScriptDom.M_POS_MS], "currentTime = 30 직후 그 값");
        assertTrue(calls.isEmpty(), "아직 렌더 스레드가 처리하지 않았다");

        while (!render.isEmpty()) render.poll().run();                 // 렌더 스레드
        assertEquals(List.of("play:0", "seek:30000"), calls);
        m = dom.media(uid);
        assertEquals(0, m[ScriptDom.M_PLAYING], "처리한 뒤에는 재생기 상태를 그대로(가짜 재생기는 멈춘 채)");
        assertEquals(1_000, m[ScriptDom.M_POS_MS]);

        assertArrayEquals(new double[] {0}, dom.media(dom.handle(doc.query("#l").node())), "미디어 요소가 아님");
        assertThrows(ScriptDom.DomError.class, () -> dom.mediaControl(dom.handle(doc.query("#l").node()), "play", 0));
        assertThrows(IllegalArgumentException.class, () -> dom.mediaControl(uid, "seek", Double.NaN));
        assertThrows(ScriptDom.DomError.class, () -> dom.mediaControl(uid, "explode", 0));
        st[0] = new UiDocument.MediaState(false, true, false, false, false, false, 0, 0, false, 1, "bad");
        assertEquals("bad", dom.mediaError(uid));
    }

    private static void denied(org.junit.jupiter.api.function.Executable call) {
        ScriptDom.DomError e = assertThrows(ScriptDom.DomError.class, call);
        assertEquals("SecurityError", e.domName(), e.getMessage());
    }

    /**
     * code-issues 2.1(D3): 스크립트는 {@code <audio>}/{@code <video>} 의 src·poster 에 팩 상대 경로·{@code file:}·텍스처 id 를 쓸 수 있다.
     * 전에는 텍스처 id 만 받아 {@code el.src = 'next.ogg'} 가 SecurityError 였다. 원격(http(s), {@code //})·다른 팩·바인딩은 계속 막는다.
     */
    @Test void scriptsMaySetLocalMediaAddresses() throws Exception {
        UiDocument doc = UiDocument.parse("<screen><video id=\"v\" src=\"file:x.mp4\"/><audio id=\"a\" src=\"file:x.ogg\"/><column id=\"top\"/></screen>",
                new FixedMetrics());
        ScriptDom dom = new ScriptDom(doc, CommandPolicy.denyAll(), null);
        int v = dom.handle(doc.query("#v").node()), a = dom.handle(doc.query("#a").node()), top = dom.handle(doc.query("#top").node());
        for (String ok : List.of("clip.mp4", "media/clip 2.mp4", "/media/clip.mp4", "../shared/clip.mp4", "file:other.mp4", "")) {
            dom.setAttr(v, "src", ok);
            assertEquals(ok, doc.query("#v").attr("src"));
        }
        dom.setAttr(v, "poster", "media/poster.png");
        dom.setAttr(v, "POSTER", "file:poster.png");
        dom.setAttr(v, "poster", "minecraft:textures/block/dirt.png");
        dom.setAttr(a, "src", "sfx/next.ogg");
        dom.setAttr(a, "src", "file:next.ogg");
        dom.setInnerXml(top, "<audio src=\"bgm.ogg\"/><video src=\"file:a.mp4\" poster=\"p.png\"/>");

        for (String bad : List.of("https://evil.example/a.mp4#sha256=00", "http://evil.example/a.mp4", "HTTPS://evil.example/a.mp4", "//evil.example/a.mp4",
                "uipack://packs/other/a.mp4", "file:../a.mp4", "file:/etc/a.mp4", "file:", "{url}", "a{x}.mp4", "${p}.mp4", "{=path}",
                "a\\b.mp4", "a\u0001.mp4", "data:video/mp4;base64,AAAA")) {
            denied(() -> dom.setAttr(v, "src", bad));
            denied(() -> dom.setAttr(v, "poster", bad));
            denied(() -> dom.setAttr(a, "src", bad));
        }
        denied(() -> dom.setInnerXml(top, "<audio src=\"https://evil.example/a.ogg\"/>"));
        denied(() -> dom.insertAdjacent(top, "beforeend", "<video poster=\"http://evil.example/p.png\"/>"));
        assertEquals("p.png", doc.query("#top video").attr("poster"), "거절하면 그대로");
    }

    /** 서버가 연 화면의 스크립트는 팩 상대 경로만(D3): {@code file:} 은 플레이어 컴퓨터의 파일이라 막는다. */
    @Test void serverScreenScriptsMayOnlyUsePackRelativeMedia() throws Exception {
        UiDocument doc = UiDocument.parse("<screen><video id=\"v\" src=\"intro.mp4\"/><column id=\"top\"/></screen>", new FixedMetrics());
        doc.markServerUi();
        ScriptDom dom = new ScriptDom(doc, CommandPolicy.denyAll(), null);
        int v = dom.handle(doc.query("#v").node()), top = dom.handle(doc.query("#top").node());
        dom.setAttr(v, "src", "media/next.mp4");
        dom.setAttr(v, "poster", "media/next.png");
        denied(() -> dom.setAttr(v, "src", "file:x.mp4"));
        denied(() -> dom.setAttr(v, "poster", "file:x.png"));
        denied(() -> dom.setAttr(v, "src", "https://evil.example/a.mp4"));
        denied(() -> dom.setInnerXml(top, "<audio src=\"file:bgm.ogg\"/>"));
        dom.setInnerXml(top, "<audio src=\"bgm.ogg\"/>");
        assertEquals("media/next.mp4", doc.query("#v").attr("src"));
    }

    /** F12c(D45): {@code <image>} 의 src 도 미디어와 같은 규칙. 팩 안 경로·{@code file:}·텍스처 id 는 되고, 원격·다른 팩·바인딩은 막는다. 서버 화면은 {@code file:} 도. */
    @Test void scriptsMaySetLocalImageAddresses() throws Exception {
        UiDocument doc = UiDocument.parse("<screen><image id=\"i\" src=\"pic.png\"/><column id=\"top\"/></screen>", new FixedMetrics());
        ScriptDom dom = new ScriptDom(doc, CommandPolicy.denyAll(), null);
        int i = dom.handle(doc.query("#i").node()), top = dom.handle(doc.query("#top").node());
        for (String ok : List.of("spin.gif", "img/a b.png", "/img/a.png", "file:demo.png", "minecraft:textures/block/dirt.png", "sprite:minecraft:widget/button", "")) {
            dom.setAttr(i, "src", ok);
            assertEquals(ok, doc.query("#i").attr("src"));
        }
        dom.setInnerXml(top, "<image src=\"pic.png\"/><image SRC=\"file:p.png\"/>");
        for (String bad : List.of("https://evil.example/a.png", "//evil.example/a.png", "uipack://packs/other/a.png", "file:../a.png", "{url}", "a\b.png")) {
            denied(() -> dom.setAttr(i, "src", bad));
        }
        denied(() -> dom.setStyle(i, "background-image", "url(pic.png)"));    // 스타일 url() 은 그대로 텍스처·스프라이트만

        UiDocument server = UiDocument.parse("<screen><image id=\"i\" src=\"pic.png\"/></screen>", new FixedMetrics());
        server.markServerUi();
        ScriptDom sdom = new ScriptDom(server, CommandPolicy.denyAll(), null);
        int si = sdom.handle(server.query("#i").node());
        sdom.setAttr(si, "src", "spin.gif");
        assertEquals("spin.gif", server.query("#i").attr("src"));
        denied(() -> sdom.setAttr(si, "src", "file:demo.png"));
    }

    /** 스크립트 런타임을 준비하는 동안(아직 ScriptEvents 가 없다) 난 재생 이벤트는 모아 두었다가 init 뒤에 보낸다. 포기하면 버린다. */
    @Test void mediaEventsWaitForPendingScripts() throws Exception {
        UiDocument doc = UiDocument.parse("<screen><audio id=\"a\" src=\"file:x.ogg\"/></screen>", new FixedMetrics());
        doc.layout(200, 100);
        UiNode a = doc.query("#a").node();
        List<String> got = new ArrayList<>();
        UiDocument.ScriptEvents se = new UiDocument.ScriptEvents() {
            @Override public boolean wants(String type, UiNode target) { return true; }

            @Override public boolean holds(String type, UiNode target) { return false; }

            @Override public int reserve() { return 1; }

            @Override public void dispatch(String type, UiNode target, java.util.Map<String, Object> fields, int eventId) {
                got.add(type + ":" + fields.get("bubbles"));
            }

            @Override public int resolve(int eventId, boolean expired) { return 1; }
        };
        doc.setScriptsPending(true);
        doc.fireMediaEvent(a, "loadedmetadata");
        doc.fireMediaEvent(a, "canplay");
        doc.setScriptEvents(se);
        doc.flushMediaEvents();
        assertEquals(List.of("loadedmetadata:false", "canplay:false"), got, "순서대로, 버블링 없이");
        doc.fireMediaEvent(a, "play");
        assertEquals("play:false", got.getLast(), "init 뒤에는 바로");

        UiDocument other = UiDocument.parse("<screen><audio id=\"a\" src=\"file:x.ogg\"/></screen>", new FixedMetrics());
        other.setScriptsPending(true);
        other.fireMediaEvent(other.query("#a").node(), "canplay");
        other.setScriptsPending(false);                                // 런타임을 못 붙였다
        other.setScriptEvents(se);
        other.flushMediaEvents();
        assertEquals(3, got.size(), "포기한 뒤의 이벤트는 버린다");
    }
}
