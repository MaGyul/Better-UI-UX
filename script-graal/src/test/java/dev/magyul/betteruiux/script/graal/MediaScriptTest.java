package dev.magyul.betteruiux.script.graal;

import static org.junit.jupiter.api.Assertions.*;

import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.xml.UiNode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 스크립트의 HTMLMediaElement API({@code play pause currentTime duration paused ended muted volume loop ...})와 재생 이벤트. 재생기는 가짜. */
class MediaScriptTest {
    /** 재생기 대신: 조작을 받아 상태를 바꾸고 적어 둔다. */
    static final class FakeHost implements UiDocument.MediaHost {
        final Map<Integer, UiDocument.MediaState> states = new HashMap<>();
        final List<String> calls = new ArrayList<>();

        void ready(UiNode n, long durMs) {
            states.put(n.uid(), new UiDocument.MediaState(true, false, false, false, false, false, 0, durMs, false, 1, null));
        }

        @Override public void frame(UiDocument doc) { }

        @Override public String texture(UiNode node, String src) { return src; }

        @Override public UiDocument.MediaState state(UiNode node) { return states.get(node.uid()); }

        @Override public void control(UiNode node, String action, double value) {
            calls.add(action + (action.equals("seek") ? ":" + Math.round(value) : ""));
            UiDocument.MediaState s = states.get(node.uid());
            if (s == null) return;
            boolean playing = action.equals("play") || (!action.equals("pause") && s.playing());
            long pos = action.equals("seek") ? Math.round(value) : s.positionMs();
            states.put(node.uid(), new UiDocument.MediaState(true, false, playing, s.started() || playing, false, s.hasFrame(), pos,
                    s.durationMs(), s.muted(), s.volume(), null));
        }
    }

    private Harness h;
    private final FakeHost media = new FakeHost();

    @BeforeEach
    void open() throws Exception {
        h = new Harness("<screen><audio id=\"a\" src=\"file:x.ogg\" controls=\"\"/><video id=\"v\" src=\"file:x.mp4\" width=\"64\" height=\"36\"/>"
                + "<label id=\"l\" text=\"x\"/></screen>").start();
        h.doc.setMediaHost(media);
        media.ready(h.doc.query("#a").node(), 90_000);
    }

    @AfterEach
    void close() { h.close(); }

    @Test void readsStateAndDefaults() throws Exception {
        assertEquals("true|false|90|0|4|false|1", h.eval("(function () { var a = document.getElementById('a');"
                + " return [a.paused, a.ended, a.duration, a.currentTime, a.readyState, a.muted, a.volume].join('|'); })()"));
        // <video> 는 예전처럼 속성이 없으면 자동·반복 재생 + 음소거, 재생기가 아직 없으면 길이 NaN
        assertEquals("true|true|true|NaN|0", h.eval("(function () { var v = document.getElementById('v');"
                + " return [v.muted, v.loop, v.autoplay, v.duration, v.readyState].join('|'); })()"));
        assertEquals("false|false", h.eval("[document.getElementById('a').loop, document.getElementById('a').autoplay].join('|')"));
        assertEquals("true", h.eval("document.getElementById('a').controls"));
    }

    @Test void playPauseSeekGoToThePlayer() throws Exception {
        h.load("var log = []; function t() { var a = document.getElementById('a');"
                + " var p = a.play(); log.push(a.paused);"
                + " a.currentTime = 12.5; log.push(a.currentTime);"
                + " a.pause(); log.push(a.paused);"
                + " p.then(function () { log.push('resolved'); });"
                + " return log.join('|'); }"
                + " function later() { return log.join('|'); }");
        assertEquals("false|12.5|true", h.call("t"));
        assertEquals(List.of("play", "seek:12500", "pause"), media.calls);
        assertTrue(String.valueOf(h.call("later")).endsWith("resolved"), "play() 의 Promise 가 풀린다");
    }

    @Test void mutedVolumeLoopAreAttributes() throws Exception {
        h.load("function t() { var a = document.getElementById('a'); a.muted = true; a.volume = 0.25; a.loop = true; a.autoplay = true;"
                + " return [a.muted, a.volume, a.loop, a.getAttribute('muted'), a.getAttribute('volume'), a.getAttribute('loop')].join('|'); }");
        assertEquals("true|0.25|true|true|0.25|true", h.call("t"));
        assertEquals("true", h.doc.query("#a").attr("autoplay"));
        assertEquals("IndexSizeError", h.eval("(function () { try { document.getElementById('a').volume = 2; } catch (e) { return e.name; } })()"));
        assertEquals("TypeError", h.eval("(function () { try { document.getElementById('a').currentTime = NaN; } catch (e) { return e.name; } })()"));
    }

