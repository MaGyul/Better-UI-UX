package dev.magyul.betteruiux.fabric.test;

import dev.magyul.betteruiux.core.layout.LayoutBox;
import dev.magyul.betteruiux.mc26.UiOpener;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;

/**
 * {@code <mc-viewer>}: 스크립트(mcv)가 만든 가상 월드가 실제로 화면에 그려지는지 스크린샷 픽셀로 확인한다.
 * 장면에 빨간 콘크리트 블록이 있고, 뷰어 영역 안에서 빨간 픽셀이 보여야 한다(자연 지형에는 거의 없는 색).
 */
@SuppressWarnings("UnstableApiUsage")
public class McViewerClientGameTest implements FabricClientGameTest {
    private Path base;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        base = FabricLoader.getInstance().getConfigDir().resolve("better-uiux");
        try {
            Files.createDirectories(base.resolve("ui"));
            Files.writeString(base.resolve("config.toml"), "[editor]\nenabled = true\n[scripting]\nenabled = true\n");
            Files.writeString(base.resolve("ui/gt_mcv.uiml"), """
                    <screen>
                      <script src="gt_mcv.uijs"/>
                      <mc-viewer id="view" anchor="center" width="240" height="180"/>
                    </screen>
                    """);
            Files.writeString(base.resolve("ui/gt_mcv2.uiml"), """
                    <screen>
                      <script src="gt_mcv2.uijs"/>
                      <mc-viewer id="view" anchor="center" width="240" height="180"/>
                    </screen>
                    """);
            Files.writeString(base.resolve("ui/gt_mcv2.uijs"), """
                    function onInit() {
                      var w = mcv.createWorld(5, 4, 5);
                      w.fill(0, 0, 0, 4, 0, 4, 'white_concrete');
                      w.fill(1, 1, 1, 3, 3, 3, 'red_concrete');
                      w.setBlock(0, 1, 0, 'grass_block');
                      var cow = w.spawnEntity(4.5, 1, 4.5, 'cow');
                      cow.setRotation(135, 0);
                      cow.customName = 'Bessie';
                      w.spawnEntity(0.5, 1, 4.5, 'pig');
                      var sheep = w.spawnEntity(4.5, 1, 0.5, 'sheep');
                      sheep.customName = 'Dolly';
                    }
                    """);
            Files.writeString(base.resolve("ui/gt_mcv3.uiml"), """
                    <screen>
                      <script src="gt_mcv3.uijs"/>
                      <label id="t" anchor="top-left" x="4" y="4" text="0"/>
                      <mc-viewer id="view" anchor="center" width="160" height="120"/>
                    </screen>
                    """);
            Files.writeString(base.resolve("ui/gt_mcv3.uijs"), """
                    function onInit() {
                      var w = mcv.createWorld(3, 2, 3);
                      w.fill(0, 0, 0, 2, 0, 2, 'stone');
                      w.setTickRate(20);
                    }
                    function onTick(n, worldId) { (document.querySelector('#t').textContent = String(n)); }
                    """);
            Files.writeString(base.resolve("ui/gt_mcv4.uiml"), """
                    <screen>
                      <script src="gt_mcv4.uijs"/>
                      <column anchor="top-left" x="4" y="4" gap="2">
                        <label id="p" text="p"/>
                        <label id="h" text="h"/>
                        <label id="c" text="c"/>
                      </column>
                      <mc-viewer id="view" anchor="center" width="240" height="180"/>
                    </screen>
                    """);
            Files.writeString(base.resolve("ui/gt_mcv4.uijs"), """
                    var w;
                    function onInit() {
                      w = mcv.createWorld(5, 3, 5);
                      w.fill(0, 0, 0, 4, 0, 4, 'white_concrete');
                      w.setBlock(2, 1, 2, 'red_concrete');
                    }
                    function onTick() {
                      var p = w.project(2.5, 1.5, 2.5);
                      if (p) (document.querySelector('#p').textContent = Math.round(p.x) + ',' + Math.round(p.y));
                    }
                    function onBlockHover(e) { (document.querySelector('#h').textContent = e.block ? 'hover ' + e.x + ',' + e.y + ',' + e.z : 'hover none'); }
                    function onBlockClick(e) { (document.querySelector('#c').textContent = e.block ? 'click ' + e.x + ',' + e.y + ',' + e.z + ',' + e.face : 'click none'); }
                    """);
            Files.writeString(base.resolve("ui/gt_mcv5.uiml"), """
                    <screen>
                      <script src="gt_mcv5.uijs"/>
                      <mc-viewer id="view" anchor="center" width="260" height="200"/>
                    </screen>
                    """);
            Files.writeString(base.resolve("ui/gt_mcv5.uijs"), """
                    function onInit() {
                      var w = mcv.createWorld(6, 3, 6);
                      w.fill(0, 0, 0, 5, 0, 5, 'white_concrete');
                      w.setBlock(1, 1, 1, 'chest[facing=south]');
                      w.setBlock(3, 1, 1, 'ender_chest[facing=south]');
                      w.setBlock(1, 1, 3, 'red_bed[facing=south,part=foot]');
                      w.setBlock(1, 1, 4, 'red_bed[facing=south,part=head]');
                      w.setBlock(4, 1, 4, 'oak_sign[rotation=8]', '{front_text:{messages:["Hello","viewer","",""]}}');
                      w.setBlock(4, 1, 2, 'shulker_box');
                    }
                    """);
            Files.writeString(base.resolve("ui/gt_mcv6.uiml"), """
                    <screen>
                      <script src="gt_mcv6.uijs"/>
                      <mc-viewer id="view" anchor="center" width="260" height="200"/>
                    </screen>
                    """);
            Files.writeString(base.resolve("ui/gt_mcv6.uijs"), """
                    function onInit() {
                      var w = mcv.createWorld(6, 3, 6);
                      w.fill(0, 0, 0, 5, 0, 5, 'white_concrete');
                    }
                    """);
            Files.writeString(base.resolve("ui/gt_mcv7.uiml"), """
                    <screen>
                      <script src="gt_mcv7.uijs"/>
                      <column anchor="top-left" x="4" y="4" gap="2">
                        <label id="p" text="p"/>
                        <label id="h" text="h"/>
                        <label id="c" text="c"/>
                        <label id="n" text="n"/>
                        <label id="s" text="s"/>
                      </column>
                      <mc-viewer id="view" anchor="center" width="240" height="180"/>
                    </screen>
                    """);
            Files.writeString(base.resolve("ui/gt_mcv7.uijs"), """
                    var w, cow, calf;
                    function onInit() {
                      w = mcv.createWorld(5, 3, 5);
                      w.fill(0, 0, 0, 4, 0, 4, 'white_concrete');
                      cow = w.spawnEntity(2.5, 1, 2.5, 'cow');
                      calf = w.spawnEntity(0.5, 1, 0.5, 'cow', '{Age:-24000}');          // 소환하면서 NBT
                    }
                    function onTick() {
                      var p = w.project(2.5, 1.5, 2.5);
                      if (p) (document.querySelector('#p').textContent = Math.round(p.x) + ',' + Math.round(p.y));
                      var c = calf.getNbt();
                      if (c) (document.querySelector('#s').textContent = c.indexOf('Age:-1') >= 0 ? 'calf' : 'adult');
                      var n = cow.getNbt();
                      if (n) (document.querySelector('#n').textContent = n.indexOf('Age:-1') >= 0 && n.indexOf('Moo') >= 0 ? 'merged' : 'plain');
                    }
                    function onEntityHover(e) { (document.querySelector('#h').textContent = e.entity ? 'hover ' + e.type : 'hover none'); }
                    function onEntityClick(e) { (document.querySelector('#c').textContent = 'click ' + e.entity + ' ' + e.type); cow.mergeNbt('{Age:-24000,CustomName:\"Moo\",CustomNameVisible:1b}'); }
                    """);
            for (String[] v : new String[][] {{"gt_mcv8a", "", ""}, {"gt_mcv8b", "cow.customName = 'Bessie';", ""}, {"gt_mcv8c", "", " light=\"flat\""}}) {
                Files.writeString(base.resolve("ui/" + v[0] + ".uiml"), "<screen><script src=\"" + v[0] + ".uijs\"/>"
                        + "<mc-viewer id=\"view\" anchor=\"center\" width=\"240\" height=\"180\"" + v[2] + "/></screen>");
                Files.writeString(base.resolve("ui/" + v[0] + ".uijs"), "function onInit() {\n"
                        + "  var w = mcv.createWorld(5, 3, 5);\n  w.fill(0, 0, 0, 4, 0, 4, 'white_concrete');\n  w.setBlock(1, 1, 1, 'red_concrete');\n"
                        + "  var cow = w.spawnEntity(3.5, 1, 3.5, 'cow');\n  " + v[1] + "\n}\n");
            }
            Files.writeString(base.resolve("ui/gt_mcv9.uiml"), """
                    <screen>
                      <script src="gt_mcv9.uijs"/>
                      <column anchor="top-left" x="4" y="4" gap="2">
                        <label id="pa" text="pa"/>
                        <label id="pb" text="pb"/>
                        <label id="c" text="c"/>
                      </column>
                      <row anchor="center" gap="8">
                        <mc-viewer id="a" width="150" height="130"/>
                        <mc-viewer id="b" width="150" height="130"/>
                        <mc-viewer id="stray" width="60" height="60"/>
                      </row>
                    </screen>
                    """);
            Files.writeString(base.resolve("ui/gt_mcv9.uijs"), """
                    var w;
                    function onInit() {
                      w = mcv.createWorld(5, 3, 5);
                      w.fill(0, 0, 0, 4, 0, 4, 'white_concrete');
                      w.setBlock(2, 1, 2, 'red_concrete');
                      w.attach('#a');
                      w.attach('b');                                          // # 는 없어도 된다
                      var cam = w.getCamera('#b');                            // 뷰어를 지정하면 그 뷰어의 카메라
                      cam.setYaw(45);
                      cam.setPitch(80);                                       // b 는 거의 위에서 내려다본다
                    }
                    function onTick() {
                      var pa = w.project(2.5, 1.5, 2.5, '#a'), pb = w.project(2.5, 1.5, 2.5, '#b');
                      if (pa) (document.querySelector('#pa').textContent = Math.round(pa.x) + ',' + Math.round(pa.y));
                      if (pb) (document.querySelector('#pb').textContent = Math.round(pb.x) + ',' + Math.round(pb.y));
                    }
                    function onBlockClick(e) { (document.querySelector('#c').textContent = e.block ? 'click ' + e.viewer + ' ' + e.x + ',' + e.y + ',' + e.z + ',' + e.face : 'click ' + e.viewer + ' none'); }
                    """);
            for (String[] v : new String[][] {{"gt_mcv10a", ""}, {"gt_mcv10b", "w.setOpen(1, 1, 1, true);\n  w.setOpen(3, 1, 1, true);"}}) {
                Files.writeString(base.resolve("ui/" + v[0] + ".uiml"), "<screen><script src=\"" + v[0] + ".uijs\"/>"
                        + "<mc-viewer id=\"view\" anchor=\"center\" width=\"240\" height=\"180\"/></screen>");
                Files.writeString(base.resolve("ui/" + v[0] + ".uijs"), "function onInit() {\n"
                        + "  var w = mcv.createWorld(5, 3, 3);\n  w.fill(0, 0, 0, 4, 0, 2, 'white_concrete');\n"
                        + "  w.setBlock(1, 1, 1, 'chest[facing=south]');\n  w.setBlock(3, 1, 1, 'ender_chest[facing=south]');\n  " + v[1] + "\n}\n");
            }
            for (String[] v : new String[][] {{"gt_mcv11a", ""}, {"gt_mcv11b", "w.spawnEntity(1.5, 1, 1.5, 'pig');\n  w.spawnEntity(3.5, 1, 2.2, 'cow');\n  w.setBlock(3, 1, 0, 'chest[facing=south]');"}}) {
                Files.writeString(base.resolve("ui/" + v[0] + ".uiml"), "<screen><script src=\"" + v[0] + ".uijs\"/>"
                        + "<mc-viewer id=\"view\" anchor=\"center\" width=\"240\" height=\"180\"/></screen>");
                Files.writeString(base.resolve("ui/" + v[0] + ".uijs"), "function onInit() {\n"
                        + "  var w = mcv.createWorld(5, 3, 3);\n  w.fill(0, 0, 0, 4, 0, 2, 'white_concrete');\n  " + v[1] + "\n}\n");
            }
            for (String[] v : new String[][] {
                    {"gt_mcv12a", "w.setBlock(2, 1, 1, 'shulker_box');"},
                    {"gt_mcv12b", "w.setBlock(2, 1, 1, 'shulker_box');\n  w.setOpen(2, 1, 1, true);"},
                    {"gt_mcv13a", "w.setBlock(2, 1, 1, 'bell[attachment=floor,facing=north]');"},
                    {"gt_mcv13b", "w.setBlock(2, 1, 1, 'bell[attachment=floor,facing=north]');\n  w.ringBell(2, 1, 1, 'east');"}}) {
                Files.writeString(base.resolve("ui/" + v[0] + ".uiml"), "<screen><script src=\"" + v[0] + ".uijs\"/>"
                        + "<mc-viewer id=\"view\" anchor=\"center\" width=\"240\" height=\"180\"/></screen>");
                Files.writeString(base.resolve("ui/" + v[0] + ".uijs"), "function onInit() {\n"
                        + "  var w = mcv.createWorld(5, 3, 3);\n  w.fill(0, 0, 0, 4, 0, 2, 'white_concrete');\n  " + v[1] + "\n}\n");
            }
            Files.writeString(base.resolve("ui/gt_mcv14.uiml"), """
                    <screen>
                      <script src="gt_mcv14.uijs"/>
                      <column anchor="top-left" x="4" y="4" gap="2">
                        <label id="p" text="p"/>
                        <label id="q" text="q"/>
                        <label id="c" text="c"/>
                      </column>
                      <mc-viewer id="view" anchor="center" width="240" height="180"/>
                    </screen>
                    """);
            Files.writeString(base.resolve("ui/gt_mcv14.uijs"), """
                    var w;
                    function onInit() {
                      w = mcv.createWorld(5, 3, 5, '#view');
                      w.fill(0, 0, 0, 4, 0, 4, 'white_concrete');
                      w.setBlock(2, 1, 2, 'red_concrete');
                      w.spawnEntity(0.5, 1, 0.5, 'pig');
                      var cam = w.getCamera();
                      cam.setProjection('perspective');
                      cam.setYaw(200);
                      cam.setPitch(35);
                    }
                    function onTick() {
                      var p = w.project(2.5, 1.5, 2.5);
                      if (p) (document.querySelector('#p').textContent = Math.round(p.x) + ',' + Math.round(p.y));
                      var q = w.project(0.5, 1.45, 0.5);                         // 돼지(중심에서 벗어난 점): 좌우/상하 반전을 잡아낸다
                      if (q) (document.querySelector('#q').textContent = Math.round(q.x) + ',' + Math.round(q.y));
                    }
                    function onBlockClick(e) { (document.querySelector('#c').textContent = e.block ? 'click ' + e.x + ',' + e.y + ',' + e.z : 'click none'); }
                    """);
            for (String[] v : new String[][] {
                    {"gt_mcv15a", ""},
                    {"gt_mcv15b", "w.setBiome('desert');"},
                    {"gt_mcv15c", "w.fillBiome(0, 0, 0, 3, 1, 3, 'desert');\n  w.fillBiome(4, 0, 0, 7, 1, 3, 'jungle');"}}) {
                Files.writeString(base.resolve("ui/" + v[0] + ".uiml"), "<screen><script src=\"" + v[0] + ".uijs\"/>"
                        + "<mc-viewer id=\"view\" anchor=\"center\" width=\"240\" height=\"180\"/></screen>");
                Files.writeString(base.resolve("ui/" + v[0] + ".uijs"), "function onInit() {\n"
                        + "  var w = mcv.createWorld(8, 2, 4);\n  w.fill(0, 0, 0, 7, 0, 3, 'grass_block');\n  " + v[1] + "\n"
                        + "  var cam = w.getCamera();\n  cam.setYaw(0);\n  cam.setPitch(90);\n}\n");
            }
            for (String[] v : new String[][] {
                    {"gt_mcv16a", "0", "ortho"}, {"gt_mcv16b", "180", "ortho"}, {"gt_mcv16c", "0", "perspective"}, {"gt_mcv16d", "180", "perspective"}}) {
                Files.writeString(base.resolve("ui/" + v[0] + ".uiml"), "<screen><script src=\"" + v[0] + ".uijs\"/>"
                        + "<mc-viewer id=\"view\" anchor=\"center\" width=\"240\" height=\"180\"/></screen>");
                Files.writeString(base.resolve("ui/" + v[0] + ".uijs"), "function onInit() {\n"
                        + "  var w = mcv.createWorld(5, 3, 6);\n  w.fill(0, 0, 0, 4, 0, 5, 'white_concrete');\n"
                        + (v[1].equals("0") ? "  w.fill(0, 1, 5, 4, 2, 5, 'white_concrete');\n" : "  w.fill(0, 1, 0, 4, 2, 0, 'white_concrete');\n")
                        + "  w.setBlock(2, 1, 1, 'red_stained_glass');\n  w.setBlock(2, 1, 4, 'blue_stained_glass');\n"
                        + "  var cam = w.getCamera();\n  cam.setProjection('" + v[2] + "');\n  cam.setYaw(" + v[1] + ");\n  cam.setPitch(0);\n}\n");
            }
            for (String[] v : new String[][] {
                    {"gt_mcv18a", ""},
                    {"gt_mcv18b", "w.setMuted(true);"}}) {
                Files.writeString(base.resolve("ui/" + v[0] + ".uiml"), "<screen><script src=\"" + v[0] + ".uijs\"/>"
                        + "<mc-viewer id=\"view\" anchor=\"center\" width=\"240\" height=\"180\"/></screen>");
                Files.writeString(base.resolve("ui/" + v[0] + ".uijs"), "function onInit() {\n"
                        + "  var w = mcv.createWorld(7, 3, 3);\n  w.fill(0, 0, 0, 6, 0, 2, 'white_concrete');\n  " + v[1] + "\n"
                        + "  w.setBlock(0, 1, 1, 'bell[attachment=floor,facing=north]');\n  w.setBlock(2, 1, 1, 'chest[facing=south]');\n"
                        + "  w.setBlock(4, 1, 1, 'ender_chest[facing=south]');\n  w.setBlock(6, 1, 1, 'shulker_box');\n"
                        + "  w.ringBell(0, 1, 1, 'east');\n  w.setOpen(2, 1, 1, true);\n  w.setOpen(4, 1, 1, true);\n  w.setOpen(6, 1, 1, true);\n}\n");
            }
            for (String[] v : new String[][] {
                    {"gt_mcv19a", "w.fill(0, 1, 0, 2, 1, 2, 'iron_block');\n  w.setBlock(1, 2, 1, 'beacon');"},
                    {"gt_mcv19b", "w.setBlock(1, 2, 1, 'beacon');"},
                    {"gt_mcv19c", "w.setBlock(2, 1, 2, 'spawner', '{SpawnData:{entity:{id:\"minecraft:zombie\"}}}');"},
                    {"gt_mcv19d", "w.setBlock(2, 1, 2, 'spawner');"}}) {
                Files.writeString(base.resolve("ui/" + v[0] + ".uiml"), "<screen><script src=\"" + v[0] + ".uijs\"/>"
                        + "<mc-viewer id=\"view\" anchor=\"center\" width=\"240\" height=\"180\"/></screen>");
                Files.writeString(base.resolve("ui/" + v[0] + ".uijs"), "function onInit() {\n"
                        + "  var w = mcv.createWorld(5, 4, 5);\n  w.fill(0, 0, 0, 4, 0, 4, 'white_concrete');\n  " + v[1] + "\n"
                        + (v[0].equals("gt_mcv19c") || v[0].equals("gt_mcv19d") ? "  w.getCamera().setZoom(3);\n" : "") + "}\n");
            }
            // 유체 흐름: 얕은 수조 가운데의 물 원천 하나. 흐름을 켜면 퍼지고(a), 안 켜면 그대로다(b).
            for (String[] v : new String[][] {{"gt_mcv30a", "  w.setFluidFlow(true);\n"}, {"gt_mcv30b", ""}}) {
                Files.writeString(base.resolve("ui/" + v[0] + ".uiml"), "<screen><script src=\"" + v[0] + ".uijs\"/>"
                        + "<label id=\"f\" anchor=\"top-left\" x=\"4\" y=\"4\" text=\"f\"/>"
                        + "<mc-viewer id=\"view\" anchor=\"center\" width=\"300\" height=\"200\"/></screen>");
                Files.writeString(base.resolve("ui/" + v[0] + ".uijs"), "var w;\nfunction onInit() {\n"
                        + "  w = mcv.createWorld(11, 3, 11);\n  w.fill(0, 0, 0, 10, 0, 10, 'white_concrete');\n"
                        + "  w.fill(0, 1, 0, 10, 1, 10, 'stone_bricks');\n  w.fill(1, 1, 1, 9, 1, 9, 'air');\n"
                        + "  w.setBlock(5, 1, 5, 'water');\n  w.getCamera().setPitch(60);\n" + v[1] + "}\n"
                        + "function onTick() { (document.querySelector('#f').textContent = w.getBlock(8, 1, 5).block); }\n");
            }
            // 길찾기: 소가 벽을 돌아 반대편의 한 칸 높은 단 위로 간다(a). (b)는 가만히 서 있다.
            for (String[] v : new String[][] {{"gt_mcv31a", "  (document.querySelector('#r').textContent = 'path ' + cow.pathTo(9.5, 2, 2.5, 6));\n"}, {"gt_mcv31b", ""}}) {
                Files.writeString(base.resolve("ui/" + v[0] + ".uiml"), "<screen><script src=\"" + v[0] + ".uijs\"/>"
                        + "<column anchor=\"top-left\" x=\"4\" y=\"4\" gap=\"2\"><label id=\"r\" text=\"r\"/><label id=\"a\" text=\"a\"/></column>"
                        + "<mc-viewer id=\"view\" anchor=\"center\" width=\"300\" height=\"200\"/></screen>");
                Files.writeString(base.resolve("ui/" + v[0] + ".uijs"), "var w, cow;\nfunction onInit() {\n"
                        + "  w = mcv.createWorld(12, 4, 6);\n  w.fill(0, 0, 0, 11, 0, 5, 'white_concrete');\n"
                        + "  w.fill(5, 1, 0, 5, 2, 3, 'stone_bricks');\n  w.fill(8, 1, 0, 11, 1, 5, 'red_concrete');\n"
                        + "  cow = w.spawnEntity(1.5, 1, 2.5, 'cow');\n" + v[1] + "}\n"
                        + "function onTick() { (document.querySelector('#a').textContent = (cow.navigating ? 'going ' : 'idle ') + Math.floor(cow.x) + ',' + cow.y + ',' + Math.floor(cow.z)); }\n");
            }
            // 태양: 같은 흰 바닥을 위에서 비추면(a) 윗면이 밝고, 아래에서 비추면(b) 어둡다. (c)는 옆에서 비추고 카메라만 반 바퀴 돌린 두 장면(c, d).
            for (String[] v : new String[][] {{"gt_mcv33a", "  w.setSun(0, 1, 0);\n"}, {"gt_mcv33b", "  w.setSun(0, -1, 0);\n"},
                    {"gt_mcv33c", "  w.setSun(1, 0, 0);\n  w.getCamera().setYaw(90);\n  w.getCamera().setPitch(0);\n"},
                    {"gt_mcv33d", "  w.setSun(1, 0, 0);\n  w.getCamera().setYaw(270);\n  w.getCamera().setPitch(0);\n"}}) {
                Files.writeString(base.resolve("ui/" + v[0] + ".uiml"), "<screen><script src=\"" + v[0] + ".uijs\"/>"
                        + "<mc-viewer id=\"view\" anchor=\"center\" width=\"240\" height=\"180\"/></screen>");
                Files.writeString(base.resolve("ui/" + v[0] + ".uijs"), "function onInit() {\n"
                        + "  var w = mcv.createWorld(5, 5, 5);\n  w.fill(0, 0, 0, 4, 4, 4, 'white_concrete');\n" + v[1] + "}\n");
            }
            // 레드스톤·블록 틱: 레버 → 가루 → 램프, 갈라진 가루 → 피스톤이 빨간 블록을 민다. 공중의 모래는 떨어진다. (a)는 20틱째에 레버를 누르고 (b)는 안 누른다.
            for (String[] v : new String[][] {{"gt_mcv35a", "  if (n == 20) w.interact(1, 1, 2);\n"}, {"gt_mcv35b", ""}}) {
                Files.writeString(base.resolve("ui/" + v[0] + ".uiml"), "<screen><script src=\"" + v[0] + ".uijs\"/>"
                        + "<label id=\"r\" anchor=\"top-left\" x=\"4\" y=\"4\" text=\"r\"/>"
                        + "<mc-viewer id=\"view\" anchor=\"center\" width=\"300\" height=\"200\"/></screen>");
                Files.writeString(base.resolve("ui/" + v[0] + ".uijs"), "var w, n = 0;\nfunction onInit() {\n"
                        + "  w = mcv.createWorld(9, 4, 5);\n  w.fill(0, 0, 0, 8, 0, 4, 'white_concrete');\n"
                        + "  w.setBlock(1, 1, 2, 'lever[face=floor,facing=north]');\n  w.fill(2, 1, 2, 5, 1, 2, 'redstone_wire');\n"
                        + "  w.setBlock(6, 1, 2, 'redstone_lamp');\n  w.setBlock(3, 1, 3, 'redstone_wire');\n"
                        + "  w.setBlock(3, 1, 4, 'piston[facing=east]');\n  w.setBlock(4, 1, 4, 'red_concrete');\n  w.setBlock(7, 3, 0, 'sand');\n"
                        + "  w.setRedstone(true);\n  w.setBlockTicks(true);\n  w.setRandomTickSpeed(0);\n}\n"
                        + "function onTick() {\n  n++;\n" + v[1]
                        + "  (document.querySelector('#r').textContent = w.getBlock(6, 1, 2).block + ' ' + w.getPower(6, 1, 2) + ' ' + w.getBlock(5, 1, 4).id + ' ' + w.getBlock(7, 1, 0).id);\n}\n");
            }
            // 포인터 이벤트: 소를 잡아 끌어 옮긴다(엔티티 위에서 시작한 드래그는 카메라를 돌리지 않는다: controls = background). 휠 확대는 끄고 onWheel 만 받는다.
            Files.writeString(base.resolve("ui/gt_mcv36.uiml"), "<screen><script src=\"gt_mcv36.uijs\"/>"
                    + "<column anchor=\"top-left\" x=\"4\" y=\"4\" gap=\"1\"><label id=\"d\" text=\"d\"/><label id=\"m\" text=\"0\"/><label id=\"u\" text=\"u\"/>"
                    + "<label id=\"w\" text=\"w\"/><label id=\"c\" text=\"c\"/><label id=\"y\" text=\"y\"/><label id=\"s\" text=\"s\"/><label id=\"t\" text=\"t\"/><label id=\"e\" text=\"e\"/><label id=\"g\" text=\"g\"/></column>"
                    + "<mc-viewer id=\"view\" anchor=\"center\" width=\"300\" height=\"200\"/></screen>");
            Files.writeString(base.resolve("ui/gt_mcv36.uijs"), "var w, cow, cam, held = false, moves = 0;\nfunction onInit() {\n"
                    + "  w = mcv.createWorld(9, 3, 9);\n  w.fill(0, 0, 0, 8, 0, 8, 'white_concrete');\n  cow = w.spawnEntity(2.5, 1, 2.5, 'cow');\n"
                    + "  cam = w.getCamera();\n  cam.setControls('background');\n  cam.setWheelZoom(false);\n  listen();\n}\n"
                    // 이벤트는 리스너로: 엔티티(cow.on) → 월드(w.on) → mcv.on 순서로 전달된다
                    + "function listen() {\n"
                    + "  cow.on('pointerdown', function (e) { held = true; (document.querySelector('#g').textContent = 'cow ' + (e.target.id === cow.id) + ' ' + (this.id === cow.id)); });\n"
                    + "  w.on('pointerdown', function (e) { (document.querySelector('#d').textContent = e.type + ' ' + e.button + ' ' + e.buttons + ' ' + (e.hit ? e.hit.kind : 'none')); });\n"
                    + "  w.addEventListener('pointermove', function (e) {\n    moves++;\n    (document.querySelector('#m').textContent = String(moves));\n"
                    + "    if (held && e.buttons == 1) { var p = w.pick(e.clientX, e.clientY, 1); if (p) cow.setPosition(p.x, 1, p.z); }\n  });\n"
                    + "  mcv.on('pointerup', function (e) { held = false; (document.querySelector('#u').textContent = e.type + ' ' + e.button + ' ' + e.buttons); });\n"
                    + "  w.on('pointerenter', function (e) { (document.querySelector('#e').textContent = e.type); });\n  w.on('pointerleave', function (e) { (document.querySelector('#e').textContent = e.type); });\n"
                    + "  w.on('wheel', function (e) { (document.querySelector('#w').textContent = e.type + ' ' + e.deltaY + ' zoom ' + cam.get().zoom); });\n}\n"
                    + "function onTick() {\n  (document.querySelector('#c').textContent = cow.x.toFixed(1) + ',' + cow.z.toFixed(1));\n  (document.querySelector('#y').textContent = String(cam.get().yaw));\n"
                    + "  var s = w.project(cow.x, 1.6, cow.z), t = w.project(6.5, 1, 6.5);\n"
                    + "  if (s) (document.querySelector('#s').textContent = Math.round(s.x) + ',' + Math.round(s.y));\n  if (t) (document.querySelector('#t').textContent = Math.round(t.x) + ',' + Math.round(t.y));\n}\n");
            // 그림자: 흰 바닥 위의 기둥과 지붕, 비스듬한 태양. (a)는 그림자를 켜고 (b)는 끈다. 호퍼가 상자의 아이템을 통으로 옮기고 비교기가 읽는다.
            for (String[] v : new String[][] {{"gt_mcv37a", "  w.setShadows(true);\n"}, {"gt_mcv37b", ""}}) {
                Files.writeString(base.resolve("ui/" + v[0] + ".uiml"), "<screen><script src=\"" + v[0] + ".uijs\"/>"
                        + "<label id=\"i\" anchor=\"top-left\" x=\"4\" y=\"4\" text=\"i\"/>"
                        + "<mc-viewer id=\"view\" anchor=\"center\" width=\"300\" height=\"200\"/></screen>");
                Files.writeString(base.resolve("ui/" + v[0] + ".uijs"), "var w;\nfunction onInit() {\n"
                        + "  w = mcv.createWorld(11, 6, 11);\n  w.fill(0, 0, 0, 10, 0, 10, 'white_concrete');\n"
                        + "  w.fill(5, 1, 5, 5, 4, 5, 'stone_bricks');\n  w.fill(1, 3, 1, 3, 3, 3, 'stone_bricks');\n"
                        + "  w.setBlock(8, 3, 2, 'chest');\n  w.setBlock(8, 2, 2, 'hopper[facing=down]');\n  w.setBlock(8, 1, 2, 'barrel');\n"
                        + "  w.setBlock(9, 1, 2, 'comparator[facing=west]');\n  w.setBlock(10, 1, 2, 'redstone_wire');\n"
                        + "  w.addItem(8, 3, 2, 'wheat', 4);\n  w.setRedstone(true);\n  w.setSun(1, 1.2, 0.4);\n" + v[1] + "}\n"
                        + "w = null;\nmcv.on('tick', function () {\n"
                        + "  (document.querySelector('#i').textContent = w.getItems(8, 1, 2).map(function (s) { return s.id + 'x' + s.count; }).join(',') + ' power ' + w.getPower(10, 1, 2));\n});\n");
            }
            // 마네킹(플레이어 모양): (a)는 그냥 서 있고 (b)는 전용 함수로 자세·장비·팔 자세를 바꾼다. 소에는 그 함수가 없다.
            for (String[] v : new String[][] {{"gt_mcv38a", ""}, {"gt_mcv38b", "  m.setPose('crouching');\n  m.setEquipment('head', 'diamond_helmet');\n"
                    + "  m.setEquipment('mainhand', 'bow');\n  m.setArmPose('right', 'bow_and_arrow');\n  m.setUsingItem(20);\n  m.setWalkCycle(1.2, 1);\n"
                    + "  m.setHeadRotation(40, -20);\n  m.setDescription('Tester');\n"}}) {
                Files.writeString(base.resolve("ui/" + v[0] + ".uiml"), "<screen><script src=\"" + v[0] + ".uijs\"/>"
                        + "<label id=\"q\" anchor=\"top-left\" x=\"4\" y=\"4\" text=\"q\"/>"
                        + "<mc-viewer id=\"view\" anchor=\"center\" width=\"300\" height=\"200\"/></screen>");
                Files.writeString(base.resolve("ui/" + v[0] + ".uijs"), "var w, m, cow;\nfunction onInit() {\n"
                        + "  w = mcv.createWorld(3, 3, 3);\n  w.fill(0, 0, 0, 2, 0, 2, 'white_concrete');\n"
                        + "  m = w.spawnEntity(1.5, 1, 1.5, 'mannequin');\n  m.setRotation(200, 0);\n  cow = w.spawnEntity(0.5, 1, 0.5, 'cow');\n"
                        + "  w.getCamera().setZoom(1.6);\n" + v[1]
                        + "  w.on('tick', function () {\n    var nbt = m.getNbt() || '';\n"
                        + "    (document.querySelector('#q').textContent = typeof m.setPose + ' ' + typeof cow.setPose + ' ' + (nbt.indexOf('pose:\"crouching\"') >= 0 ? 'crouching' : 'standing')\n"
                        + "        + ' ' + (m.getMannequin()['equip.head'] === 'minecraft:diamond_helmet' ? 'helmet' : 'bare'));\n  });\n}\n");
            }
            // 마네킹의 관절 각도(양팔을 옆으로 벌린 T 자세), 레일을 달리는 수레, 떨어뜨린 아이템, 맞아서 빨개진 소.
            for (String[] v : new String[][] {{"gt_mcv39", "  m.setLimb('rightArm', 0, 0, 90);\n  m.setLimb('leftArm', 0, 0, -90);\n  m.setLimb('head', -35, 0, 0);\n"
                    + "  m.setLimb('rightLeg', -40, 0, 0);\n"}, {"gt_mcv39b", ""}}) {
                Files.writeString(base.resolve("ui/" + v[0] + ".uiml"), "<screen><script src=\"" + v[0] + ".uijs\"/>"
                        + "<column anchor=\"top-left\" x=\"4\" y=\"4\" gap=\"2\"><label id=\"q\" text=\"q\"/><label id=\"mp\" text=\"mp\"/><label id=\"cs\" text=\"cs\"/></column>"
                        + "<mc-viewer id=\"view\" anchor=\"center\" width=\"300\" height=\"200\"/></screen>");
                Files.writeString(base.resolve("ui/" + v[0] + ".uijs"), "var w, m, cart, cow, item;\nfunction onInit() {\n"
                        + "  w = mcv.createWorld(9, 3, 5);\n  w.fill(0, 0, 0, 8, 0, 4, 'white_concrete');\n"
                        + "  m = w.spawnEntity(1.5, 1, 1.5, 'mannequin');\n  m.setRotation(200, 0);\n" + v[1]
                        + "  m.setEquipment('chest', 'leather_chestplate', {enchanted: true, color: 0xFF3366});\n"
                        + "  w.fill(1, 1, 3, 7, 1, 3, 'rail');\n  cart = w.spawnEntity(1.5, 1, 3.5, 'minecart');\n  cart.setVelocity(0.2, 0, 0);\n"   // 모양을 안 준 레일(자동)
                        + "  var rider = w.spawnEntity(8.5, 1, 4.5, 'mannequin');\n  rider.ride(cart);\n"
                        + "  w.setBlock(4, 1, 0, 'rail');\n  w.setBlock(5, 1, 0, 'white_concrete');\n  w.setBlock(5, 2, 0, 'rail');\n  w.spawnEntity(4.5, 1, 0.5, 'minecart');\n"   // 오르막에 선 수레
                        + "  cow = w.spawnEntity(5.5, 1, 1.5, 'cow');\n  item = w.dropItem(3.5, 2, 1.5, 'diamond', 1);\n"
                        + "  w.on('tick', function (e) {\n    if (e.tick % 8 == 0) cow.hurt();\n    var p = w.project(1.5, 2, 1.5);\n"
                        + "    if (p) (document.querySelector('#mp').textContent = Math.round(p.x) + ',' + Math.round(p.y));\n"
                        + "    (document.querySelector('#q').textContent = Math.round(cart.x) + ' ' + typeof m.setLimb + ' ' + typeof cow.setLimb + ' ' + item.y);\n"
                        + "    (document.querySelector('#cs').textContent = cart.yaw + ' ' + w.getBlock(3, 1, 3).block + ' ' + w.getBlock(4, 1, 0).block + ' ' + Math.round(rider.x));\n  });\n}\n");
            }
            // 따라가기: 늑대가 멀리 있는 소에게 걸어가 가까이 선다. 틱마다 블록 바꾸기(증분 메시): 그려진 뒤에 빨간 블록을 놓고 돌 하나를 뺀다.
            Files.writeString(base.resolve("ui/gt_mcv34.uiml"), "<screen><script src=\"gt_mcv34.uijs\"/>"
                    + "<column anchor=\"top-left\" x=\"4\" y=\"4\" gap=\"2\"><label id=\"d\" text=\"d\"/><label id=\"m\" text=\"m\"/></column>"
                    + "<mc-viewer id=\"view\" anchor=\"center\" width=\"300\" height=\"200\"/></screen>");
            Files.writeString(base.resolve("ui/gt_mcv34.uijs"), "var w, cow, wolf, n = 0;\nfunction onInit() {\n"
                    + "  w = mcv.createWorld(12, 4, 12);\n  w.fill(0, 0, 0, 11, 0, 11, 'white_concrete');\n"
                    + "  cow = w.spawnEntity(1.5, 1, 1.5, 'cow');\n  wolf = w.spawnEntity(10.5, 1, 10.5, 'wolf');\n  wolf.follow(cow, 6, 2);\n}\n"
                    + "function onTick() {\n  n++;\n  var dx = wolf.x - cow.x, dz = wolf.z - cow.z;\n"
                    + "  (document.querySelector('#d').textContent = (Math.sqrt(dx * dx + dz * dz) <= 2.6 ? 'near' : 'far'));\n"
                    + "  if (n == 30) { w.fill(5, 1, 5, 6, 1, 6, 'red_concrete'); w.setBlock(0, 0, 11, 'air'); (document.querySelector('#m').textContent = 'placed'); }\n}\n");
            // 성능 측정용 지형: 96x96 칸, 높이가 물결치는 언덕(기둥 9216개). (a) 정사영, (b) 원근.
            for (String[] v : new String[][] {{"gt_mcv40a", ""}, {"gt_mcv40b", "  w.getCamera().setProjection('perspective');\n"}}) {
                Files.writeString(base.resolve("ui/" + v[0] + ".uiml"), "<screen><script src=\"" + v[0] + ".uijs\"/>"
                        + "<mc-viewer id=\"view\" anchor=\"center\" width=\"300\" height=\"200\"/></screen>");
                Files.writeString(base.resolve("ui/" + v[0] + ".uijs"), "function onInit() {\n  var w = mcv.createWorld(96, 12, 96);\n"
                        + "  for (var x = 0; x < 96; x++) for (var z = 0; z < 96; z++) {\n"
                        + "    var h = Math.floor(4 + 2.5 * Math.sin(x * 0.3) + 2.5 * Math.cos(z * 0.25));\n"
                        + "    w.fill(x, 0, z, x, h - 1, z, 'stone');\n    w.setBlock(x, h, z, 'grass_block');\n  }\n" + v[1] + "}\n");
            }
            // 면 컬링·메시 캐시: 속이 꽉 찬 큰 덩어리(32x16x32 = 16384칸, 겉면만 보인다) 위에 빨간 블록 하나.
            Files.writeString(base.resolve("ui/gt_mcv32.uiml"), "<screen><script src=\"gt_mcv32.uijs\"/>"
                    + "<mc-viewer id=\"view\" anchor=\"center\" width=\"300\" height=\"200\"/></screen>");
            Files.writeString(base.resolve("ui/gt_mcv32.uijs"), "var w, n = 0;\nfunction onInit() {\n"
                    + "  w = mcv.createWorld(32, 18, 32);\n  w.fill(0, 0, 0, 31, 15, 31, 'stone');\n  w.fill(12, 16, 12, 19, 16, 19, 'red_concrete');\n}\n");
            String pools = "  w.fill(0, 1, 0, 6, 2, 6, 'stone_bricks');\n  w.fill(8, 1, 0, 12, 1, 4, 'stone_bricks');\n";
            String pourWater = "  w.fill(1, 1, 1, 5, 2, 5, 'water');\n  w.fill(9, 1, 1, 11, 1, 3, 'lava');\n";
            for (String[] v : new String[][] {{"gt_mcv20a", pourWater}, {"gt_mcv20b", ""}}) {
                Files.writeString(base.resolve("ui/" + v[0] + ".uiml"), "<screen><script src=\"" + v[0] + ".uijs\"/>"
                        + "<mc-viewer id=\"view\" anchor=\"center\" width=\"300\" height=\"200\"/></screen>");
                Files.writeString(base.resolve("ui/" + v[0] + ".uijs"), "function onInit() {\n"
                        + "  var w = mcv.createWorld(15, 4, 9, '#view');\n  w.fill(0, 0, 0, 14, 0, 8, 'white_concrete');\n" + pools + v[1]
                        + "  w.getCamera().setYaw(0);\n  w.getCamera().setPitch(90);\n}\n");
            }
            // 전도체: 물 3x3x3 + 프리즈머린 틀. 틀이 16개 이상이면 활성(눈이 열리고 껍질이 돈다), 미만이면 비활성. 정면(수평)에서 본다(틀의 면 중앙이 비어 있어 전도체가 보인다).
            String frameAll = "  for (var x = 1; x <= 5; x++) for (var y = 1; y <= 5; y++) for (var z = 1; z <= 5; z++) {\n"
                    + "    var e = (x === 1 || x === 5 ? 1 : 0) + (y === 1 || y === 5 ? 1 : 0) + (z === 1 || z === 5 ? 1 : 0);\n"
                    + "    if (e >= 2) w.setBlock(x, y, z, 'prismarine_bricks');\n  }\n";
            String frameFew = "  w.fill(1, 1, 1, 1, 1, 5, 'prismarine_bricks');\n  w.fill(5, 1, 1, 5, 1, 5, 'prismarine_bricks');\n";   // 10개 < 16
            for (String[] v : new String[][] {{"gt_mcv21a", frameAll}, {"gt_mcv21b", frameFew}}) {
                Files.writeString(base.resolve("ui/" + v[0] + ".uiml"), "<screen><script src=\"" + v[0] + ".uijs\"/>"
                        + "<mc-viewer id=\"view\" anchor=\"center\" width=\"300\" height=\"300\"/></screen>");
                Files.writeString(base.resolve("ui/" + v[0] + ".uijs"), "function onInit() {\n"
                        + "  var w = mcv.createWorld(7, 7, 7, '#view');\n  w.fill(0, 0, 0, 6, 0, 6, 'white_concrete');\n"
                        + "  w.fill(2, 2, 2, 4, 4, 4, 'water');\n  w.setBlock(3, 3, 3, 'conduit');\n" + v[1]
                        + "  var cam = w.getCamera();\n  cam.setYaw(0);\n  cam.setPitch(0);\n  cam.setZoom(9);\n}\n");
            }
            // 이동 모션: 소가 moveTo 로 걸어가면 같은 장면에서 가만히 선 소와 화면이 달라진다(걷는 애니메이션 포함).
            for (String[] v : new String[][] {{"gt_mcv22a", "  cow.moveTo(8.5, 1, 1.5, 20);\n"}, {"gt_mcv22b", ""}}) {
                Files.writeString(base.resolve("ui/" + v[0] + ".uiml"), "<screen><script src=\"" + v[0] + ".uijs\"/>"
                        + "<mc-viewer id=\"view\" anchor=\"center\" width=\"300\" height=\"200\"/></screen>");
                Files.writeString(base.resolve("ui/" + v[0] + ".uijs"), "function onInit() {\n"
                        + "  var w = mcv.createWorld(10, 4, 4, '#view');\n  w.fill(0, 0, 0, 9, 0, 3, 'white_concrete');\n"
                        + "  var cow = w.spawnEntity(1.5, 1, 1.5, 'cow');\n" + v[1]
                        + "  var cam = w.getCamera();\n  cam.setYaw(0);\n  cam.setPitch(90);\n}\n");
            }
            // 물리: 공중에 소환한 소가 physics=true 면 바닥으로 떨어져 서고(옆에서 본 장면이 달라진다), 아니면 공중에 그대로 떠 있다.
            for (String[] v : new String[][] {{"gt_mcv23a", "  cow.physics = true;\n"}, {"gt_mcv23b", ""}}) {
                Files.writeString(base.resolve("ui/" + v[0] + ".uiml"), "<screen><script src=\"" + v[0] + ".uijs\"/>"
                        + "<mc-viewer id=\"view\" anchor=\"center\" width=\"300\" height=\"200\"/></screen>");
                Files.writeString(base.resolve("ui/" + v[0] + ".uijs"), "function onInit() {\n"
                        + "  var w = mcv.createWorld(6, 8, 3, '#view');\n  w.fill(0, 0, 0, 5, 0, 2, 'white_concrete');\n"
                        + "  var cow = w.spawnEntity(2.5, 6, 1.5, 'cow');\n" + v[1]
                        + "  var cam = w.getCamera();\n  cam.setYaw(0);\n  cam.setPitch(0);\n}\n");
            }
            Files.writeString(base.resolve("ui/gt_mcv.uijs"), """
                    function onInit() {
                      var w = mcv.createWorld(5, 4, 5);
                      w.fill(0, 0, 0, 4, 0, 4, 'white_concrete');
                      w.fill(1, 1, 1, 3, 3, 3, 'red_concrete');
                    }
                    """);
        } catch (IOException e) {
            throw new AssertionError("테스트 파일을 만들지 못했다: " + e, e);
        }
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            ctx.runOnClient(mc -> {
                mc.options.guiScale().set(2);
                mc.resizeGui();
            });
            ctx.waitTicks(3);
            ctx.runOnClient(mc -> UiOpener.open("gt_mcv", base, false));
            ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.uiId().equals("gt_mcv"));
            ctx.waitTicks(60);                                              // 스크립트 런타임 준비와 월드 생성은 비동기
            Path shot = ctx.takeScreenshot("mc-viewer");
            BufferedImage img = read(shot);
            LayoutBox view = ctx.computeOnClient(mc -> find(((UiScreen) mc.gui.screen()).document().layout(), "view"));
            check(view != null, "#view 요소가 없다");
            int s = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
            double sx = img.getWidth() / (double) ctx.computeOnClient(mc -> mc.getWindow().getWidth());
            int red = 0, bright = 0, total = 0;
            for (int gy = view.y; gy < view.y + view.h; gy++) {
                for (int gx = view.x; gx < view.x + view.w; gx++) {
                    int x = (int) Math.min(img.getWidth() - 1, Math.round(gx * s * sx)), y = (int) Math.min(img.getHeight() - 1, Math.round(gy * s * sx));
                    int p = img.getRGB(x, y), r = p >> 16 & 0xFF, g = p >> 8 & 0xFF, b = p & 0xFF;
                    total++;
                    if (r > 110 && r > g * 2.2 && r > b * 2.2) red++;
                    if (r > 200 && g > 200 && b > 200) bright++;
                }
            }
            System.out.println("[mc-viewer test] view=" + view.w + "x" + view.h + " red=" + red + " bright=" + bright + " of " + total);
            check(red > 100, "빨간 콘크리트 블록이 뷰어 안에 그려져야 한다(빨간 픽셀 " + red + "/" + total + ")");
            check(bright > 100, "하얀 콘크리트 바닥이 뷰어 안에 그려져야 한다(밝은 픽셀 " + bright + "/" + total + ")");

            // 같은 장면에 소 한 마리와 잔디 블록을 더하면 뷰어 안의 픽셀이 눈에 띄게 달라져야 한다(엔티티가 실제로 그려진다).
            ctx.runOnClient(mc -> UiOpener.open("gt_mcv2", base, false));
            ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen scr && scr.uiId().equals("gt_mcv2"));
            ctx.waitTicks(60);
            BufferedImage img2 = read(ctx.takeScreenshot("mc-viewer-entity"));
            int diff = 0;
            for (int gy = view.y; gy < view.y + view.h; gy++) {
                for (int gx = view.x; gx < view.x + view.w; gx++) {
                    int x = (int) Math.min(img.getWidth() - 1, Math.round(gx * s * sx)), y = (int) Math.min(img.getHeight() - 1, Math.round(gy * s * sx));
                    int a = img.getRGB(x, y), b = img2.getRGB(x, y);
                    int d = Math.abs((a >> 16 & 0xFF) - (b >> 16 & 0xFF)) + Math.abs((a >> 8 & 0xFF) - (b >> 8 & 0xFF)) + Math.abs((a & 0xFF) - (b & 0xFF));
                    if (d > 60) diff++;
                }
            }
            System.out.println("[mc-viewer test] entity diff=" + diff);
            check(diff > 400, "소와 잔디가 더해진 장면은 달라 보여야 한다(달라진 픽셀 " + diff + ")");

            // 틱 시뮬레이션: 위젯이 그려지는 동안 월드 틱이 흐르고, 스크립트의 onTick 이 불려 문서가 바뀐다(위젯 → 스크립트 스레드 → 렌더 스레드).
            ctx.runOnClient(mc -> UiOpener.open("gt_mcv3", base, false));
            ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen scr && scr.uiId().equals("gt_mcv3"));
            ctx.waitTicks(80);
            String shown = ctx.computeOnClient(mc -> ((UiScreen) mc.gui.screen()).document().query("#t").text());
            System.out.println("[mc-viewer test] onTick label=" + shown);
            check(Integer.parseInt(shown.trim()) > 20, "onTick 이 계속 불려야 한다(레이블 " + shown + ")");

            // 상호작용: 스크립트가 project 로 알려 준 화면 좌표(빨간 블록 중심)에 마우스를 올리고 클릭하면 그 블록이 맞아야 한다.
            // 블록 엔티티(상자·침대·표지판 ...)는 블록 모델이 비어 있어 전용 렌더러가 그린다: 같은 바닥에 그것들을 놓으면 화면이 눌러 달라진다.
            BufferedImage plain = openAndShoot(ctx, "gt_mcv6", "mc-viewer-be-plain");
            BufferedImage rich = openAndShoot(ctx, "gt_mcv5", "mc-viewer-block-entities");
            LayoutBox bv = ctx.computeOnClient(mc -> find(((UiScreen) mc.gui.screen()).document().layout(), "view"));
            int beDiff = 0;
            for (int gy = bv.y; gy < bv.y + bv.h; gy++) {
                for (int gx = bv.x; gx < bv.x + bv.w; gx++) {
                    int x = (int) Math.min(plain.getWidth() - 1, Math.round(gx * s * sx)), y = (int) Math.min(plain.getHeight() - 1, Math.round(gy * s * sx));
                    int a = plain.getRGB(x, y), b = rich.getRGB(x, y);
                    int d = Math.abs((a >> 16 & 0xFF) - (b >> 16 & 0xFF)) + Math.abs((a >> 8 & 0xFF) - (b >> 8 & 0xFF)) + Math.abs((a & 0xFF) - (b & 0xFF));
                    if (d > 60) beDiff++;
                }
            }
            System.out.println("[mc-viewer test] blockEntity diff=" + beDiff);
            check(beDiff > 1500, "블록 엔티티(상자·침대·표지판)가 그려져야 한다(달라진 픽셀 " + beDiff + ")");

            // 엔티티 맞히기 + NBT 수정: 소를 호버/클릭하면 이벤트가 오고, 클릭 때 병합한 NBT 가 진짜 엔티티에 적용되어 getNbt 에 보인다.
            ctx.runOnClient(mc -> UiOpener.open("gt_mcv7", base, false));
            ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen scr && scr.uiId().equals("gt_mcv7"));
            ctx.waitTicks(40);
            String[] cxy = text(ctx, "#p").split(",");
            double gs = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
            var inp = ctx.getInput();
            inp.setCursorPos(Integer.parseInt(cxy[0].trim()) * gs, Integer.parseInt(cxy[1].trim()) * gs);
            ctx.waitTicks(5);
            System.out.println("[mc-viewer test] " + text(ctx, "#h") + " / nbt " + text(ctx, "#n"));
            check(text(ctx, "#h").equals("hover minecraft:cow"), "소 위에서 호버가 와야 한다: " + text(ctx, "#h"));
            check(text(ctx, "#n").equals("plain"), "처음엔 어른 소다: " + text(ctx, "#n"));
            check(text(ctx, "#s").equals("calf"), "소환할 때 준 NBT({Age:-24000})가 적용되어 새끼여야 한다: " + text(ctx, "#s"));
            BufferedImage cowBefore = read(ctx.takeScreenshot("mc-viewer-cow-adult"));
            inp.pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
            ctx.waitTicks(20);
            System.out.println("[mc-viewer test] " + text(ctx, "#c") + " / nbt " + text(ctx, "#n"));
            check(text(ctx, "#c").startsWith("click ") && text(ctx, "#c").endsWith(" minecraft:cow"), "소 클릭 이벤트: " + text(ctx, "#c"));
            check(text(ctx, "#n").equals("merged"), "병합한 NBT(Age, CustomName)가 엔티티에 적용되어 getNbt 에 보여야 한다: " + text(ctx, "#n"));
            inp.setCursorPos(2, 2);
            ctx.waitTicks(5);
            BufferedImage cowAfter = read(ctx.takeScreenshot("mc-viewer-cow-baby"));
            LayoutBox cv = ctx.computeOnClient(mc -> find(((UiScreen) mc.gui.screen()).document().layout(), "view"));
            int cowDiff = 0;
            for (int gy = cv.y; gy < cv.y + cv.h; gy++) {
                for (int gx = cv.x; gx < cv.x + cv.w; gx++) {
                    int x = (int) Math.min(cowBefore.getWidth() - 1, Math.round(gx * s * sx)), y = (int) Math.min(cowBefore.getHeight() - 1, Math.round(gy * s * sx));
                    int a = cowBefore.getRGB(x, y), b = cowAfter.getRGB(x, y);
                    int d = Math.abs((a >> 16 & 0xFF) - (b >> 16 & 0xFF)) + Math.abs((a >> 8 & 0xFF) - (b >> 8 & 0xFF)) + Math.abs((a & 0xFF) - (b & 0xFF));
                    if (d > 60) cowDiff++;
                }
            }
            System.out.println("[mc-viewer test] cow nbt diff=" + cowDiff);
            check(cowDiff > 300, "NBT 로 새끼 소로 바꾸면 화면이 달라져야 한다(달라진 픽셀 " + cowDiff + ")");

            // 이름표: 같은 장면에 이름만 다르면 소 머리 위에 글자(이름표)가 생겨 화면이 조금 달라진다(바닐라의 거리 판정 때문에 한동안 안 보이던 부분).
            BufferedImage unnamed = openAndShoot(ctx, "gt_mcv8a", "mc-viewer-tag-none");
            BufferedImage named = openAndShoot(ctx, "gt_mcv8b", "mc-viewer-tag-named");
            LayoutBox tv = ctx.computeOnClient(mc -> find(((UiScreen) mc.gui.screen()).document().layout(), "view"));
            int tagDiff = diff(unnamed, named, tv, s, sx);
            System.out.println("[mc-viewer test] name tag diff=" + tagDiff);
            check(tagDiff > 60 && tagDiff < 6000, "이름표(작은 글자 상자)만큼만 달라져야 한다(달라진 픽셀 " + tagDiff + ")");
            // 조명 속성: light="flat" 은 기본(3d)과 면 밝기가 달라진다.
            BufferedImage flat = openAndShoot(ctx, "gt_mcv8c", "mc-viewer-light-flat");
            int lightDiff = diff(unnamed, flat, tv, s, sx);
            System.out.println("[mc-viewer test] light flat diff=" + lightDiff);
            check(lightDiff > 500, "light=\"flat\" 이면 조명이 달라져 화면이 달라져야 한다(달라진 픽셀 " + lightDiff + ")");

            // 뷰어 id 로 연결: 한 월드를 뷰어 a, b 가 서로 다른 카메라로 보고, 연결 안 된 뷰어(stray)는 경고가 난다.
            BufferedImage two = openAndShoot(ctx, "gt_mcv9", "mc-viewer-two-viewers");
            LayoutBox va = ctx.computeOnClient(mc -> find(((UiScreen) mc.gui.screen()).document().layout(), "a"));
            LayoutBox vb = ctx.computeOnClient(mc -> find(((UiScreen) mc.gui.screen()).document().layout(), "b"));
            int redA = redCount(two, va, s, sx), redB = redCount(two, vb, s, sx);
            System.out.println("[mc-viewer test] viewers red a=" + redA + " b=" + redB);
            check(redA > 50 && redB > 50, "두 뷰어 모두 같은 월드(빨간 블록)를 그려야 한다: a=" + redA + " b=" + redB);
            int viewDiff = 0;
            for (int gy = 0; gy < va.h; gy++) {
                for (int gx = 0; gx < va.w; gx++) {
                    int x1 = (int) Math.round((va.x + gx) * s * sx), y1 = (int) Math.round((va.y + gy) * s * sx);
                    int x2 = (int) Math.round((vb.x + gx) * s * sx), y2 = (int) Math.round((vb.y + gy) * s * sx);
                    int p = two.getRGB(Math.min(two.getWidth() - 1, x1), Math.min(two.getHeight() - 1, y1)), q = two.getRGB(Math.min(two.getWidth() - 1, x2), Math.min(two.getHeight() - 1, y2));
                    int d = Math.abs((p >> 16 & 0xFF) - (q >> 16 & 0xFF)) + Math.abs((p >> 8 & 0xFF) - (q >> 8 & 0xFF)) + Math.abs((p & 0xFF) - (q & 0xFF));
                    if (d > 60) viewDiff++;
                }
            }
            System.out.println("[mc-viewer test] viewer a vs b diff=" + viewDiff);
            check(viewDiff > 1500, "뷰어마다 카메라가 달라 같은 월드가 다르게 보여야 한다(달라진 픽셀 " + viewDiff + ")");
            // 경고는 한 번만 나고 6초 뒤 사라진다(Diagnostics.TTL_MS): 느린 실행에서는 위의 기다림·스크린샷 사이에 지나가므로, 다시 열고 경고가 나기를 기다린다
            ctx.runOnClient(mc -> UiOpener.open("gt_mcv9", base, false));
            ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen scr && scr.uiId().equals("gt_mcv9")
                    && scr.document().warnings().stream().anyMatch(m -> m.contains("id=\"stray\"")), 200);
            java.util.List<String> viewerWarnings = ctx.computeOnClient(mc -> ((UiScreen) mc.gui.screen()).document().warnings());
            System.out.println("[mc-viewer test] warnings=" + viewerWarnings);
            check(viewerWarnings.stream().anyMatch(m -> m.contains("id=\"stray\"")), "연결 안 된 뷰어(stray)에 경고가 나야 한다: " + viewerWarnings);
            // 각 뷰어의 project 좌표를 클릭하면 이벤트에 그 뷰어 id 가 실려 온다(다시 열었으므로 스크립트가 좌표를 쓸 때까지 기다린다).
            ctx.waitFor(mc -> text(mc, "#pa").contains(",") && text(mc, "#pb").contains(","), 200);
            double scale9 = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
            var in9 = ctx.getInput();
            for (String id : new String[] {"a", "b"}) {
                String[] xy9 = text(ctx, id.equals("a") ? "#pa" : "#pb").split(",");
                in9.setCursorPos(Integer.parseInt(xy9[0].trim()) * scale9, Integer.parseInt(xy9[1].trim()) * scale9);
                ctx.waitTicks(5);
                in9.pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
                ctx.waitTicks(10);
                String clicked = text(ctx, "#c");
                System.out.println("[mc-viewer test] " + clicked);
                check(clicked.startsWith("click " + id + " 2,1,2,"), "뷰어 " + id + " 의 좌표를 누르면 그 뷰어 id 와 빨간 블록이 와야 한다: " + clicked);
                if (id.equals("b")) check(clicked.endsWith(",up"), "위에서 보는 뷰어 b 는 윗면을 맞힌다: " + clicked);
            }
            in9.setCursorPos(2, 2);

            // 블록 엔티티 동작: world.setOpen 으로 상자/엔더상자 뚜껑이 열린다(월드 틱마다 뚜껑 애니메이션이 돈다).
            BufferedImage closed = openAndShoot(ctx, "gt_mcv10a", "mc-viewer-chest-closed");
            BufferedImage opened = openAndShoot(ctx, "gt_mcv10b", "mc-viewer-chest-open");
            LayoutBox chestView = ctx.computeOnClient(mc -> find(((UiScreen) mc.gui.screen()).document().layout(), "view"));
            int lidDiff = diff(closed, opened, chestView, s, sx);
            System.out.println("[mc-viewer test] chest lid diff=" + lidDiff);
            check(lidDiff > 300, "setOpen 으로 뚜껑이 열리면 화면이 달라져야 한다(달라진 픽셀 " + lidDiff + ")");

            // 셜커 상자: 열면 뚜껑이 올라간다. 종: 울리면 흔들린다(흔들림은 50틱이라 울린 직후 짧게 기다렸다 찍는다).
            BufferedImage shulkerClosed = openAndShoot(ctx, "gt_mcv12a", "mc-viewer-shulker-closed", 40);
            BufferedImage shulkerOpen = openAndShoot(ctx, "gt_mcv12b", "mc-viewer-shulker-open", 40);
            LayoutBox shulkerView = ctx.computeOnClient(mc -> find(((UiScreen) mc.gui.screen()).document().layout(), "view"));
            int shulkerDiff = diff(shulkerClosed, shulkerOpen, shulkerView, s, sx);
            System.out.println("[mc-viewer test] shulker diff=" + shulkerDiff);
            check(shulkerDiff > 150, "setOpen 으로 셜커 상자가 열리면 화면이 달라져야 한다(달라진 픽셀 " + shulkerDiff + ")");
            BufferedImage bellIdle = openAndShoot(ctx, "gt_mcv13a", "mc-viewer-bell-idle", 14);
            BufferedImage bellRung = openAndShoot(ctx, "gt_mcv13b", "mc-viewer-bell-rung", 14);
            int bellDiff = diff(bellIdle, bellRung, shulkerView, s, sx);
            System.out.println("[mc-viewer test] bell diff=" + bellDiff);
            check(bellDiff > 20, "ringBell 로 종이 울리면 흔들려서 화면이 달라져야 한다(달라진 픽셀 " + bellDiff + ")");

            // 원근 투영: 스크립트의 project 가 알려 준 큐브 중심이 실제 화면에서 빨간 픽셀의 무게중심과 맞아야 하고(렌더러와 수식이 같다),
            // 그 점을 클릭하면 그 블록이 맞는다(원근 레이캐스트).
            BufferedImage persp = openAndShoot(ctx, "gt_mcv14", "mc-viewer-perspective");
            LayoutBox pv = ctx.computeOnClient(mc -> find(((UiScreen) mc.gui.screen()).document().layout(), "view"));
            String[] pxy = text(ctx, "#p").split(",");
            double projX = Double.parseDouble(pxy[0].trim()), projY = Double.parseDouble(pxy[1].trim());
            double sumX = 0, sumY = 0;
            int nRed = 0;
            for (int gy = pv.y; gy < pv.y + pv.h; gy++) {
                for (int gx = pv.x; gx < pv.x + pv.w; gx++) {
                    int x = (int) Math.min(persp.getWidth() - 1, Math.round(gx * s * sx)), y = (int) Math.min(persp.getHeight() - 1, Math.round(gy * s * sx));
                    int pp = persp.getRGB(x, y), r = pp >> 16 & 0xFF, g = pp >> 8 & 0xFF, b = pp & 0xFF;
                    if (r > 55 && r > g * 2.2 && r > b * 2.2) {
                        sumX += gx;
                        sumY += gy;
                        nRed++;
                    }
                }
            }
            check(nRed > 200, "원근 투영에서도 빨간 큐브가 그려져야 한다(빨간 픽셀 " + nRed + ")");
            double cenX = sumX / nRed, cenY = sumY / nRed;
            System.out.println("[mc-viewer test] perspective project=" + projX + "," + projY + " red centroid=" + Math.round(cenX) + "," + Math.round(cenY) + " n=" + nRed);
            check(Math.abs(cenX - projX) < 14 && Math.abs(cenY - projY) < 14, "project 좌표(" + projX + "," + projY + ")와 화면의 빨간 큐브 무게중심(" + Math.round(cenX) + "," + Math.round(cenY) + ")이 맞아야 한다");
            // 중심에서 벗어난 돼지: project 좌표와 분홍 픽셀 무게중심이 맞으면 좌우/상하가 뒤집히지 않았다는 뜻이다.
            String[] qxy = text(ctx, "#q").split(",");
            double qx = Double.parseDouble(qxy[0].trim()), qy = Double.parseDouble(qxy[1].trim()), pinkX = 0, pinkY = 0;
            int nPink = 0;
            for (int gy = pv.y; gy < pv.y + pv.h; gy++) {
                for (int gx = pv.x; gx < pv.x + pv.w; gx++) {
                    int x = (int) Math.min(persp.getWidth() - 1, Math.round(gx * s * sx)), y = (int) Math.min(persp.getHeight() - 1, Math.round(gy * s * sx));
                    int pp = persp.getRGB(x, y), r = pp >> 16 & 0xFF, g = pp >> 8 & 0xFF, b = pp & 0xFF;
                    if (r > 170 && r - g > 40 && r - b > 40 && g > 90 && b > 90 && Math.abs(g - b) < 40) {
                        pinkX += gx;
                        pinkY += gy;
                        nPink++;
                    }
                }
            }
            check(nPink > 30, "원근 투영에서 돼지(분홍색)가 그려져야 한다(" + nPink + ")");
            pinkX /= nPink;
            pinkY /= nPink;
            System.out.println("[mc-viewer test] perspective pig project=" + qx + "," + qy + " pink centroid=" + Math.round(pinkX) + "," + Math.round(pinkY) + " n=" + nPink);
            check(Math.abs(pinkX - qx) < 16 && Math.abs(pinkY - qy) < 16, "돼지의 project 좌표(" + qx + "," + qy + ")와 화면의 분홍 무게중심(" + Math.round(pinkX) + "," + Math.round(pinkY) + ")이 맞아야 한다(좌우/상하 반전 확인)");
            double gs14 = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
            ctx.getInput().setCursorPos(projX * gs14, projY * gs14);
            ctx.waitTicks(5);
            ctx.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
            ctx.waitTicks(10);
            System.out.println("[mc-viewer test] perspective " + text(ctx, "#c"));
            check(text(ctx, "#c").equals("click 2,1,2"), "원근 투영에서 project 좌표를 클릭하면 그 블록이 맞아야 한다: " + text(ctx, "#c"));
            ctx.getInput().setCursorPos(2, 2);

            // 바이옴 색조: 같은 잔디 바닥이 바이옴에 따라 다른 색이 된다(기본=초록, 사막=누런 갈색, 정글=짙은 초록). 영역으로 반반 나눌 수도 있다.
            BufferedImage grassDefault = openAndShoot(ctx, "gt_mcv15a", "mc-viewer-biome-default");
            BufferedImage grassDesert = openAndShoot(ctx, "gt_mcv15b", "mc-viewer-biome-desert");
            BufferedImage grassSplit = openAndShoot(ctx, "gt_mcv15c", "mc-viewer-biome-split");
            LayoutBox gv = ctx.computeOnClient(mc -> find(((UiScreen) mc.gui.screen()).document().layout(), "view"));
            double rgDefault = grassRatio(grassDefault, gv, 0, 1, s, sx), rgDesert = grassRatio(grassDesert, gv, 0, 1, s, sx);
            double rgLeft = grassRatio(grassSplit, gv, 0, 0.5, s, sx), rgRight = grassRatio(grassSplit, gv, 0.5, 1, s, sx);
            System.out.println("[mc-viewer test] biome r/g default=" + rgDefault + " desert=" + rgDesert + " split left=" + rgLeft + " right=" + rgRight);
            check(rgDesert > rgDefault + 0.03, "사막의 잔디는 기본(초록)보다 누렇다(r/g 기본 " + rgDefault + ", 사막 " + rgDesert + ")");
            check(Math.abs(rgLeft - rgRight) > 0.08, "영역으로 나눈 바이옴(사막|정글)은 좌우 잔디 색이 달라야 한다(" + rgLeft + " vs " + rgRight + ")");

            // 반투명 정렬: 앞뒤로 겹친 색유리(뒤에는 흰 벽)는 "가까운 쪽 색이 우세"해야 한다. 빨강이 앞인 뷰(yaw 0)가 파랑이 앞인 뷰(yaw 180)보다
            // r − b 가 커야 한다(그리기 순서가 거리와 무관하면 두 뷰 중 하나가 거꾸로 섞여 이 차이가 사라지거나 뒤집힌다). 정사영·원근 모두.
            double[] rbScore = new double[4];
            String[] glassScenes = {"gt_mcv16a", "gt_mcv16b", "gt_mcv16c", "gt_mcv16d"};
            for (int gi = 0; gi < 4; gi++) {
                BufferedImage glass = openAndShoot(ctx, glassScenes[gi], "mc-viewer-glass-" + glassScenes[gi]);
                LayoutBox gl = ctx.computeOnClient(mc -> find(((UiScreen) mc.gui.screen()).document().layout(), "view"));
                double r = 0, b = 0;
                int n = 0;
                for (int dy = -3; dy <= 3; dy++) {
                    for (int dx = -3; dx <= 3; dx++) {
                        int x = (int) Math.round((gl.x + gl.w / 2 + dx) * s * sx), y = (int) Math.round((gl.y + gl.h / 2 + dy) * s * sx);
                        int p = glass.getRGB(x, y);
                        r += p >> 16 & 0xFF;
                        b += p & 0xFF;
                        n++;
                    }
                }
                rbScore[gi] = (r - b) / n;
            }
            System.out.println("[mc-viewer test] glass r-b ortho red-near=" + rbScore[0] + " blue-near=" + rbScore[1] + " | perspective red-near=" + rbScore[2] + " blue-near=" + rbScore[3]);
            check(rbScore[0] > rbScore[1] + 6, "정사영: 빨간 유리가 앞인 뷰가 파란 유리가 앞인 뷰보다 더 붉어야 한다(" + rbScore[0] + " vs " + rbScore[1] + ")");
            check(rbScore[2] > rbScore[3] + 6, "원근: 빨간 유리가 앞인 뷰가 파란 유리가 앞인 뷰보다 더 붉어야 한다(" + rbScore[2] + " vs " + rbScore[3] + ")");

            // 소리: 종/상자/엔더상자/셜커 상자 이벤트는 각각 소리를 정확히 한 번 낸다(여러 번 그려도, 렌더러가 여럿이어도). 음소거하면 나지 않는다.
            net.minecraft.client.sounds.SoundEventListener noop = (sound, events, range) -> { };
            ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.viewer.McViewerSounds.clearRecent());
            openAndShoot(ctx, "gt_mcv18a", "mc-viewer-sounds", 60);
            java.util.List<String> played = dev.magyul.betteruiux.mc26.viewer.McViewerSounds.recent();
            System.out.println("[mc-viewer test] sounds=" + played);
            for (String id : new String[] {"minecraft:block.bell.use", "minecraft:block.chest.open", "minecraft:block.ender_chest.open", "minecraft:block.shulker_box.open"}) {
                check(java.util.Collections.frequency(played, id) == 1, "소리 " + id + " 는 정확히 한 번 나야 한다: " + played);
            }
            ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.viewer.McViewerSounds.clearRecent());
            openAndShoot(ctx, "gt_mcv18b", "mc-viewer-sounds-muted", 60);
            java.util.List<String> mutedPlayed = dev.magyul.betteruiux.mc26.viewer.McViewerSounds.recent();
            System.out.println("[mc-viewer test] muted sounds=" + mutedPlayed);
            check(mutedPlayed.isEmpty(), "world.setMuted(true) 이면 소리가 나면 안 된다: " + mutedPlayed);

            // 월드 의존 블록 엔티티: 비콘은 아래 피라미드가 있어야 빔이 나오고(가상 레벨이 뷰어 월드의 블록을 읽는다), 스포너는 안의 몹을 보여 준다.
            BufferedImage beamOn = openAndShoot(ctx, "gt_mcv19a", "mc-viewer-beacon-pyramid", 140);
            BufferedImage beamOff = openAndShoot(ctx, "gt_mcv19b", "mc-viewer-beacon-nopyramid", 140);
            LayoutBox beaconView = ctx.computeOnClient(mc -> find(((UiScreen) mc.gui.screen()).document().layout(), "view"));
            int beamDiff = diff(beamOn, beamOff, beaconView, s, sx);
            System.out.println("[mc-viewer test] beacon beam diff=" + beamDiff);
            check(beamDiff > 400, "철 피라미드 위의 비콘은 빔을 쏴야 한다(피라미드 없는 비콘과 달라진 픽셀 " + beamDiff + ")");
            BufferedImage mobOn = openAndShoot(ctx, "gt_mcv19c", "mc-viewer-spawner-mob", 60);
            BufferedImage mobOff = openAndShoot(ctx, "gt_mcv19d", "mc-viewer-spawner-empty", 60);
            int mobDiff = diff(mobOn, mobOff, beaconView, s, sx);
            System.out.println("[mc-viewer test] spawner mob diff=" + mobDiff);
            check(mobDiff > 30, "스포너 안에 몹이 보여야 한다(몹 데이터 없는 스포너와 달라진 픽셀 " + mobDiff + ")");

            // 유체: 같은 웅덩이에 물과 용암을 부으면 파란 픽셀(물)과 주황 픽셀(용암)이 눈에 띄게 늘어난다(위에서 내려다본 장면, 나머지는 같다).
            BufferedImage poolsFull = openAndShoot(ctx, "gt_mcv20a", "mc-viewer-fluids");
            BufferedImage poolsEmpty = openAndShoot(ctx, "gt_mcv20b", "mc-viewer-fluids-empty");
            LayoutBox fv = ctx.computeOnClient(mc -> find(((UiScreen) mc.gui.screen()).document().layout(), "view"));
            int blueFull = colorCount(poolsFull, fv, s, sx, 0), blueEmpty = colorCount(poolsEmpty, fv, s, sx, 0);
            int lavaFull = colorCount(poolsFull, fv, s, sx, 1), lavaEmpty = colorCount(poolsEmpty, fv, s, sx, 1);
            System.out.println("[mc-viewer test] fluids blue " + blueEmpty + " -> " + blueFull + ", lava " + lavaEmpty + " -> " + lavaFull);
            check(blueFull - blueEmpty > 800, "물이 파랗게 그려져야 한다(파란 픽셀 " + blueEmpty + " → " + blueFull + ")");
            check(lavaFull - lavaEmpty > 300, "용암이 주황색으로 그려져야 한다(주황 픽셀 " + lavaEmpty + " → " + lavaFull + ")");

            // 전도체 활성: 물 속에서 틀이 충분하면 눈이 열리고 껍질이 돈다(중앙 영역이 비활성일 때와 달라야 한다). 월드를 읽는 틱(물/틀 판정)이 가상 레벨에서 돈다는 뜻.
            BufferedImage conduitOn = openAndShoot(ctx, "gt_mcv21a", "mc-viewer-conduit-active", 140);
            BufferedImage conduitOff = openAndShoot(ctx, "gt_mcv21b", "mc-viewer-conduit-inactive", 140);
            LayoutBox cvw = ctx.computeOnClient(mc -> find(((UiScreen) mc.gui.screen()).document().layout(), "view"));
            int conduitDiff = diff(conduitOn, conduitOff, cvw.x + cvw.w / 2 - 14, cvw.y + cvw.h / 2 - 14, 28, 28, s, sx);
            System.out.println("[mc-viewer test] conduit centre diff=" + conduitDiff + " (참고용: 전도체가 몇 픽셀뿐이라 단언하지 않는다. 스크린샷 conduit-active/inactive 로 눈으로 확인)");

            BufferedImage walked = openAndShoot(ctx, "gt_mcv22a", "mc-viewer-walk-moved", 100);
            BufferedImage stood = openAndShoot(ctx, "gt_mcv22b", "mc-viewer-walk-still", 100);
            LayoutBox wv = ctx.computeOnClient(mc -> find(((UiScreen) mc.gui.screen()).document().layout(), "view"));
            int walkDiff = diff(walked, stood, wv, s, sx);
            System.out.println("[mc-viewer test] walk diff=" + walkDiff);
            check(walkDiff > 300, "moveTo 로 걸어간 소는 가만히 선 소와 화면이 달라야 한다(달라진 픽셀 " + walkDiff + ")");

            BufferedImage landed = openAndShoot(ctx, "gt_mcv23a", "mc-viewer-physics-landed", 120);
            BufferedImage floating = openAndShoot(ctx, "gt_mcv23b", "mc-viewer-physics-floating", 120);
            LayoutBox physv = ctx.computeOnClient(mc -> find(((UiScreen) mc.gui.screen()).document().layout(), "view"));
            int physicsDiff = diff(landed, floating, physv, s, sx);
            System.out.println("[mc-viewer test] physics diff=" + physicsDiff);
            check(physicsDiff > 300, "물리를 켠 소는 바닥으로 떨어져 공중에 뜬 소와 화면이 달라야 한다(달라진 픽셀 " + physicsDiff + ")");

            ctx.runOnClient(mc -> UiOpener.open("gt_mcv4", base, false));
            ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen scr && scr.uiId().equals("gt_mcv4"));
            ctx.waitTicks(40);
            String proj = text(ctx, "#p");
            System.out.println("[mc-viewer test] project=" + proj);
            String[] xy = proj.split(",");
            check(xy.length == 2, "project 결과가 있어야 한다: " + proj);
            int px = Integer.parseInt(xy[0].trim()), py = Integer.parseInt(xy[1].trim());
            double guiScale = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
            var in = ctx.getInput();
            in.setCursorPos(px * guiScale, py * guiScale);
            ctx.waitTicks(5);
            String hover = text(ctx, "#h");
            System.out.println("[mc-viewer test] " + hover);
            check(hover.startsWith("hover 2,1,2"), "마우스 아래 블록이 빨간 블록이어야 한다: " + hover);
            in.pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
            ctx.waitTicks(10);
            String click = text(ctx, "#c");
            System.out.println("[mc-viewer test] " + click);
            check(click.startsWith("click 2,1,2,"), "클릭한 블록이 빨간 블록이어야 한다: " + click);
            in.setCursorPos(px * guiScale, (py - 90) * guiScale);                 // 월드 바깥(위쪽)
            ctx.waitTicks(5);
            check(text(ctx, "#h").equals("hover none"), "빈 곳에서는 호버가 풀려야 한다: " + text(ctx, "#h"));

            // 유체 흐름: 원천 하나가 수조 바닥으로 퍼져 파란 픽셀이 크게 늘고, 세 칸 옆은 level=3 의 흐르는 물이 된다.
            BufferedImage flowOn = openAndShoot(ctx, "gt_mcv30a", "mc-viewer-flow-on", 120);
            String flowed = text(ctx, "#f");
            BufferedImage flowOff = openAndShoot(ctx, "gt_mcv30b", "mc-viewer-flow-off", 120);
            LayoutBox flv = ctx.computeOnClient(mc -> find(((UiScreen) mc.gui.screen()).document().layout(), "view"));
            int blueOn = colorCount(flowOn, flv, s, sx, 0), blueOff = colorCount(flowOff, flv, s, sx, 0);
            System.out.println("[mc-viewer test] fluid flow blue " + blueOff + " -> " + blueOn + ", (8,1,5)=" + flowed + " / off " + text(ctx, "#f"));
            check(flowed.equals("minecraft:water[level=3]"), "흐름을 켜면 세 칸 옆은 level=3 의 물이어야 한다: " + flowed);
            check(text(ctx, "#f").equals("minecraft:air"), "흐름을 안 켜면 물은 퍼지지 않는다: " + text(ctx, "#f"));
            check(blueOn > blueOff * 4 + 500, "퍼진 물이 그려져야 한다(파란 픽셀 " + blueOff + " → " + blueOn + ")");

            // 길찾기: pathTo 로 벽을 돌아 한 칸 높은 단 위(9,2,2)에 도착하고(진짜 충돌 모양으로 물리가 돈다), 서 있는 장면과 화면이 다르다.
            BufferedImage pathed = openAndShoot(ctx, "gt_mcv31a", "mc-viewer-path-arrived", 260);
            String pathResult = text(ctx, "#r"), pathAt = text(ctx, "#a");
            BufferedImage unpathed = openAndShoot(ctx, "gt_mcv31b", "mc-viewer-path-still", 60);
            LayoutBox pathView = ctx.computeOnClient(mc -> find(((UiScreen) mc.gui.screen()).document().layout(), "view"));
            int pathDiff = diff(pathed, unpathed, pathView, s, sx);
            System.out.println("[mc-viewer test] pathTo " + pathResult + " -> " + pathAt + ", diff=" + pathDiff);
            check(pathResult.equals("path true"), "길을 찾아야 한다: " + pathResult);
            check(pathAt.equals("idle 9,2,2"), "벽을 돌아 단 위에 도착해야 한다: " + pathAt);
            check(pathDiff > 200, "걸어간 소는 서 있는 소와 다른 자리에 그려져야 한다(달라진 픽셀 " + pathDiff + ")");

            // 태양: 위에서 비춘 장면이 아래에서 비춘 장면보다 훨씬 밝고(윗면이 화면 대부분), 빛은 월드에 고정이라
            // +x 에서 오는 빛을 +x 쪽에서 보면(c) 밝고 반대쪽에서 보면(d) 어둡다(화면에 고정된 프리셋 조명이라면 두 장면이 같다).
            double[] lum = new double[4];
            String[] sunIds = {"gt_mcv33a", "gt_mcv33b", "gt_mcv33c", "gt_mcv33d"};
            for (int i = 0; i < 4; i++) {
                BufferedImage sunShot = openAndShoot(ctx, sunIds[i], "mc-viewer-sun-" + (char) ('a' + i));
                LayoutBox sv = ctx.computeOnClient(mc -> find(((UiScreen) mc.gui.screen()).document().layout(), "view"));
                long sum = 0;
                int count = 0;
                for (int gy = sv.y + sv.h / 3; gy < sv.y + sv.h * 2 / 3; gy++) {
                    for (int gx = sv.x + sv.w / 3; gx < sv.x + sv.w * 2 / 3; gx++) {
                        int p = sunShot.getRGB((int) Math.min(sunShot.getWidth() - 1, Math.round(gx * s * sx)), (int) Math.min(sunShot.getHeight() - 1, Math.round(gy * s * sx)));
                        sum += (p >> 16 & 0xFF) + (p >> 8 & 0xFF) + (p & 0xFF);
                        count++;
                    }
                }
                lum[i] = sum / (3.0 * count);
            }
            System.out.println("[mc-viewer test] sun brightness up=" + lum[0] + " down=" + lum[1] + " side-facing=" + lum[2] + " side-behind=" + lum[3]);
            check(lum[0] > lum[1] * 1.3, "태양이 위에 있으면 아래에 있을 때보다 밝아야 한다(" + lum[0] + " vs " + lum[1] + ")");
            check(lum[2] > lum[3] * 1.5, "빛은 월드에 고정: 빛이 오는 쪽에서 본 면이 반대쪽에서 본 면보다 밝아야 한다(" + lum[2] + " vs " + lum[3] + ")");

            // 레드스톤·블록 틱: 레버를 누른 장면은 램프가 켜지고(가루 세기 12), 피스톤이 빨간 블록을 한 칸 밀었고, 모래는 두 장면 모두 바닥에 내려와 있다.
            BufferedImage redstoneOn = openAndShoot(ctx, "gt_mcv35a", "mc-viewer-redstone-on", 100);
            String redstoneOnText = text(ctx, "#r");
            BufferedImage redstoneOff = openAndShoot(ctx, "gt_mcv35b", "mc-viewer-redstone-off", 100);
            String redstoneOffText = text(ctx, "#r");
            LayoutBox rsv = ctx.computeOnClient(mc -> find(((UiScreen) mc.gui.screen()).document().layout(), "view"));
            int redstoneDiff = diff(redstoneOn, redstoneOff, rsv, s, sx);
            System.out.println("[mc-viewer test] redstone on=[" + redstoneOnText + "] off=[" + redstoneOffText + "] diff=" + redstoneDiff);
            check(redstoneOnText.equals("minecraft:redstone_lamp[lit=true] 12 minecraft:red_concrete minecraft:sand"), "레버를 누르면 회로가 동작해야 한다: " + redstoneOnText);
            check(redstoneOffText.equals("minecraft:redstone_lamp 0 minecraft:air minecraft:sand"), "누르지 않으면 꺼진 채여야 한다: " + redstoneOffText);
            check(redstoneDiff > 300, "켜진 램프·가루와 밀린 블록이 그려져야 한다(달라진 픽셀 " + redstoneDiff + ")");

            // 포인터 이벤트: 소 위에서 눌러 (6.5, 6.5) 로 끌어다 놓는다. down/move/up 이 오고, 소가 그 자리로 옮겨지고, 카메라는 돌지 않는다.
            ctx.runOnClient(mc -> UiOpener.open("gt_mcv36", base, false));
            ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen scr && scr.uiId().equals("gt_mcv36"));
            ctx.waitTicks(60);
            double pgs = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
            String[] from = text(ctx, "#s").split(","), to = text(ctx, "#t").split(",");
            double fromX = Integer.parseInt(from[0].trim()), fromY = Integer.parseInt(from[1].trim()), toX = Integer.parseInt(to[0].trim()), toY = Integer.parseInt(to[1].trim());
            String yawBefore = text(ctx, "#y");
            var pin = ctx.getInput();
            pin.setCursorPos(fromX * pgs, fromY * pgs);
            ctx.waitTicks(5);
            check(text(ctx, "#e").equals("pointerenter"), "뷰어에 들어오면 pointerenter: " + text(ctx, "#e"));
            pin.holdMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
            ctx.waitTicks(3);
            for (int i = 1; i <= 8; i++) {
                pin.setCursorPos((fromX + (toX - fromX) * i / 8.0) * pgs, (fromY + (toY - fromY) * i / 8.0) * pgs);
                ctx.waitTicks(2);
            }
            ctx.waitTicks(5);
            pin.releaseMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
            ctx.waitTicks(10);
            String[] cowAt = text(ctx, "#c").split(",");
            System.out.println("[mc-viewer test] pointer " + text(ctx, "#d") + " / moves " + text(ctx, "#m") + " / " + text(ctx, "#u") + " / cow " + text(ctx, "#c") + " / yaw " + yawBefore + " -> " + text(ctx, "#y"));
            check(text(ctx, "#g").equals("cow true true"), "엔티티에 건 리스너(cow.on)가 불려야 한다(target 과 this 가 그 엔티티): " + text(ctx, "#g"));
            check(text(ctx, "#d").equals("pointerdown 0 1 entity"), "소 위에서 누르면 pointerdown(왼쪽 0, buttons 1, 엔티티): " + text(ctx, "#d"));
            check(Integer.parseInt(text(ctx, "#m")) >= 4, "끄는 동안 pointermove 가 와야 한다: " + text(ctx, "#m"));
            check(text(ctx, "#u").equals("pointerup 0 0"), "떼면 pointerup(buttons 0): " + text(ctx, "#u"));
            check(Math.abs(Double.parseDouble(cowAt[0]) - 6.5) < 0.4 && Math.abs(Double.parseDouble(cowAt[1]) - 6.5) < 0.4, "소가 끌어다 놓은 자리(6.5, 6.5)에 있어야 한다: " + text(ctx, "#c"));
            check(text(ctx, "#y").equals(yawBefore), "엔티티에서 시작한 드래그는 카메라를 돌리지 않는다: " + yawBefore + " → " + text(ctx, "#y"));
            // 빈 곳에서 시작한 드래그는 카메라를 돌리고, 휠은 onWheel 로 오되(아래로 굴리면 deltaY 양수) 확대는 꺼져 있다.
            LayoutBox ptv = ctx.computeOnClient(mc -> find(((UiScreen) mc.gui.screen()).document().layout(), "view"));
            pin.setCursorPos((ptv.x + 12) * pgs, (ptv.y + 12) * pgs);
            ctx.waitTicks(3);
            pin.holdMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
            ctx.waitTicks(2);
            for (int i = 1; i <= 5; i++) {
                pin.setCursorPos((ptv.x + 12 + i * 10) * pgs, (ptv.y + 12) * pgs);
                ctx.waitTicks(2);
            }
            pin.releaseMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
            pin.scroll(-1);
            ctx.waitTicks(10);
            System.out.println("[mc-viewer test] pointer background drag yaw " + yawBefore + " -> " + text(ctx, "#y") + " / " + text(ctx, "#d") + " / " + text(ctx, "#w"));
            check(text(ctx, "#d").equals("pointerdown 0 1 none"), "빈 곳에서는 hit 이 없다: " + text(ctx, "#d"));
            check(!text(ctx, "#y").equals(yawBefore), "빈 곳에서 시작한 드래그는 카메라를 돌린다: " + text(ctx, "#y"));
            check(text(ctx, "#w").equals("wheel 100 zoom 1"), "휠은 onWheel 로 오고 확대는 되지 않는다: " + text(ctx, "#w"));
            pin.setCursorPos(2, 2);
            ctx.waitTicks(5);
            check(text(ctx, "#e").equals("pointerleave"), "뷰어를 벗어나면 pointerleave: " + text(ctx, "#e"));

            // 그림자: 켠 장면은 기둥·지붕이 가린 바닥이 어두워져 끈 장면과 달라진다. 호퍼가 밀 4개를 통으로 옮겼고 비교기가 그 양(세기 1)을 읽는다.
            BufferedImage shadowOn = openAndShoot(ctx, "gt_mcv37a", "mc-viewer-shadows-on", 120);
            String itemsText = text(ctx, "#i");
            BufferedImage shadowOff = openAndShoot(ctx, "gt_mcv37b", "mc-viewer-shadows-off", 60);
            LayoutBox shv = ctx.computeOnClient(mc -> find(((UiScreen) mc.gui.screen()).document().layout(), "view"));
            int shadowDiff = diff(shadowOn, shadowOff, shv, s, sx);
            System.out.println("[mc-viewer test] shadows diff=" + shadowDiff + " / items " + itemsText);
            check(shadowDiff > 250, "그림자를 켜면 가려진 바닥이 어두워져야 한다(달라진 픽셀 " + shadowDiff + ")");
            check(itemsText.equals("minecraft:wheatx4 power 1"), "호퍼가 아이템을 옮기고 비교기가 읽어야 한다: " + itemsText);

            // 마네킹: 전용 함수는 마네킹에만 있고(소에는 없다), 자세·장비가 진짜 엔티티에 적용되어 NBT 에 보이고, 화면의 모습이 달라진다.
            BufferedImage mannequinPlain = openAndShoot(ctx, "gt_mcv38a", "mc-viewer-mannequin-plain", 80);
            String plainText = text(ctx, "#q");
            BufferedImage mannequinPosed = openAndShoot(ctx, "gt_mcv38b", "mc-viewer-mannequin-posed", 80);
            String posedText = text(ctx, "#q");
            LayoutBox mqv = ctx.computeOnClient(mc -> find(((UiScreen) mc.gui.screen()).document().layout(), "view"));
            int mannequinDiff = diff(mannequinPlain, mannequinPosed, mqv, s, sx);
            java.util.List<String> mannequinWarnings = ctx.computeOnClient(mc -> ((UiScreen) mc.gui.screen()).document().warnings());
            System.out.println("[mc-viewer test] mannequin plain=[" + plainText + "] posed=[" + posedText + "] diff=" + mannequinDiff + " warnings=" + mannequinWarnings);
            check(plainText.startsWith("function ") && !plainText.startsWith("function function"), "마네킹에만 전용 함수가 있어야 한다: " + plainText);
            check(plainText.endsWith("standing bare"), "기본 마네킹: " + plainText);
            check(posedText.endsWith("crouching helmet"), "자세와 장비가 엔티티에 적용되어야 한다: " + posedText);
            check(mannequinDiff > 150, "자세·장비를 바꾼 마네킹은 다르게 그려져야 한다(달라진 픽셀 " + mannequinDiff + ")");
            check(mannequinWarnings.isEmpty(), "마네킹 화면에 경고가 없어야 한다: " + mannequinWarnings);

            // 관절 각도·수레·아이템: T 자세의 마네킹은 기본 마네킹 장면과 크게 다르고, 수레는 레일 끝(x=7)까지 갔고, 아이템은 바닥에 떨어져 있다.
            BufferedImage limbs = openAndShoot(ctx, "gt_mcv39", "mc-viewer-mannequin-limbs", 100);
            String limbText = text(ctx, "#q");
            LayoutBox lbv = ctx.computeOnClient(mc -> find(((UiScreen) mc.gui.screen()).document().layout(), "view"));
            int limbPixels = 0;
            for (int gy = lbv.y; gy < lbv.y + lbv.h; gy++) {
                for (int gx = lbv.x; gx < lbv.x + lbv.w; gx++) {
                    int limbPx = limbs.getRGB((int) Math.min(limbs.getWidth() - 1, Math.round(gx * s * sx)), (int) Math.min(limbs.getHeight() - 1, Math.round(gy * s * sx)));
                    int r = limbPx >> 16 & 0xFF, g = limbPx >> 8 & 0xFF, b = limbPx & 0xFF;
                    if (r > 150 && g < 110 && b > 60 && b < 160 && r > g + 70) limbPixels++;      // 분홍으로 염색한 가죽 갑옷(0xFF3366)
                }
            }
            System.out.println("[mc-viewer test] limbs [" + limbText + "] dyed-armor pixels=" + limbPixels);
            check(limbText.equals("8 function object 1"), "수레가 레일 끝 칸(중심 x=7.5)에 서고, setLimb 은 마네킹에만 있고, 아이템은 바닥에: " + limbText);
            check(limbPixels > 40, "염색한 가죽 갑옷이 그려져야 한다(분홍 픽셀 " + limbPixels + ")");
            // 수레: 동서 레일 위에서 yaw 0(레일과 나란히), 모양을 안 준 레일은 자동으로 이어지고(동서, 오르막), 탄 마네킹이 수레와 함께 끝까지 갔다.
            String cartText = text(ctx, "#cs");
            System.out.println("[mc-viewer test] cart [" + cartText + "]");
            check(cartText.equals("0 minecraft:rail[shape=east_west] minecraft:rail[shape=ascending_east] 8"), "수레 방향·자동 레일·타기: " + cartText);
            // 관절 각도: 같은 장면에서 setLimb 만 뺀 것과 마네킹 둘레(가로세로 60)를 비교한다. 팔을 옆으로 벌리고 다리를 든 만큼 달라져야 한다.
            String[] mannequinAt = text(ctx, "#mp").split(",");
            BufferedImage noLimbs = openAndShoot(ctx, "gt_mcv39b", "mc-viewer-mannequin-nolimbs", 100);
            int limbDiff = diff(limbs, noLimbs, Integer.parseInt(mannequinAt[0].trim()) - 30, Integer.parseInt(mannequinAt[1].trim()) - 30, 60, 60, s, sx);
            System.out.println("[mc-viewer test] limb angles diff=" + limbDiff + " around " + text(ctx, "#mp"));
            check(limbDiff > 120, "setLimb 으로 관절 각도를 준 마네킹은 다르게 그려져야 한다(달라진 픽셀 " + limbDiff + ")");

            // 따라가기 + 증분 메시: 늑대가 소 곁에 와 있고, 그려진 뒤에 놓은 빨간 블록이 보인다.
            BufferedImage followed = openAndShoot(ctx, "gt_mcv34", "mc-viewer-follow", 200);
            LayoutBox fov = ctx.computeOnClient(mc -> find(((UiScreen) mc.gui.screen()).document().layout(), "view"));
            int placedRed = redCount(followed, fov, s, sx);
            System.out.println("[mc-viewer test] follow " + text(ctx, "#d") + ", " + text(ctx, "#m") + " red=" + placedRed);
            check(text(ctx, "#d").equals("near"), "늑대가 소를 따라가 가까이 있어야 한다: " + text(ctx, "#d"));
            check(text(ctx, "#m").equals("placed") && placedRed > 100, "그려진 뒤에 놓은 블록도 보여야 한다(빨간 픽셀 " + placedRed + ")");

            // 면 컬링·메시 캐시: 16384칸짜리 덩어리도 겉면만 그려 제대로 보이고(빨간 윗면), 프레임이 유지된다(참고용 fps 기록).
            inp.setCursorPos(6, 6);                                             // 입력이 한참 없으면 게임이 프레임을 30 으로 낮춘다(자리 비움 제한): 재기 전에 입력을 한 번 준다
            BufferedImage big = openAndShoot(ctx, "gt_mcv32", "mc-viewer-big-solid", 100);
            LayoutBox bigView = ctx.computeOnClient(mc -> find(((UiScreen) mc.gui.screen()).document().layout(), "view"));
            int bigRed = redCount(big, bigView, s, sx), bigFps = ctx.computeOnClient(mc -> mc.getFps());
            System.out.println("[mc-viewer test] big solid world red=" + bigRed + " fps=" + bigFps);
            check(bigRed > 150, "큰 덩어리 위의 빨간 블록이 보여야 한다(" + bigRed + ")");
            check(bigFps >= 20, "속이 찬 16384칸 월드에서 프레임이 유지되어야 한다(fps " + bigFps + ")");
            // 성능 측정(참고용 기록): 프레임 상한과 수직 동기를 풀고, 울퉁불퉁한 96x96 지형(보이는 블록 약 2만 개)을 정사영·원근으로 그릴 때의 fps.
            ctx.runOnClient(mc -> {
                mc.options.framerateLimit().set(net.minecraft.client.Options.UNLIMITED_FRAMERATE_CUTOFF);
                mc.options.enableVsync().set(false);
            });
            for (String id : new String[] {"gt_mcv32", "gt_mcv40a", "gt_mcv40b"}) {
                ctx.runOnClient(mc -> UiOpener.open(id, base, false));
                ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen scr && scr.uiId().equals(id));
                inp.setCursorPos(7, 7 + id.length());
                ctx.waitTicks(100);
                System.out.println("[PERF] mc-viewer " + id + " uncapped fps = " + ctx.computeOnClient(mc -> mc.getFps()));
            }

            // 기본 제공 데모(mc-viewer.uiml/.uijs)가 경고 없이 열리고 그려진다.
            ctx.runOnClient(mc -> UiOpener.open("mc-viewer", base, false));
            ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen scr && scr.uiId().equals("mc-viewer"));
            ctx.waitTicks(60);
            BufferedImage demo = read(ctx.takeScreenshot("mc-viewer-demo"));
            java.util.List<String> warnings = ctx.computeOnClient(mc -> ((UiScreen) mc.gui.screen()).document().warnings());
            check(warnings.isEmpty(), "데모 문서에 경고가 없어야 한다: " + warnings);
            LayoutBox dv = ctx.computeOnClient(mc -> find(((UiScreen) mc.gui.screen()).document().layout(), "view"));
            int demoRed = 0;
            for (int gy = dv.y; gy < dv.y + dv.h; gy++) {
                for (int gx = dv.x; gx < dv.x + dv.w; gx++) {
                    int x = (int) Math.min(demo.getWidth() - 1, Math.round(gx * s * sx)), y = (int) Math.min(demo.getHeight() - 1, Math.round(gy * s * sx));
                    int p = demo.getRGB(x, y), r = p >> 16 & 0xFF, g = p >> 8 & 0xFF, b = p & 0xFF;
                    if (r > 110 && r > g * 2.2 && r > b * 2.2) demoRed++;
                }
            }
            System.out.println("[mc-viewer test] demo red=" + demoRed);
            check(demoRed > 50, "데모의 빨간 블록이 그려져야 한다(" + demoRed + ")");

        }

        // 월드에 접속하지 않은 상태(타이틀 화면): 가상 레벨로 엔티티(돼지)와 블록 엔티티(상자)가 그려진다.
        ctx.waitFor(mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.TitleScreen);
        ctx.runOnClient(mc -> check(mc.level == null, "타이틀 화면에서는 진짜 월드가 없어야 한다"));
        ctx.runOnClient(mc -> UiOpener.open("gt_mcv11a", base, false));
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen scr && scr.uiId().equals("gt_mcv11a"));
        ctx.waitTicks(60);
        BufferedImage titlePlain = read(ctx.takeScreenshot("mc-viewer-title-plain"));
        ctx.runOnClient(mc -> UiOpener.open("gt_mcv11b", base, false));
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen scr && scr.uiId().equals("gt_mcv11b"));
        ctx.waitTicks(240);                                                 // 가상 레벨의 레지스트리를 백그라운드로 불러오는 시간
        BufferedImage titleRich = read(ctx.takeScreenshot("mc-viewer-title-entities"));
        LayoutBox tview = ctx.computeOnClient(mc -> find(((UiScreen) mc.gui.screen()).document().layout(), "view"));
        int ts = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        double tsx = titleRich.getWidth() / (double) ctx.computeOnClient(mc -> mc.getWindow().getWidth());
        int pinkPlain = pinkCount(titlePlain, tview, ts, tsx), pinkRich = pinkCount(titleRich, tview, ts, tsx);
        System.out.println("[mc-viewer test] title screen pig pixels plain=" + pinkPlain + " rich=" + pinkRich);
        check(pinkRich > 60 && pinkRich > pinkPlain * 4 + 20, "타이틀 화면에서도 돼지(분홍색)가 그려져야 한다(없는 장면 " + pinkPlain + ", 있는 장면 " + pinkRich + ")");
        ctx.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.TitleScreen()));      // 테스트는 타이틀 화면에서 끝나야 한다
        ctx.waitFor(mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.TitleScreen);
    }

    /** 스크린샷의 뷰어 영역에서 돼지의 분홍색 픽셀 수(타이틀 화면 배경에는 거의 없는 색). */
    private static int pinkCount(BufferedImage img, LayoutBox v, int guiScale, double sx) {
        int n = 0;
        for (int gy = v.y; gy < v.y + v.h; gy++) {
            for (int gx = v.x; gx < v.x + v.w; gx++) {
                int x = (int) Math.min(img.getWidth() - 1, Math.round(gx * guiScale * sx)), y = (int) Math.min(img.getHeight() - 1, Math.round(gy * guiScale * sx));
                int p = img.getRGB(x, y), r = p >> 16 & 0xFF, g = p >> 8 & 0xFF, b = p & 0xFF;
                if (r > 170 && r - g > 40 && r - b > 40 && g > 90 && b > 90 && Math.abs(g - b) < 40) n++;
            }
        }
        return n;
    }

    /**
     * 뷰어 영역의 가로 구간([from, to] 비율)에서 "잔디색" 픽셀(초록기가 있는 색: 흰 바닥·파란 하늘은 제외)의 평균 r/g 비.
     * 위에서 내려다본(어두운) 장면에서 기본 잔디는 약 0.77, 사막은 약 0.82(누런), 정글은 약 0.68(짙은 초록)로 측정된다.
     */
    private static double grassRatio(BufferedImage img, LayoutBox v, double from, double to, int guiScale, double sx) {
        double sum = 0;
        int n = 0;
        for (int gy = v.y; gy < v.y + v.h; gy++) {
            for (int gx = (int) (v.x + v.w * from); gx < v.x + v.w * to; gx++) {
                int x = (int) Math.min(img.getWidth() - 1, Math.round(gx * guiScale * sx)), y = (int) Math.min(img.getHeight() - 1, Math.round(gy * guiScale * sx));
                int p = img.getRGB(x, y), r = p >> 16 & 0xFF, g = p >> 8 & 0xFF, b = p & 0xFF;
                if (g > b + 30 && g > 60) {
                    sum += (double) r / g;
                    n++;
                }
            }
        }
        if (n < 100) throw new AssertionError("잔디색 픽셀이 너무 적다(" + n + ")");
        return sum / n;
    }

    /** 뷰어 영역에서 색 종류별 픽셀 수: 0 = 물의 파랑(하늘보다 짙고 초록기가 적다), 1 = 용암의 주황. */
    private static int colorCount(BufferedImage img, LayoutBox v, int guiScale, double sx, int kind) {
        int n = 0;
        for (int gy = v.y; gy < v.y + v.h; gy++) {
            for (int gx = v.x; gx < v.x + v.w; gx++) {
                int x = (int) Math.min(img.getWidth() - 1, Math.round(gx * guiScale * sx)), y = (int) Math.min(img.getHeight() - 1, Math.round(gy * guiScale * sx));
                int p = img.getRGB(x, y), r = p >> 16 & 0xFF, g = p >> 8 & 0xFF, b = p & 0xFF;
                boolean hit = kind == 0 ? b > r + 60 && b > g + 25 && b < 235 && g < 170 : r > 200 && g > 70 && g < 190 && b < 90;
                if (hit) n++;
            }
        }
        return n;
    }

    /** 스크린샷의 뷰어 영역에서 빨간 픽셀 수(빨간 콘크리트). */
    private static int redCount(BufferedImage img, LayoutBox v, int guiScale, double sx) {
        int n = 0;
        for (int gy = v.y; gy < v.y + v.h; gy++) {
            for (int gx = v.x; gx < v.x + v.w; gx++) {
                int x = (int) Math.min(img.getWidth() - 1, Math.round(gx * guiScale * sx)), y = (int) Math.min(img.getHeight() - 1, Math.round(gy * guiScale * sx));
                int p = img.getRGB(x, y), r = p >> 16 & 0xFF, g = p >> 8 & 0xFF, b = p & 0xFF;
                if (r > 55 && r > g * 2.2 && r > b * 2.2) n++;
            }
        }
        return n;
    }

    /** 두 스크린샷의 뷰어 영역에서 눈에 띄게 다른 픽셀 수. */
    private static int diff(BufferedImage a, BufferedImage b, LayoutBox v, int guiScale, double sx) {
        return diff(a, b, v.x, v.y, v.w, v.h, guiScale, sx);
    }

    /** 두 스크린샷의 GUI 좌표 사각형 안에서 눈에 띄게 다른 픽셀 수. */
    private static int diff(BufferedImage a, BufferedImage b, int rx, int ry, int rw, int rh, int guiScale, double sx) {
        int n = 0;
        for (int gy = ry; gy < ry + rh; gy++) {
            for (int gx = rx; gx < rx + rw; gx++) {
                int x = (int) Math.min(a.getWidth() - 1, Math.round(gx * guiScale * sx)), y = (int) Math.min(a.getHeight() - 1, Math.round(gy * guiScale * sx));
                int p = a.getRGB(x, y), q = b.getRGB(x, y);
                int d = Math.abs((p >> 16 & 0xFF) - (q >> 16 & 0xFF)) + Math.abs((p >> 8 & 0xFF) - (q >> 8 & 0xFF)) + Math.abs((p & 0xFF) - (q & 0xFF));
                if (d > 60) n++;
            }
        }
        return n;
    }

    private BufferedImage openAndShoot(ClientGameTestContext ctx, String id, String shotName) {
        return openAndShoot(ctx, id, shotName, 40);
    }

    private BufferedImage openAndShoot(ClientGameTestContext ctx, String id, String shotName, int waitTicks) {
        ctx.runOnClient(mc -> UiOpener.open(id, base, false));
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen scr && scr.uiId().equals(id));
        ctx.waitTicks(waitTicks);
        return read(ctx.takeScreenshot(shotName));
    }

    private static String text(net.minecraft.client.Minecraft mc, String selector) {
        return mc.gui.screen() instanceof UiScreen s && s.document().query(selector) != null ? s.document().query(selector).text() : "";
    }

    private static String text(ClientGameTestContext ctx, String selector) {
        return ctx.computeOnClient(mc -> ((UiScreen) mc.gui.screen()).document().query(selector).text());
    }

    private static LayoutBox find(LayoutBox root, String id) {
        if (id.equals(root.id())) return root;
        for (LayoutBox c : root.children) {
            LayoutBox f = find(c, id);
            if (f != null) return f;
        }
        return null;
    }

    private static BufferedImage read(Path p) {
        try {
            return ImageIO.read(p.toFile());
        } catch (IOException e) {
            throw new AssertionError("스크린샷을 읽지 못했다: " + p + " " + e, e);
        }
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
