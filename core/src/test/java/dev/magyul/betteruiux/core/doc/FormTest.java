package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** {@code <form>}: 값 모으기, required 검사(:invalid), Enter·submit/reset 단추, 처음 값으로 되돌리기. */
class FormTest {
    private final List<Map<String, Object>> sent = new ArrayList<>();

    @AfterEach
    void cleanup() { UiActions.unregister("gt.save", onSave); }

    private final java.util.function.Consumer<UiActions.Context> onSave = c -> sent.add(c.document().formValues(c.source()));

    private static final String FORM = """
        <form id="f" onSubmit="gt.save" gap="2">
          <textfield id="name" name="name" required="true" value=""/>
          <number id="age" name="age" value="20" min="0" max="120"/>
          <checkbox id="news" name="news"/>
          <toggle id="dark" name="theme" value="dark" checked="true"/>
          <radio name="size" value="s" group="g"/><radio id="m" name="size" value="m" group="g" checked="true"/>
          <select name="color" options="Red,Blue" values="red,blue" value="blue"/>
          <row><button id="ok" type="submit" text="OK"/><button id="undo" type="reset" text="Reset"/></row>
        </form>""";

    private UiDocument doc() throws Exception {
        if (!UiActions.isRegistered("gt.save")) UiActions.register("gt.save", onSave);   // 이미 등록된 id 는 거절된다(D7)
        UiDocument d = UiDocument.parse("<screen>" + FORM + "</screen>", new FixedMetrics());
        d.layout(400, 300);
        d.paint(new DrawList(), -1, -1);
        return d;
    }

    private static void click(UiDocument d, UiElement e) {
        d.mousePressed(e.x() + 2, e.y() + 2, 0);
        d.mouseReleased(e.x() + 2, e.y() + 2, 0);
    }

    @Test
    void collectsTypedValuesByName() throws Exception {
        UiDocument d = doc();
        d.query("#name").setAttr("value", "Steve");
        Map<String, Object> want = new LinkedHashMap<>();
        want.put("name", "Steve");
        want.put("age", 20.0);
        want.put("news", false);
        want.put("theme", "dark");
        want.put("size", "m");
        want.put("color", "blue");
        assertEquals(want, d.formValues(d.query("#f")));
        assertTrue(d.query("#f").height() > d.query("#name").height() * 3, "form 은 column 처럼 세로로 쌓인다");
    }

    @Test
    void requiredBlocksSubmitAndMarksInvalid() throws Exception {
        UiDocument d = doc();
        click(d, d.query("#ok"));
        assertEquals(List.of(), sent, "이름이 비어 있으면 보내지 않는다");
        assertNotNull(d.query("textfield:invalid"));
        assertEquals(d.query("#name"), d.focusedElement(), "틀린 첫 칸에 포커스");
        for (char c : "Al".toCharArray()) d.charTyped(c);
        assertNull(d.query("textfield:invalid"), "고치면 바로 풀린다");
        d.keyPressed(UiKey.ENTER, false, false);                        // 폼 안 칸의 Enter 는 폼을 보낸다
        assertEquals(1, sent.size());
        assertEquals("Al", sent.get(0).get("name"));
    }

    /** HTML 처럼 {@code readonly} 칸은 {@code required} 검사에서 빠진다: 사용자가 채울 수 없는 칸이 보내기를 영영 막으면 안 된다(code-issues {@code 3.1-readonly}). */
    @Test
    void readonlyFieldIsSkippedByRequired() throws Exception {
        if (!UiActions.isRegistered("gt.save")) UiActions.register("gt.save", onSave);
        UiDocument d = UiDocument.parse("<screen><form id='f' onSubmit='gt.save'><textfield name='code' required='true' readonly='readonly' value=''/>"
                + "<textarea name='note' required='true' readonly='' value=''/><checkbox name='ok' checked='checked'/>"
                + "<button id='ok' type='submit' text='OK'/></form></screen>", new FixedMetrics());
        d.layout(300, 200);
        d.paint(new DrawList(), -1, -1);
        click(d, d.query("#ok"));
        assertNull(d.query(":invalid"));
        assertEquals(1, sent.size(), "readonly 칸이 비어 있어도 보낸다");
        assertEquals(true, sent.get(0).get("ok"), "checked=\"checked\" 는 켜짐");
        assertEquals("", sent.get(0).get("code"), "readonly 칸의 값도 보낸다(HTML 과 같다)");
    }

