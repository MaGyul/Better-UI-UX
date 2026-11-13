package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.layout.LayoutBox;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 바인딩 글자·스크롤 위치·이미지 크기처럼 "내용의 크기"만 달라졌을 때는 스타일을 다시 해석하지 않고 배치만 다시 한다.
 * 그 결과는 처음부터 다시 배치한 것({@link UiDocument#layout})과 같아야 한다.
 */
class PlaceOnlyRelayoutTest {
    private static final int W = 480, H = 270;

    private static List<DrawCommand> paint(UiDocument d) {
        DrawList l = new DrawList();
        d.paint(l, -1, -1);
        return l.commands();
    }

    /** 지금 상태(배치만 다시 한 결과)의 그리기 명령이, 같은 상태에서 전체를 다시 배치한 결과와 같은지. */
    private static void assertSameAsFullLayout(UiDocument d) {
        List<DrawCommand> placed = paint(d);
        d.layout(W, H);
        assertEquals(paint(d), placed, "배치만 다시 한 결과 = 전체 재배치 결과");
    }

    private static final String DOC = """
        <screen>
          <style>
            .card { padding: 4; margin: 2; background: #202030; border: 1 solid #FFFFFF; border-radius: 3; box-shadow: 0 1 2 #000000AA }
            .card:hover { background: #404060 }
            #wrap { width: 200; flex-wrap: wrap; gap: 3 }
            #grid { grid-template-columns: 1fr 2fr auto; gap: 2; width: 220 }
            #abs { position: absolute; right: 4; bottom: 4; min-width: 30; max-width: 90 }
            #para { width: 120; white-space: normal }
            #mid { margin: auto }
            label::before { content: '> ' }
          </style>
          <column gap="2">
            <label id="title" text="score {score} / {name}"/>
            <row id="wrap"><panel class="card"><label text="{name}"/></panel><panel class="card"><label text="b{score}"/></panel>
              <panel class="card"><label text="cc"/></panel><button text="go {score}"/></row>
            <grid id="grid"><label text="{name}"/><label text="x"/><label text="{score}"/><label text="y"/><label text="{name}{name}"/><label text="z"/></grid>
            <label id="para" text="some words {name} that wrap over several lines when {name} grows"/>
            <row width="fill"><label id="mid" text="[{score}]"/></row>
            <scroll id="s" width="150" height="40"><label text="row {name}"/><label text="row 2"/><label text="row 3"/><label text="row 4"/>
              <label text="row 5"/><label text="row 6 {score}"/><label text="row 7"/><label text="row 8"/></scroll>
            <progress width="100" height="8" value="{score}" max="100" text="{score}%"/>
          </column>
          <panel id="abs" class="card"><label text="{name}"/></panel>
        </screen>""";

    private static UiDocument doc() throws Exception {
        UiDocument d = UiDocument.parse(DOC, new FixedMetrics());
        d.setClock(() -> 0);
        d.set("score", 1);
        d.set("name", "al");
        d.layout(W, H);
        return d;
    }

    @Test
    void bindingChangeKeepsTheBoxTreeAndMatchesAFullLayout() throws Exception {
        UiDocument d = doc();
        paint(d);
        LayoutBox root = d.layout();
        LayoutBox title = d.findById("title");
        int titleW = title.w;
        String[] names = {"al", "alexander the great", "", "bo", "a much longer name than before"};
        for (int i = 0; i < names.length; i++) {
            d.set("score", i * 37);
            d.set("name", names[i]);
            paint(d);
            assertSame(root, d.layout(), "상자 트리를 새로 만들지 않는다");
            assertSame(title, d.findById("title"));
            assertSameAsFullLayout(d);
            root = d.layout();
            title = d.findById("title");
        }
        assertTrue(title.w != titleW, "글자가 달라지면 크기는 다시 계산된다: " + titleW + " → " + title.w);
    }

    @Test
    void scrollingKeepsTheBoxTreeAndMatchesAFullLayout() throws Exception {
        UiDocument d = doc();
        paint(d);
        LayoutBox root = d.layout();
        LayoutBox s = d.findById("s");
        int firstY = s.children.get(0).y;
        for (int i = 0; i < 4; i++) {
            assertTrue(d.mouseScrolled(s.x + 5, s.y + 5, -1));
            assertSame(root, d.layout());
            assertSameAsFullLayout(d);
            root = d.layout();
            s = d.findById("s");
        }
        assertTrue(s.children.get(0).y < firstY, "자식이 위로 올라갔다");
    }

    @Test
    void lateImageSizeOnlyReplaces() throws Exception {
        UiDocument d = UiDocument.parse("<screen><row><image id='i' src='file:a.png'/><label text='next'/></row></screen>", new FixedMetrics());
        int[][] size = {null};
        d.setImageSizer(src -> size[0]);
        d.layout(W, H);
        paint(d);
        LayoutBox root = d.layout();
        size[0] = new int[] {64, 40};
        d.requestRelayout();
        paint(d);
        assertSame(root, d.layout());
        assertEquals(64, d.findById("i").w);
        assertSameAsFullLayout(d);
    }

    @Test
    void styleOrStructureChangeStillRebuilds() throws Exception {
        UiDocument d = doc();
        paint(d);
        LayoutBox root = d.layout();
        d.query("#title").setStyle("color", "#FF0000");
        d.set("score", 5);
        paint(d);
        assertNotSame(root, d.layout(), "스타일이 바뀌면 다시 해석한다");
        assertEquals("#FF0000", d.findById("title").style.get("color"));
    }

    @Test
    void hudDemoWithChangingValuesMatchesAFullLayout() throws Exception {
        UiDocument d = UiDocument.parse(Files.readString(Path.of("../backend-mc26/src/main/resources/assets/better_uiux/ui/hud_demo.uiml")), new FixedMetrics());
        d.setClock(() -> 0);
        for (String k : new String[] {"fps", "player.health", "player.maxHealth", "player.food", "player.xpProgress", "player.xpLevel", "player.x", "player.y", "player.z",
            "world.day", "world.time"}) d.set(k, 10);
        d.set("world.dimension", "minecraft:overworld");
        d.layout(W, H);
        paint(d);
        for (int i = 0; i < 5; i++) {
            d.set("fps", 7 + i * 113);
            d.set("player.health", i * 4);
            d.set("player.x", -i * 100000);
            d.set("world.dimension", i % 2 == 0 ? "minecraft:the_nether" : "x");
            d.set("world.time", i * 5999);
            assertSameAsFullLayout(d);
        }
    }
}
