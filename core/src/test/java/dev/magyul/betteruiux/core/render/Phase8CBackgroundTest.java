package dev.magyul.betteruiux.core.render;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.style.Stylesheet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** CSS3 2차 계획 8C: 배경 이미지(크기/위치/반복/여러 층), object-fit, border-image. */
class Phase8CBackgroundTest {
    /** 테스트용 텍스처 크기. */
    private static final Map<String, int[]> SIZES = Map.of("file:tile.png", new int[] {16, 16}, "file:wide.png", new int[] {200, 100},
            "minecraft:textures/gui/frame.png", new int[] {30, 30}, "minecraft:textures/block/dirt.png", new int[] {16, 16},
            "sprite:minecraft:widget/button", new int[] {200, 20});

    private static UiDocument doc(String css, String body) throws Exception {
        UiDocument d = UiDocument.parse("<screen><style>" + css + "</style>" + body + "</screen>", new FixedMetrics());
        d.setTextureSizer(SIZES::get);
        d.layout(400, 300);
        assertEquals(List.of(), d.warnings());
        return d;
    }

    private static List<DrawCommand> paint(UiDocument d) {
        DrawList l = new DrawList();
        d.paint(l, -1, -1);
        return l.commands();
    }

    private static List<DrawCommand.DrawTexture> textures(List<DrawCommand> c) {
        return c.stream().filter(x -> x instanceof DrawCommand.DrawTexture).map(x -> (DrawCommand.DrawTexture) x).toList();
    }

    private static int[] dest(DrawCommand.DrawTexture t) { return new int[] {t.x(), t.y(), t.w(), t.h()}; }

    private static int[] source(DrawCommand.DrawTexture t) { return new int[] {Math.round(t.u()), Math.round(t.v()), t.regionW(), t.regionH(), t.texW(), t.texH()}; }

    // ---- 배경 이미지 ----

    @Test
    void urlIsResolvedToDocumentFilesOrGameTextures() {
        assertEquals("file:tile.png", Backgrounds.urlSource("url(tile.png)"));
        assertEquals("file:sub/a b.png", Backgrounds.urlSource("url('sub/a b.png')"));
        assertEquals("minecraft:textures/gui/frame.png", Backgrounds.urlSource("url(\"minecraft:textures/gui/frame.png\")"));
        assertNull(Backgrounds.urlSource("url(https://example.com/a.png)"), "원격 이미지는 배경에 쓸 수 없다");
        assertNull(Backgrounds.urlSource("linear-gradient(red, blue)"));
    }

    @Test
    void minecraftFunctionResolvesToGameTextures() {
        assertEquals("minecraft:textures/block/dirt.png", Backgrounds.minecraftTexture("block/dirt"));
        assertEquals("create:textures/block/x.png", Backgrounds.minecraftTexture("create:block/x"));
        assertEquals("minecraft:textures/block/dirt.png", Backgrounds.minecraftTexture("textures/block/dirt.png"));
        assertNull(Backgrounds.minecraftTexture("../x"));
        assertNull(Backgrounds.minecraftTexture("Block/Dirt"));
        assertNull(Backgrounds.minecraftTexture("block dirt"));
        assertNull(Backgrounds.minecraftTexture(""));
        assertEquals("minecraft:textures/block/dirt.png", Backgrounds.urlSource("minecraft(\"block/dirt\")"));
        assertEquals("minecraft:textures/block/dirt.png", Backgrounds.urlSource("minecraft('block/dirt')"));
        assertEquals("minecraft:textures/block/dirt.png", Backgrounds.urlSource("minecraft(block/dirt)"));
    }

