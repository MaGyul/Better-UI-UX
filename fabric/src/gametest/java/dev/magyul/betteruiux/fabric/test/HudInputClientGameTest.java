package dev.magyul.betteruiux.fabric.test;

import static com.mojang.blaze3d.platform.InputConstants.KEY_J;
import static com.mojang.blaze3d.platform.InputConstants.KEY_K;
import static com.mojang.blaze3d.platform.InputConstants.KEY_LALT;
import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;

import com.mojang.blaze3d.platform.InputConstants;
import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.hud.HudInput;
import dev.magyul.betteruiux.mc26.hud.HudManager;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;

/**
 * HUD 마우스 키({@link HudInput}): HUD 문서는 평소 입력을 받지 않고, 키(기본 왼쪽 Alt)를 누르는 동안만 마우스를 받는다.
 * <ul>
 *   <li>키는 조작 설정에 등록돼 있고(기본 왼쪽 Alt, 분류 Better UI/UX, 번역된 이름) 다른 키로 바꾸면 그 키로 동작한다(options.txt 에 저장).</li>
 *   <li>키 없이 누르기·휠은 HUD 에 가지 않는다(휠은 핫바를 돌린다).</li>
 *   <li>키를 누르면 마우스가 풀리고, hover(pointerenter)·클릭·휠이 HUD 로 간다. 누르기는 게임(공격, 마우스 다시 잡기)에 가지 않고
 *       휠은 핫바를 돌리지 않는다. 어느 문서도 소비하지 않는 빈 곳의 누르기·휠도 게임에 가지 않는다. 키를 누르는 순간 같이 온 누르기(커서가
 *       가운데로 옮겨진다)는 버린다. 누른 채 움직이면 끌기가 된다(슬라이더). 요소를 누른 것만 사용자 입력으로 친다({@code hasRecentUserInput}):
 *       켜기·hover·휠·빈 곳 누르기·버린 누르기는 치지 않는다. 키보드는 키를 누른 채라도 HUD 로 가지 않는다.</li>
 *   <li>키를 떼면 다시 마우스를 잡고(테스트 창은 실제 커서를 잡지 않지만 {@code isMouseGrabbed} 는 바뀐다) 포커스를 푼다. 누른 채 키를 떼면 누름이 클릭 없이 끝난다.
 *       창이 비활성일 때 꺼지면(Alt+Tab) 창이 돌아왔을 때 잡는다.</li>
 *   <li>F1(HUD 숨김)이나 화면이 열려 있으면 켜지지 않고, 켜진 동안 화면이 열리면 꺼지되 그 화면을 닫지 않는다(마우스를 잡지 않는다).</li>
 * </ul>
 * 팩 {@code gt_hudin} 을 실행 중에 쓴다.
 */
