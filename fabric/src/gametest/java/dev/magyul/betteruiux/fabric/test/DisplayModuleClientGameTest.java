package dev.magyul.betteruiux.fabric.test;

import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.display.DisplayManager;
import dev.magyul.betteruiux.mc26.display.UiDisplay;
import dev.magyul.betteruiux.mc26.hud.HudManager;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import dev.magyul.betteruiux.mc26.script.ScriptBridge;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.phys.Vec3;

/**
 * 스크립트 모듈 {@code uiux:display}(F13c, docs/ui-display-plan.md): 화면·HUD 문서에서 놓기, 상대 경로, 값 바꾸기와 핫리로드, 옮기기, 엔티티 따라가기, 닫히는 때,
 * 한도, 다시 만들어진 스크립트, 표시물 안의 {@code self} 와 거절. 서버 표시물의 스크립트는 {@link ServerDisplayClientGameTest} 가 본다.
 */
@SuppressWarnings("UnstableApiUsage")
public class DisplayModuleClientGameTest implements FabricClientGameTest {
    private static final String HUD_ID = "packs:gt_dmod/hud";
    private static final double X = 0.5, Y = 200, Z = 0.5, DISTANCE = 4, EYE = 1.62;
    /** 보이는 자리에 놓는 옵션의 앞부분. */
    private static final String AT = "x: 0.5, y: 199.5, z: 0.5, yaw: 0, width: 80, height: 40";
    /** 시험이 보낸 코드({@link #press})를 돌리고 결과를 적는다. 버튼은 문장 수 한도까지 돈다. */
    private static final String RUNNER = """
              <label id="r" text=""/>
              <button id="spin" onClick="script:spin" text="spin"/>
              <script><![CDATA[
            const display = require('uiux:display');
            function run(n, code) {
              let r;
              try { r = String(JSON.stringify(code())); } catch (e) { r = e.name + ': ' + e.message; }
              document.getElementById('r').setAttribute('data-out', n + '|' + r);
            }
            function spin() { for (let i = 0; ; i++); }
            """, END = "]]></script>";
    private Path base, pack, other;
    private int runs;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        base = FabricLoader.getInstance().getConfigDir().resolve("better-uiux");
        pack = FabricLoader.getInstance().getGameDir().resolve("uiuxpacks/gt_dmod");
        other = pack.resolveSibling("gt_dmod_b");
        fixtures();
        config(Map.of("scripting.enabled", "true"));
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        try {
            outsideAWorld(ctx);
            TestWorldSave save;
            try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
                save = world.getWorldSave();
                world.getConnection().waitForChunksRender();
                for (String c : new String[] {"gamerule advance_time false", "time set noon", "gamemode spectator @a",
                        "tp @a " + X + " " + (Y - EYE) + " " + (Z + DISTANCE) + " 180 0"}) world.getServer().runCommand(c);
                ctx.waitTicks(40);
                placesAndChanges(ctx);
                hotReload(ctx);
                mistakes(ctx);
                sharedDocuments(ctx);
                followsAnEntity(ctx, world);
                closesWithItsDocument(ctx);
                limit(ctx);
                looseFiles(ctx);
                insideADisplay(ctx);
                rebuiltScript(ctx);
                config(Map.of("scripting.enabled", "true", "hud.ids", "\"" + HUD_ID + "\""));
                ctx.runOnClient(mc -> UiApi.reloadPacks());
                waitFor(ctx, mc -> shows("hud 1"), "HUD 문서가 놓는다");
            }
            // HUD 문서는 월드를 나가도 남는다. 다시 들어오면 타이머가 closed 를 보고 다시 놓는다
            ctx.waitTicks(20);
            nothingLeft(ctx, "월드를 나간 뒤");
            try (TestSingleplayerContext world = save.open()) {
                world.getConnection().waitForChunksRender();
                waitFor(ctx, mc -> shows("hud 2"), "다시 들어오면 다시 놓는다");
                check(js(ctx, DisplayModuleClientGameTest::hud, "[old.closed, sign.closed]").equals("[true,false]"), "옛 표시물은 닫혀 있다");
                config(Map.of("scripting.enabled", "true", "hud.ids", "\"\""));
                ctx.runOnClient(mc -> UiApi.reloadPacks());
                waitFor(ctx, mc -> all().isEmpty(), "HUD 문서가 닫히면 함께 닫힌다");
            }
        } finally {
            config(Map.of("scripting.enabled", "false", "hud.ids", "\"\""));
            ctx.runOnClient(mc -> {
                DisplayManager.clear();
                UiApi.reloadPacks();
                mc.gui.setScreen(new TitleScreen());
            });
        }
    }

    private void outsideAWorld(ClientGameTestContext ctx) {
        open(ctx, "packs:gt_dmod/index");
        starts(js(ctx, "display.show('./sign.uiml', {" + AT + "})"), "InvalidStateError");
        check(js(ctx, "display.self").equals("null"), "표시물 안이 아니다");
        check(js(ctx, "[Object.isFrozen(display), typeof display.on, typeof display.begin]").equals("[true,\"function\",\"undefined\"]"), "모듈의 모양");
    }

    /** 표시물의 문서만 다시 읽혀도 값이 이어진다. 놓은 화면의 팩을 고치면 그 화면도 다시 읽히므로 표시물이 닫힌다. */
    private void hotReload(ClientGameTestContext ctx) {
        js(ctx, "a = display.show('packs:gt_dmod_b/live', {" + AT + ", params: {n: 7}, data: {price: 1, list: [0, 'z']}}); a.set('price', 1.5)");
        waitFor(ctx, mc -> shows("price 1.5 7 z"), "다른 팩의 화면. 놓자마자 바꾼 값도 보인다");
        write(other.resolve("live.uiml"), sign("now"));
        waitFor(ctx, mc -> shows("now 1.5 7 z"), "파일을 고쳐도 값이 이어진다");
        UiDocument old = ctx.computeOnClient(mc -> all().getFirst().document());
        ctx.runOnClient(mc -> DisplayManager.reset());
        waitFor(ctx, mc -> shows("now 1.5 7 z") && all().getFirst().document() != old, "설정을 다시 읽어도 값이 이어진다");
        js(ctx, "a.set('price', 2)");
        waitFor(ctx, mc -> shows("now 2 7 z"), "다시 읽은 문서의 값도 바뀐다");
        UiDocument page = ctx.computeOnClient(DisplayModuleClientGameTest::screen);
        write("sign.uiml", sign("price") + "\n");
        waitFor(ctx, mc -> screen(mc) != page && all().isEmpty(), "놓은 화면이 다시 읽히면 닫힌다");
        check(js(ctx, "typeof a").equals("\"undefined\""), "새로 시작한 스크립트");
    }

    /** 상대 경로, 여는 값, 값 바꾸기, 옮기기, 닫기. */
    private void placesAndChanges(ClientGameTestContext ctx) {
        open(ctx, "packs:gt_dmod/index");
        check(js(ctx, "a = display.show('./sign.uiml', {" + AT + ", params: {n: 7}, data: {price: 120, list: ['x', 'y']}}); [a.screen, a.closed, Object.isFrozen(a)]")
                .equals("[\"./sign.uiml\",false,true]"), "표시물을 돌려준다");
        waitFor(ctx, mc -> shows("price 120 7 y"), "data 와 params 가 보인다");
        UiDisplay d = ctx.computeOnClient(mc -> all().getFirst());
        check(ctx.computeOnClient(mc -> d.screen()).equals("packs:gt_dmod/sign"), "팩 화면의 id: " + d.screen());
        waitFor(ctx, mc -> DisplayManager.texture(d).target() != null, "월드에 그린다");
        js(ctx, "a.set('price', 130)");
        waitFor(ctx, mc -> shows("price 130 7 y"), "set(이름, 값)");
        js(ctx, "a.set({price: 1.5, list: [0, 'z']})");
        waitFor(ctx, mc -> shows("price 1.5 7 z"), "set({이름: 값})");
        js(ctx, "a.move({x: 1.5, yaw: 90})");
        waitFor(ctx, mc -> d.position().equals(new Vec3(1.5, 199.5, 0.5)), "적은 것만 옮긴다");
        check(ctx.computeOnClient(mc -> DisplayManager.stats().surfaces()) == 1 && !d.document().warnings().iterator().hasNext(), "문서는 하나고 경고가 없다");
        check(js(ctx, "a.close(); a.closed").equals("true"), "부른 즉시 닫힌 것으로 보인다");
        waitFor(ctx, mc -> !d.isOpen(), "닫힌다");
        check(js(ctx, "a.move({x: 1}); a.set('price', 2); a.close(); 'ok'").equals("\"ok\""), "닫힌 뒤에는 아무 일도 하지 않는다");
        nothingLeft(ctx, "닫은 뒤");

        // 방향을 안 적으면 놓을 때의 플레이어(180°)를 마주 본다
        js(ctx, "a = display.show('./sign.uiml', {x: 0.5, y: 199.5, z: 0.5, width: 80, height: 40})");
        waitFor(ctx, mc -> all().size() == 1 && DisplayManager.texture(all().getFirst()).target() != null, "방향을 안 적어도 보인다");
        js(ctx, "a.close()");
        nothingLeft(ctx, "방향 뒤");
    }

    private void mistakes(ClientGameTestContext ctx) {
        starts(js(ctx, "display.show('./sign.uiml')"), "TypeError");
        starts(js(ctx, "display.show('./sign.uiml', {x: 1, y: 2})"), "TypeError");
        starts(js(ctx, "display.show('./sign.uiml', {" + AT + ", dimension: 'NO SUCH'})"), "TypeError");
        starts(js(ctx, "display.show('../../outside.uiml', {" + AT + "})"), "NotFoundError");
        nothingLeft(ctx, "거절한 뒤");
        // 없는 화면은 자리에 오류로 보인다(파일이 생기면 바뀐다)
        js(ctx, "a = display.show('packs:gt_dmod/nope', {" + AT + "})");
        waitFor(ctx, mc -> all().size() == 1 && DisplayManager.error(all().getFirst()) != null, "없는 화면");
        check(js(ctx, "a.closed").equals("false"), "오류를 보이는 표시물도 열려 있다");
        js(ctx, "a.close()");
        nothingLeft(ctx, "오류 뒤");
        check(js(ctx, "a = display.show('./sign.uiml', {entity: 'nobody_here'}); a.screen").equals("\"./sign.uiml\""), "엔티티는 나중에 찾는다");
        waitJs(ctx, "a.closed", "true", "없는 엔티티면 닫힌 것이 된다");
        check(ctx.computeOnClient(mc -> screen(mc).warnings()).stream().anyMatch(w -> w.contains("nobody_here")), "까닭을 알린다: " + ctx.computeOnClient(mc -> screen(mc).warnings()));
    }

    /** data 를 주지 않으면 문서를 나눠 쓰고, 그래서 set 은 거절한다. */
    private void sharedDocuments(ClientGameTestContext ctx) {
        js(ctx, "a = display.show('./sign.uiml', {" + AT + "}); b = display.show('./sign.uiml', {" + AT + ", x: 1}); c = display.show('./sign.uiml', {" + AT + ", x: 2, data: {}})");
        waitFor(ctx, mc -> all().size() == 3 && all().stream().allMatch(d -> d.document() != null), "셋을 놓는다");
        check(ctx.computeOnClient(mc -> DisplayManager.stats().surfaces()) == 2, "둘은 문서 하나를 쓴다: " + ctx.computeOnClient(mc -> DisplayManager.stats()));
        starts(js(ctx, "a.set('price', 1)"), "InvalidStateError");
        check(js(ctx, "c.set('price', 1); a.close(); b.close(); c.close(); 'ok'").equals("\"ok\""), "빈 data 를 준 것은 바꿀 수 있다");
        nothingLeft(ctx, "나눠 쓴 뒤");
    }

    private void followsAnEntity(ClientGameTestContext ctx, TestSingleplayerContext world) {
        // 플레이어: 이름과 UUID
        js(ctx, "me = require('uiux:player').info; a = display.show('./sign.uiml', {entity: me.name.toUpperCase(), offset: {y: 3}}); b = display.show('./sign.uiml', {entity: me.uuid})");
        waitFor(ctx, mc -> all().size() == 2 && all().getFirst().position().distanceTo(mc.player.position().add(0, 3, 0)) < 0.01, "플레이어 위에 있다");
        js(ctx, "a.move({y: 150}); b.close()");
        waitFor(ctx, mc -> all().size() == 1 && Math.abs(all().getFirst().position().y - 150) < 1e-6, "옮기면 따라가기를 멈춘다");
        js(ctx, "a.close()");

        world.getServer().runCommand("summon minecraft:armor_stand " + X + " " + (Y - 3) + " " + Z + " {NoGravity:1b,Marker:1b,UUID:[I;1,2,3,4]}");
        waitFor(ctx, mc -> armorStand(mc), "갑옷 거치대");
        js(ctx, "a = display.show('./inner.uiml', {entity: '00000001-0000-0002-0000-000300000004', offset: {y: 2.5}, yaw: 0, width: 80, height: 40})");
        waitFor(ctx, mc -> inner(mc) != null && inner(mc).query("#r") != null && DisplayManager.stats().scripts() == 1, "스크립트가 든 표시물");
        String self = js(ctx, DisplayModuleClientGameTest::inner, "display.self.entity");
        check(self.contains("\"uuid\":\"00000001-0000-0002-0000-000300000004\"") && self.contains("\"type\":\"minecraft:armor_stand\"") && self.contains("\"name\":"), "self.entity: " + self);
        world.getServer().runCommand("kill @e[type=armor_stand]");
        waitJs(ctx, "a.closed", "true", "엔티티가 없어지면 닫힌다");
        nothingLeft(ctx, "따라간 뒤");
    }

    private static boolean armorStand(Minecraft mc) {
        for (var e : mc.level.entitiesForRendering()) if (e instanceof net.minecraft.world.entity.decoration.ArmorStand) return true;
        return false;
    }

    private void closesWithItsDocument(ClientGameTestContext ctx) {
        js(ctx, "display.show('./sign.uiml', {" + AT + ", data: {price: 3}}); display.show('./sign.uiml', {" + AT + "})");
        waitFor(ctx, mc -> all().size() == 2, "둘을 놓는다");
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        nothingLeft(ctx, "화면을 닫은 뒤");
        open(ctx, "packs:gt_dmod/index");
        // 놓자마자 닫아도 남지 않는다: 놓는 일이 닫는 일보다 늦게 도착할 수 있다
        ctx.runOnClient(mc -> {
            press(screen(mc), "for (let i = 0; i < 10; i++) display.show('./sign.uiml', {" + AT + ", data: {}}); 'ok'");
            mc.gui.setScreen(null);
        });
        ctx.waitTicks(20);
        nothingLeft(ctx, "놓자마자 닫은 뒤");
        open(ctx, "packs:gt_dmod/index");
    }

    /** 한 문서에 64개. 한 번에 놓아도 스크립트 시간 한도에 걸리지 않는다. */
    private void limit(ClientGameTestContext ctx) {
        check(js(ctx, "many = []; for (let i = 0; i < 64; i++) many.push(display.show('./sign.uiml', {" + AT + ", x: i, data: {price: i}})); many.length").equals("64"), "64개까지");
        starts(js(ctx, "display.show('./sign.uiml', {" + AT + "})"), "QuotaExceededError");
        waitFor(ctx, mc -> all().size() == 64, "모두 놓인다");
        check(js(ctx, "many[0].close(); display.show('./sign.uiml', {" + AT + "}).closed").equals("false"), "하나를 닫으면 자리가 난다");
        ctx.runOnClient(mc -> UiApi.displays().closeAll());                // 다른 곳에서 닫아도 스크립트가 안다
        waitJs(ctx, "many.every((d) => d.closed)", "true", "모두 닫힌 것으로 보인다");
        check(js(ctx, "display.show('./sign.uiml', {" + AT + "}).closed").equals("false"), "닫힌 것은 세지 않는다");
        open(ctx, "packs:gt_dmod/index");
        nothingLeft(ctx, "한도 뒤");
    }

    /** 팩이 아닌 낱개 화면(config/better-uiux/ui)끼리의 경로. */
    private void looseFiles(ClientGameTestContext ctx) {
        open(ctx, "gt_dmod_loose");
        for (String ref : new String[] {"./gt_dmod_sign.uiml", "gt_dmod_sign.uiml"}) {
            js(ctx, "a = display.show('" + ref + "', {" + AT + ", params: {n: 7}, data: {price: 5, list: [0, 'q']}})");
            waitFor(ctx, mc -> shows("loose 5 7 q"), ref);
            js(ctx, "a.close()");
            nothingLeft(ctx, "낱개 화면 뒤");
        }
        starts(js(ctx, "display.show('../gt_dmod_sign.uiml', {" + AT + "})"), "NotFoundError");
        open(ctx, "packs:gt_dmod/index");
    }

    /** 표시물 안의 스크립트: 자기 자리를 알고, 다른 표시물은 놓지 못한다. */
    private void insideADisplay(ClientGameTestContext ctx) {
        js(ctx, "a = display.show('./inner.uiml', {" + AT + "}); b = display.show('./inner.uiml', {" + AT + ", z: -20})");
        waitFor(ctx, mc -> inner(mc) != null && DisplayManager.stats().scripts() == 1, "표시물 안의 스크립트");
        Function<Minecraft, UiDocument> inside = DisplayModuleClientGameTest::inner;
        String self = js(ctx, inside, "const {distance, ...rest} = display.self; [rest, distance > 3.9 && distance < 4.2]");
        check(self.equals("[{\"screen\":\"packs:gt_dmod/inner\",\"width\":80,\"height\":40,\"x\":0.5,\"y\":199.5,\"z\":0.5,\"dimension\":\"minecraft:overworld\",\"visible\":true,\"entity\":null}"
                + ",true]"), "가까운 표시물의 자리: " + self);
        starts(js(ctx, inside, "display.show('./sign.uiml', {" + AT + "})"), "InvalidStateError");
        js(ctx, "a.close()");
        waitFor(ctx, mc -> all().size() == 1, "하나만 남는다");
        check(js(ctx, inside, "display.self.z").equals("-20"), "남은 표시물의 자리");
        js(ctx, "b.close()");
        nothingLeft(ctx, "표시물 안 뒤");
    }

    /** 문장 수 한도로 스크립트가 다시 만들어지면 앞의 것은 치우고, 맨 위에서 놓는 것만 다시 생긴다. */
    private void rebuiltScript(ClientGameTestContext ctx) {
        open(ctx, "packs:gt_dmod/rebuild");
        waitFor(ctx, mc -> all().size() == 2, "맨 위에서 하나, onInit 에서 하나");
        List<UiDisplay> before = ctx.computeOnClient(mc -> all());
        String mark = js(ctx, "mark");
        for (int i = 0; i < 20 && js(ctx, "mark").equals(mark); i++) {
            ctx.runOnClient(mc -> screen(mc).activate(screen(mc).query("#spin")));
            ctx.waitTicks(20);
        }
        check(!js(ctx, "mark").equals(mark), "문장 수 한도로 스크립트가 다시 만들어져야 한다");
        waitFor(ctx, mc -> all().size() == 1 && before.stream().noneMatch(UiDisplay::isOpen), "두 벌이 되지 않는다");
        check(js(ctx, "top.closed").equals("false") && ctx.computeOnClient(mc -> all().getFirst().document() != null), "새로 놓은 것을 다룰 수 있다");
        open(ctx, "packs:gt_dmod/index");
        nothingLeft(ctx, "다시 만들어진 뒤");
    }

    // ---- 도우미 ----

    private static List<UiDisplay> all() { return UiApi.displays().all(); }

    private static boolean shows(String text) {
        return all().size() == 1 && all().getFirst().document() != null && all().getFirst().document().query("#t") != null
                && all().getFirst().document().resolveText(all().getFirst().document().query("#t").text()).equals(text);
    }

    private static UiDocument screen(Minecraft mc) { return mc.gui.screen() instanceof UiScreen s ? s.document() : null; }

    /** 표시물 안의 inner.uiml 문서(없으면 null). */
    private static UiDocument inner(Minecraft mc) {
        for (UiDisplay d : all()) if (d.screen().endsWith("/inner") && d.document() != null) return d.document();
        return null;
    }

    @SuppressWarnings("unchecked")
    private static UiDocument hud(Minecraft mc) {
        try {
            Field f = HudManager.class.getDeclaredField("DOCS");
            f.setAccessible(true);
            return ((Map<String, UiDocument>) f.get(null)).get(HUD_ID);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private String js(ClientGameTestContext ctx, String code) { return js(ctx, DisplayModuleClientGameTest::screen, code); }

    /** 문서의 스크립트에서 코드를 돌리고 결과(JSON) 또는 {@code 오류이름: 까닭} 을 받는다. */
    private String js(ClientGameTestContext ctx, Function<Minecraft, UiDocument> doc, String code) {
        String want = null;
        for (int t = 0; t < 400; t++) {
            if (want == null) {                                            // 문서가 막 열렸으면 스크립트가 아직 없다
                want = ctx.computeOnClient(mc -> press(doc.apply(mc), code) ? runs + "|" : null);
                ctx.waitTick();
                continue;
            }
            String out = ctx.computeOnClient(mc -> doc.apply(mc).query("#r").attr("data-out"));
            if (out != null && out.startsWith(want)) return out.substring(want.length());
            ctx.waitTick();
        }
        throw new AssertionError("스크립트가 답하지 않는다: " + code + " " + ctx.computeOnClient(mc -> doc.apply(mc).warnings()));
    }

    /** 렌더 스레드에서: 편집기 콘솔과 같은 길로 코드를 보낸다. 마지막 문장의 값이 결과다. @return 스크립트가 아직 준비되지 않았으면 false */
    private boolean press(UiDocument d, String code) {
        int last = code.lastIndexOf("; ") + 1;
        String js = "run(" + ++runs + ", () => { " + code.substring(0, last) + " return " + code.substring(last) + "; })";
        try {
            Field live = ScriptBridge.class.getDeclaredField("LIVE"), doc = ScriptBridge.Attached.class.getDeclaredField("doc");
            live.setAccessible(true);
            doc.setAccessible(true);
            for (Object a : (Set<?>) live.get(null)) if (doc.get(a) == d) return ((ScriptBridge.Attached) a).eval(js);
            return false;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private void waitJs(ClientGameTestContext ctx, String code, String want, String what) {
        String got = "";
        for (int t = 0; t < 40; t++) {
            got = js(ctx, code);
            if (got.equals(want)) return;
            ctx.waitTicks(2);
        }
        throw new AssertionError(what + ": " + code + " → " + got);
    }

    private void open(ClientGameTestContext ctx, String id) {
        ctx.runOnClient(mc -> {
            mc.gui.setScreen(null);
            UiApi.open(id);
        });
        waitFor(ctx, mc -> screen(mc) != null && screen(mc).query("#r") != null, id + " 이 열린다");
        check(js(ctx, "1").equals("1"), id + " 의 스크립트가 돈다");
    }

    private static void nothingLeft(ClientGameTestContext ctx, String when) {
        waitFor(ctx, mc -> DisplayManager.stats().equals(new DisplayManager.Stats(0, 0, 0, 0)), when + " 남는 것이 없어야 한다");
    }

    private static void waitFor(ClientGameTestContext ctx, Predicate<Minecraft> cond, String what) {
        try {
            ctx.waitFor(cond, 400);
        } catch (AssertionError e) {
            throw new AssertionError(what + " (기다렸지만 되지 않았다): " + ctx.computeOnClient(mc -> DisplayManager.stats() + " " + all().stream().map(d -> d.screen() + "@" + d.position() + " "
                    + (d.document() == null ? "-" : d.document().query("#t") == null ? "" : d.document().resolveText(d.document().query("#t").text()))).toList()
                    + (screen(mc) == null ? "" : " " + screen(mc).warnings())), e);
        }
    }

    private static void starts(String got, String error) { check(got.startsWith(error + ": "), error + " 여야 한다: " + got); }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private void config(Map<String, String> changes) {
        try {
            UiConfig.update(base.resolve("config.toml"), changes);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static String sign(String word) {
        return "<screen use=\"none\"><style>screen { background: #FF0000; }</style><label id=\"t\" text=\"" + word + " {price} {params.n} {list.1}\"/></screen>";
    }

    private void write(String name, String text) { write(pack.resolve(name), text); }

    private static void write(Path p, String text) {
        try {
            Files.createDirectories(p.getParent());
            Files.writeString(p, text);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private void fixtures() {
        write("manifest.json", "{\"format\": 1}");
        write("index.uiml", "<screen use=\"none\">" + RUNNER + "let a, b, c, me, many;\n" + END + "</screen>");
        write("inner.uiml", "<screen use=\"none\">" + RUNNER + END + "</screen>");
        write("sign.uiml", sign("price"));
        write(other.resolve("manifest.json"), "{\"format\": 1}");
        write(other.resolve("live.uiml"), sign("price"));
        write("rebuild.uiml", "<screen use=\"none\">" + RUNNER + "const mark = Math.random();\nvar top = display.show('./sign.uiml', {" + AT + ", data: {price: 1}});\n"
                + "function onInit() { display.show('./sign.uiml', {" + AT + ", x: 2}); }\n" + END + "</screen>");
        // docs/script-modules.md 의 예: 맨 위에서 건 타이머가 없거나 닫힌 것을 다시 놓는다
        write("hud.uiml", "<hud>" + RUNNER + """
                const player = require('uiux:player');
                let sign = null, old = null, times = 0;
                setInterval(() => {
                  if (player.info && (!sign || sign.closed)) {
                    old = sign;
                    sign = display.show('./hudsign.uiml', {x: 0.5, y: 199.5, z: 0.5, yaw: 0, width: 80, height: 40, data: {times: ++times}});
                  }
                }, 200);
                """ + END + "</hud>");
        write("hudsign.uiml", "<screen use=\"none\"><label id=\"t\" text=\"hud {times}\"/></screen>");
        write(base.resolve("ui/gt_dmod_loose.uiml"), "<screen use=\"none\">" + RUNNER + "let a;\n" + END + "</screen>");
        write(base.resolve("ui/gt_dmod_sign.uiml"), sign("loose"));
    }
}
