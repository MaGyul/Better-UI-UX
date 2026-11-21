package dev.magyul.betteruiux.core.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.api.UiGfx;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.layout.StyleMap;
import java.util.List;
import org.junit.jupiter.api.Test;

/** code-issues 8.4-7(그리다 던져도 클립·변환 스택이 맞는다)과 3.2-opacity-percent({@code opacity: 50%}). */
class PaintStackAndOpacityTest {
    private static UiDocument doc(String css, String body) throws Exception {
        UiDocument d = UiDocument.parse("<screen><style>" + css + "</style>" + body + "</screen>", new FixedMetrics());
        d.layout(300, 200);
        assertEquals(List.of(), d.warnings());
        return d;
    }

    private static List<DrawCommand> paint(UiDocument d) {
        DrawList l = new DrawList();
        d.paint(l, -1, -1);
        return l.commands();
    }

    // ---- opacity % ----

    @Test
    void opacityPercentIsReadAsAFraction() {
        StyleMap s = new StyleMap();
        assertEquals(1f, UiPainter.opacity(s), "없으면 불투명");
        s.put("opacity", "50%");
        assertEquals(0.5f, UiPainter.opacity(s), 1e-6);
        s.put("opacity", " 25 % ");
        assertEquals(0.25f, UiPainter.opacity(s), 1e-6);
        s.put("opacity", "0.3");
        assertEquals(0.3f, UiPainter.opacity(s), 1e-6);
        s.put("opacity", "150%");
        assertEquals(1f, UiPainter.opacity(s), "0..1 로 자른다");
        s.put("opacity", "-1");
        assertEquals(0f, UiPainter.opacity(s));
        s.put("opacity", "half");
        assertEquals(1f, UiPainter.opacity(s), "읽을 수 없으면 불투명");
    }

    @Test
    void opacityPercentFadesThePaintedBox() throws Exception {
        UiDocument d = doc("#a { width: 40; height: 20; background: #FFFFFF; opacity: 50% }", "<panel id='a'/>");
        assertTrue(paint(d).contains(new DrawCommand.FillRect(0, 0, 40, 20, 0x80FFFFFF)), "50% 는 반투명(예전에는 불투명으로 그렸다)");
    }

    @Test
    void halfTransparentCoverByPercentHidesNothing() throws Exception {
        UiDocument d = doc("#u { position: absolute; left: 0; top: 0; width: 20; height: 20; background: #00FF00 }"
                + " #top { position: absolute; left: 0; top: 0; width: 300; height: 200; background: #000000; opacity: 50% }", "<panel id='u'/><panel id='top'/>");
        assertTrue(paint(d).stream().anyMatch(x -> x instanceof DrawCommand.FillRect r && r.argb() == 0xFF00FF00), "반투명 덮개 아래도 그린다");
    }

    // ---- 예외가 나도 스택이 맞는다 ----

    /** 깊이만 세고, 빨간 사각형·글자 {@code BOOM}·텍스처·아이템을 그리라고 하면 던지는 그리기 대상. */
    private static final class Throwing implements UiGfx {
        int clips, transforms, maxClips, maxTransforms;
        boolean threw;

        @Override public void fillRect(int x, int y, int w, int h, int argb) { if (argb == 0xFFFF0000) boom(); }

        @Override public void fillGradient(int x, int y, int w, int h, int a, int b) { }

        @Override public void drawTexture(String t, int x, int y, int w, int h, float u, float v, int rw, int rh, int tw, int th, int argb) { boom(); }

        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { if (text.contains("BOOM")) boom(); }

        private void boom() {
            threw = true;
            throw new IllegalStateException("그리기 실패(시험)");
        }

        @Override public void pushClip(int x, int y, int w, int h) { maxClips = Math.max(maxClips, ++clips); }

        @Override public void popClip() { clips--; }

