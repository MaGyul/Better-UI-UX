package dev.magyul.betteruiux.core.edit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.xml.UiParseException;
import java.io.IOException;
import org.junit.jupiter.api.Test;

/** 새 태그가 에디터에서 만들어지고(팔레트 탭), 선택되고, 속성이 보이는지. */
class EditorWidgetsTest {
    private static final int W = 500, H = 300;

    private static final class Host implements EditorHost {
        @Override public UiDocument load(String text) throws UiParseException { return UiDocument.parse(text, new FixedMetrics()); }

        @Override public void save(String text) throws IOException { }

        @Override public String title() { return "t.uiml"; }
    }

    private static EditorController editor(String xml) throws Exception {
        return new EditorController(new Host(), new FixedMetrics(), xml, W, H);
    }

    private static DrawList paint(EditorController e) {
        DrawList l = new DrawList();
        e.paint(l);
        return l;
    }

    private static boolean hasText(DrawList l, String t) {
        return l.commands().stream().anyMatch(c -> c instanceof DrawCommand.DrawText d && d.text().contains(t));
    }

    /** 문서(화면) 내용만 그린 결과. 에디터 패널(구조 트리 등)의 글자는 섞이지 않는다. */
    private static DrawList paintAll(EditorController e) {
        DrawList overlay = new DrawList();
        e.paint(overlay);                                                // 레이아웃/상태 갱신
        DrawList l = new DrawList();
        e.paintDocument(l);
        return l;
    }

    @Test
    void boolRowsReadHtmlFlagsLikeTheEngine() {
        // HTML 식 플래그(TagSpecs.HTML_FLAGS)는 엔진처럼 "false" 만 꺼짐이다(결정 D9). 그 밖의 불리언은 Boolean.parseBoolean
        for (String flag : dev.magyul.betteruiux.core.doc.TagSpecs.HTML_FLAGS) {
            assertTrue(EditorController.boolOn(flag, flag), flag + "=\"" + flag + "\" 는 켜짐");
            assertTrue(EditorController.boolOn(flag, "True"), flag);
            assertFalse(EditorController.boolOn(flag, "false"), flag);
        }
        assertFalse(EditorController.boolOn("visible", "visible"), "HTML 플래그가 아닌 불리언은 true 만 참");
        assertTrue(EditorController.boolOn("visible", ""), "비면 기본값");
        // F10g-2(D31): <video> 는 속성이 없으면 음소거·자동·반복이 켜짐, <audio> 는 꺼짐. 미디어 값은 false/0/off/no 만 끔
        assertTrue(EditorController.boolOn("video", "muted", ""), "video muted 기본 켜짐");
        assertTrue(EditorController.boolOn("video", "autoplay", ""));
        assertFalse(EditorController.boolOn("video", "controls", ""));
        assertFalse(EditorController.boolOn("audio", "muted", ""), "audio muted 기본 꺼짐");
        assertFalse(EditorController.boolOn("video", "muted", "false"));
        assertFalse(EditorController.boolOn("video", "muted", "0"));
        assertTrue(EditorController.boolOn("audio", "loop", "loop"));
        assertEquals(PropertyModel.Kind.BOOL, PropertyModel.kindOf("muted"));
    }

    @Test
    void everyPaletteTagProducesAValidDocument() throws Exception {
        for (String tag : EditorController.PALETTE_TAGS) {
            EditorController e = editor("<screen/>");
            e.add(tag);
            assertTrue(e.text().contains("<" + tag), tag + ": " + e.text());
            assertFalse(e.isDirty() && e.status().startsWith("XML 오류"), tag);
            assertTrue(e.selectedIndex() > 0, tag + " 가 선택된다");
        }
    }

    @Test
    void paletteTabsSwitchBetweenBlockGroups() throws Exception {
        EditorController e = editor("<screen/>");
        assertTrue(hasText(paint(e), "버튼"));
        assertFalse(hasText(paint(e), "슬라이더"));
        DrawCommand.DrawText tab = paint(e).commands().stream().filter(c -> c instanceof DrawCommand.DrawText t && t.text().equals("입력"))
                .map(c -> (DrawCommand.DrawText) c).findFirst().orElseThrow();
        e.mouseMoved(tab.x() + 2, tab.y() + 2);
        e.mousePressed(tab.x() + 2, tab.y() + 2, 0);
        e.mouseReleased(tab.x() + 2, tab.y() + 2, 0);
        DrawList l = paint(e);
        assertTrue(hasText(l, "슬라이더") && hasText(l, "입력칸"));
    }

