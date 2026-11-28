package dev.magyul.betteruiux.script.graal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.magyul.betteruiux.core.doc.UiActions;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** 스크립트가 받는 {@code <form>} 의 submit 이벤트: detail 에 값, preventDefault 로 onSubmit 을 막는다. */
class FormScriptTest {
    private final List<String> actions = new ArrayList<>();

    @AfterEach
    void cleanup() { UiActions.unregister("gt.formSave", onSave); }

    private final java.util.function.Consumer<UiActions.Context> onSave = c -> actions.add("saved");

    @Test
    void submitEventCarriesValuesAndCanBeCanceled() throws Exception {
        UiActions.register("gt.formSave", onSave);
        try (Harness h = new Harness("<screen><form id=\"f\" onSubmit=\"gt.formSave\"><textfield name=\"who\" value=\"Steve\"/>"
                + "<number name=\"n\" value=\"3\"/><checkbox name=\"ok\" checked=\"true\"/></form></screen>")) {
            h.start();
            h.load("var got = []; var block = false;"
                    + " document.getElementById('f').addEventListener('submit', function (e) {"
                    + "   got.push(e.constructor.name + ':' + JSON.stringify(e.detail)); if (block) e.preventDefault(); });"
                    + " function setBlock(v) { block = v; } function result() { return got.join('|'); }");
            h.doc.submitForm(h.doc.query("#f"));
            h.call("setBlock", true);
            h.doc.submitForm(h.doc.query("#f"));
            assertEquals("CustomEvent:{\"who\":\"Steve\",\"n\":3,\"ok\":true}|CustomEvent:{\"who\":\"Steve\",\"n\":3,\"ok\":true}", h.call("result"));
            assertEquals(List.of("saved"), actions, "두 번째는 preventDefault 로 막혔다");
        }
    }
}
