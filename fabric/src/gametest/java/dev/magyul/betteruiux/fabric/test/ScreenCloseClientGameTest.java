package dev.magyul.betteruiux.fabric.test;

import static com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE;

import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.screen.ContainerGuard;
import dev.magyul.betteruiux.mc26.screen.UiContainerScreen;
import dev.magyul.betteruiux.mc26.screen.UiHostScreen;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Items;

/**
 * 스크립트 {@code screen.close()}·{@code game.resume()}·{@code inventory.close()} 와 부모 없는 팩 화면의 Esc 가 서버의 메뉴도 닫는다
 * (screen-replace-plan 3.1, code-issues 8.5-2·8.5-13). 전에는 {@code setScreen(null)} 만 불러 닫기 패킷이 가지 않았다: 서버는 상자를 연 채로 두고,
 * 플레이어 인벤토리 메뉴의 커서·2x2 제작 칸 아이템은 서버에 남았다. 팩 {@code gt_close} 를 실행 중에 쓴다.
 * 서바이벌에서 돈다(크리에이티브 클릭은 {@code ItemPickerMenu} 로 간다). 서버 쪽 결과는 서버 틱을 기다린 뒤 본다.
 */
@SuppressWarnings("UnstableApiUsage")
public class ScreenCloseClientGameTest implements FabricClientGameTest {
    /** 플레이어 인벤토리 메뉴 번호: 2x2 제작 칸 1-4, 핫바 첫 칸 36. */
    private static final int CRAFT1 = 1, HOTBAR0 = 36;
    /** 문서 스크립트가 전역에 두는 함수(테스트가 {@code evalScript} 로 부른다). 다 읽으면 #s 가 ready 가 된다. */
    private static final String SCRIPT = """
            <script><![CDATA[
            const screen = require('uiux:screen');
            const game = require('uiux:game');
            const inventory = require('uiux:inventory');
            globalThis.gtClose = () => screen.close();
            globalThis.gtResume = () => game.resume();
            globalThis.gtInvClose = () => inventory.close();
            globalThis.gtChild = () => screen.open('packs:gt_close/panel');
            globalThis.gtPick = () => inventory.click(%d, 0, 'pickup');
            globalThis.gtGrid = () => { inventory.click(%d, 0, 'pickup'); inventory.click(%d, 0, 'pickup'); };
            document.getElementById('s').setAttribute('text', 'ready');
            ]]></script>
            """.formatted(HOTBAR0, HOTBAR0, CRAFT1);
    private Path base, packs;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        base = FabricLoader.getInstance().getConfigDir().resolve("better-uiux");
        packs = FabricLoader.getInstance().getGameDir().resolve("uiuxpacks");
        write(packs.resolve("gt_close/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:container/generic_9x3\": \"chest.uiml\", \"minecraft:inventory\": \"inv.uiml\", "
                + "\"minecraft:pause\": \"panel.uiml\", \"minecraft:options\": \"panel.uiml\"}}");
        write(packs.resolve("gt_close/chest.uiml"), "<screen vanilla-slots=\"true\" use=\"none\"><label id=\"s\" text=\"-\"/>" + SCRIPT + "</screen>");
        write(packs.resolve("gt_close/inv.uiml"), "<screen vanilla-slots=\"true\" use=\"none\"><label id=\"s\" text=\"-\"/>" + SCRIPT + "</screen>");
        write(packs.resolve("gt_close/panel.uiml"), "<screen><label id=\"s\" text=\"-\"/>" + SCRIPT + "</screen>");
        // HUD 스크립트: 제목이 "GT Resume" 인 (대체되지 않은) 바닐라 상자가 1초쯤 열려 있으면 game.resume() 을 부른다(테스트가 열린 것을 먼저 본다)
        write(packs.resolve("gt_close/hud.uiml"), """
                <hud>
                  <script><![CDATA[
                const game = require('uiux:game');
                const inventory = require('uiux:inventory');
                let seen = 0;
                setInterval(() => {
                  const m = inventory.menu();
                  if (!(m && m.containerId !== 0 && m.title === 'GT Resume')) { seen = 0; return; }
                  if (++seen >= 10) { seen = 0; game.resume(); }
                }, 100);
                  ]]></script>
                </hud>
                """);
        config(Map.of("screens.packs", "\"packs:gt_close\"", "scripting.enabled", "true"));
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            world.getServer().runCommand("gamemode survival @a");
            replacedChestScriptClose(ctx, world);
            hudResumeOnVanillaChest(ctx, world);
            replacedInventoryReturnsCursor(ctx, world);
            packScreenReturnsCraftGridAndCursor(ctx, world);
            packScreenResumeAndInventoryClose(ctx, world);
            parentlessPackScreenOverVanillaChest(ctx, world);
            childOverReplacedChestResumes(ctx, world);
            replacedMenuScreenReturnsCursorOnlyToGame(ctx, world);
            unsavedNewDocumentOpensAsChild(ctx);
        } finally {
            config(Map.of("screens.packs", "\"\"", "scripting.enabled", "false", "hud.ids", "\"\""));
            ctx.runOnClient(mc -> {
                UiApi.reloadPacks();
                mc.gui.setScreen(new TitleScreen());
            });
        }
    }

    /**
     * 3.1 테스트 1: 대체된 상자의 스크립트 {@code screen.close()} 가 Esc 처럼 닫기 패킷을 보낸다. 클라이언트와 서버의 {@code containerMenu} 가 모두
     * 플레이어 인벤토리로 돌아오고, 그다음 인벤토리 클릭이 "mismatching container" 로 버려지지 않는다.
     */
    private void replacedChestScriptClose(ClientGameTestContext ctx, TestSingleplayerContext world) {
        giveDirt(ctx, world);
        world.getServer().runOnServer(server -> player(server).openMenu(new SimpleMenuProvider(
                (id, inv, p) -> ChestMenu.threeRows(id, inv), Component.literal("GT Chest"))));
        waitUntil(ctx, mc -> mc.gui.screen() instanceof UiContainerScreen c && "minecraft:container/generic_9x3".equals(c.replacedScreenId()), "상자가 gt_close 문서로 대체돼야 한다");
        waitReady(ctx);
        eval(ctx, "gtClose()");
        waitUntil(ctx, mc -> mc.gui.screen() == null && mc.player.containerMenu == mc.player.inventoryMenu,
                "screen.close() 뒤 클라이언트 메뉴가 플레이어 인벤토리여야 한다: " + state(ctx, world));
        waitServer(ctx, world, p -> p.containerMenu == p.inventoryMenu, "screen.close() 뒤 서버도 상자를 닫아야 한다");
        // 다음 인벤토리의 클릭이 서버에 받아들여진다
        openInventory(ctx);
        eval(ctx, "gtPick()");
        waitServer(ctx, world, p -> p.inventoryMenu.getCarried().getCount() == 5, "닫은 뒤 인벤토리 클릭이 서버에서 통해야 한다");
        eval(ctx, "gtPick()");                                                     // 되돌려 놓는다
        waitServer(ctx, world, p -> p.inventoryMenu.getCarried().isEmpty() && p.getInventory().countItem(Items.DIRT) == 5, "흙을 제자리에 놓아야 한다");
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
    }

    /** 3.1 테스트 2: 바닐라 상자가 열린 동안 HUD 스크립트의 {@code game.resume()} 도 서버에서 상자를 닫는다. */
    private void hudResumeOnVanillaChest(ClientGameTestContext ctx, TestSingleplayerContext world) {
        config(Map.of("hud.ids", "\"packs:gt_close/hud\""));
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        ctx.waitTicks(5);
        try {
            world.getServer().runOnServer(server -> player(server).openMenu(new SimpleMenuProvider(
                    (id, inv, p) -> ChestMenu.sixRows(id, inv), Component.literal("GT Resume"))));
            waitUntil(ctx, mc -> mc.player.containerMenu instanceof ChestMenu, "상자 메뉴가 열려야 한다");
            waitUntil(ctx, mc -> mc.gui.screen() == null && mc.player.containerMenu == mc.player.inventoryMenu,
                    "HUD 의 game.resume() 뒤 클라이언트 메뉴가 플레이어 인벤토리여야 한다: " + state(ctx, world));
            waitServer(ctx, world, p -> p.containerMenu == p.inventoryMenu, "HUD 의 game.resume() 뒤 서버도 상자를 닫아야 한다");
        } finally {
            config(Map.of("hud.ids", "\"\""));
            ctx.runOnClient(mc -> UiApi.reloadPacks());
            ctx.waitTicks(5);
        }
    }

    /**
     * 3.1 테스트 3(8.5-13): 대체된 인벤토리에서 {@code inventory.click(36, 0, "pickup")} 뒤 {@code screen.close()}. 서버 커서가 비고 아이템이 인벤토리로
     * 돌아온다. {@code inventory.close()}(플레이어 인벤토리 분기)도 같다.
     */
    private void replacedInventoryReturnsCursor(ClientGameTestContext ctx, TestSingleplayerContext world) {
        for (String close : new String[] {"gtClose()", "gtInvClose()"}) {
            giveDirt(ctx, world);
            openInventory(ctx);
            eval(ctx, "gtPick()");
            waitServer(ctx, world, p -> p.inventoryMenu.getCarried().getCount() == 5, "흙을 집어야 한다(" + close + ")");
            eval(ctx, close);
            ctx.waitFor(mc -> mc.gui.screen() == null);
            waitServer(ctx, world, p -> p.inventoryMenu.getCarried().isEmpty() && p.getInventory().countItem(Items.DIRT) == 5,
                    close + " 뒤 서버 커서가 비고 흙이 인벤토리로 돌아와야 한다");
            waitUntil(ctx, mc -> mc.player.inventoryMenu.getCarried().isEmpty() && mc.player.getInventory().countItem(Items.DIRT) == 5,
                    close + " 뒤 클라이언트도 맞아야 한다: " + state(ctx, world));
        }
    }

    /**
     * 3.1 테스트 4(8.5-13, 8.7 의 1b): 컨테이너가 아닌 팩 화면에서 2x2 제작 칸 1번에 흙을 두고 스크립트로 닫으면 흙이 돌아온다.
     * 부모 없는 팩 화면을 커서에 흙을 든 채 Esc 로 닫아도 돌아온다.
     */
    private void packScreenReturnsCraftGridAndCursor(ClientGameTestContext ctx, TestSingleplayerContext world) {
        giveDirt(ctx, world);
        openPanel(ctx);
        eval(ctx, "gtGrid()");
        waitServer(ctx, world, p -> p.inventoryMenu.getSlot(CRAFT1).getItem().getCount() == 5 && p.inventoryMenu.getCarried().isEmpty(),
                "흙이 제작 칸 1번에 놓여야 한다");
        eval(ctx, "gtClose()");
        ctx.waitFor(mc -> mc.gui.screen() == null);
        waitServer(ctx, world, p -> !p.inventoryMenu.getSlot(CRAFT1).hasItem() && p.getInventory().countItem(Items.DIRT) == 5,
                "screen.close() 뒤 제작 칸의 흙이 인벤토리로 돌아와야 한다");

        giveDirt(ctx, world);
        openPanel(ctx);
        eval(ctx, "gtPick()");
        waitServer(ctx, world, p -> p.inventoryMenu.getCarried().getCount() == 5, "팩 화면에서 흙을 집어야 한다");
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
        waitServer(ctx, world, p -> p.inventoryMenu.getCarried().isEmpty() && p.getInventory().countItem(Items.DIRT) == 5,
                "부모 없는 팩 화면의 Esc 뒤 커서의 흙이 인벤토리로 돌아와야 한다");
    }

    /**
     * 3.1 의 셋째 분기를 {@code game.resume()}·{@code inventory.close()} 로: 컨테이너가 아닌 팩 화면에서 커서에 든 흙, 2x2 제작 칸 1번의 흙이
     * 스크립트로 닫은 뒤 인벤토리로 돌아온다(테스트 3·4 는 이 분기를 {@code screen.close()}·Esc 로만 지났다).
     */
    private void packScreenResumeAndInventoryClose(ClientGameTestContext ctx, TestSingleplayerContext world) {
        giveDirt(ctx, world);
        openPanel(ctx);
        eval(ctx, "gtPick()");
        waitServer(ctx, world, p -> p.inventoryMenu.getCarried().getCount() == 5, "팩 화면에서 흙을 집어야 한다");
        eval(ctx, "gtResume()");
        ctx.waitFor(mc -> mc.gui.screen() == null);
        waitServer(ctx, world, p -> p.inventoryMenu.getCarried().isEmpty() && p.getInventory().countItem(Items.DIRT) == 5,
                "game.resume() 뒤 커서의 흙이 인벤토리로 돌아와야 한다");

        giveDirt(ctx, world);
        openPanel(ctx);
        eval(ctx, "gtGrid()");
        waitServer(ctx, world, p -> p.inventoryMenu.getSlot(CRAFT1).getItem().getCount() == 5 && p.inventoryMenu.getCarried().isEmpty(),
                "흙이 제작 칸 1번에 놓여야 한다");
        eval(ctx, "gtInvClose()");
        ctx.waitFor(mc -> mc.gui.screen() == null);
        waitServer(ctx, world, p -> !p.inventoryMenu.getSlot(CRAFT1).hasItem() && p.getInventory().countItem(Items.DIRT) == 5,
                "inventory.close() 뒤 제작 칸의 흙이 인벤토리로 돌아와야 한다");
    }

    /**
     * 3.1 의 둘째 분기({@code closeContainer}): 바닐라 상자가 열린 채 부모 없이 연 팩 화면의 {@code screen.close()}·{@code game.resume()}·Esc 가
     * 서버에서도 상자를 닫는다. 부모가 없어 3.2 의 감시도 무장하지 않으므로, 이 분기가 없으면 상자가 열린 채 남는다.
     */
    private void parentlessPackScreenOverVanillaChest(ClientGameTestContext ctx, TestSingleplayerContext world) {
        for (String close : new String[] {"gtClose()", "gtResume()", "esc"}) {
            world.getServer().runOnServer(server -> player(server).openMenu(new SimpleMenuProvider(
                    (id, inv, p) -> ChestMenu.sixRows(id, inv), Component.literal("GT Under"))));
            waitUntil(ctx, mc -> mc.player.containerMenu instanceof ChestMenu && mc.gui.screen() instanceof ContainerScreen, "바닐라 상자가 열려야 한다");
            openPanel(ctx);
            check(ctx.computeOnClient(mc -> mc.player.containerMenu instanceof ChestMenu && !ContainerGuard.isArmed()),
                    "팩 화면 밑에 상자가 열려 있고 감시는 무장하지 않아야 한다: " + state(ctx, world));
            if (close.equals("esc")) ctx.getInput().pressKey(KEY_ESCAPE);
            else eval(ctx, close);
            waitUntil(ctx, mc -> mc.gui.screen() == null && mc.player.containerMenu == mc.player.inventoryMenu,
                    close + " 뒤 클라이언트 메뉴가 플레이어 인벤토리여야 한다: " + state(ctx, world));
            waitServer(ctx, world, p -> p.containerMenu == p.inventoryMenu, close + " 뒤 서버도 상자를 닫아야 한다");
        }
    }

    /** 3.1 의 둘째 분기, 부모가 있는 경우: 대체된 상자 문서가 연 하위 팩 화면의 {@code game.resume()} 이 상자를 서버에서도 닫는다. */
    private void childOverReplacedChestResumes(ClientGameTestContext ctx, TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> player(server).openMenu(new SimpleMenuProvider(
                (id, inv, p) -> ChestMenu.threeRows(id, inv), Component.literal("GT Chest"))));
        waitUntil(ctx, mc -> mc.gui.screen() instanceof UiContainerScreen c && "minecraft:container/generic_9x3".equals(c.replacedScreenId()), "상자가 gt_close 문서로 대체돼야 한다");
        waitReady(ctx);
        eval(ctx, "gtChild()");
        waitUntil(ctx, mc -> mc.gui.screen() instanceof UiScreen u && "packs:gt_close/panel".equals(u.uiId()), "하위 화면이 열려야 한다");
        waitReady(ctx);
        // 상자를 지운 하위 화면 열기가 ContainerGuard 를 무장했다. 풀어 두어 닫기 패킷은 ScreenClose.toGame 의 closeContainer 만 보내게 한다
        ctx.runOnClient(mc -> ContainerGuard.disarm());
        eval(ctx, "gtResume()");
        waitUntil(ctx, mc -> mc.gui.screen() == null && mc.player.containerMenu == mc.player.inventoryMenu,
                "하위 화면의 game.resume() 뒤 클라이언트 메뉴가 플레이어 인벤토리여야 한다: " + state(ctx, world));
        waitServer(ctx, world, p -> p.containerMenu == p.inventoryMenu, "하위 화면의 game.resume() 뒤 서버도 상자를 닫아야 한다");
    }

    /**
     * 대체된 메뉴 화면(그림자 분기, {@code closeLikeOriginal}): 대체된 일시정지 화면에서 커서에 흙을 든다. 거기서 연 (대체된) 옵션 화면의 Esc 는
     * 원래 화면처럼 일시정지로 돌아가므로 커서를 돌려놓지 않는다. 일시정지의 Esc 는 게임으로 가므로 흙이 인벤토리로 돌아온다.
     */
    /**
     * 에디터에서 새로 만들고 아직 저장하지 않은 화면(NewDocs)도 하위 화면으로 열리고 Esc 가 부모로 돌아간다(code-issues 8.11-4: 파싱 오류 분기만 시험했다).
     */
    private void unsavedNewDocumentOpensAsChild(ClientGameTestContext ctx) {
        String id = "gt_unsaved_new", parent = "packs:gt_close/panel";
        var loc = dev.magyul.betteruiux.core.doc.source.UiLocation.legacy(base.resolve("ui"), id + ".uiml");
        try {
            Files.deleteIfExists(base.resolve("ui/" + id + ".uiml"));
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        dev.magyul.betteruiux.mc26.NewDocs.put(loc, "<screen><label id=\"u\" text=\"unsaved\"/></screen>");
        try {
            ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.UiOpener.open(parent, base));
            ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.uiId().equals(parent));
            ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.UiOpener.openChild(id, mc.gui.screen()));
            ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.uiId().equals(id));
            check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiScreen s && "unsaved".equals(s.document().query("#u").attr("text"))),
                    "저장하지 않은 새 화면의 글로 열려야 한다");
            ctx.getInput().pressKey(KEY_ESCAPE);
            ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.uiId().equals(parent));
            ctx.runOnClient(mc -> mc.gui.setScreen(null));
            ctx.waitTicks(2);
        } finally {
            dev.magyul.betteruiux.mc26.NewDocs.remove(loc);
        }
    }

    private void replacedMenuScreenReturnsCursorOnlyToGame(ClientGameTestContext ctx, TestSingleplayerContext world) {
        giveDirt(ctx, world);
        ctx.runOnClient(mc -> mc.gui.setScreen(new PauseScreen(true)));
        waitUntil(ctx, mc -> mc.gui.screen() instanceof UiScreen u && "minecraft:pause".equals(u.replacedScreenId()), "일시정지가 gt_close 문서로 대체돼야 한다");
        waitReady(ctx);
        Screen pause = ctx.computeOnClient(mc -> mc.gui.screen());
        eval(ctx, "gtPick()");
        waitServer(ctx, world, p -> p.inventoryMenu.getCarried().getCount() == 5, "일시정지 문서에서 흙을 집어야 한다");

        ctx.runOnClient(mc -> mc.gui.setScreen(new OptionsScreen(pause, mc.options)));
        waitUntil(ctx, mc -> mc.gui.screen() instanceof UiScreen u && "minecraft:options".equals(u.replacedScreenId()), "옵션이 gt_close 문서로 대체돼야 한다");
        waitReady(ctx);
        ctx.getInput().pressKey(KEY_ESCAPE);
        waitUntil(ctx, mc -> mc.gui.screen() == pause, "옵션의 Esc 는 일시정지로 돌아가야 한다: " + state(ctx, world));
        ctx.waitTicks(5);
        check(world.getServer().computeOnServer(server -> player(server).inventoryMenu.getCarried().getCount() == 5),
                "부모 화면으로 돌아가면 서버 커서의 흙이 그대로여야 한다: " + state(ctx, world));
        check(ctx.computeOnClient(mc -> mc.player.inventoryMenu.getCarried().getCount() == 5), "클라이언트 커서도 그대로여야 한다: " + state(ctx, world));

        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
        waitServer(ctx, world, p -> p.inventoryMenu.getCarried().isEmpty() && p.getInventory().countItem(Items.DIRT) == 5,
                "대체된 일시정지의 Esc 뒤 커서의 흙이 인벤토리로 돌아와야 한다");
        waitUntil(ctx, mc -> mc.player.inventoryMenu.getCarried().isEmpty() && mc.player.getInventory().countItem(Items.DIRT) == 5,
                "클라이언트도 맞아야 한다: " + state(ctx, world));
    }

    // ---- 도우미 ----

    private static void giveDirt(ClientGameTestContext ctx, TestSingleplayerContext world) {
        world.getServer().runCommand("clear @a");
        world.getServer().runCommand("give @a minecraft:dirt 5");                // 핫바 첫 칸(메뉴 36)에 들어간다
        ctx.waitFor(mc -> mc.player.getInventory().countItem(Items.DIRT) == 5 && mc.player.inventoryMenu.getSlot(HOTBAR0).getItem().is(Items.DIRT));
    }

    private void openInventory(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> mc.gui.setScreen(new InventoryScreen(mc.player)));
        waitUntil(ctx, mc -> mc.gui.screen() instanceof UiContainerScreen c && "minecraft:inventory".equals(c.replacedScreenId()), "인벤토리가 gt_close 문서로 대체돼야 한다");
        waitReady(ctx);
    }

    private void openPanel(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> UiApi.open("packs:gt_close/panel"));
        waitUntil(ctx, mc -> mc.gui.screen() instanceof UiScreen, "팩 화면이 열려야 한다");
        waitReady(ctx);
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

    private static ServerPlayer player(net.minecraft.server.MinecraftServer server) { return server.getPlayerList().getPlayers().get(0); }

    private static void waitServer(ClientGameTestContext ctx, TestSingleplayerContext world, java.util.function.Predicate<ServerPlayer> cond, String what) {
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
        return "client[" + client + "] server[" + server + "]";
    }

    private static void waitUntil(ClientGameTestContext ctx, java.util.function.Predicate<Minecraft> cond, String what) {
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
