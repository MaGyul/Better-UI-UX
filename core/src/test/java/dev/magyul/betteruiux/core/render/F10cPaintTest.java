package dev.magyul.betteruiux.core.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.layout.LayoutBox;
import dev.magyul.betteruiux.core.style.Stylesheet;
import java.util.List;
import org.junit.jupiter.api.Test;

/** F10c: D16·D18 의 효과 없던 값(비모달 dialog, text-shadow, fit-content(), overflow: clip, screen title, 경고만 내는 값). */
class F10cPaintTest {
    private static UiDocument doc(String body) throws Exception {
        UiDocument d = UiDocument.parse(body, new FixedMetrics());
        d.layout(400, 300);
        return d;
    }

    @Test
    void nonModalDialogDoesNotDim() throws Exception {
        UiDocument d = doc("<screen><dialog id='m' width='50' height='20'/><dialog id='n' modal='false' width='50' height='20'/></screen>");
        assertTrue(UiPainter.modalDialog(d.findById("m")));
        assertFalse(UiPainter.modalDialog(d.findById("n")));
    }

    @Test
    void textShadowOffsetsAndColors() {
        List<int[]> s = UiPainter.textShadows("1px 2px #ff0000, -1px 0", 0xFFFFFFFF, 1f);
        assertEquals(2, s.size());
        assertEquals(1, s.get(0)[0]);
        assertEquals(2, s.get(0)[1]);
        assertEquals(0xFFFF0000, s.get(0)[2]);
        assertEquals(0xFFFFFFFF, s.get(1)[2], "no color: text color");
        assertEquals(0x80FF0000, UiPainter.textShadows("1px 1px 3px #ff0000", 0, 0.5f).get(0)[2] & 0xFFFFFFFF, "blur ignored, opacity applied");
        assertTrue(UiPainter.textShadows("none", 0xFFFFFFFF, 1f).isEmpty());
        assertTrue(UiPainter.textShadows("bogus", 0xFFFFFFFF, 1f).isEmpty());
    }

    @Test
    void fitContentCapsTheTrack() throws Exception {
        UiDocument d = doc("<screen><style>#g { width: 300; grid-template-columns: fit-content(40px) fit-content(100px) 1fr }"
                + " .c { height: 10 } #a { width: 80 } #b { width: 60 }</style>"
                + "<grid id='g'><panel id='a' class='c'/><panel id='b' class='c'/><panel id='z' class='c' width='fill'/></grid></screen>");
        assertEquals(40, d.findById("b").x, "first track capped at 40");
        assertEquals(100, d.findById("z").x, "second track is its content (60)");
    }

    @Test
    void overflowClipClips() throws Exception {
        UiDocument d = doc("<screen><panel id='p' style='overflow: clip' width='10' height='10'/></screen>");
        LayoutBox p = d.findById("p");
        assertTrue(InkBounds.clips(p.style, p.tag()));
    }

    @Test
    void screenTitleIsTranslatedText() throws Exception {
        assertEquals("Shop", doc("<screen title='Shop'/>").screenTitle());
        assertNull(doc("<screen/>").screenTitle());
    }

    @Test
    void acceptedButIneffectiveValuesWarn() {
        assertNotNull(Stylesheet.lint("display", "inline-block"));
        assertNull(Stylesheet.lint("display", "block"), "block keeps working as today");
        assertNotNull(Stylesheet.lint("overflow", "auto"));
        assertNull(Stylesheet.lint("overflow", "clip"));
        assertNotNull(Stylesheet.lint("word-break", "keep-all"));
        assertNotNull(Stylesheet.lint("grid-template-columns", "min-content 1fr"));
        assertNull(Stylesheet.lint("grid-template-columns", "max-content fit-content(40px)"));
        assertNotNull(Stylesheet.lint("text-shadow", "1px 1px 2px black"));
        assertNull(Stylesheet.lint("text-shadow", "1px 1px black"));
    }
}
