package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.layout.Affine;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.layout.LayoutBox;
import dev.magyul.betteruiux.core.layout.StyleMap;
import java.util.List;
import org.junit.jupiter.api.Test;

/** CSS3 2차 계획 8B: transform 완성(함수 목록, transform-origin, 개별 속성)과 변환을 반영한 히트 테스트. */
class Phase8BTransformTest {
    private long now;

    private UiDocument doc(String xml) throws Exception {
        UiDocument d = UiDocument.parse(xml, new FixedMetrics());
        d.setClock(() -> now);
        d.layout(300, 200);
        assertEquals(List.of(), d.warnings());
        return d;
    }

    private static List<DrawCommand> paint(UiDocument d) {
        DrawList l = new DrawList();
        d.paint(l, -1, -1);
        return l.commands();
    }

    private static DrawCommand.PushMatrix matrix(List<DrawCommand> c) {
        return (DrawCommand.PushMatrix) c.stream().filter(x -> x instanceof DrawCommand.PushMatrix).findFirst().orElseThrow();
    }

    private static void near(double expected, double actual, String what) { assertEquals(expected, actual, 1e-4, what); }

    // ---- 행렬 ----

    @Test
    void functionListComposesLeftToRight() {
        Affine m = Affine.functions("translate(10px, 20px) scale(2)", 100, 50);
        near(30, m.x(10, 10), "먼저 2배, 그다음 이동");
        near(40, m.y(10, 10), "y");
        Affine r = Affine.functions("rotate(90deg)", 0, 0);
        near(-5, r.x(0, 5), "시계 방향 90도: (0,5) → (-5,0)");
        near(0, r.y(0, 5), "y");
        Affine sk = Affine.functions("skewX(45deg)", 0, 0);
        near(15, sk.x(5, 10), "x 가 y 만큼 밀린다");
        near(10, sk.y(5, 10), "y 는 그대로");
        Affine pct = Affine.functions("translate(50%, -100%)", 80, 30);
        near(40, pct.x(0, 0), "퍼센트는 상자 크기 기준");
        near(-30, pct.y(0, 0), "y");
        Affine raw = Affine.functions("matrix(1, 2, 3, 4, 5, 6)", 0, 0);
        assertEquals(new Affine(1, 2, 3, 4, 5, 6), raw);
        near(180, Affine.functions("rotate(0.5turn)", 0, 0).mul(Affine.rotate(-180)).a() * 180, "turn 단위");
        assertNull(Affine.functions("none", 10, 10));
        assertNull(Affine.functions("rotateX(45deg)", 10, 10), "3D 함수는 지원하지 않는다(변환 없음)");
    }

    @Test
    void inverseUndoesTheTransform() {
        Affine m = Affine.functions("translate(13px, -4px) rotate(33deg) skew(10deg, 5deg) scale(2, 0.5)", 0, 0);
        Affine inv = m.inverse();
        near(7, inv.x(m.x(7, -3), m.y(7, -3)), "x");
        near(-3, inv.y(m.x(7, -3), m.y(7, -3)), "y");
        assertNull(Affine.scale(0, 1).inverse(), "넓이가 0 이면 역변환이 없다");
    }

    @Test
    void transformOriginAndIndividualProperties() {
        StyleMap s = new StyleMap();
        s.put("transform", "scale(2)");
        Affine center = Affine.ofBox(s, 100, 100, 40, 20);
        near(80, center.x(100, 100), "가운데 기준 2배: 왼쪽 위가 바깥으로");
        near(90, center.y(100, 100), "y");
        s.put("transform-origin", "left top");
        Affine corner = Affine.ofBox(s, 100, 100, 40, 20);
        near(100, corner.x(100, 100), "왼쪽 위 기준이면 그 점은 그대로");
        near(140, corner.y(100, 120), "아래쪽은 두 배");
        s.put("transform-origin", "100% 10px");
        Affine pct = Affine.ofBox(s, 100, 100, 40, 20);
        near(140, pct.x(140, 110), "기준점은 움직이지 않는다");
        near(110, pct.y(140, 110), "y");

        StyleMap t = new StyleMap();
        t.put("translate", "10px 50%");
        t.put("scale", "2 3");
        t.put("rotate", "90deg");
        Affine m = Affine.ofBox(t, 0, 0, 20, 20);          // 가운데 (10,10) 기준: 확대 → 회전 → 이동
        near(10 + 10 - 3 * 10, m.x(20, 20), "(10,10) → (20,30) → 회전 (-30,20) → +이동 → +기준");
        near(10 + 10 + 2 * 10, m.y(20, 20), "y");
        assertNull(Affine.ofBox(new StyleMap(), 0, 0, 10, 10));
    }

    // ---- 그리기 ----

