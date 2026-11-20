package dev.magyul.betteruiux.fabric.test;

import static com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE;

import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.UiOpener;
import dev.magyul.betteruiux.mc26.screen.ContainerGuard;
import dev.magyul.betteruiux.mc26.screen.UiContainerScreen;
import dev.magyul.betteruiux.mc26.screen.UiHostScreen;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Items;

/**
 * 컨테이너 위에 연 화면에서 돌아오기·게임으로 닫기(screen-replace-plan 3.2·3.4·3.5, code-issues 8.5-11).
 * <ul>
 *   <li>3.2: 우리 API 가 컨테이너 위에 연 바닐라 화면(일시정지)이 {@code setScreen(null)} 로 게임으로 닫히면 {@code ContainerGuard} 가 서버에서도 닫는다.
 *       전에는 화면은 없는데 클라이언트·서버의 {@code containerMenu} 가 상자로 남아 다음 인벤토리 클릭이 버려졌다. 대체된 인벤토리의 Esc, 하위 화면에서 돌아온 대체된 상자의 Esc 는 닫기 패킷이 꼭 하나이고, 그 Esc 직후 감시는 풀려 있다.</li>
 *   <li>3.5: 파싱 오류가 있는 하위 화면도 부모를 둬, Esc 가 컨테이너로 돌아간다(전에는 게임으로 가며 상자를 닫았다).</li>
 *   <li>3.4: 그사이 닫힌 컨테이너 부모로는 돌아가지 않고 게임으로 간다. 살아 있는 부모(대체된 인벤토리)로는 그대로 돌아간다.</li>
 * </ul>
 * 팩 {@code gt_guard} 를 실행 중에 쓰고, 서바이벌에서 돈다. 서버가 받은 닫기 패킷은 서버 쪽 연결에 붙인 계수기로 센다.
 */
