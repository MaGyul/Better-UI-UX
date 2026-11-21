package dev.magyul.betteruiux.fabric.test;

import static com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE;
import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;
import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT;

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
            hoverUnderDomChurn(ctx);
        } finally {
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
     * 칸 자리가 밀리지 않는다. 상자 대체 문서와 일반 팩 화면 둘 다 본다.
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
            if (huge.height() > 4 * 18 || huge.width() > 64 * 18) out.append(" huge ").append(huge.width()).append('x').append(huge.height());
            var last = c.getMenu().getSlot(c.getMenu().slots.size() - 1);
            if (last.x < -1000) out.append(" last slot offscreen");
            if (d.warnings().stream().noneMatch(w -> w.contains("item-grid"))) out.append(" no clamp warning: ").append(d.warnings());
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
            return g.height() <= 4 * 18 && g.width() <= 64 * 18 ? "" : "g " + g.width() + "x" + g.height();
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

        // 숨긴 container-area 는 무시한다
        reopenWith(ctx, world, "<screen><column id=\"a\" container-area=\"true\" anchor=\"center\"><item-grid from=\"0\" count=\"63\"/></column>"
                + "<stack container-area=\"true\" style=\"display: none\"/></screen>");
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
        withDoc(ctx, d -> {
            ((dev.magyul.betteruiux.core.doc.BuiltinWidgets.Scroll) d.findById("sc").widget).setScrollY(18);
            d.requestRelayout();
        });
        ctx.waitTicks(3);
        String scrolled = ctx.computeOnClient(mc -> {
            var c = (UiContainerScreen) mc.gui.screen();
            int[] o = UiContainerScreen.origin(c);
            var s9 = c.getMenu().getSlot(9);
            StringBuilder out = new StringBuilder();
            if (c.getMenu().getSlot(0).y != -10_000) out.append(" 0 not offscreen");
            if (o[1] + s9.y != top + 1) out.append(" 9 at y ").append(o[1] + s9.y).append(" want ").append(top + 1);
            return out.toString();
        });
        check(scrolled.isEmpty(), "한 줄 스크롤하면 둘째 줄이 놓이고 첫 줄이 화면 밖이어야 한다:" + scrolled);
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
     */
    private void hoverUnderDomChurn(ClientGameTestContext ctx) {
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

    private void reopenWith(ClientGameTestContext ctx, TestSingleplayerContext world, String chestUiml) {
        write(packs.resolve("gt_cont/chest.uiml"), chestUiml);
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        openChest(ctx, world);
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
            return "carried=" + c + " slot54=" + m.getSlot(HOTBAR0).getItem() + " slot0=" + m.getSlot(0).getItem() + " menu=" + m.getClass().getSimpleName()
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

    private static UiDocument doc(Minecraft mc) { return mc.gui.screen() instanceof UiContainerScreen c ? c.document() : null; }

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
