package dev.magyul.betteruiux.core.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.doc.UiClock;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

/**
 * 화면/클립 밖 요소를 그리기에서 빼는 최적화. 핵심 보증은 "보이는 결과가 같다"이다: 컬링을 켠 것과 끈 것의 그리기 명령에서
 * 실제로 화면에 닿는 것(변환·클립을 따라가며 계산)만 남기면 두 목록이 같아야 한다.
 */
class CullingTest {
    private static final int W = 200, H = 120;

    private static UiDocument doc(String xml) throws Exception {
        UiDocument d = UiDocument.parse(xml, new FixedMetrics());
        d.layout(W, H);
        return d;
    }

    private static List<DrawCommand> paint(UiDocument d, boolean culling) {
        d.setCullingEnabled(culling);
        DrawList l = new DrawList();
        d.paint(l, -1, -1);
        d.setCullingEnabled(true);
        return l.commands();
    }

    // ---- 화면에 닿는 명령만 골라내기 ----

    /** 2D 아핀 변환 [a c e; b d f]. */
    private record Affine(double a, double b, double c, double d, double e, double f) {
        static final Affine ID = new Affine(1, 0, 0, 1, 0, 0);

        Affine then(DrawCommand.PushTransform t) {          // this · T(t) · T(o) · R · S · T(-o)
            double r = Math.toRadians(t.rotateDeg()), cos = Math.cos(r) * t.scale(), sin = Math.sin(r) * t.scale();
            double le = t.tx() + t.originX() - cos * t.originX() + sin * t.originY();
            double lf = t.ty() + t.originY() - sin * t.originX() - cos * t.originY();
            return new Affine(a * cos + c * sin, b * cos + d * sin, -a * sin + c * cos, -b * sin + d * cos, a * le + c * lf + e, b * le + d * lf + f);
        }

        double[] bounds(double x, double y, double w, double h) {
            double x0 = Double.MAX_VALUE, y0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y1 = -Double.MAX_VALUE;
            for (double[] p : new double[][] {{x, y}, {x + w, y}, {x + w, y + h}, {x, y + h}}) {
                double px = a * p[0] + c * p[1] + e, py = b * p[0] + d * p[1] + f;
                x0 = Math.min(x0, px);
                y0 = Math.min(y0, py);
                x1 = Math.max(x1, px);
                y1 = Math.max(y1, py);
            }
            return new double[] {x0, y0, x1, y1};
        }
    }

    private static double[] intersect(double[] p, double[] q) {
        return new double[] {Math.max(p[0], q[0]), Math.max(p[1], q[1]), Math.min(p[2], q[2]), Math.min(p[3], q[3])};
    }

    private static boolean empty(double[] r) { return r[2] - r[0] < 0.01 || r[3] - r[1] < 0.01; }

    /** 명령 목록에서 화면(W x H)과 그때의 클립 안에 조금이라도 닿는 그리기만(상태 명령 제외) 변환·클립 정보와 함께 뽑는다. */
    private static List<String> visible(List<DrawCommand> commands) {
        List<String> out = new ArrayList<>();
        Deque<Affine> transforms = new ArrayDeque<>();
        Deque<double[]> clips = new ArrayDeque<>();
        Affine m = Affine.ID;
        double[] clip = {0, 0, W, H};
        for (DrawCommand c : commands) {
            double[] r;
            switch (c) {
                case DrawCommand.PushTransform t -> {
                    transforms.push(m);
                    m = m.then(t);
                    continue;
                }
                case DrawCommand.PopTransform t -> {
                    m = transforms.pop();
                    continue;
                }
                case DrawCommand.PushClip p -> {
                    clips.push(clip);
                    clip = intersect(clip, m.bounds(p.x(), p.y(), p.w(), p.h()));
                    continue;
                }
                case DrawCommand.PopClip p -> {
                    clip = clips.pop();
                    continue;
                }
                case DrawCommand.FillRect f -> r = m.bounds(f.x(), f.y(), f.w(), f.h());
                case DrawCommand.FillGradient f -> r = m.bounds(f.x(), f.y(), f.w(), f.h());
                case DrawCommand.DrawTexture t -> r = m.bounds(t.x(), t.y(), t.w(), t.h());
                case DrawCommand.DrawText t -> r = m.bounds(t.x(), t.y(), t.text().length() * 6 + 1, 10);
                case DrawCommand.DrawStyledText t -> r = m.bounds(t.x(), t.y(), t.text().length() * 6 + 3, 10);
                case DrawCommand.DrawItem i -> r = m.bounds(i.x(), i.y(), 16, 16);
                default -> {
                    continue;
                }
            }
            if (empty(intersect(clip, r))) continue;
            out.add(c + " @" + m + " clip " + java.util.Arrays.toString(clip));
        }
        assertTrue(transforms.isEmpty() && clips.isEmpty(), "push/pop 짝이 맞아야 한다");
        return out;
    }

