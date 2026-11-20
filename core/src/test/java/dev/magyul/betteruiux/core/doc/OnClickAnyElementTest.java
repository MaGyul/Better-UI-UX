package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.magyul.betteruiux.core.layout.FixedMetrics;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** onClick 은 button 이 아닌 요소(stack 등)에도 동작하고, 자식 위에서 눌러도 조상이 받는다. 비활성이면 받지 않는다. */
class OnClickAnyElementTest {
    @Test
    void stackWithOnClickActsLikeAButton() throws Exception {
        AtomicInteger hits = new AtomicInteger();
        java.util.function.Consumer<UiActions.Context> click = ctx -> hits.incrementAndGet();
        UiActions.register("test:stack_click", click);
        try {
            String xml = "<screen><stack id=\"s\" width=\"100\" height=\"20\" onClick=\"test:stack_click\"><label text=\"Hi\" /></stack>"
                    + "<stack id=\"off\" y=\"40\" width=\"100\" height=\"20\" enabled=\"false\" onClick=\"test:stack_click\"><label text=\"No\" /></stack></screen>";
            UiDocument d = UiDocument.parse(xml, new FixedMetrics());
            d.layout(400, 300);
            UiElement label = d.query("#s label");
            d.mousePressed(label.x() + 1, label.y() + 1, 0);
            d.mouseReleased(label.x() + 1, label.y() + 1, 0);
            assertEquals(1, hits.get(), "자식 위에서 눌러도 stack 의 onClick");
            UiElement off = d.query("#off");
            d.mousePressed(off.x() + 1, off.y() + 1, 0);
            d.mouseReleased(off.x() + 1, off.y() + 1, 0);
            assertEquals(1, hits.get(), "비활성 요소는 onClick 을 부르지 않는다");
        } finally {
            UiActions.unregister("test:stack_click", click);
        }
    }
}
