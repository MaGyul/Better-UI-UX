package dev.magyul.betteruiux.core.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.api.UiGfx;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.style.Stylesheet;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** CSS3 2차 계획 8E: filter(색 필터, opacity, drop-shadow). blur / backdrop-filter 는 지원하지 않는다. */
class Phase8EFilterTest {
    private long now;

    private UiDocument doc(String css, String body) throws Exception {
        UiDocument d = UiDocument.parse("<screen><style>" + css + "</style>" + body + "</screen>", new FixedMetrics());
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

    private static int fill(List<DrawCommand> c, int w, int h) {
        return c.stream().filter(x -> x instanceof DrawCommand.FillRect r && r.w() == w && r.h() == h).map(x -> ((DrawCommand.FillRect) x).argb()).findFirst().orElseThrow();
    }

    private static void near(int expected, int actual, String what) {
        for (int shift = 0; shift <= 24; shift += 8) {
            assertTrue(Math.abs((expected >> shift & 255) - (actual >> shift & 255)) <= 1, what + ": expected #" + Integer.toHexString(expected) + " but was #" + Integer.toHexString(actual));
        }
    }

    @Test
    void colorFunctions() {
        near(0xFF800000, Filter.apply(Filter.parse("brightness(0.5)").matrix(), 1, 0xFFFF0000), "brightness");
        near(0xFFFFFFFF, Filter.apply(Filter.parse("brightness(200%)").matrix(), 1, 0xFFC0C0C0), "넘치면 자른다");
        near(0xFF00FFFF, Filter.apply(Filter.parse("invert(1)").matrix(), 1, 0xFFFF0000), "invert");
        near(0xFF808080, Filter.apply(Filter.parse("invert(0.5)").matrix(), 1, 0xFFFF0000), "invert 50% 는 회색");
        near(0xFF363636, Filter.apply(Filter.parse("grayscale(1)").matrix(), 1, 0xFFFF0000), "빨강의 밝기 0.2126");
        near(0xFF363636, Filter.apply(Filter.parse("saturate(0)").matrix(), 1, 0xFFFF0000), "saturate(0) = 회색조");
        near(0xFF808080, Filter.apply(Filter.parse("contrast(0)").matrix(), 1, 0xFF123456), "contrast(0) 은 중간 회색");
        near(0xFF645945, Filter.apply(Filter.parse("sepia(1)").matrix(), 1, 0xFFFF0000), "sepia");
        near(0xFFFF0000, Filter.apply(Filter.parse("hue-rotate(360deg)").matrix(), 1, 0xFFFF0000), "한 바퀴");
        int rotated = Filter.apply(Filter.parse("hue-rotate(120deg)").matrix(), 1, 0xFFFF0000);
        assertTrue((rotated >> 8 & 255) > (rotated >> 16 & 255), "빨강을 120도 돌리면 초록 쪽: #" + Integer.toHexString(rotated));
        near(0x80FF0000, Filter.apply(null, Filter.parse("opacity(50%)").alpha(), 0xFFFF0000), "opacity");
        assertTrue(Filter.parse("none").none());
        assertTrue(Filter.parse("blur(4px)").none(), "blur 는 무시");
        assertTrue(Filter.parse("brightness(1) grayscale(0)").none(), "아무것도 바꾸지 않는 필터");
    }

    @Test
    void functionsApplyLeftToRight() {
        // 회색조로 만든 뒤 뒤집기 ≠ 뒤집은 뒤 회색조: 순서를 지킨다
        int a = Filter.apply(Filter.parse("grayscale(1) invert(1)").matrix(), 1, 0xFFFF0000);
        near(0xFFC9C9C9, a, "0.2126 회색을 뒤집으면 0.7874");
        int b = Filter.apply(Filter.parse("invert(1) grayscale(1)").matrix(), 1, 0xFFFF0000);
        near(0xFFC9C9C9, b, "청록(0,1,1)의 밝기도 0.7874 — 같은 값");
        int c = Filter.apply(Filter.parse("brightness(0.5) contrast(2)").matrix(), 1, 0xFFFFFFFF);
        near(0xFF808080, c, "0.5 로 줄인 뒤 대비 2배: (0.5-0.5)*2+0.5");
        int e = Filter.apply(Filter.parse("contrast(2) brightness(0.5)").matrix(), 1, 0xFFFFFFFF);
        near(0xFFC0C0C0, e, "대비 2배(1.5) 뒤 절반: 0.75");
    }

    @Test
    void filterRecolorsTheWholeSubtree() throws Exception {
        UiDocument d = doc("#a { width: 60; height: 40; background: #FF0000; filter: grayscale(1); border: 2 solid #00FF00 } #k { width: 10; height: 10; background: #0000FF }"
                + " label { color: #FFFF00 }", "<panel id='a'><panel id='k'/><label text='hi'/></panel>");
        List<DrawCommand> c = paint(d);
        near(0xFF363636, fill(c, 60, 40), "배경");
        near(0xFF121212, fill(c, 10, 10), "자식(파랑의 밝기 0.0722)");
        assertTrue(c.stream().noneMatch(x -> x instanceof DrawCommand.FillRect r && r.argb() == 0xFF00FF00), "테두리도 바뀐다");
        DrawCommand.DrawText t = (DrawCommand.DrawText) c.stream().filter(x -> x instanceof DrawCommand.DrawText).findFirst().orElseThrow();
        near(0xFFEDEDED, t.argb(), "글자(노랑의 밝기 0.9278)");
    }

    @Test
    void nestedFiltersCompose() throws Exception {
        UiDocument d = doc("#a { width: 60; height: 40; filter: invert(1) } #k { width: 10; height: 10; background: #FF0000; filter: brightness(0.5) }",
                "<panel id='a'><panel id='k'/></panel>");
        near(0xFF7FFFFF, fill(paint(d), 10, 10), "안쪽(절반 밝기: 0.5,0,0) → 바깥쪽(뒤집기: 0.5,1,1)");
    }

    @Test
    void opacityFunctionFadesAndGradientsFollow() throws Exception {
        UiDocument d = doc("#a { width: 60; height: 40; background: linear-gradient(#FF0000, #0000FF); filter: opacity(0.5) invert(1) }", "<panel id='a'/>");
        DrawCommand.FillGradient g = (DrawCommand.FillGradient) paint(d).stream().filter(x -> x instanceof DrawCommand.FillGradient).findFirst().orElseThrow();
        near(0x8000FFFF, g.topArgb(), "위");
        near(0x80FFFF00, g.bottomArgb(), "아래");
    }

    /** 텍스처 필터 호출을 받아 적는 그리기 대상. */
    private static final class Recorder implements UiGfx {
        final List<float[]> matrices = new ArrayList<>();
        final List<Integer> tints = new ArrayList<>();
        final DrawList rest = new DrawList();

        @Override public void drawTextureFiltered(String texture, int x, int y, int w, int h, float u, float v, int rw, int rh, int tw, int th, int argb, float[] m) {
            matrices.add(m);
            tints.add(argb);
        }

        @Override public void fillRect(int x, int y, int w, int h, int argb) { rest.fillRect(x, y, w, h, argb); }

        @Override public void fillGradient(int x, int y, int w, int h, int a, int b) { rest.fillGradient(x, y, w, h, a, b); }

        @Override public void drawTexture(String t, int x, int y, int w, int h, float u, float v, int rw, int rh, int tw, int th, int argb) {
            rest.drawTexture(t, x, y, w, h, u, v, rw, rh, tw, th, argb);
        }

        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { rest.drawText(text, x, y, argb, shadow); }

        @Override public void pushClip(int x, int y, int w, int h) { }

        @Override public void popClip() { }

        @Override public void pushTransform(float tx, float ty, float scale, float rotateDeg, float originX, float originY) { }

        @Override public void popTransform() { }

        @Override public void blurBackground() { }

        @Override public void drawItem(String itemId, int x, int y, int count) { }

        @Override public void requestCursor(dev.magyul.betteruiux.api.Cursor cursor) { }
    }

    @Test
    void imagesGetTheColorMatrixPerPixelAndRoundedOnesAreCutIntoFilteredPieces() throws Exception {
        UiDocument d = doc("#i { width: 40; height: 40; filter: grayscale(1) opacity(0.5) }", "<image id='i' src='minecraft:textures/x.png'/>");
        Recorder r = new Recorder();
        d.paint(r, -1, -1);
        assertEquals(1, r.matrices.size(), "텍스처는 필터 전용 호출로");
        assertEquals(0.2126f, r.matrices.get(0)[0], 1e-4);
        assertEquals(0x80FFFFFF, r.tints.get(0), "불투명도는 틴트로");
        assertTrue(r.rest.commands().stream().noneMatch(x -> x instanceof DrawCommand.DrawTexture));

        UiDocument round = doc("#i { width: 40; height: 40; border-radius: 10; filter: invert(1) }", "<image id='i' src='minecraft:textures/x.png'/>");
        Recorder r2 = new Recorder();
        round.paint(r2, -1, -1);
        assertTrue(r2.matrices.size() > 1, "둥근 이미지는 조각마다 필터를 입혀 그린다: " + r2.matrices.size());
    }

    @Test
    void backendsWithoutFilterSupportFallBackToATintForPureDarkening() throws Exception {
        UiDocument dark = doc("#i { width: 40; height: 40; filter: brightness(0.5) }", "<image id='i' src='minecraft:textures/x.png'/>");
        DrawCommand.DrawTexture t = (DrawCommand.DrawTexture) paint(dark).stream().filter(x -> x instanceof DrawCommand.DrawTexture).findFirst().orElseThrow();
        assertEquals(0xFF808080, t.argb(), "밝기만 줄이는 필터는 틴트로 흉내 낸다");
        UiDocument gray = doc("#i { width: 40; height: 40; filter: grayscale(1) }", "<image id='i' src='minecraft:textures/x.png'/>");
        DrawCommand.DrawTexture g = (DrawCommand.DrawTexture) paint(gray).stream().filter(x -> x instanceof DrawCommand.DrawTexture).findFirst().orElseThrow();
        assertEquals(0xFFFFFFFF, g.argb(), "그 밖의 필터는 지원하지 않는 구현에서 그대로 그린다");
    }

    @Test
    void dropShadowDrawsABoxShadowBehindElementsWithABackground() throws Exception {
        UiDocument d = doc("#a { position: absolute; left: 20; top: 20; width: 40; height: 20; background: #FFFFFF; filter: drop-shadow(4px 6px 0 #FF0000) }"
                + " #t { position: absolute; left: 100; top: 20; filter: drop-shadow(4px 6px 0 #00FF00) }", "<panel id='a'/><label id='t' text='text'/>");
        List<DrawCommand> c = paint(d);
        assertTrue(c.contains(new DrawCommand.FillRect(24, 26, 40, 20, 0xFFFF0000)), "상자 모양 그림자");
        assertTrue(c.stream().noneMatch(x -> x instanceof DrawCommand.FillRect r && r.argb() == 0xFF00FF00), "배경 없는 글자에는 상자 그림자를 그리지 않는다");
        int shadowAt = c.indexOf(new DrawCommand.FillRect(24, 26, 40, 20, 0xFFFF0000)), boxAt = c.indexOf(new DrawCommand.FillRect(20, 20, 40, 20, 0xFFFFFFFF));
        assertTrue(shadowAt >= 0 && shadowAt < boxAt, "그림자가 먼저");
    }

    @Test
    void dropShadowReachingIntoViewIsNotCulled() throws Exception {
        UiDocument d = doc("#a { position: absolute; left: -45; top: 20; width: 40; height: 20; background: #FFFFFF; filter: drop-shadow(10px 0 0 #FF0000) }", "<panel id='a'/>");
        assertTrue(paint(d).stream().anyMatch(x -> x instanceof DrawCommand.FillRect r && r.argb() == 0xFFFF0000), "상자는 화면 밖, 그림자는 화면 안");
    }

    @Test
    void filterTransitions() throws Exception {
        UiDocument d = doc("#a { width: 60; height: 40; background: #FFFFFF; filter: brightness(1); transition: filter 100ms linear } #a:hover { filter: brightness(0) }", "<panel id='a'/>");
        now = 0;
        paint(d);
        DrawList l = new DrawList();
        d.paint(l, 5, 5);
        now = 50;
        d.paint(l = new DrawList(), 5, 5);
        near(0xFF808080, fill(l.commands(), 60, 40), "절반 지점: brightness(0.5)");
    }

    @Test
    void filteredOpaqueBoxIsNotUsedAsAnOccluder() throws Exception {
        UiDocument d = doc("#u { position: absolute; left: 0; top: 0; width: 20; height: 20; background: #00FF00 }"
                + " #top { position: absolute; left: 0; top: 0; width: 300; height: 200; background: #000000; filter: opacity(0.5) }", "<panel id='u'/><panel id='top'/>");
        assertTrue(paint(d).stream().anyMatch(x -> x instanceof DrawCommand.FillRect r && r.argb() == 0xFF00FF00), "반투명해진 덮개 아래는 그대로 그린다");
    }

    @Test
    void validation() {
        assertNull(Stylesheet.lint("filter", "grayscale(1) brightness(0.8) drop-shadow(0 2px 4px #000000)"));
        assertNull(Stylesheet.lint("filter", "none"));
        assertNotNull(Stylesheet.lint("filter", "blur(4px)"));
        assertNotNull(Stylesheet.lint("filter", "sparkle(1)"));
        assertNotNull(Stylesheet.lint("backdrop-filter", "blur(8px)"));
        assertFalse(Stylesheet.KNOWN_PROPS.contains("mix-blend-mode"));
    }
}