        @Override public void pushTransform(float tx, float ty, float scale, float rotateDeg, float originX, float originY) {
            maxTransforms = Math.max(maxTransforms, ++transforms);
        }

        @Override public void popTransform() { transforms--; }

        @Override public void pushMatrix(float a, float b, float c, float d, float e, float f) { maxTransforms = Math.max(maxTransforms, ++transforms); }

        @Override public void blurBackground() { }

        @Override public void drawItem(String itemId, int x, int y, int count) { boom(); }

        @Override public void requestCursor(dev.magyul.betteruiux.api.Cursor cursor) { }
    }

    @Test
    void anExceptionWhilePaintingLeavesClipAndTransformStacksBalanced() throws Exception {
        String bad = "#o { position: relative } #bad { position: absolute; left: 25; top: 15; width: 10; height: 10; background: #FF0000 }";   // 원 가운데
        String[][] cases = {
                {"#o { width: 60; height: 40; translate-x: 10; overflow: hidden } " + bad, "변환 + 사각형 클립"},
                {"#o { width: 60; height: 40; transform: skewX(10deg); overflow: hidden; border-radius: 8 } " + bad, "변환 + 둥근 클립 띠"},
                {"#o { width: 60; height: 40; rotate: 10deg; clip-path: circle(20px) } " + bad, "변환 + clip-path"},
        };
        for (String[] k : cases) {
            UiDocument d = doc(k[0], "<panel id='o'><panel id='bad'/></panel>");
            Throwing g = new Throwing();
            d.paint(g, -1, -1);
            assertTrue(g.threw, k[1] + ": 시험용 예외가 났어야 한다");
            assertTrue(g.maxClips > 0 && g.maxTransforms > 0, k[1] + ": 클립과 변환을 걸었어야 한다");
            assertEquals(0, g.clips, k[1] + ": 클립 스택");
            assertEquals(0, g.transforms, k[1] + ": 변환 스택");
            assertFalse(d.diagnostics().isEmpty(), k[1] + ": 오류는 문서 진단으로 알린다");
        }
    }

    /** 배경 타일 클립, 확대한 글자, 확대한 아이템, textarea 의 클립도 던져도 되돌린다. */
    @Test
    void anExceptionInsideNestedPaintersLeavesTheStacksBalanced() throws Exception {
        String[][] cases = {   // css, body, 무엇을 걸어야 하나(c=클립, t=변환), 설명
                {"#o { width: 40; height: 24; background-image: url(tile.png) }", "<panel id='o'/>", "c", "넘치는 배경 타일 클립"},
                {"#o { width: 40; height: 24; background-image: url(tile.png); border-radius: 6 }", "<panel id='o'/>", "c", "둥근 배경 타일 띠 클립"},
                {"#o { font-size: 16 }", "<label id='o' text='BOOM'/>", "t", "확대한 글자"},
                {"#o { width: 32; height: 32 }", "<item id='o' item='minecraft:stone'/>", "t", "확대한 아이템 아이콘"},
                {"#o { width: 80; height: 30 }", "<textarea id='o' value='BOOM'/>", "c", "textarea 글자 클립"},
        };
        for (String[] k : cases) {
            UiDocument d = doc(k[0], k[1]);
            d.setTextureSizer(src -> "file:tile.png".equals(src) ? new int[] {16, 16} : null);
            Throwing g = new Throwing();
            d.paint(g, -1, -1);
            assertTrue(g.threw, k[3] + ": 시험용 예외가 났어야 한다");
            assertTrue(k[2].equals("c") ? g.maxClips > 0 : g.maxTransforms > 0, k[3] + ": 클립/변환을 걸었어야 한다");
            assertEquals(0, g.clips, k[3] + ": 클립 스택");
            assertEquals(0, g.transforms, k[3] + ": 변환 스택");
            assertFalse(d.diagnostics().isEmpty(), k[3] + ": 오류는 문서 진단으로 알린다");
        }
    }
}
