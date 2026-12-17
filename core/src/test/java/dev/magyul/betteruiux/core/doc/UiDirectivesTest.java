package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.script.Json;
import dev.magyul.betteruiux.core.xml.UiNode;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/** {@code <for>} / {@code <if>}: 펼치기, 다시 펼치기, key 재사용, 중첩, 선택자, 경고. */
class UiDirectivesTest {
    private static UiDocument doc(String body) throws Exception {
        UiDocument d = UiDocument.parse("<screen>" + body + "</screen>", new FixedMetrics());
        d.layout(300, 200);
        return d;
    }

    /** 문서 순서대로 label 의 보이는 글자. */
    private static List<String> labels(UiDocument d) {
        d.layout(300, 200);
        List<String> out = new ArrayList<>();
        for (UiElement e : d.queryAll("label")) out.add(d.interpolate(e.attr("text")));
        return out;
    }

    private static void data(UiDocument d, String name, String json) {
        d.setScriptData(name, Json.parse(json));
    }

    @Test
    void forRepeatsTemplateWithItemAndIndex() throws Exception {
        UiDocument d = doc("<column id='c'><label text='head'/>"
                + "<for each='{quests}' as='q' index='i'><label text='{i}. {q.name} ({q.progress}%)'/></for>"
                + "<label text='tail'/></column>");
        assertEquals(List.of("head", "tail"), labels(d), "데이터가 없으면 비어 있다");
        data(d, "quests", "[{\"name\":\"나무\",\"progress\":40},{\"name\":\"돌\",\"progress\":10}]");
        assertEquals(List.of("head", "0. 나무 (40%)", "1. 돌 (10%)", "tail"), labels(d));
        UiElement second = d.queryAll("label").get(2);
        assertTrue(second.width() > 0 && second.height() > 0, "펼친 요소가 배치된다");
    }

    @Test
    void fieldChangesDoNotRebuildNodes() throws Exception {
        UiDocument d = doc("<column><for each='quests' as='q'><label text='{q.name}'/></for></column>");
        data(d, "quests", "[{\"name\":\"a\"},{\"name\":\"b\"}]");
        labels(d);
        UiNode first = d.queryAll("label").get(0).node();
        data(d, "quests", "[{\"name\":\"A\"},{\"name\":\"b\"}]");
        assertEquals(List.of("A", "b"), labels(d));
        assertSame(first, d.queryAll("label").get(0).node(), "개수가 같으면 노드를 그대로 쓴다");
    }

    @Test
    void keyedItemsKeepTheirNodesWhenReorderedOrRemoved() throws Exception {
        UiDocument d = doc("<column><for each='items' as='it' index='n' key='it.id'><textfield text='{n}:{it.name}'/></for></column>");
        data(d, "items", "[{\"id\":1,\"name\":\"a\"},{\"id\":2,\"name\":\"b\"},{\"id\":3,\"name\":\"c\"}]");
        d.layout(300, 200);
        UiNode b = d.queryAll("textfield").get(1).node();
        b.attributes().put("value", "입력 중");                     // 사용자가 입력한 값(속성에 저장된다)
        data(d, "items", "[{\"id\":3,\"name\":\"c\"},{\"id\":2,\"name\":\"b\"}]");
        d.layout(300, 200);
        List<UiElement> now = d.queryAll("textfield");
        assertEquals(2, now.size());
        assertSame(b, now.get(1).node(), "key 가 같은 항목은 같은 노드");
        assertEquals("입력 중", now.get(1).attr("value"));
        assertEquals("0:c", d.interpolate(now.get(0).attr("text")), "옮겨진 항목의 번호와 값이 새 자리를 따른다");
        assertEquals("1:b", d.interpolate(now.get(1).attr("text")));
    }

    @Test
    void forEmptyShowsWhenTheListIsEmpty() throws Exception {
        UiDocument d = doc("<column><for each='xs'><label text='{item}'/></for><for-empty><label text='없음'/></for-empty></column>");
        data(d, "xs", "[]");
        assertEquals(List.of("없음"), labels(d));
        data(d, "xs", "[\"a\",\"b\"]");
        assertEquals(List.of("a", "b"), labels(d), "기본 변수 이름은 item");
        data(d, "xs", "[]");
        assertEquals(List.of("없음"), labels(d));
    }

