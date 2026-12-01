package dev.magyul.betteruiux.core.render;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.api.ShaderSpec;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.source.PackAssets;
import dev.magyul.betteruiux.core.doc.source.PackSource;
import dev.magyul.betteruiux.core.doc.source.UiLocation;
import dev.magyul.betteruiux.core.doc.source.UiPacks;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** F10f 1단계: CSS {@code shader("경로", 값…)} 읽기, 팩 상대 경로 풀기, 배경 층에서 그리기 호출. */
class ShaderValuesTest {
    @TempDir Path dir;

    @AfterEach
    void close() {
        UiPacks.rescan(null, List.of());
    }

    @Test
    void argumentsInOrder() {
        var p = ShaderValues.parse("shader(\"fx/plasma.fsh\", 1.5, 0.2 0.4, #FF8000, url(\"noise.png\"), 90deg, 250ms, 50%, calc(2 * 3))");
        assertNull(p.error(), p.error());
        ShaderSpec s = p.spec();
        assertEquals("fx/plasma.fsh", s.src());
        assertEquals(8, s.args().size());
        assertArrayEquals(new float[] {1.5f}, ((ShaderSpec.Num) s.args().get(0)).values());
        assertArrayEquals(new float[] {0.2f, 0.4f}, ((ShaderSpec.Num) s.args().get(1)).values());
        assertEquals(0xFFFF8000, ((ShaderSpec.Color) s.args().get(2)).argb());
        assertEquals("file:noise.png", ((ShaderSpec.Image) s.args().get(3)).src());
        assertEquals((float) Math.PI / 2, ((ShaderSpec.Num) s.args().get(4)).values()[0], 1e-5, "각도는 라디안");
        assertEquals(0.25f, ((ShaderSpec.Num) s.args().get(5)).values()[0], 1e-6, "시간은 초");
        assertEquals(0.5f, ((ShaderSpec.Num) s.args().get(6)).values()[0], 1e-6, "퍼센트는 0~1");
        assertEquals(6f, ((ShaderSpec.Num) s.args().get(7)).values()[0], 1e-6, "calc()");
    }

    @Test
    void shaderValuesInterpolateArgumentByArgument() {
        String mid = dev.magyul.betteruiux.core.anim.Interpolator.lerp("shader(\"a.fsh\", 0, #000000, 0deg, url(x.png))",
                "shader(\"a.fsh\", 1, #FFFFFF, 90deg, url(y.png))", 0.25);
        var p = ShaderValues.parse(mid);
        assertNull(p.error(), mid);
        assertEquals(0.25f, ((ShaderSpec.Num) p.spec().args().get(0)).values()[0], 1e-5, mid);
        int c = ((ShaderSpec.Color) p.spec().args().get(1)).argb();
        assertTrue((c & 0xFF) > 0x30 && (c & 0xFF) < 0x50, mid);
        assertEquals((float) Math.toRadians(22.5), ((ShaderSpec.Num) p.spec().args().get(2)).values()[0], 1e-4, mid);
        assertEquals("file:x.png", ((ShaderSpec.Image) p.spec().args().get(3)).src(), "이미지는 중간에서 바뀐다: " + mid);
        assertEquals("shader(\"b.fsh\", 1)", dev.magyul.betteruiux.core.anim.Interpolator.lerp("shader(\"a.fsh\", 0)", "shader(\"b.fsh\", 1)", 0.75),
                "경로가 다르면 통째로 바뀐다");
    }

    @Test
    void badValuesSayWhy() {
        assertFalse(ShaderValues.isShader("url(a.png)"));
        assertNotNull(ShaderValues.parse("shader()").error());
        assertNotNull(ShaderValues.parse("shader(\"https://x/a.fsh\")").error(), "네트워크 셰이더는 안 된다");
        assertNotNull(ShaderValues.parse("shader(\"a.fsh\", banana)").error());
        assertNotNull(ShaderValues.parse("shader(\"a.fsh\", 1 2 3 4 5)").error(), "숫자는 4 개까지");
        assertNotNull(ShaderValues.parse("shader(\"a.fsh\", url(a.png), url(b.png), url(c.png), url(d.png))").error(), "이미지는 3 장까지");
    }

    @Test
    void packPathsBecomePackAddresses() throws Exception {
        Path packs = dir.resolve("uiuxpacks"), root = packs.resolve("fx");
        Files.createDirectories(root.resolve("screens"));
        Files.writeString(root.resolve("manifest.json"), "{\"format\": 1}");
        UiPacks.rescan(packs, List.of());
        PackSource src = UiPacks.get("packs:fx").source();
        UiLocation at = new UiLocation(src, "screens/main.uiml");
        String out = PackAssets.rewriteCss(".a { background-image: shader('../shaders/wave.fsh', 1, url(noise.png)); }", at);
        assertTrue(out.contains("shader(\"uipack://packs/fx/shaders/wave.fsh\""), out);
        assertTrue(out.contains("url(\"uipack://packs/fx/screens/noise.png\")"), out);
    }

    @Test
    void backgroundLayerDrawsTheShader() throws Exception {
        UiDocument d = UiDocument.parse("<screen><box id='b' width='40' height='20' style='background-image: shader(\"a.fsh\", 2); border-radius: 4'/></screen>",
                new FixedMetrics());
        d.layout(200, 100);
        DrawList l = new DrawList();
        d.paint(l, -1, -1);
        var cmd = l.commands().stream().filter(c -> c instanceof DrawCommand.DrawShader).map(c -> (DrawCommand.DrawShader) c).findFirst().orElseThrow();
        assertEquals("a.fsh", cmd.spec().src());
        assertEquals(40, cmd.w());
        assertEquals(4, cmd.tl());
    }
}