    @Test
    void minecraftFunctionInBackgroundAndBorderImage() throws Exception {
        List<DrawCommand.DrawTexture> t = textures(paint(doc("#a { width: 40; height: 24; background-image: minecraft(\"block/dirt\") }", "<panel id='a'/>")));
        assertEquals(6, t.size());
        assertEquals("minecraft:textures/block/dirt.png", t.get(0).texture());
        UiDocument d = doc("#a { width: 40; height: 24; background: minecraft('block/dirt') no-repeat }", "<panel id='a'/>");
        assertEquals("minecraft('block/dirt')", d.findById("a").style.get("background-image"));
        assertEquals(1, textures(paint(d)).size());
        assertEquals(6, textures(paint(doc("#a { width: 40; height: 24; background: minecraft(\"block/dirt\") }", "<panel id='a'/>"))).size(), "이미지 하나만 쓴 숏핸드도 이미지 층");
        assertTrue(!textures(paint(doc("#a { width: 40; height: 40; border-image: minecraft(\"block/dirt\") 4 fill }", "<panel id='a'/>"))).isEmpty());
    }

    @Test
    void spriteFunctionResolvesToGuiSprites() throws Exception {
        assertEquals("sprite:minecraft:widget/button", Backgrounds.urlSource("sprite(\"widget/button\")"));
        assertEquals("sprite:mymod:panel", Backgrounds.urlSource("sprite('mymod:panel')"));
        assertNull(Backgrounds.guiSprite("../x"));
        List<DrawCommand.DrawTexture> t = textures(paint(doc("#a { width: 100; height: 40; background: sprite(\"widget/button\") no-repeat; background-size: 100% 100% }", "<panel id='a'/>")));
        assertEquals(1, t.size());
        assertEquals("sprite:minecraft:widget/button", t.get(0).texture());
        assertArrayEquals(new int[] {0, 0, 100, 40}, dest(t.get(0)), "한 장을 상자 크기로(스프라이트의 늘이기 방식은 백엔드가 따른다)");
    }

    @Test
    void imageTilesByDefaultAndIsClippedToTheBox() throws Exception {
        UiDocument d = doc("#a { width: 40; height: 24; background-image: url(tile.png) }", "<panel id='a'/>");
        List<DrawCommand> c = paint(d);
        List<DrawCommand.DrawTexture> t = textures(c);
        assertEquals(6, t.size(), "16px 타일이 가로 3장(40px), 세로 2장(24px)");
        assertArrayEquals(new int[] {0, 0, 16, 16}, dest(t.get(0)));
        assertArrayEquals(new int[] {0, 0, 16, 16, 16, 16}, source(t.get(0)), "텍스처 전체");
        assertTrue(c.contains(new DrawCommand.PushClip(0, 0, 40, 24)), "넘치는 타일은 상자에서 잘린다");
    }

    @Test
    void repeatModes() throws Exception {
        assertEquals(1, textures(paint(doc("#a { width: 40; height: 24; background: url(tile.png) no-repeat }", "<panel id='a'/>"))).size());
        assertEquals(3, textures(paint(doc("#a { width: 40; height: 24; background-image: url(tile.png); background-repeat: repeat-x }", "<panel id='a'/>"))).size());
        assertEquals(2, textures(paint(doc("#a { width: 40; height: 24; background-image: url(tile.png); background-repeat: repeat-y }", "<panel id='a'/>"))).size());
        assertEquals(2, textures(paint(doc("#a { width: 40; height: 24; background-image: url(tile.png); background-repeat: no-repeat repeat }", "<panel id='a'/>"))).size());
    }

    @Test
    void sizeCoverContainAndExplicit() throws Exception {
        String css = "#a { width: 100; height: 100; background: url(wide.png) no-repeat; background-size: SIZE }";
        assertArrayEquals(new int[] {0, 0, 200, 100}, dest(textures(paint(doc(css.replace("SIZE", "cover"), "<panel id='a'/>"))).get(0)), "cover: 짧은 쪽을 채운다");
        assertArrayEquals(new int[] {0, 0, 100, 50}, dest(textures(paint(doc(css.replace("SIZE", "contain"), "<panel id='a'/>"))).get(0)), "contain: 다 보이게");
        assertArrayEquals(new int[] {0, 0, 50, 25}, dest(textures(paint(doc(css.replace("SIZE", "50%"), "<panel id='a'/>"))).get(0)), "한쪽만 주면 비율을 지킨다");
        assertArrayEquals(new int[] {0, 0, 30, 60}, dest(textures(paint(doc(css.replace("SIZE", "30px 60px"), "<panel id='a'/>"))).get(0)));
        assertArrayEquals(new int[] {0, 0, 200, 100}, dest(textures(paint(doc(css.replace("SIZE", "auto"), "<panel id='a'/>"))).get(0)), "원래 크기");
    }