    @Test
    void ifChainFollowsJavaBindings() throws Exception {
        UiDocument d = doc("<column><if test='hp < 6'><label text='위험 {hp}'/></if>"
                + "<else-if test='{hp} < 15'><label text='보통'/></else-if><else><label text='튼튼'/></else></column>");
        AtomicReference<Object> hp = new AtomicReference<>(20);
        d.bind("hp", hp::get);
        assertEquals(List.of("튼튼"), labels(d));
        hp.set(10);
        assertEquals(List.of("보통"), labels(d));
        hp.set(3);
        assertEquals(List.of("위험 3"), labels(d));
    }

    @Test
    void expressionAttributesMayUseRawLessThanAndAmpersand() throws Exception {
        UiNode root = dev.magyul.betteruiux.core.xml.UiParser.parse(
                "<screen><if test=\"a && b < 2 &amp;&amp; c\"/><label text='x &lt; y'/><for each='xs' key=\"k < 1\"/></screen>");
        assertEquals("a && b < 2 && c", root.children().get(0).attr("test"), "이미 엔티티로 쓴 것은 그대로 풀린다");
        assertEquals("k < 1", root.children().get(2).attr("key"));
    }

    @Test
    void nestedLoopsAndConditionsUseTheirOwnScopes() throws Exception {
        UiDocument d = doc("<column><for each='groups' as='g'>"
                + "<label text='[{g.title}]'/>"
                + "<for each='g.items' as='x'><if test='x.on'><label text='{g.title}/{x.name}'/></if></for>"
                + "</for></column>");
        data(d, "groups", "[{\"title\":\"A\",\"items\":[{\"name\":\"a1\",\"on\":true},{\"name\":\"a2\",\"on\":false}]},"
                + "{\"title\":\"B\",\"items\":[{\"name\":\"b1\",\"on\":true}]}]");
        assertEquals(List.of("[A]", "A/a1", "[B]", "B/b1"), labels(d));
        data(d, "groups", "[{\"title\":\"B\",\"items\":[{\"name\":\"b1\",\"on\":true}]}]");
        assertEquals(List.of("[B]", "B/b1"), labels(d));
    }

    @Test
    void shadowedLoopVariableBelongsToTheInnerLoop() throws Exception {
        UiDocument d = doc("<column><for each='outer' as='v'><for each='v.inner' as='v'><label text='{v}'/></for></for></column>");
        data(d, "outer", "[{\"inner\":[\"x\",\"y\"]}]");
        assertEquals(List.of("x", "y"), labels(d));
    }

    @Test
    void markersAreInvisibleToLayoutAndSelectors() throws Exception {
        UiDocument d = doc("<row id='r'><for each='xs'><label text='{item}'/></for></row>");
        data(d, "xs", "[\"a\",\"b\"]");
        labels(d);
        UiElement first = d.query("#r > label:first-child");
        assertNotNull(first);
        assertEquals("a", d.interpolate(first.attr("text")), "표시(for)는 :first-child 순서에 들지 않는다");
        assertEquals(2, d.queryAll("#r > label").size());
    }

    @Test
    void computedListsAndMissingValues() throws Exception {
        UiDocument d = doc("<column><for each='flag ? xs : ys'><label text='{item}'/></for></column>");
        data(d, "xs", "[\"x1\"]");
        data(d, "ys", "[\"y1\",\"y2\"]");
        assertEquals(List.of("y1", "y2"), labels(d));
        data(d, "flag", "true");
        assertEquals(List.of("x1"), labels(d));
    }

    @Test
    void limitsAndWarnings() throws Exception {
        UiDocument d = doc("<column><else><label text='고아'/></else><for each='n'><label/></for><if test='a ='/></column>");
        data(d, "n", "5");
        labels(d);
        List<String> w = d.warnings();
        assertTrue(w.stream().anyMatch(s -> s.contains("<else>")), w.toString());
        assertTrue(w.stream().anyMatch(s -> s.contains("리스트가 아닙니다")), w.toString());
        assertTrue(w.stream().anyMatch(s -> s.contains("식이 아닙니다")), w.toString());
        assertEquals(List.of(), labels(d), "고아 else 의 내용은 보이지 않는다");

        StringBuilder big = new StringBuilder("[");
        for (int i = 0; i < UiDirectives.MAX_ITEMS + 5; i++) big.append(i == 0 ? "" : ",").append(i);
        UiDocument many = doc("<column><for each='xs'><spacer/></for></column>");
        data(many, "xs", big.append("]").toString());
        many.layout(300, 200);
        assertEquals(UiDirectives.MAX_ITEMS, many.queryAll("spacer").size());
        assertTrue(many.warnings().stream().anyMatch(s -> s.contains(String.valueOf(UiDirectives.MAX_ITEMS))));
    }

