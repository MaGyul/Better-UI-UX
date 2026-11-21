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

        Affine then(DrawCommand.PushMatrix t) {            // this · M
            return new Affine(a * t.a() + c * t.b(), b * t.a() + d * t.b(), a * t.c() + c * t.d(), b * t.c() + d * t.d(),
                    a * t.e() + c * t.f() + e, b * t.e() + d * t.f() + f);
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
                case DrawCommand.PushMatrix t -> {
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

    // ---- 가림(occlusion) ----

    /** 명령을 W x H 픽셀 버퍼에 실제로 칠해 본다(회전 없는 문서용). 글자는 내용에 따른 색의 사각형으로 대신한다. */
    private static int[] raster(List<DrawCommand> commands) {
        int[] px = new int[W * H];
        Deque<Affine> transforms = new ArrayDeque<>();
        Deque<double[]> clips = new ArrayDeque<>();
        Affine m = Affine.ID;
        double[] clip = {0, 0, W, H};
        for (DrawCommand c : commands) {
            double[] r;
            int top, bottom;
            switch (c) {
                case DrawCommand.PushTransform t -> {
                    transforms.push(m);
                    m = m.then(t);
                    continue;
                }
                case DrawCommand.PushMatrix t -> {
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
                case DrawCommand.FillRect f -> {
                    r = m.bounds(f.x(), f.y(), f.w(), f.h());
                    top = bottom = f.argb();
                }
                case DrawCommand.FillGradient f -> {
                    r = m.bounds(f.x(), f.y(), f.w(), f.h());
                    top = f.topArgb();
                    bottom = f.bottomArgb();
                }
                case DrawCommand.DrawText t -> {
                    r = m.bounds(t.x(), t.y(), t.text().length() * 6, 9);
                    top = bottom = (t.argb() & 0xFF000000) | (t.text().hashCode() & 0xFFFFFF);
                }
                default -> {
                    continue;
                }
            }
            double[] v = intersect(clip, r);
            int x0 = (int) Math.round(v[0]), y0 = (int) Math.round(v[1]), x1 = (int) Math.round(v[2]), y1 = (int) Math.round(v[3]);
            int ry0 = (int) Math.round(r[1]), rh = Math.max(1, (int) Math.round(r[3]) - ry0);
            for (int y = y0; y < y1; y++) {
                int src = top == bottom ? top : BoxPainter.lerp(top, bottom, (y - ry0 + 0.5f) / rh);
                int sa = src >>> 24;
                if (sa == 0) continue;
                for (int x = x0; x < x1; x++) {
                    int dst = px[y * W + x], out = 0xFF000000;
                    for (int sh = 0; sh <= 16; sh += 8) {
                        int sc = src >> sh & 0xFF, dc = dst >> sh & 0xFF;
                        out |= ((sc * sa + dc * (255 - sa) + 127) / 255) << sh;
                    }
                    px[y * W + x] = out;
                }
            }
        }
        return px;
    }

    private static void assertSamePixels(UiDocument d) {
        int[] on = raster(paint(d, true)), off = raster(paint(d, false));
        for (int i = 0; i < on.length; i++) {
            if (on[i] != off[i]) {
                throw new AssertionError("픽셀 (" + i % W + ", " + i / W + ") 이 다르다: 켬 " + Integer.toHexString(on[i]) + " / 끔 " + Integer.toHexString(off[i]));
            }
        }
    }

    private static String cells(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append("<panel class='c'><label text='c").append(i).append("'/></panel>");
        return sb.toString();
    }

    private static final String GRID = "#g { width: 200; height: 120; flex-wrap: wrap; background: #303030 }"
            + " .c { width: 21; height: 16; margin: 2; background: linear-gradient(#FF0000, #0000FF); border: 1 solid #FFFFFF; box-shadow: 0 1 2 #000000AA }"
            + " #cover { position: absolute; left: 0; top: 0; width: 200; height: 120; ";

    private static UiDocument covered(String coverStyle, String extraCss) throws Exception {
        return doc("<screen><style>" + GRID + coverStyle + " } " + extraCss + "</style><row id='g'>" + cells(40) + "</row>"
                + "<panel id='cover'><label text='on top'/></panel></screen>");
    }

    private static long cellTexts(List<DrawCommand> c) {
        return c.stream().filter(x -> x instanceof DrawCommand.DrawText t && t.text().startsWith("c")).count();
    }

    @Test
    void opaqueCoverHidesEverythingBeneathIt() throws Exception {
        UiDocument d = covered("background: #102030", "");
        int all = paint(d, false).size();
        List<DrawCommand> on = paint(d, true);
        UiPainter.Stats st = d.lastPaintStats();
        assertEquals(0, cellTexts(on), "가려진 칸은 그리지 않는다");
        assertTrue(st.occluders >= 1 && st.occludedSubtrees >= 1, "가리개 " + st.occluders + ", 건너뛴 가지 " + st.occludedSubtrees);
        assertTrue(on.size() * 10 < all, "명령 수: " + on.size() + " / " + all);
        assertTrue(on.stream().anyMatch(x -> x instanceof DrawCommand.DrawText t && t.text().equals("on top")), "덮개의 내용은 그린다");
        assertSamePixels(d);
    }

    @Test
    void translucentOrFadedCoverHidesNothing() throws Exception {
        for (String style : new String[] {"background: #10203080", "background: #102030; opacity: 0.9", "background: linear-gradient(#102030, #00000080)"}) {
            UiDocument d = covered(style, "");
            assertEquals(40, cellTexts(paint(d, true)), style);
            assertEquals(0, d.lastPaintStats().occludedSubtrees, style);
            assertSamePixels(d);
        }
    }

    @Test
    void opaqueGradientCoverHidesToo() throws Exception {
        for (String bg : new String[] {"linear-gradient(#102030, #405060)", "linear-gradient(to right, #102030, #405060, #FF0000)", "linear-gradient(45deg, #102030, #405060)",
            "radial-gradient(#102030, #405060)", "conic-gradient(#102030, #405060)"}) {
            UiDocument d = covered("background: " + bg, "");
            assertEquals(0, cellTexts(paint(d, true)), bg);
            assertSamePixels(d);                          // 근사로 그리는 경로도 상자 전체를 불투명하게 덮어야 같아진다
        }
    }

    @Test
    void fadedAncestorOrTransformedCoverHidesNothing() throws Exception {
        for (String css : new String[] {"screen { opacity: 0.5 }", "#cover { translate-x: 30 }", "#cover { scale: 0.5 }"}) {
            UiDocument d = covered("background: #102030", css);
            assertEquals(40, cellTexts(paint(d, true)), css);
            assertSamePixels(d);
        }
    }

    @Test
    void partialCoverHidesOnlyWhatItFullyCovers() throws Exception {
        UiDocument d = covered("background: #102030", "#cover { width: 100 }");
        long shown = cellTexts(paint(d, true));
        assertTrue(shown > 0 && shown < 40, "일부만: " + shown);
        assertSamePixels(d);
    }

    @Test
    void roundedCoverLeavesItsCornerRowsAlone() throws Exception {
        UiDocument d = covered("background: #102030; border-radius: 30", "");
        long shown = cellTexts(paint(d, true));
        assertTrue(shown > 0 && shown < 40, "모서리 줄에 걸친 칸은 그린다: " + shown);
        assertSamePixels(d);
    }

    @Test
    void paintOrderDecidesWhoCovers() throws Exception {
        // 문서에서는 덮개가 먼저지만 z-index 가 높아 나중에 그려진다 → 가린다
        UiDocument above = doc("<screen><style>" + GRID + "background: #102030; z-index: 5 }</style>"
                + "<panel id='cover'/><row id='g'>" + cells(40) + "</row></screen>");
        assertEquals(0, cellTexts(paint(above, true)));
        assertSamePixels(above);
        // 문서에서는 덮개가 나중이지만 z-index 가 낮아 먼저 그려진다 → 가리지 않는다
        UiDocument below = covered("background: #102030; z-index: -1", "#g { z-index: 0 }");
        assertEquals(40, cellTexts(paint(below, true)));
        assertSamePixels(below);
    }

    @Test
    void backgroundCoveredByOwnChildIsSkippedButChildrenArePainted() throws Exception {
        UiDocument d = doc("<screen><style>#p { width: 200; height: 120; background: #FF0000 }"
                + " #page { position: absolute; left: 0; top: 0; width: 200; height: 120; background: #00FF00 }</style>"
                + "<panel id='p'><panel id='page'><label text='page'/></panel></panel></screen>");
        List<DrawCommand> c = paint(d, true);
        assertTrue(c.stream().noneMatch(x -> x instanceof DrawCommand.FillRect r && r.argb() == 0xFFFF0000), "가려진 부모 배경");
        assertTrue(c.stream().anyMatch(x -> x instanceof DrawCommand.DrawText t && t.text().equals("page")));
        assertTrue(d.lastPaintStats().occludedSelf >= 1);
        assertSamePixels(d);
    }

    @Test
    void coverFadingInOnlyHidesOnceFullyOpaque() throws Exception {
        long[] now = {0};
        UiDocument d = covered("background: #102030", "");
        d.setClock((UiClock) () -> now[0]);
        int[] finished = {0};
        d.query("#cover").animate().from("opacity", 0).to("opacity", 1).duration(100).easing("linear").onFinish(() -> finished[0]++).play();
        now[0] = 50;
        assertEquals(40, cellTexts(paint(d, true)), "반쯤 투명한 동안은 아래가 보인다");
        now[0] = 150;
        paint(d, true);
        paint(d, true);
        assertEquals(0, cellTexts(paint(d, true)), "다 나타난 뒤에는 가린다");
        assertEquals(1, finished[0], "끝 콜백은 한 번만");
    }

    @Test
    void scrolledListUnderAnOpaqueHeaderStaysEquivalent() throws Exception {
        UiDocument d = doc("<screen><style>" + DECO + " scroll { width: 200; height: 120 }"
                + " #head { position: absolute; left: 0; top: 0; width: 200; height: 50; background: #000000 }</style>"
                + "<scroll id='s'>" + rows(40, "r") + "</scroll><panel id='head'/></screen>");
        for (int i = 0; i < 5; i++) {
            d.mouseScrolled(20, 80, -2);
            assertSamePixels(d);
        }
        paint(d, true);
        assertTrue(d.lastPaintStats().occludedSubtrees > 0, "머리글 아래로 들어간 행");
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
