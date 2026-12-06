package dev.magyul.betteruiux.fabric.test;

import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;
import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT;

import com.mojang.blaze3d.platform.InputConstants;
import dev.magyul.betteruiux.core.diag.UiDiagnostic;
import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.layout.SlotCells;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.UiOpener;
import dev.magyul.betteruiux.mc26.hud.HudManager;
import dev.magyul.betteruiux.mc26.screen.UiHostScreen;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import dev.magyul.betteruiux.mc26.widget.ContainerWidgets;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 컨테이너 대체 밖의 {@code <item-slot>}·{@code <item-grid>}(screen-replace-plan 8 의 1단계, 8.11): 팩 화면·HUD 에서 위젯이 플레이어 자신의
 * 인벤토리({@code player.inventoryMenu})를 읽어 실제 스택·빈 칸 아이콘·바닐라 툴팁을 그리고, {@code numbering="inventory"} 를 받고, 값을 번호 체계로
 * 자른다(code-issues 8.14-7). 컨테이너 대체 화면 안의 {@code numbering="inventory"} 는 {@code ContainerPlacementClientGameTest}. 팩 {@code gt_inv} 를
 * 실행 중에 쓴다. 클릭(2단계)은 없다.
 */
@SuppressWarnings("UnstableApiUsage")
public class InventoryWidgetsClientGameTest implements FabricClientGameTest {
    private static final String HUD_ID = "packs:gt_inv/hud";
    private Path base, packs;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        base = FabricLoader.getInstance().getConfigDir().resolve("better-uiux");
        packs = FabricLoader.getInstance().getGameDir().resolve("uiuxpacks");
        write(packs.resolve("gt_inv/manifest.json"), "{\"format\": 1}");
        write(packs.resolve("gt_inv/limits.uiml"), """
                <screen>
                  <column>
                    <item-slot id="neg" slot="-1"/>
                    <item-slot id="big" slot="99"/>
                    <item-grid id="huge" count="2000000000"/>
                    <item-slot id="i41" numbering="inventory" slot="41"/>
                  </column>
                </screen>
                """);
        // 메뉴 번호(m*)와 플레이어 인벤토리 번호(i*)가 같은 칸을 가리킨다. 드롭다운은 맨 아래에 둔다(펼친 목록이 칸을 덮지 않게)
        write(packs.resolve("gt_inv/display.uiml"), """
                <screen>
                  <column anchor="center">
                    <row>
                      <item-slot id="m36" slot="36"/><item-slot id="i0" numbering="inventory" slot="0"/>
                      <item-slot id="i39" numbering="inventory" slot="39"/><item-slot id="m5" slot="5"/>
                      <item-slot id="i40" numbering="inventory" slot="40"/><item-slot id="m45" slot="45"/>
                      <item-slot id="chest" numbering="inventory" slot="38"/>
                      <item-slot id="quiet" numbering="inventory" slot="0" tooltip=""/>
                    </row>
                    <item-grid id="hot" numbering="inventory" from="0" count="9"/>
                    <item-slot id="wide" numbering="inventory" slot="0" width="120"/>
                    <select id="sel" width="80" options="a,b,c" value="a"/>
                  </column>
                </screen>
                """);
        // F10g-3: 게임 메뉴가 아니라 문서의 목록으로 채우는 칸(Java 가 doc.set 으로 준다)
        write(packs.resolve("gt_inv/data.uiml"), """
                <screen>
                  <column anchor="center" gap="4">
                    <item-grid id="shop" items="{shop.items}" count="4" columns="4"/>
                    <item-slot id="one" items="{shop.items}" slot="2"/>
                  </column>
                </screen>
                """);
        // F11e(D36, D37): 데이터 칸끼리 문서의 가상 커서로 집고 놓기. #bag 은 pickup="true", #script 는 스크립트가 e.setItem/e.setCarried 로 바꾼다
        write(packs.resolve("gt_inv/pickup.uiml"), """
                <screen>
                  <script>
                    document.data.bag = [{id: 'minecraft:emerald', count: 12}, null, 'minecraft:apple', null];
                    document.data.box = ['minecraft:stone'];
                    var events = 0;
                    document.getElementById('bag').addEventListener('slotclick', function () { events++; document.data.events = events; });
                    document.getElementById('script').addEventListener('slotclick', function (e) {
                      var was = e.item; e.setItem(e.carried); e.setCarried(was);
                    });
                  </script>
                  <column anchor="center" gap="4">
                    <item-grid id="bag" items="{bag}" count="4" columns="4" pickup="true"/>
                    <item-grid id="script" items="{box}" count="1"/>
                  </column>
                </screen>
                """);
        // F10e-6(screen-replace-plan 8.6 2단계): interactive 칸만 인벤토리 클릭을 보낸다. #look 은 표시만, #craft 는 제작 칸(거절)
        write(packs.resolve("gt_inv/interactive.uiml"), """
                <screen>
                  <column anchor="center" gap="4">
                    <item-grid id="look" numbering="inventory" from="0" count="9"/>
                    <item-grid id="hot" numbering="inventory" from="0" count="9" interactive="true"/>
                    <item-slot id="craft" slot="1" interactive="true"/>
                    <item-grid id="data" items="{none}" count="1" interactive="true"/>
                  </column>
                </screen>
                """);
        write(packs.resolve("gt_inv/hud.uiml"), """
                <hud>
                  <column x="4" y="40">
                    <item-grid id="hot" numbering="inventory" from="0" count="9"/>
                    <item-slot id="sel" numbering="inventory" slot="{player.slot - 1}"/>
                    <player-model id="pm"/>
                  </column>
                </hud>
                """);
        // <player-model>: 변환 없음, 이동, 회전, 범위 밖 scale(code-issues 8.5-44), 0 으로 줄인 상자(등장 애니메이션의 시작)
        write(packs.resolve("gt_inv/models.uiml"), """
                <screen>
                  <row anchor="center" gap="4">
                    <player-model id="plain"/>
                    <player-model id="moved" style="translate: 10px 4px"/>
                    <player-model id="turned" style="rotate: 20deg"/>
                    <player-model id="big" scale="500"/>
                    <player-model id="huge" style="scale: 100"/>
                    <player-model id="zero" style="scale: 0"/>
                  </row>
                </screen>
                """);
        config(Map.of("screens.packs", "\"\"", "screens.enabled", "false"));
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        try {
            limitsWithoutWorld(ctx);
            try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
                world.getConnection().waitForChunksRender();
                prepare(ctx, world);
                stacksPainted(ctx);
                dataItems(ctx);
                pickupCells(ctx);
                tooltips(ctx);
                editorSelectionNoTooltip(ctx);
                overVanillaChest(ctx, world);
                models(ctx);
                hud(ctx, world);
                interactiveCells(ctx, world);
            }
        } finally {
            config(Map.of("hud.ids", "\"\""));
            ctx.runOnClient(mc -> {
                UiApi.reloadPacks();
                mc.gui.setScreen(new TitleScreen());
            });
        }
    }

    /**
     * 8.11-1: 월드 없이(타이틀) 값 자르기. 화면이 열려 있고, 실행 오류가 없고, 큰 격자는 {@code inventoryMenu} 크기(46칸, 9열 = 162x108)로 잘리고,
     * 문서 경고는 정확히 넷이다: slot -1, slot 99(메뉴 46칸 밖), 자른 count, 인벤토리 번호 41. 전에는 격자가 256칸이었고 칸 경고는 없었다.
     */
    private void limitsWithoutWorld(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> UiApi.open("packs:gt_inv/limits"));
        waitReady(ctx);
        ctx.waitTicks(5);
        String bad = ctx.computeOnClient(mc -> {
            if (!(mc.gui.screen() instanceof UiScreen u)) return "screen=" + mc.gui.screen();
            UiDocument d = u.document();
            StringBuilder out = new StringBuilder();
            UiElement huge = d.query("#huge");
            if (huge.width() != 162 || huge.height() != 108) out.append(" huge ").append(huge.width()).append('x').append(huge.height());
            for (var e : d.diagnostics()) if (e.diagnostic().severity() == UiDiagnostic.Severity.ERROR) out.append(" error ").append(e.diagnostic().message());
            Set<String> want = Set.of(
                    I18n.tr("better_uiux.doc.slot_not_in_menu", "item-slot", -1L, 46),
                    I18n.tr("better_uiux.doc.slot_not_in_menu", "item-slot", 99L, 46),
                    I18n.tr("better_uiux.widget.grid_clamped", 2000000000, 9, 46, SlotCells.MAX_COLUMNS),
                    I18n.tr("better_uiux.doc.slot_not_in_inventory", "item-slot", 41L));
            List<String> got = d.warnings();
            if (!Set.copyOf(got).equals(want) || got.size() != want.size()) out.append(" warnings ").append(got).append(" want ").append(want);
            for (String id : List.of("#neg", "#big", "#i41")) {
                ItemStack p = ContainerWidgets.paintedStack(d.query(id));
                if (p != null) out.append(' ').append(id).append(" painted ").append(p);
            }
            return out.toString();
        });
        check(bad.isEmpty(), "타이틀의 칸 값 자르기:" + bad);
        ctx.runOnClient(mc -> mc.gui.setScreen(new TitleScreen()));
    }

    /** 8.11-2: 다이아몬드 3개(핫바 첫 칸), 철 투구, 방패. 가슴 칸은 비워 둔다. */
    private void prepare(ClientGameTestContext ctx, TestSingleplayerContext world) {
        world.getServer().runCommand("gamemode survival @a");
        world.getServer().runCommand("clear @a");
        world.getServer().runCommand("give @a minecraft:diamond 3");
        world.getServer().runCommand("item replace entity @a armor.head with minecraft:iron_helmet");
        world.getServer().runCommand("item replace entity @a weapon.offhand with minecraft:shield");
        waitUntil(ctx, mc -> mc.player.inventoryMenu.getSlot(36).getItem().is(Items.DIAMOND) && mc.player.inventoryMenu.getSlot(5).getItem().is(Items.IRON_HELMET)
                && mc.player.inventoryMenu.getSlot(45).getItem().is(Items.SHIELD), "인벤토리 준비");
    }

    /**
     * 8.11-3: 메뉴 번호와 {@code numbering="inventory"} 가 같은 실제 스택을 그린다(다이아몬드 3 = 개수 장식과 함께, 철 투구, 방패),
     * 빈 가슴 칸은 바닐라 빈 칸 아이콘을 그린다, 문서 경고가 없다. 전에는 빈 틀만 그렸다.
     */
    private void stacksPainted(ClientGameTestContext ctx) {
        openDisplay(ctx);
        String bad = ctx.computeOnClient(mc -> {
            UiDocument d = doc(mc);
            StringBuilder out = new StringBuilder();
            expect(out, d, "#m36", Items.DIAMOND, 3);
            expect(out, d, "#i0", Items.DIAMOND, 3);
            expect(out, d, "#i39", Items.IRON_HELMET, 1);
            expect(out, d, "#m5", Items.IRON_HELMET, 1);
            expect(out, d, "#i40", Items.SHIELD, 1);
            expect(out, d, "#m45", Items.SHIELD, 1);
            var hot = ContainerWidgets.painted(d.query("#hot"));
            if (hot.length != 9 || hot[0] == null || !hot[0].stack().is(Items.DIAMOND)) out.append(" hot ").append(java.util.Arrays.toString(hot));
            var chest = ContainerWidgets.painted(d.query("#chest"));
            if (chest.length != 1 || chest[0] == null || !chest[0].stack().isEmpty() || !InventoryMenu.EMPTY_ARMOR_SLOT_CHESTPLATE.equals(chest[0].icon())) {
                out.append(" chest ").append(java.util.Arrays.toString(chest));
            }
            if (!d.warnings().isEmpty()) out.append(" warnings ").append(d.warnings());
            return out.toString();
        });
        check(bad.isEmpty(), "팩 화면의 칸이 실제 스택을 그려야 한다:" + bad);
        ctx.takeScreenshot("inv-widgets-display");
    }

    /**
     * 8.11-4: 칸 위에 커서를 두면 바닐라 아이템 툴팁을 건다(item-slot, 격자 칸). {@code tooltip=""} 칸 위와 드롭다운이 열린 동안에는 걸지 않는다.
     * 전에는 툴팁이 없었다.
     */
    private void tooltips(ClientGameTestContext ctx) {
        hover(ctx, center(ctx, "#i0"));
        int before = ContainerWidgets.tooltipRequests();
        ctx.waitTicks(3);
        check(ContainerWidgets.tooltipRequests() > before, "item-slot 위에서 툴팁을 걸어야 한다");
        int[] cell = ctx.computeOnClient(mc -> {
            UiElement g = doc(mc).query("#hot");
            return new int[] {g.x() + 9, g.y() + 9};                              // 첫 칸(다이아몬드)
        });
        hover(ctx, cell);
        before = ContainerWidgets.tooltipRequests();
        ctx.waitTicks(3);
        check(ContainerWidgets.tooltipRequests() > before, "item-grid 칸 위에서 툴팁을 걸어야 한다");
        int[] empty = ctx.computeOnClient(mc -> {
            UiElement g = doc(mc).query("#hot");
            return new int[] {g.x() + 18 * 4 + 9, g.y() + 9};                     // 빈 칸
        });
        hover(ctx, empty);
        before = ContainerWidgets.tooltipRequests();
        ctx.waitTicks(3);
        check(ContainerWidgets.tooltipRequests() == before, "빈 칸 위에서는 툴팁을 걸지 않는다");
        hover(ctx, center(ctx, "#quiet"));
        before = ContainerWidgets.tooltipRequests();
        ctx.waitTicks(3);
        check(ContainerWidgets.tooltipRequests() == before, "tooltip=\"\" 칸은 바닐라 툴팁을 끈다");
        // 넓은 <item-slot> 은 18x18 틀을 가운데 그린다: 툴팁은 요소 상자가 아니라 틀 위에서만 건다(F8 리뷰). 전에는 틀에서 50px 떨어진 곳에서도 걸었다
        int[] wideEdge = ctx.computeOnClient(mc -> {
            UiElement e = doc(mc).query("#wide");
            return new int[] {e.x() + 5, e.y() + 9, e.width()};
        });
        check(wideEdge[2] == 120, "#wide 가 120 너비여야 이 시험이 뜻이 있다: " + wideEdge[2]);
        hover(ctx, wideEdge);
        before = ContainerWidgets.tooltipRequests();
        ctx.waitTicks(3);
        check(ContainerWidgets.tooltipRequests() == before, "넓은 item-slot 의 틀 밖(요소 상자 안)에서는 툴팁을 걸지 않는다");
        hover(ctx, center(ctx, "#wide"));
        before = ContainerWidgets.tooltipRequests();
        ctx.waitTicks(3);
        check(ContainerWidgets.tooltipRequests() > before, "넓은 item-slot 의 가운데 틀 위에서는 툴팁을 건다");
        // 드롭다운을 펼치면 칸 위여도 걸지 않는다
        int[] sel = center(ctx, "#sel");
        hover(ctx, sel);
        ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> doc(mc).capturesPointer()), "드롭다운이 펼쳐져야 한다");
        hover(ctx, center(ctx, "#i0"));
        before = ContainerWidgets.tooltipRequests();
        ctx.waitTicks(3);
        check(ContainerWidgets.tooltipRequests() == before, "드롭다운이 열린 동안에는 툴팁을 걸지 않는다");
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(2);
    }

    /**
     * 8.11-4(F8b1): F8 편집기에서 칸을 고르고 :hover 상태 미리보기를 켜도 툴팁을 걸지 않는다. 편집기는 고른 요소에 호버를 강제하고({@code forcePseudo})
     * 마우스를 -1 로 넘기므로 {@code tooltipAllowed} 의 마우스 검사만 막는다. 미리보기의 칸은 실제 스택(다이아몬드)을 그린다.
     */
    private void editorSelectionNoTooltip(ClientGameTestContext ctx) {
        String before = UiConfig.load(base.resolve("config.toml")).get("editor.enabled");
        config(Map.of("editor.enabled", "true"));
        try {
            ctx.runOnClient(mc -> UiOpener.open("packs:gt_inv/display", base, true));
            waitUntil(ctx, mc -> mc.gui.screen() instanceof UiScreen s && s.editor() != null, "편집기가 열려야 한다");
            ctx.waitTicks(3);
            ctx.runOnClient(mc -> {
                var ed = ((UiScreen) mc.gui.screen()).editor();
                ed.select(ed.document().query("#i0").node().sourceIndex());
                try {
                    Field f = dev.magyul.betteruiux.core.edit.EditorController.class.getDeclaredField("previewState");
                    f.setAccessible(true);
                    f.setInt(ed, 1);                                                  // View → :hover 상태 미리보기
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
            });
            hover(ctx, center(ctx, "#i0"));                                           // 실제 마우스도 미리보기의 칸 쪽에(편집기는 -1 로 넘긴다)
            ctx.waitTicks(2);
            ItemStack shown = ctx.computeOnClient(mc -> ContainerWidgets.paintedStack(doc(mc).query("#i0")));
            check(shown != null && shown.is(Items.DIAMOND), "편집기 미리보기의 칸도 실제 스택을 그려야 이 시험이 뜻이 있다: " + shown);
            int requests = ContainerWidgets.tooltipRequests();
            ctx.waitTicks(3);
            check(ContainerWidgets.tooltipRequests() == requests, "편집기에서 고른(:hover 를 강제한) 칸은 툴팁을 걸지 않는다");
        } finally {
            ctx.runOnClient(mc -> mc.gui.setScreen(null));
            ctx.waitTicks(2);
            config(Map.of("editor.enabled", before == null ? "false" : before));
        }
    }

    /**
     * 8.11-5: 서버가 연 바닐라 상자 위의 자식 팩 화면도 {@code containerMenu}(상자) 가 아니라 {@code inventoryMenu} 를 읽는다.
     * 상자 메뉴의 36번은 주 인벤토리(비었다)이고 인벤토리 메뉴의 36번은 핫바 첫 칸(다이아몬드)이다.
     */
    private void overVanillaChest(ClientGameTestContext ctx, TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> server.getPlayerList().getPlayers().get(0).openMenu(new SimpleMenuProvider(
                (id, inv, p) -> ChestMenu.threeRows(id, inv), Component.literal("GT Chest"))));
        waitUntil(ctx, mc -> mc.gui.screen() instanceof ContainerScreen && mc.player.containerMenu instanceof ChestMenu, "바닐라 상자가 열려야 한다");
        ctx.runOnClient(mc -> UiOpener.openChild("packs:gt_inv/display", mc.gui.screen()));
        waitReady(ctx);
        ctx.waitTicks(3);
        String bad = ctx.computeOnClient(mc -> {
            StringBuilder out = new StringBuilder();
            if (!(mc.player.containerMenu instanceof ChestMenu)) out.append(" menu ").append(mc.player.containerMenu);
            expect(out, doc(mc), "#m36", Items.DIAMOND, 3);
            expect(out, doc(mc), "#i0", Items.DIAMOND, 3);
            return out.toString();
        });
        check(bad.isEmpty(), "상자 위의 팩 화면은 플레이어 인벤토리 메뉴를 읽어야 한다:" + bad);
        ctx.runOnClient(mc -> mc.player.closeContainer());
        waitUntil(ctx, mc -> mc.gui.screen() == null && mc.player.containerMenu == mc.player.inventoryMenu, "상자를 닫아야 한다");
        ctx.waitTicks(2);
    }

    /**
     * screen-replace-plan 5.15(code-issues 8.5-44): 팩 화면의 {@code <player-model>} 은 실제 마우스를 보고, 조상·자기 이동을 따르고(바닐라 그리기는
     * 그림 속 그림이라 pose 를 따르지 않으므로 상자를 직접 옮긴다), 회전은 그리지 않고 한 번 경고하고, {@code scale} 을 200 으로 자르고 경고한다.
     * 화면보다 커진 상자({@code style="scale: 100"})는 그리지 않고 경고한다(바닐라 PiP 가 그만한 텍스처를 만들다 멈춘다). 전에는 이동한 모델도 원래 자리에 그렸고 scale 에 상한이 없었다.
     */
    private void models(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> UiApi.open("packs:gt_inv/models"));
        waitReady(ctx);
        hover(ctx, new int[] {5, 7});
        ctx.waitTicks(3);
        String bad = ctx.computeOnClient(mc -> {
            UiDocument d = doc(mc);
            StringBuilder out = new StringBuilder();
            UiElement plain = d.query("#plain"), moved = d.query("#moved");
            var p = ContainerWidgets.paintedModel(plain);
            if (p == null || p.box().x0() != plain.x() || p.box().y0() != plain.y() || p.box().scale() != 30 || p.lookX() != 5f || p.lookY() != 7f) {
                out.append(" plain ").append(p).append(" at ").append(plain.x()).append(',').append(plain.y());
            }
            var m = ContainerWidgets.paintedModel(moved);
            if (m == null || m.box().x0() != moved.x() + 10 || m.box().y0() != moved.y() + 4 || m.box().x1() != moved.x() + moved.width() + 10) {
                out.append(" moved ").append(m).append(" at ").append(moved.x()).append(',').append(moved.y());
            }
            if (ContainerWidgets.paintedModel(d.query("#turned")) != null) out.append(" turned drawn");
            var big = ContainerWidgets.paintedModel(d.query("#big"));
            if (big == null || big.box().scale() != 200) out.append(" big ").append(big);
            // 화면보다 큰 상자는 그리지 않는다: 바닐라 PiP 가 상자 x GUI 배율 크기의 텍스처(여기선 수만 화소)를 만들다 멈춘다
            if (ContainerWidgets.paintedModel(d.query("#huge")) != null) out.append(" huge drawn");
            // scale 0 은 그리지 않지만 경고하지 않는다(F8 리뷰): 전에는 "회전·기울임·한쪽만 확대" 경고를 냈다. 아래 경고 집합이 정확히 셋이어야 한다
            if (ContainerWidgets.paintedModel(d.query("#zero")) != null) out.append(" zero drawn");
            Set<String> want = Set.of(I18n.tr("better_uiux.widget.player_model_transform"), I18n.tr("better_uiux.widget.player_model_scale", 500, 1, 200),
                    I18n.tr("better_uiux.widget.player_model_too_large"));
            if (!Set.copyOf(d.warnings()).equals(want) || d.warnings().size() != want.size()) out.append(" warnings ").append(d.warnings());
            if (out.length() > 0) for (String id : List.of("#plain", "#moved", "#turned", "#big", "#huge", "#zero")) out.append(' ').append(id).append(' ').append(d.query(id).box());
            return out.toString();
        });
        check(bad.isEmpty(), "팩 화면의 player-model:" + bad);
        ctx.takeScreenshot("inv-widgets-models");
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(2);
    }

    /**
     * 8.11-6: HUD 의 칸은 표시만 한다. 화면이 없을 때 툴팁을 걸지 않고, 진단이 없고, {@code {player.slot - 1}} 칸은 선택 칸을 따라간다.
     */
    private void hud(ClientGameTestContext ctx, TestSingleplayerContext world) {
        world.getServer().runCommand("give @a minecraft:dirt 2");                 // 핫바 둘째 칸
        waitUntil(ctx, mc -> mc.player.getInventory().getItem(1).is(Items.DIRT), "흙이 핫바 둘째 칸에 있어야 한다");
        config(Map.of("hud.ids", "\"" + HUD_ID + "\""));
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        ctx.waitTicks(5);
        ctx.getInput().pressKey(InputConstants.KEY_1);
        waitUntil(ctx, mc -> mc.player.getInventory().getSelectedSlot() == 0, "첫 칸 선택");
        ctx.waitTicks(3);
        int before = ContainerWidgets.tooltipRequests();
        String bad = ctx.computeOnClient(mc -> {
            StringBuilder out = new StringBuilder();
            UiDocument d = hudDoc();
            if (d == null) return " no hud document";
            if (mc.gui.screen() != null) out.append(" screen ").append(mc.gui.screen());
            ItemStack sel = ContainerWidgets.paintedStack(d.query("#sel"));
            if (sel == null || !sel.is(Items.DIAMOND)) out.append(" sel ").append(sel);
            var hot = ContainerWidgets.painted(d.query("#hot"));
            if (hot.length != 9 || hot[1] == null || !hot[1].stack().is(Items.DIRT)) out.append(" hot ").append(java.util.Arrays.toString(hot));
            if (!HudManager.diagnosticItems().isEmpty()) out.append(" diagnostics ").append(HudManager.diagnosticItems());
            // 마우스가 없는 HUD 의 모델은 상자 가운데를 보아 정면을 본다(전에는 -1,-1 을 넘겨 왼쪽 위를 봤다, code-issues 8.5-44)
            UiElement pm = d.query("#pm");
            var model = ContainerWidgets.paintedModel(pm);
            if (model == null || model.lookX() != pm.x() + pm.width() / 2f || model.lookY() != pm.y() + pm.height() / 2f) {
                out.append(" model ").append(model).append(" box ").append(pm.x()).append(',').append(pm.y()).append(' ').append(pm.width()).append('x').append(pm.height());
            }
            return out.toString();
        });
        check(bad.isEmpty(), "HUD 의 칸:" + bad);
        ctx.takeScreenshot("hud-player-model");
        ctx.getInput().pressKey(InputConstants.KEY_2);
        waitUntil(ctx, mc -> mc.player.getInventory().getSelectedSlot() == 1, "둘째 칸 선택");
        waitUntil(ctx, mc -> {
            ItemStack s = ContainerWidgets.paintedStack(hudDoc().query("#sel"));
            return s != null && s.is(Items.DIRT);
        }, "선택 칸을 바꾸면 {player.slot - 1} 칸이 따라가야 한다");
        check(ContainerWidgets.tooltipRequests() == before, "HUD 는 툴팁을 걸지 않는다: " + before + " -> " + ContainerWidgets.tooltipRequests());
        ctx.getInput().pressKey(InputConstants.KEY_1);
        config(Map.of("hud.ids", "\"\""));
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        ctx.waitTicks(3);
    }

    // ---- 도우미 ----

    private static void expect(StringBuilder out, UiDocument d, String id, Item item, int count) {
        ItemStack s = ContainerWidgets.paintedStack(d.query(id));
        if (s == null || !s.is(item) || s.getCount() != count) out.append(' ').append(id).append('=').append(s).append(" want ").append(count).append(' ').append(item);
    }

    /**
     * F10g-3(D32): {@code items="{바인딩}"} 칸은 목록의 원소(맵·아이템 id·null)를 그리고(이름·광택 포함), 눌린 칸은 목록 번호로 {@code SLOT_CLICK} 을 보낸다.
     * 게임 인벤토리는 바뀌지 않는다.
     */
    private void dataItems(ClientGameTestContext ctx) {
        List<Integer> clicked = new java.util.concurrent.CopyOnWriteArrayList<>();
        ctx.runOnClient(mc -> UiApi.open("packs:gt_inv/data"));
        waitReady(ctx);
        ctx.runOnClient(mc -> {
            UiDocument d = doc(mc);
            java.util.List<Object> items = new java.util.ArrayList<>();
            items.add(Map.of("id", "minecraft:diamond_sword", "count", 1, "name", "Excalibur", "enchanted", true));
            items.add(null);
            items.add("minecraft:apple");
            items.add(Map.of("id", "minecraft:emerald", "count", 12));
            d.set("shop.items", items);
            d.on("#shop", dev.magyul.betteruiux.core.doc.UiEvent.Type.SLOT_CLICK, ev -> clicked.add(ev.slot()));
        });
        ctx.waitTicks(3);
        String bad = ctx.computeOnClient(mc -> {
            UiDocument d = doc(mc);
            StringBuilder out = new StringBuilder();
            var shop = ContainerWidgets.painted(d.query("#shop"));
            if (shop.length != 4) return " shop cells " + shop.length;
            ItemStack sword = shop[0].stack();
            if (!sword.is(Items.DIAMOND_SWORD) || !"Excalibur".equals(sword.getHoverName().getString()) || !sword.hasFoil()) out.append(" sword=").append(sword);
            if (!shop[1].stack().isEmpty()) out.append(" null cell=").append(shop[1].stack());
            if (!shop[2].stack().is(Items.APPLE)) out.append(" apple=").append(shop[2].stack());
            if (!shop[3].stack().is(Items.EMERALD) || shop[3].stack().getCount() != 12) out.append(" emerald=").append(shop[3].stack());
            ItemStack one = ContainerWidgets.paintedStack(d.query("#one"));
            if (one == null || !one.is(Items.APPLE)) out.append(" item-slot=").append(one);
            if (!d.warnings().isEmpty()) out.append(" warnings ").append(d.warnings());
            return out.toString();
        });
        check(bad.isEmpty(), "items 로 채운 칸이 목록을 그려야 한다:" + bad);
        ctx.takeScreenshot("inv-widgets-data");
        int diamonds = ctx.computeOnClient(mc -> mc.player.getInventory().countItem(Items.DIAMOND));
        int[] cell3 = ctx.computeOnClient(mc -> {
            var e = doc(mc).query("#shop");
            return new int[] {e.x() + 3 * 18 + 9, e.y() + 9};
        });
        hover(ctx, cell3);
        ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
        ctx.waitTicks(2);
        check(clicked.equals(List.of(3)), "누른 칸의 목록 번호로 SLOT_CLICK: " + clicked);
        check(ctx.computeOnClient(mc -> mc.player.getInventory().countItem(Items.DIAMOND)) == diamonds, "게임 인벤토리는 바뀌지 않는다");
        openDisplay(ctx);                                                  // 다음 시험(툴팁)이 보는 화면으로 돌아간다
    }

    /**
     * F11e(D36, D37): {@code pickup="true"} 데이터 칸을 실제 마우스로: 왼쪽 집기 → 오른쪽 하나 놓기 → 다른 아이템과 바꾸기 → 빈 칸에 놓기.
     * 스크립트 칸은 {@code e.setItem}/{@code e.setCarried} 로 커서와 바꾼다. 커서는 마우스에 그려지고, 게임 인벤토리는 그대로, 닫으면 비워진다.
     */
    private void pickupCells(ClientGameTestContext ctx) {
        config(Map.of("scripting.enabled", "true"));
        ctx.runOnClient(mc -> UiApi.configChanged());
        try {
            pickupCellsWithScripts(ctx);
        } finally {
            config(Map.of("scripting.enabled", "false"));
            ctx.runOnClient(mc -> UiApi.configChanged());
        }
    }

    private void pickupCellsWithScripts(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> UiApi.open("packs:gt_inv/pickup"));
        waitReady(ctx);
        waitUntil(ctx, mc -> doc(mc).evaluate("bag") instanceof List<?>, "스크립트가 bag 을 채운다");
        ctx.waitTicks(3);
        int inventoryItems = ctx.computeOnClient(mc -> {
            int n = 0;
            var inv = mc.player.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) n += inv.getItem(i).getCount();
            return n;
        });
        int[] bag = ctx.computeOnClient(mc -> {
            var e = doc(mc).query("#bag");
            return new int[] {e.x(), e.y()};
        });
        java.util.function.IntFunction<int[]> cell = k -> new int[] {bag[0] + k * 18 + 9, bag[1] + 9};

        clickCell(ctx, cell.apply(0), MOUSE_BUTTON_LEFT);                  // 에메랄드 12 집기
        check(state(ctx).equals("-,-,apple1,-|emerald12"), "왼쪽 클릭은 집는다: " + state(ctx));
        hover(ctx, cell.apply(1));
        ctx.takeScreenshot("inv-widgets-pickup-cursor");
        clickCell(ctx, cell.apply(1), MOUSE_BUTTON_RIGHT);                 // 하나 놓기
        check(state(ctx).equals("-,emerald1,apple1,-|emerald11"), "오른쪽 클릭은 하나 놓는다: " + state(ctx));
        clickCell(ctx, cell.apply(2), MOUSE_BUTTON_LEFT);                  // 사과와 바꾸기
        check(state(ctx).equals("-,emerald1,emerald11,-|apple1"), "다른 아이템이면 바꾼다: " + state(ctx));
        clickCell(ctx, cell.apply(1), MOUSE_BUTTON_LEFT);                  // 사과(다름) ↔ 에메랄드 1
        clickCell(ctx, cell.apply(2), MOUSE_BUTTON_LEFT);                  // 에메랄드 1 을 11 에 합치기
        check(state(ctx).equals("-,apple1,emerald12,-|-"), "같은 아이템은 합친다: " + state(ctx));
        check(ctx.computeOnClient(mc -> doc(mc).evaluate("events")) instanceof Number n && n.intValue() == 5, "slotclick 은 기본 동작 전에 스크립트로 간다");

        // F12b(D43, D44): 든 채 끌어서 나누기(왼쪽 고르게, 오른쪽 하나씩)와 더블 클릭 모으기
        clickCell(ctx, cell.apply(2), MOUSE_BUTTON_LEFT);                  // 에메랄드 12 집기
        check(state(ctx).equals("-,apple1,-,-|emerald12"), "다시 집는다: " + state(ctx));
        dragCells(ctx, MOUSE_BUTTON_LEFT, cell.apply(0), cell.apply(2), cell.apply(3));
        check(state(ctx).equals("emerald4,apple1,emerald4,emerald4|-"), "왼쪽 끌기는 고르게 나눈다(사과 칸은 건너뜀): " + state(ctx));
        clickCell(ctx, cell.apply(0), MOUSE_BUTTON_LEFT);                  // 4 집기
        dragCells(ctx, MOUSE_BUTTON_RIGHT, cell.apply(2), cell.apply(3));
        check(state(ctx).equals("-,apple1,emerald5,emerald5|emerald2"), "오른쪽 끌기는 하나씩 두고 나머지는 든다: " + state(ctx));
        clickCell(ctx, cell.apply(0), MOUSE_BUTTON_LEFT);                  // 2 내려놓기
        check(state(ctx).equals("emerald2,apple1,emerald5,emerald5|-"), "내려놓는다: " + state(ctx));
        ctx.waitTicks(10);                                                 // 앞 누름과 더블 클릭으로 묶이지 않게
        hover(ctx, cell.apply(0));                                         // 250ms 안에 두 번: 집고, 든 채 다시 누르면 모은다(바닐라 PICKUP_ALL)
        ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
        ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
        ctx.waitTicks(3);
        check(state(ctx).equals("-,apple1,-,-|emerald12"), "더블 클릭은 같은 아이템을 모은다: " + state(ctx));
        clickCell(ctx, cell.apply(2), MOUSE_BUTTON_LEFT);                  // 내려놓기
        check(state(ctx).equals("-,apple1,emerald12,-|-"), "제자리: " + state(ctx));

        int[] box = center(ctx, "#script");
        clickCell(ctx, cell.apply(1), MOUSE_BUTTON_LEFT);                  // 사과 집기
        clickCell(ctx, box, MOUSE_BUTTON_LEFT);                            // 스크립트: 돌과 바꾼다
        check(state(ctx).equals("-,-,emerald12,-|stone1"), "스크립트의 setItem/setCarried: " + state(ctx));
        check("minecraft:apple".equals(ctx.computeOnClient(mc -> String.valueOf(((List<?>) doc(mc).evaluate("box")).get(0)))), "스크립트 칸에 사과");

        int after = ctx.computeOnClient(mc -> {
            int n = 0;
            var inv = mc.player.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) n += inv.getItem(i).getCount();
            return n;
        });
        check(after == inventoryItems, "게임 인벤토리는 그대로: " + inventoryItems + " → " + after);
        UiDocument d = ctx.computeOnClient(InventoryWidgetsClientGameTest::doc);
        ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
        waitUntil(ctx, mc -> mc.gui.screen() == null, "닫힌다");
        check(d.slotCursor() == null, "닫으면 가상 커서를 비운다");
        openDisplay(ctx);
    }

    /** 첫 칸에서 누르고, 나머지 칸을 지나서 마지막 칸에서 뗀다(F12b). */
    private static void dragCells(ClientGameTestContext ctx, int button, int[]... at) {
        hover(ctx, at[0]);
        ctx.getInput().holdMouse(button);
        ctx.waitTicks(2);
        for (int i = 1; i < at.length; i++) hover(ctx, at[i]);
        ctx.getInput().releaseMouse(button);
        ctx.waitTicks(3);
    }

    private static void clickCell(ClientGameTestContext ctx, int[] at, int button) {
        hover(ctx, at);
        ctx.getInput().pressMouse(button);
        ctx.waitTicks(3);
    }

    /** {@code #bag} 네 칸과 커서: {@code "-,emerald1,apple1,-|emerald11"}. */
    private static String state(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> {
            UiDocument d = doc(mc);
            StringBuilder b = new StringBuilder();
            var cells = ContainerWidgets.painted(d.query("#bag"));
            for (int k = 0; k < cells.length; k++) b.append(k == 0 ? "" : ",").append(name(cells[k] == null ? null : cells[k].stack()));
            return b.append('|').append(name(ContainerWidgets.stackOf(null, d.slotCursor()))).toString();
        });
    }

    private static String name(ItemStack s) {
        if (s == null || s.isEmpty()) return "-";
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()).getPath() + s.getCount();
    }

    /**
     * F10e-6: 팩 화면의 {@code interactive="true"} 칸. 표시만 하는 격자는 누름을 받지 않는다. 누를 수 있는 격자에서 다이아몬드 칸을 누르면 집고,
     * 빈 칸을 누르면 놓는다(서버 인벤토리에서 확인). Shift+클릭은 빠른 이동, 제작 칸(메뉴 1)은 거절한다. 든 채 Esc 로 닫으면 커서 아이템이
     * 인벤토리로 돌아간다. 크리에이티브에서는 표시만 한다.
     */
    private void interactiveCells(ClientGameTestContext ctx, TestSingleplayerContext world) {
        world.getServer().runCommand("gamemode survival @a");
        world.getServer().runCommand("clear @a");
        world.getServer().runCommand("give @a minecraft:diamond 3");
        waitUntil(ctx, mc -> mc.player.inventoryMenu.getSlot(36).getItem().is(Items.DIAMOND), "다이아몬드 준비");
        ctx.runOnClient(mc -> UiApi.open("packs:gt_inv/interactive"));
        waitReady(ctx);
        ctx.waitTicks(3);
        java.util.function.BiFunction<String, Integer, int[]> cell = (sel, k) -> ctx.computeOnClient(mc -> {
            var e = doc(mc).query(sel);
            return new int[] {e.x() + k * 18 + 9, e.y() + 9};
        });
        String warn = ctx.computeOnClient(mc -> {
            String want = dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.widget.interactive_with_items", "item-grid");
            return doc(mc).warnings().contains(want) ? "" : " warnings " + doc(mc).warnings() + " want " + want;
        });
        check(warn.isEmpty(), "items 칸의 interactive 는 효과가 없다고 알린다:" + warn);
        java.util.function.IntFunction<ItemStack> server = i -> world.getServer().computeOnServer(s -> s.getPlayerList().getPlayers().get(0).getInventory().getItem(i).copy());

        hover(ctx, cell.apply("#look", 0));
        ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> mc.player.inventoryMenu.getCarried().isEmpty()), "interactive 가 아닌 칸은 누름을 받지 않는다");

        hover(ctx, cell.apply("#hot", 0));
        ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> mc.player.inventoryMenu.getCarried().is(Items.DIAMOND), "interactive 칸을 누르면 다이아몬드를 집는다");
        ctx.takeScreenshot("inv-widgets-carried");
        hover(ctx, cell.apply("#hot", 4));
        ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> mc.player.inventoryMenu.getCarried().isEmpty(), "빈 칸을 누르면 내려놓는다");
        for (int i = 0; i < 40 && !server.apply(4).is(Items.DIAMOND); i++) ctx.waitTick();
        check(server.apply(4).is(Items.DIAMOND) && server.apply(4).getCount() == 3 && server.apply(0).isEmpty(), "서버 인벤토리에서 0번 → 4번으로 옮겨졌다: " + server.apply(4));

        // 묶어 돌릴 때 한 번 실패했다(code-issues 8.14-15): 클라이언트 메뉴가 서버의 동기화(상태 번호)를 받은 뒤에 Shift+클릭을 보낸다
        waitUntil(ctx, mc -> mc.player.inventoryMenu.getSlot(36 + 4).getItem().is(Items.DIAMOND) && mc.player.inventoryMenu.getCarried().isEmpty(),
                "클라이언트 메뉴도 4번에 다이아몬드");
        ctx.waitTicks(3);
        int[] at4 = cell.apply("#hot", 4);                                // Fabric 시험 입력의 마우스 누름은 수정키를 싣지 않는다: 문서에 Shift 와 함께 직접 누른다
        ctx.runOnClient(mc -> {
            UiDocument d = doc(mc);
            d.setModifiers(true, false, false, false);
            d.mousePressed(at4[0], at4[1], 0);
            d.setModifiers(false, false, false, false);
            d.mouseReleased(at4[0], at4[1], 0);
        });
        for (int i = 0; i < 40 && !server.apply(4).isEmpty(); i++) ctx.waitTick();
        int moved = world.getServer().computeOnServer(s -> {
            var inv = s.getPlayerList().getPlayers().get(0).getInventory();
            for (int i = 9; i < 36; i++) if (inv.getItem(i).is(Items.DIAMOND)) return i;
            return -1;
        });
        check(server.apply(4).isEmpty() && moved >= 9, "Shift+클릭은 단축바에서 인벤토리로 빠른 이동: 4번=" + server.apply(4) + " 옮긴 칸=" + moved);

        world.getServer().runCommand("clear @a");
        world.getServer().runCommand("give @a minecraft:diamond 3");
        waitUntil(ctx, mc -> mc.player.inventoryMenu.getSlot(36).getItem().is(Items.DIAMOND), "다이아몬드 다시 준비");
        hover(ctx, cell.apply("#hot", 0));
        ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> mc.player.inventoryMenu.getCarried().is(Items.DIAMOND), "다시 집는다");
        hover(ctx, cell.apply("#craft", 0));
        ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> mc.player.inventoryMenu.getCarried().is(Items.DIAMOND) && mc.player.inventoryMenu.getSlot(1).getItem().isEmpty()),
                "제작 칸(메뉴 0-4)은 거절한다");
        ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
        waitUntil(ctx, mc -> mc.gui.screen() == null, "Esc 로 닫힌다");
        for (int i = 0; i < 40 && world.getServer().computeOnServer(s -> s.getPlayerList().getPlayers().get(0).getInventory().countItem(Items.DIAMOND)) != 3; i++) ctx.waitTick();
        check(world.getServer().computeOnServer(s -> s.getPlayerList().getPlayers().get(0).getInventory().countItem(Items.DIAMOND)) == 3
                && ctx.computeOnClient(mc -> mc.player.inventoryMenu.getCarried().isEmpty()), "든 채 닫으면 커서 아이템이 인벤토리로 돌아간다");

        // 바닐라식 끌기(QUICK_CRAFT)와 더블 클릭 모으기(PICKUP_ALL)
        world.getServer().runCommand("clear @a");
        world.getServer().runCommand("give @a minecraft:diamond 9");
        waitUntil(ctx, mc -> mc.player.inventoryMenu.getSlot(36).getItem().getCount() == 9, "다이아몬드 9 준비");
        ctx.runOnClient(mc -> UiApi.open("packs:gt_inv/interactive"));
        waitReady(ctx);
        ctx.waitTicks(3);
        hover(ctx, cell.apply("#hot", 0));
        ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> mc.player.inventoryMenu.getCarried().getCount() == 9, "9개를 집는다");
        hover(ctx, cell.apply("#hot", 1));
        ctx.getInput().holdMouse(MOUSE_BUTTON_LEFT);
        ctx.getInput().moveCursor(2, 2);                                   // 실제 마우스처럼 누른 칸 안에서도 끌기가 생긴다
        ctx.waitTicks(1);
        hover(ctx, cell.apply("#hot", 2));
        hover(ctx, cell.apply("#hot", 3));
        ctx.takeScreenshot("inv-widgets-drag");
        ctx.getInput().releaseMouse(MOUSE_BUTTON_LEFT);
        for (int i = 0; i < 40 && server.apply(3).getCount() != 3; i++) ctx.waitTick();
        check(server.apply(1).getCount() == 3 && server.apply(2).getCount() == 3 && server.apply(3).getCount() == 3
                && ctx.computeOnClient(mc -> mc.player.inventoryMenu.getCarried().isEmpty()),
                "왼쪽으로 세 칸을 끌면 고르게 3개씩: " + server.apply(1) + " " + server.apply(2) + " " + server.apply(3));
        hover(ctx, cell.apply("#hot", 1));
        ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> mc.player.inventoryMenu.getCarried().getCount() == 3, "3개를 집는다");
        hover(ctx, cell.apply("#hot", 4));
        ctx.getInput().holdMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT);
        ctx.getInput().moveCursor(2, 2);
        ctx.waitTicks(1);
        hover(ctx, cell.apply("#hot", 5));
        hover(ctx, cell.apply("#hot", 6));
        ctx.getInput().releaseMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT);
        for (int i = 0; i < 40 && server.apply(6).getCount() != 1; i++) ctx.waitTick();
        check(server.apply(4).getCount() == 1 && server.apply(5).getCount() == 1 && server.apply(6).getCount() == 1
                && ctx.computeOnClient(mc -> mc.player.inventoryMenu.getCarried().isEmpty()),
                "오른쪽으로 끌면 한 칸에 하나씩: " + server.apply(4) + " " + server.apply(5) + " " + server.apply(6));
        hover(ctx, cell.apply("#hot", 2));
        ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
        ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> mc.player.inventoryMenu.getCarried().getCount() == 9, "더블 클릭은 같은 아이템을 모은다: "
                + ctx.computeOnClient(mc -> mc.player.inventoryMenu.getCarried()));
        hover(ctx, cell.apply("#hot", 0));
        ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
        for (int i = 0; i < 40 && server.apply(0).getCount() != 9; i++) ctx.waitTick();
        check(server.apply(0).getCount() == 9, "모은 9개를 0번에 놓는다: " + server.apply(0));

        // F10e-7: Q(하나)·Ctrl+Q(스택), 숫자키·F 바꾸기, 바깥에 버리기
        hover(ctx, cell.apply("#hot", 0));
        ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_Q);
        for (int i = 0; i < 40 && server.apply(0).getCount() != 8; i++) ctx.waitTick();
        check(server.apply(0).getCount() == 8, "Q 는 마우스 아래 칸에서 하나를 버린다: " + server.apply(0));
        ctx.runOnClient(mc -> {                                            // Fabric 시험 키 입력은 수정키를 싣지 않는다: Ctrl 이 든 키 이벤트를 직접 넘긴다
            boolean used = ContainerWidgets.inventoryKey(doc(mc), new net.minecraft.client.input.KeyEvent(
                    com.mojang.blaze3d.platform.InputConstants.KEY_Q, 0, 0x0040));   // 왼쪽 Ctrl(26.3 은 SDL 수정키: Ctrl = 0xC0)
            if (!used) throw new AssertionError("Ctrl+Q 를 칸이 받아야 한다");
        });
        for (int i = 0; i < 40 && !server.apply(0).isEmpty(); i++) ctx.waitTick();
        check(server.apply(0).isEmpty(), "Ctrl+Q 는 스택 전부를 버린다: " + server.apply(0));
        world.getServer().runCommand("give @a minecraft:diamond 3");
        for (int i = 0; i < 40 && server.apply(0).getCount() != 3; i++) ctx.waitTick();
        hover(ctx, cell.apply("#hot", 0));
        ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_3);
        for (int i = 0; i < 40 && server.apply(2).getCount() != 3; i++) ctx.waitTick();
        check(server.apply(2).getCount() == 3 && server.apply(0).isEmpty(), "숫자키 3 은 단축바 3번 칸과 바꾼다: " + server.apply(0) + " / " + server.apply(2));
        hover(ctx, cell.apply("#hot", 2));
        ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_F);
        for (int i = 0; i < 40 && server.apply(40).getCount() != 3; i++) ctx.waitTick();
        check(server.apply(40).getCount() == 3 && server.apply(2).isEmpty(), "F 는 왼손과 바꾼다: " + server.apply(2) + " / " + server.apply(40));
        world.getServer().runCommand("give @a minecraft:emerald 5");
        for (int i = 0; i < 40 && server.apply(0).getCount() != 5; i++) ctx.waitTick();
        hover(ctx, cell.apply("#hot", 0));
        ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> mc.player.inventoryMenu.getCarried().is(Items.EMERALD), "에메랄드를 든다");
        int[] gap = ctx.computeOnClient(mc -> {                            // 두 격자 사이(열의 간격): 바깥이 아니다
            var look = doc(mc).query("#look");
            return new int[] {look.x() + 20, look.y() + look.height() + 2};
        });
        hover(ctx, gap);
        ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> mc.player.inventoryMenu.getCarried().getCount() == 5), "격자 사이를 누르면 버리지 않는다");
        hover(ctx, new int[] {3, 3});
        ctx.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT);
        waitUntil(ctx, mc -> mc.player.inventoryMenu.getCarried().getCount() == 4, "빈 곳을 오른쪽 클릭하면 하나를 버린다");
        ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
        waitUntil(ctx, mc -> mc.player.inventoryMenu.getCarried().isEmpty(), "빈 곳을 왼쪽 클릭하면 스택을 버린다");
        int emeralds = world.getServer().computeOnServer(s -> s.getPlayerList().getPlayers().get(0).getInventory().countItem(Items.EMERALD));
        check(emeralds == 0, "버린 에메랄드는 인벤토리에 없다: " + emeralds);
        ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
        waitUntil(ctx, mc -> mc.gui.screen() == null, "닫힌다");

        world.getServer().runCommand("gamemode creative @a");
        waitUntil(ctx, mc -> mc.player.hasInfiniteMaterials(), "크리에이티브");
        ctx.runOnClient(mc -> UiApi.open("packs:gt_inv/interactive"));
        waitReady(ctx);
        ctx.waitTicks(3);
        hover(ctx, cell.apply("#hot", 0));
        ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> mc.player.inventoryMenu.getCarried().isEmpty()), "크리에이티브에서는 표시만 한다");
        String why = ctx.computeOnClient(mc -> {
            String want = dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.widget.interactive_off.creative", "item-grid");
            return doc(mc).warnings().contains(want) ? "" : " warnings " + doc(mc).warnings();
        });
        check(why.isEmpty(), "크리에이티브에서 표시만 하는 이유를 알린다:" + why);
        world.getServer().runCommand("gamemode survival @a");
        ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
        waitUntil(ctx, mc -> mc.gui.screen() == null, "닫힌다");
    }

    private void openDisplay(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> UiApi.open("packs:gt_inv/display"));
        waitReady(ctx);
        ctx.waitTicks(3);
    }

    private static void waitReady(ClientGameTestContext ctx) {
        waitUntil(ctx, mc -> doc(mc) != null && !doc(mc).layoutPending() && !doc(mc).scriptBusy(), "문서가 열리고 배치돼야 한다: " + ctx.computeOnClient(mc -> String.valueOf(mc.gui.screen())));
    }

    @SuppressWarnings("unchecked")
    private static UiDocument hudDoc() {
        try {
            Field f = HudManager.class.getDeclaredField("DOCS");
            f.setAccessible(true);
            return ((Map<String, UiDocument>) f.get(null)).get(HUD_ID);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static UiDocument doc(Minecraft mc) { return mc.gui.screen() instanceof UiHostScreen h ? h.document() : null; }

    private static int[] center(ClientGameTestContext ctx, String selector) {
        return ctx.computeOnClient(mc -> {
            var e = doc(mc).query(selector);
            return new int[] {e.x() + e.width() / 2, e.y() + e.height() / 2};
        });
    }

    private static void hover(ClientGameTestContext ctx, int[] at) {
        double gs = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        ctx.getInput().setCursorPos(at[0] * gs, at[1] * gs);
        ctx.waitTicks(2);
    }

    private static void waitUntil(ClientGameTestContext ctx, java.util.function.Predicate<Minecraft> cond, String what) {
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