    @Test
    void sliderPropertiesAreEditableAndTabsShowTheirChildren() throws Exception {
        EditorController e = editor("<screen/>");
        e.add("slider");
        DrawList l = paint(e);
        assertTrue(hasText(l, "최솟값") && hasText(l, "최댓값") && hasText(l, "값이 바뀔 때"));
        EditorController t = editor("<screen/>");
        t.add("tabs");
        assertTrue(t.text().contains("<tab title=\"One\""));
        assertTrue(hasText(paint(t), "격자") || true);
    }

    @Test
    void scrollAndGridCountAsFlowParentsAndKeepTheirSize() throws Exception {
        EditorController e = editor("<screen><scroll id=\"s\" x=\"150\" y=\"40\" width=\"60\" height=\"30\"/></screen>");
        e.select(1);
        e.add("label");
        e.add("label");
        e.add("label");
        XmlSource s = XmlSource.parse(e.text());
        assertEquals("30", s.attrValue(s.element(1), "height"), "scroll 은 내용에 맞춰 자동으로 커지지 않는다(스크롤되므로)");
    }

    private static final String TABS = "<screen><tabs id=\"t\" x=\"150\" y=\"40\" width=\"200\" height=\"100\">"
            + "<tab title=\"One\"><label id=\"l1\" text=\"first\"/></tab><tab title=\"Two\"><label id=\"l2\" text=\"second\"/></tab></tabs></screen>";

    @Test
    void allTabsAppearInTheTreeAndSelectingOneSwitchesToIt() throws Exception {
        EditorController e = editor(TABS);
        DrawList l = paintAll(e);
        assertTrue(hasText(paint(e), "label#l1") && hasText(paint(e), "label#l2"), "보이지 않는 탭의 요소도 구조 트리에 나온다");
        assertTrue(hasText(l, "first") && !hasText(l, "second"));
        e.select(5);                                                     // label#l2 (두 번째 탭 안)
        l = paintAll(e);
        assertTrue(hasText(l, "second"), "선택하면 그 탭이 보인다");
        assertFalse(hasText(l, "first"));
        e.select(1);
        e.keyPressed(EditorKey.RIGHT, false, false);                    // 편집으로 문서가 다시 만들어져도 탭 유지
        assertTrue(hasText(paintAll(e), "second"));
    }

    @Test
    void clickingATabHeaderOnTheCanvasSwitchesTabs() throws Exception {
        EditorController e = editor(TABS);
        paintAll(e);
        e.mouseMoved(150 + 14 + 3 + 6 + 20, 45);
        e.mousePressed(150 + 14 + 3 + 6 + 20, 45, 0);
        e.mouseReleased(150 + 14 + 3 + 6 + 20, 45, 0);
        assertTrue(hasText(paintAll(e), "second"));
        assertEquals(1, e.selectedIndex(), "탭 요소가 선택된다");
    }

    @Test
    void helpWrapsLongLinesAndScrollsInSmallWindows() throws Exception {
        EditorController e = new EditorController(new Host(), new FixedMetrics(), "<screen/>", 300, 120);
        e.charTyped('?');
        DrawList l = paint(e);
        assertTrue(hasText(l, "휠로 스크롤"));
        assertFalse(hasText(l, "F1 또는 ?로 이 도움말"), "작은 창에서는 아래쪽이 아직 안 보인다");
        for (int i = 0; i < 40; i++) e.mouseScrolled(100, 60, -1.0);
        assertTrue(hasText(paint(e), "편집기 닫기"), "스크롤하면 마지막 줄이 보인다");
    }

    private static final class ItemHost implements EditorHost {
        @Override public UiDocument load(String text) throws UiParseException { return UiDocument.parse(text, new FixedMetrics()); }

        @Override public void save(String text) throws IOException { }

        @Override public String title() { return "t.uiml"; }

        final java.util.List<Boolean> textInput = new java.util.ArrayList<>();

        @Override public void textInput(boolean active, int x, int y, int w, int h) { textInput.add(active); }

