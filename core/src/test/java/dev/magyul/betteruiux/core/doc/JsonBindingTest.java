package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/** {@code bindJson}: 서버 값처럼 JSON 글자로 온 배열·객체를 경로와 {@code <for>} 에 쓴다. */
class JsonBindingTest {
    @Test
    void jsonTextBecomesListsAndObjectsButDisplaysAsReceived() throws Exception {
        UiDocument d = UiDocument.parse("<screen><label id='raw' text='{server.top}'/><label id='first' text='{server.top.0.name}'/>"
                + "<column><for each='server.top' as='p'><label class='row' text='{p.name}:{p.score}'/></for></column>"
                + "<label id='plain' text='{server.motd}'/></screen>", new FixedMetrics());
        AtomicReference<Object> top = new AtomicReference<>("[{\"name\":\"Alex\",\"score\":30},{\"name\":\"Steve\",\"score\":12}]");
        d.bindJson("server.top", top::get);
        d.bindJson("server.motd", () -> "[not json");
        d.layout(300, 200);
        d.paint(new DrawList(), -1, -1);
        assertEquals("[{\"name\":\"Alex\",\"score\":30},{\"name\":\"Steve\",\"score\":12}]", d.resolveText(d.query("#raw").attr("text")), "글자는 받은 그대로");
        assertEquals("Alex", d.resolveText(d.query("#first").attr("text")));
        assertEquals("[not json", d.resolveText(d.query("#plain").attr("text")));
        List<String> rows = new ArrayList<>();
        for (UiElement e : d.queryAll(".row")) rows.add(d.resolveText(e.attr("text")));
        assertEquals(List.of("Alex:30", "Steve:12"), rows);
        top.set("[{\"name\":\"Zed\",\"score\":1}]");
        d.layout(300, 200);
        rows.clear();
        for (UiElement e : d.queryAll(".row")) rows.add(d.resolveText(e.attr("text")));
        assertEquals(List.of("Zed:1"), rows, "서버가 새 값을 보내면 다시 펼친다");
    }
}
