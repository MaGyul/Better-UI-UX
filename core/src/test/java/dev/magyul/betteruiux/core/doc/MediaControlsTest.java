package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.*;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.layout.LayoutBox;
import dev.magyul.betteruiux.core.xml.UiNode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** {@code <audio>}/{@code <video>}: 레이아웃(controls 없는 audio 는 자리 없음), 컨트롤 바 그리기/입력, poster. 재생기는 가짜(MediaHost). */
class MediaControlsTest {
    /** 재생기 대신: 상태를 들고 있고, 받은 조작을 적어 둔다. */
    static final class FakeHost implements UiDocument.MediaHost {
        final Map<Integer, UiDocument.MediaState> states = new HashMap<>();
        final List<String> calls = new ArrayList<>();
        final List<String> textures = new ArrayList<>();

        void set(UiElement el, boolean ready, boolean playing, boolean started, boolean hasFrame, long pos, long dur) {
            states.put(el.node().uid(), new UiDocument.MediaState(ready, false, playing, started, false, hasFrame, pos, dur,
                    BuiltinWidgets.MediaAttrs.flag(el.attr("muted"), el.tag().equals("video")), BuiltinWidgets.MediaAttrs.volume(el.attr("volume")), null));
        }

        @Override public void frame(UiDocument doc) { }

        @Override public String texture(UiNode node, String src) {
            textures.add(src);
            return "media:" + node.uid();
        }

        @Override public UiDocument.MediaState state(UiNode node) { return states.get(node.uid()); }

        @Override public void control(UiNode node, String action, double value) {
            calls.add(action + (action.equals("seek") ? ":" + Math.round(value) : ""));
            UiDocument.MediaState s = states.get(node.uid());
            if (s == null) return;
            boolean playing = action.equals("play") || (!action.equals("pause") && s.playing());
            long pos = action.equals("seek") ? Math.round(value) : s.positionMs();
            states.put(node.uid(), new UiDocument.MediaState(s.ready(), s.failed(), playing, s.started() || playing, s.ended(), s.hasFrame(),
                    pos, s.durationMs(), s.muted(), s.volume(), s.error()));
        }
    }

    private final FakeHost host = new FakeHost();

    private UiDocument doc(String body) throws Exception {
        UiDocument d = UiDocument.parse("<screen><column x=\"10\" y=\"10\" gap=\"4\">" + body + "</column></screen>", new FixedMetrics());
        d.setMediaHost(host);
        d.layout(400, 300);
        return d;
    }

    private static DrawList paint(UiDocument d, int mx, int my) {
        DrawList l = new DrawList();
        d.paint(l, mx, my);
        return l;
    }

    private static boolean hasText(DrawList l, String t) {
        return l.commands().stream().anyMatch(c -> c instanceof DrawCommand.DrawText d && d.text().contains(t));
    }

    private static List<String> textures(DrawList l) {
        return l.commands().stream().filter(c -> c instanceof DrawCommand.DrawTexture).map(c -> ((DrawCommand.DrawTexture) c).texture()).toList();
    }

    // ---- 레이아웃 ----

    @Test void audioWithoutControlsTakesNoSpace() throws Exception {
        UiDocument d = doc("<label id=\"a\" text=\"A\"/><audio id=\"s\" src=\"file:x.ogg\" autoplay=\"\"/><label id=\"b\" text=\"B\"/>");
        LayoutBox a = d.findById("a"), b = d.findById("b");
        assertEquals(a.y + a.h + 4, b.y, "controls 없는 <audio> 는 자리(와 간격)를 차지하지 않는다");
        assertFalse(d.findById("s").visible());
        assertTrue(hasText(paint(d, 0, 0), "A"));
    }

    @Test void audioWithControlsIsABar() throws Exception {
        UiDocument d = doc("<audio id=\"s\" src=\"file:x.ogg\" controls=\"\"/>");
        LayoutBox s = d.findById("s");
        assertTrue(s.visible());
        assertEquals(160, s.w);
        assertTrue(s.h >= BuiltinWidgets.MediaControls.BTN);
        UiDocument off = doc("<audio id=\"s\" src=\"file:x.ogg\" controls=\"false\"/>");
        assertFalse(off.findById("s").visible(), "controls=\"false\" 는 끔");
    }

    @Test void videoKeepsItsOwnSizeWithControls() throws Exception {
        UiDocument d = doc("<video id=\"v\" src=\"file:x.mp4\" width=\"160\" height=\"90\" controls=\"\"/>");
        LayoutBox v = d.findById("v");
        assertEquals(160, v.w);
        assertEquals(90, v.h, "컨트롤 위젯이 있어도 영상 상자 크기");
    }