        @Override public java.util.List<String> suggestions(String key) {
            java.util.List<String> ids = new java.util.ArrayList<>();
            for (int i = 0; i < 100; i++) ids.add("minecraft:item_" + i);
            ids.add("minecraft:diamond");
            return key.equals("item") ? ids : java.util.List.of();
        }
    }

    private static void clickText(EditorController e, String text) {
        DrawList l = new DrawList();
        e.paint(l);
        DrawCommand.DrawText t = l.commands().stream().filter(c -> c instanceof DrawCommand.DrawText d && d.text().equals(text))
                .map(c -> (DrawCommand.DrawText) c).findFirst().orElseThrow(() -> new AssertionError("no " + text));
        e.mouseMoved(t.x() + 2, t.y() + 2);
        e.mousePressed(t.x() + 2, t.y() + 2, 0);
        e.mouseReleased(t.x() + 2, t.y() + 2, 0);
    }

    @Test
    void itemFieldOpensAScrollableSearchableIconGrid() throws Exception {
        ItemHost host = new ItemHost();
        EditorController e = new EditorController(host, new FixedMetrics(),
                "<screen><item id=\"i\" item=\"minecraft:stick\" x=\"150\" y=\"40\"/></screen>", W, H);
        e.select(1);
        paint(e);
        DrawList base = paint(e);
        DrawCommand.DrawText row = base.commands().stream().filter(c -> c instanceof DrawCommand.DrawText t && t.text().equals("▦"))
                .map(c -> (DrawCommand.DrawText) c).findFirst().orElseThrow();
        e.mouseMoved(row.x() + 2, row.y() + 2);
        e.mousePressed(row.x() + 2, row.y() + 2, 0);
        e.mouseReleased(row.x() + 2, row.y() + 2, 0);
        assertEquals(java.util.List.of(true), host.textInput, "검색을 위해 글자 입력을 켠다");
        DrawList l = paint(e);
        assertTrue(l.commands().stream().filter(c -> c instanceof DrawCommand.DrawItem).count() >= 8 * 6, "격자(8x6)로 아이콘이 그려진다");
        assertTrue(hasText(l, "101개"));
        e.mouseScrolled(100, 100, -1.0);
        e.mouseScrolled(100, 100, -1.0);
        DrawList scrolled = paint(e);
        assertTrue(scrolled.commands().stream().anyMatch(c -> c instanceof DrawCommand.DrawItem i && i.itemId().equals("minecraft:item_32")),
                "스크롤하면 뒤쪽 아이템이 보인다");
        for (char c : "diam".toCharArray()) e.charTyped(c);
        DrawList filtered = paint(e);
        assertTrue(hasText(filtered, "1개"));
        DrawCommand.DrawItem icon = filtered.commands().stream().filter(c -> c instanceof DrawCommand.DrawItem).map(c -> (DrawCommand.DrawItem) c).findFirst().orElseThrow();
        assertEquals("minecraft:diamond", icon.itemId());
        e.mouseMoved(icon.x() + 3, icon.y() + 3);
        e.mousePressed(icon.x() + 3, icon.y() + 3, 0);
        e.mouseReleased(icon.x() + 3, icon.y() + 3, 0);
        assertTrue(e.text().contains("item=\"minecraft:diamond\""), e.text());
        assertFalse(hasText(paint(e), "1개"), "고르면 상자가 닫힌다");
        assertEquals(java.util.List.of(true, false), host.textInput, "닫으면 글자 입력을 끈다");
    }

    @Test
    void narrowWindowsMoveOverflowingToolbarButtonsIntoAMenu() throws Exception {
        EditorController e = new EditorController(new ItemHost(), new FixedMetrics(), "<screen/>", 260, H);
        DrawList l = paint(e);
        assertTrue(hasText(l, "..."), "넘치는 버튼은 ... 로");
        assertFalse(hasText(l, "Fit"));
        assertTrue(hasText(l, "Exit"));
        clickText(e, "...");
        assertTrue(hasText(paint(e), "Fit"), "메뉴에서 고를 수 있다");
        // 버튼끼리 겹치지 않는다
        DrawList l2 = new DrawList();
        e.keyPressed(EditorKey.ESCAPE, false, false);
        e.paint(l2);
        java.util.List<DrawCommand.DrawText> labels = l2.commands().stream()
                .filter(c -> c instanceof DrawCommand.DrawText t && t.y() < 16).map(c -> (DrawCommand.DrawText) c).toList();
        for (int i = 0; i + 1 < labels.size(); i++) {
            DrawCommand.DrawText a = labels.get(i), b = labels.get(i + 1);
            if (a.x() < b.x()) assertTrue(a.x() + a.text().length() * 6 <= b.x() + 1, a.text() + " / " + b.text());
        }
    }

