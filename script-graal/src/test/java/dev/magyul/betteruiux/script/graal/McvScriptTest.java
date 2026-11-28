package dev.magyul.betteruiux.script.graal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.mcv.McvHost;
import dev.magyul.betteruiux.core.script.ScriptRuntime;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** 진짜 GraalJS 의 {@code mcv} 전역이 Java 월드를 동기로 조작하는지, 샌드박스가 유지되는지 확인한다. */
@Timeout(value = 60, unit = TimeUnit.SECONDS)
class McvScriptTest {
    private final McvHost host = new McvHost(1000);
    private final GraalScriptRuntime rt = new GraalScriptRuntime();

    McvScriptTest() { rt.setMcv(host::call, host::beginCall); }

    @AfterEach
    void close() { rt.close(); }

    private String call(String fn) throws Exception {
        return legacy(rt, "{\"type\":\"call\",\"fn\":\"" + fn + "\",\"event\":{},\"state\":{}}");
    }

    /**
     * 예전 JSON 메시지({"type":"call","fn":..,"event":..} / {"type":"tick",..})를 새 진입점으로 보내고,
     * 그동안 콘솔에 찍힌 줄을 이어 붙여 돌려준다(예전의 ui.log 요청 배열 대신).
     */
    static String legacy(GraalScriptRuntime r, String json) throws Exception {
        java.util.Map<?, ?> m = (java.util.Map<?, ?>) dev.magyul.betteruiux.core.script.Json.parse(json);
        java.util.List<String> lines = new java.util.ArrayList<>();
        r.setConsole((level, line) -> lines.add(line));
        try {
            if ("tick".equals(m.get("type"))) r.invoke("tick", ((Number) m.get("tick")).doubleValue(), ((Number) m.get("world")).intValue());
            else r.invoke("mcvCall", String.valueOf(m.get("fn")), m.get("event") == null ? java.util.Map.of() : m.get("event"));
        } finally {
            r.setConsole(null);
        }
        return String.join(System.lineSeparator().substring(System.lineSeparator().length() - 1), lines);
    }

    @Test
    void scriptBuildsAWorldInJavaAndReadsItBackSynchronously() throws Exception {
        rt.load("t.uijs", """
                var seen;
                function go() {
                  var w = mcv.createWorld(8, 8, 8);
                  w.setBlock(1, 1, 1, 'oak_stairs[facing=east]');
                  w.fill(0, 0, 0, 3, 0, 3, 'white_concrete');
                  seen = w.getBlock(1, 1, 1).block + '|' + w.getBlock(5, 5, 5).id;
                  var cow = w.spawnEntity(2, 1, 2, 'cow');
                  cow.setPosition(3, 1, 3);
                  cow.customName = 'Bessie';
                  var cam = w.getCamera();
                  cam.setYaw(90); cam.setProjection('perspective');
                  seen += '|' + cow.x + '|' + cow.customName + '|' + cam.get().yaw;
                  console.log(seen);
                }
                """);
        String out = call("go");
        assertTrue(out.contains("minecraft:oak_stairs[facing=east]|minecraft:air|3|Bessie|90"), out);
        var w = host.world(1);
        assertEquals(17, w.blockCount());
        assertEquals(1, w.entities().size());
    }

    @Test
    void entityMotionIsDrivenByTheWorldClock() throws Exception {
        rt.load("t.uijs", """
                var cow;
                function go() {
                  var w = mcv.createWorld(12, 4, 4);
                  cow = w.spawnEntity(1, 1, 1, 'cow');
                  cow.moveTo(5, 1, 1, 8);
                  console.log(String(cow.moving) + '|' + cow.x);
                }
                function after() { console.log(String(cow.moving) + '|' + cow.x); }
                """);
        assertTrue(call("go").contains("true|1"), "이동 계획만 걸렸을 뿐 아직 한 틱도 안 갔다");
        var w = host.world(1);
        w.advance(0, 100);
        for (int i = 1; i <= 8; i++) w.advance(i * 50_000_000L, 100);
        String out = call("after");
        assertTrue(out.contains("false|5"), out);
        assertTrue(w.entities().iterator().next().x() == 5.0);
    }

    @Test
    void physicsFieldAndJumpAreExposedToScripts() throws Exception {
        rt.load("t.uijs", """
                var cow;
                function go() {
                  var w = mcv.createWorld(8, 8, 8);
                  w.fill(0, 0, 0, 7, 0, 7, 'stone');
                  cow = w.spawnEntity(3, 3, 3, 'cow');
                  cow.physics = true;
                }
                function after() { console.log(String(cow.onGround) + '|' + cow.y); cow.jump(); }
                """);
        call("go");
        var w = host.world(1);
        w.advance(0, 100);
        for (int i = 1; i <= 40; i++) w.advance(i * 50_000_000L, 100);
        String out = call("after");
        assertTrue(out.contains("true|1"), out);
    }

