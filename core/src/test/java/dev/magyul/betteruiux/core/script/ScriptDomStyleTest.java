package dev.magyul.betteruiux.core.script;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.xml.UiNode;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 스크립트가 style 속성을 통째로 쓸 때(style.cssText, removeAttribute('style')) 끝난 애니메이션의 끝 값. */
class ScriptDomStyleTest {
    @Test void clearingAnAbsentStyleAttributeStillDropsCommittedEndValues() throws Exception {
        UiDocument doc = UiDocument.parse("<screen><panel id=\"p\"/></screen>", new FixedMetrics());
        doc.layout(200, 100);
        UiNode p = doc.query("#p").node();
        p.setAnimatedStyle("opacity", "0");                 // el.animate().to("opacity", 0) 이 끝난 뒤
        ScriptDom dom = new ScriptDom(doc, CommandPolicy.denyAll(), null);
        int uid = dom.handle(p);

        dom.setAttr(uid, "style", null);                    // el.style.cssText = '' (style 이 없던 요소)
        assertEquals(Map.of(), p.animatedStyle(), "style 을 지우면 끝 값도 지운다");
        assertNull(p.attr("style"));

        p.setAnimatedStyle("opacity", "0");
        dom.setAttr(uid, "style", "width: 10");             // el.setAttribute('style', 'width: 10')
        assertEquals(Map.of(), p.animatedStyle(), "style 을 통째로 바꾸면 끝 값도 지운다");
        assertEquals("width: 10", p.attr("style"));
    }
}
