package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.diag.UiDiagnostic;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.script.Json;
import dev.magyul.betteruiux.core.xml.UiNode;
import dev.magyul.betteruiux.core.xml.UiParser;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/** 글자 안 식·필터, class:/style: 바인딩, 양방향 {=경로}. */
class AttrBindingTest {
    private static UiDocument doc(String body) throws Exception {
        UiDocument d = UiDocument.parse("<screen>" + body + "</screen>", new FixedMetrics());
        d.layout(300, 200);
        return d;
    }

    private static String text(UiDocument d, String id) {
        d.layout(300, 200);
        return d.interpolate(d.query("#" + id).attr("text"));
    }

    @Test
    void expressionsAndFiltersInText() throws Exception {
        UiDocument d = doc("<label id='a' text='{hp / maxHp * 100 | round}% {name | upper} {coins | number} {ratio | percent:1} {t | clock}'/>"
                + "<label id='b' text='{missing | default:\"-\"} {x + y} {1 + 2} {tags | join:\" / \"} {pi | round:2} {pi | fixed:3}'/>");
        d.bind("hp", () -> 7);
        d.bind("maxHp", () -> 20);
        d.setScriptData("name", "steve");
        d.setScriptData("coins", 1234567.0);
        d.setScriptData("ratio", 0.4567);
        d.setScriptData("t", 18000.0);
        d.setScriptData("tags", List.of("a", "b"));
        d.setScriptData("pi", Math.PI);
        assertEquals("35% STEVE 1,234,567 45.7% 00:00", text(d, "a"));
        assertEquals("{missing | default:\"-\"} {x + y} {1 + 2} a / b 3.14 3.142", text(d, "b"),
                "알려진 경로가 하나도 없는 식은 원문 그대로");
        d.setScriptData("missing", null);
        assertTrue(text(d, "b").startsWith("- "), "앞 이름이 있으면 null 이라도 계산한다");
    }

    @Test
    void classBindingTogglesOnlyItsOwnClass() throws Exception {
        UiDocument d = doc("<label id='a' class='row' class:low='hp &lt; 6' class.crit='{hp} &lt;= 2' text='x'/>");   // 두 표기 모두
        AtomicReference<Object> hp = new AtomicReference<>(10);
        d.bind("hp", hp::get);
        d.layout(300, 200);
        assertEquals("row", d.query("#a").attr("class"));
        hp.set(5);
        d.layout(300, 200);
        assertEquals("row low", d.query("#a").attr("class"));
        assertNotNull(d.query(".low"), "선택자가 보통 클래스처럼 맞는다");
        d.query("#a").addClass("picked");                      // 스크립트가 붙인 클래스는 그대로
        hp.set(1);
        d.layout(300, 200);
        assertEquals("row low picked crit", d.query("#a").attr("class"));
        hp.set(9);
        d.layout(300, 200);
        assertEquals("row picked", d.query("#a").attr("class"));
    }