    @Test
    void entitiesAreUsedDirectlyWithoutMethodsOrFieldsObjects() throws Exception {
        rt.load("t.uijs", """
                function go() {
                  var w = mcv.createWorld(6, 3, 6);
                  var cow = w.spawnEntity(1, 1, 1, 'cow', '{Age:-24000}');
                  cow.setPosition(2, 1, 3);
                  cow.x = 4;                                  // 한 축만 바꿔도 된다
                  cow.yaw = 90;
                  cow.customName = 'Bessie';
                  cow.mergeNbt('{Silent:1b}');
                  console.log('pos=' + cow.x + ',' + cow.y + ',' + cow.z + ' yaw=' + cow.yaw + ' name=' + cow.customName
                         + ' type=' + cow.type + ' id=' + cow.id + ' str=' + String(cow) + ' json=' + JSON.stringify({e: cow}));
                  var pig = w.spawnEntity(0, 1, 0, 'pig');
                  pig.remove();
                }
                """);
        String out = call("go");
        assertTrue(out.contains("pos=4,1,3 yaw=90 name=Bessie type=minecraft:cow id=1 str=Entity#1 json={\"e\":{\"id\":1}}"), out);
        var w = host.world(1);
        assertEquals(1, w.entities().size(), "remove() 로 돼지는 사라졌다");
        var cow = w.entities().iterator().next();
        assertEquals("{Age:-24000}", cow.pollPendingNbt(), "소환할 때 준 NBT 가 먼저 걸린다");
        assertEquals("{Silent:1b}", cow.pollPendingNbt());
        assertEquals(null, cow.pollPendingNbt());
    }

    @Test
    void spawnWithInvalidNbtIsRejectedAndLeavesNoEntity() throws Exception {
        rt.load("t.uijs", """
                function go() {
                  var w = mcv.createWorld(3, 3, 3);
                  try { w.spawnEntity(1, 1, 1, 'cow', 'not nbt'); } catch (e) { console.log('err:' + e.message); }
                }
                """);
        String out = call("go");
        assertTrue(out.contains("err:"), out);
        assertEquals(0, host.world(1).entities().size());
    }

    @Test
    void hostErrorsBecomeScriptExceptionsThatScriptsCanCatch() throws Exception {
        rt.load("t.uijs", "function go() { var w = mcv.createWorld(2,2,2); try { w.setBlock(9,9,9,'stone'); } catch (e) { console.log('caught:' + e.message); } }");
        assertTrue(call("go").contains("caught:"), "범위 밖 좌표는 JS 예외로 보인다");
    }

    @Test
    void hostCallBudgetResetsOnEachScriptCall() throws Exception {
        McvHost small = new McvHost(5);
        rt.setMcv(small::call, small::beginCall);
        rt.load("t.uijs", "function go() { var w = mcv.createWorld(1,1,1); for (var i = 0; i < 10; i++) w.getBlock(0,0,0); }");
        assertThrows(ScriptRuntime.ScriptException.class, () -> call("go"), "예산을 넘으면 중단");
        rt.load("t2.uijs", "function ok() { mcv.createWorld(1,1,1); }");
        call("ok");                                                    // 새 호출이라 예산이 새로 시작된다
    }

    @Test
    void scriptsCannotReachTheRawHostBridgeOrForgeRequestsByOverridingJson() throws Exception {
        rt.load("t.uijs", """
                function probe() { console.log('host:' + typeof __host); }
                function go() {
                  JSON.stringify = function () { return '{"cmd":"beginCall"}'; };
                  mcv.createWorld(1,1,1);
                }
                """);
        assertTrue(call("probe").contains("host:undefined"), "__host 는 지워진다");
        call("go");                                                    // 응답 자체는 위조되어도(기존 동작) 호스트 검증을 거친다
        assertEquals(1, host.worlds().size(), "JSON 을 덮어써도 영향이 없다(mcv 는 다리를 직접 부른다)");
    }

    @Test
    void withoutACallbackMcvFailsInsteadOfCrashing() throws Exception {
        GraalScriptRuntime bare = new GraalScriptRuntime();
        try {
            bare.load("t.uijs", "function go() { mcv.createWorld(1,1,1); }");
            assertThrows(ScriptRuntime.ScriptException.class, () -> legacy(bare, "{\"type\":\"call\",\"fn\":\"go\",\"event\":{},\"state\":{}}"));
        } finally {
            bare.close();
        }
    }

    @Test
    void projectAndRaycastAreAvailableToScripts() throws Exception {
        rt.load("t.uijs", """
                var w;
                function setup() { w = mcv.createWorld(4, 4, 4); w.setBlock(1, 1, 1, 'stone'); }
                function attachIt() { w.attach('#v'); }
                function probe() {
                  var p = w.project(1.5, 1.5, 1.5);
                  var h = p ? w.raycast(p.x, p.y) : null;
                  console.log('p=' + (p ? 'yes' : 'none') + ' hit=' + (h ? h.x + ',' + h.y + ',' + h.z + ',' + h.block : 'none'));
                }
                """);
        call("setup");
        assertTrue(call("probe").contains("p=none hit=none"), "아직 그려진 적이 없으면 null");
        host.viewer("v").setViewport(new dev.magyul.betteruiux.core.mcv.McvViewer.Viewport(0, 0, 200, 200, 20));
        call("attachIt");
        String out = call("probe");
        assertTrue(out.contains("p=yes hit=1,1,1,minecraft:stone"), out);
    }

