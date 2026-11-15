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