    @Test
    void badClassExpressionWarnsWithTheAttributeAsWritten() throws Exception {
        // 경고는 작성자가 쓴 표기를 보인다: 표준인 점 표기(D25)를 쓴 문서에 전에는 늘 'class:bad' 로 적었다
        UiDocument d = doc("<label id='a' class.bad='a &lt;' class:old='b &gt;' text='x'/>");
        d.layout(300, 200);
        List<String> w = d.warnings();
        assertTrue(w.contains(dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.doc.directive_bad_expr", "label", "class.bad", "a <", "?")), w.toString());
        assertTrue(w.contains(dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.doc.directive_bad_expr", "label", "class:old", "b >", "?")), w.toString());
    }

    @Test
    void styleBindingSetsInlineStyle() throws Exception {
        UiDocument d = doc("<panel id='bar' style:width='{xp}%' style:background='{color}'/>");
        d.setScriptData("xp", 40.0);
        d.layout(300, 200);
        assertTrue(d.query("#bar").attr("style").contains("width: 40%"), d.query("#bar").attr("style"));
        d.setScriptData("color", "#FF0000");
        d.layout(300, 200);
        assertTrue(d.query("#bar").attr("style").contains("background: #FF0000"), d.query("#bar").attr("style"));
    }

    /** code-issues 8.10-3: 스크립트 데이터가 style 바인딩으로 넣는 이미지 주소도 스크립트의 스타일 검사를 지난다. */
    @Test
    void styleBindingRejectsUnsafeImagesFromScriptData() throws Exception {
        UiDocument d = doc("<panel id='p' style.background-image='{bg}'/>");
        d.setScriptData("bg", "url(file:../../secret.png)");
        d.layout(300, 200);
        String style = d.query("#p").attr("style");
        assertTrue(style == null || !style.contains("secret"), "file: 주소는 쓰지 않는다: " + style);
        assertTrue(d.warnings().stream().anyMatch(w -> w.contains("secret.png")), d.warnings().toString());
        d.setScriptData("bg", "url(minecraft:textures/block/dirt.png)");
        d.layout(300, 200);
        assertTrue(d.query("#p").attr("style").contains("dirt.png"), "텍스처 id 는 된다: " + d.query("#p").attr("style"));
    }

    @Test
    void setStyleKeepsImportantOnOtherInlineDeclarations() throws Exception {
        // code-issues 8.12-2: 다른 속성을 써도 인라인의 !important 가 남는다
        UiDocument d = doc("<panel id='p' style='color: red !important; width: 10px'/>");
        d.query("#p").setStyle("height", "5px");
        String style = d.query("#p").attr("style");
        assertTrue(style.contains("color: red !important"), style);
        assertTrue(style.contains("height: 5px"), style);
    }

    @Test
    void twoWayBindingFollowsDataAndWritesBack() throws Exception {
        UiDocument d = doc("<textfield id='name' value='{=draft}'/><checkbox id='snd' checked='{=opt.sound}'/><slider id='vol' value='{=vol}'/>");
        UiElement name = d.query("#name");
        assertEquals("draft", name.attr("bind:value"), "양방향 표기는 bind: 속성으로 바뀐다");
        assertNull(name.attr("value"), "데이터가 없으면 위젯 기본값");
        d.setScriptData("draft", "Steve");
        d.setScriptData("opt", Map.of("sound", true));
        d.layout(300, 200);
        assertEquals("Steve", name.attr("value"));
        assertEquals("true", d.query("#snd").attr("checked"));
        assertNotNull(d.query("checkbox:checked"), ":checked 가 실제 값으로 맞는다");

        name.setAttr("value", "Alex");                           // 위젯이 사용자의 입력을 쓴다
        d.query("#snd").setAttr("checked", null);
        d.query("#vol").setAttr("value", "0.25");
        assertEquals("Alex", d.data("draft"));
        assertEquals(false, d.data("opt.sound"), "객체 안의 자리도 새 값으로 바꾼다");
        assertEquals(0.25, d.data("vol"), "slider 값은 수");
        d.layout(300, 200);
        assertEquals("Alex", name.attr("value"));
    }

    @Test
    void twoWayInsideForWritesIntoTheItem() throws Exception {
        UiDocument d = doc("<column><for each='rows' as='r' key='r.id'><textfield class='f' value='{=r.name}'/></for></column>");
        d.setScriptData("rows", Json.parse("[{\"id\":1,\"name\":\"a\"},{\"id\":2,\"name\":\"b\"}]"));
        d.layout(300, 200);
        List<UiElement> f = d.queryAll(".f");
        assertEquals("b", f.get(1).attr("value"));
        f.get(1).setAttr("value", "B!");
        assertEquals("B!", d.data("rows.1.name"));
        assertEquals("a", d.data("rows.0.name"));
    }

    @Test
    void javaBindingsAreReadOnly() throws Exception {
        UiDocument d = doc("<textfield id='n' value='{=player.name}'/>");
        d.bind("player.name", () -> "Steve");
        d.layout(300, 200);
        assertEquals("Steve", d.query("#n").attr("value"));
        d.query("#n").setAttr("value", "hack");
        assertEquals("Steve", d.data("player.name"));
        assertTrue(d.warnings().stream().anyMatch(w -> w.contains("player.name")), d.warnings().toString());
    }

    @Test
    void prefixedAttributesParseAndValidate() throws Exception {
        String xml = "<screen xmlns:xsi='http://www.w3.org/2001/XMLSchema-instance' xsi:noNamespaceSchemaLocation='uiml.xsd'>"
                + "<label class:on='a' style:width='{w}' style:widht='3' text='{n | uper}'/></screen>";
        UiNode root = UiParser.parse(xml);
        assertEquals("uiml.xsd", root.attr("xsi:noNamespaceSchemaLocation"));
        assertEquals("a", root.children().get(0).attr("class:on"));
        List<UiDiagnostic> out = new ArrayList<>();
        UiValidator.validate(root, "t.uiml", xml, out);
        List<String> m = out.stream().map(UiDiagnostic::message).toList();
        assertEquals(List.of("<label>의 속성 'class:on': XML 도구(XSD, IDE)는 여기의 ':'를 선언되지 않은 네임스페이스 접두사로 보고 거부합니다. 같은 뜻인 'class.on'(으)로 쓰세요",
                "<label>의 속성 'style:width': XML 도구(XSD, IDE)는 여기의 ':'를 선언되지 않은 네임스페이스 접두사로 보고 거부합니다. 같은 뜻인 'style.width'(으)로 쓰세요",
                "<label>에 알 수 없는 속성 'style:widht' ('style.width'을(를) 말씀하신 건가요?)", "알 수 없는 필터 'uper' ('upper'을(를) 말씀하신 건가요?)"), m);   // 콜론 표기는 받되 점 표기를 권한다(결정 D25)
    }
}