    // ---- 컨트롤 바 ----

    @Test void barShowsTimeAndTogglesPlay() throws Exception {
        UiDocument d = doc("<audio id=\"s\" src=\"file:x.ogg\" controls=\"\"/>");
        UiElement s = d.query("#s");
        host.set(s, true, false, false, false, 12_000, 90_000);
        assertTrue(hasText(paint(d, 0, 0), "0:12 / 1:30"));
        LayoutBox b = d.findById("s");
        d.mousePressed(b.x + 6, b.y + b.h / 2, 0);                      // ▶ 버튼
        d.mouseReleased(b.x + 6, b.y + b.h / 2, 0);
        assertEquals(List.of("play"), host.calls);
        d.mousePressed(b.x + 6, b.y + b.h / 2, 0);
        d.mouseReleased(b.x + 6, b.y + b.h / 2, 0);
        assertEquals(List.of("play", "pause"), host.calls);
    }

    @Test void dragOnTrackSeeksOnceOnRelease() throws Exception {
        UiDocument d = doc("<audio id=\"s\" src=\"file:x.ogg\" controls=\"\" width=\"300\"/>");
        UiElement s = d.query("#s");
        host.set(s, true, true, true, false, 0, 100_000);
        paint(d, 0, 0);
        LayoutBox b = d.findById("s");
        var w = (BuiltinWidgets.MediaControls) b.widget;
        var l = w.layout(new int[] {b.x, b.y, b.w, b.h}, host.state(s.node()));
        int y = b.y + b.h / 2;
        d.mousePressed(l.trackX() + l.trackW() / 4, y, 0);
        d.mouseDragged(l.trackX() + l.trackW() / 2, y);
        assertTrue(host.calls.isEmpty(), "끄는 동안에는 옮기지 않는다");
        d.mouseReleased(l.trackX() + l.trackW() / 2, y, 0);
        assertEquals(1, host.calls.size());
        long ms = Long.parseLong(host.calls.getFirst().substring("seek:".length()));
        assertEquals(50_000, ms, 2_000, "진행 바 가운데 = 길이의 절반");
    }

    @Test void muteButtonAndWheelChangeAttributes() throws Exception {
        UiDocument d = doc("<audio id=\"s\" src=\"file:x.ogg\" controls=\"\"/>");
        UiElement s = d.query("#s");
        host.set(s, true, true, true, false, 0, 10_000);
        LayoutBox b = d.findById("s");
        var w = (BuiltinWidgets.MediaControls) b.widget;
        int mx = w.layout(new int[] {b.x, b.y, b.w, b.h}, host.state(s.node())).muteX() + 4, my = b.y + b.h / 2;   // 스피커는 재생 버튼 옆(F10g-1)
        d.mousePressed(mx, my, 0);
        d.mouseReleased(mx, my, 0);
        assertEquals("true", s.attr("muted"), "음소거는 속성으로(재생기가 속성을 따른다)");
        d.mouseScrolled(mx, my, -1);
        assertEquals("0.9", s.attr("volume"));
    }

    /** F10g-1: 스피커 위에 마우스를 올리면 볼륨 게이지가 펼쳐지고, 끌면 볼륨이 바뀌며 음소거가 풀린다. ↑/↓ 도 볼륨. */
    @Test void volumeGaugeOpensOnHoverAndDrags() throws Exception {
        UiDocument d = doc("<audio id=\"s\" src=\"file:x.ogg\" controls=\"\" muted=\"\" width=\"300\"/>");
        UiElement s = d.query("#s");
        host.set(s, true, true, true, false, 0, 10_000);
        LayoutBox b = d.findById("s");
        var w = (BuiltinWidgets.MediaControls) b.widget;
        int[] r = {b.x, b.y, b.w, b.h};
        assertEquals(0, w.layout(r, host.state(s.node())).volW(), "처음에는 접혀 있다");
        int my = b.y + b.h / 2;
        paint(d, w.layout(r, host.state(s.node())).muteX() + 4, my);
        var l = w.layout(r, host.state(s.node()));
        assertEquals(BuiltinWidgets.MediaControls.VOL_W, l.volW(), "스피커 위에서 펼쳐진다");
        d.mousePressed(l.volX() + l.volW() / 2, my, 0);
        d.mouseDragged(l.volX() + l.volW() / 4, my);
        d.mouseReleased(l.volX() + l.volW() / 4, my, 0);
        assertEquals(0.25, Double.parseDouble(s.attr("volume")), 0.051);
        assertEquals("false", s.attr("muted"), "0 보다 크게 올리면 음소거가 풀린다");
        d.focus(s);
        d.keyPressed(UiKey.UP, false, false);
        assertEquals(0.35, Double.parseDouble(s.attr("volume")), 0.051);
    }