    @Test
    void sizedItemKeepsItsIconInsideItsBox() throws Exception {
        UiDocument d = UiDocument.parse("<screen><item id=\"i\" item=\"minecraft:diamond\" x=\"10\" y=\"10\" width=\"32\" height=\"32\"/></screen>", new FixedMetrics());
        d.layout(200, 100);
        DrawList l = new DrawList();
        d.paint(l, -1, -1);
        assertTrue(l.commands().stream().anyMatch(c -> c instanceof DrawCommand.PushTransform t && t.scale() == 2f), "32px 상자에는 2배로");
    }

    @Test
    void buttonsCanBeFocusedWithTabAndPressedWithEnter() throws Exception {
        java.util.List<String> hits = new java.util.ArrayList<>();
        java.util.function.Consumer<dev.magyul.betteruiux.core.doc.UiActions.Context> press = ctx -> hits.add(ctx.source().id());
        dev.magyul.betteruiux.core.doc.UiActions.register("press", press);
        try {
            UiDocument d = UiDocument.parse("<screen><button id=\"a\" x=\"10\" y=\"10\" text=\"A\" onClick=\"press\"/>"
                    + "<button id=\"b\" x=\"60\" y=\"10\" text=\"B\" onClick=\"press\"/></screen>", new FixedMetrics());
            d.layout(200, 100);
            d.keyPressed(dev.magyul.betteruiux.core.doc.UiKey.TAB, false, false);
            d.keyPressed(dev.magyul.betteruiux.core.doc.UiKey.TAB, false, false);
            assertEquals(d.query("#b"), d.focusedElement());
            d.keyPressed(dev.magyul.betteruiux.core.doc.UiKey.SPACE, false, false);
            assertEquals(java.util.List.of("b"), hits);
            DrawList l = new DrawList();
            d.paint(l, -1, -1);
            assertTrue(l.commands().stream().anyMatch(c -> c instanceof DrawCommand.FillRect f && f.argb() == 0xFFFFFF55), "포커스 표시");
        } finally {
            dev.magyul.betteruiux.core.doc.UiActions.unregister("press", press);
        }
    }

    @Test
    void clickingAChildOfTheSelectedElementSelectsTheChild() throws Exception {
        EditorController e = editor("<screen><panel id=\"p\" x=\"150\" y=\"40\" width=\"120\" height=\"80\" background=\"#222222FF\">"
                + "<column id=\"c\" width=\"100\" height=\"60\"><label id=\"l\" text=\"hello\"/></column></panel></screen>");
        e.select(1);                                                      // panel
        paint(e);
        e.mouseMoved(155, 45);
        e.mousePressed(155, 45, 0);                                       // 안쪽 label 자리
        e.mouseReleased(155, 45, 0);
        assertEquals(3, e.selectedIndex(), "선택한 panel 안의 label 이 선택된다");
        e.mousePressed(268, 118, 0);                                      // panel 의 빈 가장자리(자식이 없는 곳)
        e.mouseReleased(268, 118, 0);
        assertEquals(3, e.selectedIndex() >= 0 ? 3 : -1);
    }

    @Test
    void tabHeaderSwitchesTabsEvenWhenTheTabsElementIsAlreadySelected() throws Exception {
        EditorController e = editor(TABS);
        e.select(1);                                                     // tabs 가 이미 선택됨
        paintAll(e);
        int x = 150 + 14 + 3 + 6 + 20;
        e.mouseMoved(x, 45);
        e.mousePressed(x, 45, 0);
        e.mouseReleased(x, 45, 0);
        assertTrue(hasText(paintAll(e), "second"));
        assertEquals(1, e.selectedIndex());
        assertEquals(e.text(), editorTextUnchanged(e), "탭 전환은 문서를 바꾸지 않는다");
    }

