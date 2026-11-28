package dev.magyul.betteruiux.core.edit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.edit.PropertyModel.Kind;
import dev.magyul.betteruiux.core.edit.PropertyModel.PropRow;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.layout.LayoutBox;
import dev.magyul.betteruiux.core.script.Json;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 에디터와 {@code <for>}: 펼친 줄은 틀의 원문 값을 보여 주고, 구조 트리에는 한 번만 나온다. 태그 설명의 값 종류를 쓴다. */
class EditorDirectivesTest {
    private static final String XML = "<screen><column id='c'><for each='xs' as='x'><label class='row' text='{x.name}'/></for></column>"
            + "<mc-viewer id='v' light='flat'/></screen>";

    private static UiDocument doc() throws Exception {
        UiDocument d = UiDocument.parse(XML, new FixedMetrics());
        d.setScriptData("xs", Json.parse("[{\"name\":\"a\"},{\"name\":\"b\"},{\"name\":\"c\"}]"));
        d.layout(300, 200);
        return d;
    }

    private static PropRow row(List<PropRow> rows, String key) {
        return rows.stream().filter(r -> r.key().equals(key)).findFirst().orElse(null);
    }

    @Test
    void generatedRowsShowTheTemplateSource() throws Exception {
        UiDocument d = doc();
        LayoutBox second = d.findById("c").children.get(1);                  // 둘째 줄의 상자
        assertNotNull(second);
        XmlSource src = XmlSource.parse(XML);
        List<PropRow> rows = PropertyModel.rows(second, src.element(second.node.sourceIndex()), src);
        assertEquals("{x.name}", row(rows, "text").value(), "내부 별칭({__uiux…}) 대신 원문");
        assertEquals("row", row(rows, "class").value());
        assertTrue(rows.stream().anyMatch(r -> r.value().contains(dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.editor.prop.generated_hint"))));
    }

    @Test
    void outlinerListsTheTemplateOnce() throws Exception {
        UiDocument d = doc();
        LayoutBox column = d.findById("c");
        assertEquals(3, column.children.size(), "화면에는 세 줄");
        assertEquals(1, LayoutQueries.displayChildren(column).size(), "구조 트리에는 틀 하나");
    }

    @Test
    void attributeKindsComeFromTagSpecs() throws Exception {
        UiDocument d = doc();
        List<PropRow> rows = PropertyModel.rows(d.findById("v"), null, null);
        PropRow light = row(rows, "light");
        assertEquals(Kind.ENUM, light.kind());
        assertEquals(List.of("3d", "flat", "entity"), light.options());
    }
}