    /** F10g-1: 영상의 전체 화면 버튼 → 화면 전체를 검게 칠하고 영상을 크게, 입력은 그 컨트롤이 받고 Esc 는 전체 화면만 끝낸다. */
    @Test void videoFullscreenButtonAndEscape() throws Exception {
        UiDocument d = doc("<video id=\"v\" src=\"file:x.mp4\" width=\"160\" height=\"90\" controls=\"\"/>");
        UiElement v = d.query("#v");
        host.set(v, true, false, false, true, 3_000, 10_000);
        LayoutBox b = d.findById("v");
        var w = (BuiltinWidgets.MediaControls) b.widget;
        var l = w.layout(new int[] {b.x, b.y + b.h - w.barH(), b.w, w.barH()}, host.state(v.node()));
        assertTrue(l.fsX() > 0, "영상에는 전체 화면 버튼");
        int by = b.y + b.h - w.barH() / 2;
        d.mousePressed(l.fsX() + 4, by, 0);
        d.mouseReleased(l.fsX() + 4, by, 0);
        assertSame(v.node(), d.fullscreenNode());
        DrawList list = paint(d, 200, 290);
        assertTrue(list.commands().stream().anyMatch(c -> c instanceof DrawCommand.FillRect f && f.x() == 0 && f.y() == 0 && f.w() == 400 && f.h() == 300
                && f.argb() == 0xFF000000), "화면 전체 검은 바탕");
        assertTrue(list.commands().stream().anyMatch(c -> c instanceof DrawCommand.DrawTexture tx && tx.texture().startsWith("media:") && tx.w() >= 300),
                "영상을 크게 그린다");
        d.mousePressed(6, 300 - w.barH() / 2, 0);                         // 화면 아래 막대의 ▶
        d.mouseReleased(6, 300 - w.barH() / 2, 0);
        assertEquals("play", host.calls.getLast(), "전체 화면 막대가 누름을 받는다");
        assertTrue(d.keyPressed(UiKey.ESCAPE, false, false));
        assertNull(d.fullscreenNode(), "Esc 는 전체 화면만 끝낸다");
    }

    @Test void keysWhenFocused() throws Exception {
        UiDocument d = doc("<audio id=\"s\" src=\"file:x.ogg\" controls=\"\"/>");
        UiElement s = d.query("#s");
        host.set(s, true, true, true, false, 20_000, 60_000);
        d.focus(s);
        assertTrue(d.keyPressed(UiKey.RIGHT, false, false));
        assertTrue(d.keyPressed(UiKey.LEFT, false, false));
        assertTrue(d.keyPressed(UiKey.SPACE, false, false));
        assertTrue(d.charTyped('m'));
        assertEquals(List.of("seek:25000", "seek:20000", "pause"), host.calls);
        assertEquals("true", s.attr("muted"));
    }

    @Test void videoBarHiddenWhilePlayingUnlessHovered() throws Exception {
        UiDocument d = doc("<video id=\"v\" src=\"file:x.mp4\" width=\"160\" height=\"90\" controls=\"\"/>");
        UiElement v = d.query("#v");
        host.set(v, true, true, true, true, 3_000, 10_000);
        assertFalse(hasText(paint(d, 399, 299), "0:03"), "재생 중 + 마우스 밖 = 막대 숨김");
        LayoutBox b = d.findById("v");
        assertTrue(hasText(paint(d, b.x + 50, b.y + 30), "0:03"), "마우스를 올리면 보인다");
        host.control(v.node(), "pause", 0);
        assertTrue(hasText(paint(d, 399, 299), "0:03"), "멈추면 보인다");
        d.mousePressed(b.x + 80, b.y + 20, 0);                        // 영상 위(막대 밖) 클릭 = 재생/멈춤
        d.mouseReleased(b.x + 80, b.y + 20, 0);
        assertEquals("play", host.calls.getLast());
    }

    @Test void noControlsNoBarAndNoInputCapture() throws Exception {
        UiDocument d = doc("<video id=\"v\" src=\"file:x.mp4\" width=\"160\" height=\"90\"/>");
        UiElement v = d.query("#v");
        host.set(v, true, false, false, false, 3_000, 10_000);
        assertFalse(hasText(paint(d, 0, 0), "0:03"));
        LayoutBox b = d.findById("v");
        d.mousePressed(b.x + 10, b.y + 10, 0);
        d.mouseReleased(b.x + 10, b.y + 10, 0);
        assertTrue(host.calls.isEmpty());
    }