@SuppressWarnings("UnstableApiUsage")
public class HudInputClientGameTest implements FabricClientGameTest {
    private static final String HUD_ID = "packs:gt_hudin/hud";
    /** 게임이 받은 공격 키 누르기 수(틱마다 공격 키를 처리하기 직전에 센다). */
    private static final AtomicInteger ATTACKS = new AtomicInteger();
    private Path base, packs;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        base = FabricLoader.getInstance().getConfigDir().resolve("better-uiux");
        packs = FabricLoader.getInstance().getGameDir().resolve("uiuxpacks");
        write(packs.resolve("gt_hudin/manifest.json"), "{\"format\": 1}");
        // #r = 클릭:키:휠:누르기:들어오기. 키 리스너는 문서 전체에 건다(글자 칸에 포커스가 있어도 올라온다). 누르기·휠 리스너는 열(#col)에만 걸어
        // 빈 곳의 누르기·휠은 어느 문서도 소비하지 않게 한다. #c 는 화면 가운데(마우스를 풀면 커서가 가는 곳)의 버튼
        write(packs.resolve("gt_hudin/hud.uiml"), """
                <hud>
                  <button id="c" anchor="center" width="40" height="20" text="c" onClick="script:hit"/>
                  <column id="col" anchor="top-left" x="20" y="40" gap="4">
                    <button id="b" width="80" height="20" text="gt" onClick="script:hit"/>
                    <textfield id="tf" width="80"/>
                    <slider id="sl" width="100" height="12" min="0" max="100" step="1" value="0"/>
                    <label id="r" text="-"/>
                  </column>
                  <script><![CDATA[
                let clicks = 0, keys = 0, wheels = 0, downs = 0, enters = 0;
                const show = () => document.getElementById('r').setAttribute('text', [clicks, keys, wheels, downs, enters].join(':'));
                function hit() { clicks++; show(); }
                document.addEventListener('keydown', () => { keys++; show(); });
                const col = document.getElementById('col');
                col.addEventListener('wheel', () => { wheels++; show(); });
                col.addEventListener('pointerdown', () => { downs++; show(); });
                document.getElementById('b').addEventListener('pointerenter', () => { enters++; show(); });
                show();
                  ]]></script>
                </hud>
                """);
        ClientPreAttackCallback.EVENT.register((mc, player, clicks) -> {
            if (clicks > 0) ATTACKS.addAndGet(clicks);
            return false;
        });
        keyMappingIsRegistered(ctx);
        config(Map.of("scripting.enabled", "true", "hud.ids", "\"" + HUD_ID + "\""));
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            waitUntil(ctx, mc -> "0:0:0:0:0".equals(result()), "HUD 스크립트가 돌아야 한다: " + ctx.computeOnClient(mc -> result()));
            check(ctx.computeOnClient(Minecraft::isWindowActive), "테스트 창이 활성이어야 한다");
            check(ctx.computeOnClient(mc -> mc.mouseHandler.isMouseGrabbed()), "월드에서는 마우스를 잡고 있어야 한다(테스트 창은 실제 커서만 잡지 않는다)");
            withoutKeyNothingReachesHud(ctx);
            holdingKeyGivesHudTheMouse(ctx);
            releasingKeyMidPressDoesNotClick(ctx);
            focusLossRegrabsWhenTheWindowReturns(ctx);
            hiddenHudOrScreenKeepsItOff(ctx);
            reboundKeyWorks(ctx);
        } finally {
            ctx.getInput().releaseKey(KEY_LALT);
            ctx.getInput().releaseKey(KEY_K);
            ctx.runOnClient(mc -> {
                KeyMapping k = HudInput.keyMapping();
                k.setKey(k.getDefaultKey());
                KeyMapping.resetMapping();
                mc.options.save();
            });
            config(Map.of("scripting.enabled", "false", "hud.ids", "\"\""));
            ctx.runOnClient(mc -> {
                UiApi.reloadPacks();
                mc.gui.setScreen(new TitleScreen());
            });
        }
    }

    /** 조작 설정에 등록된 키: 기본 왼쪽 Alt, 우리 분류, 이름과 분류가 번역된다. */
    private static void keyMappingIsRegistered(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> {
            KeyMapping k = HudInput.keyMapping();
            check(k != null && Arrays.asList(mc.options.keyMappings).contains(k), "HUD 마우스 키가 조작 설정에 있어야 한다");
            check(k.getDefaultKey().equals(InputConstants.Type.KEYBOARD.getOrCreate(KEY_LALT)), "기본 키는 왼쪽 Alt: " + k.getDefaultKey());
            check(k.getCategory().id().equals(HudInput.CATEGORY_ID), "분류: " + k.getCategory().id());
            String name = Component.translatable(k.getName()).getString(), category = k.getCategory().label().getString();
            check(!name.equals(k.getName()) && !category.startsWith("key.category."), "키 이름과 분류는 번역돼야 한다: " + name + " / " + category);
        });
    }

    /** 키 없이: 버튼 위를 눌러도, 휠을 굴려도 HUD 는 모른다(휠은 핫바를 돌린다). */
    private void withoutKeyNothingReachesHud(ClientGameTestContext ctx) {
        moveTo(ctx, "#b");
        int attacks = ATTACKS.get();
        ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
        ctx.waitTicks(3);
        check(ATTACKS.get() > attacks, "키 없이 누르기는 게임의 공격 키가 돼야 한다");
        int slot = ctx.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot());
        ctx.getInput().scroll(-1);
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot()) != slot, "키 없이 휠은 핫바를 돌려야 한다");
        check("0:0:0:0:0".equals(ctx.computeOnClient(mc -> result())), "키 없이는 HUD 가 입력을 받지 않는다: " + ctx.computeOnClient(mc -> result()));
        check(!ctx.computeOnClient(mc -> HudInput.active() || hud().hasRecentUserInput()), "키 없이는 켜지지 않고 사용자 입력도 없다");
    }

    /** 키를 누른 동안: 마우스가 풀리고 hover·클릭·휠이 HUD 로 간다. 게임에는 가지 않고, 키보드는 HUD 로 가지 않는다. 떼면 다시 잡는다. */
    private void holdingKeyGivesHudTheMouse(ClientGameTestContext ctx) {
        int slot = ctx.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot());
        int attacks = ATTACKS.get();
        // 키를 누르는 순간 같이 온 누르기: 틱 없이 바로 누른다. 켜면서 커서가 가운데(#c 위)로 옮겨지므로 이 누름은 버린다
        ctx.getInput().holdKey(KEY_LALT);
        ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
        check(ctx.computeOnClient(mc -> HudInput.active()), "누르기가 키 상태를 보고 켜야 한다");
        check(ctx.computeOnClient(mc -> under(mc, "#c")), "켜면 커서가 가운데(#c 위)로 간다");
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> part(0)) == 0, "키를 누르는 순간의 누르기는 버린다(#c 를 누르지 않는다): " + ctx.computeOnClient(mc -> result()));
        check(ATTACKS.get() == attacks, "버린 누르기도 게임의 공격 키가 되지 않는다");
        check(!ctx.computeOnClient(mc -> hud().hasRecentUserInput()), "켜기와 버린 누르기는 사용자 입력이 아니다");
        check(!ctx.computeOnClient(mc -> mc.mouseHandler.isMouseGrabbed()), "켜지면 마우스를 풀어야 한다");
        // 빈 곳(오른쪽 아래): 어느 문서도 소비하지 않아도 누르기·휠은 게임에 가지 않는다
        double[] corner = ctx.computeOnClient(mc -> {
            double gs = mc.getWindow().getGuiScale();
            return new double[] {(mc.getWindow().getGuiScaledWidth() - 4) * gs, (mc.getWindow().getGuiScaledHeight() - 4) * gs};
        });
        ctx.getInput().setCursorPos(corner[0], corner[1]);
        ctx.waitTicks(2);
        ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
        ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);           // 사용 키
        ctx.getInput().scroll(1);
        ctx.waitTicks(3);
        check(ATTACKS.get() == attacks, "빈 곳의 Alt+누르기도 게임의 공격 키가 되지 않는다");
        check(ctx.computeOnClient(mc -> HudInput.active() && !mc.mouseHandler.isMouseGrabbed()), "빈 곳을 눌러도 마우스를 다시 잡지 않는다");
        check(ctx.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot()) == slot, "빈 곳의 Alt+휠은 핫바를 돌리지 않는다");
        check("0:0:0:0:0".equals(ctx.computeOnClient(mc -> result())), "빈 곳의 누르기·휠은 리스너에 가지 않는다: " + ctx.computeOnClient(mc -> result()));
        check(!ctx.computeOnClient(mc -> hud().hasRecentUserInput()), "아무것도 없는 곳을 지나간 누르기는 사용자 입력이 아니다");
        // hover 와 휠은 HUD 로 가지만 사용자 입력이 아니다
        moveTo(ctx, "#b");
        waitUntil(ctx, mc -> part(4) >= 1, "커서가 버튼 위에 오면 hover(pointerenter)가 와야 한다: " + ctx.computeOnClient(mc -> result()));
        ctx.getInput().scroll(1);
        waitUntil(ctx, mc -> part(2) == 1, "Alt+휠은 HUD 로 가야 한다: " + ctx.computeOnClient(mc -> result()));
        check(ctx.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot()) == slot, "HUD 로 간 휠은 핫바를 돌리지 않는다");
        check(!ctx.computeOnClient(mc -> hud().hasRecentUserInput()), "hover 와 휠은 사용자 입력이 아니다");
        ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> part(0) == 1, "Alt+클릭은 HUD 버튼을 눌러야 한다: " + ctx.computeOnClient(mc -> result()));
        check(ctx.computeOnClient(mc -> part(3)) == 1, "pointerdown 은 한 번: " + ctx.computeOnClient(mc -> result()));
        check(ctx.computeOnClient(mc -> hud().hasRecentUserInput()), "Alt+클릭은 HUD 문서의 실제 사용자 입력이다");
        check(!ctx.computeOnClient(mc -> mc.mouseHandler.isMouseGrabbed()), "HUD 를 누르면 마우스를 다시 잡지 않는다");
        ctx.waitTicks(2);
        check(ATTACKS.get() == attacks, "HUD 로 간 누르기는 게임의 공격 키가 되지 않는다");
        // 키보드: 글자 칸을 눌러 포커스를 준 뒤 키를 눌러도 HUD 의 keydown 은 없다
        moveTo(ctx, "#tf");
        ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> part(3) == 2, "글자 칸 누르기도 HUD 로 가야 한다: " + ctx.computeOnClient(mc -> result()));
        ctx.getInput().pressKey(KEY_J);
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> part(1)) == 0, "키를 누른 채라도 키보드는 HUD 로 가지 않는다: " + ctx.computeOnClient(mc -> result()));
        check(ctx.computeOnClient(mc -> mc.gui.screen() == null && HudInput.active()), "키보드를 눌러도 그대로 켜져 있다");
        // 끌기: 슬라이더 왼쪽 끝을 누른 채 오른쪽 끝으로 옮기면 값이 따라간다
        moveTo(ctx, "#sl", 0.02);
        ctx.getInput().holdMouse(MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> part(3) == 3, "슬라이더 누르기도 HUD 로 가야 한다: " + ctx.computeOnClient(mc -> result()));
        check(ctx.computeOnClient(mc -> slider()) < 10, "왼쪽 끝을 눌렀다: " + ctx.computeOnClient(mc -> slider()));
        moveTo(ctx, "#sl", 0.98);
        waitUntil(ctx, mc -> slider() > 90, "누른 채 옮기면 슬라이더를 끌어야 한다: " + ctx.computeOnClient(mc -> slider()));
        ctx.getInput().releaseMouse(MOUSE_BUTTON_LEFT);
        ctx.waitTicks(2);
        ctx.getInput().releaseKey(KEY_LALT);
        waitUntil(ctx, mc -> !HudInput.active(), "Alt 를 떼면 꺼져야 한다");
        waitUntil(ctx, mc -> mc.mouseHandler.isMouseGrabbed(), "Alt 를 떼면 마우스를 다시 잡아야 한다");
        check(ctx.computeOnClient(mc -> part(0)) == 1, "떼어도 클릭은 그대로: " + ctx.computeOnClient(mc -> result()));
        check(ctx.computeOnClient(mc -> hud().focusedElement() == null), "Alt 를 떼면 포커스를 푼다(키보드를 받지 않는 글자 칸에 커서가 남지 않는다)");
    }

    /** 버튼을 누른 채 키를 떼면 누름은 클릭 없이 끝나고, 그 뒤 마우스를 떼도 클릭이 아니다. */
    private void releasingKeyMidPressDoesNotClick(ClientGameTestContext ctx) {
        ctx.getInput().holdKey(KEY_LALT);
        waitUntil(ctx, mc -> HudInput.active(), "다시 켜져야 한다");
        moveTo(ctx, "#b");
        ctx.getInput().holdMouse(MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> part(3) == 4, "누르기가 HUD 로 가야 한다: " + ctx.computeOnClient(mc -> result()));
        ctx.getInput().releaseKey(KEY_LALT);
        waitUntil(ctx, mc -> !HudInput.active(), "Alt 를 떼면 꺼져야 한다");
        ctx.getInput().releaseMouse(MOUSE_BUTTON_LEFT);
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> part(0)) == 1, "누른 채 키를 떼면 클릭이 아니다: " + ctx.computeOnClient(mc -> result()));
    }

    /** 창이 비활성이 되어(Alt+Tab) 꺼지면 그때는 마우스를 잡지 못하고, 창이 돌아오면 잡는다. */
    private void focusLossRegrabsWhenTheWindowReturns(ClientGameTestContext ctx) {
        boolean pause = ctx.computeOnClient(mc -> mc.options.pauseOnLostFocus);
        ctx.runOnClient(mc -> mc.options.pauseOnLostFocus = false);             // 일시정지 화면이 열리면(닫힐 때 게임이 잡는다) 확인할 수 없다
        try {
            ctx.getInput().holdKey(KEY_LALT);
            waitUntil(ctx, mc -> HudInput.active(), "다시 켜져야 한다");
            check(!ctx.computeOnClient(mc -> mc.mouseHandler.isMouseGrabbed()), "켜지면 마우스를 푼다");
            ctx.runOnClient(mc -> focused(mc, false));                          // Alt+Tab
            waitUntil(ctx, mc -> !HudInput.active(), "창이 비활성이 되면 꺼져야 한다");
            ctx.getInput().releaseKey(KEY_LALT);
            ctx.waitTicks(3);
            check(!ctx.computeOnClient(mc -> mc.mouseHandler.isMouseGrabbed()), "비활성 창에서는 마우스를 잡지 못한다");
            ctx.runOnClient(mc -> focused(mc, true));
            waitUntil(ctx, mc -> mc.mouseHandler.isMouseGrabbed(), "창이 돌아오면 마우스를 다시 잡아야 한다");
            check(ctx.computeOnClient(mc -> mc.gui.screen() == null && !HudInput.active()), "화면 없이 꺼진 채");
        } finally {
            ctx.runOnClient(mc -> {
                focused(mc, true);
                mc.options.pauseOnLostFocus = pause;
            });
        }
    }

    /** F1 로 HUD 를 숨기면 켜지지 않는다. 켜진 동안 화면이 열리면 꺼지되 그 화면은 그대로다. */
    private void hiddenHudOrScreenKeepsItOff(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> mc.gui.hud.toggle());
        try {
            check(ctx.computeOnClient(mc -> mc.gui.hud.isHidden()), "HUD 를 숨겼다");
            ctx.getInput().holdKey(KEY_LALT);
            ctx.waitTicks(5);
            check(!ctx.computeOnClient(mc -> HudInput.active()), "HUD 를 숨기면 켜지지 않는다");
            ctx.getInput().releaseKey(KEY_LALT);
            ctx.waitTicks(2);
        } finally {
            ctx.runOnClient(mc -> mc.gui.hud.toggle());
        }
        ctx.getInput().holdKey(KEY_LALT);
        waitUntil(ctx, mc -> HudInput.active(), "다시 켜져야 한다");
        ctx.runOnClient(mc -> mc.gui.setScreen(new InventoryScreen(mc.player)));   // HUD 스크립트가 화면을 연 것처럼
        waitUntil(ctx, mc -> !HudInput.active(), "화면이 열리면 꺼져야 한다");
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof InventoryScreen), "끄면서 연 화면을 닫으면 안 된다(마우스를 잡지 않는다)");
        ctx.getInput().releaseKey(KEY_LALT);
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        waitUntil(ctx, mc -> mc.gui.screen() == null, "화면을 닫는다");
        ctx.waitTicks(3);
    }

    /** 키를 K 로 바꾸면(조작 설정과 같은 경로: setKey + resetMapping + 저장) Alt 는 더 이상 켜지 않고 K 가 켠다. */
    private void reboundKeyWorks(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> {
            HudInput.keyMapping().setKey(InputConstants.Type.KEYBOARD.getOrCreate(KEY_K));
            KeyMapping.resetMapping();
            mc.options.save();
        });
        String saved = read(FabricLoader.getInstance().getGameDir().resolve("options.txt"));
        check(saved.contains("key_" + HudInput.KEY_NAME + ":key.keyboard.k"), "바꾼 키는 options.txt 에 저장돼야 한다");
        ctx.getInput().holdKey(KEY_LALT);
        ctx.waitTicks(5);
        check(!ctx.computeOnClient(mc -> HudInput.active()), "키를 바꾸면 Alt 로는 켜지지 않는다");
        ctx.getInput().releaseKey(KEY_LALT);
        ctx.getInput().holdKey(KEY_K);
        waitUntil(ctx, mc -> HudInput.active(), "바꾼 키(K)로 켜져야 한다");
        moveTo(ctx, "#b");
        ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> part(0) == 2, "K+클릭은 HUD 버튼을 눌러야 한다: " + ctx.computeOnClient(mc -> result()));
        ctx.getInput().releaseKey(KEY_K);
        waitUntil(ctx, mc -> !HudInput.active(), "K 를 떼면 꺼져야 한다");
    }

    // ---- 도우미 ----

    /** 요소 가운데로 커서를 옮긴다(창 좌표 = GUI 좌표 × 배율). */
    private static void moveTo(ClientGameTestContext ctx, String sel) { moveTo(ctx, sel, 0.5); }

    /** 요소의 가로 {@code fx}(0~1) 자리, 세로 가운데로 커서를 옮긴다. */
    private static void moveTo(ClientGameTestContext ctx, String sel, double fx) {
        double[] at = ctx.computeOnClient(mc -> {
            UiElement e = hud().query(sel);
            double gs = mc.getWindow().getGuiScale();
            return new double[] {(e.x() + e.width() * fx) * gs, (e.y() + e.height() / 2.0) * gs};
        });
        ctx.getInput().setCursorPos(at[0], at[1]);
        ctx.waitTicks(2);
    }

    /** 지금 커서(GUI 좌표)가 HUD 요소 위에 있는가. */
    private static boolean under(Minecraft mc, String sel) {
        UiElement e = hud().query(sel);
        double x = mc.mouseHandler.getScaledXPos(mc.getWindow()), y = mc.mouseHandler.getScaledYPos(mc.getWindow());
        return x >= e.x() && x < e.x() + e.width() && y >= e.y() && y < e.y() + e.height();
    }

    /** 창의 포커스(Alt+Tab)를 흉내 낸다: 포커스 콜백이 바꾸는 값을 그대로 바꾼다. */
    private static void focused(Minecraft mc, boolean on) {
        try {
            Field f = com.mojang.blaze3d.platform.Window.class.getDeclaredField("focused");
            f.setAccessible(true);
            f.setBoolean(mc.getWindow(), on);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** HUD 문서(렌더 스레드에서). */
    @SuppressWarnings("unchecked")
    private static UiDocument hud() {
        try {
            Field f = HudManager.class.getDeclaredField("DOCS");
            f.setAccessible(true);
            return ((Map<String, UiDocument>) f.get(null)).get(HUD_ID);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** HUD 문서의 #r 글자(문서가 아직 없으면 "-"). */
    private static String result() {
        UiDocument d = hud();
        UiElement r = d == null ? null : d.query("#r");
        return r == null ? "-" : r.attr("text");
    }

    /** 슬라이더 값. */
    private static double slider() { return Double.parseDouble(hud().query("#sl").attr("value")); }

    /** #r 의 i 번째 수(0=클릭, 1=키, 2=휠, 3=누르기, 4=들어오기). */
    private static int part(int i) {
        String[] p = result().split(":");
        return p.length == 5 ? Integer.parseInt(p[i]) : -1;
    }

    private static void waitUntil(ClientGameTestContext ctx, Predicate<Minecraft> cond, String what) {
        for (int i = 0; i < 200; i++) {
            if (ctx.computeOnClient(cond::test)) return;
            ctx.waitTick();
        }
        throw new AssertionError(what);
    }

    private void config(Map<String, String> changes) {
        try {
            UiConfig.update(base.resolve("config.toml"), changes);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static String read(Path p) {
        try {
            return Files.readString(p);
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