@SuppressWarnings("UnstableApiUsage")
public class ContainerGuardClientGameTest implements FabricClientGameTest {
    /** 플레이어 인벤토리 메뉴 번호: 2x2 제작 칸 1-4, 핫바 첫 칸 36. */
    private static final int CRAFT1 = 1, HOTBAR0 = 36;
    /** 문서 스크립트가 전역에 두는 함수(테스트가 {@code evalScript} 로 부른다). 다 읽으면 #s 가 ready 가 된다. */
    private static final String SCRIPT = """
            <script><![CDATA[
            const screen = require('uiux:screen');
            const game = require('uiux:game');
            const inventory = require('uiux:inventory');
            globalThis.gtPause = () => game.openScreen('minecraft:pause');
            globalThis.gtBroken = () => screen.open('packs:gt_guard/broken');
            globalThis.gtChild = () => screen.open('packs:gt_guard/panel');
            globalThis.gtPick = () => inventory.click(%d, 0, 'pickup');
            globalThis.gtGrid = () => { inventory.click(%d, 0, 'pickup'); inventory.click(%d, 0, 'pickup'); };
            document.getElementById('s').setAttribute('text', 'ready');
            ]]></script>
            """.formatted(HOTBAR0, HOTBAR0, CRAFT1);
    /** 서버가 받은 {@link ServerboundContainerClosePacket} 수(네티 스레드에서 센다). */
    private static final AtomicInteger CLOSES = new AtomicInteger();
    private Path base, packs;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        base = FabricLoader.getInstance().getConfigDir().resolve("better-uiux");
        packs = FabricLoader.getInstance().getGameDir().resolve("uiuxpacks");
        write(packs.resolve("gt_guard/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:container/generic_9x3\": \"chest.uiml\", \"minecraft:inventory\": \"inv.uiml\"}}");
        write(packs.resolve("gt_guard/chest.uiml"), "<screen vanilla-slots=\"true\" use=\"none\"><label id=\"s\" text=\"-\"/>" + SCRIPT + "</screen>");
        write(packs.resolve("gt_guard/inv.uiml"), "<screen vanilla-slots=\"true\" use=\"none\"><label id=\"s\" text=\"-\"/>" + SCRIPT + "</screen>");
        write(packs.resolve("gt_guard/panel.uiml"), "<screen><label id=\"s\" text=\"panel\"/></screen>");
        write(packs.resolve("gt_guard/broken.uiml"), "<screen><label id=\"s\" text=\"broken\"></screen>");   // 닫는 태그가 틀렸다(파싱 오류)
        // HUD 스크립트: 제목이 "GT Pause" 인 (대체되지 않은) 바닐라 상자가 1초쯤 열려 있으면 그 위에 일시정지 화면을 한 번 연다
        write(packs.resolve("gt_guard/hud.uiml"), """
                <hud>
                  <script><![CDATA[
                const game = require('uiux:game');
                const inventory = require('uiux:inventory');
                let seen = 0, done = false;
                setInterval(() => {
                  const m = inventory.menu();
                  if (!(m && m.containerId !== 0 && m.title === 'GT Pause')) { seen = 0; done = false; return; }
                  if (!done && ++seen >= 10) { done = true; game.openScreen('minecraft:pause'); }
                }, 100);
                  ]]></script>
                </hud>
                """);
        config(Map.of("screens.packs", "\"packs:gt_guard\"", "scripting.enabled", "true"));
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            world.getServer().runCommand("gamemode survival @a");
            installCloseCounter(world);
            replacedChestPauseThenGame(ctx, world);
            hudPauseOverVanillaChest(ctx, world);
            replacedInventoryEscSendsOneClose(ctx, world);
            replacedChestChildThenEscSendsOneClose(ctx, world);
            brokenChildReturnsToContainer(ctx, world);
            childReturnsToLiveInventory(ctx, world);
            childOfClosedContainerGoesToGame(ctx, world);
        } finally {
            config(Map.of("screens.packs", "\"\"", "scripting.enabled", "false", "hud.ids", "\"\""));
            ctx.runOnClient(mc -> {
                UiApi.reloadPacks();
                mc.gui.setScreen(new TitleScreen());
            });
        }
    }

    /**
     * 3.2 테스트 1: 대체된 상자의 스크립트가 {@code game.openScreen("minecraft:pause")} 를 부르고, 일시정지의 "게임으로 돌아가기" 처럼 {@code setScreen(null)}.
     * 서버·클라이언트의 {@code containerMenu} 가 플레이어 인벤토리로 돌아오고(닫기 패킷 하나), 다음 인벤토리 클릭이 서버에서 통한다.
     */
    private void replacedChestPauseThenGame(ClientGameTestContext ctx, TestSingleplayerContext world) {
        giveDirt(ctx, world);
        openChest(ctx, world);
        eval(ctx, "gtPause()");
        waitUntil(ctx, ContainerGuardClientGameTest::pauseShown, "상자 위에 일시정지 화면이 열려야 한다");
        check(ctx.computeOnClient(mc -> ContainerGuard.isArmed()), "상자 위에 연 화면은 감시를 무장해야 한다");
        CLOSES.set(0);
        ctx.runOnClient(mc -> mc.gui.setScreen(null));                             // "게임으로 돌아가기"(PauseScreen 은 setScreen(null) 만 부른다)
        waitUntil(ctx, mc -> mc.gui.screen() == null && mc.player.containerMenu == mc.player.inventoryMenu,
                "일시정지에서 게임으로 가면 클라이언트 메뉴가 플레이어 인벤토리여야 한다: " + state(ctx, world));
        waitServer(ctx, world, p -> p.containerMenu == p.inventoryMenu, "일시정지에서 게임으로 가면 서버도 상자를 닫아야 한다");
        ctx.waitTicks(5);
        check(CLOSES.get() == 1, "닫기 패킷은 하나여야 한다: " + CLOSES.get());
        // 다음 인벤토리의 클릭이 서버에 받아들여진다
        openInventory(ctx);
        eval(ctx, "gtPick()");
        waitServer(ctx, world, p -> p.inventoryMenu.getCarried().getCount() == 5, "닫은 뒤 인벤토리 클릭이 서버에서 통해야 한다");
        eval(ctx, "gtPick()");                                                     // 되돌려 놓는다
        waitServer(ctx, world, p -> p.inventoryMenu.getCarried().isEmpty() && p.getInventory().countItem(Items.DIRT) == 5, "흙을 제자리에 놓아야 한다");
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
    }

    /** 3.2 HUD 변형: 바닐라 상자가 열린 동안 HUD 스크립트가 연 일시정지 화면도, 게임으로 닫히면 서버에서 상자를 닫는다. */
    private void hudPauseOverVanillaChest(ClientGameTestContext ctx, TestSingleplayerContext world) {
        config(Map.of("hud.ids", "\"packs:gt_guard/hud\""));
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        ctx.waitTicks(5);
        try {
            world.getServer().runOnServer(server -> player(server).openMenu(new SimpleMenuProvider(
                    (id, inv, p) -> ChestMenu.sixRows(id, inv), Component.literal("GT Pause"))));
            waitUntil(ctx, mc -> mc.player.containerMenu instanceof ChestMenu, "상자 메뉴가 열려야 한다");
            waitUntil(ctx, ContainerGuardClientGameTest::pauseShown, "HUD 스크립트가 상자 위에 일시정지 화면을 열어야 한다: " + state(ctx, world));
            CLOSES.set(0);
            ctx.runOnClient(mc -> mc.gui.setScreen(null));
            waitUntil(ctx, mc -> mc.gui.screen() == null && mc.player.containerMenu == mc.player.inventoryMenu,
                    "HUD 가 연 일시정지에서 게임으로 가면 클라이언트 메뉴가 플레이어 인벤토리여야 한다: " + state(ctx, world));
            waitServer(ctx, world, p -> p.containerMenu == p.inventoryMenu, "HUD 가 연 일시정지에서 게임으로 가면 서버도 상자를 닫아야 한다");
            ctx.waitTicks(5);
            check(CLOSES.get() == 1, "닫기 패킷은 하나여야 한다: " + CLOSES.get());
        } finally {
            config(Map.of("hud.ids", "\"\""));
            ctx.runOnClient(mc -> UiApi.reloadPacks());
            ctx.waitTicks(5);
        }
    }

    /**
     * 3.2 이중 닫기: 대체된 인벤토리의 Esc 는 닫기 패킷을 꼭 하나 보낸다. 플레이어 인벤토리 메뉴는 감시를 무장하지 않는다:
     * 무장은 Esc 와 같은 호출에서 본다(다음 틱의 {@code tick} 은 {@code hasContainerOpen()} 으로 어차피 풀어, 틱 뒤에는 차이가 안 보인다).
     */
    private void replacedInventoryEscSendsOneClose(ClientGameTestContext ctx, TestSingleplayerContext world) {
        openInventory(ctx);
        CLOSES.set(0);
        check(!escArms(ctx), "대체된 인벤토리의 Esc 는 감시를 무장하면 안 된다(플레이어 인벤토리 메뉴): " + state(ctx, world));
        check(ctx.computeOnClient(mc -> mc.gui.screen() == null), "Esc 로 인벤토리가 닫혀야 한다");
        ctx.waitTicks(10);
        check(!ctx.computeOnClient(mc -> ContainerGuard.isArmed()), "인벤토리를 닫은 뒤 감시가 무장돼 있으면 안 된다");
        check(CLOSES.get() == 1, "대체된 인벤토리의 Esc 는 닫기 패킷이 하나여야 한다: " + CLOSES.get());
    }

    /**
     * 3.2 이중 닫기(무장한 길): 대체된 상자가 하위 화면을 열면 감시가 무장되고, 하위 화면의 Esc 로 상자에 돌아오면 풀린다.
     * 상자의 Esc 는 닫기 패킷을 꼭 하나 보내고, 그 호출이 끝났을 때 감시는 이미 풀려 있다(감시가 두 번째 닫기를 보낼 수 없다).
     */
    private void replacedChestChildThenEscSendsOneClose(ClientGameTestContext ctx, TestSingleplayerContext world) {
        Screen host = openChest(ctx, world);
        eval(ctx, "gtChild()");
        waitUntil(ctx, mc -> mc.gui.screen() instanceof UiScreen u && "packs:gt_guard/panel".equals(u.uiId()), "하위 화면이 열려야 한다");
        check(ctx.computeOnClient(mc -> ContainerGuard.isArmed()), "상자 위에 연 하위 화면은 감시를 무장해야 한다");
        ctx.getInput().pressKey(KEY_ESCAPE);
        waitUntil(ctx, mc -> mc.gui.screen() == host, "하위 화면의 Esc 는 같은 상자 화면으로 돌아와야 한다: " + state(ctx, world));
        check(!ctx.computeOnClient(mc -> ContainerGuard.isArmed()), "상자 화면이 다시 보이면 감시가 풀려야 한다");
        CLOSES.set(0);
        check(!escArms(ctx), "상자의 Esc 뒤에 감시가 무장돼 있으면 안 된다: " + state(ctx, world));
        check(ctx.computeOnClient(mc -> mc.gui.screen() == null && mc.player.containerMenu == mc.player.inventoryMenu), "Esc 로 상자가 닫혀야 한다");
        waitServer(ctx, world, p -> p.containerMenu == p.inventoryMenu, "서버도 상자를 닫아야 한다");
        ctx.waitTicks(10);
        check(CLOSES.get() == 1, "대체된 상자의 Esc 는 닫기 패킷이 하나여야 한다: " + CLOSES.get());
    }

    /**
     * 3.5: 상자 문서가 파싱 오류가 있는 하위 화면을 연다. Esc(오류 패널이 켜져 있으면 첫 Esc 는 패널만 닫는다)가 같은 상자 화면으로 돌아오고
     * 상자는 열린 채다. 전에는 부모가 없어 게임으로 가며 상자를 닫았다.
     */
    private void brokenChildReturnsToContainer(ClientGameTestContext ctx, TestSingleplayerContext world) {
        Screen host = openChest(ctx, world);
        eval(ctx, "gtBroken()");
        waitUntil(ctx, mc -> mc.gui.screen() instanceof UiScreen u && "packs:gt_guard/broken".equals(u.uiId()), "파싱 오류 화면이 열려야 한다");
        for (int i = 0; i < 3 && ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiScreen u && "packs:gt_guard/broken".equals(u.uiId())); i++) {
            ctx.getInput().pressKey(KEY_ESCAPE);
            ctx.waitTicks(3);
        }
        waitUntil(ctx, mc -> mc.gui.screen() == host, "파싱 오류 화면의 Esc 는 같은 상자 화면으로 돌아와야 한다: " + state(ctx, world));
        check(ctx.computeOnClient(mc -> mc.player.containerMenu instanceof ChestMenu), "상자는 열린 채여야 한다");
        waitServer(ctx, world, p -> p.containerMenu instanceof ChestMenu, "서버도 상자를 연 채여야 한다");
        ctx.getInput().pressKey(KEY_ESCAPE);
        waitUntil(ctx, mc -> mc.gui.screen() == null && mc.player.containerMenu == mc.player.inventoryMenu, "상자를 닫아야 한다");
        waitServer(ctx, world, p -> p.containerMenu == p.inventoryMenu, "서버도 상자를 닫아야 한다");
    }

    /** 3.4 테스트 1: 대체된 인벤토리의 2x2 칸 1번에 흙을 두고 하위 화면을 연 뒤 Esc. 같은 인스턴스로 돌아오고, 1번 칸이 그대로다. */
    private void childReturnsToLiveInventory(ClientGameTestContext ctx, TestSingleplayerContext world) {
        giveDirt(ctx, world);
        Screen host = openInventory(ctx);
        eval(ctx, "gtGrid()");
        waitServer(ctx, world, p -> p.inventoryMenu.getSlot(CRAFT1).getItem().getCount() == 5 && p.inventoryMenu.getCarried().isEmpty(),
                "흙이 제작 칸 1번에 놓여야 한다");
        eval(ctx, "gtChild()");
        waitUntil(ctx, mc -> mc.gui.screen() instanceof UiScreen u && "packs:gt_guard/panel".equals(u.uiId()), "하위 화면이 열려야 한다");
        ctx.getInput().pressKey(KEY_ESCAPE);
        waitUntil(ctx, mc -> mc.gui.screen() == host, "하위 화면의 Esc 는 같은 인벤토리 화면으로 돌아와야 한다: " + state(ctx, world));
        check(ctx.computeOnClient(mc -> mc.player.inventoryMenu.getSlot(CRAFT1).getItem().getCount() == 5), "클라이언트 제작 칸 1번이 그대로여야 한다: " + state(ctx, world));
        waitServer(ctx, world, p -> p.containerMenu == p.inventoryMenu && p.inventoryMenu.getSlot(CRAFT1).getItem().getCount() == 5,
                "서버 제작 칸 1번도 그대로여야 한다");
        ctx.getInput().pressKey(KEY_ESCAPE);                                       // 인벤토리를 닫으면 흙이 돌아온다
        ctx.waitFor(mc -> mc.gui.screen() == null);
        waitServer(ctx, world, p -> !p.inventoryMenu.getSlot(CRAFT1).hasItem() && p.getInventory().countItem(Items.DIRT) == 5, "흙이 인벤토리로 돌아와야 한다");
    }

    /**
     * 3.4 테스트 2(오래된 부모): 상자 화면을 부모로 잡은 하위 화면이 열리기 전에 상자가 닫혔다. 하위 화면의 Esc 는 죽은 상자를 다시 보이지 않고
     * 게임으로 간다. 전에는 닫힌 메뉴의 상자 화면이 다시 떠 그 클릭이 모두 버려졌다.
     */
    private void childOfClosedContainerGoesToGame(ClientGameTestContext ctx, TestSingleplayerContext world) {
        openChest(ctx, world);
        ctx.runOnClient(mc -> {
            Screen host = mc.gui.screen();
            mc.player.closeContainer();                                             // 스크립트가 부모를 잡은 뒤, 미룬 열기 전에 상자가 닫혔다
            UiOpener.openChild("packs:gt_guard/panel", host);
        });
        waitUntil(ctx, mc -> mc.gui.screen() instanceof UiScreen u && "packs:gt_guard/panel".equals(u.uiId()), "하위 화면이 열려야 한다");
        waitServer(ctx, world, p -> p.containerMenu == p.inventoryMenu, "서버도 상자를 닫아야 한다");
        ctx.getInput().pressKey(KEY_ESCAPE);
        waitUntil(ctx, mc -> mc.gui.screen() == null && mc.player.containerMenu == mc.player.inventoryMenu,
                "닫힌 상자 부모로 돌아가지 않고 게임으로 가야 한다: " + state(ctx, world));
    }

    // ---- 도우미 ----

    /** 지금 화면에 Esc 를 보내고(키보드 처리기처럼 {@code keyPressed}), 같은 호출 안에서 감시가 무장돼 있는지 돌려준다(틱이 끼지 않는다). */
    private static boolean escArms(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> {
            mc.gui.screen().keyPressed(new KeyEvent(KEY_ESCAPE, 0, 0));
            return ContainerGuard.isArmed();
        });
    }

    /** 일시정지 화면(바닐라 또는 대체된 것)이 떠 있다. */
    private static boolean pauseShown(Minecraft mc) {
        Screen s = mc.gui.screen();
        return s instanceof PauseScreen || s instanceof UiScreen u && "minecraft:pause".equals(u.replacedScreenId());
    }

    /** 서버 쪽 연결의 패킷 처리기 앞에 닫기 패킷 계수기를 붙인다(믹스인 없이 "서버가 받은" 닫기 패킷을 센다). */
    private static void installCloseCounter(TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> {
            try {
                Field cf = ServerCommonPacketListenerImpl.class.getDeclaredField("connection");
                cf.setAccessible(true);
                Connection connection = (Connection) cf.get(player(server).connection);
                Field chf = Connection.class.getDeclaredField("channel");
                chf.setAccessible(true);
                ChannelPipeline pipeline = ((Channel) chf.get(connection)).pipeline();
                pipeline.addBefore(pipeline.context(connection).name(), "gt_close_counter", new ChannelInboundHandlerAdapter() {
                    @Override
                    public void channelRead(ChannelHandlerContext c, Object msg) {
                        if (msg instanceof ServerboundContainerClosePacket) CLOSES.incrementAndGet();
                        c.fireChannelRead(msg);
                    }
                });
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    private static Screen openChest(ClientGameTestContext ctx, TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> player(server).openMenu(new SimpleMenuProvider(
                (id, inv, p) -> ChestMenu.threeRows(id, inv), Component.literal("GT Chest"))));
        waitUntil(ctx, mc -> mc.gui.screen() instanceof UiContainerScreen c && "minecraft:container/generic_9x3".equals(c.replacedScreenId()), "상자가 gt_guard 문서로 대체돼야 한다");
        waitReady(ctx);
        return ctx.computeOnClient(mc -> mc.gui.screen());
    }

    private static void giveDirt(ClientGameTestContext ctx, TestSingleplayerContext world) {
        world.getServer().runCommand("clear @a");
        world.getServer().runCommand("give @a minecraft:dirt 5");                // 핫바 첫 칸(메뉴 36)에 들어간다
        ctx.waitFor(mc -> mc.player.getInventory().countItem(Items.DIRT) == 5 && mc.player.inventoryMenu.getSlot(HOTBAR0).getItem().is(Items.DIRT));
    }

    private static Screen openInventory(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> mc.gui.setScreen(new InventoryScreen(mc.player)));
        waitUntil(ctx, mc -> mc.gui.screen() instanceof UiContainerScreen c && "minecraft:inventory".equals(c.replacedScreenId()), "인벤토리가 gt_guard 문서로 대체돼야 한다");
        waitReady(ctx);
        return ctx.computeOnClient(mc -> mc.gui.screen());
    }

    private static void waitReady(ClientGameTestContext ctx) {
        waitUntil(ctx, mc -> {
            UiDocument d = doc(mc);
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

    private static UiDocument doc(Minecraft mc) { return mc.gui.screen() instanceof UiHostScreen h ? h.document() : null; }

    private static ServerPlayer player(MinecraftServer server) { return server.getPlayerList().getPlayers().get(0); }

    private static void waitServer(ClientGameTestContext ctx, TestSingleplayerContext world, Predicate<ServerPlayer> cond, String what) {
        for (int i = 0; i < 100; i++) {
            if (world.getServer().computeOnServer(server -> cond.test(player(server)))) return;
            ctx.waitTick();
        }
        throw new AssertionError(what + ": " + state(ctx, world));
    }

    private static String state(ClientGameTestContext ctx, TestSingleplayerContext world) {
        Function<net.minecraft.world.entity.player.Player, String> show = p -> "menu=" + p.containerMenu.getClass().getSimpleName()
                + " carried=" + p.inventoryMenu.getCarried() + " craft1=" + p.inventoryMenu.getSlot(CRAFT1).getItem()
                + " dirt=" + p.getInventory().countItem(Items.DIRT);
        String client = ctx.computeOnClient(mc -> show.apply(mc.player) + " screen=" + (mc.gui.screen() == null ? "null" : mc.gui.screen().getClass().getSimpleName()));
        String server = world.getServer().computeOnServer(s -> show.apply(player(s)));
        return "client[" + client + "] server[" + server + "] closes=" + CLOSES.get();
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
}