    /**
     * 누름 대상({@link UiDocument#pressTargetAt}, {@link UiWidget#takesPress}): 조작 막대가 있는 {@code <audio>} 는 막대(요소 상자)의 왼쪽 누름,
     * {@code controls} 가 있는 {@code <video>} 는 화면 어디든 왼쪽 누름(누르면 재생/멈춤)만 받는다. controls 가 없거나 꺼졌거나 오른쪽 누름이면
     * 대상이 아니다: 대체된 컨테이너 화면이 그 누름을 바닐라(바깥 버리기)에 먼저 준다(screen-replace-plan 4.0 의 9단계).
     */
    @Test void pressTargetOnlyWhereControlsTakeThePress() throws Exception {
        UiDocument d = doc("<audio id=\"s\" src=\"file:x.ogg\" controls=\"\"/>"
                + "<video id=\"v\" src=\"file:x.mp4\" width=\"120\" height=\"60\" controls=\"\"/>"
                + "<video id=\"n\" src=\"file:x.mp4\" width=\"120\" height=\"60\"/>"
                + "<video id=\"off\" src=\"file:x.mp4\" width=\"120\" height=\"60\" controls=\"\" enabled=\"false\"/>");
        paint(d, -1, -1);
        LayoutBox s = d.findById("s"), v = d.findById("v"), n = d.findById("n"), off = d.findById("off");
        assertTrue(d.pressTargetAt(s.x + 6, s.y + s.h / 2, 0), "audio 의 조작 막대");
        assertTrue(d.pressTargetAt(s.x + s.w - 8, s.y + s.h / 2, 0), "audio 의 음소거 단추");
        assertFalse(d.pressTargetAt(s.x + 6, s.y + s.h / 2, 2), "audio 막대의 오른쪽 누름");
        var audio = (BuiltinWidgets.MediaControls) s.widget;
        assertFalse(audio.takesPress(d.query("#s"), s.x + 6, s.y + s.h + 2, 0), "audio 막대 밖");
        assertTrue(d.pressTargetAt(v.x + 80, v.y + 20, 0), "video 의 화면(막대 밖)도 받는다: 누르면 재생/멈춤");
        assertTrue(d.pressTargetAt(v.x + 6, v.y + v.h - 4, 0), "video 의 조작 막대");
        assertFalse(d.pressTargetAt(v.x + 80, v.y + 20, 2), "video 의 오른쪽 누름");
        assertFalse(d.pressTargetAt(n.x + 80, n.y + 20, 0), "controls 없는 video 는 표시만 한다");
        assertFalse(d.pressTargetAt(n.x + 6, n.y + n.h - 4, 0), "controls 없는 video 의 아래쪽");
        assertFalse(d.pressTargetAt(off.x + 80, off.y + 20, 0), "꺼진 video");
    }

    // ---- poster ----

    @Test void posterUntilStartedAndFirstFrame() throws Exception {
        UiDocument d = doc("<video id=\"v\" src=\"file:x.mp4\" poster=\"file:p.png\" width=\"160\" height=\"90\"/>");
        UiElement v = d.query("#v");
        host.set(v, true, false, false, false, 0, 10_000);
        assertEquals(List.of("file:p.png"), textures(paint(d, 0, 0)), "시작 전: poster 만");
        assertFalse(host.textures.isEmpty(), "그래도 재생기는 살려 둔다");
        host.set(v, true, true, true, false, 100, 10_000);
        String self = "media:" + v.node().uid();
        assertEquals(List.of("file:p.png", self), textures(paint(d, 0, 0)), "시작했지만 첫 프레임 전: poster 위에 영상(첫 프레임을 올리게)");
        host.set(v, true, true, true, true, 200, 10_000);
        assertEquals(List.of(self), textures(paint(d, 0, 0)), "프레임이 생기면 영상만");
    }

    @Test void controlsErrorText() throws Exception {
        UiDocument d = doc("<audio id=\"s\" src=\"file:x.ogg\" controls=\"\"/>");
        UiElement s = d.query("#s");
        host.states.put(s.node().uid(), new UiDocument.MediaState(false, true, false, false, false, false, 0, 0, false, 1, "x"));
        assertTrue(hasText(paint(d, 0, 0), dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.media.controls.error")));
        assertEquals("1:05:09", BuiltinWidgets.MediaControls.time(3_909_000));
        assertEquals("0:07", BuiltinWidgets.MediaControls.time(7_999));
    }
}
