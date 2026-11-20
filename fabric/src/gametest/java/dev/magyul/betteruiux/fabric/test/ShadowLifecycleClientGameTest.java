package dev.magyul.betteruiux.fabric.test;

import static com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE;

import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.screen.ScreenClose;
import dev.magyul.betteruiux.mc26.screen.UiContainerScreen;
import dev.magyul.betteruiux.mc26.screen.UiHostScreen;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.BeaconMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 컨테이너 그림자 화면이 원래 화면의 tick·added·removed·onClose 를 돌린다(screen-replace-plan 3.3, code-issues 8.5-18).
 * <ul>
 *   <li>서바이벌의 대체된 인벤토리에서 크리에이티브로 바꾸면 {@code InventoryScreen.containerTick} 이 크리에이티브 인벤토리를 연다.</li>
 *   <li>신호기 1대1 문서: 연결한 단추가 원래 화면의 {@code updateButtons} 를 따른다(힘 단추는 켜지고, 확인 단추는 값을 넣어야 켜진다).</li>
 *   <li>대장장이 작업대 대체를 닫으면 원래 화면이 {@code ItemCombinerScreen.removed} 로 메뉴의 슬롯 리스너에서 빠진다.</li>
 *   <li>{@code onClose} 를 재정의한 컨테이너 화면(모드 화면)을 대체해도 Esc 가 그 {@code onClose} 를 부른다. 스크립트의 게임으로 닫기
 *       ({@code ScreenClose.toGame})는 부르지 않고 {@code closeContainer()} 로 게임에 간다.</li>
 * </ul>
 * 마법 부여대 검사는 2.3 의 2단계(꾸미기 모드)와 함께 넣는다. 팩 {@code gt_shadow} 를 실행 중에 쓰고, 서바이벌에서 돈다.
 */
@SuppressWarnings("UnstableApiUsage")
public class ShadowLifecycleClientGameTest implements FabricClientGameTest {
    private Path base, packs;

    /** {@code onClose} 를 재정의한 컨테이너 화면(모드 화면 흉내). {@code AbstractContainerScreen} 직속이라 메뉴 id 를 받는다. */
    public static final class CountingScreen extends AbstractContainerScreen<ChestMenu> {
        static final AtomicInteger CLOSES = new AtomicInteger();

        public CountingScreen(ChestMenu menu, Inventory inventory, Component title) { super(menu, inventory, title); }

        @Override
        public void onClose() {
            CLOSES.incrementAndGet();
            super.onClose();
        }
    }

    /** {@code onClose} 가 게임이 아니라 확인 화면으로 가는 컨테이너 화면(모드 화면 흉내). */
    public static final class ConfirmingScreen extends AbstractContainerScreen<ChestMenu> {
        static final AtomicInteger CLOSES = new AtomicInteger();

        public ConfirmingScreen(ChestMenu menu, Inventory inventory, Component title) { super(menu, inventory, title); }

        @Override
        public void onClose() {
            CLOSES.incrementAndGet();
            this.minecraft.gui.setScreen(new Screen(Component.literal("GT Confirm")) { });
        }
    }

    @Override
    public void runTest(ClientGameTestContext ctx) {
        base = FabricLoader.getInstance().getConfigDir().resolve("better-uiux");
        packs = FabricLoader.getInstance().getGameDir().resolve("uiuxpacks");
        write(packs.resolve("gt_shadow/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:inventory\": \"plain.uiml\", "
                + "\"minecraft:container/beacon\": \"beacon.uiml\", \"minecraft:container/smithing\": \"plain.uiml\", \"minecraft:container/generic_9x3\": \"plain.uiml\"}}");
        write(packs.resolve("gt_shadow/plain.uiml"), "<screen vanilla-slots=\"true\" use=\"none\"><label id=\"s\" text=\"plain\"/></screen>");
        write(packs.resolve("gt_shadow/beacon.uiml"), """
                <screen vanilla-slots="true" use="none">
                  <stack id="ok" vanilla="gui.done" />
                  <stack id="speed" vanilla="type:BeaconPowerButton" />
                </screen>
                """);
        config(Map.of("screens.packs", "\"packs:gt_shadow\""));
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            world.getServer().runCommand("gamemode survival @a");
            ctx.waitTicks(5);
            creativeSwitchFromReplacedInventory(ctx, world);
            beaconButtonsFollowTheOriginal(ctx, world);
            smithingListenerRemovedOnClose(ctx, world);
            originalOnCloseRuns(ctx, world);
            toGameSkipsOriginalOnClose(ctx, world);
        } finally {
            config(Map.of("screens.packs", "\"\""));
            ctx.runOnClient(mc -> {
                UiApi.reloadPacks();
                mc.gui.setScreen(new TitleScreen());
            });
        }
    }