    @Test
    void positionKeywordsPercentAndEdgeOffsets() throws Exception {
        String css = "#a { width: 100; height: 60; background-image: url(tile.png); background-repeat: no-repeat; background-position: POS }";
        assertArrayEquals(new int[] {42, 22, 16, 16}, dest(textures(paint(doc(css.replace("POS", "center"), "<panel id='a'/>"))).get(0)));
        assertArrayEquals(new int[] {84, 44, 16, 16}, dest(textures(paint(doc(css.replace("POS", "right bottom"), "<panel id='a'/>"))).get(0)));
        assertArrayEquals(new int[] {84, 0, 16, 16}, dest(textures(paint(doc(css.replace("POS", "100% 0%"), "<panel id='a'/>"))).get(0)));
        assertArrayEquals(new int[] {10, 20, 16, 16}, dest(textures(paint(doc(css.replace("POS", "10px 20px"), "<panel id='a'/>"))).get(0)));
        assertArrayEquals(new int[] {74, 39, 16, 16}, dest(textures(paint(doc(css.replace("POS", "right 10px bottom 5px"), "<panel id='a'/>"))).get(0)));
        assertArrayEquals(new int[] {0, 22, 16, 16}, dest(textures(paint(doc(css.replace("POS", "left"), "<panel id='a'/>"))).get(0)), "값 하나면 다른 축은 가운데");
    }

    @Test
    void originAndClipFollowBorderAndPadding() throws Exception {
        UiDocument d = doc("#a { width: 60; height: 60; border: 4 solid #FFFFFF; padding: 6; background-image: url(tile.png); background-repeat: no-repeat;"
                + " background-origin: content-box }", "<panel id='a'/>");
        assertArrayEquals(new int[] {10, 10, 16, 16}, dest(textures(paint(d)).get(0)), "내용 상자의 왼쪽 위");
        UiDocument p = doc("#a { width: 60; height: 60; border: 4 solid #FFFFFF; background-image: url(tile.png); background-repeat: no-repeat }", "<panel id='a'/>");
        assertArrayEquals(new int[] {4, 4, 16, 16}, dest(textures(paint(p)).get(0)), "기본 기준은 테두리 안쪽(padding-box)");
    }

    @Test
    void multipleLayersPaintBottomUpOverTheColor() throws Exception {
        UiDocument d = doc("#a { width: 40; height: 20; background: url(tile.png) no-repeat, linear-gradient(#FF0000, #0000FF), #00FF00 }", "<panel id='a'/>");
        var s = d.findById("a").style;
        assertEquals("#00FF00", s.get("background"));
        assertEquals("url(tile.png), linear-gradient(#FF0000, #0000FF), none", s.get("background-image"));
        assertEquals("no-repeat, repeat, repeat", s.get("background-repeat"));
        List<DrawCommand> c = paint(d);
        int color = -1, gradient = -1, image = -1;
        for (int i = 0; i < c.size(); i++) {
            if (c.get(i) instanceof DrawCommand.FillRect r && r.argb() == 0xFF00FF00) color = i;
            if (c.get(i) instanceof DrawCommand.FillGradient) gradient = i;
            if (c.get(i) instanceof DrawCommand.DrawTexture) image = i;
        }
        assertTrue(color >= 0 && color < gradient && gradient < image, "색 → 그라디언트 → 맨 위 이미지 순서: " + color + ", " + gradient + ", " + image);
    }