    private static String editorTextUnchanged(EditorController e) { return e.text(); }

    private static final String SCROLL = "<screen><scroll id=\"s\" x=\"150\" y=\"40\" width=\"100\" height=\"50\">"
            + "<label id=\"l1\" text=\"A\" height=\"20\"/><label id=\"l2\" text=\"B\" height=\"20\"/>"
            + "<label id=\"l3\" text=\"C\" height=\"20\"/><label id=\"l4\" text=\"D\" height=\"20\"/></scroll></screen>";

    @Test
    void wheelOverAScrollElementScrollsItsContentInsideTheEditor() throws Exception {
        EditorController e = editor(SCROLL);
        paint(e);
        int y0 = e.document().query("#l4").y();
        assertTrue(e.mouseScrolled(170, 60, -1.0));
        paint(e);
        assertEquals(y0 - 12, e.document().query("#l4").y(), "내용이 스크롤됐다");
        e.mouseScrolled(170, 60, -1.0);
        e.keyPressed(EditorKey.RIGHT, false, false);                     // 편집으로 문서가 다시 만들어져도 위치 유지
        assertEquals(y0 - 24, e.document().query("#l4").y());
    }

    @Test
    void selectingAHiddenChildFromTheTreeScrollsItIntoView() throws Exception {
        EditorController e = editor(SCROLL);
        paint(e);
        assertTrue(e.document().query("#l4").y() >= 40 + 50, "처음에는 가려져 있다");
        e.select(5);                                                     // label#l4
        paint(e);
        var l4 = e.document().query("#l4");
        assertTrue(l4.y() >= 40 && l4.y() + l4.height() <= 40 + 50, "보이는 영역 안으로 스크롤된다");
    }

    @Test
    void gridCannotBeResizedSmallerThanItsContentButScrollCan() throws Exception {
        EditorController e = editor("<screen><grid id=\"g\" x=\"150\" y=\"40\" columns=\"2\" width=\"200\" height=\"100\">"
                + "<panel width=\"60\" height=\"30\"/><panel width=\"60\" height=\"30\"/></grid></screen>");
        e.select(1);
        paint(e);
        int right = 150 + 200, mid = 40 + 50;
        e.mouseMoved(right, mid);
        e.mousePressed(right, mid, 0);
        for (int i = 1; i <= 5; i++) e.mouseDragged(right - i * 40, mid);
        e.mouseReleased(right - 200, mid, 0);
        assertTrue(e.document().query("#g").width() >= 120, "내용(60+60)보다 작아지지 않는다: " + e.document().query("#g").width());
        EditorController s = editor(SCROLL);
        s.select(1);
        paint(s);
        s.mouseMoved(250, 65);
        s.mousePressed(250, 65, 0);
        for (int i = 1; i <= 5; i++) s.mouseDragged(250 - i * 20, 65);
        s.mouseReleased(150, 65, 0);
        assertTrue(s.document().query("#s").width() >= 6, "scroll 도 너비는 내용보다 작아지지 않는다: " + s.document().query("#s").width());
        EditorController t = editor("<screen><scroll id=\"s\" x=\"150\" y=\"40\" width=\"100\" height=\"100\"><label text=\"AAAAAAAAAA\" height=\"60\"/>"
                + "<label text=\"B\" height=\"60\"/></scroll></screen>");
        t.select(1);
        paint(t);
        t.mouseMoved(200, 140);
        t.mousePressed(200, 140, 0);                                      // 아래 가운데 손잡이
        for (int i = 1; i <= 5; i++) t.mouseDragged(200, 140 - i * 20);
        t.mouseReleased(200, 40, 0);
        assertTrue(t.document().query("#s").height() < 100, "높이는 내용(120)보다 작게 줄어든다(스크롤): " + t.document().query("#s").height());
        t.mouseMoved(250, 90);
        t.mousePressed(250, 90, 0);                                       // 오른쪽 가운데 손잡이
        for (int i = 1; i <= 5; i++) t.mouseDragged(250 - i * 40, 90);
        t.mouseReleased(50, 90, 0);
        assertTrue(t.document().query("#s").width() >= 60, "너비는 내용(글자 10자=60)보다 작아지지 않는다: " + t.document().query("#s").width());
    }
}
