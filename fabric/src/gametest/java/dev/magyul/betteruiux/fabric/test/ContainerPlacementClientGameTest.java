package dev.magyul.betteruiux.fabric.test;

import static com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE;
import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;
import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT;

import com.mojang.blaze3d.platform.InputConstants;
import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.screen.UiContainerScreen;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 옮긴 배치(자유 배치) 컨테이너 문서를 실제 게임에서 확인한다(screen-replace-plan 9.1). 내장 팩은 모두 1대1({@code vanilla-slots})이라
 * {@code item-grid}·{@code container-area} 로 슬롯을 옮기는 경로는 이 테스트만 돌린다. 팩 {@code gt_cont} 를 실행 중에 쓴다.
 * 서바이벌에서 돈다(크리에이티브 클릭은 {@code ItemPickerMenu} 로 간다). 서버 쪽 결과는 서버 틱을 기다린 뒤 본다.
 */
@SuppressWarnings("UnstableApiUsage")
public class ContainerPlacementClientGameTest implements FabricClientGameTest {
    /** 메뉴 번호: 상자 0-26, 가방 27-53, 핫바 54-62. */
    private static final int HOTBAR0 = 54;
    private Path base, packs;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        // F10e(5.13): access widener 가 슬롯·GUI 크기의 final 을 풀었다(앞으로의 JDK 가 final 필드 리플렉션 쓰기를 막아도 옮길 수 있다)
        try {
            for (var f : new java.lang.reflect.Field[] {net.minecraft.world.inventory.Slot.class.getDeclaredField("x"), net.minecraft.world.inventory.Slot.class.getDeclaredField("y"),
                    net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class.getDeclaredField("imageWidth"),
                    net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class.getDeclaredField("imageHeight")}) {
                check(!java.lang.reflect.Modifier.isFinal(f.getModifiers()), f + " 는 final 이 아니어야 한다(access widener)");
            }
        } catch (NoSuchFieldException e) {
            throw new AssertionError(e);
        }
        base = FabricLoader.getInstance().getConfigDir().resolve("better-uiux");
        packs = FabricLoader.getInstance().getGameDir().resolve("uiuxpacks");
        write(packs.resolve("gt_cont/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:container/generic_9x3\": \"chest.uiml\","
                + " \"minecraft:container/generic_9x6\": \"chest6.uiml\"}}");
        // 가방·상자 칸은 가운데 container-area 안에, 핫바만 화면 왼쪽 위에 따로 둔다: 핫바는 GUI 영역 밖이다.
        write(packs.resolve("gt_cont/chest.uiml"), """
                <screen>
                  <column id="area" container-area="true" anchor="center">
                    <item-grid from="0" count="27" columns="9"/>
                    <item-grid from="27" count="27" columns="9"/>
                  </column>
                  <row id="hotbar" style="position: fixed; left: 4px; top: 4px"><item-grid from="54" count="9" columns="9"/></row>
                </screen>
                """);
        config(Map.of("screens.packs", "\"packs:gt_cont\""));
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            slotOutsideAreaNotThrown(ctx, world);
            gridLimits(ctx, world);
            guiArea(ctx, world);
            stalePlacement(ctx, world);
            boundSlots(ctx, world);
            hiddenCells(ctx, world);
            slotDiagnostics(ctx, world);
            slotsRestored(ctx);
            hoverUnderDomChurn(ctx, world);
            linkedEditBoxKeys(ctx, world);
            linkedBoxKeepsFocus(ctx, world);
            overlayPressBlursField(ctx, world);
            uiScreenFieldBeforeLinkedBox(ctx, world);
            uiScreenVanillaInputClickBlursField(ctx, world);
            focusAfterSlotClickAndRoundTrip(ctx, world);
            numberAndCheckboxKeys(ctx, world);
            readonlyFieldKeys(ctx, world);
            popoverEscape(ctx, world);
            containerKeysSkipTheDocument(ctx, world);
            imePreedit(ctx, world);
            recipeBookAfterDocumentField(ctx, world);
            selectOverSlots(ctx, world);
            overlaysOverSlotsTakeHoverAndWheel(ctx, world);
            modalDialogBlocksSlots(ctx, world);
            modalSwallowsKeysAndText(ctx, world);
            authorTooltipHidesVanilla(ctx, world);
            sortButtonOnce(ctx, world);
            twinsPairOneByOneAndStayInModWidgets(ctx, world);
            placedTwinFollowsDocument(ctx, world);
            placedTwinEditTakesText(ctx, world);
            documentListenerKeepsOutsideDrop(ctx, world);
            screenWrapperKeepsOutsideDrop(ctx, world);
            screenWideModWidgetsKeepsOutsideDrop(ctx, world);
            modButtonOverUimlButton(ctx, world);
            errorPanelBlocksHover(ctx, world);
            errorPanelSwallowsPreedit(ctx, world);
            hotReloadSameHost(ctx, world);
            hotReloadDropsRecipeBookFocus(ctx, world);
            hotReloadKeepsMenuNumbering(ctx, world);
            f8Hint(ctx, world);
            useVanillaBackground(ctx, world);
            useVanillaInventoryModelFollowsMouse(ctx);
            activeEffectsShownOnce(ctx, world);
            slotBox17px(ctx, world);
            recipeBookButtonInFreeLayout(ctx, world);
            recipeBookForegroundHook(ctx, world);
            inventoryNumberingInChest(ctx, world);
            dataCellInChest(ctx, world);
        } finally {
            sortOn = false;
            iconsOn = false;
            modOn = false;
            modEditOn = false;
            config(Map.of("screens.packs", "\"\""));
            ctx.runOnClient(mc -> mc.gui.setScreen(new TitleScreen()));
        }
    }

    /**
     * 4.1 의 1단계: GUI 영역 밖에 놓인 슬롯을 눌러도 그 아이템을 버리지 않는다. Fabric 의 바닐라 {@code mouseClicked} 는 바깥이면 슬롯 위여도
     * slotId=-999 로 두어, 빈 커서로 좌클릭하면 1개, 우클릭하면 묶음을 버렸다. 영역 밖 빈 곳을 누르면 든 아이템은 그대로 떨어져야 한다.
     */
    private void slotOutsideAreaNotThrown(ClientGameTestContext ctx, TestSingleplayerContext world) {
        world.getServer().runCommand("clear @a");
        world.getServer().runCommand("give @a minecraft:dirt 5");                // 핫바 첫 칸(메뉴 54)에 들어간다
        ctx.waitFor(mc -> mc.player.getInventory().countItem(Items.DIRT) == 5);
        openChest(ctx, world);
        int[] hot = slotCenter(ctx, HOTBAR0);
        boolean outside = ctx.computeOnClient(mc -> {
            var c = (UiContainerScreen) mc.gui.screen();
            int[] o = UiContainerScreen.origin(c);
            return hot[0] < o[0] || hot[1] < o[1];
        });
        check(outside, "핫바 칸이 GUI 영역 밖이어야 이 시험이 뜻이 있다: " + hot[0] + "," + hot[1] + " origin=" + ctx.computeOnClient(mc -> java.util.Arrays.toString(UiContainerScreen.origin((UiContainerScreen) mc.gui.screen()))));
        check(ctx.computeOnClient(mc -> mc.player.containerMenu.getSlot(HOTBAR0).getItem().is(Items.DIRT)), "흙이 메뉴 54번(핫바 첫 칸)에 있어야 한다");

        // 좌클릭: 다섯 개를 모두 집는다(버리지 않는다)
        clickAt(ctx, hot, MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> mc.player.containerMenu.getCarried().getCount() == 5, "좌클릭으로 흙 5개를 집어야 한다: " + state(ctx));
        ctx.waitTicks(3);
        check(droppedNear(world) == 0, "좌클릭이 아이템을 버리면 안 된다(ItemEntity " + droppedNear(world) + "개)");
        clickAt(ctx, hot, MOUSE_BUTTON_LEFT);                                       // 되돌려 놓는다
        waitUntil(ctx, mc -> mc.player.containerMenu.getCarried().isEmpty() && mc.player.containerMenu.getSlot(HOTBAR0).getItem().getCount() == 5, "흙을 제자리에 놓아야 한다: " + state(ctx));

        // 우클릭: 절반(3개)을 집고 2개가 남는다
        clickAt(ctx, hot, MOUSE_BUTTON_RIGHT);
        waitUntil(ctx, mc -> mc.player.containerMenu.getCarried().getCount() == 3 && mc.player.containerMenu.getSlot(HOTBAR0).getItem().getCount() == 2,
                "우클릭으로 3개를 집고 칸에 2개가 남아야 한다: " + state(ctx));
        ctx.waitTicks(3);
        check(droppedNear(world) == 0, "우클릭이 묶음을 버리면 안 된다(ItemEntity " + droppedNear(world) + "개)");
        clickAt(ctx, hot, MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> mc.player.containerMenu.getCarried().isEmpty() && mc.player.containerMenu.getSlot(HOTBAR0).getItem().getCount() == 5, "다시 5개가 돼야 한다: " + state(ctx));

        // Shift+클릭: 상자로 옮긴다(게임테스트의 holdShift 는 마우스 이벤트 수정 키로 가지 않아서 화면에 직접 보낸다)
        ctx.runOnClient(mc -> {
            var ev = new net.minecraft.client.input.MouseButtonEvent(hot[0], hot[1],
                    new net.minecraft.client.input.MouseButtonInfo(MOUSE_BUTTON_LEFT, com.mojang.blaze3d.platform.InputConstants.MOD_SHIFT));
            mc.gui.screen().mouseClicked(ev, false);
            mc.gui.screen().mouseReleased(ev);
        });
        waitUntil(ctx, mc -> mc.player.containerMenu.getSlot(0).getItem().is(Items.DIRT), "Shift+클릭으로 상자 첫 칸에 옮겨져야 한다: " + state(ctx));

        // 든 아이템으로 영역 밖 빈 곳을 누르면 바닐라처럼 떨어진다(바깥 버리기는 그대로). 오른쪽 아래는 개발 오류 배지 자리라 왼쪽 아래를 누른다
        int[] chest0 = slotCenter(ctx, 0);
        clickAt(ctx, chest0, MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> mc.player.containerMenu.getCarried().is(Items.DIRT), "상자 칸의 흙을 집어야 한다: " + state(ctx));
        int[] far = ctx.computeOnClient(mc -> new int[] {6, mc.gui.screen().height - 6});
        clickAt(ctx, far, MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> mc.player.containerMenu.getCarried().isEmpty(), "바깥을 누르면 든 아이템이 떨어져야 한다: " + state(ctx));
        for (int i = 0; i < 40 && droppedNear(world) == 0; i++) ctx.waitTick();
        check(droppedNear(world) > 0, "바깥에 떨어뜨린 흙이 ItemEntity 로 있어야 한다");
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
    }

    /**
     * 5.7: {@code item-grid} 의 {@code count}·{@code columns} 를 자르고(서버 UI 하나로 그리기를 멈추지 못하게), 음수 {@code from} 은 자르지 않아
     * 칸 자리가 밀리지 않는다. 상자 대체 문서와 일반 팩 화면 둘 다 본다. {@code count} 는 번호 체계의 칸 수로 자른다(code-issues 8.14-7):
     * 상자 대체 화면은 그 메뉴(63칸), 팩 화면은 {@code player.inventoryMenu}(46칸). 전에는 어디서나 256 이었다.
     */
    private void gridLimits(ClientGameTestContext ctx, TestSingleplayerContext world) {
        write(packs.resolve("gt_cont/chest.uiml"), """
                <screen>
                  <column container-area="true" anchor="center">
                    <item-grid id="neg" from="-2" count="5" columns="9"/>
                    <item-grid id="huge" from="3" count="2000000000" columns="2000000000"/>
                  </column>
                </screen>
                """);
        write(packs.resolve("gt_cont/limits.uiml"), "<screen><item-grid id=\"g\" count=\"2000000000\" columns=\"2000000000\"/></screen>");
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        openChest(ctx, world);
        String bad = ctx.computeOnClient(mc -> {
            var c = (UiContainerScreen) mc.gui.screen();
            UiDocument d = c.document();
            int[] o = UiContainerScreen.origin(c);
            var neg = d.query("#neg");
            var huge = d.query("#huge");
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < 3; i++) {                                         // 칸 2-4 에 슬롯 0-2
                var slot = c.getMenu().getSlot(i);
                int wantX = neg.x() + (i + 2) * 18 + 1, wantY = neg.y() + 1;
                if (o[0] + slot.x != wantX || o[1] + slot.y != wantY) out.append(" slot").append(i).append(" at ").append(o[0] + slot.x).append(',').append(o[1] + slot.y)
                        .append(" want ").append(wantX).append(',').append(wantY);
            }
            int size = c.getMenu().slots.size();
            if (huge.width() != size * 18 || huge.height() != 18) out.append(" huge ").append(huge.width()).append('x').append(huge.height()).append(" want one row of ").append(size);
            var last = c.getMenu().getSlot(c.getMenu().slots.size() - 1);
            if (last.x < -1000) out.append(" last slot offscreen");
            // 경고는 정확한 문장으로 본다: 격자 태그 이름만 보면 다른 경고(메뉴 밖 번호)로도 통과한다
            String clamp = dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.widget.grid_clamped", 2000000000, 2000000000,
                    size, dev.magyul.betteruiux.core.layout.SlotCells.MAX_COLUMNS);
            if (!d.warnings().contains(clamp)) out.append(" no clamp warning: ").append(d.warnings());
            // 음수 from 은 칸을 미는 쓰임이라 알리지 않고(5.7), 메뉴 끝을 넘는 #huge 의 번호만 알린다(5.16)
            var got = runtimeWarnings(d).keySet();
            var outside = got.stream().filter(w -> !w.equals(clamp)).toList();
            String over = dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.doc.slot_not_in_menu", "item-grid", (long) size, size);
            if (!outside.equals(java.util.List.of(over))) out.append(" outside warnings ").append(outside).append(" want ").append(over);
            return out.toString();
        });
        check(bad.isEmpty(), "item-grid 칸 자르기가 맞아야 한다:" + bad);
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
        // 일반 팩 화면(서버 UI 와 같은 위젯): 큰 값으로도 몇 프레임 그린다
        ctx.runOnClient(mc -> UiApi.open("packs:gt_cont/limits"));
        ctx.waitTicks(5);
        String screen = ctx.computeOnClient(mc -> {
            if (!(mc.gui.screen() instanceof dev.magyul.betteruiux.mc26.screen.UiScreen u)) return "screen=" + mc.gui.screen();
            var g = u.document().query("#g");
            int size = mc.player.inventoryMenu.slots.size();                     // 팩 화면의 메뉴 번호는 늘 플레이어 인벤토리 메뉴(46칸)
            return g.height() == 18 && g.width() == size * 18 ? "" : "g " + g.width() + "x" + g.height() + " want one row of " + size;
        });
        check(screen.isEmpty(), "팩 화면의 큰 item-grid 도 잘려 그려져야 한다: " + screen);
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
    }

    /**
     * 4.1 나머지·5.9·5.0 {@code guiArea()}: container-area 가 없으면 슬롯 요소들의 공통 조상(패널)이 GUI 영역이라 패널 여백을 눌러도 든 아이템을
     * 떨어뜨리지 않는다. 숨긴 container-area 는 원점을 (0,0) 으로 끌지 않는다. 1대1 문서도 container-area 로 영역을 넓힌다.
     */
    private void guiArea(ClientGameTestContext ctx, TestSingleplayerContext world) {
        world.getServer().runCommand("clear @a");
        world.getServer().runCommand("give @a minecraft:dirt 5");
        ctx.waitFor(mc -> mc.player.getInventory().countItem(Items.DIRT) == 5);

        // 패널: container-area 없음. 제목줄과 여백 20px 이 있는 열 하나에 칸 63개
        reopenWith(ctx, world, "<screen><column id=\"p\" anchor=\"center\" style=\"padding: 20px; background: #333\"><label text=\"T\"/>"
                + "<item-grid from=\"0\" count=\"63\"/></column></screen>");
        String origin = ctx.computeOnClient(mc -> {
            var c = (UiContainerScreen) mc.gui.screen();
            var e = c.document().query("#p");
            int[] o = UiContainerScreen.origin(c);
            return o[0] == e.x() && o[1] == e.y() ? "" : java.util.Arrays.toString(o) + " vs " + e.x() + "," + e.y();
        });
        check(origin.isEmpty(), "container-area 가 없으면 슬롯들의 공통 조상(열)이 GUI 영역이어야 한다: " + origin);
        clickAt(ctx, slotCenter(ctx, HOTBAR0), MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> mc.player.containerMenu.getCarried().getCount() == 5, "흙을 집어야 한다: " + state(ctx));
        int[] margin = ctx.computeOnClient(mc -> {
            var e = ((UiContainerScreen) mc.gui.screen()).document().query("#p");
            return new int[] {e.x() + 4, e.y() + 4};                              // 열의 여백(왼쪽 위)
        });
        clickAt(ctx, margin, MOUSE_BUTTON_LEFT);
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> mc.player.containerMenu.getCarried().getCount() == 5), "패널 여백을 눌러도 든 아이템이 그대로여야 한다: " + state(ctx));
        clickAt(ctx, slotCenter(ctx, HOTBAR0), MOUSE_BUTTON_LEFT);                  // 되돌려 놓는다
        waitUntil(ctx, mc -> mc.player.containerMenu.getCarried().isEmpty(), "흙을 내려놓아야 한다: " + state(ctx));
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);

        // 숨긴 container-area 는 무시한다: 자신이 display:none, 조상이 opacity:0·visibility:hidden(공유 보임 검사가 조상을 본다), 비활성 탭, 닫힌 대화상자.
        // 셋째·넷째는 전에 상자 자신의 visible() 만 보아 (0,0) 의 작은 영역이 원점을 끌었다
        String atCorner = "style=\"position: fixed; left: 0px; top: 0px; width: 10px; height: 10px\"";
        reopenWith(ctx, world, "<screen><column id=\"a\" container-area=\"true\" anchor=\"center\"><item-grid from=\"0\" count=\"63\"/></column>"
                + "<stack container-area=\"true\" style=\"display: none\"/>"
                + "<column style=\"opacity: 0\"><stack container-area=\"true\" " + atCorner + "/></column>"
                + "<column style=\"visibility: hidden\"><stack container-area=\"true\" " + atCorner + "/></column>"
                + "<tabs style=\"position: fixed; left: 0px; top: 0px; width: 60px; height: 40px\"><tab title=\"A\"><label text=\"x\"/></tab>"
                + "<tab title=\"B\"><stack container-area=\"true\" style=\"width: 10px; height: 10px\"/></tab></tabs>"
                + "<dialog visible=\"false\"><stack container-area=\"true\" style=\"width: 10px; height: 10px\"/></dialog></screen>");
        String hidden = ctx.computeOnClient(mc -> {
            var c = (UiContainerScreen) mc.gui.screen();
            var e = c.document().query("#a");
            int[] o = UiContainerScreen.origin(c);
            return o[0] == e.x() && o[1] == e.y() ? "" : java.util.Arrays.toString(o) + " vs " + e.x() + "," + e.y();
        });
        check(hidden.isEmpty(), "숨긴 container-area 가 원점을 끌면 안 된다: " + hidden);
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);

        // 1대1: 화면 위쪽 띠를 container-area 로 두면 그 띠는 바닐라 영역 밖이어도 안쪽이다
        reopenWith(ctx, world, "<screen vanilla-slots=\"true\" use=\"none\"><stack id=\"band\" container-area=\"true\""
                + " style=\"position: fixed; left: 0px; top: 0px; width: 400px; height: 24px\"/></screen>");
        boolean bandOutsideVanilla = ctx.computeOnClient(mc -> UiContainerScreen.origin((UiContainerScreen) mc.gui.screen())[1] > 30);
        check(bandOutsideVanilla, "띠가 바닐라 GUI 영역 밖이어야 이 시험이 뜻이 있다");
        clickAt(ctx, slotCenter(ctx, HOTBAR0), MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> mc.player.containerMenu.getCarried().getCount() == 5, "1대1 에서 흙을 집어야 한다: " + state(ctx));
        clickAt(ctx, new int[] {200, 10}, MOUSE_BUTTON_LEFT);
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> mc.player.containerMenu.getCarried().getCount() == 5), "1대1 문서의 container-area 띠를 눌러도 그대로여야 한다: " + state(ctx));
        int[] corner = ctx.computeOnClient(mc -> new int[] {6, mc.gui.screen().height - 6});
        clickAt(ctx, corner, MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> mc.player.containerMenu.getCarried().isEmpty(), "1대1 에서도 바깥은 원래 화면 규칙대로 떨어뜨려야 한다: " + state(ctx));
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
    }

    /**
     * 5.3: 배치만 바뀌는 다시 배치(같은 레이아웃 객체에서 상자를 제자리에서 옮김) 뒤에도 슬롯이 따라간다. 전에는 {@code placedFor} 가 같은
     * 레이아웃이면 다시 놓지 않아 스크롤·{@code {binding}} 글 뒤에 아이템과 클릭 상자가 옛 자리에 남았다. 휠은 4.0 순서다: 슬롯 위면 바닐라
     * 먼저(번들), 그다음 문서. 전에는 슬롯 위 휠이 문서에 가지 않아 슬롯으로 꽉 찬 스크롤 격자가 칸 위에서 스크롤되지 않았다.
     */
    private void stalePlacement(ClientGameTestContext ctx, TestSingleplayerContext world) {
        // 앞 시험은 클라이언트 화면이 닫히는 것만 기다렸다. 서버가 상자를 아직 닫지 않았으면 준 번들은 상자 메뉴 id 로 와서 클라이언트가 버리고,
        // 서버는 닫을 때(transferState) 그 칸을 이미 보낸 것으로 여겨 다시 보내지 않는다(8.14-15 의 "번들을 받아야 한다")
        serverClosed(ctx, world);
        world.getServer().runCommand("kill @e[type=item]");                       // 앞 시험이 떨어뜨린 흙을 줍지 않게
        world.getServer().runCommand("clear @a");
        world.getServer().runCommand("give @a minecraft:bundle[minecraft:bundle_contents=[{id:\"minecraft:dirt\",count:1},{id:\"minecraft:stone\",count:1}]]");
        java.util.function.Predicate<Minecraft> hasBundle = mc -> mc.player.getInventory().getNonEquipmentItems().stream().anyMatch(s -> s.is(Items.BUNDLE));
        for (int i = 0; i < 200 && !ctx.computeOnClient(hasBundle::test); i++) ctx.waitTick();
        check(ctx.computeOnClient(hasBundle::test), "번들을 받아야 한다: " + ctx.computeOnClient(mc -> mc.player.getInventory().getNonEquipmentItems().toString()));
        write(packs.resolve("gt_cont/chest6.uiml"), """
                <screen>
                  <column container-area="true" anchor="center">
                    <scroll id="sc" style="height: 54px"><item-grid id="g" from="0" count="54" columns="9"/></scroll>
                    <item-grid from="54" count="36" columns="9"/>
                  </column>
                </screen>
                """);
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        openChest6(ctx, world, true);                                             // 상자 0번 칸에 번들
        check(ctx.computeOnClient(mc -> mc.player.containerMenu.getSlot(0).getItem().is(Items.BUNDLE)), "번들이 상자 0번 칸에 있어야 한다: " + state(ctx));

        // 번들 위 휠: 번들이 고른 아이템을 바꾸고 스크롤하지 않는다
        double gs = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        int[] s0 = slotCenter(ctx, 0);
        ctx.getInput().setCursorPos(s0[0] * gs, s0[1] * gs);
        ctx.waitTicks(2);
        ctx.getInput().scroll(-1);
        ctx.waitTicks(2);
        String bundle = ctx.computeOnClient(mc -> {
            int sel = net.minecraft.world.item.BundleItem.getSelectedItemIndex(mc.player.containerMenu.getSlot(0).getItem());
            int sy = scroll(mc).scrollY();
            return sel >= 0 && sy == 0 ? "" : "selected=" + sel + " scrollY=" + sy;
        });
        check(bundle.isEmpty(), "번들 위 휠은 번들을 돌리고 스크롤하지 않아야 한다: " + bundle);

        // 번들이 아닌 칸(9번, 둘째 줄) 위 휠: 문서가 스크롤하고, 슬롯이 스크롤된 격자를 따라간다
        int beforeY = ctx.computeOnClient(mc -> doc(mc).query("#g").y());
        int[] s9 = slotCenter(ctx, 9);
        ctx.getInput().setCursorPos(s9[0] * gs, s9[1] * gs);
        ctx.waitTicks(2);
        ctx.getInput().scroll(-1);
        ctx.waitTicks(3);
        String scrolled = ctx.computeOnClient(mc -> {
            var c = (UiContainerScreen) mc.gui.screen();
            var g = c.document().query("#g");
            int[] o = UiContainerScreen.origin(c);
            var s = c.getMenu().getSlot(9);
            int sy = scroll(mc).scrollY();
            if (sy <= 0 || g.y() >= beforeY) return "scrollY=" + sy + " g.y " + beforeY + "->" + g.y();
            int wantX = g.x() + 1, wantY = g.y() + 18 + 1;
            return o[0] + s.x == wantX && o[1] + s.y == wantY ? "" : "slot9 at " + (o[0] + s.x) + "," + (o[1] + s.y) + " want " + wantX + "," + wantY;
        });
        check(scrolled.isEmpty(), "칸 위 휠이 격자를 스크롤하고 슬롯이 따라가야 한다: " + scrolled);
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);

        // {binding} 글: 격자 앞 글의 길이가 바뀌면(같은 레이아웃 객체에서 제자리 배치) 슬롯이 격자를 따라간다
        write(packs.resolve("gt_cont/chest6.uiml"), """
                <screen>
                  <column container-area="true" anchor="center">
                    <row><label text="{gt.w}"/><item-grid id="bg" from="0" count="9" columns="9"/></row>
                    <item-grid from="9" count="81" columns="9"/>
                  </column>
                </screen>
                """);
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        openChest6(ctx, world, false);
        var text = new java.util.concurrent.atomic.AtomicReference<>("a");
        ctx.runOnClient(mc -> {
            UiDocument d = doc(mc);
            var lock = d.lock();
            lock.lock();
            try {
                d.bind("gt.w", text::get);
            } finally {
                lock.unlock();
            }
        });
        ctx.waitTicks(3);
        String first = ctx.computeOnClient(ContainerPlacementClientGameTest::onBindingGrid);
        check(first.isEmpty(), "바인딩 뒤 슬롯이 #bg 칸에 있어야 한다:" + first);
        int bx = ctx.computeOnClient(mc -> doc(mc).query("#bg").x());
        text.set("WWWWWWWWWWWWWWWWWWWW");
        ctx.waitTicks(3);
        String longer = ctx.computeOnClient(ContainerPlacementClientGameTest::onBindingGrid);
        int bx2 = ctx.computeOnClient(mc -> doc(mc).query("#bg").x());
        check(bx2 != bx, "글이 길어지면 #bg 가 움직여야 이 시험이 뜻이 있다: " + bx + " -> " + bx2);
        check(longer.isEmpty(), "바인딩 글이 바뀐 뒤 슬롯이 #bg 칸을 따라가야 한다:" + longer);
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
    }

    /** 상자 0번 칸이 {@code #bg} 의 첫 칸(x+1, y+1)에 있는가. 틀린 것을 적어 돌려준다. */
    private static String onBindingGrid(Minecraft mc) {
        if (!(mc.gui.screen() instanceof UiContainerScreen c)) return " screen=" + mc.gui.screen();
        var bg = c.document().query("#bg");
        int[] o = UiContainerScreen.origin(c);
        var s = c.getMenu().getSlot(0);
        return o[0] + s.x == bg.x() + 1 && o[1] + s.y == bg.y() + 1 ? ""
                : " 0 at " + (o[0] + s.x) + "," + (o[1] + s.y) + " want " + (bg.x() + 1) + "," + (bg.y() + 1);
    }

    /**
     * 5.8: {@code item-grid} 의 {@code count} 와 {@code <for>} 안 {@code item-slot} 의 {@code slot} 에 쓴 {@code {바인딩}}·별칭을 푼다.
     * 전에는 원문을 {@code parseInt} 해서 {@code count="{gt.n}"} 이 0, {@code slot="{i}"} 가 놓이지 않음이 되어 모든 슬롯이 화면 밖으로 갔다.
     * 값이 바뀌면 슬롯과 격자 크기가 따라간다.
     */
    private void boundSlots(ClientGameTestContext ctx, TestSingleplayerContext world) {
        reopenWith(ctx, world, """
                <screen>
                  <column container-area="true" anchor="center">
                    <item-grid id="g" from="27" count="{gt.n}"/>
                    <row><for each="{gt.list}" as="it" index="i"><item-slot slot="{i}"/></for></row>
                  </column>
                </screen>
                """);
        var n = new java.util.concurrent.atomic.AtomicInteger(27);
        withDoc(ctx, d -> {
            d.bind("gt.n", n::get);
            d.bindJson("gt.list", () -> "[\"a\", \"b\", \"c\"]");
        });
        ctx.waitTicks(3);
        String bound = ctx.computeOnClient(mc -> {
            var c = (UiContainerScreen) mc.gui.screen();
            UiDocument d = c.document();
            var g = d.query("#g");
            int[] o = UiContainerScreen.origin(c);
            StringBuilder out = new StringBuilder();
            var s53 = c.getMenu().getSlot(53);
            int wantX = g.x() + 8 * 18 + 1, wantY = g.y() + 2 * 18 + 1;              // 27칸의 마지막(셋째 줄 아홉째)
            if (o[0] + s53.x != wantX || o[1] + s53.y != wantY)
                out.append(" 53 at ").append(o[0] + s53.x).append(',').append(o[1] + s53.y).append(" want ").append(wantX).append(',').append(wantY);
            if (g.height() != 3 * 18) out.append(" g.h=").append(g.height());
            var slots = d.queryAll("item-slot");
            if (slots.size() != 3) out.append(" item-slots=").append(slots.size());
            for (int i = 0; i < Math.min(3, slots.size()); i++) {
                var e = slots.get(i);
                var s = c.getMenu().getSlot(i);
                int wx = e.x() + (e.width() - 16) / 2, wy = e.y() + (e.height() - 16) / 2;
                if (o[0] + s.x != wx || o[1] + s.y != wy)
                    out.append(' ').append(i).append(" at ").append(o[0] + s.x).append(',').append(o[1] + s.y).append(" want ").append(wx).append(',').append(wy);
            }
            if (c.getMenu().getSlot(3).x != -10_000) out.append(" 3 not offscreen");
            return out.toString();
        });
        check(bound.isEmpty(), "바인딩한 count 와 <for> 의 slot 으로 슬롯을 놓아야 한다:" + bound);
        n.set(9);
        ctx.waitTicks(3);
        String smaller = ctx.computeOnClient(mc -> {
            var c = (UiContainerScreen) mc.gui.screen();
            var g = c.document().query("#g");
            int[] o = UiContainerScreen.origin(c);
            var s35 = c.getMenu().getSlot(35);
            StringBuilder out = new StringBuilder();
            if (c.getMenu().getSlot(53).y != -10_000) out.append(" 53 not offscreen");
            if (c.getMenu().getSlot(36).y != -10_000) out.append(" 36 not offscreen");
            if (o[0] + s35.x != g.x() + 8 * 18 + 1 || o[1] + s35.y != g.y() + 1) out.append(" 35 at ").append(o[0] + s35.x).append(',').append(o[1] + s35.y);
            if (g.height() != 18) out.append(" g.h=").append(g.height());
            return out.toString();
        });
        check(smaller.isEmpty(), "바인딩 값이 9 로 바뀌면 격자와 슬롯이 따라가야 한다:" + smaller);
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
    }

    /**
     * 5.4: 바닐라 슬롯은 변환·잘라내기 없이 그려지므로 슬롯 요소의 칸이 숨었거나 잘렸거나 가려지면 그 슬롯을 화면 밖으로 보내고, 조상의 이동은 따른다.
     * 전에는 {@code width <= 0} 만 보아 스크롤 밖 칸이 옆 UI 위에 그려지고 눌렸고, 이동한 틀과 아이템이 어긋났고, 숨긴·덮인 칸도 눌렸다.
     */
    private void hiddenCells(ClientGameTestContext ctx, TestSingleplayerContext world) {
        // 스크롤 잘라내기: 한 줄 높이의 스크롤 안 54칸
        write(packs.resolve("gt_cont/chest6.uiml"), """
                <screen>
                  <column container-area="true" anchor="center">
                    <scroll id="sc" style="height: 18px"><item-grid id="g" from="0" count="54" columns="9"/></scroll>
                    <item-grid from="54" count="36" columns="9"/>
                  </column>
                </screen>
                """);
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        openChest6(ctx, world, false);
        String clipped = ctx.computeOnClient(mc -> {
            var c = (UiContainerScreen) mc.gui.screen();
            var g = c.document().query("#g");
            int[] o = UiContainerScreen.origin(c);
            var s0 = c.getMenu().getSlot(0);
            StringBuilder out = new StringBuilder();
            if (c.getMenu().getSlot(9).y != -10_000) out.append(" 9 at ").append(c.getMenu().getSlot(9).y).append(" want offscreen");
            if (o[0] + s0.x != g.x() + 1 || o[1] + s0.y != g.y() + 1) out.append(" 0 at ").append(o[0] + s0.x).append(',').append(o[1] + s0.y);
            return out.toString();
        });
        check(clipped.isEmpty(), "스크롤 밖 칸의 슬롯은 화면 밖이어야 한다:" + clipped);
        int top = ctx.computeOnClient(mc -> doc(mc).query("#sc").y());
        // 0번 칸 위 휠(실제 입력): 한 번에 12px 이라 세 번이면 셋째 줄(18번)이 보이는 줄에 딱 맞는다. 0·9번은 잘려 화면 밖이다
        double gs = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        int[] s0 = slotCenter(ctx, 0);
        ctx.getInput().setCursorPos(s0[0] * gs, s0[1] * gs);
        ctx.waitTicks(2);
        for (int i = 0; i < 3; i++) {
            ctx.getInput().scroll(-1);
            ctx.waitTicks(2);
        }
        ctx.waitTicks(2);
        String scrolled = ctx.computeOnClient(mc -> {
            var c = (UiContainerScreen) mc.gui.screen();
            int[] o = UiContainerScreen.origin(c);
            var s18 = c.getMenu().getSlot(18);
            StringBuilder out = new StringBuilder();
            if (scroll(mc).scrollY() != 36) out.append(" scrollY=").append(scroll(mc).scrollY());
            if (c.getMenu().getSlot(0).y != -10_000) out.append(" 0 not offscreen");
            if (c.getMenu().getSlot(9).y != -10_000) out.append(" 9 not offscreen");
            if (o[1] + s18.y != top + 1) out.append(" 18 at y ").append(o[1] + s18.y).append(" want ").append(top + 1);
            return out.toString();
        });
        check(scrolled.isEmpty(), "0번 칸 위 휠로 스크롤하면 보이는 줄만 놓이고 첫 줄이 화면 밖이어야 한다:" + scrolled);
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);

        // 이동, visibility: hidden, 덮개
        reopenWith(ctx, world, """
                <screen>
                  <column container-area="true" anchor="center">
                    <item-grid id="t" from="0" count="9" style="translate: 20px 0"/>
                    <row><item-slot id="h" slot="9" style="visibility: hidden"/><item-slot id="v" slot="10"/></row>
                    <column style="position: relative">
                      <item-grid id="c" from="27" count="9"/>
                      <panel id="cover" style="position: absolute; left: 0px; top: 0px; width: 36px; height: 18px; background: #333"/>
                    </column>
                    <item-grid from="54" count="9"/>
                  </column>
                </screen>
                """);
        String moved = ctx.computeOnClient(mc -> {
            var c = (UiContainerScreen) mc.gui.screen();
            UiDocument d = c.document();
            var t = d.query("#t");
            var cg = d.query("#c");
            int[] o = UiContainerScreen.origin(c);
            var m = c.getMenu();
            StringBuilder out = new StringBuilder();
            if (o[0] + m.getSlot(0).x != t.x() + 20 + 1 || o[1] + m.getSlot(0).y != t.y() + 1)
                out.append(" 0 at ").append(o[0] + m.getSlot(0).x).append(',').append(o[1] + m.getSlot(0).y).append(" want ").append(t.x() + 21).append(',').append(t.y() + 1);
            if (m.getSlot(9).x != -10_000) out.append(" hidden 9 placed");
            if (m.getSlot(10).x == -10_000) out.append(" 10 offscreen");
            if (m.getSlot(27).x != -10_000 || m.getSlot(28).x != -10_000) out.append(" covered 27/28 placed");
            if (o[0] + m.getSlot(29).x != cg.x() + 2 * 18 + 1) out.append(" 29 at ").append(o[0] + m.getSlot(29).x);
            long covered = d.warnings().stream().filter(w -> w.contains("<panel>")).count();
            if (covered != 1) out.append(" cover warnings ").append(d.warnings());
            return out.toString();
        });
        check(moved.isEmpty(), "이동을 따르고 숨긴·덮인 칸은 화면 밖이어야 한다:" + moved);
        withDoc(ctx, d -> d.query("#cover").setStyle("pointer-events", "none"));
        ctx.waitTicks(3);
        String passThrough = ctx.computeOnClient(mc -> {
            var c = (UiContainerScreen) mc.gui.screen();
            var cg = c.document().query("#c");
            int[] o = UiContainerScreen.origin(c);
            var s27 = c.getMenu().getSlot(27);
            return o[0] + s27.x == cg.x() + 1 && o[1] + s27.y == cg.y() + 1 ? "" : " 27 at " + (o[0] + s27.x) + "," + (o[1] + s27.y);
        });
        check(passThrough.isEmpty(), "pointer-events: none 덮개는 칸을 가리지 않아야 한다:" + passThrough);
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);

        // 칠하지 않는 겹친 줄은 덮개가 아니고(그 안의 버튼은 덮개), opacity 는 그린 값(애니메이션)으로 본다
        reopenWith(ctx, world, """
                <screen>
                  <style>
                    @keyframes gthide { to { opacity: 0 } }
                    @keyframes gtshow { to { opacity: 1 } }
                    .gone { animation: gthide 100ms forwards }
                    #appear { opacity: 0; animation: gtshow 100ms forwards }
                  </style>
                  <column container-area="true" anchor="center">
                    <stack>
                      <item-grid id="o" from="0" count="9"/>
                      <row style="width: 162px; height: 18px; justify-content: flex-end"><button text="X" style="width: 18px; height: 18px"/></row>
                    </stack>
                    <column id="fade"><item-grid from="9" count="9"/></column>
                    <column id="appear"><item-grid from="18" count="9"/></column>
                    <item-grid from="54" count="9"/>
                  </column>
                </screen>
                """);
        withDoc(ctx, d -> d.query("#fade").addClass("gone"));
        ctx.waitTicks(10);
        String painted = ctx.computeOnClient(mc -> {
            var c = (UiContainerScreen) mc.gui.screen();
            UiDocument d = c.document();
            var o = d.query("#o");
            int[] or = UiContainerScreen.origin(c);
            var m = c.getMenu();
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < 8; i++) {
                if (or[0] + m.getSlot(i).x != o.x() + i * 18 + 1 || or[1] + m.getSlot(i).y != o.y() + 1) out.append(" overlay hid ").append(i);
            }
            if (m.getSlot(8).x != -10_000) out.append(" 8 under the button placed");
            if (m.getSlot(9).x != -10_000) out.append(" faded 9 placed");
            if (m.getSlot(18).x == -10_000) out.append(" appeared 18 offscreen");
            return out.toString();
        });
        check(painted.isEmpty(), "투명한 겹친 줄 아래 칸은 남고, 사라진 패널의 칸은 빠지고 나타난 패널의 칸은 놓여야 한다:" + painted);
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
    }

    /**
     * 5.16(code-issues 8.5-46): 효과가 없는 슬롯 태그를 요소마다 한 번 알린다. 메뉴 밖 번호(500), 두 번 잡힌 번호(먼저 것이 갖는다:
     * 같은 태그는 문서 순서, item-slot 이 격자보다 먼저), 1대1 문서의 슬롯 태그. 전에는 조용히 버려지거나 나중 것이 슬롯을 가져갔다.
     * 프레임마다 도는 배치가 경고를 되풀이하지 않는다(횟수 1). container-area 가 없으면 띠에는 나오지 않는 안내(작성 검사 경고)만 낸다.
     */
    private void slotDiagnostics(ClientGameTestContext ctx, TestSingleplayerContext world) {
        reopenWith(ctx, world, """
                <screen>
                  <column container-area="true" anchor="center">
                    <row><item-slot id="far" slot="500"/><item-slot id="a" slot="0"/><item-slot id="b" slot="0"/><item-slot id="s" slot="30"/></row>
                    <item-grid id="g" from="27" count="36"/>
                  </column>
                </screen>
                """);
        withDoc(ctx, UiDocument::requestRelayout);                                // 다시 배치해도 경고는 그대로 한 번
        ctx.waitTicks(5);
        String placed = ctx.computeOnClient(mc -> {
            var c = (UiContainerScreen) mc.gui.screen();
            UiDocument d = c.document();
            int[] o = UiContainerScreen.origin(c);
            var m = c.getMenu();
            StringBuilder out = new StringBuilder();
            var a = d.query("#a");
            var s = d.query("#s");
            if (o[0] + m.getSlot(0).x != a.x() + 1 || o[1] + m.getSlot(0).y != a.y() + 1) out.append(" 0 not on #a (").append(o[0] + m.getSlot(0).x).append(')');
            if (o[0] + m.getSlot(30).x != s.x() + 1 || o[1] + m.getSlot(30).y != s.y() + 1) out.append(" 30 not on #s (").append(o[0] + m.getSlot(30).x).append(')');
            int size = m.slots.size();
            java.util.Set<String> want = java.util.Set.of(
                    dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.doc.slot_not_in_menu", "item-slot", 500L, size),
                    dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.doc.slot_duplicate", "item-slot", 0, "item-slot"),
                    dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.doc.slot_duplicate", "item-grid", 30, "item-slot"));
            var got = runtimeWarnings(d);
            if (!got.keySet().equals(want)) out.append(" warnings ").append(got).append(" want ").append(want);
            got.forEach((w, n) -> { if (n != 1) out.append(" repeated x").append(n).append(": ").append(w); });
            return out.toString();
        });
        check(placed.isEmpty(), "효과 없는 슬롯 태그를 한 번씩 알리고 먼저 것이 슬롯을 가져야 한다:" + placed);
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);

        // 1대1 문서의 item-slot: 자리를 쓰지 않으니 알린다
        reopenWith(ctx, world, "<screen vanilla-slots=\"true\" use=\"none\"><item-slot slot=\"5\"/></screen>");
        ctx.waitTicks(5);
        String vanilla = ctx.computeOnClient(mc -> {
            var got = runtimeWarnings(doc(mc));
            String want = dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.doc.slot_vanilla_slots", "item-slot");
            return got.equals(Map.of(want, 1)) ? "" : " warnings " + got + " want " + want;
        });
        check(vanilla.isEmpty(), "vanilla-slots 문서의 item-slot 을 한 번 알려야 한다:" + vanilla);
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);

        // 대체된 상자의 interactive 칸: 효과가 없으니 알린다(메뉴 칸은 바닐라가 받는다)
        reopenWith(ctx, world, "<screen><column anchor=\"center\" container-area=\"true\"><item-grid from=\"0\" count=\"63\" interactive=\"true\"/></column></screen>");
        ctx.waitTicks(5);
        String inter = ctx.computeOnClient(mc -> {
            var got = runtimeWarnings(doc(mc));
            String want = dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.widget.interactive_on_container", "item-grid");
            return got.equals(Map.of(want, 1)) ? "" : " warnings " + got + " want " + want;
        });
        check(inter.isEmpty(), "대체된 상자의 interactive 를 한 번 알려야 한다:" + inter);
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);

        // container-area 없음: 작성 검사 안내만(위쪽 띠·실행 경고에는 없다)
        reopenWith(ctx, world, "<screen><column anchor=\"center\"><item-grid from=\"0\" count=\"63\"/></column></screen>");
        ctx.waitTicks(5);
        String hint = ctx.computeOnClient(mc -> {
            UiDocument d = doc(mc);
            String want = dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.doc.slot_no_container_area");
            var lint = d.diagnostics().stream().filter(e -> e.diagnostic().lint() && e.diagnostic().message().equals(want)).toList();
            StringBuilder out = new StringBuilder();
            if (lint.size() != 1 || lint.get(0).count() != 1) out.append(" hint ").append(lint);
            if (!runtimeWarnings(d).isEmpty()) out.append(" runtime ").append(runtimeWarnings(d));
            return out.toString();
        });
        check(hint.isEmpty(), "container-area 가 없으면 작성 검사 안내를 한 번 내야 한다:" + hint);
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
    }

    /** 작성 검사 경고가 아닌 진단(위쪽 띠에 나오는 것) → 횟수. 작성 검사(아직 선언되지 않은 {@code container-area} 속성 등)는 뺀다. */
    private static Map<String, Integer> runtimeWarnings(UiDocument d) {
        Map<String, Integer> out = new java.util.LinkedHashMap<>();
        for (var e : d.diagnostics()) if (!e.diagnostic().lint()) out.put(e.diagnostic().message(), e.count());
        return out;
    }

    /** 지금 컨테이너 문서를 잠금 안에서 고친다(스크립트 스레드와 겹치지 않게). */
    private static void withDoc(ClientGameTestContext ctx, java.util.function.Consumer<UiDocument> change) {
        ctx.runOnClient(mc -> {
            UiDocument d = doc(mc);
            var lock = d.lock();
            lock.lock();
            try {
                change.accept(d);
            } finally {
                lock.unlock();
            }
        });
    }

    private static dev.magyul.betteruiux.core.doc.BuiltinWidgets.Scroll scroll(Minecraft mc) {
        return (dev.magyul.betteruiux.core.doc.BuiltinWidgets.Scroll) doc(mc).findById("sc").widget;
    }

    /** 9x6 상자를 연다({@code minecraft:container/generic_9x6} → {@code chest6.uiml}). {@code bundle} 이면 플레이어의 번들을 상자 0번 칸에 옮긴다. */
    private void openChest6(ClientGameTestContext ctx, TestSingleplayerContext world, boolean bundle) {
        world.getServer().runOnServer(server -> {
            var p = server.getPlayerList().getPlayers().get(0);
            var box = new net.minecraft.world.SimpleContainer(54);
            if (bundle) {
                var inv = p.getInventory();
                for (int i = 0; i < inv.getContainerSize(); i++) {
                    if (inv.getItem(i).is(Items.BUNDLE)) {
                        box.setItem(0, inv.removeItemNoUpdate(i));
                        break;
                    }
                }
            }
            p.openMenu(new SimpleMenuProvider((id, inv, pl) -> ChestMenu.sixRows(id, inv, box), Component.literal("GT Chest 6")));
        });
        waitUntil(ctx, mc -> mc.gui.screen() instanceof UiContainerScreen c && "minecraft:container/generic_9x6".equals(c.replacedScreenId()), "9x6 상자가 gt_cont 문서로 대체돼야 한다");
        waitUntil(ctx, mc -> doc(mc) != null && !doc(mc).layoutPending() && !doc(mc).scriptBusy(), "배치가 반영돼야 한다");
        ctx.waitTicks(2);
    }

    /**
     * 5.2: 자유 배치 인벤토리 문서가 옮긴 공유 {@code player.inventoryMenu} 의 {@code Slot.x/y} 를 닫을 때, 실행 중 1대1 로 바뀔 때 되돌린다.
     * 전에는 옮긴 자리(9번은 화면 밖 -10000)가 그 뒤의 바닐라 {@code InventoryScreen}(openVanilla, 대체 실패)에 남았다.
     * 3.6: 창 크기 바꾸기 중 원래 화면이 크리에이티브로 넘기면 지워진 호스트가 {@code init} 을 다시 돌려 되돌린 슬롯을 또 옮겼다.
     */
    private void slotsRestored(ClientGameTestContext ctx) {
        write(packs.resolve("gt_cont/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:container/generic_9x3\": \"chest.uiml\","
                + " \"minecraft:inventory\": \"inv.uiml\"}}");
        String free = "<screen><column container-area=\"true\"><item-grid id=\"g\" from=\"36\" count=\"9\"/></column></screen>";
        write(packs.resolve("gt_cont/inv.uiml"), free);
        write(packs.resolve("gt_cont/panel.uiml"), "<screen><label text=\"panel\"/></screen>");
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        int[][] home = ctx.computeOnClient(mc -> positions(mc.player.inventoryMenu));
        check(home[9][0] == 8 && home[9][1] == 84 && home[36][0] == 8 && home[36][1] == 142,
                "바닐라 인벤토리 자리가 시험 시작에 맞아야 한다: 9=" + java.util.Arrays.toString(home[9]) + " 36=" + java.util.Arrays.toString(home[36]));

        // 닫은 뒤 openVanilla 로 연 바닐라 인벤토리
        openInventory(ctx);
        checkMoved(ctx, home);
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
        ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.screen.ScreenReplacer.openWithoutReplacing(
                new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
        checkVanillaAt(ctx, home, "openWithoutReplacing");

        // 하위 화면을 열었다가 Esc 로 같은 호스트에 돌아온다: removed 가 바닐라 자리로 되돌린 슬롯을 돌아올 때 다시 놓아야 한다.
        // 다시 놓지 않으면 자유 배치 위에서 아이템과 클릭 상자가 바닐라 자리에 남는다
        openInventory(ctx);
        String first = ctx.computeOnClient(ContainerPlacementClientGameTest::placedOnGrid);
        check(first.isEmpty(), "문서가 슬롯을 #g 칸에 놓아야 한다:" + first);
        var host = ctx.computeOnClient(mc -> mc.gui.screen());
        ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.UiOpener.openChild("packs:gt_cont/panel", mc.gui.screen()));
        waitUntil(ctx, mc -> mc.gui.screen() instanceof dev.magyul.betteruiux.mc26.screen.UiScreen u && "packs:gt_cont/panel".equals(u.uiId()), "하위 화면이 열려야 한다");
        String under = ctx.computeOnClient(mc -> diff(home, positions(mc.player.inventoryMenu)));
        check(under.isEmpty(), "하위 화면이 열린 동안 슬롯은 바닐라 자리여야 한다:" + under);
        ctx.getInput().pressKey(KEY_ESCAPE);
        waitUntil(ctx, mc -> mc.gui.screen() == host, "하위 화면의 Esc 는 같은 인벤토리 화면으로 돌아와야 한다");
        waitUntil(ctx, mc -> doc(mc) != null && !doc(mc).layoutPending(), "배치가 반영돼야 한다");
        ctx.waitTicks(2);
        String back = ctx.computeOnClient(ContainerPlacementClientGameTest::placedOnGrid);
        check(back.isEmpty(), "하위 화면에서 돌아오면 슬롯을 다시 #g 칸에 놓아야 한다:" + back);
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);

        // 열린 채 1대1(vanilla-slots)로 바뀐다
        openInventory(ctx);
        checkMoved(ctx, home);
        ctx.runOnClient(mc -> {
            UiDocument d = doc(mc);
            var lock = d.lock();
            lock.lock();
            try {
                d.query("screen").setAttr("vanilla-slots", "true");
            } finally {
                lock.unlock();
            }
        });
        ctx.waitTicks(3);
        String live = ctx.computeOnClient(mc -> diff(home, positions(mc.player.inventoryMenu)));
        check(live.isEmpty(), "실행 중 1대1 로 바뀌면 슬롯이 바닐라 자리여야 한다:" + live);
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);

        // 창 크기 바꾸기에서 원래 화면의 init 이 크리에이티브로 넘긴다(screen-replace-plan 3.6): 지워진 호스트가 다시 init 해 되돌린 슬롯을 옮기지 않는다.
        // 서버는 서바이벌이라 크리에이티브 화면이 다음 틱에 되돌아가므로 한 번의 runOnClient 안에서 본다
        openInventory(ctx);
        checkMoved(ctx, home);
        String resized = ctx.computeOnClient(mc -> {
            mc.player.getAbilities().instabuild = true;
            try {
                mc.gui.screen().resize(mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
                var s = mc.gui.screen();
                if (!(s instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen))
                    return " screen=" + (s == null ? "null" : s.getClass().getSimpleName());
                return diff(home, positions(mc.player.inventoryMenu));
            } finally {
                mc.player.getAbilities().instabuild = false;
                mc.player.closeContainer();
            }
        });
        check(resized.isEmpty(), "크리에이티브로 넘긴 뒤 슬롯이 바닐라 자리여야 한다:" + resized);
        ctx.waitFor(mc -> mc.gui.screen() == null);

        // 깨진 문서: 대체가 실패해 바닐라가 열린다
        openInventory(ctx);
        checkMoved(ctx, home);
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
        write(packs.resolve("gt_cont/inv.uiml"), "<screen><column container-area=\"true\"><item-grid from=\"36\"");
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        ctx.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
        checkVanillaAt(ctx, home, "broken document");
        write(packs.resolve("gt_cont/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:container/generic_9x3\": \"chest.uiml\"}}");
        ctx.runOnClient(mc -> UiApi.reloadPacks());
    }

    /**
     * 5.0 의 프레임 스냅숏 + 5.12: 바닐라는 {@code isHovering} 을 슬롯마다, 매 프레임과 마우스 이벤트마다 부른다. 전에는 그 안의 레시피 책 검사가
     * 1대1 여부를 보려고 트리 전체를 잠금 없이 질의해, 다른 스레드가 잠금 안에서 DOM 을 바꾸는 중이면 {@code ConcurrentModificationException} 으로
     * 튕길 수 있었다. 다른 스레드가 노드 200개를 계속 더하고 지우는 1대1 인벤토리에서 슬롯 호버를 직접 묻고, 마우스를 슬롯 위에 둔 채 프레임을 돌린다.
     * 마우스 처리기도 바닐라 처리 전에 잠금 안에서 스냅숏을 다시 찍는다: 같은 동안 슬롯 위 휠을 직접 계속 보내고, 실제 클릭·끌기(빠른 제작)·뗌으로
     * 흙을 나눈 뒤 클라이언트와 서버 메뉴가 같은지 본다(레시피 책 위임 {@code rb.mouseClicked}·{@code slotClicked} 도 이 길을 탄다).
     */
    private void hoverUnderDomChurn(ClientGameTestContext ctx, TestSingleplayerContext world) {
        world.getServer().runCommand("clear @a");
        world.getServer().runCommand("give @a minecraft:dirt 5");                // 인벤토리 메뉴 36번(핫바 첫 칸)에 들어간다
        ctx.waitFor(mc -> mc.player.getInventory().countItem(Items.DIRT) == 5);
        write(packs.resolve("gt_cont/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:container/generic_9x3\": \"chest.uiml\","
                + " \"minecraft:inventory\": \"inv.uiml\"}}");
        write(packs.resolve("gt_cont/inv.uiml"), "<screen vanilla-slots=\"true\" use=\"none\"><column id=\"churn\"/></screen>");
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        openInventory(ctx);
        UiDocument d = ctx.computeOnClient(ContainerPlacementClientGameTest::doc);
        var parent = ctx.computeOnClient(mc -> {
            var lock = d.lock();
            lock.lock();
            try {
                return d.query("#churn").node();
            } finally {
                lock.unlock();
            }
        });
        int[] at = slotCenter(ctx, 36);
        double gs = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        ctx.getInput().setCursorPos(at[0] * gs, at[1] * gs);
        ctx.waitTicks(2);

        var stop = new java.util.concurrent.atomic.AtomicBoolean();
        var churnError = new java.util.concurrent.atomic.AtomicReference<Throwable>();
        Thread churn = new Thread(() -> {
            java.util.List<dev.magyul.betteruiux.core.xml.UiNode> added = new java.util.ArrayList<>();
            try {
                while (!stop.get()) {
                    for (int i = 0; i < 200; i++) {
                        var n = new dev.magyul.betteruiux.core.xml.UiNode("label");
                        d.insertNode(parent, n, null);                   // 노드마다 문서 잠금을 잡고 놓는다(스크립트 DOM 처럼)
                        added.add(n);
                    }
                    for (var n : added) d.removeNode(n);
                    added.clear();
                    Thread.sleep(1);                                     // 렌더 스레드도 잠금을 잡을 틈
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Throwable t) {
                churnError.set(t);
            }
        }, "gt-dom-churn");
        churn.setDaemon(true);
        churn.start();
        try {
            // 직접: 1.5초 동안 모든 슬롯의 isHovering 을 묻는다. 36번(커서 아래)만 호버여야 한다
            String direct = ctx.computeOnClient(mc -> {
                var screen = (UiContainerScreen) mc.gui.screen();
                try {
                    var m = UiContainerScreen.class.getDeclaredMethod("isHovering", int.class, int.class, int.class, int.class, double.class, double.class);
                    m.setAccessible(true);
                    var slots = screen.getMenu().slots;
                    long end = System.nanoTime() + 1_500_000_000L;
                    int rounds = 0;
                    while (System.nanoTime() < end) {
                        for (int i = 0; i < slots.size(); i++) {
                            var s = slots.get(i);
                            boolean over = (Boolean) m.invoke(screen, s.x, s.y, 16, 16, (double) at[0], (double) at[1]);
                            if (over != (i == 36)) return " slot " + i + " hover=" + over;
                        }
                        rounds++;
                    }
                    return rounds > 0 ? "" : " no rounds";
                } catch (java.lang.reflect.InvocationTargetException e) {
                    return " " + e.getCause();
                } catch (ReflectiveOperationException e) {
                    return " " + e;
                }
            });
            check(direct.isEmpty(), "DOM 이 바뀌는 동안 슬롯 호버 판정이 튕기거나 틀리면 안 된다:" + direct);
            // 실제 프레임: 커서가 슬롯 위인 채로 2초
            ctx.waitTicks(40);
            check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiContainerScreen), "DOM 이 바뀌는 동안 인벤토리가 열려 있어야 한다");
            // 마우스 처리기의 스냅숏: 1초 동안 슬롯 36 위 휠을 직접 보낸다(흙은 번들이 아니라 아무것도 바뀌지 않는다)
            String wheel = ctx.computeOnClient(mc -> {
                var screen = mc.gui.screen();
                long end = System.nanoTime() + 1_000_000_000L;
                int rounds = 0;
                try {
                    while (System.nanoTime() < end) {
                        screen.mouseScrolled(at[0], at[1], 0, rounds % 2 == 0 ? -1 : 1);
                        rounds++;
                    }
                } catch (RuntimeException e) {
                    return " " + e;
                }
                return rounds > 0 ? "" : " no rounds";
            });
            check(wheel.isEmpty(), "DOM 이 바뀌는 동안 슬롯 위 휠이 튕기면 안 된다:" + wheel);
            // 실제 입력: 36번의 흙 5개를 집고, 37번에서 눌러 38번까지 끌어 떼면(빠른 제작) 2개씩 놓이고 1개가 남는다. 남은 것은 36번에 놓는다
            int[] at37 = slotCenter(ctx, 37), at38 = slotCenter(ctx, 38);
            clickAt(ctx, at, MOUSE_BUTTON_LEFT);
            waitUntil(ctx, mc -> mc.player.containerMenu.getCarried().getCount() == 5, "DOM 이 바뀌는 동안에도 클릭으로 흙 5개를 집어야 한다: " + churnState(ctx));
            ctx.getInput().setCursorPos(at37[0] * gs, at37[1] * gs);
            ctx.waitTicks(2);
            ctx.getInput().holdMouse(MOUSE_BUTTON_LEFT);
            ctx.waitTicks(2);
            ctx.getInput().setCursorPos((at37[0] + 2) * gs, at37[1] * gs);        // 바닐라는 끌기 이벤트의 자리 칸만 빠른 제작에 넣는다: 37번 안에서 먼저 조금 움직인다
            ctx.waitTicks(2);
            ctx.getInput().setCursorPos(at38[0] * gs, at38[1] * gs);              // 누른 채 움직임: mouseDragged
            ctx.waitTicks(2);
            ctx.getInput().scroll(-1);                                            // 끄는 중 슬롯 위 휠(실제 입력)
            ctx.waitTicks(2);
            ctx.getInput().releaseMouse(MOUSE_BUTTON_LEFT);
            waitUntil(ctx, mc -> {
                var m = mc.player.containerMenu;
                return m.getSlot(37).getItem().getCount() == 2 && m.getSlot(38).getItem().getCount() == 2 && m.getCarried().getCount() == 1;
            }, "DOM 이 바뀌는 동안 끌기로 2개씩 나눠 놓아야 한다: " + churnState(ctx));
            clickAt(ctx, at, MOUSE_BUTTON_LEFT);
            waitUntil(ctx, mc -> mc.player.containerMenu.getCarried().isEmpty() && mc.player.containerMenu.getSlot(36).getItem().getCount() == 1,
                    "남은 1개를 36번에 놓아야 한다: " + churnState(ctx));
            ctx.waitTicks(3);
            String server = world.getServer().computeOnServer(s -> {
                var m = s.getPlayerList().getPlayers().get(0).inventoryMenu;
                return m.getSlot(36).getItem().getCount() + "," + m.getSlot(37).getItem().getCount() + "," + m.getSlot(38).getItem().getCount()
                        + " carried=" + m.getCarried().getCount();
            });
            check("1,2,2 carried=0".equals(server), "서버 메뉴도 같아야 한다: " + server + " / " + churnState(ctx));
            check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiContainerScreen), "DOM 이 바뀌는 동안 클릭·끌기 뒤에도 인벤토리가 열려 있어야 한다");
        } finally {
            stop.set(true);
            try {
                churn.join(5_000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        check(churnError.get() == null, "DOM 을 바꾸는 스레드가 실패하면 안 된다: " + churnError.get());
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
        write(packs.resolve("gt_cont/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:container/generic_9x3\": \"chest.uiml\"}}");
        ctx.runOnClient(mc -> UiApi.reloadPacks());
    }

    private void openInventory(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
        waitUntil(ctx, mc -> mc.gui.screen() instanceof UiContainerScreen c && "minecraft:inventory".equals(c.replacedScreenId()), "인벤토리가 gt_cont 문서로 대체돼야 한다");
        waitUntil(ctx, mc -> doc(mc) != null && !doc(mc).layoutPending() && !doc(mc).scriptBusy(), "배치가 반영돼야 한다");
        ctx.waitTicks(2);
    }

    /** 자유 배치 문서가 슬롯을 옮겼다: 9번(가방 첫 칸)은 화면 밖, 36번(핫바 첫 칸)은 다른 자리. */
    private static void checkMoved(ClientGameTestContext ctx, int[][] home) {
        int[][] now = ctx.computeOnClient(mc -> positions(mc.player.inventoryMenu));
        check(now[9][0] == -10_000 && (now[36][0] != home[36][0] || now[36][1] != home[36][1]),
                "문서가 슬롯을 옮겨야 이 시험이 뜻이 있다: 9=" + java.util.Arrays.toString(now[9]) + " 36=" + java.util.Arrays.toString(now[36]));
    }

    /** 바닐라 인벤토리 화면이 열렸고 모든 슬롯이 처음 자리다. 닫고 돌아간다. */
    private static void checkVanillaAt(ClientGameTestContext ctx, int[][] home, String how) {
        waitUntil(ctx, mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen, how + ": 바닐라 인벤토리가 열려야 한다");
        ctx.waitTicks(2);
        String bad = ctx.computeOnClient(mc -> diff(home, positions(mc.player.inventoryMenu)));
        check(bad.isEmpty(), how + ": 닫은 뒤 바닐라 인벤토리의 슬롯이 처음 자리여야 한다:" + bad);
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
    }

    /** 대체된 인벤토리가 36번(핫바 첫 칸)을 {@code #g} 의 첫 칸(x+1, y+1)에, 9번(가방 첫 칸)을 화면 밖에 두었는가. 틀린 것을 적어 돌려준다. */
    private static String placedOnGrid(Minecraft mc) {
        if (!(mc.gui.screen() instanceof UiContainerScreen c)) return " screen=" + mc.gui.screen();
        var g = c.document().query("#g");
        int[] o = UiContainerScreen.origin(c);
        var s36 = c.getMenu().getSlot(36);
        var s9 = c.getMenu().getSlot(9);
        StringBuilder out = new StringBuilder();
        if (o[0] + s36.x != g.x() + 1 || o[1] + s36.y != g.y() + 1)
            out.append(" 36 at ").append(o[0] + s36.x).append(',').append(o[1] + s36.y).append(" want ").append(g.x() + 1).append(',').append(g.y() + 1);
        if (s9.x != -10_000 || s9.y != -10_000) out.append(" 9 at ").append(s9.x).append(',').append(s9.y).append(" want -10000");
        return out.toString();
    }

    private static int[][] positions(net.minecraft.world.inventory.AbstractContainerMenu menu) {
        int[][] out = new int[menu.slots.size()][];
        for (int i = 0; i < out.length; i++) out[i] = new int[] {menu.slots.get(i).x, menu.slots.get(i).y};
        return out;
    }

    private static String diff(int[][] want, int[][] got) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < want.length; i++)
            if (want[i][0] != got[i][0] || want[i][1] != got[i][1])
                out.append(' ').append(i).append('=').append(got[i][0]).append(',').append(got[i][1]).append(" want ").append(want[i][0]).append(',').append(want[i][1]);
        return out.toString();
    }

    /**
     * F10g-3(사용자 보고): 대체된 상자 화면의 {@code items} 칸을 누르면 스크립트가 {@code slotclick} 을 받고, {@code document.data} 에 새 목록을
     * 대입하면 칸이 바뀐다(읽은 값은 얼린 복사본이라 제자리 수정은 반영되지 않는다). 게임 메뉴의 칸은 그대로다.
     */
    private void dataCellInChest(ClientGameTestContext ctx, TestSingleplayerContext world) {
        reopenWith(ctx, world, """
                <screen>
                  <script>
                    document.data.test = [{ id: 'minecraft:diamond', count: 64 }];
                    document.getElementById('dt').addEventListener('slotclick', (e) => {
                      const next = e.item && e.item.id === 'minecraft:diamond' ? 'minecraft:dirt' : 'minecraft:diamond';
                      document.data.test = [{ id: next, count: 64 }];
                    });
                  </script>
                  <column container-area="true" anchor="center">
                    <item-grid from="0" count="27" columns="9"/>
                    <item-grid from="27" count="36" columns="9"/>
                  </column>
                  <item-grid id="dt" items="{test}" count="1" anchor="top-left" x="4" y="4"/>
                </screen>
                """);
        waitUntil(ctx, mc -> {
            var s = dev.magyul.betteruiux.mc26.widget.ContainerWidgets.paintedStack(doc(mc).query("#dt"));
            return s != null && s.is(Items.DIAMOND);
        }, "스크립트가 준 다이아몬드가 칸에 보여야 한다");
        clickAt(ctx, center(ctx, "#dt"), MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> {
            var s = dev.magyul.betteruiux.mc26.widget.ContainerWidgets.paintedStack(doc(mc).query("#dt"));
            return s != null && s.is(Items.DIRT);
        }, "상자 화면에서도 칸을 누르면 slotclick → 새 목록 대입으로 흙이 돼야 한다");
        // F10e-3(5.14): GUI 영역 밖으로 나간 문서 요소는 extraAreas() 에 든다(레시피 뷰어의 배제 영역)
        String areas = ctx.computeOnClient(mc -> {
            var c = (UiContainerScreen) mc.gui.screen();
            var e = doc(mc).query("#dt");
            return c.extraAreas().stream().map(r -> r.getX() + "," + r.getY() + "," + r.getWidth() + "," + r.getHeight()).toList() + " dt@" + e.x() + "," + e.y();
        });
        check(!areas.startsWith("[]"), "GUI 영역 밖의 요소가 extraAreas 에 있어야 한다: " + areas);
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
    }

    private void reopenWith(ClientGameTestContext ctx, TestSingleplayerContext world, String chestUiml) {
        write(packs.resolve("gt_cont/chest.uiml"), chestUiml);
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        openChest(ctx, world);
    }

    // ---- 키·포커스(screen-replace-plan 4.2·4.3, 9.4) ----

    /**
     * 연결 입력 칸이 있는 컨테이너 화면(모드 화면 흉내). {@code AbstractContainerScreen} 직속이고 입력 메서드를 재정의하지 않아 메뉴 id 로 대체된다.
     * 모루처럼 init 에서 입력 칸에 포커스를 주고, 크기를 바꾸면 칸을 새로 만든다.
     */
    public static final class GtEditScreen extends net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<ChestMenu> {
        /** true 면 모루처럼 입력 칸이 포커스를 잃지 않는다({@code setCanLoseFocus(false)}). */
        static volatile boolean keepFocus;
        net.minecraft.client.gui.components.EditBox box;

        public GtEditScreen(ChestMenu menu, net.minecraft.world.entity.player.Inventory inventory, Component title) { super(menu, inventory, title); }

        @Override
        protected void init() {
            super.init();
            box = new net.minecraft.client.gui.components.EditBox(this.font, leftPos + 60, topPos + 3, 100, 12, Component.literal("GT name"));
            box.setMaxLength(50);
            box.setCanLoseFocus(!keepFocus);
            addRenderableWidget(box);
            setInitialFocus(box);
        }
    }

    /** 연결 입력 칸이 있는 보통 화면(UiScreen 으로 대체된다). 채팅처럼 입력 칸이 포커스를 잃지 않는다. */
    public static final class GtNameScreen extends net.minecraft.client.gui.screens.Screen {
        net.minecraft.client.gui.components.EditBox box;

        public GtNameScreen() { super(Component.literal("GT Name")); }

        @Override
        protected void init() {
            box = new net.minecraft.client.gui.components.EditBox(this.font, this.width / 2 - 50, 40, 100, 12, Component.literal("GT name"));
            box.setCanLoseFocus(false);
            addRenderableWidget(box);
            setInitialFocus(box);
        }
    }

    /** 1대1 상자 문서: 연결 입력 칸, 문서 입력 칸·숫자 칸·체크박스, 오른쪽 클릭 메뉴(popover). 칸들은 상자 GUI 왼쪽 위 바깥에 둔다. */
    private static final String KEYS_CHEST = """
            <screen vanilla-slots="true" use="none">
              <stack id="edit" vanilla="kind:edit"/>
              <column style="position: fixed; left: 2px; top: 2px; width: 70px; gap: 4px">
                <textfield id="f" style="width: 60px"/>
                <number id="n" style="width: 60px"/>
                <checkbox id="c" text="c"/>
                <panel id="area" context-menu="#pop" style="width: 60px; height: 12px"/>
              </column>
              <popover id="pop" style="width: 40px; height: 20px"><label text="menu"/></popover>
            </screen>
            """;

    /** 메뉴 번호 54(핫바 첫 칸)에 흙 5, 55 에 돌 3. 상자 문서를 {@code chestUiml} 로 바꾼다. */
    private void keysSetup(ClientGameTestContext ctx, TestSingleplayerContext world, String chestUiml) {
        write(packs.resolve("gt_cont/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:container/generic_9x3\": \"keys.uiml\","
                + " \"minecraft:inventory\": \"keys_inv.uiml\", \"class:" + GtNameScreen.class.getName() + "\": \"keys_name.uiml\"}}");
        write(packs.resolve("gt_cont/keys.uiml"), chestUiml);
        write(packs.resolve("gt_cont/keys_inv.uiml"), "<screen vanilla-slots=\"true\" use=\"none\"><textfield id=\"f\" style=\"position: fixed; left: 2px; top: 2px; width: 60px\"/></screen>");
        write(packs.resolve("gt_cont/keys_name.uiml"), "<screen use=\"none\"><stack id=\"edit\" vanilla=\"kind:edit\"/>"
                + "<textfield id=\"f\" style=\"position: fixed; left: 2px; top: 2px; width: 60px\"/></screen>");
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        serverClosed(ctx, world);                                          // 서버가 상자를 닫은 뒤에 준다(stalePlacement 와 같은 까닭)
        world.getServer().runCommand("clear @a");
        world.getServer().runCommand("give @a minecraft:dirt 5");
        world.getServer().runCommand("give @a minecraft:stone 3");
        ctx.waitFor(mc -> mc.player.getInventory().countItem(Items.DIRT) == 5 && mc.player.getInventory().countItem(Items.STONE) == 3);
    }

    /** 키 시험이 끝나면 처음 상자 문서로 돌린다. */
    private void keysTeardown(ClientGameTestContext ctx) {
        write(packs.resolve("gt_cont/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:container/generic_9x3\": \"chest.uiml\"}}");
        ctx.runOnClient(mc -> UiApi.reloadPacks());
    }

    /**
     * 4.2 (a): 연결한 바닐라 입력 칸({@code vanilla="kind:edit"})이 키를 받는다. 전에는 키가 {@code AbstractContainerScreen.keyPressed} 로 가서
     * 돌 위에서 Q 가 돌을 버리고, 1 이 핫바와 바꾸고, E 가 화면을 닫았다. 크기를 바꿔 원래 화면이 새로 만든 칸도 받는다.
     * 그다음 문서 {@code <textfield>} 가 연결 칸보다 먼저 받고, 슬롯을 누르면 문서 포커스가 풀리며 SDL 글 입력이 아직 포커스를 가진 연결 칸에 돌아간다(4.3 (b)).
     */
    private void linkedEditBoxKeys(ClientGameTestContext ctx, TestSingleplayerContext world) {
        keysSetup(ctx, world, KEYS_CHEST);
        openChest(ctx, world);
        ctx.runOnClient(mc -> mc.gui.setScreen(new GtEditScreen((ChestMenu) mc.player.containerMenu, mc.player.getInventory(), Component.literal("GT Edit"))));
        waitUntil(ctx, mc -> mc.gui.screen() instanceof UiContainerScreen c && c.shadow().original instanceof GtEditScreen && c.document().query("#edit").width() > 0,
                "연결 입력 칸이 있는 화면이 대체되고 #edit 이 칸 자리에 놓여야 한다");
        ctx.waitTicks(2);
        clickAt(ctx, center(ctx, "#edit"), MOUSE_BUTTON_LEFT);
        hover(ctx, slotCenter(ctx, HOTBAR0 + 1));                                 // 돌 위: 새면 Q 가 버리고 1 이 바꾼다
        typeKey(ctx, InputConstants.KEY_Q, 'q');
        typeKey(ctx, InputConstants.KEY_1, '1');
        typeKey(ctx, InputConstants.KEY_E, 'e');
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiContainerScreen), "E 가 화면을 닫으면 안 된다: " + state(ctx));
        check("q1e".equals(ctx.computeOnClient(mc -> editBox(mc).getValue())), "연결 입력 칸에 q1e 가 들어가야 한다: '" + ctx.computeOnClient(mc -> editBox(mc).getValue()) + "'");
        checkHotbarKept(ctx, world, "연결 입력 칸에 친 키");

        var before = ctx.computeOnClient(ContainerPlacementClientGameTest::editBox);
        ctx.getInput().resizeWindow(1600, 900);                                    // 원래 화면이 새 EditBox 를 만들고 포커스를 준다(모루와 같다)
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> editBox(mc) != before), "크기를 바꾸면 원래 화면이 입력 칸을 새로 만들어야 이 시험이 뜻이 있다");
        typeKey(ctx, InputConstants.KEY_X, 'x');
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> editBox(mc).getValue().endsWith("x")), "새 입력 칸이 x 를 받아야 한다: '" + ctx.computeOnClient(mc -> editBox(mc).getValue()) + "'");
        ctx.getInput().resizeWindow(1920, 1080);
        ctx.waitTicks(5);

        // 문서 입력 칸이 먼저. 크기를 바꿔 원래 화면이 새로 만들고 스스로 포커스를 준 칸도 문서 칸을 누르면 포커스를 잃는다(바닐라에서 다른 칸을 누른 것과 같다):
        // 전에는 낡은 누른 칸만 풀려고 해 새 칸이 포커스를 가진 채 남았다(doApply 가 낡은 참조를 버려야 새 칸을 푼다)
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> editBox(mc) != before && editBox(mc).isFocused()), "크기를 되돌리면 원래 화면이 새 칸을 만들고 포커스를 줘야 이 시험이 뜻이 있다");
        String boxValue = ctx.computeOnClient(mc -> editBox(mc).getValue());
        clickAt(ctx, center(ctx, "#f"), MOUSE_BUTTON_LEFT);
        check(!ctx.computeOnClient(mc -> editBox(mc).isFocused()), "문서 칸을 누르면 원래 화면이 포커스를 준 새 칸도 포커스를 잃어야 한다");
        typeKey(ctx, InputConstants.KEY_A, 'a');
        typeKey(ctx, InputConstants.KEY_B, 'b');
        ctx.waitTicks(2);
        check("ab".equals(ctx.computeOnClient(mc -> doc(mc).query("#f").attr("value"))), "#f 에 ab 가 들어가야 한다: " + ctx.computeOnClient(mc -> doc(mc).query("#f").attr("value")));
        check(boxValue.equals(ctx.computeOnClient(mc -> editBox(mc).getValue())), "연결 입력 칸은 그대로여야 한다: " + ctx.computeOnClient(mc -> editBox(mc).getValue()));
        check(ctx.computeOnClient(mc -> textInputOwner(mc) == mc.gui.screen()), "문서 칸이 SDL 글 입력을 가져야 한다");

        // 슬롯을 누르면(돌을 집고 놓기) 문서 포커스가 풀린다. 포커스를 가진 연결 칸이 없으니 글 입력은 꺼진다
        clickAt(ctx, slotCenter(ctx, HOTBAR0 + 1), MOUSE_BUTTON_LEFT);
        clickAt(ctx, slotCenter(ctx, HOTBAR0 + 1), MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> mc.player.containerMenu.getCarried().isEmpty() && mc.player.containerMenu.getSlot(HOTBAR0 + 1).getItem().getCount() == 3, "돌을 집고 제자리에 놓아야 한다: " + state(ctx));
        check(ctx.computeOnClient(mc -> doc(mc).focusedElement() == null), "슬롯을 누르면 문서 포커스가 풀려야 한다: " + ctx.computeOnClient(mc -> String.valueOf(doc(mc).focusedElement())));
        check(!ctx.computeOnClient(ContainerPlacementClientGameTest::textInputEnabled), "포커스를 가진 칸이 없으면 SDL 글 입력이 꺼져야 한다");

        // 4.3 (a): #f 에 포커스가 있을 때 연결 칸을 누르면 문서 포커스가 풀리고 글 입력과 키는 그 칸으로 간다
        clickAt(ctx, center(ctx, "#f"), MOUSE_BUTTON_LEFT);
        check("f".equals(ctx.computeOnClient(mc -> doc(mc).focusedElement() == null ? null : doc(mc).focusedElement().id())), "#f 를 누르면 포커스를 받아야 한다");
        clickAt(ctx, center(ctx, "#edit"), MOUSE_BUTTON_LEFT);
        check(ctx.computeOnClient(mc -> doc(mc).focusedElement() == null), "연결 칸을 누르면 문서 포커스가 풀려야 한다: " + ctx.computeOnClient(mc -> String.valueOf(doc(mc).focusedElement())));
        check(ctx.computeOnClient(mc -> editBox(mc).isFocused() && textInputEnabled(mc) && textInputOwner(mc) == editBox(mc)), "누른 연결 칸이 포커스와 SDL 글 입력을 가져야 한다");
        typeKey(ctx, InputConstants.KEY_Y, 'y');
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> editBox(mc).getValue().equals(boxValue + "y")), "y 는 연결 칸에 가야 한다: '" + ctx.computeOnClient(mc -> editBox(mc).getValue()) + "'");
        check("ab".equals(ctx.computeOnClient(mc -> doc(mc).query("#f").attr("value"))), "#f 는 그대로여야 한다");
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
    }

    /**
     * 4.3 (b): 포커스를 잃지 않는 연결 칸(모루처럼 {@code setCanLoseFocus(false)}). 문서 칸이 스스로 포커스를 놓으면(Esc) SDL 글 입력이 그 칸에 돌아간다.
     * 전에는 슬롯·연결 클릭의 blur 뒤에만 돌려줘, Esc 뒤에는 글 입력이 꺼진 채 연결 칸이 키(E 포함)를 삼켜 실제 게임에서 글자도 안 오고 E 로 닫히지도 않았다.
     * ({@code typeChar} 는 SDL 을 거치지 않으므로 글 입력이 켜졌는지를 직접 본다.)
     */
    private void linkedBoxKeepsFocus(ClientGameTestContext ctx, TestSingleplayerContext world) {
        keysSetup(ctx, world, KEYS_CHEST);
        GtEditScreen.keepFocus = true;
        try {
            openChest(ctx, world);
            ctx.runOnClient(mc -> mc.gui.setScreen(new GtEditScreen((ChestMenu) mc.player.containerMenu, mc.player.getInventory(), Component.literal("GT Edit"))));
            waitUntil(ctx, mc -> mc.gui.screen() instanceof UiContainerScreen c && c.shadow().original instanceof GtEditScreen && c.document().query("#edit").width() > 0,
                    "연결 입력 칸이 있는 화면이 대체되고 #edit 이 칸 자리에 놓여야 한다");
            ctx.waitTicks(2);
            clickAt(ctx, center(ctx, "#f"), MOUSE_BUTTON_LEFT);
            check("f".equals(ctx.computeOnClient(mc -> doc(mc).focusedElement() == null ? null : doc(mc).focusedElement().id())), "#f 를 누르면 포커스를 받아야 한다");
            check(ctx.computeOnClient(mc -> editBox(mc).isFocused()), "포커스를 잃지 않는 칸은 #f 를 눌러도 포커스를 가져야 이 시험이 뜻이 있다");
            typeKey(ctx, InputConstants.KEY_A, 'a');
            ctx.waitTicks(2);
            check("a".equals(ctx.computeOnClient(mc -> doc(mc).query("#f").attr("value"))) && ctx.computeOnClient(mc -> editBox(mc).getValue().isEmpty()),
                    "a 는 #f 에 가야 한다: #f='" + ctx.computeOnClient(mc -> doc(mc).query("#f").attr("value")) + "' box='" + ctx.computeOnClient(mc -> editBox(mc).getValue()) + "'");
            ctx.getInput().pressKey(KEY_ESCAPE);                                     // #f 의 포커스만 푼다
            ctx.waitTicks(2);
            check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiContainerScreen && doc(mc).focusedElement() == null), "Esc 는 #f 의 포커스만 풀어야 한다");
            check(ctx.computeOnClient(mc -> textInputEnabled(mc) && textInputOwner(mc) == editBox(mc)),
                    "#f 가 포커스를 놓으면 포커스를 가진 연결 칸에 SDL 글 입력이 돌아가야 한다: enabled=" + ctx.computeOnClient(ContainerPlacementClientGameTest::textInputEnabled));
            typeKey(ctx, InputConstants.KEY_E, 'e');
            ctx.waitTicks(2);
            check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiContainerScreen), "연결 칸이 글을 받는 동안 E 는 화면을 닫지 않는다");
            check("e".equals(ctx.computeOnClient(mc -> editBox(mc).getValue())), "e 는 연결 칸에 가야 한다: '" + ctx.computeOnClient(mc -> editBox(mc).getValue()) + "'");
            // 슬롯 클릭으로 풀린 #f 도 같다(4.3 (a)·(b))
            clickAt(ctx, center(ctx, "#f"), MOUSE_BUTTON_LEFT);
            check(ctx.computeOnClient(mc -> doc(mc).focusedElement() != null && textInputOwner(mc) == mc.gui.screen()), "#f 를 다시 누르면 문서 칸이 글 입력을 가져야 한다");
            clickAt(ctx, slotCenter(ctx, 0), MOUSE_BUTTON_LEFT);                     // 빈 상자 칸
            check(ctx.computeOnClient(mc -> doc(mc).focusedElement() == null && textInputEnabled(mc) && textInputOwner(mc) == editBox(mc)),
                    "슬롯을 누르면 문서 포커스가 풀리고 연결 칸이 글 입력을 다시 가져야 한다");
            // 문서 안의 다른 것(체크박스)을 눌러 #f 가 포커스를 잃어도 같다: 호스트 클릭 경로가 아니라 텍스트 입력 처리기가 돌려준다.
            // 안 돌려주면 글 입력이 꺼진 채 연결 칸이 E 를 삼켜 실제 게임에서 글자도 안 오고 닫히지도 않는다
            clickAt(ctx, center(ctx, "#f"), MOUSE_BUTTON_LEFT);
            check(ctx.computeOnClient(mc -> textInputOwner(mc) == mc.gui.screen()), "#f 를 다시 누르면 문서 칸이 글 입력을 가져야 한다");
            clickAt(ctx, center(ctx, "#c"), MOUSE_BUTTON_LEFT);
            check("c".equals(ctx.computeOnClient(mc -> doc(mc).focusedElement() == null ? null : doc(mc).focusedElement().id())), "체크박스가 포커스를 받아야 이 시험이 뜻이 있다");
            check(ctx.computeOnClient(mc -> textInputEnabled(mc) && textInputOwner(mc) == editBox(mc)), "문서 체크박스를 눌러 #f 가 풀리면 연결 칸이 글 입력을 다시 가져야 한다");
            typeKey(ctx, InputConstants.KEY_E, 'e');
            ctx.waitTicks(2);
            check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiContainerScreen) && "ee".equals(ctx.computeOnClient(mc -> editBox(mc).getValue())),
                    "체크박스 뒤의 e 는 연결 칸에 가야 한다: '" + ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiContainerScreen ? editBox(mc).getValue() : "(닫힘)") + "'");
            // 문서 바탕(빈 곳)을 눌러도 같다
            clickAt(ctx, center(ctx, "#f"), MOUSE_BUTTON_LEFT);
            check(ctx.computeOnClient(mc -> textInputOwner(mc) == mc.gui.screen()), "#f 를 다시 누르면 문서 칸이 글 입력을 가져야 한다");
            clickAt(ctx, ctx.computeOnClient(mc -> new int[] {4, mc.gui.screen().height - 4}), MOUSE_BUTTON_LEFT);
            check(ctx.computeOnClient(mc -> doc(mc).focusedElement() == null && textInputEnabled(mc) && textInputOwner(mc) == editBox(mc)),
                    "문서 바탕을 눌러 #f 가 풀리면 연결 칸이 글 입력을 다시 가져야 한다: focus=" + ctx.computeOnClient(mc -> String.valueOf(doc(mc).focusedElement())));
            // 문서 포커스가 없는데 글 입력이 꺼졌을 때(레시피 책 검색이 놓은 뒤처럼)도 슬롯 클릭이 연결 칸에 돌려준다. 전에는 문서 포커스가 없으면 건너뛰었다
            ctx.runOnClient(mc -> mc.textInputManager().stopTextInput());
            check(!ctx.computeOnClient(ContainerPlacementClientGameTest::textInputEnabled), "글 입력을 꺼야 이 시험이 뜻이 있다");
            clickAt(ctx, slotCenter(ctx, 0), MOUSE_BUTTON_LEFT);
            check(ctx.computeOnClient(mc -> textInputEnabled(mc) && textInputOwner(mc) == editBox(mc)), "문서 포커스 없이 슬롯을 눌러도 연결 칸이 글 입력을 다시 가져야 한다");
            ctx.getInput().pressKey(KEY_ESCAPE);
            ctx.waitFor(mc -> mc.gui.screen() == null);
        } finally {
            GtEditScreen.keepFocus = false;
        }
    }

    /**
     * 4.3·5.5: 맨 위에 그린 다른 모드의 위젯(원래 화면 쪽 잠금 단추, {@code <mod-widgets>} 없음)이 누름을 받으면 문서 포커스가 풀린다.
     * 안 풀리면 #f 의 캐럿이 남아 그 뒤의 키를 삼킨다.
     */
    private void overlayPressBlursField(ClientGameTestContext ctx, TestSingleplayerContext world) {
        keysSetup(ctx, world, KEYS_CHEST);
        registerSortMod();
        iconsOn = true;
        try {
            openChest(ctx, world);
            ctx.waitTicks(2);
            int[] lock = ctx.computeOnClient(mc -> {
                var c = (UiContainerScreen) mc.gui.screen();
                for (var f : c.shadow().foreign()) {
                    var w = f.widget();
                    if (!f.onHost() && f.text().isEmpty()) return new int[] {w.getX() + w.getWidth() / 2, w.getY() + w.getHeight() / 2};
                }
                return null;
            });
            check(lock != null, "원래 화면 쪽 잠금 단추가 외래 위젯으로 있어야 이 시험이 뜻이 있다");
            clickAt(ctx, center(ctx, "#f"), MOUSE_BUTTON_LEFT);
            check("f".equals(ctx.computeOnClient(mc -> doc(mc).focusedElement() == null ? null : doc(mc).focusedElement().id())), "#f 를 누르면 포커스를 받아야 한다");
            int before = iconLockPresses.get();
            clickAt(ctx, lock, MOUSE_BUTTON_LEFT);
            check(iconLockPresses.get() == before + 1, "잠금 단추가 누름을 받아야 한다: " + (iconLockPresses.get() - before));
            check(ctx.computeOnClient(mc -> doc(mc).focusedElement() == null && !textInputEnabled(mc)),
                    "외래 위젯을 누르면 문서 포커스와 글 입력이 풀려야 한다: focus=" + ctx.computeOnClient(mc -> String.valueOf(doc(mc).focusedElement())));
            ctx.getInput().pressKey(KEY_ESCAPE);
            ctx.waitFor(mc -> mc.gui.screen() == null);
        } finally {
            iconsOn = false;
        }
    }

    /**
     * 4.2 의 UiScreen 쪽: 문서 입력 칸이 원래 화면이 포커스를 준 연결 칸보다 먼저 키와 글자를 받는다. 연결 칸은 누른 칸이 아니어도 원래 화면의 포커스면 받으므로,
     * 전에는 포커스를 잃지 않는 칸(채팅 입력 같은)이 #f 에 친 글자와 Backspace 를 가져갔다. #f 가 포커스를 놓으면 글 입력이 그 칸에 돌아간다(4.3 (b)).
     */
    private void uiScreenFieldBeforeLinkedBox(ClientGameTestContext ctx, TestSingleplayerContext world) {
        keysSetup(ctx, world, KEYS_CHEST);
        ctx.runOnClient(mc -> mc.gui.setScreen(new GtNameScreen()));
        waitUntil(ctx, mc -> mc.gui.screen() instanceof dev.magyul.betteruiux.mc26.screen.UiScreen u && u.shadow() != null && u.shadow().original instanceof GtNameScreen
                && doc(mc).query("#f").width() > 0 && doc(mc).query("#edit").width() > 0 && !doc(mc).layoutPending(), "연결 입력 칸이 있는 보통 화면이 UiScreen 으로 대체돼야 한다");
        ctx.waitTicks(2);
        clickAt(ctx, center(ctx, "#f"), MOUSE_BUTTON_LEFT);
        check("f".equals(ctx.computeOnClient(mc -> doc(mc).focusedElement() == null ? null : doc(mc).focusedElement().id())), "#f 를 누르면 포커스를 받아야 한다");
        check(ctx.computeOnClient(mc -> nameBox(mc).isFocused()), "포커스를 잃지 않는 칸은 #f 를 눌러도 포커스를 가져야 이 시험이 뜻이 있다");
        typeKey(ctx, InputConstants.KEY_A, 'a');
        typeKey(ctx, InputConstants.KEY_B, 'b');
        ctx.getInput().pressKey(InputConstants.KEY_BACKSPACE);
        ctx.waitTicks(2);
        check("a".equals(ctx.computeOnClient(mc -> doc(mc).query("#f").attr("value"))) && ctx.computeOnClient(mc -> nameBox(mc).getValue().isEmpty()),
                "a, b, Backspace 는 #f 에 가야 한다: #f='" + ctx.computeOnClient(mc -> doc(mc).query("#f").attr("value")) + "' box='" + ctx.computeOnClient(mc -> nameBox(mc).getValue()) + "'");
        ctx.getInput().pressKey(KEY_ESCAPE);                                         // #f 의 포커스만 푼다
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof dev.magyul.betteruiux.mc26.screen.UiScreen && doc(mc).focusedElement() == null), "Esc 는 #f 의 포커스만 풀어야 한다");
        check(ctx.computeOnClient(mc -> textInputEnabled(mc) && textInputOwner(mc) == nameBox(mc)), "#f 가 포커스를 놓으면 연결 칸에 SDL 글 입력이 돌아가야 한다");
        typeKey(ctx, InputConstants.KEY_X, 'x');
        ctx.waitTicks(2);
        check("x".equals(ctx.computeOnClient(mc -> nameBox(mc).getValue())), "x 는 연결 칸에 가야 한다: '" + ctx.computeOnClient(mc -> nameBox(mc).getValue()) + "'");
        // 4.3 (a): #f 에 포커스가 있을 때 연결 칸을 누르면 문서 포커스가 풀린다(UiScreen 의 연결 클릭). 안 풀리면 위의 첫 단계가 키를 #f 에 보낸다
        clickAt(ctx, center(ctx, "#f"), MOUSE_BUTTON_LEFT);
        check("f".equals(ctx.computeOnClient(mc -> doc(mc).focusedElement() == null ? null : doc(mc).focusedElement().id())), "#f 를 다시 누르면 포커스를 받아야 한다");
        clickAt(ctx, center(ctx, "#edit"), MOUSE_BUTTON_LEFT);
        check(ctx.computeOnClient(mc -> doc(mc).focusedElement() == null), "연결 칸을 누르면 문서 포커스가 풀려야 한다: " + ctx.computeOnClient(mc -> String.valueOf(doc(mc).focusedElement())));
        typeKey(ctx, InputConstants.KEY_Y, 'y');
        ctx.waitTicks(2);
        check("xy".equals(ctx.computeOnClient(mc -> nameBox(mc).getValue())), "y 는 연결 칸에 가야 한다: '" + ctx.computeOnClient(mc -> nameBox(mc).getValue()) + "'");
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
    }

    /**
     * {@code <screen vanilla-input="true">}(내장 chat.uiml 처럼): 원래 화면이 누름을 먼저 받는다. 문서 칸 #f 에 포커스가 있을 때 원래 화면이 받은 누름
     * (채팅 입력 줄 같은 연결 칸)은 #f 의 포커스를 푼다. 전에는 #f 가 포커스를 가진 채 남아 "문서 입력 칸이 먼저" 단계가 그 뒤의 키(Enter, ↑ 포함)와
     * 글자를 모두 #f 에 보냈고, 글 입력도 호스트가 가졌다.
     */
    private void uiScreenVanillaInputClickBlursField(ClientGameTestContext ctx, TestSingleplayerContext world) {
        keysSetup(ctx, world, KEYS_CHEST);
        write(packs.resolve("gt_cont/keys_name.uiml"), "<screen use=\"none\" vanilla-input=\"true\"><stack id=\"edit\" vanilla=\"kind:edit\"/>"
                + "<textfield id=\"f\" style=\"position: fixed; left: 2px; top: 2px; width: 60px\"/></screen>");
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        ctx.runOnClient(mc -> mc.gui.setScreen(new GtNameScreen()));
        waitUntil(ctx, mc -> mc.gui.screen() instanceof dev.magyul.betteruiux.mc26.screen.UiScreen u && u.shadow() != null && u.shadow().original instanceof GtNameScreen
                && "true".equals(doc(mc).query("screen").attr("vanilla-input")) && doc(mc).query("#f").width() > 0 && doc(mc).query("#edit").width() > 0 && !doc(mc).layoutPending(),
                "연결 입력 칸이 있는 보통 화면이 vanilla-input 문서의 UiScreen 으로 대체돼야 한다");
        ctx.waitTicks(2);
        clickAt(ctx, center(ctx, "#f"), MOUSE_BUTTON_LEFT);
        check("f".equals(ctx.computeOnClient(mc -> doc(mc).focusedElement() == null ? null : doc(mc).focusedElement().id())), "#f 를 누르면 포커스를 받아야 한다");
        typeKey(ctx, InputConstants.KEY_A, 'a');
        ctx.waitTicks(2);
        check("a".equals(ctx.computeOnClient(mc -> doc(mc).query("#f").attr("value"))) && ctx.computeOnClient(mc -> nameBox(mc).getValue().isEmpty()),
                "a 는 #f 에 가야 한다: #f='" + ctx.computeOnClient(mc -> doc(mc).query("#f").attr("value")) + "' box='" + ctx.computeOnClient(mc -> nameBox(mc).getValue()) + "'");
        clickAt(ctx, center(ctx, "#edit"), MOUSE_BUTTON_LEFT);                    // 원래 화면이 받는다(vanilla-input)
        check(ctx.computeOnClient(mc -> doc(mc).focusedElement() == null), "원래 화면이 받은 누름은 문서 포커스를 풀어야 한다: " + ctx.computeOnClient(mc -> String.valueOf(doc(mc).focusedElement())));
        check(ctx.computeOnClient(mc -> textInputEnabled(mc) && textInputOwner(mc) == nameBox(mc)), "연결 칸이 SDL 글 입력을 가져야 한다");
        typeKey(ctx, InputConstants.KEY_Y, 'y');
        ctx.getInput().pressKey(InputConstants.KEY_BACKSPACE);
        typeKey(ctx, InputConstants.KEY_Z, 'z');
        ctx.waitTicks(2);
        check("z".equals(ctx.computeOnClient(mc -> nameBox(mc).getValue())) && "a".equals(ctx.computeOnClient(mc -> doc(mc).query("#f").attr("value"))),
                "y, Backspace, z 는 연결 칸에 가야 한다: box='" + ctx.computeOnClient(mc -> nameBox(mc).getValue()) + "' #f='" + ctx.computeOnClient(mc -> doc(mc).query("#f").attr("value")) + "'");
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
    }

    private static net.minecraft.client.gui.components.EditBox nameBox(Minecraft mc) {
        return mc.gui.screen() instanceof dev.magyul.betteruiux.mc26.screen.UiScreen u && u.shadow() != null && u.shadow().original instanceof GtNameScreen g ? g.box : null;
    }

    /**
     * 4.3: 문서 입력 칸의 포커스는 슬롯을 누르거나 화면을 떠나면 풀린다. 전에는 #f 의 캐럿이 남아 슬롯 위의 1(핫바와 바꾸기)을 삼켰고,
     * 옵션에 갔다 돌아와도 글 입력은 꺼졌는데 포커스가 남았다.
     */
    private void focusAfterSlotClickAndRoundTrip(ClientGameTestContext ctx, TestSingleplayerContext world) {
        keysSetup(ctx, world, KEYS_CHEST);
        openChest(ctx, world);
        clickAt(ctx, center(ctx, "#f"), MOUSE_BUTTON_LEFT);
        check("f".equals(ctx.computeOnClient(mc -> doc(mc).focusedElement() == null ? null : doc(mc).focusedElement().id())), "#f 를 누르면 포커스를 받아야 한다");
        clickAt(ctx, slotCenter(ctx, HOTBAR0 + 1), MOUSE_BUTTON_LEFT);                 // 돌을 집고 놓는다
        clickAt(ctx, slotCenter(ctx, HOTBAR0 + 1), MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> mc.player.containerMenu.getCarried().isEmpty() && mc.player.containerMenu.getSlot(HOTBAR0 + 1).getItem().getCount() == 3, "돌을 집고 제자리에 놓아야 한다: " + state(ctx));
        ctx.getInput().pressKey(InputConstants.KEY_1);                               // 돌 위에서 1: 핫바 첫 칸(흙)과 바꾼다
        waitUntil(ctx, mc -> mc.player.containerMenu.getSlot(HOTBAR0).getItem().is(Items.STONE) && mc.player.containerMenu.getSlot(HOTBAR0 + 1).getItem().is(Items.DIRT),
                "슬롯을 누른 뒤에는 1 이 바닐라 숫자 키로 가야 한다: " + state(ctx));
        check(ctx.computeOnClient(mc -> doc(mc).focusedElement() == null), "슬롯을 누르면 문서 포커스가 풀려야 한다");

        clickAt(ctx, center(ctx, "#f"), MOUSE_BUTTON_LEFT);
        UiContainerScreen host = ctx.computeOnClient(mc -> (UiContainerScreen) mc.gui.screen());
        check(ctx.computeOnClient(mc -> host.document().focusedElement() != null && textInputEnabled(mc)), "#f 가 다시 포커스와 글 입력을 가져야 한다");
        ctx.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.options.OptionsScreen(host, mc.options)));
        waitUntil(ctx, mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.options.OptionsScreen, "옵션이 열려야 한다");
        ctx.getInput().pressKey(KEY_ESCAPE);
        waitUntil(ctx, mc -> mc.gui.screen() == host, "옵션에서 Esc 로 같은 호스트에 돌아와야 한다");
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> host.document().focusedElement() == null), "돌아온 뒤 문서 포커스가 풀려 있어야 한다");
        check(!ctx.computeOnClient(ContainerPlacementClientGameTest::textInputEnabled), "돌아온 뒤 SDL 글 입력이 꺼져 있어야 한다");
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
    }

    /**
     * 4.2 (c): {@code <number>} 는 글자 칸이라 숫자 키·E 를 받는다(전에는 포커스된 위젯이 키를 모두 삼켜 마침 맞았지만 SDL 글 입력을 켜지 않았다).
     * 포커스된 체크박스는 글자 칸이 아니라 E 가 컨테이너를 닫는다(전에는 삼켰다).
     */
    private void numberAndCheckboxKeys(ClientGameTestContext ctx, TestSingleplayerContext world) {
        keysSetup(ctx, world, KEYS_CHEST);
        openChest(ctx, world);
        clickAt(ctx, center(ctx, "#n"), MOUSE_BUTTON_LEFT);
        check(ctx.computeOnClient(mc -> textInputEnabled(mc) && textInputOwner(mc) == mc.gui.screen()), "숫자 칸도 SDL 글 입력을 켜야 한다(아니면 실제 게임에서 숫자가 오지 않는다)");
        hover(ctx, slotCenter(ctx, HOTBAR0 + 1));
        typeKey(ctx, InputConstants.KEY_1, '1');
        ctx.getInput().pressKey(InputConstants.KEY_RETURN);
        waitUntil(ctx, mc -> number(mc) == 1.0, "숫자 칸 값이 1 이어야 한다: " + ctx.computeOnClient(mc -> doc(mc).query("#n").attr("value")));
        checkHotbarKept(ctx, world, "숫자 칸에 친 1");
        typeKey(ctx, InputConstants.KEY_1, '1');
        typeKey(ctx, InputConstants.KEY_E, 'e');
        typeKey(ctx, InputConstants.KEY_2, '2');
        ctx.getInput().pressKey(InputConstants.KEY_RETURN);
        waitUntil(ctx, mc -> number(mc) == 100.0, "1e2 를 치면 100 이어야 한다: " + ctx.computeOnClient(mc -> doc(mc).query("#n").attr("value")));
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiContainerScreen), "숫자 칸의 e 가 화면을 닫으면 안 된다");

        clickAt(ctx, center(ctx, "#c"), MOUSE_BUTTON_LEFT);
        check("c".equals(ctx.computeOnClient(mc -> doc(mc).focusedElement() == null ? null : doc(mc).focusedElement().id())), "체크박스가 포커스를 받아야 이 시험이 뜻이 있다");
        // 4.7: Space 누름과 뒤따르는 ' ' 글자(SDL 글 입력이 켜진 동안)는 한 번만 바꾼다. 클릭으로 켰으니 Space 로 꺼진다
        check("true".equals(ctx.computeOnClient(mc -> doc(mc).query("#c").attr("checked"))), "체크박스를 누르면 체크돼야 한다");
        typeKey(ctx, InputConstants.KEY_SPACE, ' ');
        check(ctx.computeOnClient(mc -> doc(mc).query("#c").attr("checked")) == null, "Space 와 그 글자는 체크박스를 한 번만 바꿔야 한다: "
                + ctx.computeOnClient(mc -> doc(mc).query("#c").attr("checked")));
        ctx.getInput().pressKey(InputConstants.KEY_E);
        waitUntil(ctx, mc -> mc.gui.screen() == null && mc.player.containerMenu == mc.player.inventoryMenu, "포커스된 체크박스에서 E 는 컨테이너를 닫아야 한다: " + state(ctx));
    }

    /**
     * code-issues {@code 3.1-readonly}(F8a1): readonly 문서 칸은 글자 칸이 아니다. 포커스가 있어도 SDL 글 입력을 켜지 않고 글자 키(E)는 바닐라의 고칠 수 없는
     * {@code EditBox} 처럼 컨테이너 키로 간다. 포커스를 가진 채 readonly 를 떼거나 붙이면 다음 프레임에 글 입력을 맞춘다: 전에는 포커스가 바뀔 때만 정해,
     * 뗀 칸은 키(E)를 받는데 SDL 이 꺼져 실제 게임에서 글자가 오지 않았고, 붙인 칸에는 글 입력(조합창)이 남았다.
     */
    private void readonlyFieldKeys(ClientGameTestContext ctx, TestSingleplayerContext world) {
        keysSetup(ctx, world, KEYS_CHEST);
        openChest(ctx, world);
        withDoc(ctx, d -> {
            d.query("#f").setAttr("readonly", "readonly");
            d.query("#f").setAttr("value", "ab");
        });
        ctx.waitTicks(2);
        clickAt(ctx, center(ctx, "#f"), MOUSE_BUTTON_LEFT);
        check("f".equals(ctx.computeOnClient(mc -> doc(mc).focusedElement() == null ? null : doc(mc).focusedElement().id())), "readonly 칸도 포커스를 받아야 이 시험이 뜻이 있다");
        check(!ctx.computeOnClient(ContainerPlacementClientGameTest::textInputEnabled), "readonly 칸은 SDL 글 입력을 켜지 않아야 한다");

        withDoc(ctx, d -> d.query("#f").setAttr("readonly", null));               // 단축키 처리기·스크립트가 readonly 를 뗀 것과 같다
        waitUntil(ctx, mc -> textInputEnabled(mc) && textInputOwner(mc) == mc.gui.screen(), "포커스를 가진 채 readonly 를 떼면 SDL 글 입력이 켜져야 한다");
        hover(ctx, slotCenter(ctx, HOTBAR0 + 1));
        typeKey(ctx, InputConstants.KEY_E, 'e');
        typeKey(ctx, InputConstants.KEY_1, '1');
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiContainerScreen), "고칠 수 있게 된 칸의 E 가 화면을 닫으면 안 된다: " + state(ctx));
        String typed = ctx.computeOnClient(mc -> doc(mc).query("#f").attr("value"));
        check(typed != null && typed.length() == 4 && typed.contains("e") && typed.contains("1"), "e1 이 칸에 들어가야 한다: '" + typed + "'");
        checkHotbarKept(ctx, world, "고칠 수 있게 된 칸에 친 키");

        withDoc(ctx, d -> d.query("#f").setAttr("readonly", "true"));
        waitUntil(ctx, mc -> !textInputEnabled(mc), "포커스를 가진 채 readonly 를 붙이면 SDL 글 입력이 꺼져야 한다");
        check("f".equals(ctx.computeOnClient(mc -> doc(mc).focusedElement() == null ? null : doc(mc).focusedElement().id())), "포커스는 그대로여야 한다");

        // HTML 처럼 고칠 수 없는 칸도 선택·복사는 된다: Ctrl+A·Ctrl+C 는 포커스된 문서 위젯 갈래(docKey)가 받는다. 컨테이너 키·super 로 새면 클립보드가 그대로다.
        // Fabric 의 TestInput 은 수식 키를 KeyEvent 에 싣지 않아 EditorClientGameTest 처럼 호스트의 keyPressed 를 바로 부른다
        ctx.runOnClient(mc -> mc.keyboardHandler.setClipboard("-"));
        ctrlKey(ctx, InputConstants.KEY_A);
        ctrlKey(ctx, InputConstants.KEY_C);
        check(typed.equals(ctx.computeOnClient(mc -> mc.keyboardHandler.getClipboard())), "readonly 칸의 Ctrl+A·Ctrl+C 는 값을 복사해야 한다: '"
                + ctx.computeOnClient(mc -> mc.keyboardHandler.getClipboard()) + "'");
        ctx.getInput().pressKey(InputConstants.KEY_BACKSPACE);
        ctx.waitTicks(2);
        check(typed.equals(ctx.computeOnClient(mc -> doc(mc).query("#f").attr("value"))), "readonly 칸은 Backspace 로 지워지지 않아야 한다");
        // Q 는 바닐라의 고칠 수 없는 EditBox 처럼 컨테이너 키로 가 가리킨 돌을 하나 버린다. 뒤따르는 글자 q 는 칸에 들어가지 않는다
        hover(ctx, slotCenter(ctx, HOTBAR0 + 1));
        typeKey(ctx, InputConstants.KEY_Q, 'q');
        waitUntil(ctx, mc -> mc.player.containerMenu.getSlot(HOTBAR0 + 1).getItem().getCount() == 2, "readonly 칸에서 Q 는 가리킨 돌을 버려야 한다: " + state(ctx));
        ctx.waitTicks(3);
        check(droppedNear(world) == 1, "Q 가 돌 하나를 버려야 한다(ItemEntity " + droppedNear(world) + "개)");
        world.getServer().runCommand("kill @e[type=item]");                       // 버린 돌을 다음 시험이 주워 돌이 4개가 되지 않게
        check(typed.equals(ctx.computeOnClient(mc -> doc(mc).query("#f").attr("value"))), "readonly 칸에 q 가 들어가면 안 된다: '"
                + ctx.computeOnClient(mc -> doc(mc).query("#f").attr("value")) + "'");

        typeKey(ctx, InputConstants.KEY_E, 'e');
        waitUntil(ctx, mc -> mc.gui.screen() == null && mc.player.containerMenu == mc.player.inventoryMenu, "readonly 칸에서 E 는 컨테이너를 닫아야 한다: " + state(ctx));
    }

    /** Ctrl 을 누른 키를 호스트 화면에 바로 보낸다(실제 입력과 같은 {@code UiContainerScreen.keyPressed} 경로). */
    private static void ctrlKey(ClientGameTestContext ctx, int key) {
        ctx.runOnClient(mc -> mc.gui.screen().keyPressed(new net.minecraft.client.input.KeyEvent(key, 0, InputConstants.MOD_CONTROL)));
        ctx.waitTicks(2);
    }

    /** 4.2 (d): 포커스 없이 연 팝오버(오른쪽 클릭 메뉴)를 첫 Esc 가 닫고, 두 번째 Esc 가 화면을 닫는다. 전에는 첫 Esc 가 컨테이너를 닫았다. */
    private void popoverEscape(ClientGameTestContext ctx, TestSingleplayerContext world) {
        keysSetup(ctx, world, KEYS_CHEST);
        openChest(ctx, world);
        clickAt(ctx, center(ctx, "#area"), MOUSE_BUTTON_RIGHT);
        waitUntil(ctx, mc -> "true".equals(doc(mc).query("#pop").attr("open")), "오른쪽 클릭으로 팝오버가 열려야 한다");
        check(ctx.computeOnClient(mc -> doc(mc).focusedElement() == null), "팝오버를 연 클릭은 포커스를 주지 않는다");
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiContainerScreen), "첫 Esc 는 팝오버만 닫아야 한다");
        check("false".equals(ctx.computeOnClient(mc -> doc(mc).query("#pop").attr("open"))), "첫 Esc 가 팝오버를 닫아야 한다");
        ctx.getInput().pressKey(KEY_ESCAPE);
        waitUntil(ctx, mc -> mc.gui.screen() == null && mc.player.containerMenu == mc.player.inventoryMenu, "두 번째 Esc 는 컨테이너를 닫아야 한다: " + state(ctx));
    }

    /**
     * 4.2 (d)·(e): 포커스가 없어도 문서가 컨테이너 키가 아닌 키를 받는다(keydown, {@code <shortcut>}). 컨테이너 키(1)는 바닐라만 받는다:
     * Fabric 의 {@code AbstractContainerScreen.keyPressed} 는 바꾼 뒤에도 false 를 돌려줘 "바닐라 다음 문서" 면 리스너가 한 번 더 돈다.
     */
    private void containerKeysSkipTheDocument(ClientGameTestContext ctx, TestSingleplayerContext world) {
        keysSetup(ctx, world, """
                <screen vanilla-slots="true" use="none">
                  <row style="position: fixed; left: 2px; top: 2px; gap: 4px"><label id="kd" text="-"/><label id="kk" text="-"/></row>
                  <script><![CDATA[
                    let one = 0, k = 0;
                    const kd = document.getElementById('kd'), kk = document.getElementById('kk');
                    kd.setAttribute('text', '0');
                    kk.setAttribute('text', '0');
                    document.addEventListener('keydown', e => {
                      if (e.key === '1') kd.setAttribute('text', String(++one));
                      if (e.key === 'k') kk.setAttribute('text', String(++k));
                    });
                  ]]></script>
                </screen>
                """);
        openChest(ctx, world);
        waitUntil(ctx, mc -> "0".equals(doc(mc).query("#kd").attr("text")), "스크립트가 돌아야 한다");
        hover(ctx, slotCenter(ctx, HOTBAR0 + 1));
        ctx.getInput().pressKey(InputConstants.KEY_1);
        waitUntil(ctx, mc -> mc.player.containerMenu.getSlot(HOTBAR0).getItem().is(Items.STONE) && mc.player.containerMenu.getSlot(HOTBAR0 + 1).getItem().is(Items.DIRT),
                "돌 위에서 1 은 핫바 첫 칸과 바꿔야 한다: " + state(ctx));
        ctx.getInput().pressKey(InputConstants.KEY_K);
        waitUntil(ctx, mc -> "1".equals(doc(mc).query("#kk").attr("text")), "포커스 없는 문서도 k 의 keydown 을 받아야 한다: " + ctx.computeOnClient(mc -> doc(mc).query("#kk").attr("text")));
        check("0".equals(ctx.computeOnClient(mc -> doc(mc).query("#kd").attr("text"))), "컨테이너 키 1 은 문서에 가지 않아야 한다: keydown " + ctx.computeOnClient(mc -> doc(mc).query("#kd").attr("text")));
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
    }

    /**
     * 4.4: IME 조합(preedit)이 문서 입력 칸과 연결 입력 칸에 간다. 전에는 호스트에 {@code preeditUpdated} 가 없어 바닐라가 포커스 자식(없음)에만 보냈다.
     * 실제 SDL IME 대신 바닐라가 SDL 조합 이벤트에 부르는 {@code KeyboardHandler.submitPreeditEvent} 를 직접 부른다.
     */
    private void imePreedit(ClientGameTestContext ctx, TestSingleplayerContext world) {
        // #edit 에 크기를 주고 바닐라가 그리게 한다: 연결 칸과 그 조합창이 스크린샷에 보인다
        keysSetup(ctx, world, KEYS_CHEST.replace("<stack id=\"edit\" vanilla=\"kind:edit\"/>",
                "<stack id=\"edit\" vanilla=\"kind:edit\" vanilla-render=\"true\" style=\"position: fixed; left: 90px; top: 2px; width: 100px; height: 12px\"/>"));
        // 연결 칸은 모루처럼 포커스를 잃지 않는다: 문서 칸에 포커스가 있는 동안에도 살아 있어 순서(문서 칸 먼저)를 본다
        GtEditScreen.keepFocus = true;
        try {
            openChest(ctx, world);
            ctx.runOnClient(mc -> mc.gui.setScreen(new GtEditScreen((ChestMenu) mc.player.containerMenu, mc.player.getInventory(), Component.literal("GT Edit"))));
            waitUntil(ctx, mc -> mc.gui.screen() instanceof UiContainerScreen c && c.shadow().original instanceof GtEditScreen && c.document().query("#edit").width() > 0,
                    "연결 입력 칸이 있는 화면이 대체되고 #edit 이 칸 자리에 놓여야 한다");
            ctx.waitTicks(2);
            var hangul = new net.minecraft.client.input.PreeditEvent("ㅎ", 1, java.util.List.of("ㅎ"), 0);

            // 문서 입력 칸: 호스트가 받아 캐럿 자리에 그린다
            clickAt(ctx, center(ctx, "#f"), MOUSE_BUTTON_LEFT);
            check("f".equals(ctx.computeOnClient(mc -> doc(mc).focusedElement() == null ? null : doc(mc).focusedElement().id())), "#f 를 누르면 포커스를 받아야 한다");
            check(ctx.computeOnClient(mc -> editBox(mc).isFocused()), "연결 칸이 #f 를 눌러도 포커스를 가져야 이 시험이 뜻이 있다");
            ctx.runOnClient(mc -> net.minecraft.client.KeyboardHandler.submitPreeditEvent(mc.gui.screen(), hangul));
            ctx.waitTicks(2);
            check(ctx.computeOnClient(mc -> hostPreedit(mc) == hangul), "문서 입력 칸의 조합이 호스트에 남아야 한다: " + ctx.computeOnClient(ContainerPlacementClientGameTest::hostPreedit));
            check(ctx.computeOnClient(mc -> editBox(mc).getValue().isEmpty() && editBoxPreedit(mc) == null), "문서 칸이 받는 조합은 연결 칸에 가지 않아야 한다");
            ctx.takeScreenshot("container-preedit-doc");
            ctx.runOnClient(mc -> net.minecraft.client.KeyboardHandler.submitPreeditEvent(mc.gui.screen(), null));   // 조합이 끝났다
            check(ctx.computeOnClient(mc -> hostPreedit(mc) == null), "조합이 끝나면 조합창을 지워야 한다");
            ctx.runOnClient(mc -> net.minecraft.client.KeyboardHandler.submitPreeditEvent(mc.gui.screen(), hangul));
            ctx.waitTicks(2);
            check(ctx.computeOnClient(mc -> hostPreedit(mc) == hangul), "다시 조합하면 호스트에 남아야 이 시험이 뜻이 있다");
            // 그리기 전에 본다: 그림(paintPreedit)도 캐럿이 없으면 지우므로, 프레임이 돌면 bind() 의 글 입력 끄기가 지운 것인지 알 수 없다
            check(ctx.computeOnClient(mc -> {
                doc(mc).blur();
                return doc(mc).focusedElement() == null && hostPreedit(mc) == null;
            }), "글 입력을 끄면 바로 조합창을 지워야 한다");

            // <number>: 키와 글자처럼 그 칸의 것이다. 호스트가 값 글자 끝에 그리고 연결 칸에는 보내지 않는다(code-issues 8.14-16, 전에는 캐럿이 없어 조합창이 없었다)
            clickAt(ctx, center(ctx, "#n"), MOUSE_BUTTON_LEFT);
            check("n".equals(ctx.computeOnClient(mc -> doc(mc).focusedElement() == null ? null : doc(mc).focusedElement().id())) && ctx.computeOnClient(mc -> editBox(mc).isFocused()),
                    "#n 이 포커스를 받고 연결 칸도 포커스를 가져야 이 시험이 뜻이 있다");
            check(ctx.computeOnClient(mc -> mc.gui.screen().preeditUpdated(hangul)), "#n 의 조합은 호스트가 받아야 한다");
            ctx.waitTicks(2);
            check(ctx.computeOnClient(mc -> editBoxPreedit(mc) == null && hostPreedit(mc) == hangul), "#n 의 조합은 호스트가 그리고 연결 칸에 그려지면 안 된다");
            check(ctx.computeOnClient(mc -> {
                int[] c = doc(mc).caretScreen();
                var n = doc(mc).query("#n");
                return c != null && c[0] > n.x() && c[0] < n.x() + n.width() && c[1] == n.y();
            }), "#n 의 조합창은 칸 안 값 글자 끝에 있어야 한다");
            ctx.takeScreenshot("container-preedit-number");
            ctx.runOnClient(mc -> doc(mc).blur());

            // 연결 입력 칸: 그 EditBox 가 받아 스스로 그린다
            clickAt(ctx, center(ctx, "#edit"), MOUSE_BUTTON_LEFT);
            ctx.runOnClient(mc -> net.minecraft.client.KeyboardHandler.submitPreeditEvent(mc.gui.screen(), hangul));
            ctx.waitTicks(2);
            check(ctx.computeOnClient(mc -> editBoxPreedit(mc) != null), "연결 입력 칸이 조합을 받아야 한다");
            check(ctx.computeOnClient(mc -> hostPreedit(mc) == null), "연결 칸의 조합은 호스트가 그리지 않는다");
            ctx.takeScreenshot("container-preedit-linked");
            ctx.getInput().pressKey(KEY_ESCAPE);
            ctx.waitFor(mc -> mc.gui.screen() == null);
        } finally {
            GtEditScreen.keepFocus = false;
        }
    }

    private static Object hostPreedit(Minecraft mc) {
        try {
            var f = UiContainerScreen.class.getDeclaredField("preedit");
            f.setAccessible(true);
            return f.get(mc.gui.screen());
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static Object editBoxPreedit(Minecraft mc) { return preeditOverlay(editBox(mc)); }

    /** 바닐라 입력 칸이 스스로 그리는 조합창(없으면 null). */
    private static Object preeditOverlay(net.minecraft.client.gui.components.EditBox box) {
        try {
            var f = net.minecraft.client.gui.components.EditBox.class.getDeclaredField("preeditOverlay");
            f.setAccessible(true);
            return f.get(box);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /**
     * 4.2 (b): 레시피 책을 연 1대1 인벤토리에서 문서 입력 칸이 레시피 책 단축키보다 먼저 받는다. 전에는 T 가 레시피 검색에 포커스를 주고
     * 뒤 글자를 가져갔다. 4.3: 레시피 검색을 누르면 문서 포커스가 풀린다.
     */
    private void recipeBookAfterDocumentField(ClientGameTestContext ctx, TestSingleplayerContext world) {
        keysSetup(ctx, world, KEYS_CHEST);
        ctx.runOnClient(mc -> mc.player.getRecipeBook().setOpen(net.minecraft.world.inventory.RecipeBookType.CRAFTING, true));
        try {
            ctx.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
            waitUntil(ctx, mc -> mc.gui.screen() instanceof UiContainerScreen c && "minecraft:inventory".equals(c.replacedScreenId()), "인벤토리가 keys_inv 문서로 대체돼야 한다");
            waitUntil(ctx, mc -> searchBox(mc) != null, "레시피 책이 열려 있어야 이 시험이 뜻이 있다");
            ctx.waitTicks(2);
            clickAt(ctx, center(ctx, "#f"), MOUSE_BUTTON_LEFT);
            typeKey(ctx, InputConstants.KEY_T, 't');
            typeKey(ctx, InputConstants.KEY_SPACE, ' ');
            typeKey(ctx, InputConstants.KEY_A, 'a');
            ctx.waitTicks(2);
            check("t a".equals(ctx.computeOnClient(mc -> doc(mc).query("#f").attr("value"))), "#f 에 't a' 가 들어가야 한다: '" + ctx.computeOnClient(mc -> doc(mc).query("#f").attr("value")) + "'");
            check(ctx.computeOnClient(mc -> searchBox(mc).getValue().isEmpty() && !searchBox(mc).isFocused()),
                    "레시피 검색은 빈 채 포커스가 없어야 한다: '" + ctx.computeOnClient(mc -> searchBox(mc).getValue()) + "'");
            int[] search = ctx.computeOnClient(mc -> new int[] {searchBox(mc).getX() + searchBox(mc).getWidth() / 2, searchBox(mc).getY() + searchBox(mc).getHeight() / 2});
            clickAt(ctx, search, MOUSE_BUTTON_LEFT);
            check(ctx.computeOnClient(mc -> searchBox(mc).isFocused() && doc(mc).focusedElement() == null), "레시피 검색을 누르면 그것이 포커스를 받고 문서 포커스는 풀려야 한다");
            // 4.4: 레시피 검색이 잡은 동안 IME 조합은 그 칸이 받아 스스로 그린다. 호스트는 그리지 않는다. 스크립트의 el.focus()(렌더 스레드의
            // UiDocument.focus)로 문서 칸이 포커스를 받아도 검색이 잡은 동안은 키(keyPressed)처럼 검색이 먼저다
            var hangul = new net.minecraft.client.input.PreeditEvent("ㅎ", 1, java.util.List.of("ㅎ"), 0);
            ctx.runOnClient(mc -> net.minecraft.client.KeyboardHandler.submitPreeditEvent(mc.gui.screen(), hangul));
            ctx.waitTicks(2);
            check(ctx.computeOnClient(mc -> preeditOverlay(searchBox(mc)) != null && hostPreedit(mc) == null), "레시피 검색이 조합을 받아야 한다");
            ctx.runOnClient(mc -> net.minecraft.client.KeyboardHandler.submitPreeditEvent(mc.gui.screen(), null));
            check(ctx.computeOnClient(mc -> preeditOverlay(searchBox(mc)) == null), "조합이 끝나면 레시피 검색의 조합창이 없어야 한다");
            ctx.runOnClient(mc -> doc(mc).focus(doc(mc).query("#f")));
            check(ctx.computeOnClient(mc -> doc(mc).textEntryFocused() && searchBox(mc).isFocused()), "#f 와 레시피 검색이 함께 포커스를 가져야 이 시험이 뜻이 있다");
            ctx.runOnClient(mc -> net.minecraft.client.KeyboardHandler.submitPreeditEvent(mc.gui.screen(), hangul));
            ctx.waitTicks(2);
            check(ctx.computeOnClient(mc -> preeditOverlay(searchBox(mc)) != null && hostPreedit(mc) == null), "레시피 검색이 잡은 동안 조합은 문서 칸보다 검색이 먼저 받아야 한다");
            ctx.runOnClient(mc -> net.minecraft.client.KeyboardHandler.submitPreeditEvent(mc.gui.screen(), null));
            ctx.runOnClient(mc -> doc(mc).blur());
            ctx.getInput().pressKey(KEY_ESCAPE);
            ctx.waitFor(mc -> mc.gui.screen() == null);
        } finally {
            ctx.runOnClient(mc -> mc.player.getRecipeBook().setOpen(net.minecraft.world.inventory.RecipeBookType.CRAFTING, false));
            keysTeardown(ctx);
        }
    }

    // ---- 덮개·툴팁·쌍둥이 위젯(screen-replace-plan 5.5·5.10·5.11, 9.5) ----

    /** 옮긴 배치 상자: select 의 목록이 상자 첫 줄을 덮는다. 오른쪽 클릭 메뉴(popover)는 슬롯 밖 왼쪽 위. */
    private static final String SELECT_CHEST = """
            <screen>
              <column id="area" container-area="true" anchor="center">
                <select id="sel" options="a,b,c" value="c" style="width: 60px"/>
                <item-grid from="0" count="27" columns="9"/>
                <item-grid from="27" count="36" columns="9"/>
              </column>
              <panel id="ctx" context-menu="#pop" style="position: fixed; left: 2px; top: 2px; width: 30px; height: 10px; background: #444"/>
              <popover id="pop" style="width: 40px; height: 20px"><label text="menu"/></popover>
            </screen>
            """;

    /** 상자 0번 칸에 다이아몬드(서버 쪽 메뉴에 넣고 클라이언트가 볼 때까지 기다린다). */
    private static void diamondInChest0(ClientGameTestContext ctx, TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> {
            var p = server.getPlayerList().getPlayers().get(0);
            p.containerMenu.getSlot(0).set(new ItemStack(Items.DIAMOND));
            p.containerMenu.broadcastChanges();
        });
        waitUntil(ctx, mc -> mc.player.containerMenu.getSlot(0).getItem().is(Items.DIAMOND), "상자 0번에 다이아몬드가 보여야 한다");
    }

    /** 호스트가 이 프레임에 호버로 본 슬롯(바닐라의 호버 강조·툴팁·클릭 대상). */
    private static net.minecraft.world.inventory.Slot hoveredSlot(Minecraft mc) {
        try {
            var f = net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class.getDeclaredField("hoveredSlot");
            f.setAccessible(true);
            return (net.minecraft.world.inventory.Slot) f.get(mc.gui.screen());
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /**
     * 5.5: 열린 드롭다운은 슬롯 위에서도 먼저 받는다. 전에는 슬롯 검사가 먼저라 0번 위의 항목을 누르면 다이아몬드를 집고 목록은 열린 채였다.
     * 목록이 아이템 위에 그려진다(스크린샷). 열린 popover 는 슬롯 누름에 닫히고, 그 누름은 슬롯으로 간다.
     */
    private void selectOverSlots(ClientGameTestContext ctx, TestSingleplayerContext world) {
        serverClosed(ctx, world);
        world.getServer().runCommand("clear @a");
        reopenWith(ctx, world, SELECT_CHEST);
        diamondInChest0(ctx, world);
        int[] slot0 = slotCenter(ctx, 0);
        clickAt(ctx, center(ctx, "#sel"), MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> doc(mc).capturesPointer(), "select 를 누르면 목록이 열려야 한다");
        boolean covers = ctx.computeOnClient(mc -> {
            var s = doc(mc).query("#sel");
            int top = s.y() + s.height(), bottom = top + 3 * 13 + 2;
            return slot0[0] >= s.x() && slot0[0] < s.x() + s.width() && slot0[1] >= top && slot0[1] < bottom;
        });
        check(covers, "select 목록이 0번 칸을 덮어야 이 시험이 뜻이 있다: slot0=" + slot0[0] + "," + slot0[1]);
        hover(ctx, slot0);
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> hoveredSlot(mc) == null), "열린 목록 아래의 슬롯은 호버(강조)가 아니어야 한다: " + ctx.computeOnClient(mc -> String.valueOf(hoveredSlot(mc))));
        ctx.takeScreenshot("container-select-over-items");
        clickAt(ctx, slot0, MOUSE_BUTTON_LEFT);
        ctx.waitTicks(3);
        check("a".equals(ctx.computeOnClient(mc -> doc(mc).query("#sel").attr("value"))), "0번 위의 항목(a)이 골라져야 한다: " + ctx.computeOnClient(mc -> doc(mc).query("#sel").attr("value")));
        check(ctx.computeOnClient(mc -> !doc(mc).capturesPointer()), "항목을 고르면 목록이 닫혀야 한다");
        check(ctx.computeOnClient(mc -> mc.player.containerMenu.getCarried().isEmpty() && mc.player.containerMenu.getSlot(0).getItem().is(Items.DIAMOND)),
                "목록을 누른 클릭이 슬롯으로 가면 안 된다: " + state(ctx));

        // 목록이 닫히면 슬롯은 다시 바닐라: 오른쪽 클릭 메뉴를 열어 둔 채 0번을 누르면 메뉴가 닫히고 다이아몬드를 집는다
        clickAt(ctx, center(ctx, "#ctx"), MOUSE_BUTTON_RIGHT);
        waitUntil(ctx, mc -> "true".equals(doc(mc).query("#pop").attr("open")), "오른쪽 클릭으로 팝오버가 열려야 한다");
        clickAt(ctx, slot0, MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> mc.player.containerMenu.getCarried().is(Items.DIAMOND), "팝오버 밖의 슬롯 누름은 슬롯으로 가야 한다: " + state(ctx));
        check("false".equals(ctx.computeOnClient(mc -> doc(mc).query("#pop").attr("open"))), "슬롯 누름이 팝오버를 닫아야 한다");
        // 같은 칸을 250ms 안에 다시 누르면 바닐라는 더블 클릭(PICKUP_ALL)으로 보고 내려놓지 않는다. 두 누름 사이가 약 5틱이라 경계에 걸려
        // 가끔 실패했다(code-issues 8.14-15)
        ctx.waitTicks(10);
        clickAt(ctx, slot0, MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> mc.player.containerMenu.getCarried().isEmpty() && mc.player.containerMenu.getSlot(0).getItem().is(Items.DIAMOND), "다이아몬드를 되돌려 놓아야 한다: " + state(ctx));
        closeSynced(ctx, world);
    }

    /**
     * 5.5·4.2 의 7단계: 모달 대화상자가 열려 있으면 그 밖의 슬롯은 호버·클릭되지 않고, 컨테이너 키(1, E)도 돌지 않는다. Esc 는 화면을 닫는다.
     * 전에는 슬롯 클릭이 모달을 뚫고 다이아몬드를 집었다.
     */
    private void modalDialogBlocksSlots(ClientGameTestContext ctx, TestSingleplayerContext world) {
        world.getServer().runCommand("clear @a");
        reopenWith(ctx, world, """
                <screen>
                  <column id="area" container-area="true" anchor="center">
                    <item-grid from="0" count="27" columns="9"/>
                    <item-grid from="27" count="36" columns="9"/>
                  </column>
                  <dialog id="dlg" style="width: 60px; height: 30px"><label text="modal"/></dialog>
                </screen>
                """);
        diamondInChest0(ctx, world);
        int[] slot0 = slotCenter(ctx, 0);
        check(ctx.computeOnClient(mc -> {
            var d = doc(mc).query("#dlg");
            return doc(mc).capturesPointer() && !(slot0[0] >= d.x() && slot0[0] < d.x() + d.width() && slot0[1] >= d.y() && slot0[1] < d.y() + d.height());
        }), "모달이 열려 있고 0번 칸이 대화상자 밖이어야 이 시험이 뜻이 있다");
        hover(ctx, slot0);
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> hoveredSlot(mc) == null), "모달 밖의 슬롯은 호버(강조)가 아니어야 한다");
        ctx.takeScreenshot("container-modal-over-slots");
        clickAt(ctx, slot0, MOUSE_BUTTON_LEFT);
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> mc.player.containerMenu.getCarried().isEmpty() && mc.player.containerMenu.getSlot(0).getItem().is(Items.DIAMOND)),
                "모달이 슬롯 클릭을 막아야 한다: " + state(ctx));
        ctx.getInput().pressKey(InputConstants.KEY_1);                           // 0번 위에서 1: 바닐라면 핫바 첫 칸과 바꾼다
        ctx.getInput().pressKey(InputConstants.KEY_E);
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiContainerScreen && mc.player.containerMenu.getSlot(0).getItem().is(Items.DIAMOND)),
                "모달 아래에서 1·E 가 돌면 안 된다: " + state(ctx));
        ctx.getInput().pressKey(KEY_ESCAPE);
        waitUntil(ctx, mc -> mc.gui.screen() == null && mc.player.containerMenu == mc.player.inventoryMenu, "모달이 열려 있어도 Esc 는 화면을 닫아야 한다: " + state(ctx));
        serverClosed(ctx, world);
    }

    /** 플레이어의 번들을 메뉴 칸 {@code index} 로 옮기고 클라이언트가 볼 때까지 기다린다. */
    private static void bundleInto(ClientGameTestContext ctx, TestSingleplayerContext world, int index) {
        world.getServer().runOnServer(server -> {
            var p = server.getPlayerList().getPlayers().get(0);
            var inv = p.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                if (inv.getItem(i).is(Items.BUNDLE)) {
                    ItemStack b = inv.removeItemNoUpdate(i);
                    p.containerMenu.getSlot(index).set(b);
                    break;
                }
            }
            p.containerMenu.broadcastChanges();
        });
        waitUntil(ctx, mc -> mc.player.containerMenu.getSlot(index).getItem().is(Items.BUNDLE), "번들이 " + index + "번 칸에 보여야 한다: " + state(ctx));
    }

    /**
     * 요소 상자와 겹치는 놓인 메뉴 칸(0-62)과 겹친 곳의 가운데 {칸, x, y}, 없으면 null. 가운데가 덮인 칸은 놓이지 않으므로(5.4, 화면 밖) 가장자리가 걸친 칸이다:
     * 그 점은 바닐라에게는 칸 위고 문서에게는 popover 안이다.
     */
    private static int[] slotEdgeUnder(Minecraft mc, String selector) {
        var p = doc(mc).query(selector);
        var screen = (UiContainerScreen) mc.gui.screen();
        int[] o = UiContainerScreen.origin(screen);
        for (int i = 0; i < 63; i++) {
            var s = screen.getMenu().getSlot(i);
            if (s.x < -1000) continue;                                                // 놓이지 않은 칸(OFFSCREEN)
            int x0 = Math.max(o[0] + s.x, p.x() + 1), y0 = Math.max(o[1] + s.y, p.y() + 1);
            int x1 = Math.min(o[0] + s.x + 16, p.x() + p.width() - 1), y1 = Math.min(o[1] + s.y + 16, p.y() + p.height() - 1);
            if (x1 - x0 >= 3 && y1 - y0 >= 3) return new int[] {i, (x0 + x1) / 2, (y0 + y1) / 2};
        }
        return null;
    }

    private static int bundleSelection(Minecraft mc, int index) {
        return net.minecraft.world.item.BundleItem.getSelectedItemIndex(mc.player.containerMenu.getSlot(index).getItem());
    }

    /**
     * 5.5: 열린 popover 상자 안의 점은 그 상자에 걸친 슬롯이어도 호버·클릭·휠을 받지 않고(호스트 스냅숏의 popover 사각형. 가운데가 덮인 칸은
     * 5.4 가 아예 놓지 않는다), 열린 드롭다운은 어디서든 휠을 막는다.
     * 그 아래 번들이 돌지 않는다. 덮개가 닫히면 같은 칸이 다시 바닐라다(시험이 뜻이 있는지 본다).
     */
    private void overlaysOverSlotsTakeHoverAndWheel(ClientGameTestContext ctx, TestSingleplayerContext world) {
        world.getServer().runCommand("kill @e[type=item]");
        world.getServer().runCommand("clear @a");
        world.getServer().runCommand("give @a minecraft:bundle[minecraft:bundle_contents=[{id:\"minecraft:dirt\",count:1},{id:\"minecraft:stone\",count:1}]]");
        ctx.waitFor(mc -> mc.player.getInventory().countItem(Items.BUNDLE) == 1);
        reopenWith(ctx, world, """
                <screen>
                  <column id="area" container-area="true" anchor="center">
                    <select id="sel" options="a,b,c" value="c" style="width: 60px"/>
                    <item-grid from="0" count="27" columns="9"/>
                    <item-grid from="27" count="36" columns="9"/>
                  </column>
                  <popover id="mid" style="width: 30px; height: 30px"><label text="mid"/></popover>
                </screen>
                """);
        withDoc(ctx, d -> d.query("#mid").setAttr("open", "true"));        // 붙을 곳이 없어 화면 가운데(격자 위)에 뜬다
        waitUntil(ctx, mc -> slotEdgeUnder(mc, "#mid") != null, "열린 popover 가 칸 하나에 걸쳐야 이 시험이 뜻이 있다");   // 자리는 배치 뒤에 정해진다
        int[] edge = ctx.computeOnClient(mc -> slotEdgeUnder(mc, "#mid"));
        int idx = edge[0];
        int[] at = {edge[1], edge[2]};
        bundleInto(ctx, world, idx);
        hover(ctx, at);
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> hoveredSlot(mc) == null), "열린 popover 아래의 칸은 호버(강조)가 아니어야 한다: " + ctx.computeOnClient(mc -> String.valueOf(hoveredSlot(mc))));
        int sel0 = ctx.computeOnClient(mc -> bundleSelection(mc, idx));
        ctx.getInput().scroll(-1);
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> bundleSelection(mc, idx)) == sel0, "popover 위 휠이 그 아래 번들을 돌리면 안 된다");
        clickAt(ctx, at, MOUSE_BUTTON_LEFT);
        check(ctx.computeOnClient(mc -> mc.player.containerMenu.getCarried().isEmpty() && mc.player.containerMenu.getSlot(idx).getItem().is(Items.BUNDLE)),
                "popover 안의 누름은 그 아래 칸으로 가면 안 된다: " + state(ctx));
        check("true".equals(ctx.computeOnClient(mc -> doc(mc).query("#mid").attr("open"))), "popover 안의 누름은 popover 를 닫지 않는다");

        // 대조: popover 를 닫으면 같은 칸이 호버되고 휠이 번들을 돌린다
        withDoc(ctx, d -> d.query("#mid").setAttr("open", "false"));
        hover(ctx, at);
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> hoveredSlot(mc) == mc.player.containerMenu.getSlot(idx)), "덮개가 없으면 칸이 호버돼야 한다");
        ctx.getInput().scroll(-1);
        ctx.waitTicks(2);
        int sel1 = ctx.computeOnClient(mc -> bundleSelection(mc, idx));
        check(sel1 != sel0, "덮개가 없으면 휠이 번들을 돌려야 이 시험이 뜻이 있다: " + sel0 + " -> " + sel1);

        // 열린 드롭다운은 그 목록 밖의 칸도 막는다: 휠이 번들을 돌리지 않는다
        clickAt(ctx, center(ctx, "#sel"), MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> doc(mc).capturesPointer(), "select 를 누르면 목록이 열려야 한다");
        hover(ctx, at);
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> hoveredSlot(mc) == null), "열린 드롭다운 아래의 칸은 호버가 아니어야 한다");
        int sel2 = ctx.computeOnClient(mc -> bundleSelection(mc, idx));     // 번들에서 마우스가 떠나면 바닐라가 고른 것을 푼다(onStopHovering)
        ctx.getInput().scroll(-1);
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> bundleSelection(mc, idx)) == sel2, "열린 드롭다운 아래에서 휠이 번들을 돌리면 안 된다: " + sel2 + " -> "
                + ctx.computeOnClient(mc -> bundleSelection(mc, idx)));
        ctx.getInput().pressKey(KEY_ESCAPE);                                   // 목록만 닫는다
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> !doc(mc).capturesPointer()), "Esc 가 목록을 닫아야 한다");
        ctx.runOnClient(mc -> doc(mc).blur());                                 // select 의 포커스가 남으면 다음 Esc 는 포커스만 푼다
        closeSynced(ctx, world);
    }

    /** 대체된 상자 화면(호스트)에 모드가 붙이는 입력 칸(Fabric {@code AFTER_INIT}). 켠 동안만 붙인다. */
    private static volatile boolean modEditOn;
    private static boolean modEditRegistered;
    private static volatile net.minecraft.client.gui.components.EditBox modEdit;

    /**
     * 4.2 의 7단계: 모달이 열리면 그 아래로 키·글자·조합이 가지 않는다. 호스트에 붙은 모드 입력 칸을 눌러 포커스를 준 뒤 스크립트처럼 대화상자를 보이면
     * 글자가 그 칸에 들어가지 않는다(전에는 charTyped 에 그 검사가 없어 Backspace·화살표는 막히고 글자만 들어갔다). 1대1 인벤토리에서는 T 가
     * 레시피 검색에 포커스를 주지 않는다(1·Q 는 모달 아래 호버가 없어 원래 돌지 않으므로 E 와 이것이 7단계를 본다).
     */
    private void modalSwallowsKeysAndText(ClientGameTestContext ctx, TestSingleplayerContext world) {
        if (!modEditRegistered) {
            modEditRegistered = true;
            net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
                if (!modEditOn || !(screen instanceof UiContainerScreen)) return;
                var box = new net.minecraft.client.gui.components.EditBox(client.font, 2, 60, 80, 12, Component.literal("GT mod edit"));
                modEdit = box;
                net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(screen).add(box);
            });
        }
        modEditOn = true;
        try {
            world.getServer().runCommand("clear @a");
            reopenWith(ctx, world, gridChest("  <dialog id=\"dlg\" style=\"visible: false; width: 60px; height: 30px\"><label text=\"modal\"/></dialog>"));
            check(ctx.computeOnClient(mc -> modEdit != null && mc.gui.screen().children().contains(modEdit) && !doc(mc).capturesPointer()),
                    "호스트에 모드 입력 칸이 붙고 대화상자는 숨어 있어야 한다");
            clickAt(ctx, new int[] {2 + 40, 60 + 6}, MOUSE_BUTTON_LEFT);
            typeKey(ctx, InputConstants.KEY_A, 'a');
            check("a".equals(ctx.computeOnClient(mc -> modEdit.getValue())), "모드 입력 칸이 글자를 받아야 이 시험이 뜻이 있다: '" + ctx.computeOnClient(mc -> modEdit.getValue()) + "'");
            withDoc(ctx, d -> d.query("#dlg").setVisible(true));
            ctx.waitTicks(2);
            check(ctx.computeOnClient(mc -> doc(mc).capturesPointer()), "대화상자를 보이면 모달이어야 한다");
            typeKey(ctx, InputConstants.KEY_B, 'b');
            ctx.getInput().pressKey(InputConstants.KEY_BACKSPACE);
            ctx.waitTick();
            check("a".equals(ctx.computeOnClient(mc -> modEdit.getValue())), "모달 아래의 모드 입력 칸에 키·글자가 가면 안 된다: '" + ctx.computeOnClient(mc -> modEdit.getValue()) + "'");
            var hangul = new net.minecraft.client.input.PreeditEvent("ㅎ", 1, java.util.List.of("ㅎ"), 0);
            ctx.runOnClient(mc -> net.minecraft.client.KeyboardHandler.submitPreeditEvent(mc.gui.screen(), hangul));
            ctx.waitTicks(2);
            check(ctx.computeOnClient(mc -> preeditOverlay(modEdit) == null), "모달 아래의 모드 입력 칸에 조합이 가면 안 된다");
            ctx.runOnClient(mc -> net.minecraft.client.KeyboardHandler.submitPreeditEvent(mc.gui.screen(), null));
            ctx.getInput().pressKey(KEY_ESCAPE);
            waitUntil(ctx, mc -> mc.gui.screen() == null, "Esc 는 화면을 닫아야 한다");
            serverClosed(ctx, world);
        } finally {
            modEditOn = false;
            modEdit = null;
        }

        // 1대1 인벤토리의 레시피 책: 모달 아래에서 T 가 검색에 포커스를 주지 않는다
        keysSetup(ctx, world, KEYS_CHEST);
        write(packs.resolve("gt_cont/keys_inv.uiml"), "<screen vanilla-slots=\"true\" use=\"none\"><dialog id=\"dlg\" style=\"width: 60px; height: 30px\"><label text=\"modal\"/></dialog></screen>");
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        ctx.runOnClient(mc -> mc.player.getRecipeBook().setOpen(net.minecraft.world.inventory.RecipeBookType.CRAFTING, true));
        try {
            ctx.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
            waitUntil(ctx, mc -> mc.gui.screen() instanceof UiContainerScreen c && "minecraft:inventory".equals(c.replacedScreenId()), "인벤토리가 keys_inv 문서로 대체돼야 한다");
            waitUntil(ctx, mc -> searchBox(mc) != null && doc(mc).capturesPointer(), "레시피 책이 열려 있고 모달이 있어야 이 시험이 뜻이 있다");
            typeKey(ctx, InputConstants.KEY_T, 't');
            ctx.waitTicks(2);
            check(ctx.computeOnClient(mc -> !searchBox(mc).isFocused() && searchBox(mc).getValue().isEmpty()),
                    "모달 아래에서 T 가 레시피 검색에 포커스를 주면 안 된다: '" + ctx.computeOnClient(mc -> searchBox(mc).getValue()) + "'");
            ctx.getInput().pressKey(KEY_ESCAPE);
            ctx.waitFor(mc -> mc.gui.screen() == null);
        } finally {
            ctx.runOnClient(mc -> mc.player.getRecipeBook().setOpen(net.minecraft.world.inventory.RecipeBookType.CRAFTING, false));
            keysTeardown(ctx);
        }
    }

    /**
     * 5.10: 칸이나 그 조상에 작성자 {@code tooltip} 이 있으면 바닐라 아이템 툴팁을 띄우지 않고, {@code tooltip=""} 는 바닐라 툴팁만 끈다.
     * 전에는 둘이 함께 떴다. 바닐라 툴팁은 호스트의 테스트 계수기로 센다.
     */
    private void authorTooltipHidesVanilla(ClientGameTestContext ctx, TestSingleplayerContext world) {
        for (String tip : new String[] {"Storage", ""}) {
            world.getServer().runCommand("clear @a");
            world.getServer().runCommand("give @a minecraft:diamond 2");            // 핫바 첫 칸(메뉴 54): 툴팁이 없는 격자
            ctx.waitFor(mc -> mc.player.getInventory().countItem(Items.DIAMOND) == 2);
            reopenWith(ctx, world, """
                    <screen>
                      <column id="area" container-area="true" anchor="center">
                        <item-grid tooltip="%s" from="0" count="27" columns="9"/>
                        <item-grid from="27" count="36" columns="9"/>
                      </column>
                    </screen>
                    """.formatted(tip));
            diamondInChest0(ctx, world);
            hover(ctx, slotCenter(ctx, 0));
            int before = ctx.computeOnClient(mc -> ((UiContainerScreen) mc.gui.screen()).vanillaTooltipCalls());
            ctx.waitTicks(12);                                                      // 작성자 툴팁의 지연(450ms)보다 길게
            int after = ctx.computeOnClient(mc -> ((UiContainerScreen) mc.gui.screen()).vanillaTooltipCalls());
            check(ctx.computeOnClient(mc -> hoveredSlot(mc) == mc.player.containerMenu.getSlot(0)), "0번 칸 위여야 이 시험이 뜻이 있다");
            if (!tip.isEmpty()) ctx.takeScreenshot("container-author-tooltip");
            check(after == before, "tooltip='" + tip + "' 칸 위에서는 바닐라 툴팁이 뜨면 안 된다: " + before + " -> " + after);
            hover(ctx, slotCenter(ctx, HOTBAR0));
            ctx.waitTicks(3);
            check(ctx.computeOnClient(mc -> ((UiContainerScreen) mc.gui.screen()).vanillaTooltipCalls()) > after, "tooltip 이 없는 칸은 바닐라 툴팁을 띄워야 한다");
            closeSynced(ctx, world);
        }
    }

    /** 모든 컨테이너 화면에 "GT Sort" 단추를 붙이는 모드 흉내(정렬 단추 모드). 켠 동안만 붙인다(Fabric 리스너는 지울 수 없다). */
    private static volatile boolean sortOn;
    private static boolean sortRegistered;
    private static final java.util.concurrent.atomic.AtomicInteger sortPresses = new java.util.concurrent.atomic.AtomicInteger();

    private static boolean isSort(Object w) {
        return w instanceof net.minecraft.client.gui.components.AbstractWidget a && "GT Sort".equals(a.getMessage().getString());
    }

    /**
     * 5.11: 모든 컨테이너 화면을 꾸미는 모드는 원래(그림자) 화면과 호스트 둘 다에 위젯을 붙인다(init 이 두 번 돈다). 호스트 쪽만 남아
     * 단추가 하나이고 한 번 누르면 한 번 돈다. 전에는 그림자 쪽도 외래 위젯으로 그려져 둘이었다(자유 배치는 두 자리, 1대1 은 겹침).
     */
    /** 글 없는 아이콘 단추 둘: "정렬"은 모든 컨테이너 화면에, "잠금"은 원래 상자 화면({@code ContainerScreen})에만 붙는다(잠금이 먼저). */
    private static volatile boolean iconsOn;
    /** 호스트에 붙인 GT Sort 의 자리(모드가 정한 자리). */
    private static volatile int[] hostSortHome;
    private static final java.util.concurrent.atomic.AtomicInteger iconSortPresses = new java.util.concurrent.atomic.AtomicInteger(),
            iconLockPresses = new java.util.concurrent.atomic.AtomicInteger();

    private static void registerSortMod() {
        if (sortRegistered) return;
        sortRegistered = true;
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!(screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> acs)) return;
            int[] o = UiContainerScreen.origin(acs);
            var widgets = net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(screen);
            if (sortOn) {
                widgets.add(net.minecraft.client.gui.components.Button.builder(
                        Component.literal("GT Sort"), b -> sortPresses.incrementAndGet()).bounds(o[0], Math.max(0, o[1] - 22), 40, 20).build());
                if (screen instanceof UiContainerScreen) hostSortHome = new int[] {o[0], Math.max(0, o[1] - 22)};
            }
            if (iconsOn) {
                if (screen instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen) {
                    widgets.add(net.minecraft.client.gui.components.Button.builder(Component.empty(), b -> iconLockPresses.incrementAndGet())
                            .bounds(o[0] + 70, Math.max(0, o[1] - 22), 20, 20).build());
                }
                widgets.add(net.minecraft.client.gui.components.Button.builder(Component.empty(), b -> iconSortPresses.incrementAndGet())
                        .bounds(o[0] + 46, Math.max(0, o[1] - 22), 20, 20).build());
            }
        });
    }

    private void sortButtonOnce(ClientGameTestContext ctx, TestSingleplayerContext world) {
        registerSortMod();
        sortOn = true;
        try {
            String[] docs = {SELECT_CHEST, "<screen vanilla-slots=\"true\" use=\"none\"><label text=\"x\" style=\"position: fixed; left: 2px; top: 2px\"/></screen>"};
            for (String chest : docs) {
                String how = chest == SELECT_CHEST ? "자유 배치" : "1대1";
                reopenWith(ctx, world, chest);
                int[] counts = ctx.computeOnClient(mc -> {
                    var c = (UiContainerScreen) mc.gui.screen();
                    int host = (int) c.children().stream().filter(ContainerPlacementClientGameTest::isSort).count();
                    int shadowSide = (int) c.shadow().foreign().stream().filter(f -> isSort(f.widget()) && !f.onHost()).count();
                    int onHost = (int) c.shadow().foreign().stream().filter(f -> isSort(f.widget()) && f.onHost() && c.children().contains(f.widget())).count();
                    return new int[] {host, shadowSide, onHost};
                });
                check(counts[0] == 1, how + ": 호스트에 GT Sort 가 하나 붙어야 이 시험이 뜻이 있다: " + counts[0]);
                check(counts[1] == 0, how + ": 그림자 쪽 쌍둥이 GT Sort 는 외래 위젯으로 그려지지 않아야 한다: " + counts[1]);
                check(counts[2] == 1, how + ": 외래 위젯 목록의 GT Sort 는 호스트 쪽 단추를 가리켜야 한다: " + counts[2]);
                if (chest == SELECT_CHEST) ctx.takeScreenshot("container-sort-once");
                int[] at = ctx.computeOnClient(mc -> {
                    var b = (net.minecraft.client.gui.components.AbstractWidget) mc.gui.screen().children().stream().filter(ContainerPlacementClientGameTest::isSort).findFirst().orElseThrow();
                    return new int[] {b.getX() + b.getWidth() / 2, b.getY() + b.getHeight() / 2};
                });
                int before = sortPresses.get();
                clickAt(ctx, at, MOUSE_BUTTON_LEFT);
                check(sortPresses.get() == before + 1, how + ": GT Sort 를 한 번 누르면 한 번 돌아야 한다: " + (sortPresses.get() - before));
                closeSynced(ctx, world);
            }
        } finally {
            sortOn = false;
        }
    }

    /**
     * 5.11: 쌍둥이는 하나씩 짝짓는다. 글 없는 아이콘 단추 "정렬"(모든 컨테이너 화면)과 "잠금"(원래 상자 화면에만) 중 잠금은 호스트에 짝이 없어
     * 외래 위젯으로 남는다. 전에는 같은 클래스·같은 글이면 모두 쌍둥이로 쳐서 잠금도 빠져 대체 화면에서 사라졌다.
     * 쌍둥이도 외래 위젯 목록에 남아(호스트 쪽 단추를 가리킨다) {@code <mod-widgets>} 가 놓고 {@code press(id)} 가 누른다. 전에는 목록에서 빠져
     * {@code <mod-widgets>} 가 비고 press 가 false 였다. 놓던 자리가 없어지면 모드가 정한 자리로 돌아간다.
     */
    private void twinsPairOneByOneAndStayInModWidgets(ClientGameTestContext ctx, TestSingleplayerContext world) {
        registerSortMod();
        sortOn = true;
        iconsOn = true;
        try {
            world.getServer().runCommand("clear @a");
            reopenWith(ctx, world, gridChest("  <mod-widgets id=\"mw\" direction=\"row\" gap=\"2\" style=\"position: fixed; left: 2px; top: 30px\"/>"));
            ctx.waitTicks(3);
            // 글 없는 단추: 호스트 쌍둥이 하나(정렬), 그림자 쪽 하나(잠금). 누르면 누가 누구인지 안다
            int[] icons = ctx.computeOnClient(mc -> {
                var c = (UiContainerScreen) mc.gui.screen();
                int hosted = -1, shadowSide = -1, n = 0;
                for (var f : c.shadow().foreign()) {
                    if (!f.text().isEmpty()) continue;
                    n++;
                    if (f.onHost() && c.children().contains(f.widget())) hosted = f.id();
                    else if (!f.onHost()) shadowSide = f.id();
                }
                return new int[] {n, hosted, shadowSide};
            });
            check(icons[0] == 2 && icons[1] > 0 && icons[2] > 0, "글 없는 단추 둘이 외래 위젯 목록에 있어야 한다(정렬은 호스트 쌍둥이, 잠금은 그림자 쪽): n=" + icons[0]
                    + " hosted=" + icons[1] + " shadow=" + icons[2]);
            int sortBefore = iconSortPresses.get(), lockBefore = iconLockPresses.get();
            check(ctx.computeOnClient(mc -> ((UiContainerScreen) mc.gui.screen()).shadow().press(icons[1])), "호스트 쌍둥이를 press(id) 로 누를 수 있어야 한다");
            check(iconSortPresses.get() == sortBefore + 1 && iconLockPresses.get() == lockBefore, "호스트 쌍둥이는 정렬 단추여야 한다(자리가 가까운 짝): sort "
                    + (iconSortPresses.get() - sortBefore) + " lock " + (iconLockPresses.get() - lockBefore));
            check(ctx.computeOnClient(mc -> ((UiContainerScreen) mc.gui.screen()).shadow().press(icons[2])), "잠금 단추를 press(id) 로 누를 수 있어야 한다");
            check(iconLockPresses.get() == lockBefore + 1, "그림자 쪽 단추는 잠금이어야 한다: " + (iconLockPresses.get() - lockBefore) + " " + ctx.computeOnClient(mc -> {
                var c = (UiContainerScreen) mc.gui.screen();
                StringBuilder sb = new StringBuilder("host origin=" + java.util.Arrays.toString(UiContainerScreen.origin(c)) + " shadow origin="
                        + java.util.Arrays.toString(UiContainerScreen.origin((net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) c.shadow().original)));
                for (var ch : c.children()) if (ch instanceof net.minecraft.client.gui.components.AbstractWidget w && w.getMessage().getString().isEmpty()) sb.append(" host@").append(w.getX()).append(",").append(w.getY());
                for (var ch : c.shadow().original.children()) if (ch instanceof net.minecraft.client.gui.components.AbstractWidget w && w.getMessage().getString().isEmpty()) sb.append(" shadow@").append(w.getX()).append(",").append(w.getY());
                return sb.toString();
            }));

            // <mod-widgets> 가 호스트의 GT Sort 를 제자리에 놓고, 그 단추는 호스트가 받는다(한 번 눌러 한 번)
            String placed = ctx.computeOnClient(mc -> {
                var c = (UiContainerScreen) mc.gui.screen();
                var mw = c.document().query("#mw");
                var b = (net.minecraft.client.gui.components.AbstractWidget) c.children().stream().filter(ContainerPlacementClientGameTest::isSort).findFirst().orElseThrow();
                return mw.width() > 0 && b.getX() >= mw.x() && b.getX() < mw.x() + mw.width() && b.getY() == mw.y() ? ""
                        : "mw=" + mw.x() + "," + mw.y() + " " + mw.width() + "x" + mw.height() + " sort=" + b.getX() + "," + b.getY();
            });
            check(placed.isEmpty(), "<mod-widgets> 가 호스트의 GT Sort 를 그 자리에 놓아야 한다: " + placed);
            ctx.takeScreenshot("container-mod-widgets-twin");
            int[] at = ctx.computeOnClient(mc -> {
                var b = (net.minecraft.client.gui.components.AbstractWidget) mc.gui.screen().children().stream().filter(ContainerPlacementClientGameTest::isSort).findFirst().orElseThrow();
                return new int[] {b.getX() + b.getWidth() / 2, b.getY() + b.getHeight() / 2};
            });
            int before = sortPresses.get();
            clickAt(ctx, at, MOUSE_BUTTON_LEFT);
            check(sortPresses.get() == before + 1, "<mod-widgets> 에 놓인 GT Sort 를 한 번 누르면 한 번 돌아야 한다: " + (sortPresses.get() - before));
            int sortId = ctx.computeOnClient(mc -> ((UiContainerScreen) mc.gui.screen()).shadow().foreign().stream()
                    .filter(f -> isSort(f.widget())).findFirst().orElseThrow().id());
            check(ctx.computeOnClient(mc -> ((UiContainerScreen) mc.gui.screen()).shadow().press(sortId)) && sortPresses.get() == before + 2,
                    "GT Sort 의 press(id) 도 한 번 돌아야 한다: " + (sortPresses.get() - before));

            // 놓던 자리가 없어지면 모드가 정한 자리(GUI 원점 위)로 돌아간다
            withDoc(ctx, d -> d.query("#mw").setVisible(false));
            ctx.waitTicks(3);
            String home = ctx.computeOnClient(mc -> {
                var c = (UiContainerScreen) mc.gui.screen();
                int[] h = hostSortHome;
                var b = (net.minecraft.client.gui.components.AbstractWidget) c.children().stream().filter(ContainerPlacementClientGameTest::isSort).findFirst().orElseThrow();
                return b.getX() == h[0] && b.getY() == h[1] ? "" : "sort=" + b.getX() + "," + b.getY() + " home=" + h[0] + "," + h[1];
            });
            check(home.isEmpty(), "<mod-widgets> 를 숨기면 GT Sort 가 원래 자리로 돌아가야 한다: " + home);
            closeSynced(ctx, world);
        } finally {
            sortOn = false;
            iconsOn = false;
        }
    }

    /** 모든 컨테이너 화면에 검색 칸을 붙이는 모드 흉내: 원래 화면과 호스트 둘 다에 붙어 호스트 쪽이 쌍둥이가 된다. 켠 동안만 붙인다. */
    private static volatile boolean twinEditOn;
    private static boolean twinEditRegistered;
    private static volatile net.minecraft.client.gui.components.EditBox twinEdit;

    /**
     * 5.11: {@code <mod-widgets>} 가 놓은 쌍둥이 입력 칸을 누르면 호스트 포커스가 그 칸으로 가 글자가 들어간다. 쌍둥이 누름은 문서로 가서
     * (getChildAt 은 놓인 쌍둥이를 뺀다) 전에는 캐럿만 놓이고 호스트의 getFocused() 는 비어 글자가 아무 데도 가지 않았다.
     */
    private void placedTwinEditTakesText(ClientGameTestContext ctx, TestSingleplayerContext world) {
        if (!twinEditRegistered) {
            twinEditRegistered = true;
            net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
                if (!twinEditOn || !(screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> acs)) return;
                int[] o = UiContainerScreen.origin(acs);
                var box = new net.minecraft.client.gui.components.EditBox(client.font, o[0], Math.max(0, o[1] - 16), 80, 12, Component.literal("GT twin edit"));
                if (screen instanceof UiContainerScreen) twinEdit = box;
                net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(screen).add(box);
            });
        }
        twinEditOn = true;
        try {
            world.getServer().runCommand("clear @a");
            reopenWith(ctx, world, gridChest("  <column style=\"position: fixed; left: 4px; top: 30px; width: 90px\"><mod-widgets id=\"mw\"/></column>"));
            hover(ctx, new int[] {1, 1});
            ctx.waitTicks(2);
            String state = ctx.computeOnClient(mc -> {
                var c = (UiContainerScreen) mc.gui.screen();
                var b = twinEdit;
                boolean twin = b != null && c.shadow().foreign().stream().anyMatch(f -> f.widget() == b && f.onHost());
                return twin && b.getX() == 4 && b.getY() == 30 ? "" : "twin=" + twin + " at=" + (b == null ? "null" : b.getX() + "," + b.getY());
            });
            check(state.isEmpty(), "<mod-widgets> 가 쌍둥이 입력 칸을 그 자리에 놓아야 이 시험이 뜻이 있다: " + state);
            clickAt(ctx, new int[] {4 + 20, 30 + 6}, MOUSE_BUTTON_LEFT);
            check(ctx.computeOnClient(mc -> mc.gui.screen().getFocused() == twinEdit), "놓인 쌍둥이 입력 칸을 누르면 호스트 포커스가 그 칸으로 가야 한다");
            typeKey(ctx, InputConstants.KEY_A, 'a');
            String v = ctx.computeOnClient(mc -> twinEdit.getValue());
            check("a".equals(v), "놓인 쌍둥이 입력 칸이 글자를 받아야 한다: '" + v + "'");
            closeSynced(ctx, world);
        } finally {
            twinEditOn = false;
            twinEdit = null;
        }
    }

    /** 화면 전체를 덮는 단색 바탕(화소 비교용). 슬롯·위젯은 그 위에 그려진다. */
    private static final String SOLID_BACK = "  <panel style=\"position: fixed; left: 0px; top: 0px; width: 4000px; height: 4000px; background: #2040A0\"/>\n";

    /**
     * 5.11·5.5: {@code <mod-widgets>} 에 놓인 호스트 쌍둥이(GT Sort)는 다른 외래 위젯처럼 문서가 그리고 받는다. 전에는 호스트가 자기 자식으로 문서 뒤에 그려
     * (1) {@code overflow: hidden} 조상에 잘리지 않고 잘린 쪽 누름도 받았고, (2) 모달 대화상자·열린 popover 안이면 그 덮개 아래에 깔리고 누름이 문서로 가
     * 눌리지 않았다. 덮개 층의 {@code <mod-widgets>} 에 놓인 원래 화면 쪽 외래 위젯(잠금)은 원래 자리에 한 번 더 그려지지 않는다.
     */
    private void placedTwinFollowsDocument(ClientGameTestContext ctx, TestSingleplayerContext world) {
        registerSortMod();
        sortOn = true;
        iconsOn = true;
        try {
            world.getServer().runCommand("clear @a");
            // (1) 잘라내기: 높이 10px 인 overflow: hidden 칸 안의 20px 단추는 아래 절반이 잘린다
            reopenWith(ctx, world, gridChest(SOLID_BACK
                    + "  <column style=\"position: fixed; left: 4px; top: 30px; width: 60px; height: 10px; overflow: hidden\"><mod-widgets id=\"mw\"/></column>"));
            hover(ctx, new int[] {1, 1});
            int[] b = sortRect(ctx);
            check(b[0] == 4 && b[1] == 30, "<mod-widgets> 가 GT Sort 를 잘리는 칸에 놓아야 한다: " + java.util.Arrays.toString(b));
            var img = shot(ctx, "container-mod-widgets-twin-clip");
            int shown = px(ctx, img, b[0] + 3, b[1] + 3), cut = px(ctx, img, b[0] + 3, b[1] + 15), back = px(ctx, img, 2, 2);
            check(maxChannelDiff(shown, back) > 6, String.format("GT Sort 의 보이는 위쪽은 단추여야 한다: %06X vs 바탕 %06X", shown, back));
            check(maxChannelDiff(cut, back) <= 6, String.format("GT Sort 의 잘린 아래쪽은 바탕이어야 한다(overflow: hidden): %06X vs 바탕 %06X", cut, back));
            int before = sortPresses.get();
            clickAt(ctx, new int[] {b[0] + 20, b[1] + 16}, MOUSE_BUTTON_LEFT);
            check(sortPresses.get() == before, "잘린 쪽을 누르면 GT Sort 가 돌면 안 된다: " + (sortPresses.get() - before));
            clickAt(ctx, new int[] {b[0] + 20, b[1] + 5}, MOUSE_BUTTON_LEFT);
            check(sortPresses.get() == before + 1, "보이는 쪽을 누르면 GT Sort 가 한 번 돌아야 한다: " + (sortPresses.get() - before));
            closeSynced(ctx, world);

            // (2) 모달 대화상자와 열린 popover: 단추가 덮개 위에 그려지고 눌린다
            String[][] layers = {
                    {"<dialog id=\"layer\" style=\"width: 60px; height: 80px; background: #A02020\"><mod-widgets id=\"mw\"/></dialog>", "대화상자", "A02020"},
                    {"<popover id=\"layer\" open=\"true\" style=\"width: 60px; height: 80px; background: #20A020\"><mod-widgets id=\"mw\"/></popover>", "popover", "20A020"}};
            for (String[] layer : layers) {
                reopenWith(ctx, world, gridChest(SOLID_BACK + "  " + layer[0]));
                hover(ctx, new int[] {1, 1});
                ctx.waitTicks(3);
                int[] r = sortRect(ctx);
                String inside = ctx.computeOnClient(mc -> {
                    var l = doc(mc).query("#layer");
                    return r[0] >= l.x() && r[1] >= l.y() && r[0] + r[2] <= l.x() + l.width() && r[1] + r[3] <= l.y() + l.height() ? ""
                            : "layer=" + l.x() + "," + l.y() + " " + l.width() + "x" + l.height() + " sort=" + java.util.Arrays.toString(r);
                });
                check(inside.isEmpty(), layer[1] + ": <mod-widgets> 가 GT Sort 를 그 안에 놓아야 한다: " + inside);
                // 원래 화면 쪽 잠금 단추(쌍둥이 아님)의 원래 자리: 모드가 원래 화면의 GUI 원점 위에 놓았다
                int[] lockHome = ctx.computeOnClient(mc -> {
                    int[] so = UiContainerScreen.origin((net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) ((UiContainerScreen) mc.gui.screen()).shadow().original);
                    return new int[] {so[0] + 70, Math.max(0, so[1] - 22)};
                });
                var shotImg = shot(ctx, "container-mod-widgets-twin-" + (layer[1].equals("popover") ? "popover" : "dialog"));
                int bg = Integer.parseInt(layer[2], 16), on = px(ctx, shotImg, r[0] + 3, r[1] + 3);
                check(maxChannelDiff(on, bg) > 40, String.format("%s: GT Sort 가 덮개 위에 그려져야 한다: %06X (덮개 %06X)", layer[1], on, bg));
                int ghost = px(ctx, shotImg, lockHome[0] + 3, lockHome[1] + 3), plain = px(ctx, shotImg, 2, 2);
                check(maxChannelDiff(ghost, plain) <= 6, String.format("%s: 덮개 안에 놓인 잠금 단추가 원래 자리(%d,%d)에도 그려지면 안 된다: %06X vs 바탕 %06X",
                        layer[1], lockHome[0], lockHome[1], ghost, plain));
                int presses = sortPresses.get();
                clickAt(ctx, new int[] {r[0] + r[2] / 2, r[1] + r[3] / 2}, MOUSE_BUTTON_LEFT);
                check(sortPresses.get() == presses + 1, layer[1] + ": 덮개 안의 GT Sort 를 한 번 누르면 한 번 돌아야 한다: " + (sortPresses.get() - presses));
                if (layer[1].equals("popover")) withDoc(ctx, d -> d.query("#layer").setAttr("open", "false"));
                closeSynced(ctx, world);
            }

            // (3) <scroll> 밖으로 다 밀린 <mod-widgets>(code-issues 8.14-10): 그리기는 건너뛰어도 자리는 놓인 것이다. GT Sort 와 잠금 단추가
            // 모드의 원래 자리로 돌아가 그려지거나 눌리면 안 된다. 전에는 잘린 자리를 그리지 않아 놓기가 풀렸다
            reopenWith(ctx, world, gridChest(SOLID_BACK
                    + "  <scroll id=\"sc\" style=\"position: fixed; left: 4px; top: 30px; width: 70px; height: 20px\"><column>"
                    + "<panel style=\"height: 200px\"/><mod-widgets id=\"mw\"/></column></scroll>"));
            hover(ctx, new int[] {1, 1});
            ctx.waitTicks(3);
            int[] sortHome = sortRect(ctx);                                       // 처음부터 밀려 있어 한 번도 옮기지 않았다: 모드가 정한 자리
            int[] lockHome = ctx.computeOnClient(mc -> {
                int[] so = UiContainerScreen.origin((net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) ((UiContainerScreen) mc.gui.screen()).shadow().original);
                return new int[] {so[0] + 70, Math.max(0, so[1] - 22)};
            });
            var scrolledImg = shot(ctx, "container-mod-widgets-scrolled-out");
            int plain = px(ctx, scrolledImg, 2, 2);
            for (int[] at : new int[][] {{sortHome[0] + 3, sortHome[1] + 3}, {lockHome[0] + 3, lockHome[1] + 3}}) {
                int c = px(ctx, scrolledImg, at[0], at[1]);
                check(maxChannelDiff(c, plain) <= 6, String.format("스크롤 밖으로 밀린 외래 위젯이 원래 자리(%d,%d)에 그려지면 안 된다: %06X vs 바탕 %06X", at[0], at[1], c, plain));
            }
            int pressesBefore = sortPresses.get();
            clickAt(ctx, new int[] {sortHome[0] + 3, sortHome[1] + 3}, MOUSE_BUTTON_LEFT);
            check(sortPresses.get() == pressesBefore, "스크롤 밖으로 밀린 GT Sort 가 원래 자리에서 눌리면 안 된다");
            // 스크롤해 보이면 그 자리에 놓인다
            ctx.runOnClient(mc -> {
                var sc = doc(mc).query("#sc");
                var mw = doc(mc).query("#mw");                                     // 한 번에 한 칸(12px): <mod-widgets> 의 맨 위가 보일 때까지
                for (int i = 0; i < 40 && mw.y() >= sc.y() + sc.height() - 4; i++) doc(mc).mouseScrolled(sc.x() + 5, sc.y() + 5, -1);
            });
            ctx.waitTicks(3);
            String shownAgain = ctx.computeOnClient(mc -> {
                var sc = doc(mc).query("#sc");
                var sb = (net.minecraft.client.gui.components.AbstractWidget) mc.gui.screen().children().stream().filter(ContainerPlacementClientGameTest::isSort).findFirst().orElseThrow();
                int[] r = {sb.getX(), sb.getY()};
                return r[1] >= sc.y() && r[1] < sc.y() + sc.height() ? "" : "sort=" + java.util.Arrays.toString(r) + " scroll y=" + sc.y();
            });
            check(shownAgain.isEmpty(), "스크롤해 보이면 GT Sort 가 스크롤 안에 놓여야 한다: " + shownAgain);
            closeSynced(ctx, world);
        } finally {
            sortOn = false;
            iconsOn = false;
        }
    }

    /** 호스트에 붙은 GT Sort 의 {x, y, w, h}. */
    private static int[] sortRect(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> {
            var b = (net.minecraft.client.gui.components.AbstractWidget) mc.gui.screen().children().stream().filter(ContainerPlacementClientGameTest::isSort).findFirst().orElseThrow();
            return new int[] {b.getX(), b.getY(), b.getWidth(), b.getHeight()};
        });
    }

    private static int maxChannelDiff(int a, int b) {
        return Math.max(Math.abs((a >> 16 & 0xFF) - (b >> 16 & 0xFF)), Math.max(Math.abs((a >> 8 & 0xFF) - (b >> 8 & 0xFF)), Math.abs((a & 0xFF) - (b & 0xFF))));
    }

    /** 옮긴 배치의 상자 문서(상자 27칸 + 플레이어 36칸을 가운데 영역에). {@code extra} 는 뿌리에 더할 요소. */
    private static String gridChest(String extra) {
        return """
                <screen>
                  <column id="area" container-area="true" anchor="center">
                    <item-grid from="0" count="27" columns="9"/>
                    <item-grid from="27" count="36" columns="9"/>
                  </column>
                %s
                </screen>
                """.formatted(extra);
    }

    /**
     * 4.5: document 수준 pointerdown 리스너가 있어도 GUI 영역 밖 빈 곳(뿌리)을 누르면 바닐라가 먼저 받아 든 아이템이 떨어지고,
     * 문서도 그 누름의 이벤트를 받는다. 전에는 리스너 하나로 문서가 누름을 썼다고 해 바닐라가 받지 못했다.
     * 4.7: 호스트 문서에 내레이터 처리기가 붙어 있다(전에는 없어 UIML 글·단추가 들리지 않았다).
     */
    private void documentListenerKeepsOutsideDrop(ClientGameTestContext ctx, TestSingleplayerContext world) {
        world.getServer().runCommand("clear @a");
        world.getServer().runCommand("kill @e[type=item]");
        reopenWith(ctx, world, gridChest("""
                  <label id="downs" text="-" style="position: fixed; left: 2px; top: 2px"/>
                  <script><![CDATA[
                    let n = 0;
                    const downs = document.getElementById('downs');
                    downs.setAttribute('text', '0');
                    document.addEventListener('pointerdown', () => downs.setAttribute('text', String(++n)));
                  ]]></script>
                """));
        waitUntil(ctx, mc -> "0".equals(doc(mc).query("#downs").attr("text")), "스크립트가 돌아야 한다");
        check(ctx.computeOnClient(mc -> narratorOf(doc(mc)) != null), "대체된 상자 문서에 내레이터 처리기가 있어야 한다(screen-replace-plan 4.7)");
        diamondInChest0(ctx, world);
        clickAt(ctx, slotCenter(ctx, 0), MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> mc.player.containerMenu.getCarried().is(Items.DIAMOND), "상자 0번의 다이아몬드를 집어야 한다: " + state(ctx));
        int[] far = ctx.computeOnClient(mc -> new int[] {6, mc.gui.screen().height - 6});
        check(ctx.computeOnClient(mc -> !UiContainerScreen.class.cast(mc.gui.screen()).getChildAt(far[0], far[1]).isPresent()
                && (doc(mc).hitTest(far[0], far[1]) == null || doc(mc).hitTest(far[0], far[1]) == doc(mc).layout())),"누를 자리가 문서의 빈 곳(뿌리)이어야 이 시험이 뜻이 있다");
        clickAt(ctx, far, MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> mc.player.containerMenu.getCarried().isEmpty(), "document 리스너가 있어도 바깥을 누르면 든 아이템이 떨어져야 한다: " + state(ctx));
        checkDiamondDropped(ctx, world);
        waitUntil(ctx, mc -> "1".equals(doc(mc).query("#downs").attr("text")), "문서도 그 누름의 pointerdown 을 받아야 한다: " + ctx.computeOnClient(mc -> doc(mc).query("#downs").attr("text")));
        closeSynced(ctx, world);
        world.getServer().runCommand("kill @e[type=item]");
    }

    /** 떨어뜨린 다이아몬드가 플레이어 곁에 ItemEntity 로 생겼는지 본다(몇 틱 기다린다). */
    private static void checkDiamondDropped(ClientGameTestContext ctx, TestSingleplayerContext world) {
        boolean dropped = false;
        for (int i = 0; i < 40 && !dropped; i++) {
            dropped = world.getServer().computeOnServer(server -> {
                var p = server.getPlayerList().getPlayers().get(0);
                return !p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(4), e -> e.getItem().is(Items.DIAMOND)).isEmpty();
            });
            if (!dropped) ctx.waitTick();
        }
        check(dropped, "떨어뜨린 다이아몬드가 ItemEntity 로 있어야 한다");
    }

    /**
     * 4.5: 화면을 덮는 {@code <scroll>} 이 상자 영역을 감싸고 document 리스너가 있어도, GUI 영역 밖의 scroll 몸통을 누르면 바닐라가 먼저 받아
     * 든 아이템이 떨어진다. 전에는 켜진 위젯 상자면 어디든 누름 대상이라 문서가 누름을 먹었다. 뿌리의 {@code context-menu} 는 그 자리의 오른쪽
     * 누름에 메뉴를 열고, 바닐라가 오른쪽 빠른 제작을 시작해 뗄 때 하나를 버리지 않는다(문서가 먼저 받는다).
     */
    private void screenWrapperKeepsOutsideDrop(ClientGameTestContext ctx, TestSingleplayerContext world) {
        world.getServer().runCommand("clear @a");
        world.getServer().runCommand("kill @e[type=item]");
        reopenWith(ctx, world, """
                <screen context-menu="#m">
                  <scroll id="wrap" style="width: 100%; height: 100%">
                    <column id="area" container-area="true">
                      <item-grid from="0" count="27" columns="9"/>
                      <item-grid from="27" count="36" columns="9"/>
                    </column>
                  </scroll>
                  <label id="downs" text="-" style="position: fixed; right: 2px; top: 2px"/>
                  <popover id="m" style="width: 40px; height: 12px"><label text="menu"/></popover>
                  <script><![CDATA[
                    let n = 0;
                    const downs = document.getElementById('downs');
                    downs.setAttribute('text', '0');
                    document.addEventListener('pointerdown', () => downs.setAttribute('text', String(++n)));
                  ]]></script>
                </screen>
                """);
        waitUntil(ctx, mc -> "0".equals(doc(mc).query("#downs").attr("text")), "스크립트가 돌아야 한다");
        diamondInChest0(ctx, world);
        clickAt(ctx, slotCenter(ctx, 0), MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> mc.player.containerMenu.getCarried().is(Items.DIAMOND), "상자 0번의 다이아몬드를 집어야 한다: " + state(ctx));
        int[] left = ctx.computeOnClient(mc -> new int[] {6, mc.gui.screen().height - 6});
        // 아래 가운데: 오른쪽 아래 모서리는 개발 오류 배지 자리라 피한다(누르면 오류 화면이 열려 입력을 막는다)
        int[] middle = ctx.computeOnClient(mc -> new int[] {mc.gui.screen().width / 2, mc.gui.screen().height - 6});
        for (int[] at : new int[][] {left, middle}) {
            check(ctx.computeOnClient(mc -> !UiContainerScreen.class.cast(mc.gui.screen()).getChildAt(at[0], at[1]).isPresent()
                    && doc(mc).hitTest(at[0], at[1]) != null && "wrap".equals(doc(mc).hitTest(at[0], at[1]).id())),
                    "누를 자리가 scroll 의 몸통이어야 이 시험이 뜻이 있다: " + at[0] + "," + at[1]);
        }
        clickAt(ctx, left, MOUSE_BUTTON_RIGHT);
        waitUntil(ctx, mc -> dev.magyul.betteruiux.core.doc.UiPopovers.isOpenAttr(doc(mc).query("#m").attr("open")), "뿌리의 오른쪽 클릭 메뉴가 열려야 한다");
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> mc.player.containerMenu.getCarried().is(Items.DIAMOND)), "메뉴를 여는 오른쪽 누름은 든 아이템을 버리지 않아야 한다: " + state(ctx));
        clickAt(ctx, middle, MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> mc.player.containerMenu.getCarried().isEmpty(), "화면을 덮는 scroll 이 있어도 바깥을 누르면 든 아이템이 떨어져야 한다: " + state(ctx));
        checkDiamondDropped(ctx, world);
        // 메뉴를 연 오른쪽 누름은 pointerdown 을 보내지 않는다(문서의 오른쪽 클릭 메뉴가 그 앞에서 끝낸다): 바닐라가 먼저 받은 왼쪽 누름 하나다
        waitUntil(ctx, mc -> "1".equals(doc(mc).query("#downs").attr("text")), "문서도 바닐라가 먼저 받은 누름의 pointerdown 을 받아야 한다: " + ctx.computeOnClient(mc -> doc(mc).query("#downs").attr("text")));
        check(ctx.computeOnClient(mc -> !dev.magyul.betteruiux.core.doc.UiPopovers.isOpenAttr(doc(mc).query("#m").attr("open"))), "바깥 누름이 메뉴를 닫아야 한다");
        closeSynced(ctx, world);
        world.getServer().runCommand("kill @e[type=item]");
    }

    /**
     * 4.5·5.11: 화면을 덮는 {@code <mod-widgets>} 는 놓인 외래 위젯(GT Sort) 위의 누름만 받는다. 그 밖의 빈 자리를 든 아이템으로 누르면 바닐라가 먼저 받아
     * 떨어지고, 문서는 이벤트만 받는다. 전에는 {@code <mod-widgets>} 상자면 어디든 누름 대상이라 document 리스너 하나로 문서가 누름을 먹어 떨어지지 않았다.
     */
    private void screenWideModWidgetsKeepsOutsideDrop(ClientGameTestContext ctx, TestSingleplayerContext world) {
        registerSortMod();
        sortOn = true;
        try {
            world.getServer().runCommand("clear @a");
            world.getServer().runCommand("kill @e[type=item]");
            reopenWith(ctx, world, gridChest("""
                      <mod-widgets id="mw" direction="row" style="position: fixed; left: 0px; top: 0px; width: 4000px; height: 4000px"/>
                      <label id="downs" text="-" style="position: fixed; right: 2px; top: 2px"/>
                      <script><![CDATA[
                        let n = 0;
                        const downs = document.getElementById('downs');
                        downs.setAttribute('text', '0');
                        document.addEventListener('pointerdown', () => downs.setAttribute('text', String(++n)));
                      ]]></script>
                    """));
            waitUntil(ctx, mc -> "0".equals(doc(mc).query("#downs").attr("text")), "스크립트가 돌아야 한다");
            ctx.waitTicks(3);
            int[] sort = ctx.computeOnClient(mc -> {
                var b = (net.minecraft.client.gui.components.AbstractWidget) mc.gui.screen().children().stream().filter(ContainerPlacementClientGameTest::isSort).findFirst().orElseThrow();
                return new int[] {b.getX(), b.getY(), b.getWidth(), b.getHeight()};
            });
            check(sort[0] == 0 && sort[1] == 0, "<mod-widgets> 가 GT Sort 를 왼쪽 위에 놓아야 이 시험이 뜻이 있다: " + java.util.Arrays.toString(sort));
            int[] far = ctx.computeOnClient(mc -> new int[] {6, mc.gui.screen().height - 6});
            int[] onSort = {sort[0] + sort[2] / 2, sort[1] + sort[3] / 2};
            check(ctx.computeOnClient(mc -> !UiContainerScreen.class.cast(mc.gui.screen()).getChildAt(far[0], far[1]).isPresent()
                    && doc(mc).hitTest(far[0], far[1]) != null && "mw".equals(doc(mc).hitTest(far[0], far[1]).id())),
                    "누를 자리가 <mod-widgets> 의 빈 자리여야 이 시험이 뜻이 있다");
            check(ctx.computeOnClient(mc -> !doc(mc).pressTargetAt(far[0], far[1], 0) && doc(mc).pressTargetAt(onSort[0], onSort[1], 0)),
                    "<mod-widgets> 는 놓인 위젯 위에서만 누름 대상이어야 한다");
            diamondInChest0(ctx, world);
            clickAt(ctx, slotCenter(ctx, 0), MOUSE_BUTTON_LEFT);
            waitUntil(ctx, mc -> mc.player.containerMenu.getCarried().is(Items.DIAMOND), "상자 0번의 다이아몬드를 집어야 한다: " + state(ctx));
            clickAt(ctx, far, MOUSE_BUTTON_LEFT);
            waitUntil(ctx, mc -> mc.player.containerMenu.getCarried().isEmpty(), "<mod-widgets> 의 빈 자리를 누르면 든 아이템이 떨어져야 한다: " + state(ctx));
            checkDiamondDropped(ctx, world);
            waitUntil(ctx, mc -> "1".equals(doc(mc).query("#downs").attr("text")), "문서도 그 누름의 pointerdown 을 받아야 한다: " + ctx.computeOnClient(mc -> doc(mc).query("#downs").attr("text")));
            int before = sortPresses.get();
            clickAt(ctx, onSort, MOUSE_BUTTON_LEFT);
            check(sortPresses.get() == before + 1, "<mod-widgets> 에 놓인 GT Sort 는 여전히 한 번 눌려야 한다: " + (sortPresses.get() - before));
            closeSynced(ctx, world);
            world.getServer().runCommand("kill @e[type=item]");
        } finally {
            sortOn = false;
        }
    }

    private static Object narratorOf(UiDocument d) {
        try {
            var f = UiDocument.class.getDeclaredField("narrator");
            f.setAccessible(true);
            return f.get(d);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** 호스트에 "GT Mod" 단추를 붙이는 모드 흉내(Fabric {@code AFTER_INIT}). 켠 동안만 붙인다. */
    private static volatile boolean modOn;
    private static boolean modRegistered;
    private static final java.util.concurrent.atomic.AtomicInteger modPresses = new java.util.concurrent.atomic.AtomicInteger();
    /** UIML 단추와 모드 단추가 함께 차지하는 자리 {x, y, w, h}. */
    private static final int[] MOD_BOX = {2, 40, 40, 20};

    /**
     * 4.6: 호스트에 붙은 모드 위젯(문서 위에 그려진다)이 그 아래의 UIML 단추보다 먼저 클릭을 받는다(바닐라처럼 자식이 먼저).
     * 전에는 문서가 먼저 물어 UIML 단추가 가져가고 모드 단추는 눌리지 않았다.
     */
    private void modButtonOverUimlButton(ClientGameTestContext ctx, TestSingleplayerContext world) {
        if (!modRegistered) {
            modRegistered = true;
            net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
                if (!modOn || !(screen instanceof UiContainerScreen)) return;
                net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(screen).add(net.minecraft.client.gui.components.Button.builder(
                        Component.literal("GT Mod"), b -> modPresses.incrementAndGet()).bounds(MOD_BOX[0], MOD_BOX[1], MOD_BOX[2], MOD_BOX[3]).build());
            });
        }
        modOn = true;
        try {
            world.getServer().runCommand("clear @a");
            reopenWith(ctx, world, gridChest("""
                      <label id="uclicks" text="-" style="position: fixed; left: 2px; top: 2px"/>
                      <button id="ub" text="U" style="position: fixed; left: %dpx; top: %dpx; width: %dpx; height: %dpx"/>
                      <script><![CDATA[
                        let n = 0;
                        const out = document.getElementById('uclicks');
                        out.setAttribute('text', '0');
                        document.getElementById('ub').addEventListener('click', () => out.setAttribute('text', String(++n)));
                      ]]></script>
                    """.formatted(MOD_BOX[0], MOD_BOX[1], MOD_BOX[2], MOD_BOX[3])));
            waitUntil(ctx, mc -> "0".equals(doc(mc).query("#uclicks").attr("text")), "스크립트가 돌아야 한다");
            int[] at = {MOD_BOX[0] + MOD_BOX[2] / 2, MOD_BOX[1] + MOD_BOX[3] / 2};
            check(ctx.computeOnClient(mc -> {
                var ub = doc(mc).query("#ub");
                return at[0] >= ub.x() && at[0] < ub.x() + ub.width() && at[1] >= ub.y() && at[1] < ub.y() + ub.height()
                        && UiContainerScreen.class.cast(mc.gui.screen()).getChildAt(at[0], at[1]).isPresent();
            }), "UIML 단추와 호스트의 모드 단추가 같은 자리에 있어야 이 시험이 뜻이 있다");
            int before = modPresses.get();
            clickAt(ctx, at, MOUSE_BUTTON_LEFT);
            ctx.waitTicks(3);
            check(modPresses.get() == before + 1, "위에 그려진 모드 단추가 클릭을 받아야 한다: " + (modPresses.get() - before));
            check("0".equals(ctx.computeOnClient(mc -> doc(mc).query("#uclicks").attr("text"))), "그 아래의 UIML 단추는 돌지 않아야 한다: "
                    + ctx.computeOnClient(mc -> doc(mc).query("#uclicks").attr("text")));
            closeSynced(ctx, world);
        } finally {
            modOn = false;
        }
    }

    // ---- 개발 도구(screen-replace-plan 6.2·6.3, 9.6) ----

    private static UiContainerScreen host(Minecraft mc) { return mc.gui.screen() instanceof UiContainerScreen c ? c : null; }

    private static boolean panelOpen(Minecraft mc) { return host(mc) != null && host(mc).errorPanelOpen(); }

    /**
     * 6.3: 개발 오류 화면이 열린 동안 패널 아래의 슬롯은 호버가 아니고(강조·바닐라 아이템 툴팁 없음) 문서의 {@code :hover} 도 바뀌지 않는다.
     * 패널의 파일:줄을 누르면 {@code GameBridge.reveal} 에 닿는다. 전에는 실제 마우스가 패널 아래로 가 {@code hoveredSlot} 이 바뀌고
     * 미룬 아이템 툴팁이 패널 위에 그려졌고, 링크는 이어져 있지 않아 아무것도 하지 않았다.
     */
    private void errorPanelBlocksHover(ClientGameTestContext ctx, TestSingleplayerContext world) {
        config(Map.of("errors.overlay", "\"on\""));
        java.util.concurrent.atomic.AtomicReference<dev.magyul.betteruiux.core.diag.SourcePos> revealed = new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.atomic.AtomicReference<String> revealedId = new java.util.concurrent.atomic.AtomicReference<>();
        dev.magyul.betteruiux.mc26.bridge.GameBridge.revealHook = (loc, pos) -> {
            revealedId.set(loc == null ? null : loc.id());
            revealed.set(pos);
        };
        try {
            world.getServer().runCommand("clear @a");
            reopenWith(ctx, world, gridChest("""
                      <style>#h { width: 20px; } #h:hover { width: 40px; }</style>
                      <panel id="h" style="position: fixed; left: 2px; top: 2px; height: 12px; background: #444"/>
                      <button id="boom" text="B" style="position: fixed; left: 2px; top: 30px; width: 20px; height: 12px"/>
                      <label id="ready" text="-" style="position: fixed; left: 2px; top: 50px"/>
                      <script><![CDATA[
                        document.getElementById('boom').addEventListener('click', () => { throw new Error('gt boom'); });
                        document.getElementById('ready').setAttribute('text', 'ready');
                      ]]></script>
                    """));
            waitUntil(ctx, mc -> "ready".equals(doc(mc).query("#ready").attr("text")), "스크립트가 돌아야 한다");
            diamondInChest0(ctx, world);
            int[] h = center(ctx, "#h");
            hover(ctx, h);
            waitUntil(ctx, mc -> doc(mc).query("#h").width() == 40, "패널이 없으면 #h 의 :hover 가 그려져야 이 시험이 뜻이 있다");
            int[] slot0 = slotCenter(ctx, 0);
            hover(ctx, slot0);
            waitUntil(ctx, mc -> hoveredSlot(mc) == mc.player.containerMenu.getSlot(0), "패널이 없으면 0번 칸이 호버여야 이 시험이 뜻이 있다");
            check(!ctx.computeOnClient(ContainerPlacementClientGameTest::panelOpen), "오류가 나기 전에는 패널이 없다");

            clickAt(ctx, center(ctx, "#boom"), MOUSE_BUTTON_LEFT);
            waitUntil(ctx, ContainerPlacementClientGameTest::panelOpen, "스크립트 오류로 오류 화면이 열려야 한다");
            hover(ctx, slot0);
            ctx.waitTicks(2);
            int tipsBefore = ctx.computeOnClient(mc -> host(mc).vanillaTooltipCalls());
            ctx.waitTicks(3);
            check(ctx.computeOnClient(mc -> hoveredSlot(mc) == null), "오류 화면 아래의 슬롯은 호버가 아니어야 한다: " + ctx.computeOnClient(mc -> String.valueOf(hoveredSlot(mc))));
            check(ctx.computeOnClient(mc -> host(mc).vanillaTooltipCalls()) == tipsBefore, "오류 화면 아래에서 바닐라 아이템 툴팁이 뜨면 안 된다");
            ctx.takeScreenshot("container-error-panel-over-slots");
            hover(ctx, h);
            ctx.waitTicks(5);
            check(ctx.computeOnClient(mc -> doc(mc).query("#h").width()) == 20, "오류 화면 아래 문서의 :hover 가 바뀌면 안 된다: width="
                    + ctx.computeOnClient(mc -> doc(mc).query("#h").width()));

            int[] link = ctx.computeOnClient(mc -> host(mc).errorPanelLinkArea());
            check(link[2] > 0 && link[3] > 0, "오류 화면에 파일:줄 줄이 보여야 한다: " + java.util.Arrays.toString(link));
            clickAt(ctx, new int[] {link[0] + Math.min(link[2] / 2, 8), link[1] + link[3] / 2}, MOUSE_BUTTON_LEFT);
            ctx.waitTicks(2);
            check(revealed.get() != null, "파일:줄을 누르면 GameBridge.reveal 에 닿아야 한다");
            String uiId = ctx.computeOnClient(mc -> host(mc).uiId());
            check(uiId.equals(revealedId.get()), "reveal 은 이 문서의 위치로 가야 한다: " + revealedId.get() + " want " + uiId);
            check(ctx.computeOnClient(ContainerPlacementClientGameTest::panelOpen), "링크를 눌러도 패널은 열려 있다");

            ctx.getInput().pressKey(KEY_ESCAPE);                                     // 첫 Esc 는 패널을 닫는다
            waitUntil(ctx, mc -> !panelOpen(mc) && host(mc) != null, "Esc 로 패널을 닫고 상자는 남아야 한다");
            hover(ctx, slot0);
            waitUntil(ctx, mc -> hoveredSlot(mc) == mc.player.containerMenu.getSlot(0), "패널을 닫으면 슬롯 호버가 돌아와야 한다");
            ctx.runOnClient(mc -> doc(mc).blur());                                   // 누른 #boom 의 포커스: 다음 Esc 가 화면을 닫게
            closeSynced(ctx, world);
        } finally {
            dev.magyul.betteruiux.mc26.bridge.GameBridge.revealHook = null;
            config(Map.of("errors.overlay", "\"auto\""));
        }
    }

    /**
     * 4.4: 개발 오류 화면이 입력을 막는 동안 IME 조합은 글자처럼 막는다. 포커스를 받으면 오류를 내는 입력 칸으로 패널을 열어, 캐럿이 있는 칸에
     * 포커스가 남은 채 조합이 오게 한다: 호스트가 삼키고(true) 조합창을 두지 않아야 한다. 이미 조합창이 캐럿에 있는 칸(#u)에서 나중에(input 처리기)
     * 패널이 열리면, 다음 조합 이벤트가 그 조합창을 지워야 한다.
     */
    private void errorPanelSwallowsPreedit(ClientGameTestContext ctx, TestSingleplayerContext world) {
        config(Map.of("errors.overlay", "\"on\""));
        try {
            world.getServer().runCommand("clear @a");
            reopenWith(ctx, world, gridChest("""
                      <textfield id="t" style="position: fixed; left: 2px; top: 2px; width: 60px"/>
                      <textfield id="u" style="position: fixed; left: 70px; top: 2px; width: 60px"/>
                      <label id="ready" text="-" style="position: fixed; left: 2px; top: 30px"/>
                      <script><![CDATA[
                        document.getElementById('t').addEventListener('focus', () => { throw new Error('gt preedit boom'); });
                        document.getElementById('u').addEventListener('input', () => { throw new Error('gt preedit later boom'); });
                        document.getElementById('ready').setAttribute('text', 'ready');
                      ]]></script>
                    """));
            waitUntil(ctx, mc -> "ready".equals(doc(mc).query("#ready").attr("text")), "스크립트가 돌아야 한다");
            check(!ctx.computeOnClient(ContainerPlacementClientGameTest::panelOpen), "오류가 나기 전에는 패널이 없다");
            clickAt(ctx, center(ctx, "#t"), MOUSE_BUTTON_LEFT);
            waitUntil(ctx, ContainerPlacementClientGameTest::panelOpen, "#t 의 focus 처리기 오류로 오류 화면이 열려야 한다");
            check(ctx.computeOnClient(mc -> doc(mc).caretScreen() != null), "#t 에 포커스와 캐럿이 남아야 이 시험이 뜻이 있다");
            var hangul = new net.minecraft.client.input.PreeditEvent("ㅎ", 1, java.util.List.of("ㅎ"), 0);
            check(ctx.computeOnClient(mc -> mc.gui.screen().preeditUpdated(hangul)), "오류 화면이 막는 동안 조합은 호스트가 삼켜야 한다");
            ctx.waitTicks(2);
            check(ctx.computeOnClient(mc -> hostPreedit(mc) == null), "오류 화면 아래 입력 칸에 조합창을 두면 안 된다");

            ctx.getInput().pressKey(KEY_ESCAPE);                                     // 첫 Esc 는 패널을 닫는다
            waitUntil(ctx, mc -> !panelOpen(mc) && host(mc) != null, "Esc 로 패널을 닫고 상자는 남아야 한다");

            // 조합창이 이미 캐럿에 있을 때 오류 화면이 열리면 다음 조합 이벤트가 그 조합창을 지운다(삼키기만 하고 남기면 패널을 닫은 뒤 옛 조합이 다시 보인다)
            clickAt(ctx, center(ctx, "#u"), MOUSE_BUTTON_LEFT);
            check("u".equals(ctx.computeOnClient(mc -> doc(mc).focusedElement() == null ? null : doc(mc).focusedElement().id())), "#u 를 누르면 포커스를 받아야 한다");
            check(ctx.computeOnClient(mc -> mc.gui.screen().preeditUpdated(hangul)), "#u 의 조합은 호스트가 받아야 한다");
            ctx.waitTicks(2);
            check(ctx.computeOnClient(mc -> hostPreedit(mc) == hangul), "패널 전에 #u 의 조합이 호스트에 남아야 이 시험이 뜻이 있다");
            ctx.getInput().typeChar('a');                                            // #u 의 input 처리기 오류로 패널이 다시 열린다
            waitUntil(ctx, ContainerPlacementClientGameTest::panelOpen, "#u 의 input 처리기 오류로 오류 화면이 열려야 한다");
            check(ctx.computeOnClient(mc -> doc(mc).caretScreen() != null && hostPreedit(mc) == hangul), "패널이 열려도 캐럿과 옛 조합이 남아야 이 시험이 뜻이 있다");
            check(ctx.computeOnClient(mc -> mc.gui.screen().preeditUpdated(hangul)), "오류 화면이 막는 동안 다음 조합도 호스트가 삼켜야 한다");
            check(ctx.computeOnClient(mc -> hostPreedit(mc) == null), "오류 화면이 막는 동안 받은 조합 이벤트는 캐럿에 남은 조합창을 지워야 한다");

            ctx.getInput().pressKey(KEY_ESCAPE);
            waitUntil(ctx, mc -> !panelOpen(mc) && host(mc) != null, "Esc 로 패널을 닫고 상자는 남아야 한다");
            ctx.runOnClient(mc -> doc(mc).blur());
            closeSynced(ctx, world);
        } finally {
            config(Map.of("errors.overlay", "\"auto\""));
        }
    }

    /**
     * 6.2: 폴더 팩의 상자 문서를 고쳐 저장하면 열린 상자가 같은 호스트·같은 메뉴·같은 containerId 에서 새 문서로 바뀐다(서버는 모른다).
     * 깨진 XML 은 옛 문서를 두고 오류 화면을 열고, 고쳐 저장하면 패널이 닫힌다. 1대1 에서 옮긴 배치로 바뀌면 슬롯도 새 자리로 간다.
     * 하위 화면에 갔다 와도 감시가 이어지고, 옮긴 배치에서 다시 1대1 로 바뀌면 슬롯이 바닐라 자리로 돌아간다.
     * 전에는 컨테이너 화면에 감시자가 없어 아무 일도 없었다.
     */
    private void hotReloadSameHost(ClientGameTestContext ctx, TestSingleplayerContext world) {
        config(Map.of("errors.overlay", "\"on\"", "hotReload.enabled", "true"));
        try {
            world.getServer().runCommand("clear @a");
            Path file = packs.resolve("gt_cont/chest.uiml");
            reopenWith(ctx, world, "<screen vanilla-slots=\"true\" use=\"none\"><label id=\"v\" text=\"v1\"/></screen>");
            Object host = ctx.computeOnClient(mc -> mc.gui.screen());
            Object menu = ctx.computeOnClient(mc -> mc.player.containerMenu);
            int containerId = ctx.computeOnClient(mc -> mc.player.containerMenu.containerId);
            java.util.function.Predicate<Minecraft> same = mc -> mc.gui.screen() == host && mc.player.containerMenu == menu && mc.player.containerMenu.containerId == containerId;
            int[][] home = ctx.computeOnClient(mc -> positions(mc.player.containerMenu));   // 1대1 이라 바닐라 자리

            write(file, "<screen vanilla-slots=\"true\" use=\"none\"><label id=\"v\" text=\"v2\"/></screen>");
            waitUntil(ctx, mc -> doc(mc) != null && doc(mc).query("#v") != null && "v2".equals(doc(mc).query("#v").attr("text")),
                    "저장하면 열린 상자가 다시 읽혀야 한다");
            check(ctx.computeOnClient(same::test), "다시 읽어도 같은 호스트·메뉴·containerId 여야 한다: " + state(ctx));
            check(world.getServer().computeOnServer(server -> {
                var p = server.getPlayerList().getPlayers().get(0);
                return p.containerMenu != p.inventoryMenu && p.containerMenu.containerId == containerId;
            }), "서버의 상자도 열린 채여야 한다");
            check(!ctx.computeOnClient(ContainerPlacementClientGameTest::panelOpen), "성공한 다시 읽기는 오류 화면을 열지 않는다");

            write(file, "<screen vanilla-slots=\"true\" use=\"none\">\n  <label id=\"v\" text=\"v3\">\n</screen>\n");
            waitUntil(ctx, mc -> panelOpen(mc) && host(mc).loadError() != null, "깨진 XML 을 저장하면 오류 화면이 열려야 한다");
            check("v2".equals(ctx.computeOnClient(mc -> doc(mc).query("#v").attr("text"))), "깨진 XML 이면 옛 문서를 그대로 보여야 한다");
            check(ctx.computeOnClient(same::test), "실패한 다시 읽기도 같은 호스트·메뉴여야 한다");

            // 고쳐 저장한다: 이번에는 옮긴 배치(0번 칸이 #g 의 첫 칸으로)
            write(file, """
                    <screen>
                      <label id="v" text="v4" style="position: fixed; left: 2px; top: 2px"/>
                      <column id="area" container-area="true" anchor="center">
                        <item-grid id="g" from="0" count="27" columns="9"/>
                        <item-grid from="27" count="36" columns="9"/>
                      </column>
                    </screen>
                    """);
            waitUntil(ctx, mc -> "v4".equals(doc(mc).query("#v").attr("text")) && !panelOpen(mc) && host(mc).loadError() == null,
                    "고쳐 저장하면 새 문서가 보이고 오류 화면이 닫혀야 한다");
            check(ctx.computeOnClient(same::test), "고친 뒤에도 같은 호스트·메뉴여야 한다");
            ctx.waitTicks(2);
            String placed = ctx.computeOnClient(mc -> {
                var c = host(mc);
                var g = c.document().query("#g");
                int[] o = UiContainerScreen.origin(c);
                var s0 = c.getMenu().getSlot(0);
                return o[0] + s0.x == g.x() + 1 && o[1] + s0.y == g.y() + 1 ? "" : (o[0] + s0.x) + "," + (o[1] + s0.y) + " want " + (g.x() + 1) + "," + (g.y() + 1);
            });
            check(placed.isEmpty(), "다시 읽은 옮긴 배치가 0번 칸을 #g 의 첫 칸에 놓아야 한다: " + placed);

            // 하위 화면에 갔다 온다: removed 가 감시자를 닫으므로 돌아올 때 init 이 다시 시작해야 한다(code-issues 8.5-5 의 함정)
            write(packs.resolve("gt_cont/panel.uiml"), "<screen><label text=\"panel\"/></screen>");
            ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.UiOpener.openChild("packs:gt_cont/panel", mc.gui.screen()));
            waitUntil(ctx, mc -> mc.gui.screen() instanceof dev.magyul.betteruiux.mc26.screen.UiScreen u && "packs:gt_cont/panel".equals(u.uiId()), "하위 화면이 열려야 한다");
            ctx.getInput().pressKey(KEY_ESCAPE);
            waitUntil(ctx, same, "하위 화면의 Esc 는 같은 상자 호스트로 돌아와야 한다");
            ctx.waitTicks(2);

            // 돌아온 뒤 다시 1대1 로 저장한다: 슬롯이 바닐라 자리로 돌아가고 옮기기 전 자리(HOME)가 비어야 한다
            write(file, "<screen vanilla-slots=\"true\" use=\"none\"><label id=\"v\" text=\"v5\"/></screen>");
            waitUntil(ctx, mc -> doc(mc) != null && "v5".equals(doc(mc).query("#v").attr("text")),
                    "하위 화면에서 돌아온 뒤에도 저장하면 다시 읽혀야 한다(감시자를 다시 시작한다)");
            check(ctx.computeOnClient(same::test), "1대1 로 되돌려도 같은 호스트·메뉴여야 한다");
            ctx.waitTicks(2);
            String back = ctx.computeOnClient(mc -> diff(home, positions(mc.player.containerMenu)));
            check(back.isEmpty(), "옮긴 배치에서 1대1 로 다시 읽으면 슬롯이 바닐라 자리여야 한다:" + back);
            check(ctx.computeOnClient(mc -> mc.player.containerMenu.slots.stream().noneMatch(UiContainerScreen::homeHas)), "1대1 로 되돌리면 옮기기 전 자리(HOME)에 이 메뉴의 슬롯이 남지 않아야 한다");
            closeSynced(ctx, world);
        } finally {
            config(Map.of("errors.overlay", "\"auto\""));
        }
    }

    /**
     * 6.2(F7d1): 레시피 책 검색을 누른 1대1 인벤토리를 옮긴 배치로 다시 읽으면 책에 준 포커스가 풀린다. 옮긴 배치에서는 책을 그리지도 보내지도
     * 않는데, 전에는 호스트의 포커스 자식이 원래 화면 안에서 여전히 보이는 책이라 {@code super.keyPressed} 가 키를 숨은 검색 칸에 보내 E 가 닫히지 않았다.
     */
    private void hotReloadDropsRecipeBookFocus(ClientGameTestContext ctx, TestSingleplayerContext world) {
        config(Map.of("hotReload.enabled", "true"));
        write(packs.resolve("gt_cont/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:container/generic_9x3\": \"chest.uiml\","
                + " \"minecraft:inventory\": \"hr_inv.uiml\"}}");
        Path file = packs.resolve("gt_cont/hr_inv.uiml");
        write(file, "<screen vanilla-slots=\"true\" use=\"none\"><label id=\"v\" text=\"one\" style=\"position: fixed; left: 2px; top: 2px\"/></screen>");
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        ctx.runOnClient(mc -> mc.player.getRecipeBook().setOpen(net.minecraft.world.inventory.RecipeBookType.CRAFTING, true));
        try {
            openInventory(ctx);
            waitUntil(ctx, mc -> searchBox(mc) != null, "레시피 책이 열려 있어야 이 시험이 뜻이 있다");
            Object host = ctx.computeOnClient(mc -> mc.gui.screen());
            int[] search = ctx.computeOnClient(mc -> new int[] {searchBox(mc).getX() + searchBox(mc).getWidth() / 2, searchBox(mc).getY() + searchBox(mc).getHeight() / 2});
            clickAt(ctx, search, MOUSE_BUTTON_LEFT);
            check(ctx.computeOnClient(mc -> host(mc).getFocused() instanceof net.minecraft.client.gui.screens.recipebook.RecipeBookComponent<?> && searchBox(mc).isFocused()),
                    "레시피 검색을 누르면 책이 호스트의 포커스를 받아야 이 시험이 뜻이 있다");

            write(file, """
                    <screen>
                      <label id="v" text="moved" style="position: fixed; left: 2px; top: 2px"/>
                      <column container-area="true" anchor="center"><item-grid from="9" count="36" columns="9"/></column>
                    </screen>
                    """);
            waitUntil(ctx, mc -> doc(mc) != null && "moved".equals(doc(mc).query("#v").attr("text")), "저장하면 인벤토리가 옮긴 배치로 다시 읽혀야 한다");
            check(ctx.computeOnClient(mc -> mc.gui.screen() == host), "다시 읽어도 같은 호스트여야 한다");
            check(ctx.computeOnClient(mc -> !(host(mc).getFocused() instanceof net.minecraft.client.gui.screens.recipebook.RecipeBookComponent<?>)),
                    "옮긴 배치로 바뀌면 그리지 않는 레시피 책의 포커스가 풀려야 한다");
            typeKey(ctx, InputConstants.KEY_E, 'e');
            waitUntil(ctx, mc -> mc.gui.screen() == null, "옮긴 배치에서 E 는 인벤토리를 닫아야 한다(숨은 레시피 검색이 삼키면 안 된다)");
        } finally {
            ctx.runOnClient(mc -> {
                mc.player.getRecipeBook().setOpen(net.minecraft.world.inventory.RecipeBookType.CRAFTING, false);
                if (mc.gui.screen() != null) mc.player.closeContainer();
            });
            write(packs.resolve("gt_cont/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:container/generic_9x3\": \"chest.uiml\"}}");
            ctx.runOnClient(mc -> UiApi.reloadPacks());
        }
    }

    /** 켠 동안 모드의 열림 훅이 본 {@code #g} 의 칸 수("문서 id=칸 수", 칸 해석기가 그 메뉴로 자른 값). 리스너는 지울 수 없어 한 번만 붙인다. */
    private static volatile java.util.List<String> openedCells;
    private static boolean openedRegistered;

    /**
     * 계획 8.2·code-issues 8.14-7(F8b1 고침): 다시 불러온 컨테이너 문서도 첫 배치부터 그 메뉴의 번호를 쓴다. 9x6 상자(90칸)의 {@code count="54"} 는
     * 자르지 않고, {@code count="{menu.size - 54}"} 격자는 다시 불러온 바로 그 배치에서 36칸이라 핫바 칸이 그 위에 놓인다. 모드의 열림 훅에서도
     * (처음 열 때·다시 불러올 때) 칸 해석기가 그 메뉴를 쓴다. 전에는 새 문서를 메뉴에 적기 전에 배치해 {@code player.inventoryMenu}(46칸)로
     * 잘라 거짓 경고(grid_clamped)를 남기고, 첫 배치의 격자가 0x0 이라 그 프레임에 슬롯을 놓지 못했다.
     */
    private void hotReloadKeepsMenuNumbering(ClientGameTestContext ctx, TestSingleplayerContext world) {
        if (!openedRegistered) {
            openedRegistered = true;
            UiApi.onDocumentOpened((id, d) -> {
                java.util.List<String> seen = openedCells;
                if (seen != null && id.endsWith("chest6") && d.query("#g") != null) {
                    seen.add(id + "=" + dev.magyul.betteruiux.mc26.widget.ContainerWidgets.cells(d.query("#g")).cells().count());
                }
            });
        }
        write(packs.resolve("gt_cont/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:container/generic_9x3\": \"chest.uiml\","
                + " \"minecraft:container/generic_9x6\": \"chest6.uiml\"}}");
        write(packs.resolve("gt_cont/chest6.uiml"), """
                <screen>
                  <column container-area="true" anchor="center">
                    <item-grid id="g" from="0" count="54"/>
                    <item-grid id="c" from="54" count="{menu.size - 54}"/>
                  </column>
                </screen>
                """);
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        openedCells = new java.util.concurrent.CopyOnWriteArrayList<>();
        try {
            openChest6(ctx, world, false);
            check(ctx.computeOnClient(mc -> runtimeWarnings(doc(mc)).isEmpty()), "처음 연 9x6 상자 문서에 경고가 없어야 이 시험이 뜻이 있다: " + ctx.computeOnClient(mc -> runtimeWarnings(doc(mc))));
            String bad = ctx.computeOnClient(mc -> {
                var c = host(mc);
                UiDocument old = c.document();
                c.reloadNow();
                UiDocument d = c.document();
                StringBuilder out = new StringBuilder();
                if (d == old) return " not reloaded: " + c.loadError();
                // 다시 불러온 첫 배치 그대로 본다(다음 프레임의 다시 배치 전)
                var cont = d.query("#c");
                if (cont.width() != 9 * 18 || cont.height() != 4 * 18) out.append(" #c ").append(cont.width()).append('x').append(cont.height()).append(" want 162x72");
                int[] o = UiContainerScreen.origin(c);
                var s54 = c.getMenu().getSlot(HOTBAR0);
                if (o[0] + s54.x != cont.x() + 1 || o[1] + s54.y != cont.y() + 1) out.append(" slot54 at ").append(o[0] + s54.x).append(',').append(o[1] + s54.y)
                        .append(" want ").append(cont.x() + 1).append(',').append(cont.y() + 1);
                if (!runtimeWarnings(d).isEmpty()) out.append(" warnings ").append(runtimeWarnings(d));
                return out.toString();
            });
            check(bad.isEmpty(), "다시 불러온 컨테이너 문서는 첫 배치부터 그 메뉴의 번호와 {menu.*} 를 써야 한다:" + bad);
            ctx.waitTicks(3);
            check(ctx.computeOnClient(mc -> runtimeWarnings(doc(mc)).isEmpty()), "다시 불러온 뒤에도 경고가 없어야 한다: " + ctx.computeOnClient(mc -> runtimeWarnings(doc(mc))));
            java.util.List<String> seen = java.util.List.copyOf(openedCells);
            check(seen.size() == 2 && seen.stream().allMatch(s -> s.endsWith("=54")), "열림 훅에서도 칸 해석기가 그 메뉴(90칸)를 써 #g 가 54칸이어야 한다(처음 열 때·다시 불러올 때): " + seen);
            closeSynced(ctx, world);
        } finally {
            openedCells = null;
            write(packs.resolve("gt_cont/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:container/generic_9x3\": \"chest.uiml\"}}");
            ctx.runOnClient(mc -> UiApi.reloadPacks());
        }
    }

    /**
     * 6.4 2단계(F10e-4): 대체된 상자에서 F8 은 제자리 편집기를 연다. 편집하는 동안 슬롯은 눌리지 않고(다이아몬드를 집지 않는다), F8 을 다시 누르면 같은
     * 화면·같은 상자 메뉴로 돌아온다. 편집기를 끈 설정에서는 꺼짐 안내(두 자리 채움)만 하고 상자는 열려 있다.
     */
    private void f8Hint(ClientGameTestContext ctx, TestSingleplayerContext world) {
        String before = UiConfig.load(base.resolve("config.toml")).get("editor.enabled");
        try {
            config(Map.of("editor.enabled", "true", "hotReload.enabled", "true"));
            world.getServer().runCommand("clear @a");
            world.getServer().runCommand("give @a minecraft:diamond 3");
            ctx.waitFor(mc -> mc.player.getInventory().countItem(Items.DIAMOND) == 3);
            reopenWith(ctx, world, "<screen vanilla-slots=\"true\" use=\"none\"><label id=\"v\" text=\"f8\"/></screen>");
            Object host = ctx.computeOnClient(mc -> mc.gui.screen());
            Object menu = ctx.computeOnClient(mc -> mc.player.containerMenu);
            ctx.getInput().pressKey(InputConstants.KEY_F8);
            waitUntil(ctx, mc -> ((UiContainerScreen) mc.gui.screen()).editor() != null, "F8 은 대체된 상자에서 편집기를 열어야 한다: " + lastChat(ctx));
            clickAt(ctx, slotCenter(ctx, HOTBAR0), MOUSE_BUTTON_LEFT);
            ctx.waitTicks(3);
            check(ctx.computeOnClient(mc -> mc.player.containerMenu.getCarried().isEmpty()), "편집하는 동안 슬롯은 눌리지 않는다");
            ctx.getInput().pressKey(InputConstants.KEY_F8);
            waitUntil(ctx, mc -> mc.gui.screen() == host && ((UiContainerScreen) mc.gui.screen()).editor() == null, "F8 을 다시 누르면 편집기를 닫는다");
            check(ctx.computeOnClient(mc -> mc.player.containerMenu == menu), "편집기를 닫아도 같은 상자 메뉴다: " + state(ctx));
            clickAt(ctx, slotCenter(ctx, HOTBAR0), MOUSE_BUTTON_LEFT);
            waitUntil(ctx, mc -> mc.player.containerMenu.getCarried().is(Items.DIAMOND), "편집기를 닫으면 슬롯이 다시 눌린다: " + state(ctx));
            clickAt(ctx, slotCenter(ctx, HOTBAR0), MOUSE_BUTTON_LEFT);
            waitUntil(ctx, mc -> mc.player.containerMenu.getCarried().isEmpty(), "든 다이아몬드를 내려놓는다");
            closeSynced(ctx, world);

            config(Map.of("editor.enabled", "false"));
            openChest(ctx, world);
            ctx.getInput().pressKey(InputConstants.KEY_F8);
            ctx.waitTicks(2);
            String said = lastChat(ctx);
            check(said.contains(dev.magyul.betteruiux.mc26.UiOpener.editorDisabled()), "에디터가 꺼져 있으면 꺼짐 안내: " + said);
            check(said.contains("config/better-uiux/config.toml") && said.contains("[editor] enabled = true") && !said.contains("%"),
                    "꺼짐 안내의 두 자리가 채워져야 한다: " + said);
            check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiContainerScreen && ((UiContainerScreen) mc.gui.screen()).editor() == null), "꺼짐 안내 뒤에도 상자가 열려 있어야 한다");
            closeSynced(ctx, world);
        } finally {
            config(Map.of("editor.enabled", before == null ? "false" : before, "errors.overlay", "\"auto\""));
        }
    }

    // ---- 배경·효과·칸 맞춤·레시피 책 단추(screen-replace-plan 5.6·5.15, 9.5) ----

    /**
     * 5.6(code-issues 8.5-34): 1대1 컨테이너 문서의 {@code <screen use="vanilla">} 가 원래 화면의 배경(GUI 텍스처)을 그 자리에 그리고 세계는 한 번만 어둡게 한다.
     * {@code vanilla-paint="extractBackground" vanilla-paint-layer="below"} 도 같은 GUI 화소를 낸다. 전에는 둘 다 무시돼 GUI 자리에 어두운 세계만 보였다.
     * 양조기도 바닐라와 같고 경고가 없다. 자유 배치의 {@code use="vanilla"} 는 한 번 경고한다.
     */
    private void useVanillaBackground(ClientGameTestContext ctx, TestSingleplayerContext world) {
        write(packs.resolve("gt_cont/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:container/generic_9x3\": \"chest.uiml\","
                + " \"minecraft:container/brewing_stand\": \"brew.uiml\"}}");
        write(packs.resolve("gt_cont/brew.uiml"), "<screen vanilla-slots=\"true\" use=\"vanilla\"/>");
        world.getServer().runCommand("clear @a");
        try {
            reopenWith(ctx, world, "<screen vanilla-slots=\"true\" use=\"vanilla\"/>");
            hover(ctx, new int[] {1, 1});                                       // 슬롯 호버·툴팁이 없게
            check(ctx.computeOnClient(mc -> doc(mc).warnings()).isEmpty(), "use=vanilla 1대1 상자에 경고가 없어야 한다: " + ctx.computeOnClient(mc -> doc(mc).warnings()));
            var ours = shot(ctx, "container-use-vanilla");
            closeSynced(ctx, world);
            reopenWith(ctx, world, "<screen vanilla-slots=\"true\" use=\"none\"><stack class=\"gui\" vanilla=\"screen\" vanilla-paint=\"extractBackground\" vanilla-paint-layer=\"below\"/></screen>");
            check(ctx.computeOnClient(mc -> doc(mc).warnings()).isEmpty(), "vanilla-paint-layer=below 상자에 경고가 없어야 한다: " + ctx.computeOnClient(mc -> doc(mc).warnings()));
            var below = shot(ctx, "container-use-vanilla-below");
            closeSynced(ctx, world);

            int[] gui = new int[4];
            var vanilla = vanillaShot(ctx, world, (id, inv, p) -> ChestMenu.threeRows(id, inv), "container-vanilla-chest", gui);
            String bad = diffPixels(ctx, ours, vanilla, gui, true) + diffPixels(ctx, below, vanilla, gui, false);
            check(bad.isEmpty(), "use=vanilla·below 상자의 GUI 화소가 바닐라와 같아야 한다:" + bad);

            world.getServer().runOnServer(server -> server.getPlayerList().getPlayers().get(0).openMenu(new SimpleMenuProvider(
                    (id, inv, p) -> new net.minecraft.world.inventory.BrewingStandMenu(id, inv), Component.literal("GT Brew"))));
            waitUntil(ctx, mc -> mc.gui.screen() instanceof UiContainerScreen c && "minecraft:container/brewing_stand".equals(c.replacedScreenId()), "양조기가 gt_cont 문서로 대체돼야 한다");
            waitUntil(ctx, mc -> !doc(mc).layoutPending(), "배치가 반영돼야 한다");
            check(ctx.computeOnClient(mc -> doc(mc).warnings()).isEmpty(), "use=vanilla 양조기에 경고가 없어야 한다: " + ctx.computeOnClient(mc -> doc(mc).warnings()));
            var brew = shot(ctx, "container-use-vanilla-brewing");
            closeSynced(ctx, world);
            var vanillaBrew = vanillaShot(ctx, world, (id, inv, p) -> new net.minecraft.world.inventory.BrewingStandMenu(id, inv), "container-vanilla-brewing", gui);
            bad = diffPixels(ctx, brew, vanillaBrew, gui, true);
            check(bad.isEmpty(), "use=vanilla 양조기의 화소가 바닐라와 같아야 한다:" + bad);

            reopenWith(ctx, world, "<screen use=\"vanilla\"><column container-area=\"true\" anchor=\"center\"><item-grid from=\"0\" count=\"63\" columns=\"9\"/></column></screen>");
            String needs = dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.doc.use_vanilla_needs_vanilla_slots");
            waitUntil(ctx, mc -> doc(mc).warnings().contains(needs), "자유 배치의 use=vanilla 는 vanilla-slots 가 필요하다고 경고해야 한다");
            closeSynced(ctx, world);
        } finally {
            write(packs.resolve("gt_cont/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:container/generic_9x3\": \"chest.uiml\"}}");
            ctx.runOnClient(mc -> UiApi.reloadPacks());
        }
    }

    /**
     * code-issues 8.14-8: 1대1 인벤토리의 {@code use="vanilla"} 는 원래 화면의 배경(GUI 텍스처와 플레이어 모델)을 그리는데, 그 모델은 원래 화면이
     * 자기 {@code extractRenderState} 에서 적는 {@code xMouse/yMouse} 를 본다. 그림자 화면은 그것이 돌지 않아 값이 0 으로 남아 모델이 왼쪽 위만 봤다.
     * 이제 그리기 전에 이 프레임의 마우스를 적는다. {@code vanilla-paint="extractBackground"} 로 그 배경을 그려도 같다.
     */
    private void useVanillaInventoryModelFollowsMouse(ClientGameTestContext ctx) {
        // vanilla-paint="extractBackground" 도 같은 원래 배경을 그린다: 전에는 use=vanilla 일 때만 마우스를 적어 이 길의 모델은 왼쪽 위를 봤다
        String[][] docs = {
                {"<screen vanilla-slots=\"true\" use=\"vanilla\"/>", "container-use-vanilla-inventory-model"},
                {"<screen vanilla-slots=\"true\" use=\"none\"><stack vanilla=\"screen\" vanilla-paint=\"extractBackground\" vanilla-paint-layer=\"below\"/></screen>",
                        "container-paint-inventory-model"}};
        try {
            for (String[] one : docs) {
                write(packs.resolve("gt_cont/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:container/generic_9x3\": \"chest.uiml\","
                        + " \"minecraft:inventory\": \"inv_vanilla.uiml\"}}");
                write(packs.resolve("gt_cont/inv_vanilla.uiml"), one[0]);
                ctx.runOnClient(mc -> UiApi.reloadPacks());
                openInventory(ctx);
                int[] at = ctx.computeOnClient(mc -> new int[] {mc.gui.screen().width - 20, 15});   // 모델의 오른쪽 위
                hover(ctx, at);
                ctx.waitTicks(3);
                float[] seen = ctx.computeOnClient(mc -> {
                    var original = ((UiContainerScreen) mc.gui.screen()).shadow().original;
                    try {
                        var fx = net.minecraft.client.gui.screens.inventory.InventoryScreen.class.getDeclaredField("xMouse");
                        var fy = net.minecraft.client.gui.screens.inventory.InventoryScreen.class.getDeclaredField("yMouse");
                        fx.setAccessible(true);
                        fy.setAccessible(true);
                        return new float[] {fx.getFloat(original), fy.getFloat(original)};
                    } catch (ReflectiveOperationException e) {
                        throw new AssertionError(e);
                    }
                });
                check(seen[0] == at[0] && seen[1] == at[1], one[0] + " 인벤토리의 모델이 마우스(" + at[0] + "," + at[1] + ")를 봐야 한다: " + seen[0] + "," + seen[1]);
                check(ctx.computeOnClient(mc -> doc(mc).warnings()).isEmpty(), one[0] + " 1대1 인벤토리에 경고가 없어야 한다: " + ctx.computeOnClient(mc -> doc(mc).warnings()));
                ctx.takeScreenshot(one[1]);
                ctx.getInput().pressKey(KEY_ESCAPE);
                ctx.waitFor(mc -> mc.gui.screen() == null);
            }
        } finally {
            write(packs.resolve("gt_cont/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:container/generic_9x3\": \"chest.uiml\"}}");
            ctx.runOnClient(mc -> UiApi.reloadPacks());
        }
    }

    /** 화면 대체를 잠시 끄고 이 메뉴를 바닐라 화면으로 열어 스크린샷을 읽는다. {@code gui} 에 그 GUI 영역 {left, top, w, h} 를 담는다. */
    private java.awt.image.BufferedImage vanillaShot(ClientGameTestContext ctx, TestSingleplayerContext world, net.minecraft.world.inventory.MenuConstructor menu,
                                                     String name, int[] gui) {
        config(Map.of("screens.packs", "\"\""));
        try {
            world.getServer().runOnServer(server -> server.getPlayerList().getPlayers().get(0).openMenu(new SimpleMenuProvider(menu, Component.literal("GT Vanilla"))));
            waitUntil(ctx, mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> s && !(s instanceof UiContainerScreen),
                    "대체를 끄면 바닐라 컨테이너 화면이 열려야 한다");
            hover(ctx, new int[] {1, 1});
            int[] g = ctx.computeOnClient(mc -> {
                var s = (net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) mc.gui.screen();
                int[] o = UiContainerScreen.origin(s);
                try {
                    var iw = net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class.getDeclaredField("imageWidth");
                    var ih = net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class.getDeclaredField("imageHeight");
                    iw.setAccessible(true);
                    ih.setAccessible(true);
                    return new int[] {o[0], o[1], iw.getInt(s), ih.getInt(s)};
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
            });
            System.arraycopy(g, 0, gui, 0, 4);
            var img = shot(ctx, name);
            closeSynced(ctx, world);
            return img;
        } finally {
            config(Map.of("screens.packs", "\"packs:gt_cont\""));
            ctx.runOnClient(mc -> UiApi.reloadPacks());
        }
    }

    /**
     * 두 스크린샷의 GUI 안쪽 점(네 모서리 안, 첫 칸 둘레; 글자가 없는 곳)을 비교한다. {@code world} 면 GUI 밖 세계의 점(왼쪽 아래)도 비교한다:
     * 어둡게가 한 번이어야 같다(조금 다를 수 있어 채널마다 6 까지 봐준다). 다른 점을 적어 돌려준다.
     */
    private static String diffPixels(ClientGameTestContext ctx, java.awt.image.BufferedImage a, java.awt.image.BufferedImage b, int[] gui, boolean world) {
        int l = gui[0], t = gui[1], w = gui[2], h = gui[3];
        int[][] points = {{l + 3, t + 3}, {l + w - 4, t + 3}, {l + 3, t + h - 4}, {l + w - 4, t + h - 4}, {l + 7, t + 17}, {l + 9, t + 19}, {l + w / 2, t + h - 30}};
        StringBuilder out = new StringBuilder();
        for (int[] p : points) {
            int pa = px(ctx, a, p[0], p[1]), pb = px(ctx, b, p[0], p[1]);
            if (pa != pb) out.append(String.format(" (%d,%d) %06X vs %06X", p[0], p[1], pa, pb));
        }
        if (world) {
            int gh = ctx.computeOnClient(mc -> mc.getWindow().getGuiScaledHeight());
            int pa = px(ctx, a, 2, gh - 3), pb = px(ctx, b, 2, gh - 3);
            int d = Math.max(Math.abs((pa >> 16 & 0xFF) - (pb >> 16 & 0xFF)), Math.max(Math.abs((pa >> 8 & 0xFF) - (pb >> 8 & 0xFF)), Math.abs((pa & 0xFF) - (pb & 0xFF))));
            if (d > 6) out.append(String.format(" world %06X vs %06X", pa, pb));
        }
        return out.toString();
    }

    /** 스크린샷을 찍어 읽는다. */
    private static java.awt.image.BufferedImage shot(ClientGameTestContext ctx, String name) {
        ctx.waitTicks(3);
        Path p = ctx.takeScreenshot(name);
        try {
            return javax.imageio.ImageIO.read(p.toFile());
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    /** GUI 좌표의 화소(RGB). 스크린샷의 크기에서 배율을 구한다. */
    private static int px(ClientGameTestContext ctx, java.awt.image.BufferedImage img, int gx, int gy) {
        double s = img.getWidth() / (double) ctx.computeOnClient(mc -> mc.getWindow().getGuiScaledWidth());
        int x = (int) Math.min(img.getWidth() - 1, gx * s + s / 2), y = (int) Math.min(img.getHeight() - 1, gy * s + s / 2);
        return img.getRGB(x, y) & 0xFFFFFF;
    }

    /**
     * 두 스크린샷의 HUD 첫 이로운 효과 아이콘 자리(오른쪽 위, {@code Hud.extractEffects}: x = 화면 폭 - 25, y = 1, 24x24)의 점들 중
     * 가장 큰 채널 차이. 아이콘이 한쪽에만 있으면 크다.
     */
    private static int hudEffectDiff(ClientGameTestContext ctx, java.awt.image.BufferedImage a, java.awt.image.BufferedImage b) {
        int x0 = ctx.computeOnClient(mc -> mc.getWindow().getGuiScaledWidth()) - 25, y0 = 1, max = 0;
        int[][] points = {{1, 1}, {4, 4}, {8, 8}, {12, 12}, {15, 15}, {19, 19}, {12, 6}, {6, 12}, {18, 12}, {12, 18}};
        for (int[] p : points) {
            int pa = px(ctx, a, x0 + p[0], y0 + p[1]), pb = px(ctx, b, x0 + p[0], y0 + p[1]);
            int d = Math.max(Math.abs((pa >> 16 & 0xFF) - (pb >> 16 & 0xFF)), Math.max(Math.abs((pa >> 8 & 0xFF) - (pb >> 8 & 0xFF)), Math.abs((pa & 0xFF) - (pb & 0xFF))));
            max = Math.max(max, d);
        }
        return max;
    }

    /**
     * 5.15(code-issues 8.5-41): 대체된 1대1 인벤토리는 원래 화면이 효과 목록을 그리므로 {@code showsActiveEffects()} 가 바닐라 인벤토리와 같다.
     * 전에는 늘 false 라 HUD 의 효과 아이콘이 함께 남아 효과가 두 번 보였다. 화소로도 본다: 효과가 있을 때와 없앤 뒤의 HUD 아이콘 자리가 같다.
     * 대조로 바닐라 상자(효과를 보이지 않는 화면)에서는 그 자리가 달라야 한다(HUD 가 아이콘을 그린다). 효과는 시야(FOV)·밝기를 바꾸지 않는 화염 저항이다.
     * 입자를 숨겨 준다(code-issues 8.14-15): 효과 입자가 1인칭 화면 위쪽에 가끔 떠 아이콘 자리의 화소를 흔들었다(차이 59 로 한 번씩 실패).
     */
    private void activeEffectsShownOnce(ClientGameTestContext ctx, TestSingleplayerContext world) {
        write(packs.resolve("gt_cont/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:container/generic_9x3\": \"chest.uiml\","
                + " \"minecraft:inventory\": \"eff_inv.uiml\"}}");
        write(packs.resolve("gt_cont/eff_inv.uiml"), "<screen vanilla-slots=\"true\" use=\"none\"/>");
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        fireResistanceWithoutParticles(world);
        try {
            ctx.waitFor(mc -> !mc.player.getActiveEffects().isEmpty());
            ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.screen.ScreenReplacer.openWithoutReplacing(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
            waitUntil(ctx, mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen, "바닐라 인벤토리가 열려야 한다");
            ctx.waitTicks(2);
            boolean vanilla = ctx.computeOnClient(mc -> mc.gui.screen().showsActiveEffects());
            ctx.getInput().pressKey(KEY_ESCAPE);
            ctx.waitFor(mc -> mc.gui.screen() == null);
            check(vanilla, "기본 시험 창에서 바닐라 인벤토리는 효과를 보여야 이 시험이 뜻이 있다");
            openInventory(ctx);
            hover(ctx, new int[] {1, 1});
            boolean ours = ctx.computeOnClient(mc -> mc.gui.screen().showsActiveEffects());
            var withEffect = shot(ctx, "container-effects-inventory");
            world.getServer().runCommand("effect clear @a");
            ctx.waitFor(mc -> mc.player.getActiveEffects().isEmpty());
            var without = shot(ctx, "container-effects-inventory-none");
            check(ours == vanilla, "대체된 인벤토리의 showsActiveEffects 가 바닐라와 같아야 한다(HUD 효과 아이콘을 숨긴다): " + ours);
            ctx.getInput().pressKey(KEY_ESCAPE);
            ctx.waitFor(mc -> mc.gui.screen() == null);
            serverClosed(ctx, world);

            fireResistanceWithoutParticles(world);
            ctx.waitFor(mc -> !mc.player.getActiveEffects().isEmpty());
            var chestWith = vanillaShot(ctx, world, (id, inv, p) -> ChestMenu.threeRows(id, inv), "container-effects-vanilla-chest", new int[4]);
            world.getServer().runCommand("effect clear @a");
            ctx.waitFor(mc -> mc.player.getActiveEffects().isEmpty());
            var chestWithout = vanillaShot(ctx, world, (id, inv, p) -> ChestMenu.threeRows(id, inv), "container-effects-vanilla-chest-none", new int[4]);
            int control = hudEffectDiff(ctx, chestWith, chestWithout), got = hudEffectDiff(ctx, withEffect, without);
            check(control > 40, "대조: 바닐라 상자에서는 HUD 가 효과 아이콘을 그려야 이 시험이 뜻이 있다(차이 " + control + ")");
            check(got <= 12, "대체된 인벤토리 위에 HUD 효과 아이콘이 없어야 한다(효과가 두 번 보인다, 차이 " + got + ", 대조 " + control + ")");
        } finally {
            world.getServer().runCommand("effect clear @a");
            write(packs.resolve("gt_cont/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:container/generic_9x3\": \"chest.uiml\"}}");
            ctx.runOnClient(mc -> UiApi.reloadPacks());
        }
    }

    /** 화염 저항 60초: 입자는 끄고 HUD·인벤토리 아이콘은 켠다(명령의 hideParticles 는 아이콘도 숨긴다). */
    private static void fireResistanceWithoutParticles(TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> server.getPlayerList().getPlayers().get(0).addEffect(
                new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE, 1200, 0, false, false, true)));
    }

    /**
     * 5.15(code-issues 8.5-43): 정확히 17px 인 {@code <item-slot>} 상자에서도 틀과 아이템이 맞는다: 틀은 {@code x + floorDiv(17 - 18, 2)}, 아이템은 그 + 1.
     * 전에는 둘 다 0 쪽으로 버려 같은 x 에 놓여 아이템이 틀의 어두운 테두리에 걸렸다(스크린샷의 틀 왼쪽 위가 아이템 자리였다).
     */
    private void slotBox17px(ClientGameTestContext ctx, TestSingleplayerContext world) {
        world.getServer().runCommand("clear @a");
        reopenWith(ctx, world, """
                <screen>
                  <column container-area="true" anchor="center" style="gap: 4px">
                    <item-slot id="s" slot="0" style="width: 17px; height: 17px"/>
                    <item-grid from="27" count="36" columns="9"/>
                  </column>
                </screen>
                """);
        hover(ctx, new int[] {1, 1});
        int[] at = ctx.computeOnClient(mc -> {
            var c = (UiContainerScreen) mc.gui.screen();
            var e = c.document().query("#s");
            int[] o = UiContainerScreen.origin(c);
            var s0 = c.getMenu().getSlot(0);
            return new int[] {e.x(), e.y(), e.width(), e.height(), o[0] + s0.x, o[1] + s0.y};
        });
        check(at[2] == 17 && at[3] == 17, "#s 상자가 17x17 이어야 이 시험이 뜻이 있다: " + at[2] + "x" + at[3]);
        // 아이템 자리는 고치기 전과 같다(17px 에서 둘 다 상자 시작): 틀이 1px 옮겨졌는지는 아래 화소 검사가 본다(셈은 코어 SlotBoxTest)
        check(at[4] == dev.magyul.betteruiux.core.layout.SlotBox.itemStart(at[0], 17) && at[5] == dev.magyul.betteruiux.core.layout.SlotBox.itemStart(at[1], 17),
                "17px 상자의 아이템 자리: " + at[4] + "," + at[5] + " 상자 " + at[0] + "," + at[1]);
        var img = shot(ctx, "container-slot-17px");
        int corner = px(ctx, img, at[4] - 1, at[5] - 1), inner = px(ctx, img, at[4], at[5]);
        check(corner == 0x373737 && inner == 0x8B8B8B,
                String.format("틀의 어두운 왼쪽 위는 아이템 자리 바로 바깥(%06X 여야 373737), 아이템 자리는 틀 안(%06X 여야 8B8B8B)", corner, inner));
        closeSynced(ctx, world);
    }

    /**
     * 계획 8.2·8.3(F8b1): 상자 대체 문서의 {@code numbering="inventory"}. 핫바·주 인벤토리 번호(0-35)는 같은 메뉴에서 {@code findSlot} 으로 찾은
     * 상자 메뉴의 칸(54·27)을 그 자리로 옮기고 바닐라가 그린다(위젯은 틀만). 상자 메뉴에 없는 갑옷·왼손(39·40)은 위젯이 {@code player.inventoryMenu}
     * 의 칸을 그리고(철 투구, 빈 방패 아이콘) 그 위에서 바닐라 아이템 툴팁을 건다. 경고는 없다. 전에는 이 속성이 없어 0·9·39·40 이 상자 칸을 가리켰다.
     * 컨테이너 대체 문서의 메뉴 값 바인딩({@code menu.size}·{@code menu.containerSlots}·{@code menu.rows}, 8.2-5)도 본다.
     */
    private void inventoryNumberingInChest(ClientGameTestContext ctx, TestSingleplayerContext world) {
        world.getServer().runCommand("clear @a");
        world.getServer().runCommand("give @a minecraft:diamond 3");
        world.getServer().runCommand("item replace entity @a armor.head with minecraft:iron_helmet");
        ctx.waitFor(mc -> mc.player.getInventory().countItem(Items.DIAMOND) == 3 && mc.player.inventoryMenu.getSlot(5).getItem().is(Items.IRON_HELMET));
        reopenWith(ctx, world, """
                <screen>
                  <column container-area="true" anchor="center">
                    <item-grid id="chest" from="0" count="{menu.containerSlots}" columns="{menu.rows * 3}"/>
                    <item-grid id="sz" from="-100" count="{menu.size - 62}" style="visibility: hidden"/>
                    <item-grid id="inv" numbering="inventory" from="9" count="27"/>
                    <item-grid id="hot" numbering="inventory" from="0" count="9"/>
                    <row><item-slot id="head" numbering="inventory" slot="39"/><item-slot id="off" numbering="inventory" slot="40"/></row>
                  </column>
                </screen>
                """);
        String bad = ctx.computeOnClient(mc -> {
            var c = (UiContainerScreen) mc.gui.screen();
            UiDocument d = c.document();
            int[] o = UiContainerScreen.origin(c);
            StringBuilder out = new StringBuilder();
            var hot = d.query("#hot");
            var inv = d.query("#inv");
            var s54 = c.getMenu().getSlot(HOTBAR0);
            var s27 = c.getMenu().getSlot(27);
            if (o[0] + s54.x != hot.x() + 1 || o[1] + s54.y != hot.y() + 1) out.append(" slot54 at ").append(o[0] + s54.x).append(',').append(o[1] + s54.y).append(" want hot ").append(hot.x() + 1).append(',').append(hot.y() + 1);
            if (o[0] + s27.x != inv.x() + 1 || o[1] + s27.y != inv.y() + 1) out.append(" slot27 at ").append(o[0] + s27.x).append(',').append(o[1] + s27.y).append(" want inv ").append(inv.x() + 1).append(',').append(inv.y() + 1);
            // 메뉴 값 바인딩(8.2-5): {menu.containerSlots} = 27, {menu.rows * 3} = 9 열, {menu.size - 62} = 1 칸(3줄 상자 63칸)
            var chest = d.query("#chest");
            if (chest.width() != 9 * 18 || chest.height() != 3 * 18) out.append(" chest grid ").append(chest.width()).append('x').append(chest.height());
            if (d.query("#sz").width() != 18) out.append(" menu.size grid ").append(d.query("#sz").width());
            // F10g-4: 이 상자는 이름("GT Chest")이 붙어 있다. 이름 없는 상자(번역 키 제목)는 기본 이름, customName 은 비어 있다
            String names = d.resolveText("{container.name}|{container.customName}|{menu.title}");
            if (!names.equals("GT Chest|GT Chest|GT Chest")) out.append(" container names ").append(names);
            String[] plain = UiContainerScreen.containerNames(net.minecraft.network.chat.Component.translatable("container.chest"));
            String chestName = net.minecraft.network.chat.Component.translatable("container.chest").getString();
            if (!plain[0].equals(chestName) || !plain[1].isEmpty()) out.append(" default names ").append(java.util.Arrays.toString(plain));
            var hotPainted = dev.magyul.betteruiux.mc26.widget.ContainerWidgets.painted(hot);
            if (hotPainted.length != 9 || hotPainted[0] != null) out.append(" hot cell 0 must be left to vanilla: ").append(java.util.Arrays.toString(hotPainted));
            ItemStack head = dev.magyul.betteruiux.mc26.widget.ContainerWidgets.paintedStack(d.query("#head"));
            if (head == null || !head.is(Items.IRON_HELMET)) out.append(" head=").append(head);
            var off = dev.magyul.betteruiux.mc26.widget.ContainerWidgets.painted(d.query("#off"));
            if (off.length != 1 || off[0] == null || !off[0].stack().isEmpty() || !net.minecraft.world.inventory.InventoryMenu.EMPTY_ARMOR_SLOT_SHIELD.equals(off[0].icon())) {
                out.append(" off=").append(java.util.Arrays.toString(off));
            }
            if (!runtimeWarnings(d).isEmpty()) out.append(" warnings ").append(runtimeWarnings(d));
            return out.toString();
        });
        check(bad.isEmpty(), "상자 대체의 numbering=inventory:" + bad);
        // 위젯이 그린 칸(투구) 위에서만 위젯이 툴팁을 건다. 바닐라 칸(핫바 다이아몬드)의 툴팁은 바닐라 것이다
        hover(ctx, center(ctx, "#head"));
        int before = dev.magyul.betteruiux.mc26.widget.ContainerWidgets.tooltipRequests();
        ctx.waitTicks(3);
        check(dev.magyul.betteruiux.mc26.widget.ContainerWidgets.tooltipRequests() > before, "위젯이 그린 갑옷 칸 위에서 툴팁을 걸어야 한다");
        hover(ctx, slotCenter(ctx, HOTBAR0));
        before = dev.magyul.betteruiux.mc26.widget.ContainerWidgets.tooltipRequests();
        ctx.waitTicks(3);
        check(dev.magyul.betteruiux.mc26.widget.ContainerWidgets.tooltipRequests() == before, "바닐라가 그리는 칸에서는 위젯이 툴팁을 걸지 않는다");
        // 든 아이템이 있는 동안에는 위젯 칸(투구)도 툴팁을 걸지 않는다: 바닐라 AbstractContainerScreen 도 드는 동안 슬롯 툴팁을 감춘다(F8 리뷰)
        clickAt(ctx, slotCenter(ctx, HOTBAR0), MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> mc.player.containerMenu.getCarried().is(Items.DIAMOND), "핫바의 다이아몬드를 집어야 한다: " + state(ctx));
        hover(ctx, center(ctx, "#head"));
        before = dev.magyul.betteruiux.mc26.widget.ContainerWidgets.tooltipRequests();
        ctx.waitTicks(3);
        check(dev.magyul.betteruiux.mc26.widget.ContainerWidgets.tooltipRequests() == before, "아이템을 든 동안에는 위젯이 그린 갑옷 칸도 툴팁을 걸지 않는다");
        clickAt(ctx, slotCenter(ctx, HOTBAR0), MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> mc.player.containerMenu.getCarried().isEmpty() && mc.player.containerMenu.getSlot(HOTBAR0).getItem().is(Items.DIAMOND),
                "다이아몬드를 되돌려 놓아야 한다: " + state(ctx));
        closeSynced(ctx, world);
    }

    /**
     * 5.15(code-issues 8.5-45): 자유 배치 인벤토리 문서가 내장 문서처럼 레시피 책 단추({@code vanilla="type:ImageButton"})를 이으면 요소를 숨기고 한 번 안내한다.
     * 단추 자리를 눌러도 레시피 책 설정이 바뀌지 않는다. 전에는 보이지 않는 책을 토글해 서버에 "열림" 을 저장했고, 다음 바닐라 인벤토리가 책이 열린 채 열렸다.
     */
    private void recipeBookButtonInFreeLayout(ClientGameTestContext ctx, TestSingleplayerContext world) {
        write(packs.resolve("gt_cont/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:container/generic_9x3\": \"chest.uiml\","
                + " \"minecraft:inventory\": \"rb_inv.uiml\"}}");
        write(packs.resolve("gt_cont/rb_inv.uiml"), """
                <screen use="none">
                  <column container-area="true" style="position: fixed; left: 2px; top: 2px">
                    <item-grid id="g" from="9" count="36" columns="9"/>
                  </column>
                  <stack id="recipe-book" vanilla="type:ImageButton" vanilla-render="true"/>
                </screen>
                """);
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        var crafting = net.minecraft.world.inventory.RecipeBookType.CRAFTING;
        ctx.runOnClient(mc -> mc.player.getRecipeBook().setOpen(crafting, false));
        try {
            openInventory(ctx);
            int[] button = ctx.computeOnClient(mc -> {
                for (var w : dev.magyul.betteruiux.mc26.screen.VanillaBinding.widgets(((UiContainerScreen) mc.gui.screen()).shadow().original))
                    if (w instanceof net.minecraft.client.gui.components.ImageButton b) return new int[] {b.getX() + b.getWidth() / 2, b.getY() + b.getHeight() / 2};
                return null;
            });
            check(button != null, "원래 인벤토리에 레시피 책 단추가 있어야 이 시험이 뜻이 있다");
            clickAt(ctx, button, MOUSE_BUTTON_LEFT);
            check(!ctx.computeOnClient(mc -> mc.player.getRecipeBook().isOpen(crafting)), "숨긴 단추 자리를 눌러도 레시피 책이 열림으로 바뀌면 안 된다");
            String needs = dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.doc.recipe_book_needs_vanilla_slots", "stack");
            waitUntil(ctx, mc -> doc(mc).warnings().contains(needs), "자유 배치의 레시피 책 단추는 vanilla-slots 가 필요하다고 안내해야 한다");
            check(ctx.computeOnClient(mc -> !doc(mc).shown(doc(mc).query("#recipe-book"))), "자유 배치의 레시피 책 단추 요소는 숨겨져야 한다");
            ctx.getInput().pressKey(KEY_ESCAPE);
            ctx.waitFor(mc -> mc.gui.screen() == null);
            ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.screen.ScreenReplacer.openWithoutReplacing(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
            waitUntil(ctx, mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen, "바닐라 인벤토리가 열려야 한다");
            ctx.waitTicks(2);
            check(!ctx.computeOnClient(mc -> mc.player.getRecipeBook().isOpen(crafting)), "다음 바닐라 인벤토리도 책이 닫힌 채여야 한다");
            ctx.getInput().pressKey(KEY_ESCAPE);
            ctx.waitFor(mc -> mc.gui.screen() == null);
        } finally {
            ctx.runOnClient(mc -> mc.player.getRecipeBook().setOpen(crafting, false));
            write(packs.resolve("gt_cont/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:container/generic_9x3\": \"chest.uiml\"}}");
            ctx.runOnClient(mc -> UiApi.reloadPacks());
        }
    }

    /**
     * 5.15(code-issues 8.5-42): 레시피 책이 보이는 1대1 인벤토리에서도 호스트가 프레임마다 한 번 {@code ScreenHooks.foreground} 를 부른다
     * (NeoForge 는 여기서 {@code ScreenEvent.Render.Foreground} 를 게시한다, Fabric 구현은 아무것도 안 한다). 전에는 레시피 책 분기가 바닐라 순서를
     * 다시 짜면서 빠뜨려 슬롯 덮개를 그리는 모드가 아무것도 못 그렸다. 시험은 지금 구현을 감싸 센다(이벤트 게시 자체는 NeoForge 실행 확인 몫).
     */
    private void recipeBookForegroundHook(ClientGameTestContext ctx, TestSingleplayerContext world) {
        write(packs.resolve("gt_cont/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:container/generic_9x3\": \"chest.uiml\","
                + " \"minecraft:inventory\": \"fg_inv.uiml\"}}");
        write(packs.resolve("gt_cont/fg_inv.uiml"), "<screen vanilla-slots=\"true\" use=\"none\"/>");
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        ctx.runOnClient(mc -> mc.player.getRecipeBook().setOpen(net.minecraft.world.inventory.RecipeBookType.CRAFTING, true));
        dev.magyul.betteruiux.mc26.screen.ScreenHooks.Impl old;
        try {
            var f = dev.magyul.betteruiux.mc26.screen.ScreenHooks.class.getDeclaredField("impl");
            f.setAccessible(true);
            old = (dev.magyul.betteruiux.mc26.screen.ScreenHooks.Impl) f.get(null);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        int[] counts = new int[2];                                          // {호스트의 foreground, 원래 화면의 afterExtract}: 렌더 스레드에서만 쓰고 읽는다
        dev.magyul.betteruiux.mc26.screen.ScreenHooks.install(new dev.magyul.betteruiux.mc26.screen.ScreenHooks.Impl() {
            @Override public void afterExtract(net.minecraft.client.gui.screens.Screen s, net.minecraft.client.gui.GuiGraphicsExtractor g, int mx, int my, float d) {
                if (Minecraft.getInstance().gui.screen() instanceof UiContainerScreen c && c.shadow() != null && s == c.shadow().original) counts[1]++;
                old.afterExtract(s, g, mx, my, d);
            }

            @Override public void foreground(net.minecraft.client.gui.screens.Screen s, net.minecraft.client.gui.GuiGraphicsExtractor g, int mx, int my, float d) {
                if (s instanceof UiContainerScreen && s == Minecraft.getInstance().gui.screen()) counts[0]++;
                old.foreground(s, g, mx, my, d);
            }

            @Override public void beforeTick(net.minecraft.client.gui.screens.Screen s) { old.beforeTick(s); }

            @Override public void afterTick(net.minecraft.client.gui.screens.Screen s) { old.afterTick(s); }

            @Override public void removed(net.minecraft.client.gui.screens.Screen s) { old.removed(s); }

            @Override public String modOf(Class<?> type) { return old.modOf(type); }
        });
        try {
            openInventory(ctx);
            waitUntil(ctx, mc -> searchBox(mc) != null, "레시피 책이 열려 있어야 이 시험이 뜻이 있다");
            ctx.runOnClient(mc -> { counts[0] = 0; counts[1] = 0; });
            ctx.waitTicks(10);
            int[] got = ctx.computeOnClient(mc -> counts.clone());
            check(got[1] > 0, "원래 화면의 afterExtract 가 불려야 이 시험이 뜻이 있다: " + got[1]);
            check(got[0] == got[1], "레시피 책 분기도 프레임마다 한 번 foreground 를 불러야 한다(NeoForge Render.Foreground): foreground " + got[0] + ", 프레임 " + got[1]);
            ctx.getInput().pressKey(KEY_ESCAPE);
            ctx.waitFor(mc -> mc.gui.screen() == null);
        } finally {
            dev.magyul.betteruiux.mc26.screen.ScreenHooks.install(old);
            ctx.runOnClient(mc -> {
                mc.player.getRecipeBook().setOpen(net.minecraft.world.inventory.RecipeBookType.CRAFTING, false);
                if (mc.gui.screen() != null) mc.player.closeContainer();
            });
            write(packs.resolve("gt_cont/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:container/generic_9x3\": \"chest.uiml\"}}");
            ctx.runOnClient(mc -> UiApi.reloadPacks());
        }
    }

    /** 채팅의 가장 새 메시지(없으면 빈 글). */
    @SuppressWarnings("unchecked")
    private static String lastChat(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> {
            try {
                var f = net.minecraft.client.gui.components.ChatComponent.class.getDeclaredField("allMessages");
                f.setAccessible(true);
                var all = (java.util.List<net.minecraft.client.multiplayer.chat.GuiMessage>) f.get(mc.gui.hud.getChat());
                return all.isEmpty() ? "" : all.get(0).content().getString();
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    /** Esc 로 닫고 서버도 상자를 닫을 때까지 기다린다: 닫기 패킷이 다음 openMenu 뒤에 처리되면 새 상자가 서버에서 닫힌다. */
    private static void closeSynced(ClientGameTestContext ctx, TestSingleplayerContext world) {
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
        serverClosed(ctx, world);
    }

    private static void serverClosed(ClientGameTestContext ctx, TestSingleplayerContext world) {
        for (int i = 0; i < 100; i++) {
            if (world.getServer().computeOnServer(server -> {
                var p = server.getPlayerList().getPlayers().get(0);
                return p.containerMenu == p.inventoryMenu;
            })) return;
            ctx.waitTick();
        }
        throw new AssertionError("서버가 상자를 닫아야 한다");
    }

    /** 흙 5 가 핫바 첫 칸에, 돌 3 이 둘째 칸에 그대로이고 버린 것이 없다. */
    private static void checkHotbarKept(ClientGameTestContext ctx, TestSingleplayerContext world, String what) {
        ctx.waitTicks(3);
        boolean kept = ctx.computeOnClient(mc -> {
            var m = mc.player.containerMenu;
            return m.getSlot(HOTBAR0).getItem().is(Items.DIRT) && m.getSlot(HOTBAR0).getItem().getCount() == 5
                    && m.getSlot(HOTBAR0 + 1).getItem().is(Items.STONE) && m.getSlot(HOTBAR0 + 1).getItem().getCount() == 3;
        });
        check(kept, what + "가 핫바를 바꾸면 안 된다: " + state(ctx) + " slot55=" + ctx.computeOnClient(mc -> mc.player.containerMenu.getSlot(HOTBAR0 + 1).getItem()));
        check(droppedNear(world) == 0, what + "가 아이템을 버리면 안 된다(ItemEntity " + droppedNear(world) + "개)");
    }

    /** 키를 누른 채 글자를 보내고 뗀다(실제 입력의 순서: keyPressed → charTyped → keyReleased). {@code typeChars} 만으로는 keyPressed 가 돌지 않는다. */
    private static void typeKey(ClientGameTestContext ctx, int key, char c) {
        ctx.getInput().holdKey(key);
        ctx.getInput().typeChar(c);
        ctx.getInput().releaseKey(key);
        ctx.waitTick();
    }

    private static void hover(ClientGameTestContext ctx, int[] at) {
        double gs = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        ctx.getInput().setCursorPos(at[0] * gs, at[1] * gs);
        ctx.waitTicks(2);
    }

    /** 지금 문서 요소의 가운데. */
    private static int[] center(ClientGameTestContext ctx, String selector) {
        return ctx.computeOnClient(mc -> {
            var e = doc(mc).query(selector);
            return new int[] {e.x() + e.width() / 2, e.y() + e.height() / 2};
        });
    }

    private static net.minecraft.client.gui.components.EditBox editBox(Minecraft mc) {
        return mc.gui.screen() instanceof UiContainerScreen c && c.shadow().original instanceof GtEditScreen g ? g.box : null;
    }

    private static double number(Minecraft mc) {
        try {
            return Double.parseDouble(String.valueOf(doc(mc).query("#n").attr("value")).trim());
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    /** 1대1 인벤토리의 원래 화면이 가진 레시피 책 검색 칸(없으면 null). */
    private static net.minecraft.client.gui.components.EditBox searchBox(Minecraft mc) {
        if (!(mc.gui.screen() instanceof UiContainerScreen c)) return null;
        try {
            var f = net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen.class.getDeclaredField("recipeBookComponent");
            f.setAccessible(true);
            Object book = f.get(c.shadow().original);
            if (!(book instanceof net.minecraft.client.gui.screens.recipebook.RecipeBookComponent<?> rb) || !rb.isVisible()) return null;
            var s = net.minecraft.client.gui.screens.recipebook.RecipeBookComponent.class.getDeclaredField("searchBox");
            s.setAccessible(true);
            return (net.minecraft.client.gui.components.EditBox) s.get(rb);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static boolean textInputEnabled(Minecraft mc) { return (Boolean) textInputField(mc, "textInputEnabled"); }

    private static Object textInputOwner(Minecraft mc) { return textInputField(mc, "owner"); }

    private static Object textInputField(Minecraft mc, String name) {
        try {
            var f = com.mojang.blaze3d.platform.TextInputManager.class.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(mc.textInputManager());
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    // ---- 도우미 ----

    private void openChest(ClientGameTestContext ctx, TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> server.getPlayerList().getPlayers().get(0).openMenu(new SimpleMenuProvider(
                (id, inv, p) -> ChestMenu.threeRows(id, inv), Component.literal("GT Chest"))));
        waitUntil(ctx, mc -> mc.gui.screen() instanceof UiContainerScreen c && "minecraft:container/generic_9x3".equals(c.replacedScreenId()), "상자가 gt_cont 문서로 대체돼야 한다");
        waitUntil(ctx, mc -> doc(mc) != null && !doc(mc).layoutPending() && !doc(mc).scriptBusy(), "배치가 반영돼야 한다");
        ctx.waitTicks(2);
    }

    /** 플레이어 둘레(4칸)의 떨어진 아이템 수. */
    private static int droppedNear(TestSingleplayerContext world) {
        return world.getServer().computeOnServer(server -> {
            var p = server.getPlayerList().getPlayers().get(0);
            return p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(4)).size();
        });
    }

    private static String state(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> {
            var m = mc.player.containerMenu;
            ItemStack c = m.getCarried();
            return "carried=" + c + " slot54=" + (m.slots.size() > HOTBAR0 ? m.getSlot(HOTBAR0).getItem() : "-") + " slot0=" + m.getSlot(0).getItem() + " menu=" + m.getClass().getSimpleName()
                    + " screen=" + (mc.gui.screen() == null ? "null" : mc.gui.screen().getClass().getSimpleName());
        });
    }

    /** 인벤토리 메뉴의 36-38번(핫바 앞 세 칸)과 든 아이템. */
    private static String churnState(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> {
            var m = mc.player.containerMenu;
            return "carried=" + m.getCarried() + " 36=" + m.getSlot(36).getItem() + " 37=" + m.getSlot(37).getItem() + " 38=" + m.getSlot(38).getItem()
                    + " screen=" + (mc.gui.screen() == null ? "null" : mc.gui.screen().getClass().getSimpleName());
        });
    }

    /** 메뉴 슬롯의 화면 좌표(가운데). */
    private static int[] slotCenter(ClientGameTestContext ctx, int index) {
        return ctx.computeOnClient(mc -> {
            var screen = (net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) mc.gui.screen();
            var slot = screen.getMenu().getSlot(index);
            int[] origin = UiContainerScreen.origin(screen);
            return new int[] {origin[0] + slot.x + 8, origin[1] + slot.y + 8};
        });
    }

    private static void clickAt(ClientGameTestContext ctx, int[] at, int button) {
        double gs = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        ctx.getInput().setCursorPos(at[0] * gs, at[1] * gs);
        ctx.waitTicks(2);
        ctx.getInput().pressMouse(button);
        ctx.waitTicks(3);
    }

    private static UiDocument doc(Minecraft mc) { return mc.gui.screen() instanceof dev.magyul.betteruiux.mc26.screen.UiHostScreen h ? h.document() : null; }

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