    @Test
    void loadStructureIsAvailableToScriptsAndErrorsAreCatchable() throws Exception {
        host.setStructureLoader(name -> name.equals("one") ? ONE_STONE : null);
        rt.load("t.uijs", """
                function go() {
                  var w = mcv.createWorld(4, 4, 4);
                  var r = w.loadStructure('one', 1, 1, 1);
                  var msg = 'none';
                  try { w.loadStructure('nope'); } catch (e) { msg = e.message; }
                  console.log('blocks=' + r.blocks + ' size=' + r.size.join('x') + ' at=' + w.getBlock(1, 1, 1).id + ' err=' + msg);
                }
                """);
        String out = call("go");
        assertTrue(out.contains("blocks=1 size=1x1x1 at=minecraft:stone err="), out);
        assertTrue(out.contains("nope"), "없는 파일은 이름이 담긴 오류: " + out);
    }

    /** size 1x1x1, palette [stone], blocks [{pos [0,0,0], state 0}] — 압축 안 한 NBT. */
    private static final byte[] ONE_STONE = oneStone();

    private static byte[] oneStone() {
        try {
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            java.io.DataOutputStream o = new java.io.DataOutputStream(bos);
            o.writeByte(10);
            o.writeUTF("");
            o.writeByte(9);
            o.writeUTF("size");
            o.writeByte(3);
            o.writeInt(3);
            o.writeInt(1);
            o.writeInt(1);
            o.writeInt(1);
            o.writeByte(9);
            o.writeUTF("palette");
            o.writeByte(10);
            o.writeInt(1);
            o.writeByte(8);
            o.writeUTF("Name");
            o.writeUTF("minecraft:stone");
            o.writeByte(0);
            o.writeByte(9);
            o.writeUTF("blocks");
            o.writeByte(10);
            o.writeInt(1);
            o.writeByte(9);
            o.writeUTF("pos");
            o.writeByte(3);
            o.writeInt(3);
            o.writeInt(0);
            o.writeInt(0);
            o.writeInt(0);
            o.writeByte(3);
            o.writeUTF("state");
            o.writeInt(0);
            o.writeByte(0);
            o.writeByte(0);
            return bos.toByteArray();
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void blockEventAndSetOpenAreAvailableToScripts() throws Exception {
        rt.load("t.uijs", """
                function go() {
                  var w = mcv.createWorld(4, 4, 4);
                  w.setBlock(1, 1, 1, 'chest[facing=south]');
                  w.setOpen(1, 1, 1, true);
                  w.blockEvent(1, 1, 1, 1, 0);
                  w.setOpen(1, 1, 1);                       // 인자를 생략하면 열기
                  try { w.setOpen(3, 3, 3, true); } catch (e) { console.log('err:' + e.message); }
                }
                """);
        String out = call("go");
        assertTrue(out.contains("err:"), "블록이 없는 곳은 오류: " + out);
        var log = host.world(1).blockEventsAt(1, 1, 1);
        assertEquals(3, log.size());
        assertEquals(1, log.get(0).param());
        assertEquals(0, log.get(1).param());
        assertEquals(1, log.get(2).param());
    }

    @Test
    void ringBellSendsTheBlockEventWithTheDirection() throws Exception {
        rt.load("t.uijs", """
                function go() {
                  var w = mcv.createWorld(4, 4, 4);
                  w.setBlock(1, 1, 1, 'bell[attachment=floor,facing=north]');
                  w.ringBell(1, 1, 1);                 // 기본 north
                  w.ringBell(1, 1, 1, 'east');
                  try { w.ringBell(1, 1, 1, 'sideways'); } catch (e) { console.log('err:' + e.message); }
                }
                """);
        String out = call("go");
        assertTrue(out.contains("err:"), out);
        var log = host.world(1).blockEventsAt(1, 1, 1);
        assertEquals(2, log.size(), "잘못된 방향은 이벤트를 남기지 않는다");
        assertEquals(1, log.get(0).id());
        assertEquals(2, log.get(0).param(), "north = 2");
        assertEquals(5, log.get(1).param(), "east = 5");
    }

    @Test
    void fluidFlowPathToAndAiAreExposedToScripts() throws Exception {
        rt.load("t.uijs", """
                var w, cow, wanderer;
                function go() {
                  w = mcv.createWorld(12, 4, 12);
                  w.fill(0, 0, 0, 11, 0, 11, 'stone');
                  w.fill(6, 1, 0, 6, 2, 9, 'stone');                 // 벽(z=10,11 만 뚫림)
                  w.setBlock(2, 1, 2, 'water');
                  w.setFluidFlow(true);
                  cow = w.spawnEntity(3.5, 1, 6.5, 'cow');
                  console.log('found:' + cow.pathTo(9.5, 1, 6.5, 6) + ' blocked:' + cow.pathTo(6.5, 1, 5.5) + ' nav:' + cow.navigating);
                  wanderer = w.spawnEntity(9.5, 1, 2.5, 'pig');
                  wanderer.aiSeed = 5;
                  wanderer.ai = true;
                }
                function after() {
                  console.log('at:' + Math.round(cow.x * 2) / 2 + ',' + Math.round(cow.z * 2) / 2 + ' nav:' + cow.navigating
                      + ' water:' + w.getBlock(3, 1, 2).block + ' ai:' + wanderer.ai);
                }
                """);
        String out = call("go");
        assertTrue(out.contains("found:true blocked:false nav:true"), out);
        var w = host.world(1);
        w.advance(0, 100);
        for (int i = 1; i <= 400; i++) w.advance(i * 50_000_000L, 100);
        out = call("after");
        assertTrue(out.contains("at:9.5,6.5 nav:false water:minecraft:water[level=1] ai:true"), out);
    }

    @Test
    void sunAndFollowAreExposedToScripts() throws Exception {
        rt.load("t.uijs", """
                var w, cow, wolf;
                function go() {
                  w = mcv.createWorld(16, 4, 16);
                  w.fill(0, 0, 0, 15, 0, 15, 'stone');
                  w.setSun(0, 5, 0);
                  console.log('sun:' + w.getSun().join(','));
                  w.setSunAngle(90, 0);
                  console.log('angle:' + w.getSun().map(function (v) { return Math.round(v); }).join(','));
                  w.setFillLight(0, -1, 0);
                  w.setFillLight(null);
                  try { w.setSun(0, 0, 0); } catch (e) { console.log('err:' + e.message); }
                  w.clearSun();
                  console.log('cleared:' + w.getSun());
                  cow = w.spawnEntity(2.5, 1, 2.5, 'cow');
                  wolf = w.spawnEntity(12.5, 1, 12.5, 'wolf');
                  wolf.follow(cow, 6, 2);
                }
                function after() {
                  var dx = wolf.x - cow.x, dz = wolf.z - cow.z;
                  console.log('near:' + (Math.sqrt(dx * dx + dz * dz) <= 2.6));
                  wolf.follow(null);
                  console.log('moving:' + wolf.moving);
                  cow.avoid(wolf);
                  console.log('fleeing:' + cow.moving);
                }
                """);
        String out = call("go");
        assertTrue(out.contains("sun:0,1,0"), out);
        assertTrue(out.contains("angle:-1,0,0"), out);
        assertTrue(out.contains("err:"), out);
        assertTrue(out.contains("cleared:null"), out);
        var w = host.world(1);
        w.advance(0, 100);
        for (int i = 1; i <= 200; i++) w.advance(i * 50_000_000L, 100);
        out = call("after");
        assertTrue(out.contains("near:true"), out);
        assertTrue(out.contains("moving:false"), out);
        assertTrue(out.contains("fleeing:true"), out);
    }

    @Test
    void redstoneAndBlockTicksAreExposedToScripts() throws Exception {
        rt.load("t.uijs", """
                var w;
                function go() {
                  w = mcv.createWorld(8, 6, 3);
                  w.fill(0, 0, 0, 7, 0, 2, 'stone');
                  w.setBlock(1, 1, 1, 'lever[face=floor,facing=north]');
                  w.fill(2, 1, 1, 4, 1, 1, 'redstone_wire');
                  w.setBlock(5, 1, 1, 'redstone_lamp');
                  w.setBlock(7, 4, 1, 'sand');
                  w.setRedstone(true);
                  w.setBlockTicks(true);
                  w.setRandomTickSpeed(0);
                  w.setSimulationSeed(1);
                  console.log('lever:' + w.interact(1, 1, 1) + ' nothing:' + w.interact(0, 0, 0));
                  try { w.setRandomTickSpeed(-1); } catch (e) { console.log('err:' + e.message); }
                }
                function after() {
                  console.log('lamp:' + w.getBlock(5, 1, 1).block + ' power:' + w.getPower(5, 1, 1) + ' wire:' + w.getBlock(4, 1, 1).block.indexOf('power=13')
                      + ' sand:' + w.getBlock(7, 1, 1).id);
                }
                """);
        String out = call("go");
        assertTrue(out.contains("lever:true nothing:false"), out);
        assertTrue(out.contains("err:"), out);
        var w = host.world(1);
        w.advance(0, 100);
        for (int i = 1; i <= 20; i++) w.advance(i * 50_000_000L, 100);
        out = call("after");
        assertTrue(out.contains("lamp:minecraft:redstone_lamp[lit=true] power:13"), out);
        assertTrue(out.contains("sand:minecraft:sand"), out);
        assertTrue(!out.contains("wire:-1"), out);
    }

    @Test
    void pointerEventHandlersPickRayAndCameraControlsWorkFromScripts() throws Exception {
        rt.load("t.uijs", """
                var w;
                function go() {
                  w = mcv.createWorld(8, 4, 8);
                  w.attach('#v');
                  var cam = w.getCamera();
                  cam.setControls('none');
                  cam.setWheelZoom(false);
                  console.log('controls:' + cam.get().controls + ' wheel:' + cam.get().wheelZoom);
                  try { cam.setControls('spin'); } catch (e) { console.log('err:' + e.message); }
                }
                function probe() {
                  var s = w.project(2.5, 1, 5.5), p = w.pick(s.x, s.y, 1), r = w.ray(s.x, s.y);
                  console.log('pick:' + p.x.toFixed(2) + ',' + p.y + ',' + p.z.toFixed(2) + ' ray:' + (typeof r.dx));
                }
                function onPointerMove(e) { console.log('move:' + e.type + ' ' + e.clientX + ' ' + e.buttons + ' ' + (e.hit ? e.hit.kind : 'none')); }
                """);
        String out = call("go");
        assertTrue(out.contains("controls:none wheel:false"), out);
        assertTrue(out.contains("err:"), out);
        host.viewer("v").show(host.world(1));
        host.viewer("v").setViewport(new dev.magyul.betteruiux.core.mcv.McvViewer.Viewport(0, 0, 200, 200, 12));
        assertTrue(call("probe").contains("pick:2.50,1,5.50 ray:number"));
        String moved = legacy(rt, "{\"type\":\"call\",\"fn\":\"onPointerMove\",\"event\":{\"type\":\"pointermove\",\"clientX\":40,\"buttons\":1,\"hit\":null},\"state\":{}}");
        assertTrue(moved.contains("move:pointermove 40 1 none"), moved);
        assertTrue(!legacy(rt, "{\"type\":\"call\",\"fn\":\"onPointerDown\",\"event\":{},\"state\":{}}").contains("warn"), "핸들러가 없으면 아무 일도 없다");
    }

    @Test
    void containerItemsAndShadowsAreExposedToScripts() throws Exception {
        rt.load("t.uijs", """
                function go() {
                  var w = mcv.createWorld(4, 4, 4);
                  w.setBlock(1, 1, 1, 'chest');
                  w.setItems(1, 1, 1, [{id: 'apple', count: 5}, ['stone', 2], 'stick']);
                  console.log('added:' + w.addItem(1, 1, 1, 'apple', 3) + ' items:' + w.getItems(1, 1, 1).map(function (s) { return s.id + 'x' + s.count; }).join(','));
                  try { w.addItem(2, 1, 1, 'apple'); } catch (e) { console.log('err:' + e.message); }
                  w.setShadows(true);
                  w.setShadows(false);
                }
                """);
        String out = call("go");
        assertTrue(out.contains("added:3 items:minecraft:applex8,minecraft:stonex2,minecraft:stickx1"), out);
        assertTrue(out.contains("err:"), out);
        assertTrue(!host.world(1).shadows());
    }

    @Test
    void mannequinFunctionsAreOnlyExposedOnMannequins() throws Exception {
        rt.load("t.uijs", """
                function go() {
                  var w = mcv.createWorld(4, 4, 4);
                  var m = w.spawnEntity(1, 1, 1, 'mannequin'), cow = w.spawnEntity(2, 1, 2, 'cow'), full = w.spawnEntity(3, 1, 3, 'minecraft:mannequin');
                  console.log('types:' + typeof m.setPose + ',' + typeof full.setArmPose + ',' + typeof cow.setPose + ',' + typeof cow.setArmPose);
                  m.setPose('crouching');
                  m.setArmPose('right', 'bow_and_arrow');
                  m.setEquipment('head', 'diamond_helmet');
                  m.setSitting(true);
                  m.setWalkCycle(1.5, 0.5);
                  m.swing();
                  m.physics = true;                                   // 보통 엔티티의 필드·함수도 그대로 쓴다
                  m.on('click', function () {});
                  var s = m.getMannequin();
                  console.log('state:' + s.pose + ',' + s['arm.right'] + ',' + s['equip.head'] + ',' + s.sitting + ',' + s.walkAmount + ',' + s.swingHand);
                  try { m.setPose('flying'); } catch (e) { console.log('err:' + e.message); }
                  try { cow.setPose('crouching'); } catch (e) { console.log('cow:' + (e instanceof TypeError)); }
                }
                """);
        String out = call("go");
        assertTrue(out.contains("types:function,function,object,object") || out.contains("types:function,function,undefined,undefined"), out);
        assertTrue(out.contains("state:crouching,bow_and_arrow,minecraft:diamond_helmet,true,0.5,main"), out);
        assertTrue(out.contains("err:"), out);
        assertTrue(out.contains("cow:true"), "마네킹이 아닌 엔티티에는 함수가 없다: " + out);
        assertEquals("{pose:\"crouching\"}", host.world(1).entity(1).pollPendingNbt());
    }

    @Test
    void limbsCombatItemsAndCartsAreExposedToScripts() throws Exception {
        rt.load("t.uijs", """
                function go() {
                  var w = mcv.createWorld(12, 4, 6);
                  w.fill(0, 0, 0, 11, 0, 5, 'stone');
                  var m = w.spawnEntity(1.5, 1, 1.5, 'mannequin'), cow = w.spawnEntity(4.5, 1, 1.5, 'cow');
                  m.setLimb('rightArm', -90, 0, 15);
                  m.setEquipment('chest', 'leather_chestplate', {enchanted: true, color: 0xFF3366});
                  var s = m.getMannequin();
                  console.log('limb:' + s['limb.rightArm'].join(',') + ' glint:' + s['equipGlint.chest'] + ' color:' + s['equipColor.chest']);
                  m.clearLimbs();
                  console.log('cleared:' + (m.getMannequin()['limb.rightArm'] === undefined));
                  cow.hurt(m);
                  cow.attack(m, 4);
                  cow.tempt(m, 'wheat');
                  var item = w.dropItem(6.5, 2, 1.5, 'diamond', 3);
                  console.log('item:' + item.type + ' ' + item.count + ' ' + item.item);
                  w.fill(1, 1, 3, 9, 1, 3, 'rail[shape=east_west]');
                  var cart = w.spawnEntity(1.5, 1, 3.5, 'minecart');
                  cart.setVelocity(0.3, 0, 0);
                  try { cow.tempt(cow, 'wheat'); } catch (e) { console.log('err:' + e.message); }
                }
                """);
        String out = call("go");
        assertTrue(out.contains("limb:-90,0,15 glint:true color:" + 0xFF3366), out);
        assertTrue(out.contains("cleared:true"), out);
        assertTrue(out.contains("item:minecraft:item 3 minecraft:diamond"), out);
        assertTrue(out.contains("err:"), out);
        var w = host.world(1);
        w.advance(0, 100);
        for (int i = 1; i <= 20; i++) w.advance(i * 50_000_000L, 100);
        double cartX = 0;
        for (var e : w.entities()) if (e.type().equals("minecraft:minecart")) cartX = e.x();
        assertTrue(cartX > 5, "수레가 레일을 따라 달린다: " + cartX);
    }

    @Test
    void ridingHealthArrowsAndAutoRailsAreExposedToScripts() throws Exception {
        rt.load("t.uijs", """
                var w, cart, rider, cow;
                function go() {
                  w = mcv.createWorld(12, 4, 6);
                  w.fill(0, 0, 0, 11, 0, 5, 'stone');
                  w.fill(1, 1, 3, 9, 1, 3, 'rail');
                  console.log('shape:' + w.getBlock(4, 1, 3).block);
                  cart = w.spawnEntity(1.5, 1, 3.5, 'minecart');
                  rider = w.spawnEntity(5.5, 1, 1.5, 'mannequin');
                  rider.ride(cart);
                  cart.setVelocity(0.3, 0, 0);
                  cow = w.spawnEntity(8.5, 1, 1.5, 'cow');
                  cow.health = 3;
                  cow.hurt(null, 2);
                  var arrow = w.shootArrow(2.5, 1.8, 1.5, 1, 0);
                  console.log('riding:' + rider.riding + ' health:' + cow.health + ' dead:' + cow.dead + ' arrow:' + arrow.type);
                }
                function after() {
                  console.log('rider:' + (Math.abs(rider.x - cart.x) < 0.5) + ' cartYaw:' + cart.yaw + ' cowDead:' + cow.dead);
                  rider.dismount();
                  console.log('off:' + rider.riding);
                }
                """);
        String out = call("go");
        assertTrue(out.contains("shape:minecraft:rail[shape=east_west]"), out);
        assertTrue(out.contains("riding:true health:1 dead:false arrow:minecraft:arrow"), out);
        var w = host.world(1);
        w.advance(0, 100);
        for (int i = 1; i <= 12; i++) w.advance(i * 50_000_000L, 100);
        out = call("after");
        assertTrue(out.contains("rider:true cartYaw:0 cowDead:true"), "탄 마네킹이 수레를 따라가고, 수레는 레일과 나란하고, 화살에 맞은 소는 죽는다: " + out);
        assertTrue(out.contains("off:false"), out);
    }

    @Test
    void projectilesCartCargoAndSwingAreExposedToScripts() throws Exception {
        rt.load("t.uijs", """
                function go() {
                  var w = mcv.createWorld(12, 4, 6);
                  w.fill(0, 0, 0, 11, 0, 5, 'stone');
                  var ball = w.shoot('snowball', 1.5, 2, 1.5, 1, 0);
                  var zombie = w.spawnEntity(4.5, 1, 4.5, 'zombie');
                  zombie.swing();
                  zombie.swing('off');
                  w.fill(1, 1, 3, 9, 1, 3, 'rail');
                  var chest = w.spawnEntity(1.5, 1, 3.5, 'chest_minecart');
                  console.log('ball:' + ball.type + ' added:' + chest.addItem('coal', 5) + ' cargo:' + chest.getItems().map(function (s) { return s.id + 'x' + s.count; }).join(','));
                  var tall = mcv.createWorld(5, 24, 5);
                  var rocket = tall.shoot('firework_rocket', 2.5, 2, 2.5, [0, 1, 0], 0.5);
                  var potion = w.shoot('splash_potion', 1.5, 2, 4.5, [1, 0.5, 0], 0.6, zombie);
                  console.log('rocket:' + rocket.type + ' potion:' + potion.type);
                  try { w.shoot('snowball', 1, 1, 1, [0, 1, 0]); } catch (e) { console.log('err3'); }
                  try { w.shoot('cow', 1, 1, 1, 1, 0); } catch (e) { console.log('err1'); }
                  try { zombie.addItem('coal', 1); } catch (e) { console.log('err2'); }
                }
                """);
        String out = call("go");
        assertTrue(out.contains("ball:minecraft:snowball added:5 cargo:minecraft:coalx5"), out);
        assertTrue(out.contains("err1") && out.contains("err2"), out);
        assertTrue(out.contains("rocket:minecraft:firework_rocket potion:minecraft:splash_potion"), "방향을 [dx, dy, dz] 로 줄 수 있다: " + out);
        assertTrue(out.contains("err3"), "던지는 것은 수직으로 못 쏜다: " + out);
    }

    @Test
    void tickMessageCallsOnTick() throws Exception {
        rt.load("t.uijs", "function onTick(n, w) { console.log('tick ' + n + ' world ' + w); }");
        assertTrue(legacy(rt, "{\"type\":\"tick\",\"tick\":7,\"world\":2}").contains("tick 7 world 2"));
    }

    private String event(String fn, String eventJson) throws Exception {
        return legacy(rt, "{\"type\":\"call\",\"fn\":\"" + fn + "\",\"event\":" + eventJson + ",\"state\":{}}");
    }

    @Test
    void listenersReceiveEventsOnTheWorldAndOnMcvAndCanBeRemoved() throws Exception {
        rt.load("t.uijs", """
                var w, other;
                function onDown(e) { console.log('world:' + e.type + ':' + e.clientX + ':' + (this === w) + ':' + (e.currentTarget === w)); }
                function go() {
                  w = mcv.createWorld(4, 4, 4);
                  other = mcv.createWorld(4, 4, 4);
                  w.addEventListener('pointerdown', onDown);
                  w.addEventListener('pointerdown', onDown);                 // 같은 함수는 한 번만
                  w.on('PointerUp', function (e) { console.log('up:' + e.type); });  // 이름은 대소문자를 가리지 않는다
                  other.on('pointerdown', function () { console.log('other-world'); });
                  mcv.on('pointerdown', function (e) { console.log('mcv:' + e.world); });
                  w.on('tick', function (e) { console.log('tick:' + e.tick + ':' + e.type); });
                  w.once('wheel', function (e) { console.log('wheel-once:' + e.deltaY); });
                  w.on('blockclick', function (e) { console.log('click:' + e.type + ':' + e.x); });
                  try { w.on('pointerdown', 'nope'); } catch (err) { console.log('err:' + (err instanceof TypeError)); }
                }
                function removeOne() { w.removeEventListener('pointerdown', onDown); }
                function removeAll() { w.removeAllEventListener('pointerup'); mcv.off('pointerdown', function () {}); }
                function removeEverything() { w.removeAllEventListener(); mcv.removeAllEventListener(); }
                """);
        assertTrue(call("go").contains("err:true"));
        String down = event("onPointerDown", "{\"type\":\"pointerdown\",\"world\":1,\"clientX\":7,\"hit\":null}");
        assertEquals(1, down.split("world:pointerdown:7:true:true", -1).length - 1, "같은 리스너는 한 번만 불린다: " + down);
        assertTrue(down.contains("mcv:1"), "월드 다음에 mcv 로 전달된다: " + down);
        assertTrue(!down.contains("other-world"), "다른 월드의 리스너는 불리지 않는다: " + down);
        assertTrue(down.indexOf("world:") < down.indexOf("mcv:"), "월드가 먼저: " + down);
        assertTrue(event("onPointerUp", "{\"type\":\"pointerup\",\"world\":1}").contains("up:pointerup"));
        assertTrue(legacy(rt, "{\"type\":\"tick\",\"tick\":9,\"world\":1}").contains("tick:9:tick"));
        assertTrue(!legacy(rt, "{\"type\":\"tick\",\"tick\":9,\"world\":2}").contains("tick:9"), "다른 월드의 틱");
        assertTrue(event("onWheel", "{\"type\":\"wheel\",\"world\":1,\"deltaY\":100}").contains("wheel-once:100"));
        assertTrue(!event("onWheel", "{\"type\":\"wheel\",\"world\":1,\"deltaY\":100}").contains("wheel-once"), "once 는 한 번만");
        assertTrue(event("onBlockClick", "{\"world\":1,\"x\":3,\"block\":\"minecraft:stone\"}").contains("click:blockclick:3"), "type 이 없던 이벤트에도 type 이 붙는다");
        call("removeOne");
        down = event("onPointerDown", "{\"type\":\"pointerdown\",\"world\":1,\"clientX\":7,\"hit\":null}");
        assertTrue(!down.contains("world:") && down.contains("mcv:1"), "removeEventListener 뒤: " + down);
        call("removeAll");
        assertTrue(!event("onPointerUp", "{\"type\":\"pointerup\",\"world\":1}").contains("up:"), "removeAllEventListener(이름)");
        assertTrue(legacy(rt, "{\"type\":\"tick\",\"tick\":10,\"world\":1}").contains("tick:10"), "다른 이름의 리스너는 남는다");
        call("removeEverything");
        assertTrue(!legacy(rt, "{\"type\":\"tick\",\"tick\":11,\"world\":1}").contains("tick:11"), "이름 없이 부르면 전부 지운다");
        assertTrue(!event("onPointerDown", "{\"type\":\"pointerdown\",\"world\":1,\"hit\":null}").contains("mcv:"));
    }

    @Test
    void entityListenersBubbleToTheWorldAndCanStopPropagation() throws Exception {
        rt.load("t.uijs", """
                var w, cow, pig;
                function go() {
                  w = mcv.createWorld(4, 4, 4);
                  cow = w.spawnEntity(1, 1, 1, 'cow');
                  pig = w.spawnEntity(2, 1, 2, 'pig');
                  cow.on('click', function (e) { console.log('cow-click:' + (e.target.id === cow.id) + ':' + (this.id === cow.id)); });
                  cow.on('pointerdown', function (e) { console.log('cow-down'); e.stopPropagation(); });
                  cow.on('pointerenter', function (e) { console.log('cow-enter:' + e.type); });
                  cow.on('pointerleave', function (e) { console.log('cow-leave:' + e.type); });
                  pig.on('pointerdown', function () { console.log('pig-down'); });
                  w.on('pointerdown', function (e) { console.log('world-down:' + (e.target.id === w.id ? 'world' : 'entity')); });
                  w.on('entityclick', function (e) { console.log('world-entityclick:' + e.entity); });
                  w.on('entityhover', function (e) { console.log('world-hover:' + e.type + ':' + e.entity); });
                }
                function gone() { cow.remove(); }
                """);
        call("go");
        String cowHit = "{\"kind\":\"entity\",\"entity\":1,\"type\":\"minecraft:cow\"}", pigHit = "{\"kind\":\"entity\",\"entity\":2,\"type\":\"minecraft:pig\"}";
        String out = event("onPointerDown", "{\"type\":\"pointerdown\",\"world\":1,\"hit\":" + cowHit + "}");
        assertTrue(out.contains("cow-down") && !out.contains("world-down") && !out.contains("pig-down"), "stopPropagation 이면 월드로 가지 않는다: " + out);
        out = event("onPointerDown", "{\"type\":\"pointerdown\",\"world\":1,\"hit\":" + pigHit + "}");
        assertTrue(out.contains("pig-down") && out.contains("world-down:entity") && out.indexOf("pig-down") < out.indexOf("world-down"), "엔티티 → 월드 순서: " + out);
        out = event("onPointerDown", "{\"type\":\"pointerdown\",\"world\":1,\"hit\":null}");
        assertTrue(out.contains("world-down:world") && !out.contains("cow-down"), "빈 곳: " + out);
        out = event("onEntityClick", "{\"world\":1,\"kind\":\"entity\",\"entity\":1,\"button\":0}");
        assertTrue(out.contains("cow-click:true:true") && out.contains("world-entityclick:1"), out);
        out = event("onEntityHover", "{\"world\":1,\"viewer\":\"v\",\"kind\":\"entity\",\"entity\":1}");
        assertTrue(out.contains("cow-enter:pointerenter") && out.contains("world-hover:entityhover:1"), out);
        out = event("onEntityHover", "{\"world\":1,\"viewer\":\"v\",\"entity\":null}");
        assertTrue(out.contains("cow-leave:pointerleave") && !out.contains("cow-enter"), out);
        call("gone");
        out = event("onEntityClick", "{\"world\":1,\"kind\":\"entity\",\"entity\":1,\"button\":0}");
        assertTrue(!out.contains("cow-click"), "지운 엔티티의 리스너는 사라진다: " + out);
    }

    @Test
    void aThrowingListenerDoesNotStopTheOthersAndLegacyGlobalFunctionsStillWork() throws Exception {
        rt.load("t.uijs", """
                var w;
                function onTick(n, world) { console.log('legacy:' + n + ':' + world); }
                function go() {
                  w = mcv.createWorld(4, 4, 4);
                  w.on('tick', function () { throw new Error('boom'); });
                  w.on('tick', function () { console.log('second'); });
                }
                """);
        call("go");
        ScriptRuntime.ScriptException e = assertThrows(ScriptRuntime.ScriptException.class, () -> legacy(rt, "{\"type\":\"tick\",\"tick\":3,\"world\":1}"));
        assertTrue(e.getMessage().contains("boom"), e.getMessage());
        rt.load("u.uijs", "mcv.on('tick', function (e) { console.log('ok:' + e.tick); }); w.removeAllEventListener('tick');");
        String out = legacy(rt, "{\"type\":\"tick\",\"tick\":4,\"world\":1}");
        assertTrue(out.contains("legacy:4:1") && out.contains("ok:4"), "전역 onTick 과 리스너가 함께 불린다: " + out);
    }

    @Test
    void customLimitsAreHonored() throws Exception {
        GraalScriptRuntime tight = new GraalScriptRuntime(1_000, 300L);
        try {
            tight.load("t.uijs", "function spin() { for (var i = 0; i < 100000; i++) {} }");
            assertThrows(ScriptRuntime.ScriptException.class, () -> legacy(tight, "{\"type\":\"call\",\"fn\":\"spin\",\"event\":{},\"state\":{}}"));
        } finally {
            tight.close();
        }
    }
}