    @Test
    void generalAndLegacyTransformsBothUsePushMatrix() throws Exception {
        UiDocument d = doc("<screen><style>#a { width: 40; height: 20; background: #FF0000; transform: skewX(45deg) } #b { width: 40; height: 20; background: #00FF00; scale: 2 }"
                + "</style><column><panel id='a'/><panel id='b'/></column></screen>");
        List<DrawCommand> c = paint(d);
        DrawCommand.PushMatrix m = matrix(c);
        near(1, m.c(), "tan 45");
        near(-10, m.e(), "가운데(y=10) 기준이라 위쪽은 왼쪽으로");
        assertEquals(0, c.stream().filter(x -> x instanceof DrawCommand.PushTransform).count(), "예전 속성만 쓴 상자도 같은 행렬로");
        assertEquals(2, c.stream().filter(x -> x instanceof DrawCommand.PushMatrix).count());
        assertEquals(2, c.stream().filter(x -> x instanceof DrawCommand.PopTransform).count(), "짝이 맞는다");
    }

    /** 8.4-5: 예전 개별 속성의 %·em·turn·rad 도 그릴 때 클릭 판정(paintMatrix)과 같은 행렬로 건다. 예전에는 변환 없음으로 그렸다. */
    @Test
    void legacyPropertiesWithUnitsPaintTheSameMatrixAsHitTesting() throws Exception {
        String[][] cases = {
                {"scale: 150%", "1.5", "0"},
                {"rotate: 0.25turn", "0", "1"},
                {"rotate: 1rad", String.valueOf(Math.cos(1)), String.valueOf(Math.sin(1))},
                {"translate-x: 50%", "1", "0"},
                {"translate-x: 1em", "1", "0"},
        };
        for (String[] k : cases) {
            UiDocument d = doc("<screen><style>#a { position: absolute; left: 20; top: 20; width: 40; height: 20; background: #FF0000; " + k[0] + " }"
                    + "</style><panel id='a'/></screen>");
            List<DrawCommand> c = paint(d);
            DrawCommand.PushMatrix m = c.stream().filter(x -> x instanceof DrawCommand.PushMatrix).map(x -> (DrawCommand.PushMatrix) x)
                    .findFirst().orElseThrow(() -> new AssertionError(k[0] + ": 변환 없이 그렸다"));
            Affine hit = d.findById("a").paintMatrix;
            assertNotNull(hit, k[0]);
            near(Double.parseDouble(k[1]), m.a(), k[0] + " a");
            near(Double.parseDouble(k[2]), m.b(), k[0] + " b");
            near(hit.a(), m.a(), k[0] + " a = 판정");
            near(hit.b(), m.b(), k[0] + " b = 판정");
            near(hit.c(), m.c(), k[0] + " c = 판정");
            near(hit.d(), m.d(), k[0] + " d = 판정");
            assertEquals(hit.e(), m.e(), 1e-3, k[0] + " e = 판정");
            assertEquals(hit.f(), m.f(), 1e-3, k[0] + " f = 판정");
        }
        UiDocument pct = doc("<screen><style>#a { position: absolute; left: 20; top: 20; width: 40; height: 20; background: #FF0000; translate-x: 50% }"
                + "</style><panel id='a'/></screen>");
        near(20, matrix(paint(pct)).e(), "50% 는 상자 너비(40)의 절반");
        UiDocument em = doc("<screen><style>#a { position: absolute; left: 20; top: 20; width: 40; height: 20; background: #FF0000; translate-x: 1em }"
                + "</style><panel id='a'/></screen>");
        near(8, matrix(paint(em)).e(), "1em = 8px");
    }

    @Test
    void transformShorthandReplacesNothingButComposesWithIndividualProperties() throws Exception {
        UiDocument d = doc("<screen><style>#a { width: 40; height: 20; background: #FF0000; translate: 100px 0; transform: scale(2); transform-origin: 0 0 }</style><panel id='a'/></screen>");
        DrawCommand.PushMatrix m = matrix(paint(d));
        near(2, m.a(), "scale");
        near(100, m.e(), "translate 는 scale 바깥에서 적용된다");
    }

    // ---- 히트 테스트 ----

    @Test
    void hitTestFollowsWhatIsDrawn() throws Exception {
        UiDocument d = doc("<screen><style>#a { position: absolute; left: 10; top: 10; width: 40; height: 20; background: #FF0000; transform: translate(100px, 50px) }"
                + "</style><panel id='a'/></screen>");
        assertEquals("a", d.hitTest(20, 20).id(), "그리기 전에는 배치 위치");
        paint(d);
        assertFalse("a".equals(d.hitTest(20, 20).id()), "옮겨진 뒤 원래 자리는 비었다");
        assertEquals("a", d.hitTest(120, 65).id(), "보이는 자리에서 맞는다");
    }

