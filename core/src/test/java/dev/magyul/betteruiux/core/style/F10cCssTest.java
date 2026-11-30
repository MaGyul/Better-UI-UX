package dev.magyul.betteruiux.core.style;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.layout.Size;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** F10c: 미디어 범위 형식(8.4-14), 퍼센트와 다른 단위를 섞은 calc 와 글꼴 기준 em(8.4-13), reducedMotion(D17). */
class F10cCssTest {
    @AfterEach
    void reset() { MediaQuery.setReducedMotion(null); }

    @Test
    void valueFirstRanges() {
        assertTrue(MediaQuery.parse("(400px <= width)").matches(500, 300));
        assertFalse(MediaQuery.parse("(400px <= width)").matches(300, 300));
        assertTrue(MediaQuery.parse("(400px < width < 800px)").matches(500, 300));
        assertFalse(MediaQuery.parse("(400px < width < 800px)").matches(800, 300));
        assertFalse(MediaQuery.parse("(400px <= width <= 800px)").matches(300, 300));
        assertTrue(MediaQuery.parse("(800px >= width >= 400px)").matches(400, 300));
        assertTrue(MediaQuery.parse("(width >= 400px)").matches(400, 300), "old form still works");
        assertTrue(MediaQuery.parse("(min-width: 400px) and (200px < height)").matches(400, 300));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> MediaQuery.parse("(400px < width > 800px)"), "mixed directions are invalid");
        assertFalse(MediaQuery.parse("(400px <= nope)").matches(900, 300), "unknown feature is false");
    }

    @Test
    void reducedMotionFollowsTheSetting() {
        MediaQuery q = MediaQuery.parse("(prefers-reduced-motion: reduce)");
        assertFalse(q.matches(100, 100));
        MediaQuery.setReducedMotion(() -> true);
        assertTrue(q.matches(100, 100));
        assertFalse(MediaQuery.parse("(prefers-reduced-motion: no-preference)").matches(100, 100));
    }

    @Test
    void calcWithPercentKeepsOtherUnits() {
        CssMath.Env env = new CssMath.Env(500, 300);
        String r = CssMath.resolve("calc(100% - 2vw)", env);
        assertEquals("calc(100% - 10px)", r);
        Size s = Size.parse(r, Size.AUTO);
        assertEquals(Size.Kind.PERCENT, s.kind());
        assertEquals(190f, s.percentOf(200), 1e-3);
        assertEquals(0.5f * 200 + 12, Size.parse(CssMath.resolve("calc(50% + 2ch)", env), Size.AUTO).percentOf(200), 1e-3);
        assertEquals("calc(100% - 2vw)", CssMath.resolve("calc(100% - 2vw)", new CssMath.Env(0, 0)), "no viewport: left as is");
    }

    @Test
    void emFollowsTheFontSize() {
        assertEquals("32", CssMath.resolve("2em", new CssMath.Env(0, 0, 16)));
        assertEquals("16", CssMath.resolve("2rem", new CssMath.Env(0, 0, 16)), "rem stays 8px");
        assertEquals("16", CssMath.resolve("2em", new CssMath.Env(0, 0)), "default 8px");
    }

    @Test
    void layoutUsesViewportAndFontUnitsInPercentCalc() throws Exception {
        UiDocument d = UiDocument.parse("""
            <screen>
              <style>
                #a { width: calc(100% - 10vw); height: 5px }
                #b { font-size: 16px; width: 2em; height: 5px }
                #c { width: 2em; height: 5px }
              </style>
              <panel id='a'/>
              <panel id='b' y='10'/>
              <panel id='c' y='20'/>
            </screen>""", new FixedMetrics());
        d.layout(400, 200);
        assertEquals(360, d.findById("a").w);
        assertEquals(32, d.findById("b").w);
        assertEquals(16, d.findById("c").w);
    }
}