    @Test void playRejectsWhenNotMediaOrFailed() throws Exception {
        h.load("var out = 'pending'; function t(id) { out = 'pending'; document.getElementById(id).play().then(function () { out = 'ok'; },"
                + " function (e) { out = e.name + ':' + e.message; }); }  function result() { return out; }");
        h.call("t", "l");
        assertTrue(String.valueOf(h.call("result")).startsWith("NotSupportedError"), "미디어가 아닌 요소");
        UiNode a = h.doc.query("#a").node();
        media.states.put(a.uid(), new UiDocument.MediaState(false, true, false, false, false, false, 0, 0, false, 1, "FFmpeg 필요"));
        h.call("t", "a");
        assertEquals("NotSupportedError:FFmpeg 필요", h.call("result"));
        assertEquals("4|FFmpeg 필요", h.eval("(function () { var e = document.getElementById('a').error; return e.code + '|' + e.message; })()"));
        assertTrue(media.calls.isEmpty(), "실패한 재생기에는 조작을 보내지 않는다");
    }

    @Test void mediaEventsReachListenersAndDoNotBubble() throws Exception {
        h.load("var got = []; var a = document.getElementById('a');"
                + " a.addEventListener('play', function (e) { got.push('play:' + e.bubbles + ':' + e.isTrusted); });"
                + " a.onended = function () { got.push('ended'); };"
                + " a.addEventListener('timeupdate', function () { got.push('t' + Math.round(a.currentTime)); });"
                + " document.addEventListener('play', function () { got.push('bubbled'); });"
                + " function result() { return got.join(','); }");
        UiNode a = h.doc.query("#a").node();
        h.doc.fireMediaEvent(a, "play");
        media.control(a, "seek", 3000);
        h.doc.fireMediaEvent(a, "timeupdate");
        h.doc.fireMediaEvent(a, "ended");
        assertEquals("play:false:true,t3,ended", h.call("result"));
    }

    /** 파일이 금방 열려 스크립트 init 전에 난 이벤트(loadedmetadata, canplay)도 init 에서 단 리스너가 받는다(브라우저처럼). */
    @Test void eventsBeforeInitAreDeliveredAfterInit() throws Exception {
        try (Harness early = new Harness("<screen><audio id=\"a\" src=\"file:x.ogg\"/>"
                + "<script>var got = []; var a = document.getElementById('a');"
                + " a.addEventListener('loadedmetadata', function () { got.push('meta'); });"
                + " a.addEventListener('canplay', function () { got.push('canplay'); a.play(); });"
                + " function result() { return got.join(','); }</script></screen>")) {
            FakeHost m = new FakeHost();
            early.doc.setMediaHost(m);
            UiNode a = early.doc.query("#a").node();
            m.ready(a, 1000);
            early.doc.fireMediaEvent(a, "loadedmetadata");                // init 전: 리스너가 아직 없다
            early.doc.fireMediaEvent(a, "canplay");
            early.start();                                                // 스크립트 불러오기 + init → 모아 둔 이벤트를 보낸다
            assertEquals("meta,canplay", early.call("result"));
            assertEquals(List.of("play"), m.calls);
        }
    }

    @Test void canPlayType() throws Exception {
        assertEquals("maybe||maybe", h.eval("[document.getElementById('a').canPlayType('audio/ogg; codecs=vorbis'),"
                + " document.getElementById('a').canPlayType('image/png'), document.getElementById('v').canPlayType('video/webm')].join('|')"));
    }

    /** 배속: 속성으로 저장되고(재생기가 다음 찾기 때 따른다) 0.25~4 로 잘린다. 0 이하·NaN 은 오류. 음높이 유지는 기본 true. ratechange 핸들러 속성도 된다. */
    @Test void playbackRateAndPreservesPitch() throws Exception {
        assertEquals("1|true|2|2|0.25|4|NotSupportedError|TypeError|false|false|true", h.eval("(function () {"
                + " var a = document.getElementById('a'), r = [a.playbackRate, a.preservesPitch];"
                + " a.playbackRate = 2; r.push(a.playbackRate, a.getAttribute('playbackrate'));"
                + " a.playbackRate = 0.1; r.push(a.playbackRate); a.playbackRate = 9; r.push(a.playbackRate);"
                + " try { a.playbackRate = 0; } catch (e) { r.push(e.name); }"
                + " try { a.playbackRate = NaN; } catch (e) { r.push(e.name); }"
                + " a.preservesPitch = false; r.push(a.preservesPitch, a.getAttribute('preservespitch'));"
                + " a.onratechange = function () {}; r.push(typeof a.onratechange === 'function');"
                + " return r.join('|'); })()"));
    }
}