    @Test
    void filtersWithArgumentsUseTheLoopVariable() throws Exception {
        UiDocument d = doc("<column><for each='qs' as='q'>"
                + "<label text='{q.price | fixed:2}'/>"
                + "<label text='{q.name | default:&apos;-&apos;}'/>"
                + "<label text='{q.name | default:&apos;a:b&apos;}'/>"
                + "<label text='{q.done ? &apos;y&apos; : &apos;n&apos;}'/>"
                + "<label text='{t:hello} {t:q.name}'/>"
                + "</for></column>");
        d.setLangSource(lang -> java.util.Map.of("hello", "안녕", "q.name", "이름"));
        data(d, "qs", "[{\"price\":1.5,\"name\":\"\",\"done\":true}]");
        assertEquals(List.of("1.50", "-", "a:b", "y", "안녕 이름"), labels(d));
        assertEquals("{t:hello} {t:q.name}", d.queryAll("label").get(4).attr("text"), "번역 본문은 바꾸지 않는다");
        data(d, "qs", "[{\"price\":2,\"name\":\"돌\",\"done\":false}]");
        assertEquals(List.of("2.00", "돌", "돌", "n", "안녕 이름"), labels(d));
    }

    /** 항목마다 노드 10개({@code row} + spacer 9개)를 만드는 {@code <for each='big'>}: 1000개면 노드 예산을 다 쓴다. */
    private static final String HOG = "<for each='big'><row>" + "<spacer/>".repeat(9) + "</row></for>";
    /** 노드 11개짜리 틀: 예산이 다 찬 뒤 남는 자리(10개 미만)에 들어가지 않는다. */
    private static final String ROW11 = "<row><label text='{item}'/>" + "<spacer/>".repeat(9) + "</row>";

    private static String numbers(int n) {
        StringBuilder s = new StringBuilder("[");
        for (int i = 0; i < n; i++) s.append(i == 0 ? "" : ",").append(i);
        return s.append("]").toString();
    }

    @Test
    void forCutShortByTheNodeBudgetFillsWhenRoomFreesUp() throws Exception {
        UiDocument d = doc("<column>" + HOG + "<for each='xs'>" + ROW11 + "</for></column>");
        data(d, "big", numbers(UiDirectives.MAX_ITEMS));
        labels(d);
        data(d, "xs", "[\"a\",\"b\"]");
        assertEquals(List.of(), labels(d), "예산이 다 차서 만들지 못한다");
        assertTrue(d.warnings().stream().anyMatch(s -> s.contains(String.valueOf(UiDirectives.MAX_NODES))), d.warnings().toString());
        data(d, "big", "[]");
        assertEquals(List.of("a", "b"), labels(d), "자리가 나면 다음 갱신에서 채운다");
    }

    @Test
    void ifCutShortByTheNodeBudgetFillsWhenRoomFreesUp() throws Exception {
        UiDocument d = doc("<column>" + HOG + "<if test='on'>" + ROW11.replace("{item}", "보임") + "</if></column>");
        data(d, "big", numbers(UiDirectives.MAX_ITEMS));
        labels(d);
        data(d, "on", "true");
        assertEquals(List.of(), labels(d), "예산이 다 차서 만들지 못한다");
        data(d, "big", "[]");
        assertEquals(List.of("보임"), labels(d), "자리가 나면 다음 갱신에서 채운다");
    }

    @Test
    void forStoppedByTheNodeBudgetKeepsTheBlocksAfterTheStop() throws Exception {
        UiDocument d = doc("<column>" + HOG + "<for each='xs' key='item'>" + ROW11 + "</for></column>");
        data(d, "xs", "[\"a\",\"b\"]");
        assertEquals(List.of("a", "b"), labels(d));
        UiNode a = d.queryAll("label").get(0).node();
        data(d, "big", numbers(UiDirectives.MAX_ITEMS));
        labels(d);
        data(d, "xs", "[\"n\",\"a\",\"b\"]");
        assertEquals(List.of("a", "b"), labels(d), "만들지 못한 새 항목 뒤의 기존 블록은 버리지 않는다");
        assertSame(a, d.queryAll("label").get(0).node(), "기존 블록의 노드를 그대로 쓴다");
        data(d, "big", "[]");
        assertEquals(List.of("n", "a", "b"), labels(d), "자리가 나면 빠진 항목을 제자리에 채운다");
        assertSame(a, d.queryAll("label").get(1).node());
    }