    @Test
    void shorthandWithPositionAndSize() throws Exception {
        UiDocument d = doc("#a { width: 100; height: 100; background: #102030 url(wide.png) center / contain no-repeat }", "<panel id='a'/>");
        var s = d.findById("a").style;
        assertEquals("#102030", s.get("background"));
        assertEquals("center", s.get("background-position"));
        assertEquals("contain", s.get("background-size"));
        assertArrayEquals(new int[] {0, 25, 100, 50}, dest(textures(paint(d)).get(0)), "가운데에 다 보이게");
        UiDocument plain = doc("#a { background-image: url(tile.png); background: #FF0000 }", "<panel id='a' width='10' height='10'/>");
        assertNull(plain.findById("a").style.get("background-image"), "뒤에 온 색 숏핸드는 이미지를 지운다");
    }

    @Test
    void roundedBoxClipsTilesPerCornerStripOrUsesTheShaderForAnExactFit() throws Exception {
        UiDocument d = doc("#a { width: 48; height: 48; border-radius: 8; background-image: url(tile.png) }", "<panel id='a'/>");
        List<DrawCommand> c = paint(d);
        long clips = c.stream().filter(x -> x instanceof DrawCommand.PushClip).count();
        assertTrue(clips > 1, "모서리 행 묶음마다 클립: " + clips);
        DrawList shader = new DrawList().supportRoundRects(true);
        doc("#a { width: 48; height: 48; border-radius: 8; background: url(tile.png) no-repeat; background-size: 100% 100% }", "<panel id='a'/>").paint(shader, -1, -1);
        assertTrue(shader.commands().stream().anyMatch(x -> x instanceof DrawCommand.DrawRoundTexture t && t.w() == 48 && t.tl() == 8), "상자를 꼭 채우는 한 장은 셰이더로");
    }

    @Test
    void unknownSizeDrawsNothingAndTinyTilesAreCapped() throws Exception {
        assertTrue(textures(paint(doc("#a { width: 40; height: 24; background-image: url(missing.png) }", "<panel id='a'/>"))).isEmpty(), "크기를 모르면 아직 그리지 않는다");
        UiDocument d = doc("#a { width: 400; height: 300; background-image: url(tile.png); background-size: 2px 2px }", "<panel id='a'/>");
        assertTrue(textures(paint(d)).size() <= Backgrounds.MAX_TILES, "타일 수 상한");
    }

    // ---- object-fit ----

    @Test
    void objectFitContainCoverNoneScaleDown() throws Exception {
        String css = "#i { width: 100; height: 100; object-fit: FIT }";
        String body = "<image id='i' src='file:wide.png'/>";
        DrawCommand.DrawTexture contain = textures(paint(doc(css.replace("FIT", "contain"), body))).get(0);
        assertArrayEquals(new int[] {0, 25, 100, 50}, dest(contain));
        assertArrayEquals(new int[] {0, 0, 200, 100, 200, 100}, source(contain));
        DrawCommand.DrawTexture cover = textures(paint(doc(css.replace("FIT", "cover"), body))).get(0);
        assertArrayEquals(new int[] {0, 0, 100, 100}, dest(cover));
        assertArrayEquals(new int[] {50, 0, 100, 100, 200, 100}, source(cover), "가운데 100x100 부분만");
        DrawCommand.DrawTexture none = textures(paint(doc(css.replace("FIT", "none"), body))).get(0);
        assertArrayEquals(new int[] {0, 0, 100, 100}, dest(none));
        assertArrayEquals(new int[] {50, 0, 100, 100, 200, 100}, source(none), "원래 크기 그대로, 가운데가 보인다");
        DrawCommand.DrawTexture down = textures(paint(doc(css.replace("FIT", "scale-down"), body))).get(0);
        assertArrayEquals(new int[] {0, 25, 100, 50}, dest(down), "상자보다 크면 contain 처럼");
        DrawCommand.DrawTexture fill = textures(paint(doc(css.replace("FIT", "fill"), body))).get(0);
        assertArrayEquals(new int[] {0, 0, 100, 100}, dest(fill));
    }

    @Test
    void objectPositionMovesTheVisiblePart() throws Exception {
        String body = "<image id='i' src='file:wide.png'/>";
        DrawCommand.DrawTexture left = textures(paint(doc("#i { width: 100; height: 100; object-fit: cover; object-position: left }", body))).get(0);
        assertArrayEquals(new int[] {0, 0, 100, 100, 200, 100}, source(left));
        DrawCommand.DrawTexture bottom = textures(paint(doc("#i { width: 100; height: 100; object-fit: contain; object-position: center bottom }", body))).get(0);
        assertArrayEquals(new int[] {0, 50, 100, 50}, dest(bottom));
    }

