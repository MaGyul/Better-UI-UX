package dev.magyul.betteruiux.fabric.test;

import static com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE;
import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;

import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.core.script.CommandPolicy;
import dev.magyul.betteruiux.core.script.ScriptDom.DomError;
import dev.magyul.betteruiux.core.script.ScriptHost;
import dev.magyul.betteruiux.core.script.ScriptRuntime;
import dev.magyul.betteruiux.core.script.api.ModuleOrigin;
import dev.magyul.betteruiux.core.script.api.ModulePolicy;
import dev.magyul.betteruiux.core.script.api.ScriptModules;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.hud.HudManager;
import dev.magyul.betteruiux.mc26.render.McTextMetrics;
import dev.magyul.betteruiux.mc26.screen.UiContainerScreen;
import dev.magyul.betteruiux.mc26.screen.UiHostScreen;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import dev.magyul.betteruiux.mc26.screen.UserActivation;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Items;

/**
 * {@code uiux:inventory} 의 WRITE 함수는 지금 화면의 문서이거나 방금 사용자가 조작한 문서만 부른다(code-issues 8.1-14, {@code 6-quickmove}).
 * <ul>
 *   <li>대체된 상자 자신의 스크립트의 {@code click}·{@code quickMove} 는 통한다({@code UiApi.current()} 가 대체된 컨테이너를 알아본다).</li>
 *   <li>HUD 스크립트의 {@code drop} 은 {@code NotAllowedError} 로 거절되고 아이템은 그대로다. 읽기({@code menu}) 는 된다.
 *       전에는 HUD 가 입력 없이 핫바의 아이템을 버렸다.</li>
 *   <li>서버 팩 화면(READ 모듈만)도 모듈을 불러 읽을 수 있고, WRITE 함수는 막힌다. 지금 화면이 아닌 문서는 실제 입력을 받은 뒤에만 쓴다.
 *       {@code quickMove} 는 {@code host.call} 이름이 아니다(래퍼가 {@code click} 으로 바꾼다).</li>
 *   <li>HUD 가 {@code game.openScreen} 으로 연 화면(팩 화면, 바닐라 일시정지를 대신한 화면)의 스크립트도 입력 없이는 {@code drop} 이 거절된다.
 *       전에는 그 화면이 지금 화면이라 통과해, HUD 가 화면 하나를 거쳐 입력 없이 아이템을 버렸다. 실제로 누른 뒤에는 된다.</li>
 * </ul>
 * 팩 {@code gt_invacc} 를 실행 중에 쓰고, 서바이벌에서 돈다.
 */
