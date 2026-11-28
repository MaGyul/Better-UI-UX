package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import java.util.List;
import org.junit.jupiter.api.Test;

/** image 의 sprite: 주소: CSS 로 상태마다 바꾸고, 따옴표를 벗기고, 상자 전체에 한 번에 그린다. */
class SpriteImageTest {
    private static List<String> sprites(DrawList l) {
        return l.commands().stream().filter(c -> c instanceof DrawCommand.DrawTexture).map(c -> ((DrawCommand.DrawTexture) c).texture())
                .filter(t -> t.startsWith("sprite:")).toList();
    }

    @Test
    void cssSwitchesSpritesByState() throws Exception {
        String xml = "<screen><style>.b { width: 200; height: 20; border-radius: 4 } .b > image { width: fill; height: fill; src: \"sprite:minecraft:widget/button\" }"
                + " .b:hover > image { src: 'sprite:minecraft:widget/button_highlighted' }</style>"
                + "<stack class=\"b\" id=\"s\"><image/><label text=\"Hi\"/></stack></screen>";
        UiDocument d = UiDocument.parse(xml, new FixedMetrics());
        d.layout(400, 300);
        DrawList idle = new DrawList();
        d.paint(idle, 300, 250);
        assertEquals(List.of("sprite:minecraft:widget/button"), sprites(idle));
        DrawList hover = new DrawList();
        d.paint(hover, 5, 5);
        assertEquals(List.of("sprite:minecraft:widget/button_highlighted"), sprites(hover), "부모 :hover 로 스프라이트가 바뀐다");
    }
}