    /** 서바이벌에서 대체된 인벤토리를 열고 크리에이티브로: 원래 화면의 {@code containerTick} 이 크리에이티브 인벤토리로 넘어간다. */
    private void creativeSwitchFromReplacedInventory(ClientGameTestContext ctx, TestSingleplayerContext world) {
        ctx.runOnClient(mc -> mc.gui.setScreen(new InventoryScreen(mc.player)));
        waitUntil(ctx, mc -> replaced(mc, "minecraft:inventory"), "인벤토리가 gt_shadow 문서로 대체돼야 한다");
        world.getServer().runCommand("gamemode creative @a");
        waitUntil(ctx, mc -> mc.gui.screen() instanceof CreativeModeInventoryScreen,
                "크리에이티브로 바꾸면 크리에이티브 인벤토리가 열려야 한다");
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
        world.getServer().runCommand("gamemode survival @a");
        ctx.waitFor(mc -> !mc.player.hasInfiniteMaterials());
    }

    /**
     * 레벨 4·주 효과(신속)가 정해진 신호기 메뉴의 1대1 문서. 원래 화면이 틱해야 첫 힘 단추가 켜지고, 확인 단추는 값이 없으니 꺼진다.
     * 서버가 값 칸에 철 주괴를 넣으면 확인 단추가 켜진다. 전에는 힘 단추가 init 의 {@code active=false} 로, 확인 단추는 처음 값(켜짐)으로 남았다.
     */
    private void beaconButtonsFollowTheOriginal(ClientGameTestContext ctx, TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> player(server).openMenu(new SimpleMenuProvider((id, inv, p) -> {
            SimpleContainerData data = new SimpleContainerData(3);
            data.set(0, 4);                                                         // 피라미드를 다 쌓은 레벨
            data.set(1, BeaconMenu.encodeEffect(MobEffects.SPEED));
            return new BeaconMenu(id, inv, data, ContainerLevelAccess.NULL);
        }, Component.literal("GT Beacon"))));
        waitUntil(ctx, mc -> replaced(mc, "minecraft:container/beacon"), "신호기가 gt_shadow 문서로 대체돼야 한다");
        waitUntil(ctx, mc -> attr(mc, "#speed", "enabled") == null && "false".equals(attr(mc, "#ok", "enabled")),
                "원래 화면이 틱해 힘 단추는 켜지고 확인 단추는 꺼져야 한다");
        world.getServer().runOnServer(server -> player(server).containerMenu.getSlot(0).set(new ItemStack(Items.IRON_INGOT)));
        waitUntil(ctx, mc -> attr(mc, "#ok", "enabled") == null, "값을 넣으면 연결한 확인 단추가 켜져야 한다");
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
        waitServer(ctx, world, p -> p.containerMenu == p.inventoryMenu, "서버도 신호기를 닫아야 한다");
    }

    /** 대장장이 작업대 대체를 닫으면 원래 화면({@code ItemCombinerScreen})이 메뉴의 {@code containerListeners} 에서 빠진다. */
    private void smithingListenerRemovedOnClose(ClientGameTestContext ctx, TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> player(server).openMenu(new SimpleMenuProvider(
                (id, inv, p) -> new SmithingMenu(id, inv, ContainerLevelAccess.NULL), Component.literal("GT Smithing"))));
        waitUntil(ctx, mc -> replaced(mc, "minecraft:container/smithing"), "대장장이 작업대가 gt_shadow 문서로 대체돼야 한다");
        Object[] held = ctx.computeOnClient(mc -> new Object[] {mc.player.containerMenu, ((UiHostScreen) mc.gui.screen()).shadow().original});
        check(ctx.computeOnClient(mc -> listeners((AbstractContainerMenu) held[0]).contains(held[1])), "열린 동안 원래 화면은 슬롯 리스너여야 한다");
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
        check(!ctx.computeOnClient(mc -> listeners((AbstractContainerMenu) held[0]).contains(held[1])), "닫은 뒤 원래 화면은 메뉴의 슬롯 리스너에 없어야 한다");
        waitServer(ctx, world, p -> p.containerMenu == p.inventoryMenu, "서버도 대장장이 작업대를 닫아야 한다");
    }

    /** {@code onClose} 를 재정의한 화면을 대체한 상자: Esc 가 그 {@code onClose} 를 한 번 부르고 서버의 메뉴도 닫힌다. */
    private void originalOnCloseRuns(ClientGameTestContext ctx, TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> player(server).openMenu(new SimpleMenuProvider(
                (id, inv, p) -> ChestMenu.threeRows(id, inv), Component.literal("GT Close"))));
        waitUntil(ctx, mc -> replaced(mc, "minecraft:container/generic_9x3"), "상자가 gt_shadow 문서로 대체돼야 한다");
        CountingScreen.CLOSES.set(0);
        ctx.runOnClient(mc -> mc.gui.setScreen(new CountingScreen((ChestMenu) mc.player.containerMenu, mc.player.getInventory(), Component.literal("GT Close"))));
        waitUntil(ctx, mc -> replaced(mc, "minecraft:container/generic_9x3") && ((UiHostScreen) mc.gui.screen()).shadow().original instanceof CountingScreen,
                "onClose 를 재정의한 화면이 대체돼야 한다");
        ctx.waitTicks(2);
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
        check(CountingScreen.CLOSES.get() == 1, "Esc 는 원래 화면의 onClose 를 한 번 불러야 한다: " + CountingScreen.CLOSES.get());
        check(ctx.computeOnClient(mc -> mc.player.containerMenu == mc.player.inventoryMenu), "클라이언트 메뉴가 플레이어 인벤토리여야 한다");
        waitServer(ctx, world, p -> p.containerMenu == p.inventoryMenu, "서버도 상자를 닫아야 한다");
    }

    /**
     * {@code onClose} 가 확인 화면으로 가는 화면을 대체한 상자: 스크립트의 {@code screen.close()}·{@code game.resume()}·{@code inventory.close()} 가 쓰는
     * {@link ScreenClose#toGame} 은 대체되지 않은 같은 화면처럼 {@code closeContainer()} 로 게임에 간다. 전에는 호스트의 {@code onClose} 가 원래 화면의
     * {@code onClose} 로 넘겨 확인 화면이 떴다.
     */
    private void toGameSkipsOriginalOnClose(ClientGameTestContext ctx, TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> player(server).openMenu(new SimpleMenuProvider(
                (id, inv, p) -> ChestMenu.threeRows(id, inv), Component.literal("GT ToGame"))));
        waitUntil(ctx, mc -> replaced(mc, "minecraft:container/generic_9x3"), "상자가 gt_shadow 문서로 대체돼야 한다");
        ConfirmingScreen.CLOSES.set(0);
        ctx.runOnClient(mc -> mc.gui.setScreen(new ConfirmingScreen((ChestMenu) mc.player.containerMenu, mc.player.getInventory(), Component.literal("GT ToGame"))));
        waitUntil(ctx, mc -> replaced(mc, "minecraft:container/generic_9x3") && ((UiHostScreen) mc.gui.screen()).shadow().original instanceof ConfirmingScreen,
                "onClose 를 재정의한 화면이 대체돼야 한다");
        ctx.waitTicks(2);
        ctx.runOnClient(ScreenClose::toGame);
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> mc.gui.screen() == null), "toGame 은 게임으로 가야 한다: " + ctx.computeOnClient(ShadowLifecycleClientGameTest::screenName));
        check(ConfirmingScreen.CLOSES.get() == 0, "toGame 은 원래 화면의 onClose 를 부르지 않아야 한다: " + ConfirmingScreen.CLOSES.get());
        check(ctx.computeOnClient(mc -> mc.player.containerMenu == mc.player.inventoryMenu), "클라이언트 메뉴가 플레이어 인벤토리여야 한다");
        waitServer(ctx, world, p -> p.containerMenu == p.inventoryMenu, "서버도 상자를 닫아야 한다");
    }

    // ---- 도우미 ----

    private static boolean replaced(Minecraft mc, String screenId) {
        return mc.gui.screen() instanceof UiContainerScreen c && screenId.equals(c.replacedScreenId());
    }

    private static String screenName(Minecraft mc) {
        Screen s = mc.gui.screen();
        return s == null ? "null" : s.getClass().getSimpleName() + (s instanceof UiHostScreen h ? " (" + h.replacedScreenId() + ")" : "");
    }

    private static String attr(Minecraft mc, String selector, String name) {
        UiDocument d = mc.gui.screen() instanceof UiHostScreen h ? h.document() : null;
        UiElement e = d == null ? null : d.query(selector);
        return e == null ? "<none>" : e.attr(name);
    }

    private static String buttons(Minecraft mc) {
        return "screen=" + screenName(mc) + " speed.enabled=" + attr(mc, "#speed", "enabled") + " ok.enabled=" + attr(mc, "#ok", "enabled");
    }

    @SuppressWarnings("unchecked")
    private static List<Object> listeners(AbstractContainerMenu menu) {
        try {
            Field f = AbstractContainerMenu.class.getDeclaredField("containerListeners");
            f.setAccessible(true);
            return (List<Object>) f.get(menu);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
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
        throw new AssertionError(what + ": " + ctx.computeOnClient(ShadowLifecycleClientGameTest::buttons));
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