@SuppressWarnings("UnstableApiUsage")
public class InventoryAccessClientGameTest implements FabricClientGameTest {
    /** 9x3 상자 메뉴 번호: 상자 칸 0-26, 핫바 첫 칸 54. 플레이어 인벤토리 메뉴의 핫바 첫 칸은 36. */
    private static final int CHEST0 = 0, CHEST_HOTBAR0 = 54, HOTBAR0 = 36;
    private static final String HUD_ID = "packs:gt_invacc/hud";
    /** 화면을 하나 여는 HUD: 그 화면({@code drop.uiml})의 스크립트가 처음 돌 때 핫바 첫 칸을 버리려 한다. */
    private static final String OPENER_HUD_ID = "packs:gt_invacc/hudopen";
    private static final String MANIFEST = "{\"format\": 1, \"replaces\": {\"minecraft:container/generic_9x3\": \"chest.uiml\"%s}}";
    private Path base, packs;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        base = FabricLoader.getInstance().getConfigDir().resolve("better-uiux");
        packs = FabricLoader.getInstance().getGameDir().resolve("uiuxpacks");
        write(packs.resolve("gt_invacc/manifest.json"), MANIFEST.formatted(""));
        write(packs.resolve("gt_invacc/chest.uiml"), """
                <screen vanilla-slots="true" use="none"><label id="s" text="-"/>
                  <script><![CDATA[
                const inventory = require('uiux:inventory');
                globalThis.gtPick = () => inventory.click(%d, 0, 'pickup');
                globalThis.gtQuick = (i) => inventory.quickMove(i);
                document.getElementById('s').setAttribute('text', 'ready');
                  ]]></script>
                </screen>
                """.formatted(CHEST_HOTBAR0));
        // HUD 스크립트: 화면이 없을 때 핫바 첫 칸을 버리려 한다(읽기는 되고 버리기는 거절돼야 한다). 결과를 #r 에 적는다
        write(packs.resolve("gt_invacc/hud.uiml"), """
                <hud>
                  <label id="r" text="-"/>
                  <script><![CDATA[
                const inventory = require('uiux:inventory');
                setInterval(() => {
                  const m = inventory.menu();
                  if (!(m && m.containerId === 0 && inventory.slot(%d))) return;
                  let r;
                  try { inventory.drop(%d, true); r = 'ok'; } catch (e) { r = e.name; }
                  document.getElementById('r').setAttribute('text', 'read:' + m.size + ' ' + r);
                }, 100);
                  ]]></script>
                </hud>
                """.formatted(HOTBAR0, HOTBAR0));
        // HUD 가 연 화면: 처음 돌 때 버리기를 시도해 결과를 #s 에 적는다. gtDrop 은 테스트가 실제로 누른 뒤 부른다
        write(packs.resolve("gt_invacc/drop.uiml"), """
                <screen><label id="s" text="-"/>
                  <script><![CDATA[
                const inventory = require('uiux:inventory');
                let r;
                try { inventory.drop(%d, true); r = 'ok'; } catch (e) { r = e.name; }
                globalThis.gtDrop = () => inventory.drop(%d, true);
                document.getElementById('s').setAttribute('text', 'init:' + r);
                  ]]></script>
                </screen>
                """.formatted(HOTBAR0, HOTBAR0));
        // HUD 가 연 화면이 곧바로 다음 화면(drop.uiml)을 연다: 그 화면도 사용자 동작 없이 열린 것으로 적혀야 한다
        write(packs.resolve("gt_invacc/hop.uiml"), """
                <screen><label text="hop"/>
                  <script><![CDATA[
                require('uiux:screen').open('./drop.uiml');
                  ]]></script>
                </screen>
                """);
        config(Map.of("screens.packs", "\"packs:gt_invacc\"", "scripting.enabled", "true"));
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            world.getServer().runCommand("gamemode survival @a");
            replacedChestScriptClicks(ctx, world);
            hudDropIsRefused(ctx, world);
            hudOpenedScreenDropIsRefused(ctx, world, "packs:gt_invacc/drop");
            hudOpenedScreenDropIsRefused(ctx, world, "packs:gt_invacc/hop");
            hudOpenedScreenDropIsRefused(ctx, world, "minecraft:pause");
            ctx.runOnClient(InventoryAccessClientGameTest::serverOriginReadsAndInputGatesWrites);
            waitServer(ctx, world, p -> p.inventoryMenu.getCarried().isEmpty() && p.getInventory().countItem(Items.DIRT) == 5, "입력 뒤 클릭 두 번으로 흙이 제자리여야 한다");
        } finally {
            config(Map.of("screens.packs", "\"\"", "scripting.enabled", "false", "hud.ids", "\"\""));
            ctx.runOnClient(mc -> {
                UiApi.reloadPacks();
                mc.gui.setScreen(new TitleScreen());
            });
        }
    }

    /** 대체된 상자의 스크립트: {@code click} 이 서버에서 통하고, 래퍼의 {@code quickMove} 도 {@code click(…, 'quick_move')} 로 통한다. */
    private void replacedChestScriptClicks(ClientGameTestContext ctx, TestSingleplayerContext world) {
        giveDirt(ctx, world);
        world.getServer().runOnServer(server -> player(server).openMenu(new SimpleMenuProvider(
                (id, inv, p) -> ChestMenu.threeRows(id, inv), Component.literal("GT Chest"))));
        waitUntil(ctx, mc -> mc.gui.screen() instanceof UiContainerScreen c && "minecraft:container/generic_9x3".equals(c.replacedScreenId()), "상자가 gt_invacc 문서로 대체돼야 한다");
        waitReady(ctx);
        eval(ctx, "gtPick()");
        waitServer(ctx, world, p -> p.containerMenu instanceof ChestMenu && p.containerMenu.getCarried().getCount() == 5, "대체된 상자의 inventory.click 이 서버에서 통해야 한다");
        eval(ctx, "gtPick()");                                                     // 되돌려 놓는다
        waitServer(ctx, world, p -> p.containerMenu.getCarried().isEmpty() && p.getInventory().countItem(Items.DIRT) == 5, "흙을 제자리에 놓아야 한다");
        eval(ctx, "gtQuick(" + CHEST_HOTBAR0 + ")");
        waitServer(ctx, world, p -> p.containerMenu.getSlot(CHEST0).getItem().getCount() == 5, "quickMove 는 흙을 상자로 옮겨야 한다");
        eval(ctx, "gtQuick(" + CHEST0 + ")");
        waitServer(ctx, world, p -> p.getInventory().countItem(Items.DIRT) == 5, "quickMove 로 흙을 되돌려야 한다");
        ctx.getInput().pressKey(KEY_ESCAPE);
        waitUntil(ctx, mc -> mc.gui.screen() == null && mc.player.containerMenu == mc.player.inventoryMenu, "상자를 닫아야 한다");
        waitServer(ctx, world, p -> p.containerMenu == p.inventoryMenu, "서버도 상자를 닫아야 한다");
    }

    /** HUD 스크립트(화면도 입력도 없음): {@code menu}·{@code slot} 은 읽고, {@code drop} 은 NotAllowedError. 서버의 흙은 그대로다. */
    private void hudDropIsRefused(ClientGameTestContext ctx, TestSingleplayerContext world) {
        giveDirt(ctx, world);
        config(Map.of("hud.ids", "\"" + HUD_ID + "\""));
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        try {
            waitUntil(ctx, mc -> !"-".equals(hudResult()), "HUD 스크립트가 버리기를 시도해야 한다");
            String r = ctx.computeOnClient(mc -> hudResult());
            check("read:46 NotAllowedError".equals(r), "HUD 는 읽을 수 있고 drop 은 NotAllowedError 여야 한다: " + r);
            ctx.waitTicks(20);
            check(world.getServer().computeOnServer(server -> player(server).getInventory().countItem(Items.DIRT)) == 5, "HUD 가 흙을 버리면 안 된다");
            check(ctx.computeOnClient(mc -> mc.player.getInventory().countItem(Items.DIRT)) == 5, "클라이언트의 흙도 그대로여야 한다");
        } finally {
            config(Map.of("hud.ids", "\"\""));
            ctx.runOnClient(mc -> UiApi.reloadPacks());
            ctx.waitTicks(5);
        }
    }

    /**
     * HUD 스크립트가 {@code game.openScreen(target)} 으로 화면을 연다(입력 없음). 그 화면은 지금 화면이지만 사용자 동작 없이 열렸으므로,
     * 처음 돌 때의 {@code drop} 은 NotAllowedError 이고 흙은 그대로다. {@code minecraft:pause} 면 팩이 일시정지를 {@code drop.uiml} 로 대신한다
     * (바닐라 화면 경로: 대체 화면이 {@code setScreen} 안에서 만들어진다). 팩 화면은 실제로 누른 뒤의 {@code drop} 이 통한다.
     */
    private void hudOpenedScreenDropIsRefused(ClientGameTestContext ctx, TestSingleplayerContext world, String target) {
        boolean pause = target.equals("minecraft:pause");
        String shown = target.endsWith("/hop") ? "packs:gt_invacc/drop" : target;   // hop.uiml 은 곧바로 drop.uiml 을 연다
        giveDirt(ctx, world);
        if (pause) write(packs.resolve("gt_invacc/manifest.json"), MANIFEST.formatted(", \"minecraft:pause\": \"drop.uiml\""));
        write(packs.resolve("gt_invacc/hudopen.uiml"), """
                <hud>
                  <script><![CDATA[
                const game = require('uiux:game');
                const inventory = require('uiux:inventory');
                let done = false;
                setInterval(() => {
                  const m = inventory.menu();
                  if (done || !(m && m.containerId === 0 && inventory.slot(%d))) return;
                  done = true;
                  game.openScreen('%s');
                }, 100);
                  ]]></script>
                </hud>
                """.formatted(HOTBAR0, target));
        config(Map.of("hud.ids", "\"" + OPENER_HUD_ID + "\""));
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        try {
            waitUntil(ctx, mc -> mc.gui.screen() instanceof UiScreen u && (pause ? "minecraft:pause".equals(u.replacedScreenId()) : shown.equals(u.uiId()))
                    && u.document().query("#s") != null && u.document().query("#s").attr("text").startsWith("init:"), "HUD 가 연 화면의 스크립트가 돌아야 한다: " + target);
            String r = ctx.computeOnClient(mc -> ((UiScreen) mc.gui.screen()).document().query("#s").attr("text"));
            check("init:NotAllowedError".equals(r), "HUD 가 입력 없이 연 화면의 drop 은 NotAllowedError 여야 한다: " + target + " " + r);
            check(ctx.computeOnClient(mc -> UserActivation.openedWithoutUserInput(mc.gui.screen())), "사용자 동작 없이 연 화면으로 적혀야 한다: " + target);
            ctx.waitTicks(20);
            check(ctx.computeOnClient(mc -> mc.player.getInventory().countItem(Items.DIRT)) == 5, "HUD 가 연 화면이 흙을 버리면 안 된다(클라이언트): " + target);
            check(world.getServer().computeOnServer(server -> player(server).getInventory().countItem(Items.DIRT)) == 5, "HUD 가 연 화면이 흙을 버리면 안 된다(서버): " + target);
            if (!pause) {                                                          // 일시정지는 서버가 멈춰 있어 버리기를 서버에서 볼 수 없다
                ctx.getInput().setCursorPos(4, 4);                                  // 사용자가 화면을 누른다(빈 곳)
                ctx.waitTicks(2);
                ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
                ctx.waitTicks(2);
                eval(ctx, "gtDrop()");
                waitServer(ctx, world, p -> p.getInventory().countItem(Items.DIRT) == 0, "실제로 누른 뒤에는 그 화면의 drop 이 통해야 한다");
                world.getServer().runCommand("kill @e[type=item]");                // 버린 흙을 다시 줍지 않게
            }
            if (shown.equals(target)) ctx.getInput().pressKey(KEY_ESCAPE);
            else ctx.runOnClient(mc -> mc.gui.setScreen(null));                  // Esc 는 hop 으로 돌아가 drop 을 다시 연다
            waitUntil(ctx, mc -> mc.gui.screen() == null, "HUD 가 연 화면을 닫아야 한다: " + target);
        } finally {
            config(Map.of("hud.ids", "\"\""));
            if (pause) write(packs.resolve("gt_invacc/manifest.json"), MANIFEST.formatted(""));
            ctx.runOnClient(mc -> UiApi.reloadPacks());
            ctx.waitTicks(5);
        }
    }

    /**
     * 진짜 모듈을 단 ScriptHost(지금 화면이 아닌 문서, 렌더 스레드에서 바로 돈다).
     * 서버 출처: 불러오기와 읽기는 되고 drop 은 SecurityError. 로컬 출처: 입력 전 click 은 NotAllowedError, 문서가 실제 누르기를 받은 뒤에는 통한다.
     * {@code quickMove} 는 {@code host.call} 이름이 아니다(TypeError).
     */
    private static void serverOriginReadsAndInputGatesWrites(Minecraft mc) {
        check(mc.gui.screen() == null, "화면이 없어야 한다");
        ScriptHost server = host(mc, ModuleOrigin.server("gt_invacc"));
        try {
            Object menu = server.modules().call("uiux:inventory", "menu", List.of());
            check(menu instanceof Map<?, ?> m && Integer.valueOf(46).equals(m.get("size")), "서버 팩 화면도 menu() 를 읽어야 한다: " + menu);
            check(server.modules().call("uiux:inventory", "slot", List.of(HOTBAR0)) != null, "서버 팩 화면도 slot() 을 읽어야 한다");
            check("SecurityError".equals(error(server, "drop", List.of(HOTBAR0, true))), "서버 팩 화면의 drop 은 막혀야 한다");
            check("SecurityError".equals(error(server, "click", List.of(HOTBAR0, 0, "pickup"))), "서버 팩 화면의 click 은 막혀야 한다");
        } finally {
            server.close();
        }
        ScriptHost local = host(mc, ModuleOrigin.local("gt_invacc"));
        try {
            check("TypeError".equals(error(local, "quickMove", List.of(HOTBAR0))), "quickMove 는 host.call 이름이 아니다(래퍼 전용)");
            check("NotAllowedError".equals(error(local, "click", List.of(HOTBAR0, 0, "pickup"))), "지금 화면이 아니고 입력도 없는 문서의 click 은 거절돼야 한다");
            check("NotAllowedError".equals(error(local, "close", List.of())), "close 도 같은 규칙이다");
            check(mc.player.inventoryMenu.getCarried().isEmpty(), "거절된 click 은 아무것도 집지 않는다");
            local.dom().document().mousePressed(1, 1, 0);                                // 사용자가 이 문서를 눌렀다
            local.dom().document().mouseReleased(1, 1, 0);
            check(error(local, "click", List.of(HOTBAR0, 0, "pickup")) == null, "실제 입력을 받은 문서의 click 은 통해야 한다");
            check(mc.player.inventoryMenu.getCarried().getCount() == 5, "click 이 흙을 집어야 한다");
            check(error(local, "click", List.of(HOTBAR0, 0, "pickup")) == null, "흙을 되돌려 놓는다");
        } finally {
            local.close();
        }
    }

    // ---- 도우미 ----

    private static ScriptHost host(Minecraft mc, ModuleOrigin origin) {
        try {
            UiDocument d = UiDocument.parse("<screen><label text='x'/></screen>", new McTextMetrics(mc.font));
            d.layout(100, 100);
            ScriptHost h = new ScriptHost(d, new NoRuntime(), CommandPolicy.denyAll(), line -> { });
            h.setModules(ScriptModules.global(), ModulePolicy.allowAll(), origin);
            h.modules().require("uiux:inventory");
            return h;
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    /** @return 스크립트가 받을 오류 이름(오류가 없으면 null). */
    private static String error(ScriptHost h, String fn, List<Object> args) {
        try {
            h.modules().call("uiux:inventory", fn, args);
            return null;
        } catch (DomError e) {
            return e.domName();
        }
    }

    /** HUD 문서의 #r 글자(문서가 아직 없으면 "-"). 렌더 스레드에서. */
    @SuppressWarnings("unchecked")
    private static String hudResult() {
        try {
            Field f = HudManager.class.getDeclaredField("DOCS");
            f.setAccessible(true);
            UiDocument d = ((Map<String, UiDocument>) f.get(null)).get(HUD_ID);
            UiElement r = d == null ? null : d.query("#r");
            return r == null ? "-" : r.attr("text");
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static void giveDirt(ClientGameTestContext ctx, TestSingleplayerContext world) {
        world.getServer().runCommand("clear @a");
        world.getServer().runCommand("give @a minecraft:dirt 5");                // 핫바 첫 칸(인벤토리 메뉴 36)에 들어간다
        ctx.waitFor(mc -> mc.player.getInventory().countItem(Items.DIRT) == 5 && mc.player.inventoryMenu.getSlot(HOTBAR0).getItem().is(Items.DIRT));
    }

    private static void waitReady(ClientGameTestContext ctx) {
        waitUntil(ctx, mc -> {
            UiDocument d = mc.gui.screen() instanceof UiHostScreen h ? h.document() : null;
            UiElement s = d == null ? null : d.query("#s");
            return s != null && "ready".equals(s.attr("text")) && !d.scriptBusy() && !d.layoutPending();
        }, "문서 스크립트가 돌아야 한다");
        ctx.waitTicks(2);
    }

    private static void eval(ClientGameTestContext ctx, String code) {
        boolean ok = ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiHostScreen h && h.evalScript(code));
        check(ok, "스크립트가 있는 화면이어야 한다: " + code);
        ctx.waitTicks(3);
    }

    private static ServerPlayer player(MinecraftServer server) { return server.getPlayerList().getPlayers().get(0); }

    private static void waitServer(ClientGameTestContext ctx, TestSingleplayerContext world, Predicate<ServerPlayer> cond, String what) {
        for (int i = 0; i < 100; i++) {
            if (world.getServer().computeOnServer(server -> cond.test(player(server)))) return;
            ctx.waitTick();
        }
        throw new AssertionError(what);
    }

    private static void waitUntil(ClientGameTestContext ctx, Predicate<Minecraft> cond, String what) {
        for (int i = 0; i < 200; i++) {
            if (ctx.computeOnClient(cond::test)) return;
            ctx.waitTick();
        }
        throw new AssertionError(what);
    }

    private void config(Map<String, String> changes) {
        Map<String, String> all = new java.util.LinkedHashMap<>(changes);
        String p = changes.get("screens.packs");
        if (p != null) all.put("screens.enabled", String.valueOf(!p.equals("\"\"")));
        try {
            UiConfig.update(base.resolve("config.toml"), all);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static void write(Path p, String text) {
        try {
            Files.createDirectories(p.getParent());
            Files.writeString(p, text);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static final class NoRuntime implements ScriptRuntime {
        @Override public void load(String name, String source) { }

        @Override public Object invoke(String entry, Object... args) { return null; }

        @Override public void close() { }
    }
}