    @Test
    void hitTestThroughRotationScaleAndNesting() throws Exception {
        UiDocument d = doc("<screen><style>#o { position: absolute; left: 100; top: 50; width: 40; height: 40; transform: rotate(90deg) scale(2); background: #202020 }"
                + " #k { position: absolute; left: 0; top: 0; width: 10; height: 10; background: #FF0000 }</style><panel id='o'><panel id='k'/></panel></screen>");
        paint(d);
        // 가운데 (120,70) 기준 2배 → 상자는 (80..160, 30..110). 자식(왼쪽 위 10x10)은 2배 뒤 (80..100, 30..50), 90도 돌리면 오른쪽 위 (140..160, 30..50).
        assertEquals("k", d.hitTest(150, 40).id());
        assertEquals("o", d.hitTest(90, 40).id(), "회전 전 자리에는 자식이 없다");
        assertEquals("o", d.hitTest(159, 109).id(), "확대된 영역 안");
        assertTrue(d.hitTest(165, 40) == null || !"o".equals(d.hitTest(165, 40).id()), "확대된 영역 밖");
    }

    @Test
    void hoverAndClickUseTheTransformedPosition() throws Exception {
        UiDocument d = doc("<screen><style>button { position: absolute; left: 0; top: 0; width: 40; height: 20; background: #000000; translate: 200px 100px }"
                + " button:hover { background: #FF0000 }</style><button id='b' text='go' onClick='hit'/></screen>");
        boolean[] clicked = {false};
        d.setActionHandler((action, source) -> clicked[0] = true);
        paint(d);
        DrawList l = new DrawList();
        d.paint(l, 210, 105);
        assertTrue(l.commands().stream().anyMatch(c -> c instanceof DrawCommand.FillRect r && r.argb() == 0xFFFF0000), "옮겨진 자리에서 :hover");
        d.mousePressed(210, 105, 0);
        d.mouseReleased(210, 105, 0);
        assertTrue(clicked[0], "옮겨진 자리에서 클릭");
        clicked[0] = false;
        d.mousePressed(5, 5, 0);
        d.mouseReleased(5, 5, 0);
        assertFalse(clicked[0], "원래 자리는 더 이상 버튼이 아니다");
    }

    @Test
    void widgetsInsideATransformedBoxGetLocalCoordinates() throws Exception {
        UiDocument d = doc("<screen><style>#w { position: absolute; left: 0; top: 0; width: 100; height: 40; transform: translate(100px, 100px) scale(2); transform-origin: 0 0 }"
                + "</style><panel id='w'><slider id='s' width='100' height='10' min='0' max='100' value='0'/></panel></screen>");
        paint(d);
        // 슬라이더는 화면에서 (100..300, 100..120). 가운데쯤(x=200)을 누르면 값이 50 근처.
        assertTrue(d.mousePressed(200, 110, 0));
        d.mouseReleased(200, 110, 0);
        double v = Double.parseDouble(d.query("#s").attr("value"));
        assertTrue(v > 45 && v < 55, "변환을 거꾸로 적용한 좌표로 값이 정해진다: " + v);
    }

    // ---- 전환 / 애니메이션 ----

    @Test
    void transformTransitionsFunctionByFunction() throws Exception {
        UiDocument d = doc("<screen><style>#a { width: 40; height: 20; background: #000000; transform: translate(0px, 0px) rotate(0deg); transform-origin: 0 0;"
                + " transition: transform 100ms linear } #a:hover { transform: translate(100px, 0px) rotate(90deg) }</style><panel id='a'/></screen>");
        now = 0;
        paint(d);
        DrawList l = new DrawList();
        d.paint(l, 5, 5);
        now = 50;
        d.paint(l = new DrawList(), 5, 5);
        DrawCommand.PushMatrix m = matrix(l.commands());
        near(50, m.e(), "절반만 이동");
        near(Math.cos(Math.toRadians(45)), m.a(), "45도");
    }

    @Test
    void keyframesAnimateTransformFromNone() throws Exception {
        UiDocument d = doc("<screen><style>@keyframes pop { to { transform: scale(3) } } #a { width: 40; height: 20; background: #000000; transform-origin: 0 0;"
                + " animation: pop 100ms linear forwards }</style><panel id='a'/></screen>");
        now = 0;
        paint(d);
        now = 50;
        near(2, matrix(paint(d)).a(), "none → scale(3) 의 절반은 scale(2)");
        now = 500;
        near(3, matrix(paint(d)).a(), "끝 값 유지");
    }

    @Test
    void transformedBoxesAreStillCulledCorrectly() throws Exception {
        UiDocument d = doc("<screen><style>.o { position: absolute; left: 0; top: 0; width: 20; height: 20; background: #FF0000 } #out { transform: translate(1000px, 0) }"
                + " #in { left: -500; transform: translate(520px, 30px) skewX(20deg) }</style><panel id='out' class='o'/><panel id='in' class='o'/></screen>");
        List<DrawCommand> c = paint(d);
        assertEquals(1, c.stream().filter(x -> x instanceof DrawCommand.FillRect r && r.argb() == 0xFFFF0000).count(), "화면에 들어온 것만 그린다");
        assertNotNull(d.findById("in").paintMatrix);
    }
}