    // ---- border-image ----

    @Test
    void borderImageNineSliceStretch() throws Exception {
        UiDocument d = doc("#a { width: 100; height: 60; border: 10 solid #FF0000; border-image: url(minecraft:textures/gui/frame.png) 10 fill }", "<panel id='a'/>");
        List<DrawCommand> c = paint(d);
        List<DrawCommand.DrawTexture> t = textures(c);
        assertEquals(9, t.size(), "모서리 4 + 변 4 + 가운데");
        assertArrayEquals(new int[] {0, 0, 10, 10}, dest(t.get(0)));
        assertArrayEquals(new int[] {0, 0, 10, 10, 30, 30}, source(t.get(0)));
        assertArrayEquals(new int[] {90, 50, 10, 10}, dest(t.get(3)), "오른쪽 아래 모서리");
        assertArrayEquals(new int[] {20, 20, 10, 10, 30, 30}, source(t.get(3)));
        assertArrayEquals(new int[] {10, 0, 80, 10}, dest(t.get(4)), "위쪽 변은 가로로 늘인다");
        assertArrayEquals(new int[] {10, 0, 10, 10, 30, 30}, source(t.get(4)));
        assertArrayEquals(new int[] {10, 10, 80, 40}, dest(t.get(8)), "fill: 가운데");
        assertTrue(c.stream().noneMatch(x -> x instanceof DrawCommand.FillRect r && r.argb() == 0xFFFF0000), "보통 테두리는 그리지 않는다");
    }

    @Test
    void borderImageRepeatRoundAndWidth() throws Exception {
        UiDocument rep = doc("#a { width: 55; height: 30; border-image-source: url(minecraft:textures/gui/frame.png); border-image-slice: 10; border-image-repeat: repeat }",
                "<panel id='a'/>");
        List<DrawCommand.DrawTexture> t = textures(paint(rep));
        long top = t.stream().filter(x -> x.y() == 0 && x.x() >= 10 && x.x() < 45).count();
        assertEquals(4, top, "가운데 35px 에 10px 타일 4장(마지막은 잘린다)");
        assertTrue(paint(rep).contains(new DrawCommand.PushClip(10, 0, 35, 10)));
        UiDocument round = doc("#a { width: 55; height: 30; border-image: url(minecraft:textures/gui/frame.png) 10 round }", "<panel id='a'/>");
        List<DrawCommand.DrawTexture> r = textures(paint(round)).stream().filter(x -> x.y() == 0 && x.x() >= 10 && x.x() < 45).toList();
        assertEquals(35, r.stream().mapToInt(DrawCommand.DrawTexture::w).sum(), "round: 타일을 조금 줄이거나 늘려 딱 맞춘다");
        UiDocument wide = doc("#a { width: 100; height: 60; border-image: url(minecraft:textures/gui/frame.png) 10 / 20 }", "<panel id='a'/>");
        assertArrayEquals(new int[] {0, 0, 20, 20}, dest(textures(paint(wide)).get(0)), "border-image-width: 화면에서는 20px");
        assertEquals(8, textures(paint(wide)).size(), "fill 이 없으면 가운데는 비운다");
    }

    @Test
    void validation() {
        assertNull(Stylesheet.lint("background", "url(a.png) center / cover no-repeat, #000000"));
        assertNull(Stylesheet.lint("background", "url(gui/panel/a.png) left top/50% no-repeat"));
        assertNotNull(Stylesheet.lint("background", "url(a.png) sideways"));
        assertNull(Stylesheet.lint("object-fit", "cover"));
        assertNotNull(Stylesheet.lint("object-fit", "stretchy"));
        for (String p : List.of("background-size", "background-position", "background-repeat", "object-position", "border-image", "border-image-slice")) {
            assertTrue(Stylesheet.KNOWN_PROPS.contains(p), p);
        }
    }
}