    /**
     * 한쪽 바인딩 {@code readonly="{locked}"}·{@code checked="{opt.on}"} 은 위젯처럼 값을 푼 뒤 읽는다(결정 D9, 풀리지 않으면 꺼짐 D11).
     * 전에는 날것의 {@code "{locked}"} 를 참으로 읽어, 위젯은 고칠 수 있는데 required 검사를 건너뛰어 빈 칸으로 보냈고 꺼진 체크 상자를 켜짐으로 보냈다.
     */
    @Test
    void boundReadonlyAndCheckedFollowTheData() throws Exception {
        if (!UiActions.isRegistered("gt.save")) UiActions.register("gt.save", onSave);
        for (Boolean locked : new Boolean[] {false, true, null}) {
            sent.clear();
            UiDocument d = UiDocument.parse("<screen><form id='f' onSubmit='gt.save'><textfield id='n' name='n' required='true' readonly='{locked}' value=''/>"
                    + "<checkbox name='c' checked='{opt.on}'/><button id='ok' type='submit' text='OK'/></form></screen>", new FixedMetrics());
            if (locked != null) {
                d.set("locked", locked);
                d.set("opt", Map.of("on", locked));
            }
            d.layout(300, 200);
            d.paint(new DrawList(), -1, -1);
            click(d, d.query("#ok"));
            String what = "locked=" + locked;
            if (Boolean.TRUE.equals(locked)) {
                assertEquals(1, sent.size(), what + ": readonly 칸은 required 에서 빠진다");
                assertEquals(true, sent.get(0).get("c"), what);
            } else {
                assertEquals(List.of(), sent, what + ": 고칠 수 있는 빈 칸은 보내기를 막는다");
                assertNotNull(d.query("textfield:invalid"), what);
                assertEquals(false, d.formValues(d.query("#f")).get("c"), what + ": 위젯이 꺼짐으로 그리는 체크 상자");
            }
        }
    }

    /**
     * {@code required} 도 {@code checked}·{@code readonly} 처럼 바인딩을 푼 값을 HTML 식으로 읽는다(결정 D9, {@link TagSpecs#HTML_FLAGS}).
     * 전에는 날것의 {@code "{need}"} 를 필수로 읽어 need=false 여도 빈 칸이 보내기를 막았다.
     */
    @Test
    void boundRequiredFollowsTheData() throws Exception {
        if (!UiActions.isRegistered("gt.save")) UiActions.register("gt.save", onSave);
        for (boolean need : new boolean[] {false, true}) {
            sent.clear();
            UiDocument d = UiDocument.parse("<screen><form id='f' onSubmit='gt.save'><select name='s' required='{need}' value=''/>"
                    + "<button id='ok' type='submit' text='OK'/></form></screen>", new FixedMetrics());
            d.set("need", need);
            d.layout(300, 200);
            d.paint(new DrawList(), -1, -1);
            click(d, d.query("#ok"));
            assertEquals(need ? 0 : 1, sent.size(), "need=" + need);
        }
    }

    @Test
    void resetRestoresInitialValues() throws Exception {
        UiDocument d = doc();
        d.query("#age").setAttr("value", "99");
        d.query("#dark").setAttr("checked", null);
        d.query("#name").setAttr("value", "x");
        click(d, d.query("#ok"));
        click(d, d.query("#undo"));
        assertEquals("20", d.query("#age").attr("value"));
        assertEquals("true", d.query("#dark").attr("checked"));
        assertEquals("", d.query("#name").attr("value"));
        assertNull(d.query(":invalid"));
    }

    @Test
    void resetWritesTwoWayDataBack() throws Exception {
        UiDocument d = UiDocument.parse("<screen><form id='f'><textfield id='t' name='t' value='{=draft}'/><button id='r' type='reset'/></form></screen>",
                new FixedMetrics());
        d.setScriptData("draft", "first");
        d.layout(300, 200);
        d.paint(new DrawList(), -1, -1);
        d.query("#t").setAttr("value", "changed");
        assertEquals("changed", d.data("draft"));
        click(d, d.query("#r"));
        assertEquals("first", d.data("draft"));
    }
}