    private static void assertSameVisible(UiDocument d) {
        List<String> on = visible(paint(d, true)), off = visible(paint(d, false));
        assertFalse(off.isEmpty(), "비교할 것이 있어야 한다");
        assertEquals(off, on, "컬링을 켜도 보이는 결과는 같아야 한다");
    }

    private static String rows(int n, String cls) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append("<panel class='").append(cls).append("'><label text='row ").append(i).append("'/></panel>");
        return sb.toString();
    }

    private static final String DECO = ".r { height: 20; margin: 2; padding: 3; background: linear-gradient(#FF0000, #0000FF); border-radius: 4;"
            + " border: 1 solid #FFFFFF; box-shadow: 0 2 4 #000000AA; }";

    // ---- scroll ----

    @Test
    void scrollPaintsOnlyRowsNearTheVisibleWindow() throws Exception {
        UiDocument d = doc("<screen><style>" + DECO + " scroll { width: 150; height: 100 }</style><scroll id='s'>" + rows(300, "r") + "</scroll></screen>");
        int all = paint(d, false).size();
        int allBoxes = d.lastPaintStats().painted;
        int some = paint(d, true).size();
        UiPainter.Stats st = d.lastPaintStats();
        assertTrue(allBoxes > 600, "끄면 전부 그린다: " + allBoxes);
        assertTrue(st.painted < 30, "켜면 보이는 행만: " + st.painted);
        assertTrue(st.culledSubtrees > 250, "행 가지를 통째로 건너뛴다: " + st.culledSubtrees);
        assertTrue(some * 10 < all, "명령 수가 크게 준다: " + some + " / " + all);
        assertSameVisible(d);
    }

    @Test
    void scrolledPositionStaysEquivalent() throws Exception {
        UiDocument d = doc("<screen><style>" + DECO + " scroll { width: 150; height: 100 }</style><scroll id='s'>" + rows(80, "r") + "</scroll></screen>");
        for (int i = 0; i < 7; i++) {
            d.mouseScrolled(20, 20, -3);
            assertSameVisible(d);
        }
        assertTrue(paint(d, true).stream().noneMatch(c -> c instanceof DrawCommand.DrawText t && t.text().equals("row 0")), "스크롤로 지나간 행은 그리지 않는다");
    }

    // ---- 둥근 클립 ----

    @Test
    void roundedClipDoesNotRepaintEveryChildPerStrip() throws Exception {
        UiDocument d = doc("<screen><style>#a { width: 160; height: 110; overflow: hidden; border-radius: 16; background: #202020 }"
                + " .k { height: 8; margin: 1; background: #FF0000 }</style><column id='a'>" + rows(10, "k") + "</column></screen>");
        long clips = paint(d, true).stream().filter(c -> c instanceof DrawCommand.PushClip).count();
        long redOn = paint(d, true).stream().filter(c -> c instanceof DrawCommand.FillRect r && r.argb() == 0xFFFF0000).count();
        long redOff = paint(d, false).stream().filter(c -> c instanceof DrawCommand.FillRect r && r.argb() == 0xFFFF0000).count();
        assertTrue(clips > 3, "띠가 여러 개: " + clips);
        assertEquals(10 * clips, redOff, "끄면 띠마다 자식 전부");
        assertTrue(redOn <= 10 + 2 * clips, "켜면 띠에 걸친 자식만(경계에 걸친 자식은 두 번): " + redOn);
        assertSameVisible(d);
    }

    // ---- 경계에 걸친 장식 ----

    @Test
    void shadowOrOutlineReachingIntoViewIsStillPainted() throws Exception {
        UiDocument d = doc("<screen><style>.o { position: absolute; width: 30; height: 30; background: #00FF00 }"
                + " #sh { left: -34; top: 10; box-shadow: 8 0 0 #FF0000 }"            // 상자는 화면 밖, 그림자만 4px 걸친다
                + " #ol { left: 203; top: 50; outline-width: 5; outline-color: #0000FF }"   // 아웃라인만 2px 걸친다
                + " #far { left: 400; top: 10; box-shadow: 8 0 4 #FF0000 }</style>"
                + "<panel id='sh' class='o'/><panel id='ol' class='o'/><panel id='far' class='o'/></screen>");
        List<DrawCommand> c = paint(d, true);
        assertTrue(c.stream().anyMatch(x -> x instanceof DrawCommand.FillRect r && r.argb() == 0xFFFF0000 && r.x() + r.w() > 0), "걸친 그림자");
        assertTrue(c.stream().anyMatch(x -> x instanceof DrawCommand.FillRect r && r.argb() == 0xFF0000FF), "걸친 아웃라인");
        assertTrue(c.stream().noneMatch(x -> x instanceof DrawCommand.FillRect r && r.x() >= 300), "멀리 있는 상자는 그리지 않는다");
        assertSameVisible(d);
    }

    @Test
    void textOverflowingANarrowBoxIsStillPainted() throws Exception {
        UiDocument d = doc("<screen><style>#t { position: absolute; left: -20; top: 10; width: 10 }</style>"
                + "<label id='t' text='a long line that sticks out'/></screen>");
        assertTrue(paint(d, true).stream().anyMatch(c -> c instanceof DrawCommand.DrawText), "상자는 화면 밖이어도 글자는 화면에 걸친다");
        assertSameVisible(d);
    }

    @Test
    void childOverflowingAnOffscreenParentIsStillPainted() throws Exception {
        UiDocument d = doc("<screen><style>#p { position: absolute; left: -50; top: 0; width: 40; height: 40; background: #111111 }"
                + " #k { position: absolute; left: 60; top: 5; width: 20; height: 20; background: #FF0000 }</style>"
                + "<panel id='p'><panel id='k'/></panel></screen>");
        List<DrawCommand> c = paint(d, true);
        assertTrue(c.stream().anyMatch(x -> x instanceof DrawCommand.FillRect r && r.argb() == 0xFFFF0000), "부모는 화면 밖, 자식은 화면 안");
        assertTrue(c.stream().noneMatch(x -> x instanceof DrawCommand.FillRect r && r.argb() == 0xFF111111), "부모 배경은 그리지 않는다");
        assertEquals(1, d.lastPaintStats().culledSelf);
        assertSameVisible(d);
    }

    // ---- 변환 ----

    @Test
    void transformedBoxesAreJudgedAfterTheTransform() throws Exception {
        UiDocument d = doc("<screen><style>.o { position: absolute; width: 30; height: 20; background: #00FF00 }"
                + " #in { left: -60; top: 10; translate-x: 70 }"                    // 변환 뒤에 화면 안
                + " #out { left: 20; top: 10; translate-x: 500 }"                   // 변환 뒤에 화면 밖
                + " #rot { left: 190; top: 100; rotate: 45; scale: 3 }"
                + " #k { position: absolute; left: 0; top: 0; width: 5; height: 5; background: #FF00FF }</style>"
                + "<panel id='in' class='o'><panel id='k'/></panel><panel id='out' class='o'/><panel id='rot' class='o'/></screen>");
        List<DrawCommand> c = paint(d, true);
        assertTrue(c.stream().anyMatch(x -> x instanceof DrawCommand.FillRect r && r.argb() == 0xFFFF00FF), "옮겨져 들어온 상자의 자식");
        assertSameVisible(d);
    }

    // ---- 상태 규칙 / 애니메이션 ----

    @Test
    void hoverRuleThatAddsAShadowIsNotCulledByLayoutBounds() throws Exception {
        UiDocument d = doc("<screen><style>#h { position: absolute; left: -31; top: 10; width: 30; height: 30; background: #00FF00 }"
                + " #h:hover { box-shadow: 10 0 0 #FF0000 }</style><panel id='h'/></screen>");
        d.forcePseudo(d.query("#h").node().sourceIndex(), true, false);
        List<DrawCommand> c = paint(d, true);
        assertTrue(c.stream().anyMatch(x -> x instanceof DrawCommand.FillRect r && r.argb() == 0xFFFF0000), "호버로 생긴 그림자가 화면에 걸친다");
        assertSameVisible(d);
    }

    @Test
    void imperativeAnimationOnCulledElementStillFinishes() throws Exception {
        long[] now = {0};
        UiDocument d = doc("<screen><style>#far { position: absolute; left: 500; top: 10; width: 30; height: 30; background: #00FF00 }</style>"
                + "<panel id='far'/></screen>");
        d.setClock((UiClock) () -> now[0]);
        paint(d, true);
        AtomicBoolean finished = new AtomicBoolean();
        d.query("#far").animate().to("opacity", 0.5).duration(100).onFinish(() -> finished.set(true)).play();
        now[0] = 50;
        paint(d, true);
        assertFalse(finished.get());
        now[0] = 150;
        paint(d, true);
        assertTrue(finished.get(), "화면 밖이라 그리지 않아도 끝 콜백은 불린다");
        paint(d, true);                                                             // 확정된 인라인 스타일은 다음 프레임의 재배치에 반영된다
        assertEquals("0.5", d.query("#far").style("opacity"), "끝 상태가 확정된다");
    }

    @Test
    void imperativeTranslateBringsAnOffscreenElementIn() throws Exception {
        long[] now = {0};
        UiDocument d = doc("<screen><style>#far { position: absolute; left: 300; top: 10; width: 30; height: 30; background: #00FF00 }</style>"
                + "<panel id='far'/></screen>");
        d.setClock((UiClock) () -> now[0]);
        assertTrue(paint(d, true).stream().noneMatch(c -> c instanceof DrawCommand.FillRect));
        d.query("#far").animate().to("translate-x", -250).duration(100).easing("linear").play();
        now[0] = 90;
        assertTrue(paint(d, true).stream().anyMatch(c -> c instanceof DrawCommand.FillRect r && r.argb() == 0xFF00FF00), "움직여 들어오는 중에는 그린다");
    }

    // ---- 그 밖 ----

    @Test
    void dialogBackdropIsNeverCulled() throws Exception {
        UiDocument d = doc("<screen><style>dialog { position: absolute; left: 400; top: 10; width: 30; height: 30 }</style><dialog id='d'/></screen>");
        assertTrue(paint(d, true).stream().anyMatch(c -> c instanceof DrawCommand.FillRect r && r.w() == W && r.h() == H), "화면 전체를 어둡게");
        assertSameVisible(d);
    }

    @Test
    void fullyVisibleDocumentIsUntouched() throws Exception {
        UiDocument d = doc("<screen><style>" + DECO + "</style><column>" + rows(4, "r") + "</column></screen>");
        assertEquals(paint(d, false), paint(d, true), "전부 보이면 명령이 완전히 같다");
        assertEquals(0, d.lastPaintStats().culledSubtrees);
    }
}