    @Test
    void directivesBeforeTheOneThatFreesTheBudgetFillInTheSameUpdate() throws Exception {
        UiDocument d = doc("<column><if test='on'>" + ROW11.replace("{item}", "보임") + "</if>"
                + "<for each='xs'>" + ROW11 + "</for>" + HOG + "</column>");
        data(d, "big", numbers(UiDirectives.MAX_ITEMS));
        labels(d);
        data(d, "on", "true");
        data(d, "xs", "[\"a\",\"b\"]");
        assertEquals(List.of(), labels(d), "예산이 다 차서 만들지 못한다");
        data(d, "big", "[]");
        assertEquals(List.of("보임", "a", "b"), labels(d), "뒤의 지시자가 자리를 비우면 같은 갱신에서 앞의 것도 채운다");
        assertEquals(List.of("보임", "a", "b"), labels(d), "값이 그대로인 갱신에서도 그대로");
    }

    /** 배치 → 그리기를 몇 번: 가상 목록의 스크롤 위치·보이는 범위가 정해진다. */
    private static void frames(UiDocument d) {
        for (int i = 0; i < 3; i++) {
            d.layout(300, 200);
            d.paint(new dev.magyul.betteruiux.api.DrawList(), -1, -1);
        }
    }

    @Test
    void listScrollThatFreesRowsFillsAnEarlierStarvedForWithoutADataChange() throws Exception {
        String row20 = "<row class='lr'>" + "<spacer/>".repeat(19) + "</row>";          // 줄마다 노드 20개
        UiDocument d = UiDocument.parse("<screen><column><for each='xs'>" + ROW11 + "</for>" + HOG + "</column>"
                + "<list id='l' each='rows' item-height='10' x='0' y='0' width='100' height='100'>" + row20 + "</list></screen>",
                new FixedMetrics());
        d.setScriptData("rows", Json.parse(numbers(1000)));
        frames(d);
        BuiltinWidgets.Scroll scroll = (BuiltinWidgets.Scroll) d.findById("l").widget;
        scroll.setScrollY(5000);                                                         // 가운데: 위아래 여유 줄까지 만든다
        frames(d);
        int middleRows = d.queryAll(".lr").size();
        data(d, "big", numbers(UiDirectives.MAX_ITEMS));                                 // 남는 자리가 10개 미만이 될 때까지 채운다
        frames(d);
        data(d, "xs", "[\"a\",\"b\"]");
        frames(d);
        assertEquals(List.of(), labels(d), "예산이 다 차서 만들지 못한다");
        scroll.setScrollY(0);                                                            // 맨 위: 위쪽 여유 줄이 없어 줄이 준다
        frames(d);
        assertTrue(d.queryAll(".lr").size() < middleRows, "스크롤로 목록의 줄이 줄었다: " + d.queryAll(".lr").size() + " / " + middleRows);
        assertEquals(List.of("a", "b"), labels(d), "데이터가 그대로여도 스크롤로 자리가 나면 앞의 <for> 를 채운다");
    }

    @Test
    void replacedKeyedItemsFreeTheirNodesBeforeTheNewOnesAreBuilt() throws Exception {
        String row5 = "<row><label text='{item}'/>" + "<spacer/>".repeat(3) + "</row>";   // 노드 5개
        UiDocument d = doc("<column>" + HOG + "<for each='xs' key='item'>" + row5 + "</for></column>");
        data(d, "big", numbers(UiDirectives.MAX_ITEMS - 1));                            // 9990개: 남는 자리는 10개
        data(d, "xs", "[\"a\",\"b\"]");
        assertEquals(List.of("a", "b"), labels(d), "예산을 꼭 맞게 채운다");
        data(d, "xs", "[\"c\",\"d\"]");
        assertEquals(List.of("c", "d"), labels(d), "없어진 항목의 자리를 새 항목이 쓴다");
        assertTrue(d.warnings().stream().noneMatch(s -> s.contains(String.valueOf(UiDirectives.MAX_NODES))),
                "새 블록을 만들기 전에 없어진 블록을 지워 예산에 걸리지 않는다: " + d.warnings());
    }

    @Test
    void mutationListenerSeesGeneratedNodes() throws Exception {
        UiDocument d = doc("<column><for each='xs'><label text='{item}'/></for></column>");
        List<String> seen = new ArrayList<>();
        d.setMutationListener(new UiDocument.MutationListener() {
            @Override public void attribute(UiNode node, String name, String oldValue) { }

            @Override public void childList(UiNode parent, UiNode added, UiNode removed) {
                seen.add((added != null ? "+" + added.tag() : "") + (removed != null ? "-" + removed.tag() : ""));
            }
        });
        data(d, "xs", "[\"a\"]");
        labels(d);
        data(d, "xs", "[]");
        labels(d);
        assertEquals(List.of("+label", "-label"), seen);
    }
}
