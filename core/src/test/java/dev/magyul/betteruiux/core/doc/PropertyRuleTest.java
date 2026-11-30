package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.style.Stylesheet;
import org.junit.jupiter.api.Test;

/** F10c: {@code @property} 로 등록한 변수가 타입대로 움직이고, 그 변수를 쓰는 속성이 따라간다. */
class PropertyRuleTest {
    private long now;

    private UiDocument doc(String xml) throws Exception {
        UiDocument d = UiDocument.parse(xml, new FixedMetrics());
        d.setClock(() -> now);
        d.layout(300, 200);
        return d;
    }

    private void frame(UiDocument d, long t) {
        now = t;
        d.paint(new DrawList(), -1, -1);
    }

    @Test
    void transitionOnARegisteredVariableMovesTheLayout() throws Exception {
        UiDocument d = doc("""
            <screen>
              <style><![CDATA[
                @property --w { syntax: '<length>'; inherits: false; initial-value: 0px }
                #a { --w: 100px; width: var(--w); height: 10; transition: --w 100ms linear }
                #a.big { --w: 200px }
              ]]></style>
              <panel id='a'/>
            </screen>""");
        frame(d, 0);
        assertEquals(100, d.findById("a").w);
        d.query("#a").addClass("big");
        frame(d, 0);
        frame(d, 50);
        assertEquals(150, d.findById("a").w);
        frame(d, 100);
        assertEquals(200, d.findById("a").w);
        frame(d, 400);
        assertEquals(200, d.findById("a").w, "stays at the new value");
    }

    @Test
    void colorVariableAnimatesThePaint() throws Exception {
        UiDocument d = doc("""
            <screen>
              <style><![CDATA[
                @property --c { syntax: '<color>'; inherits: false; initial-value: #000000 }
                #a { --c: #000000; background: var(--c); width: 10; height: 10; transition: --c 100ms linear }
                #a.on { --c: #ffffff }
              ]]></style>
              <panel id='a'/>
            </screen>""");
        frame(d, 0);
        d.query("#a").addClass("on");
        frame(d, 0);
        now = 50;
        DrawList list = new DrawList();
        d.paint(list, -1, -1);
        assertTrue(list.commands().stream().anyMatch(c -> c instanceof dev.magyul.betteruiux.api.DrawCommand.FillRect r
                && (r.argb() & 0xFF) > 0x60 && (r.argb() & 0xFF) < 0xA0), list.commands().toString());
    }

    @Test
    void keyframesAnimateAVariableThatChildrenInherit() throws Exception {
        UiDocument d = doc("""
            <screen>
              <style><![CDATA[
                @property --w { syntax: '<length>'; inherits: true; initial-value: 20px }
                @keyframes grow { from { --w: 20px } to { --w: 120px } }
                #p { width: 300; height: 50; animation: grow 100ms linear forwards }
                #c { width: calc(var(--w) + 10px); height: 10 }
              ]]></style>
              <panel id='p'><panel id='c'/></panel>
            </screen>""");
        frame(d, 0);
        frame(d, 50);
        assertEquals(80, d.findById("c").w, "child follows the parent's animated value");
        frame(d, 100);
        assertEquals(130, d.findById("c").w);
    }

    @Test
    void nonInheritedAndInvalidValuesUseTheInitialValue() throws Exception {
        UiDocument d = doc("""
            <screen>
              <style><![CDATA[
                @property --w { syntax: '<length>'; inherits: false; initial-value: 30px }
                #p { --w: 90px; width: 200; height: 50 }
                #c { width: var(--w); height: 10 }
                #bad { --w: red; width: var(--w); height: 10 }
              ]]></style>
              <panel id='p'><panel id='c'/></panel><panel id='bad' y='60'/>
            </screen>""");
        frame(d, 0);
        assertEquals(30, d.findById("c").w, "inherits: false");
        assertEquals(30, d.findById("bad").w, "not a length: initial value");
    }

    @Test
    void unregisteredVariablesStillJumpAndBadRulesWarn() throws Exception {
        UiDocument d = doc("""
            <screen>
              <style><![CDATA[
                #a { --w: 100px; width: var(--w); height: 10; transition: --w 100ms linear }
                #a.big { --w: 200px }
              ]]></style>
              <panel id='a'/>
            </screen>""");
        frame(d, 0);
        d.query("#a").addClass("big");
        frame(d, 0);
        frame(d, 50);
        assertEquals(200, d.findById("a").w, "an unregistered variable is not animated (like browsers)");
        Stylesheet s = Stylesheet.parse("@property --x { syntax: '<length>'; inherits: false } @property y { syntax: '*'; inherits: true }");
        assertEquals(2, s.warnings().size(), s.warnings().toString());
        assertTrue(s.properties().isEmpty());
        assertFalse(Stylesheet.parse("@property --x { syntax: '*'; inherits: true }").properties().isEmpty());
    }
}
