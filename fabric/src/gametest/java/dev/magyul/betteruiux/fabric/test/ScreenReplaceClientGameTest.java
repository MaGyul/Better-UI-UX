package dev.magyul.betteruiux.fabric.test;

import static com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE;
import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;

import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.bridge.GameBridge;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.Component;

/**
 * 바닐라 화면 대체(M1)를 실제 게임에서 확인한다: 예시 팩 {@code better_uiux:vanilla} 의 타이틀/일시정지 화면, 다른 모드가 붙인 버튼
 * ({@code <mod-widgets>} 자리와 overlay), 다른 모드의 그리기 이벤트, 하위 화면에서 돌아올 때 스크립트 다시 잇기, 상속한 화면은 건드리지 않기,
 * {@code foreignWidgets = vanilla} 정책. 스크린샷은 {@code fabric/build/run/clientGameTest/screenshots/screens-*}.
 */
@SuppressWarnings("UnstableApiUsage")
public class ScreenReplaceClientGameTest implements FabricClientGameTest {
    /** 이 테스트가 "다른 모드" 역할로 타이틀 화면에 붙이는 버튼. */
    private static volatile boolean addModButton;
    private static volatile Button modButton;
    private static final AtomicInteger modClicks = new AtomicInteger(), modOverlayFrames = new AtomicInteger();
    private Path base, packs;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        base = FabricLoader.getInstance().getConfigDir().resolve("better-uiux");
        packs = FabricLoader.getInstance().getGameDir().resolve("uiuxpacks");
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!addModButton || screen.getClass() != TitleScreen.class) return;
            Button b = Button.builder(Component.literal("GT Mod"), btn -> modClicks.incrementAndGet()).bounds(10, 10, 80, 20).build();
            Screens.getWidgets(screen).add(b);
            modButton = b;
            ScreenEvents.afterExtract(screen).register((s, g, mx, my, d) -> modOverlayFrames.incrementAndGet());
        });
        writeFixtures();
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        try {
            openTitle(ctx);
            ctx.takeScreenshot("screens-0-title-vanilla");                     // 바닐라와 나란히 비교할 원본
            config(Map.of("screens.packs", "\"better_uiux:vanilla\"", "screens.foreignWidgets", "\"overlay\""));
            titleIsReplaced(ctx);
            bridgeOpensOnReplacedTitle(ctx);
            boundMatchVanilla(ctx, "title", 8);
            modButtonStaysAtVanillaPlace(ctx);
            childScreenReturnsAndScriptsReattach(ctx);
            optionScreens(ctx);
            keybindScreen(ctx);
            openVanillaStaysVanillaOnReturn(ctx);
            multiplayer(ctx);
            subclassIsLeftAlone(ctx);
            vanillaPolicyKeepsVanillaScreen(ctx);
            overlayPolicyDrawsAtOriginalPlace(ctx);
            pauseIsReplaced(ctx);
            hoverOnReplacedOptions(ctx);
            worldSelect(ctx);                                                   // 월드가 있어야 목록이 나온다(일시정지 시험이 만든 월드)
            scriptTrustRuleC(ctx);
        } finally {
            addModButton = false;
            config(Map.of("screens.packs", "\"\"", "screens.foreignWidgets", "\"overlay\""));
            ctx.runOnClient(mc -> mc.gui.setScreen(new TitleScreen()));
        }
    }

    // ---- 시나리오 ----

    private void titleIsReplaced(ClientGameTestContext ctx) {
        addModButton = true;
        openTitle(ctx);
        check("minecraft:title".equals(ctx.computeOnClient(mc -> replaced(mc))), "타이틀 화면이 팩 화면으로 바뀌어야 한다: " + ctx.computeOnClient(this::describe));
        waitUntil(ctx, mc -> text(mc, "#version").startsWith("Minecraft "), "title.uijs 의 onInit 이 버전을 채워야 한다");   // uiux:game.info
        check(ctx.computeOnClient(mc -> doc(mc).warnings()).isEmpty(), "경고가 없어야 한다: " + ctx.computeOnClient(mc -> doc(mc).warnings()));
        ctx.waitTicks(5);
        check(modOverlayFrames.get() > 0, "다른 모드의 그리기 이벤트(afterExtract)가 원래 화면으로 계속 불려야 한다");
        String tr = ctx.computeOnClient(mc -> doc(mc).translation("menu.singleplayer"));
        check(tr != null && !tr.equals("menu.singleplayer"), "게임 번역 키({t:menu.singleplayer})가 풀려야 한다: " + tr);
        ctx.takeScreenshot("screens-1-title");
    }

    /**
     * code-issues 8.5-12: 기본 팩이 타이틀을 대체해도 시작 작업은 로딩이 끝난 것으로 본다. 브리지를 닫고 처음부터 다시 보게 하면
     * 대체된 타이틀 화면에서 다시 열린다(전에는 {@code TitleScreen} 만 봐서 월드에 들어갈 때까지 열리지 않았다).
     * hello 의 상태는 렌더 스레드에서 읽고(8.6-12) 대체된 타이틀도 "title" 이다.
     */
    private void bridgeOpensOnReplacedTitle(ClientGameTestContext ctx) {
        check(ctx.computeOnClient(mc -> dev.magyul.betteruiux.mc26.screen.VanillaScreens.isTitle(mc.gui.screen())), "대체된 타이틀도 타이틀 화면으로 봐야 한다: " + ctx.computeOnClient(this::describe));
        ctx.runOnClient(mc -> GameBridge.retry());
        check(ctx.computeOnClient(mc -> GameBridge.server() == null), "retry 는 브리지를 닫아야 한다");
        ctx.waitFor(mc -> GameBridge.server() != null, 100);
        Map<String, Object> welcome = offThread(ctx, GameBridge::welcome);
        check("title".equals(welcome.get("state")), "hello 의 상태는 title 이어야 한다: " + welcome);
    }

    /** 렌더 스레드가 아닌 곳에서 브리지 요청을 부르고, 렌더 스레드가 답하도록 그동안 틱을 넘긴다(시험 스레드가 게임과 함께 걷는다). */
    private static <T> T offThread(ClientGameTestContext ctx, java.util.function.Supplier<T> work) {
        java.util.concurrent.CompletableFuture<T> f = java.util.concurrent.CompletableFuture.supplyAsync(work);
        for (int i = 0; i < 400 && !f.isDone(); i++) ctx.waitTick();
        check(f.isDone(), "브리지 요청이 끝나야 한다");
        return f.join();
    }

    /**
     * 1대1 화면(M6): vanilla="..." 로 묶인 요소마다 자리·크기가 원래 화면의 바닐라 위젯과 똑같아야 한다. 적어도 {@code min} 개가 묶여 있어야 한다.
     */
    private void boundMatchVanilla(ClientGameTestContext ctx, String what, int min) {
        settled(ctx);
        ctx.waitTicks(2);
        String bad = ctx.computeOnClient(mc -> {
            UiScreen s = (UiScreen) mc.gui.screen();
            var all = dev.magyul.betteruiux.mc26.screen.VanillaBinding.widgets(s.shadow().original);
            StringBuilder out = new StringBuilder();
            int n = 0;
            UiDocument d = doc(mc);
            d.lock().lock();
            try {
                for (UiElement e : d.queryAll("[vanilla]")) {
                    var w = dev.magyul.betteruiux.mc26.screen.VanillaBinding.find(all, e.attr("vanilla"));
                    if (w == null) continue;                                    // 이 판(싱글/멀티, 데모)에는 없는 버튼
                    n++;
                    if (e.x() != w.getX() || e.y() != w.getY() || e.width() != w.getWidth() || e.height() != w.getHeight()) {
                        out.append(' ').append(e.attr("vanilla")).append(": ").append(e.x()).append(',').append(e.y()).append(' ').append(e.width()).append('x')
                                .append(e.height()).append(" vs ").append(w.getX()).append(',').append(w.getY()).append(' ').append(w.getWidth()).append('x').append(w.getHeight());
                    }
                }
            } finally {
                d.lock().unlock();
            }
            if (out.length() > 0) {
                UiElement r = d.query("#rows");
                out.append(" | rows=").append(r == null ? "-" : r.attr("style") + " box=" + r.box()).append(" first=");
                if (r != null && !r.children().isEmpty()) out.append(r.children().get(0).node().tag()).append(' ').append(r.children().get(0).node().attributes()).append(" box=").append(r.children().get(0).box());
            }
            return n < min ? "묶인 요소 " + n + "개(" + min + "개 이상이어야 한다)" + out : out.toString();
        });
        check(bad.isEmpty(), what + " 의 묶인 요소가 바닐라 위젯과 같은 자리여야 한다:" + bad);
    }

    /** 1대1 화면에는 다른 모드의 버튼을 모을 자리가 없으므로, 다른 모드가 붙인 버튼은 원래 자리(10,10)에 그대로 나오고 누르면 동작한다. */
    private void modButtonStaysAtVanillaPlace(ClientGameTestContext ctx) {
        Button b = modButton;
        check(b != null, "모드 버튼이 있어야 한다");
        int[] at = ctx.computeOnClient(mc -> new int[] {b.getX(), b.getY(), b.getWidth()});
        check(at[0] == 10 && at[1] == 10 && at[2] == 80, "모드 버튼이 원래 자리에 있어야 한다: " + at[0] + "," + at[1] + " " + at[2]);
        int before = modClicks.get();
        clickGui(ctx, at[0] + 5, at[1] + 5);
        ctx.waitFor(mc -> modClicks.get() > before);
        ctx.takeScreenshot("screens-2-mod-button");
    }

    /** 옵션을 열었다가 Esc 로 돌아오면 같은 대체 화면이 다시 열리고, 스크립트가 다시 이어진다. 옵션 화면도 대체돼 있다. */
    private void childScreenReturnsAndScriptsReattach(ClientGameTestContext ctx) {
        clickElement(ctx, "#options");
        waitUntil(ctx, mc -> "minecraft:options".equals(replaced(mc)), "옵션 버튼으로 (대체한) 옵션 화면이 열려야 한다");
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> "minecraft:title".equals(replaced(mc)));
        ctx.runOnClient(mc -> doc(mc).query("#version").setText(""));
        clickElement(ctx, "#options");
        ctx.waitFor(mc -> "minecraft:options".equals(replaced(mc)));
        ctx.getInput().pressKey(KEY_ESCAPE);
        waitUntil(ctx, mc -> "minecraft:title".equals(replaced(mc)) && text(mc, "#version").startsWith("Minecraft "), "돌아온 뒤 스크립트가 다시 돌아야 한다");
    }

    /** 옵션 → 비디오: uiux:options.list 로 만든 목록. 버튼을 누르면 값이 바뀌고(게임 설정도), FOV 슬라이더 문구가 채워진다. */
    private void optionScreens(ClientGameTestContext ctx) {
        openTitle(ctx);
        clickElement(ctx, "#options");
        waitUntil(ctx, mc -> "minecraft:options".equals(replaced(mc)) && !text(mc, "#fov label").isEmpty(), "옵션 화면의 FOV 슬라이더 글자(바닐라 슬라이더를 따른다)");
        boundMatchVanilla(ctx, "options", 12);
        ctx.takeScreenshot("screens-5a-options");
        vanillaScreenshot(ctx, "minecraft:options", "screens-5a-options-vanilla");
        clickLabel(ctx, Component.translatable("options.video").getString());
        waitUntil(ctx, mc -> "minecraft:video_settings".equals(replaced(mc)) && doc(mc).query("#rows").children().size() > 5,
                "비디오 설정 목록의 줄이 만들어져야 한다(uiux:screen.vanilla)");
        boundMatchVanilla(ctx, "video", 10);
        ctx.takeScreenshot("screens-5-video");
        vanillaScreenshot(ctx, "minecraft:video_settings", "screens-5-video-vanilla");
        String caption = Component.translatable("options.entityShadows").getString();
        scrollToLabel(ctx, caption);
        boundMatchVanilla(ctx, "video(scrolled)", 10);
        ctx.takeScreenshot("screens-5b-video-scrolled");
        boolean before = ctx.computeOnClient(mc -> mc.options.entityShadows().get());
        clickLabelStartingWith(ctx, caption);
        waitUntil(ctx, mc -> mc.options.entityShadows().get() != before, "엔티티 그림자 버튼을 누르면 게임 설정이 바뀌어야 한다");
        clickLabelStartingWith(ctx, caption);                                  // 되돌린다
        waitUntil(ctx, mc -> mc.options.entityShadows().get() == before, "다시 누르면 되돌아온다");
        ctx.getInput().pressKey(KEY_ESCAPE);
        waitUntil(ctx, mc -> "minecraft:options".equals(replaced(mc)), "Esc 로 (대체한) 옵션 화면에 돌아와야 한다");
    }

    /** 목록을 스크롤해 글자가 그 글자로 시작하는 label 이 목록 안(머리·바닥 사이)에 보이게 한다. */
    private void scrollToLabel(ClientGameTestContext ctx, String prefix) {
        for (int i = 0; i < 40; i++) {
            settled(ctx);
            boolean shown = ctx.computeOnClient(mc -> {
                UiElement rows = doc(mc).query("#rows");
                for (UiElement l : doc(mc).queryAll("#rows label")) {
                    if (l.text().startsWith(prefix)) return l.y() >= rows.y() && l.y() + l.height() <= rows.y() + rows.height();
                }
                return false;
            });
            if (shown) return;
            double gs = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
            int[] mid = ctx.computeOnClient(mc -> {
                UiElement rows = doc(mc).query("#rows");
                return new int[] {rows.x() + rows.width() / 2, rows.y() + rows.height() / 2};
            });
            ctx.getInput().setCursorPos(mid[0] * gs, mid[1] * gs);
            ctx.getInput().scroll(-1);
            ctx.waitTicks(2);
        }
        throw new AssertionError("스크롤해도 '" + prefix + "' 줄이 보이지 않는다");
    }

    /** 같은 화면을 대체하지 않고 바닐라로 열어 스크린샷을 남긴 뒤, 대체 화면으로 돌아온다(나란히 비교용). */
    private void vanillaScreenshot(ClientGameTestContext ctx, String id, String name) {
        ctx.runOnClient(mc -> {
            Screen back = mc.gui.screen();
            Screen parent = back instanceof UiScreen u && u.shadow() != null ? u.shadow().original : back;
            dev.magyul.betteruiux.mc26.screen.ScreenReplacer.openWithoutReplacing(dev.magyul.betteruiux.mc26.screen.VanillaScreens.create(id, parent));
            vanillaReturn = back;
        });
        ctx.waitTicks(3);
        ctx.takeScreenshot(name);
        ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.screen.ScreenReplacer.openWithoutReplacing(vanillaReturn));
        ctx.waitTicks(3);
        settled(ctx);
    }

    private static Screen vanillaReturn;

    /** 조작 → 키 설정: 키 버튼을 누르고 새 키를 누르면 바뀌고(바닐라 키 설정 화면이 키를 받는다), 모두 되돌리기로 기본값으로 돌아온다. */
    private void keybindScreen(ClientGameTestContext ctx) {
        clickLabel(ctx, Component.translatable("options.controls").getString());
        waitUntil(ctx, mc -> "minecraft:controls".equals(replaced(mc)) && doc(mc).query("#rows").children().size() > 2, "조작 화면");
        boundMatchVanilla(ctx, "controls", 6);
        clickLabel(ctx, Component.translatable("controls.keybinds").getString());
        waitUntil(ctx, mc -> "minecraft:keybinds".equals(replaced(mc)) && doc(mc).queryAll("#rows .entry-name").size() > 10, "키 설정 목록");
        boundMatchVanilla(ctx, "keybinds", 10);
        settled(ctx);
        String jumpKey = ctx.computeOnClient(mc -> mc.options.keyJump.getTranslatedKeyMessage().getString());
        int[] keyButton = ctx.computeOnClient(mc -> {
            String jump = Component.translatable("key.jump").getString();
            for (UiElement name : doc(mc).queryAll("#rows .entry-name")) {
                if (name.query("label") == null || !jump.equals(name.query("label").text())) continue;
                for (UiElement b : doc(mc).queryAll("#rows .mc-btn")) {
                    if (b.y() == name.y() - 2) return new int[] {b.x() + b.width() / 2, b.y() + b.height() / 2};   // 줄의 첫 버튼 = 키 버튼
                }
            }
            return null;
        });
        check(keyButton != null, "점프 줄과 키 버튼이 있어야 한다");
        clickGui(ctx, keyButton[0], keyButton[1]);
        ctx.waitTicks(3);
        ctx.takeScreenshot("screens-6a-keybinds-waiting");
        ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_J);
        waitUntil(ctx, mc -> mc.options.keyJump.saveString().equals("key.keyboard.j"), "점프 키가 J 로 바뀌어야 한다");
        settled(ctx);
        ctx.takeScreenshot("screens-6-keybinds");
        vanillaScreenshot(ctx, "minecraft:keybinds", "screens-6-keybinds-vanilla");
        clickLabel(ctx, Component.translatable("controls.resetAll").getString());
        waitUntil(ctx, mc -> mc.options.keyJump.isDefault(), "모두 되돌리기로 기본 키(" + jumpKey + ")가 돌아와야 한다");
        ctx.getInput().pressKey(KEY_ESCAPE);
        waitUntil(ctx, mc -> "minecraft:controls".equals(replaced(mc)), "Esc 로 조작 화면에");
        ctx.getInput().pressKey(KEY_ESCAPE);
        waitUntil(ctx, mc -> "minecraft:options".equals(replaced(mc)), "Esc 로 옵션 화면에");
        ctx.getInput().pressKey(KEY_ESCAPE);
        waitUntil(ctx, mc -> "minecraft:title".equals(replaced(mc)), "Esc 로 타이틀에");
    }

    private static Screen bypassedOptions;

    /**
     * code-issues 8.5-8: {@code openVanilla('minecraft:options')} 로 연 바닐라 옵션에서 비디오 설정을 열고 완료를 누르면 같은 옵션 인스턴스로
     * 돌아오는데, 그때도 바닐라로 남는다(전에는 건너뛰기가 한 번만이라 두 번째 가로채기에서 대체됐다). 두 번 왕복한다.
     */
    private void openVanillaStaysVanillaOnReturn(ClientGameTestContext ctx) {
        openTitle(ctx);
        ctx.runOnClient(mc -> {
            Screen cur = mc.gui.screen();
            Screen parent = cur instanceof UiScreen u && u.shadow() != null ? u.shadow().original : cur;
            bypassedOptions = dev.magyul.betteruiux.mc26.screen.VanillaScreens.create("minecraft:options", parent);
            dev.magyul.betteruiux.mc26.screen.ScreenReplacer.openWithoutReplacing(bypassedOptions);
        });
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> mc.gui.screen() == bypassedOptions), "openVanilla 는 바닐라 옵션 화면을 열어야 한다: " + ctx.computeOnClient(this::describe));
        for (int round = 0; round < 2; round++) {
            int[] video = ctx.computeOnClient(mc -> {
                String label = Component.translatable("options.video").getString();
                for (var w : dev.magyul.betteruiux.mc26.screen.VanillaBinding.widgets(mc.gui.screen())) {
                    if (w.getMessage().getString().equals(label)) return new int[] {w.getX() + w.getWidth() / 2, w.getY() + w.getHeight() / 2};
                }
                return null;
            });
            check(video != null, "바닐라 옵션 화면에 비디오 설정 단추가 있어야 한다");
            clickGui(ctx, video[0], video[1]);
            waitUntil(ctx, mc -> "minecraft:video_settings".equals(replaced(mc)), "비디오 설정은 (대체한) 화면으로 열려야 한다");
            settled(ctx);
            clickElement(ctx, "#done");                                       // 완료: VideoSettingsScreen.onClose → setScreen(같은 옵션 인스턴스)
            waitUntil(ctx, mc -> mc.gui.screen() == bypassedOptions, (round + 1) + "번째 완료 뒤 같은 바닐라 옵션 인스턴스로 돌아와야 한다");
            String r = ctx.computeOnClient(mc -> dev.magyul.betteruiux.mc26.screen.ScreenReplacer.lastResult());
            check(r.equals("bypass"), "돌아온 옵션 화면은 건너뛰기로 남아야 한다: " + r);
        }
        bypassedOptions = null;
        openTitle(ctx);
    }

    /**
     * 깨끗한 인스턴스 확인(2026-11-28): 대체한 옵션 화면의 버튼 위에 마우스를 올려도 강조(`.mc-btn:hover`)되지 않았다(두 로더).
     * 진짜 커서를 원래 화면의 "비디오 설정" 버튼 가운데로 옮기고, 문서의 마우스 아래 요소가 그 자리에 묶인 .mc-btn 인지 본다(스크린샷 screens-hover-*).
     * 개발 환경에서는 통과한다(사용자 환경의 증상은 아직 재현하지 못했다).
     */
    private void hoverOnReplacedOptions(ClientGameTestContext ctx) {
        // 사람이 하는 길: 대체한 타이틀에서 옵션 버튼을 눌러 연다
        openTitle(ctx);
        settled(ctx);
        clickVanilla(ctx, "menu.options");
        waitUntil(ctx, mc -> "minecraft:options".equals(replaced(mc)) && !doc(mc).queryAll(".mc-btn").isEmpty(), "옵션이 대체 화면으로 열려야 한다");
        settled(ctx);
        hoverCheck(ctx, "options.video", "screens-hover-options-video");
        // 비디오 설정(스크립트 문서)에 갔다가 Esc 로 돌아와도
        clickVanilla(ctx, "options.video");
        waitUntil(ctx, mc -> "minecraft:video_settings".equals(replaced(mc)), "비디오 설정이 대체 화면으로 열려야 한다");
        settled(ctx);
        ctx.getInput().pressKey(KEY_ESCAPE);
        waitUntil(ctx, mc -> "minecraft:options".equals(replaced(mc)), "옵션으로 돌아와야 한다");
        settled(ctx);
        hoverCheck(ctx, "options.language", "screens-hover-options-back");
        // 목록 화면(비디오 설정)의 줄 안 버튼: 사용자 환경에서 이것들만 강조되지 않았다(완료 버튼은 된다)
        clickVanilla(ctx, "options.video");
        waitUntil(ctx, mc -> "minecraft:video_settings".equals(replaced(mc)) && doc(mc).query("#rows").children().size() > 5, "비디오 설정이 대체 화면으로 열려야 한다");
        settled(ctx);
        int[] row = ctx.computeOnClient(mc -> {
            UiDocument d = doc(mc);
            var widgets = dev.magyul.betteruiux.mc26.screen.VanillaBinding.widgets(((UiScreen) mc.gui.screen()).shadow().original);
            for (UiElement e : d.queryAll("#rows .mc-btn")) {
                String v = e.attr("vanilla");
                if (v == null || !v.startsWith("index:")) continue;
                var w = widgets.get(Integer.parseInt(v.substring(6)));
                if (w.visible && w.active) return new int[] {w.getX() + w.getWidth() / 2, w.getY() + w.getHeight() / 2, Integer.parseInt(v.substring(6))};
            }
            throw new AssertionError("비디오 설정 목록에 버튼이 없다");
        });
        double gs = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
        ctx.getInput().setCursorPos(row[0] * gs, row[1] * gs);
        ctx.waitTicks(3);
        ctx.takeScreenshot("screens-hover-video-row");
        String got = ctx.computeOnClient(mc -> hoverPath(doc(mc)));
        check(got.contains("mc-btn") && got.contains("index:" + row[2]), "목록 줄의 버튼(index:" + row[2] + ") 위의 커서가 그 버튼을 가리켜야 한다(" + row[0] + "," + row[1] + "): " + got);
        ctx.getInput().setCursorPos(1, 1);
        // 깨끗한 인스턴스 확인(2026-11-28): 대체한 옵션 화면에서 Tab 이 반응하지 않았다. 문서가 쓰지 않은 Tab 은 원래 화면이 받아 포커스를 옮기고,
        // 목록은 바닐라처럼 포커스 줄로 스크롤한다
        ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_TAB);
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> ((UiScreen) mc.gui.screen()).shadow().original.getFocused() != null), "Tab 으로 원래 화면의 위젯에 포커스가 가야 한다");
        for (int i = 0; i < 20; i++) ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_TAB);
        ctx.waitTicks(3);
        ctx.takeScreenshot("screens-tab-video-list");
        double scrolled = ctx.computeOnClient(mc -> {
            for (var c : ((UiScreen) mc.gui.screen()).shadow().original.children())
                if (c instanceof net.minecraft.client.gui.components.AbstractScrollArea a) return a.scrollAmount();
            return -1.0;
        });
        check(scrolled > 0, "Tab 을 여러 번 누르면 목록이 포커스 줄을 따라 스크롤해야 한다(scrollAmount=" + scrolled + ")");
        check(ctx.computeOnClient(mc -> doc(mc).queryAll(".mc-btn[vanilla-focused=true]").size() + doc(mc).queryAll(".mc-slider[vanilla-focused=true]").size()) == 1,
                "포커스된 원래 위젯 하나가 문서에서 강조 모양(vanilla-focused)이어야 한다");
        ctx.getInput().pressKey(KEY_ESCAPE);
        waitUntil(ctx, mc -> "minecraft:options".equals(replaced(mc)), "옵션으로 돌아와야 한다");
    }

    private static String hoverPath(UiDocument d) {
        try {
            var f = UiDocument.class.getDeclaredField("hoverNode");
            f.setAccessible(true);
            var n = (dev.magyul.betteruiux.core.xml.UiNode) f.get(d);
            StringBuilder path = new StringBuilder();
            for (var p = n; p != null; p = p.parent()) path.insert(0, "/" + p.tag() + (p.attr("class") == null ? "" : "." + p.attr("class")) + (p.attr("vanilla") == null ? "" : "[" + p.attr("vanilla") + "]"));
            return path.length() == 0 ? "(none)" : path.toString();
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** 월드 안: 대체한 일시정지 메뉴의 옵션 버튼으로 연 옵션에서도 hover 가 된다(사용자는 월드에서 옵션을 열었다). */
    private void hoverInWorldOptions(ClientGameTestContext ctx) {
        settled(ctx);
        clickVanilla(ctx, "menu.options");
        waitUntil(ctx, mc -> "minecraft:options".equals(replaced(mc)) && !doc(mc).queryAll(".mc-btn").isEmpty(), "월드에서 옵션이 대체 화면으로 열려야 한다");
        settled(ctx);
        hoverCheck(ctx, "options.video", "screens-hover-world-options");
        ctx.getInput().setCursorPos(1, 1);
        ctx.getInput().pressKey(KEY_ESCAPE);
        waitUntil(ctx, mc -> "minecraft:pause".equals(replaced(mc)), "옵션에서 Esc 로 일시정지 메뉴로 돌아와야 한다");
    }

    /** 원래 화면에서 번역 키가 key 인 버튼의 화면 가운데(GUI 좌표). */
    private static int[] vanillaButton(ClientGameTestContext ctx, String key) {
        return ctx.computeOnClient(mc -> {
            var original = ((UiScreen) mc.gui.screen()).shadow().original;
            for (var w : dev.magyul.betteruiux.mc26.screen.VanillaBinding.widgets(original)) {
                if (w.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getKey().equals(key)) {
                    return new int[] {w.getX() + w.getWidth() / 2, w.getY() + w.getHeight() / 2};
                }
            }
            throw new AssertionError("원래 화면에 버튼 " + key + " 가 없다");
        });
    }

    private static void clickVanilla(ClientGameTestContext ctx, String key) {
        int[] at = vanillaButton(ctx, key);
        clickGui(ctx, at[0], at[1]);
    }

    /** 진짜 커서를 그 버튼 위로 옮기면 문서의 마우스 아래 요소가 그 자리에 묶인 .mc-btn 이어야 하고, 그 버튼이 강조 그림을 써야 한다. */
    private void hoverCheck(ClientGameTestContext ctx, String key, String shot) {
        int[] at = vanillaButton(ctx, key);
        double gs = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
        ctx.getInput().setCursorPos(at[0] * gs, at[1] * gs);
        ctx.waitTicks(3);
        ctx.takeScreenshot(shot);
        String got = ctx.computeOnClient(mc -> {
            try {
                var f = UiDocument.class.getDeclaredField("hoverNode");          // queryAll 은 :hover 같은 지금 상태를 보지 않는다
                f.setAccessible(true);
                var n = (dev.magyul.betteruiux.core.xml.UiNode) f.get(doc(mc));
                StringBuilder path = new StringBuilder();
                for (var p = n; p != null; p = p.parent()) path.insert(0, "/" + p.tag() + (p.attr("class") == null ? "" : "." + p.attr("class")) + (p.attr("vanilla") == null ? "" : "[" + p.attr("vanilla") + "]"));
                return path.length() == 0 ? "(none)" : path.toString();
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        check(got.contains("mc-btn") && got.contains(key), "버튼 " + key + " 위의 커서가 그 버튼을 가리켜야 한다(" + at[0] + "," + at[1] + "): " + got);
    }

    /** 타이틀 → 싱글플레이: uiux:worlds.list(Promise)로 줄이 생기거나, 월드가 없으면 빈 목록 문구가 나온다. */
    private void worldSelect(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.worldselection.SelectWorldScreen(new TitleScreen())));   // 월드가 없으면 싱글플레이 버튼은 바로 월드 만들기를 연다(바닐라)
        waitUntil(ctx, mc -> "minecraft:select_world".equals(replaced(mc)) && doc(mc).query("#rows") != null, "월드 선택 화면");
        ctx.waitTicks(20);                                                      // 바닐라가 월드 목록을 다 읽고 줄을 다시 만든다(uiux:screen 'vanilla' 이벤트)
        settled(ctx);
        int worlds = ctx.computeOnClient(mc -> dev.magyul.betteruiux.mc26.screen.VanillaBinding.entries(((UiScreen) mc.gui.screen()).shadow().original).size());
        waitUntil(ctx, mc -> doc(mc).queryAll("#rows > *").size() >= worlds, "원래 목록의 줄마다 요소가 있어야 한다(" + worlds + ")");
        boundMatchVanilla(ctx, "select_world", 7);
        ctx.takeScreenshot("screens-7-worlds");
        vanillaScreenshot(ctx, "minecraft:select_world", "screens-7-worlds-vanilla");
        ctx.getInput().pressKey(KEY_ESCAPE);
        waitUntil(ctx, mc -> "minecraft:title".equals(replaced(mc)), "Esc 로 타이틀에");
    }

    /**
     * 타이틀 → 멀티플레이: servers.dat 의 서버가 줄로 나오고, 핑(원래 화면이 한다) 결과 MOTD 가 rich-text 로 들어오며,
     * 줄을 골라 지우기 → 바닐라 확인 창 → 지우기로 목록에서 빠진다.
     */
    private void multiplayer(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> {
            var list = new net.minecraft.client.multiplayer.ServerList(mc);
            list.load();
            list.add(new net.minecraft.client.multiplayer.ServerData("GT Server", "127.0.0.1:1", net.minecraft.client.multiplayer.ServerData.Type.OTHER), false);
            list.save();
            mc.options.skipMultiplayerWarning = true;                       // 버튼은 바닐라 버튼이라 처음이면 경고 화면(SafetyScreen)부터 연다
        });
        openTitle(ctx);
        clickElement(ctx, "#multiplayer");
        waitUntil(ctx, mc -> "minecraft:multiplayer".equals(replaced(mc)) && doc(mc).queryAll(".server-row .name").stream()
                .anyMatch(l -> "GT Server".equals(l.text())), "추가한 서버 줄이 있어야 한다");
        waitUntil(ctx, mc -> doc(mc).queryAll(".server-row .motd").stream().anyMatch(r -> r.attr("json") != null && r.attr("json").length() > 4),
                "핑 결과(MOTD)가 rich-text 로 들어와야 한다");
        boundMatchVanilla(ctx, "multiplayer", 8);
        clickLabel(ctx, "GT Server");                                           // 줄 고르기(목록이 받는다)
        waitUntil(ctx, mc -> doc(mc).queryAll(".server-row[vanilla-selected=true]").size() == 1, "고른 줄 표시");
        settled(ctx);
        ctx.takeScreenshot("screens-8-multiplayer");
        vanillaScreenshot(ctx, "minecraft:multiplayer", "screens-8-multiplayer-vanilla");
        clickLabel(ctx, "GT Server");
        settled(ctx);
        clickElement(ctx, "#delete");
        waitUntil(ctx, mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.ConfirmScreen, "바닐라 지우기 확인 창");
        int[] yes = ctx.computeOnClient(mc -> {
            for (var w : dev.magyul.betteruiux.mc26.screen.VanillaBinding.widgets(mc.gui.screen())) {
                if (w.getMessage().getString().equals(Component.translatable("selectServer.deleteButton").getString())) return new int[] {w.getX() + 5, w.getY() + 5};
            }
            return null;
        });
        check(yes != null, "확인 창의 지우기 버튼");
        clickGui(ctx, yes[0], yes[1]);
        waitUntil(ctx, mc -> {
            var list = new net.minecraft.client.multiplayer.ServerList(mc);
            list.load();
            return list.get("127.0.0.1:1") == null;
        }, "확인 창에서 지우면 servers.dat 에서 빠져야 한다");
        waitUntil(ctx, mc -> "minecraft:multiplayer".equals(replaced(mc)) && doc(mc).queryAll(".server-row .name").stream()
                .noneMatch(l -> "GT Server".equals(l.text())), "줄이 사라져야 한다(목록이 바뀌면 다시 만든다)");
        ctx.getInput().pressKey(KEY_ESCAPE);
        waitUntil(ctx, mc -> "minecraft:title".equals(replaced(mc)), "Esc 로 타이틀에");
    }

    /** 다른 모드가 상속해 바꾼 타이틀 화면은 바닐라 id 를 받지 않으므로 대체하지 않는다. */
    private void subclassIsLeftAlone(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> mc.gui.setScreen(new TitleScreen() { }));
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof TitleScreen), "상속한 화면은 그대로여야 한다: " + ctx.computeOnClient(this::describe));
    }

    /** foreignWidgets = vanilla 이고 화면에 <mod-widgets> 가 없으면, 다른 모드의 버튼이 있을 때 바닐라 화면을 쓴다. */
    private void vanillaPolicyKeepsVanillaScreen(ClientGameTestContext ctx) {
        write(packs.resolve("gt_screens/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:title\": \"title.uiml\"}, \"foreignWidgets\": \"vanilla\"}");
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        config(Map.of("screens.packs", "\"packs:gt_screens\""));
        openTitle(ctx);
        check(ctx.computeOnClient(mc -> mc.gui.screen() != null && mc.gui.screen().getClass() == TitleScreen.class),
                "모드 버튼이 있으면 바닐라 타이틀이 열려야 한다: " + ctx.computeOnClient(this::describe));
        addModButton = false;
        openTitle(ctx);
        check("minecraft:title".equals(ctx.computeOnClient(mc -> replaced(mc))), "모드 버튼이 없으면 대체된다: " + ctx.computeOnClient(this::describe));
        addModButton = true;
    }

    /** overlay(기본): 놓을 자리가 없으면 원래 좌표에 그대로 그리고 입력도 받는다. */
    private void overlayPolicyDrawsAtOriginalPlace(ClientGameTestContext ctx) {
        write(packs.resolve("gt_screens/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:title\": \"title.uiml\"}}");
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        openTitle(ctx);
        check("minecraft:title".equals(ctx.computeOnClient(mc -> replaced(mc))), "overlay 정책이면 대체된다");
        ctx.waitTicks(2);
        Button b = modButton;
        check(ctx.computeOnClient(mc -> b.getX() == 10 && b.getY() == 10), "원래 좌표(10,10)에 있어야 한다: " + b.getX() + "," + b.getY());
        int before = modClicks.get();
        clickGui(ctx, 15, 15);
        ctx.waitFor(mc -> modClicks.get() > before);
        ctx.takeScreenshot("screens-3-overlay");
        config(Map.of("screens.packs", "\"better_uiux:vanilla\""));
    }

    /** 일시정지 화면: 대체되고, 게임이 멈추고, Esc 로 게임에 돌아간다. */
    private void pauseIsReplaced(ClientGameTestContext ctx) {
        addModButton = false;
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            creativeInventoryIsNotReplaced(ctx, world);
            containers(ctx, world);
            narrowRecipeBookWithBlur(ctx);
            returnToReplacedContainer(ctx, world);
            ownInputScreensStayVanilla(ctx, world);
            hudChatAdvancements(ctx, world);
            ctx.runOnClient(mc -> mc.gui.setScreen(new PauseScreen(true)));
            ctx.waitFor(mc -> "minecraft:pause".equals(replaced(mc)));
            ctx.waitFor(mc -> mc.gui.screen().isPauseScreen() && mc.isPaused());
            waitUntil(ctx, mc -> text(mc, "#disconnect-label").equals(net.minecraft.network.chat.Component.translatable("menu.returnToMenu").getString()),
                    "싱글플레이 문구(바닐라 버튼 글자를 따른다)여야 한다");
            boundMatchVanilla(ctx, "pause", 8);
            blockedPaths(ctx, "pause");
            check(ctx.computeOnClient(mc -> doc(mc).warnings()).isEmpty(), "경고가 없어야 한다: " + ctx.computeOnClient(mc -> doc(mc).warnings()));
            ctx.takeScreenshot("screens-4-pause");
            hoverInWorldOptions(ctx);
            ctx.runOnClient(mc -> mc.gui.setScreen(new PauseScreen(true)));
            ctx.waitFor(mc -> "minecraft:pause".equals(replaced(mc)));
            ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.screen.ScreenReplacer.openWithoutReplacing(new PauseScreen(true)));
            ctx.waitTicks(3);
            ctx.takeScreenshot("screens-4-pause-vanilla");                     // 바닐라와 나란히 비교할 원본
            ctx.runOnClient(mc -> mc.gui.setScreen(new PauseScreen(true)));
            ctx.waitFor(mc -> "minecraft:pause".equals(replaced(mc)));
            ctx.getInput().pressKey(KEY_ESCAPE);
            ctx.waitFor(mc -> mc.gui.screen() == null);
        }
    }

    /**
     * 컨테이너(M4): 인벤토리·상자·화로가 uiml 화면으로 바뀌고, 슬롯은 문서 자리로 옮겨지며, 클릭은 바닐라가 처리해 실제로 아이템이 옮겨진다.
     */
    private void containers(ClientGameTestContext ctx, TestSingleplayerContext world) {
        world.getServer().runCommand("clear @a");
        world.getServer().runCommand("give @a minecraft:diamond 5");
        ctx.waitFor(mc -> mc.player.getInventory().countItem(net.minecraft.world.item.Items.DIAMOND) == 5);
        // 인벤토리: 핫바 첫 칸(슬롯 36)의 다이아몬드를 집어 가방 첫 칸(슬롯 9)에 놓는다
        ctx.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
        waitUntil(ctx, mc -> "minecraft:inventory".equals(replacedAny(mc)), "인벤토리가 대체돼야 한다");
        settled(ctx);
        ctx.waitTicks(2);
        int[] from = slotCenter(ctx, 36), to = slotCenter(ctx, 9);
        check(from[0] > 0 && to[0] > 0, "슬롯 36/9 가 화면 안에 있어야 한다: " + from[0] + "," + from[1] + " / " + to[0] + "," + to[1]);
        clickGui(ctx, from[0], from[1]);
        waitUntil(ctx, mc -> !mc.player.containerMenu.getCarried().isEmpty(), "바닐라 클릭으로 아이템을 집어야 한다");
        clickGui(ctx, to[0], to[1]);
        waitUntil(ctx, mc -> mc.player.inventoryMenu.getSlot(9).getItem().is(net.minecraft.world.item.Items.DIAMOND), "가방 첫 칸에 놓여야 한다");
        containerMatchesVanilla(ctx, "inventory");
        ctx.takeScreenshot("screens-9-inventory");
        // 레시피 책: 버튼(원래 화면의 버튼)을 누르면 원래 화면의 레시피 책이 열리고 GUI 영역이 옆으로 간다
        clickElement(ctx, "#recipe-book");
        waitUntil(ctx, mc -> {
            var c = (dev.magyul.betteruiux.mc26.screen.UiContainerScreen) mc.gui.screen();
            return dev.magyul.betteruiux.mc26.screen.UiContainerScreen.origin(c)[0] > (c.width - 176) / 2;
        }, "레시피 책을 열면 GUI 영역이 오른쪽으로 가야 한다");
        containerMatchesVanilla(ctx, "inventory(recipe book)");
        ctx.takeScreenshot("screens-9b-inventory-recipes");
        clickElement(ctx, "#recipe-book");                                    // 닫아 둔다(설정이 남는다)
        ctx.waitTicks(3);
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
        ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.screen.ScreenReplacer.openWithoutReplacing(
                new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
        ctx.waitTicks(3);
        ctx.takeScreenshot("screens-9-inventory-vanilla");
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);

        // 상자(3줄): 내장 상자 문서는 1대1(vanilla-slots)이라 슬롯은 바닐라 자리이고 위쪽 배경이 containerRows 를 따른다. Shift+클릭으로 다이아몬드를 상자로 옮긴다
        world.getServer().runOnServer(server -> server.getPlayerList().getPlayers().get(0).openMenu(new net.minecraft.world.SimpleMenuProvider(
                (id, inv, p) -> net.minecraft.world.inventory.ChestMenu.threeRows(id, inv), Component.literal("GT Chest"))));
        waitUntil(ctx, mc -> "minecraft:container/generic_9x3".equals(replacedAny(mc)) && "GT Chest".equals(guiTitle(mc)), "상자가 대체되고 제목이 채워져야 한다");
        containerMatchesVanilla(ctx, "chest");
        settled(ctx);
        // 허용 목록(screen-replace-plan 7-1): 내장 상자 문서가 읽는 필드는 계속 풀리고, 게임 내부로 가는 경로는 막힌다
        String chestTop = ctx.computeOnClient(mc -> {
            var e = doc(mc).query(".chest-top");
            return e == null ? "-" : String.valueOf(e.height());
        });
        check(chestTop.equals(String.valueOf(3 * 18 + 17)), "상자 위쪽 높이는 containerRows 를 따라야 한다(3줄 = 71): " + chestTop);
        blockedPaths(ctx, "chest");
        devToolsSeeContainer(ctx, world);
        ctx.waitTicks(2);
        int playerSlot = ctx.computeOnClient(mc -> {
            var m = mc.player.containerMenu;
            for (int i = 0; i < m.slots.size(); i++) if (m.slots.get(i).getItem().is(net.minecraft.world.item.Items.DIAMOND)) return i;
            return -1;
        });
        check(playerSlot >= 27, "다이아몬드는 플레이어 칸(27 이상)에 있어야 한다: " + playerSlot);
        int[] at = slotCenter(ctx, playerSlot);
        ctx.takeScreenshot("screens-10a-chest-before");
        String slotInfo = "slot " + playerSlot + " at " + at[0] + "," + at[1] + " chest0 at " + slotCenter(ctx, 0)[0] + "," + slotCenter(ctx, 0)[1];
        // 게임테스트의 holdShift 는 마우스 이벤트의 수정 키로 가지 않아서, Shift 가 붙은 클릭 이벤트를 화면에 직접 보낸다(바닐라 Shift+클릭 경로)
        ctx.runOnClient(mc -> {
            var ev = new net.minecraft.client.input.MouseButtonEvent(at[0], at[1],
                    new net.minecraft.client.input.MouseButtonInfo(MOUSE_BUTTON_LEFT, com.mojang.blaze3d.platform.InputConstants.MOD_SHIFT));
            mc.gui.screen().mouseClicked(ev, false);
            mc.gui.screen().mouseReleased(ev);
        });
        ctx.waitTicks(3);
        String after = ctx.computeOnClient(mc -> " carried=" + mc.player.containerMenu.getCarried() + " slot27=" + mc.player.containerMenu.getSlot(27).getItem()
                + " slot0=" + mc.player.containerMenu.getSlot(0).getItem() + " menu=" + mc.player.containerMenu.getClass().getSimpleName());
        waitUntil(ctx, mc -> mc.player.containerMenu.getSlot(0).getItem().is(net.minecraft.world.item.Items.DIAMOND), "Shift+클릭으로 상자 첫 칸에 옮겨져야 한다(" + slotInfo + after + ")");
        ctx.takeScreenshot("screens-10-chest");
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
        vanillaContainerScreenshot(ctx, world, (id, inv, p) -> net.minecraft.world.inventory.ChestMenu.threeRows(id, inv), "GT Chest", "screens-10-chest-vanilla");

        // 화로
        world.getServer().runOnServer(server -> server.getPlayerList().getPlayers().get(0).openMenu(new net.minecraft.world.SimpleMenuProvider(
                (id, inv, p) -> new net.minecraft.world.inventory.FurnaceMenu(id, inv), Component.literal("GT Furnace"))));
        waitUntil(ctx, mc -> "minecraft:container/furnace".equals(replacedAny(mc)) && "GT Furnace".equals(guiTitle(mc)), "화로가 대체돼야 한다");
        containerMatchesVanilla(ctx, "furnace");
        settled(ctx);
        String furnace = ctx.computeOnClient(mc -> {
            var burn = doc(mc).query(".burn-clip");
            var lit = doc(mc).query(".lit");
            return (burn == null ? "-" : burn.width()) + " " + (lit == null ? "-" : lit.attr("vanilla-value"));
        });
        check(furnace.equals("0 false"), "화로 화살표 폭은 getBurnProgress(0), 불꽃은 isLit(false) 를 따라야 한다: " + furnace);
        ctx.takeScreenshot("screens-11-furnace");
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
        vanillaContainerScreenshot(ctx, world, (id, inv, p) -> new net.minecraft.world.inventory.FurnaceMenu(id, inv), "GT Furnace", "screens-11-furnace-vanilla");
    }

    /**
     * screen-replace-plan 6.1(code-issues 8.6-16): 대체된 상자가 열린 동안 {@code UiApi.current()}, {@code /uiux screens}, 편집기 브리지의
     * {@code state}·{@code dom} 이 상자 문서를 본다. 상자가 열린 동안 서버가 새 상태 키를 보내면 {@code {server.키}} 가 상자 문서에 묶인다.
     */
    private void devToolsSeeContainer(ClientGameTestContext ctx, TestSingleplayerContext world) {
        String chestId = ctx.computeOnClient(mc -> ((dev.magyul.betteruiux.mc26.screen.UiHostScreen) mc.gui.screen()).uiId());
        check(ctx.computeOnClient(mc -> UiApi.current() != null && UiApi.current() == doc(mc)), "UiApi.current() 는 대체된 상자의 문서여야 한다");
        java.util.List<String> lines = ctx.computeOnClient(mc -> dev.magyul.betteruiux.mc26.screen.ScreenReplacer.commandLines());
        // "마지막으로 연 화면" 줄(cmd.last)도 상자 id 와 문서 id 를 담으므로, 지금 화면 줄(cmd.replaced) 그 자체를 맞춘다.
        // 위젯 정책 칸만 표시로 비워 두고 그 앞뒤가 같은 줄을 찾는다
        String[] replacedLine = ctx.computeOnClient(mc -> dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.screens.cmd.replaced",
                "minecraft:container/generic_9x3", net.minecraft.client.gui.screens.inventory.ContainerScreen.class.getName(), chestId, "\u0001")
                .split("\u0001", -1));
        check(lines.stream().anyMatch(l -> l.startsWith(replacedLine[0]) && l.endsWith(replacedLine[1])),
                "/uiux screens 의 지금 화면 줄은 상자를 대체된 화면으로 보여야 한다(" + String.join("…", replacedLine) + "): " + lines);
        // 대체된 컨테이너 화면도 다시 읽는다(screen-replace-plan 6.2): 같은 호스트·같은 메뉴에서 문서만 바뀌고, 브리지는 상자 문서 id 로 답한다
        Object hostBefore = ctx.computeOnClient(mc -> mc.gui.screen());
        Object menuBefore = ctx.computeOnClient(mc -> mc.player.containerMenu);
        UiDocument docBefore = ctx.computeOnClient(ScreenReplaceClientGameTest::doc);
        Map<String, Object> reload = offThread(ctx, () -> GameBridge.handle("reload", Map.of()));
        check(chestId.equals(reload.get("reloaded")), "대체된 상자에 브리지 reload 는 상자 문서 id 로 답해야 한다: " + reload);
        check(ctx.computeOnClient(mc -> mc.gui.screen() == hostBefore && mc.player.containerMenu == menuBefore && doc(mc) != docBefore),
                "브리지 reload 는 같은 호스트·같은 메뉴에서 문서를 새로 읽어야 한다");
        Map<String, Object> state = offThread(ctx, () -> GameBridge.handle("state", Map.of()));
        check(chestId.equals(state.get("screen")), "브리지 state 의 screen 은 상자 문서여야 한다: " + state);
        Map<String, Object> dom = offThread(ctx, () -> GameBridge.handle("dom", Map.of()));
        check(chestId.equals(dom.get("screen")) && dom.get("root") != null, "브리지 dom 은 상자 문서의 트리여야 한다: " + dom.get("screen"));
        world.getServer().runOnServer(server -> {
            try {
                dev.magyul.betteruiux.mc26.sync.ServerSync.set(server.getPlayerList().getPlayers().get(0), "gt_chest_key", "gt-chest-value");
            } catch (dev.magyul.betteruiux.core.sync.SyncException e) {
                throw new AssertionError(e);
            }
        });
        waitUntil(ctx, mc -> doc(mc) != null && "gt-chest-value".equals(doc(mc).data("server.gt_chest_key")),
                "상자가 열린 동안 받은 서버 상태 키가 상자 문서에 묶여야 한다");
    }

    /**
     * 크리에이티브(screen-replace-plan 2.1, code-issues 2.4): 내장 팩이 {@code minecraft:inventory} 를 대체해도 크리에이티브에서 E 는 바닐라
     * 크리에이티브 화면을 열고 튕기지 않는다(전에는 다음 틱 레시피 책 NPE). {@code class:} 로 크리에이티브 화면을 적어도 대체하지 않고,
     * 열고 닫아도 {@code inventoryMenu} 의 리스너가 새지 않는다. 서바이벌로 돌아오면 인벤토리는 다시 대체된다.
     */
    private void creativeInventoryIsNotReplaced(ClientGameTestContext ctx, TestSingleplayerContext world) {
        String creativeClass = net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen.class.getName();
        write(packs.resolve("gt_creative/manifest.json"), "{\"format\": 1, \"replaces\": {\"class:" + creativeClass + "\": \"creative.uiml\"}}");
        write(packs.resolve("gt_creative/creative.uiml"), "<screen vanilla-slots=\"true\"><label text=\"gt creative\"/></screen>");
        config(Map.of("screens.packs", "\"packs:gt_creative,better_uiux:vanilla\""));
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        world.getServer().runCommand("gamemode creative @a");
        ctx.waitFor(mc -> mc.player.hasInfiniteMaterials());
        // 검사 자체: init 을 돌리지 않으므로 안쪽 화면이 열리지 않는다
        String direct = ctx.computeOnClient(mc -> {
            Screen s = new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player);
            Screen out = dev.magyul.betteruiux.mc26.screen.ScreenReplacer.intercept(s);
            return (out == s ? "same " : "other ") + dev.magyul.betteruiux.mc26.screen.ScreenReplacer.lastResult();
        });
        check(direct.equals("same kept (creative)"), "크리에이티브의 InventoryScreen 은 형식 검사로 그대로 둬야 한다: " + direct);
        int listeners = ctx.computeOnClient(ScreenReplaceClientGameTest::inventoryListeners);
        var keyInventory = ctx.computeOnClient(mc -> mc.options.keyInventory);
        for (int i = 0; i < 3; i++) {
            ctx.getInput().pressKey(keyInventory);
            ctx.waitTicks(10);                                                // 전에는 이 사이(다음 틱)에 튕겼다
            String now = ctx.computeOnClient(this::describe);
            check(now.equals(creativeClass), "E 는 바닐라 크리에이티브 화면을 열어야 한다: " + now);
            ctx.getInput().pressKey(KEY_ESCAPE);
            ctx.waitFor(mc -> mc.gui.screen() == null);
            check(ctx.computeOnClient(mc -> mc.player.containerMenu == mc.player.inventoryMenu), "닫으면 containerMenu 가 inventoryMenu 로 돌아와야 한다");
        }
        int after = ctx.computeOnClient(ScreenReplaceClientGameTest::inventoryListeners);
        check(after == listeners, "열고 닫아도 inventoryMenu 리스너가 새면 안 된다: " + listeners + " -> " + after);
        world.getServer().runCommand("gamemode survival @a");
        ctx.waitFor(mc -> !mc.player.hasInfiniteMaterials());
        ctx.getInput().pressKey(keyInventory);
        waitUntil(ctx, mc -> "minecraft:inventory".equals(replacedAny(mc)), "서바이벌로 돌아오면 인벤토리가 다시 대체돼야 한다");
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
        config(Map.of("screens.packs", "\"better_uiux:vanilla\""));
        ctx.runOnClient(mc -> UiApi.reloadPacks());
    }

    /**
     * 좁은 창 + 레시피 책 + 기본 {@code use}(blur) 의 1대1 인벤토리(screen-replace-plan 5.1): 전에는 문서 배경을 한 프레임에 두 번 그려
     * "Can only blur once per frame" 으로 게임이 튕겼다. 내장 문서는 {@code use="none"} 이라 이 팩을 따로 쓴다.
     */
    private void narrowRecipeBookWithBlur(ClientGameTestContext ctx) {
        write(packs.resolve("gt_narrow/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:inventory\": \"inv.uiml\"}}");
        write(packs.resolve("gt_narrow/inv.uiml"), "<screen vanilla-slots=\"true\"><label id=\"n\" text=\"narrow\"/></screen>");
        config(Map.of("screens.packs", "\"packs:gt_narrow\""));
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        int prevScale = ctx.computeOnClient(mc -> mc.options.guiScale().get());
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(3);
            mc.player.getRecipeBook().setOpen(net.minecraft.world.inventory.RecipeBookType.CRAFTING, true);
        });
        ctx.getInput().resizeWindow(1024, 768);                                // GUI 배율 3 이면 너비 341 < 379: 바닐라가 "좁다" 로 본다
        ctx.waitTicks(3);
        try {
            ctx.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
            waitUntil(ctx, mc -> "minecraft:inventory".equals(replacedAny(mc)), "인벤토리가 gt_narrow 문서로 대체돼야 한다");
            boolean narrowOpen = ctx.computeOnClient(mc -> {
                var o = ((dev.magyul.betteruiux.mc26.screen.UiContainerScreen) mc.gui.screen()).shadow().original;
                try {
                    var f = net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen.class.getDeclaredField("widthTooNarrow");
                    f.setAccessible(true);
                    var rbf = net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen.class.getDeclaredField("recipeBookComponent");
                    rbf.setAccessible(true);
                    return (Boolean) f.get(o) && ((net.minecraft.client.gui.screens.recipebook.RecipeBookComponent<?>) rbf.get(o)).isVisible();
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
            });
            check(narrowOpen, "레시피 책이 열리고 창이 좁아야 이 시험이 뜻이 있다");
            ctx.waitTicks(10);                                                  // 전에는 첫 프레임에 튕겼다
            check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof dev.magyul.betteruiux.mc26.screen.UiContainerScreen), "좁은 창의 레시피 책에서도 화면이 그대로여야 한다");
            ctx.takeScreenshot("screens-9c-inventory-narrow-recipes");
            ctx.getInput().pressKey(KEY_ESCAPE);                              // 좁은 창에서는 첫 Esc 가 화면을 가린 책을 닫는다(바닐라와 같다)
            ctx.waitTicks(2);
            check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof dev.magyul.betteruiux.mc26.screen.UiContainerScreen), "첫 Esc 는 책만 닫아야 한다");
            ctx.getInput().pressKey(KEY_ESCAPE);
            ctx.waitFor(mc -> mc.gui.screen() == null);
        } finally {
            ctx.runOnClient(mc -> {
                mc.player.getRecipeBook().setOpen(net.minecraft.world.inventory.RecipeBookType.CRAFTING, false);
                mc.options.guiScale().set(prevScale);
            });
            ctx.getInput().resizeWindow(1920, 1080);
            ctx.waitTicks(3);
            config(Map.of("screens.packs", "\"better_uiux:vanilla\""));
            ctx.runOnClient(mc -> UiApi.reloadPacks());
        }
    }

    private static dev.magyul.betteruiux.mc26.screen.UiContainerScreen returnHost;

    /**
     * screen-replace-plan 2.2(code-issues 8.5-14): 대체된 인벤토리 위에 옵션·팩 자식 화면·오류 화면을 열었다가 돌아오면 같은 호스트가 다시 열린다.
     * 전에는 호스트를 컨테이너 화면으로 보고 그 위에 호스트를 하나 더 만들어 레시피 책·스크립트 상태를 잃었다. 그리고 4.7(8.5-26): 문서 단추를
     * 누른 채 다른 화면에 갔다 오면 첫 뗌을 문서가 삼켜 든 아이템을 칸에 놓지 못했다.
     */
    private void returnToReplacedContainer(ClientGameTestContext ctx, TestSingleplayerContext world) {
        // class: 로 우리 호스트를 노려도 다시 대체하지 않는다(intercept 의 UiHostScreen 검사. containerId 검사만으로는 막히지 않는다)
        write(packs.resolve("gt_return/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:inventory\": \"inv.uiml\", \"class:"
                + dev.magyul.betteruiux.mc26.screen.UiContainerScreen.class.getName() + "\": \"inv.uiml\"}}");
        write(packs.resolve("gt_return/inv.uiml"), """
                <screen vanilla-slots="true" use="none">
                  <stack class="gui" vanilla="screen" />
                  <stack id="recipe-book" vanilla="type:ImageButton" vanilla-render="true" />
                  <button id="press" style="position: fixed; left: 2px; top: 2px; width: 40px; height: 20px"><label text="press" /></button>
                  <label id="runs" text="0" style="position: fixed; left: 2px; top: 30px" />
                  <script>const r = document.getElementById('runs'); r.setAttribute('text', String(Number(r.getAttribute('text')) + 1));</script>
                </screen>
                """);
        config(Map.of("screens.packs", "\"packs:gt_return,better_uiux:vanilla\""));
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        world.getServer().runCommand("clear @a");
        world.getServer().runCommand("give @a minecraft:diamond 3");           // 핫바 첫 칸(인벤토리 메뉴 36)
        ctx.waitFor(mc -> mc.player.getInventory().countItem(net.minecraft.world.item.Items.DIAMOND) == 3);
        try {
            ctx.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
            waitUntil(ctx, mc -> mc.gui.screen() instanceof dev.magyul.betteruiux.mc26.screen.UiContainerScreen c && "packs:gt_return/inv".equals(c.uiId())
                    && "1".equals(text(mc, "#runs")), "인벤토리가 gt_return 문서로 대체되고 스크립트가 한 번 돌아야 한다");
            settled(ctx);
            returnHost = ctx.computeOnClient(mc -> (dev.magyul.betteruiux.mc26.screen.UiContainerScreen) mc.gui.screen());
            String self = ctx.computeOnClient(mc -> {
                Screen out = dev.magyul.betteruiux.mc26.screen.ScreenReplacer.intercept(returnHost);
                return (out == returnHost ? "same " : "other ") + dev.magyul.betteruiux.mc26.screen.VanillaScreens.id(returnHost);
            });
            check(self.startsWith("same class:"), "대체 화면은 다시 가로채지 않고 메뉴 id 도 받지 않아야 한다: " + self);

            // 옵션(내장 팩이 대체) → Esc: OptionsScreen.onClose 가 같은 호스트로 setScreen 한다
            ctx.runOnClient(mc -> returnHost.document().query("#runs").setAttr("text", "stale"));   // 옛 문서가 남으면 "stale" 그대로다
            ctx.runOnClient(mc -> mc.gui.setScreen(new OptionsScreen(returnHost, mc.options)));
            waitUntil(ctx, mc -> "minecraft:options".equals(replaced(mc)), "옵션이 (대체한) 화면으로 열려야 한다");
            ctx.getInput().pressKey(KEY_ESCAPE);
            waitUntil(ctx, mc -> mc.gui.screen() == returnHost, "옵션에서 Esc 로 같은 호스트에 돌아와야 한다");
            check(ctx.computeOnClient(mc -> returnHost.shadow().original instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen),
                    "그림자의 원래 화면은 여전히 InventoryScreen 이어야 한다(겹친 호스트가 아니어야 한다)");
            // 스크립트가 있는 문서는 돌아올 때 새로 읽어 처음부터 시작한다(같은 문서에 다시 붙이면 onInit 이 만든 요소가 겹쳤다, 2026-11-28)
            waitUntil(ctx, mc -> "1".equals(text(mc, "#runs")), "돌아오면 문서를 새로 읽어 스크립트가 한 번만 돌아야 한다");
            settled(ctx);
            int left = ctx.computeOnClient(mc -> dev.magyul.betteruiux.mc26.screen.UiContainerScreen.origin(returnHost)[0]);
            clickElement(ctx, "#recipe-book");
            waitUntil(ctx, mc -> dev.magyul.betteruiux.mc26.screen.UiContainerScreen.origin(returnHost)[0] > left, "돌아온 뒤에도 레시피 책 단추가 원래 화면의 책을 열어야 한다");
            clickElement(ctx, "#recipe-book");
            waitUntil(ctx, mc -> dev.magyul.betteruiux.mc26.screen.UiContainerScreen.origin(returnHost)[0] == left, "레시피 책을 닫는다");

            // 팩 자식 화면(screen.open 과 같은 경로) → Esc
            ctx.runOnClient(mc -> returnHost.document().query("#runs").setAttr("text", "stale"));   // 돌아오면 새로 읽은 문서는 다시 1
            ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.UiOpener.openChild("packs:gt_screens/title", returnHost));
            waitUntil(ctx, mc -> mc.gui.screen() instanceof UiScreen u && "packs:gt_screens/title".equals(u.uiId()), "팩 자식 화면이 열려야 한다");
            ctx.getInput().pressKey(KEY_ESCAPE);
            waitUntil(ctx, mc -> mc.gui.screen() == returnHost && "1".equals(text(mc, "#runs")), "자식 화면에서 Esc 로 같은 호스트에 돌아와야 한다");

            // 오류 화면(DevErrors.openFailed 의 부모 경로) → 닫기
            ctx.runOnClient(mc -> returnHost.document().query("#runs").setAttr("text", "stale"));
            ctx.runOnClient(mc -> mc.gui.setScreen(new dev.magyul.betteruiux.mc26.screen.UiErrorScreen(returnHost, java.util.List.of())));
            ctx.waitFor(mc -> mc.gui.screen() instanceof dev.magyul.betteruiux.mc26.screen.UiErrorScreen);
            ctx.runOnClient(mc -> mc.gui.screen().onClose());
            waitUntil(ctx, mc -> mc.gui.screen() == returnHost && "1".equals(text(mc, "#runs")), "오류 화면을 닫으면 같은 호스트에 돌아와야 한다");
            settled(ctx);

            // 4.7: 다이아몬드를 든 채 문서 단추를 누르고(떼지 않음) 다른 화면에 갔다 온다. 돌아와 빈 칸을 누르면 놓여야 한다
            int[] from = slotCenter(ctx, 36), to = slotCenter(ctx, 9);
            clickGui(ctx, from[0], from[1]);
            waitUntil(ctx, mc -> mc.player.containerMenu.getCarried().is(net.minecraft.world.item.Items.DIAMOND), "다이아몬드를 집어야 한다");
            boolean pressed = ctx.computeOnClient(mc -> {
                UiElement b = doc(mc).query("#press");
                var ev = new net.minecraft.client.input.MouseButtonEvent(b.x() + b.width() / 2.0, b.y() + b.height() / 2.0,
                        new net.minecraft.client.input.MouseButtonInfo(MOUSE_BUTTON_LEFT, 0));
                boolean took = returnHost.mouseClicked(ev, false);
                boolean flag = docPressed(returnHost);
                mc.gui.setScreen(new OptionsScreen(returnHost, mc.options));     // pointerdown 처리기가 다른 화면을 연 것과 같다
                return took && flag;
            });
            check(pressed, "문서 단추가 누름을 받아야 이 시험이 뜻이 있다");
            waitUntil(ctx, mc -> "minecraft:options".equals(replaced(mc)), "옵션이 열려야 한다");
            ctx.getInput().pressKey(KEY_ESCAPE);
            waitUntil(ctx, mc -> mc.gui.screen() == returnHost, "옵션에서 같은 호스트로 돌아와야 한다");
            check(!ctx.computeOnClient(mc -> docPressed(returnHost)), "돌아온 호스트에 문서 누름이 남으면 안 된다");
            check(ctx.computeOnClient(mc -> mc.player.containerMenu.getCarried().is(net.minecraft.world.item.Items.DIAMOND)), "다른 화면에 갔다 와도 다이아몬드를 들고 있어야 한다");
            clickGui(ctx, to[0], to[1]);
            waitUntil(ctx, mc -> mc.player.containerMenu.getCarried().isEmpty()
                    && mc.player.inventoryMenu.getSlot(9).getItem().is(net.minecraft.world.item.Items.DIAMOND), "돌아와 칸을 누르면 든 다이아몬드가 놓여야 한다");
            ctx.getInput().pressKey(KEY_ESCAPE);
            ctx.waitFor(mc -> mc.gui.screen() == null);
        } finally {
            returnHost = null;
            ctx.runOnClient(mc -> mc.gui.setScreen(null));
            config(Map.of("screens.packs", "\"better_uiux:vanilla\""));
            ctx.runOnClient(mc -> UiApi.reloadPacks());
        }
    }

    private static boolean docPressed(dev.magyul.betteruiux.mc26.screen.UiContainerScreen s) {
        try {
            var f = dev.magyul.betteruiux.mc26.screen.UiContainerScreen.class.getDeclaredField("docPressed");
            f.setAccessible(true);
            return f.getBoolean(s);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /**
     * 2.3 1단계·2.4: 하위 클래스가 자기 입력·슬롯 처리를 가진 컨테이너 화면(마법 부여대 …)과 슬롯 없는 메뉴 화면(독서대)은 팩이 적어도 바닐라로 둔다.
     * 시그니처로 보므로 말·노틸러스 화면({@code extractSlot} 다른 오버로드)과 내장 셋은 계속 대체할 수 있다.
     */
    private void ownInputScreensStayVanilla(ClientGameTestContext ctx, TestSingleplayerContext world) {
        String pkg = "net.minecraft.client.gui.screens.inventory.";
        String[] own = {"EnchantmentScreen", "StonecutterScreen", "LoomScreen", "MerchantScreen", "CrafterScreen", "AnvilScreen"};
        String[] plain = {"ContainerScreen", "InventoryScreen", "FurnaceScreen", "BlastFurnaceScreen", "SmokerScreen", "CraftingScreen", "ShulkerBoxScreen",
                "HopperScreen", "DispenserScreen", "BrewingStandScreen", "CartographyTableScreen", "GrindstoneScreen", "BeaconScreen", "SmithingScreen",
                "HorseInventoryScreen"};
        StringBuilder bad = new StringBuilder();
        for (String n : own) if (dev.magyul.betteruiux.mc26.screen.ScreenReplacer.ownInput(cls(pkg + n)).isEmpty()) bad.append(' ').append(n).append("=none");
        for (String n : plain) {
            var m = dev.magyul.betteruiux.mc26.screen.ScreenReplacer.ownInput(cls(pkg + n));
            if (!m.isEmpty()) bad.append(' ').append(n).append('=').append(m);
        }
        check(bad.length() == 0, "자기 입력이 있는 화면 분류가 맞아야 한다:" + bad);

        write(packs.resolve("gt_input/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:container/enchantment\": \"slots.uiml\","
                + " \"minecraft:container/crafter_3x3\": \"slots.uiml\", \"class:" + pkg + "LecternScreen\": \"slots.uiml\"}}");
        write(packs.resolve("gt_input/slots.uiml"), "<screen vanilla-slots=\"true\"><label text=\"gt input\"/></screen>");
        config(Map.of("screens.packs", "\"packs:gt_input,better_uiux:vanilla\""));
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        try {
            world.getServer().runOnServer(server -> server.getPlayerList().getPlayers().get(0).openMenu(new net.minecraft.world.SimpleMenuProvider(
                    (id, inv, p) -> new net.minecraft.world.inventory.EnchantmentMenu(id, inv), Component.literal("GT Enchant"))));
            ctx.waitFor(mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.EnchantmentScreen);
            String r = ctx.computeOnClient(mc -> dev.magyul.betteruiux.mc26.screen.ScreenReplacer.lastResult());
            check(r.startsWith("kept (screen has own input: ") && r.contains("mouseClicked"), "마법 부여대는 바닐라로 남고 이유가 남아야 한다: " + r);
            ctx.getInput().pressKey(KEY_ESCAPE);
            ctx.waitFor(mc -> mc.gui.screen() == null);

            // F10e-5(2.3 의 2단계): 꾸미기 모드면 자기 입력이 있는 화면도 대체하고 입력은 원래 화면이 한다
            write(packs.resolve("gt_input/slots.uiml"), "<screen vanilla-slots=\"true\" vanilla-input=\"true\" use=\"dim\"><label text=\"gt deco\"/></screen>");
            ctx.runOnClient(mc -> UiApi.reloadPacks());
            world.getServer().runOnServer(server -> server.getPlayerList().getPlayers().get(0).openMenu(new net.minecraft.world.SimpleMenuProvider(
                    (id, inv, p) -> new net.minecraft.world.inventory.EnchantmentMenu(id, inv), Component.literal("GT Enchant"))));
            ctx.waitFor(mc -> mc.gui.screen() instanceof dev.magyul.betteruiux.mc26.screen.UiContainerScreen);
            check(ctx.computeOnClient(mc -> ((dev.magyul.betteruiux.mc26.screen.UiContainerScreen) mc.gui.screen()).decorating()), "꾸미기 모드로 대체돼야 한다");
            ctx.takeScreenshot("screen-deco-enchant");
            ctx.getInput().pressKey(KEY_ESCAPE);
            ctx.waitFor(mc -> mc.gui.screen() == null);
            world.getServer().runOnServer(server -> server.getPlayerList().getPlayers().get(0).openMenu(new net.minecraft.world.SimpleMenuProvider(
                    (id, inv, p) -> new net.minecraft.world.inventory.CrafterMenu(id, inv), Component.literal("GT Crafter"))));
            ctx.waitFor(mc -> mc.gui.screen() instanceof dev.magyul.betteruiux.mc26.screen.UiContainerScreen c && c.decorating());
            ctx.waitTicks(3);
            int[] at = ctx.computeOnClient(mc -> {
                var c = (dev.magyul.betteruiux.mc26.screen.UiContainerScreen) mc.gui.screen();
                int[] o = dev.magyul.betteruiux.mc26.screen.UiContainerScreen.origin(c);
                var s = c.getMenu().getSlot(0);
                return new int[] {o[0] + s.x + 8, o[1] + s.y + 8};
            });
            double gs = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
            ctx.getInput().setCursorPos(at[0] * gs, at[1] * gs);
            ctx.waitTicks(2);
            ctx.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
            // 원래 화면(CrafterScreen.slotClicked)이 칸을 끈다. 서버는 실제 제작기 블록이 있을 때만 그 패킷을 적용하므로(블록 없는 메뉴) 클라이언트 메뉴로 본다
            for (int i = 0; i < 20 && !ctx.computeOnClient(mc -> ((net.minecraft.world.inventory.CrafterMenu) ((dev.magyul.betteruiux.mc26.screen.UiContainerScreen) mc.gui.screen()).getMenu()).isSlotDisabled(0)); i++) ctx.waitTick();
            check(ctx.computeOnClient(mc -> ((net.minecraft.world.inventory.CrafterMenu) ((dev.magyul.betteruiux.mc26.screen.UiContainerScreen) mc.gui.screen()).getMenu()).isSlotDisabled(0)),
                    "꾸미기 모드의 제작기에서 빈 0번 칸을 누르면 원래 화면이 칸을 끈다");
            ctx.getInput().pressKey(KEY_ESCAPE);
            ctx.waitFor(mc -> mc.gui.screen() == null);
            write(packs.resolve("gt_input/slots.uiml"), "<screen vanilla-slots=\"true\"><label text=\"gt input\"/></screen>");
            ctx.runOnClient(mc -> UiApi.reloadPacks());

            world.getServer().runOnServer(server -> server.getPlayerList().getPlayers().get(0).openMenu(new net.minecraft.world.SimpleMenuProvider(
                    (id, inv, p) -> new net.minecraft.world.inventory.LecternMenu(id), Component.literal("GT Lectern"))));
            ctx.waitFor(mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.LecternScreen);
            String l = ctx.computeOnClient(mc -> dev.magyul.betteruiux.mc26.screen.ScreenReplacer.lastResult());
            check(l.equals("kept (menu screen without slots)"), "독서대는 바닐라로 남아야 한다: " + l);
            ctx.getInput().pressKey(KEY_ESCAPE);
            ctx.waitFor(mc -> mc.gui.screen() == null);
        } finally {
            config(Map.of("screens.packs", "\"better_uiux:vanilla\""));
            ctx.runOnClient(mc -> UiApi.reloadPacks());
        }
    }

    private static Class<?> cls(String name) {
        try {
            return Class.forName(name);
        } catch (ClassNotFoundException e) {
            throw new AssertionError(e);
        }
    }

    /**
     * 스크립트 신뢰 규칙 C(screen-replace-plan 7-4): {@code [screens] packs} 에 이름으로 적은 팩과 모드 jar 팩의 대체 화면은 스크립트가 켜지고,
     * {@code *} 로만 들어온 팩은 {@code [scripting] enabled} 가 있어야 스크립트가 든 화면을 대체한다(아니면 바닐라로 둔다).
     */
    private void scriptTrustRuleC(ClientGameTestContext ctx) {
        String cls = net.minecraft.client.gui.screens.GenericMessageScreen.class.getName();
        write(packs.resolve("gt_star/manifest.json"), "{\"format\": 1, \"replaces\": {\"class:" + cls + "\": \"star.uiml\"}}");
        write(packs.resolve("gt_star/star.uiml"), "<screen><label id=\"s\" text=\"-\"/><script>document.getElementById('s').setAttribute('text', 'ran');</script></screen>");
        try {
            config(Map.of("screens.packs", "\"*\"", "scripting.enabled", "false"));
            ctx.runOnClient(mc -> UiApi.reloadPacks());
            ctx.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.GenericMessageScreen(Component.literal("gt"))));
            ctx.waitTicks(3);
            String r = ctx.computeOnClient(mc -> describe(mc) + " | " + dev.magyul.betteruiux.mc26.screen.ScreenReplacer.lastResult());
            check(r.equals(cls + " | kept (scripts disabled)"), "\"*\" 로만 켠 팩의 스크립트 화면은 [scripting] 이 꺼져 있으면 바닐라로 둔다: " + r);

            config(Map.of("screens.packs", "\"packs:gt_star\"", "scripting.enabled", "false"));
            ctx.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.GenericMessageScreen(Component.literal("gt"))));
            waitUntil(ctx, mc -> "ran".equals(text(mc, "#s")), "이름으로 적은 팩은 [scripting] 없이도 스크립트가 돈다");

            config(Map.of("screens.packs", "\"*\"", "scripting.enabled", "true"));
            ctx.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.GenericMessageScreen(Component.literal("gt"))));
            waitUntil(ctx, mc -> "ran".equals(text(mc, "#s")), "\"*\" 라도 [scripting] enabled 면 대체하고 스크립트가 돈다");
        } finally {
            config(Map.of("screens.packs", "\"\"", "scripting.enabled", "false"));
            ctx.runOnClient(mc -> mc.gui.setScreen(new TitleScreen()));
            ctx.waitTicks(2);
        }
    }

    /** {@code player.inventoryMenu} 에 붙은 리스너 수(리플렉션). */
    private static int inventoryListeners(Minecraft mc) {
        try {
            var f = net.minecraft.world.inventory.AbstractContainerMenu.class.getDeclaredField("containerListeners");
            f.setAccessible(true);
            return ((java.util.List<?>) f.get(mc.player.inventoryMenu)).size();
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /**
     * 7-7 부정 검사: 팩이 정하는 경로(vanilla-field, screen.vanillaValue)는 허용 목록 밖으로 가지 못한다. 계정 토큰, 게임 객체, 정적 필드를 읽지 못하고
     * {@code minecraft.stop} 같은 메서드를 부르지 못한다(불렸다면 게임이 꺼진다).
     */
    private void blockedPaths(ClientGameTestContext ctx, String what) {
        String bad = ctx.computeOnClient(mc -> {
            Screen s = mc.gui.screen();
            Object original = s instanceof UiScreen u ? u.shadow().original
                    : ((dev.magyul.betteruiux.mc26.screen.UiContainerScreen) s).shadow().original;
            StringBuilder out = new StringBuilder();
            for (String p : new String[] {"minecraft.user.accessToken", "minecraft", "font", "minecraft.stop", "minecraft.options", "menu", "lastScreen",
                    "children", "LOGGER", "minecraft.gui.screen"}) {
                Object v = dev.magyul.betteruiux.mc26.screen.VanillaBinding.path(original, p);
                if (v != null) out.append(' ').append(p).append('=').append(v.getClass().getSimpleName());
            }
            return out.toString();
        });
        check(bad.isEmpty(), what + ": 허용 목록 밖의 경로는 null 이어야 한다:" + bad);
        check(ctx.computeOnClient(mc -> mc.isRunning()), what + ": minecraft.stop 이 불리면 안 된다");
    }

    /** 1대1 컨테이너: 이 화면의 GUI 영역과 문서의 .gui 가 원래 화면의 GUI 영역(leftPos, topPos, imageWidth, imageHeight)과 같아야 한다. */
    private void containerMatchesVanilla(ClientGameTestContext ctx, String what) {
        settled(ctx);
        ctx.waitTicks(2);
        String bad = ctx.computeOnClient(mc -> {
            var c = (dev.magyul.betteruiux.mc26.screen.UiContainerScreen) mc.gui.screen();
            var o = (net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) c.shadow().original;
            int[] mine = dev.magyul.betteruiux.mc26.screen.UiContainerScreen.origin(c), theirs = dev.magyul.betteruiux.mc26.screen.UiContainerScreen.origin(o);
            UiElement gui = doc(mc).query(".gui");
            String r = "";
            if (mine[0] != theirs[0] || mine[1] != theirs[1]) r += " origin " + mine[0] + "," + mine[1] + " vs " + theirs[0] + "," + theirs[1];
            if (gui == null || gui.x() != theirs[0] || gui.y() != theirs[1]) r += " .gui " + (gui == null ? "-" : gui.x() + "," + gui.y());
            return r;
        });
        check(bad.isEmpty(), what + " 의 GUI 영역이 바닐라와 같아야 한다:" + bad);
    }

    /** 화면 대체를 잠시 끄고 같은 메뉴를 다시 열어 바닐라 화면 스크린샷을 남긴다(나란히 비교용). */
    private void vanillaContainerScreenshot(ClientGameTestContext ctx, TestSingleplayerContext world, net.minecraft.world.inventory.MenuConstructor menu,
                                            String title, String name) {
        config(Map.of("screens.packs", "\"\""));
        ctx.waitTicks(2);
        world.getServer().runOnServer(server -> server.getPlayerList().getPlayers().get(0).openMenu(new net.minecraft.world.SimpleMenuProvider(menu, Component.literal(title))));
        ctx.waitFor(mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> s && !(s instanceof dev.magyul.betteruiux.mc26.screen.UiContainerScreen));
        ctx.waitTicks(3);
        ctx.takeScreenshot(name);
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
        config(Map.of("screens.packs", "\"better_uiux:vanilla\""));
        ctx.waitTicks(2);
    }

    /** 대체한 채팅의 원래 입력 칸이 스스로 그리는 IME 조합창(없으면 null). */
    private static Object chatPreedit(Minecraft mc) {
        if (!(mc.gui.screen() instanceof UiScreen u) || u.shadow() == null) return null;
        try {
            var f = net.minecraft.client.gui.screens.ChatScreen.class.getDeclaredField("input");
            f.setAccessible(true);
            var box = (net.minecraft.client.gui.components.EditBox) f.get(u.shadow().original);
            var p = net.minecraft.client.gui.components.EditBox.class.getDeclaredField("preeditOverlay");
            p.setAccessible(true);
            return p.get(box);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static String chatInput(Minecraft mc) {
        if (!(mc.gui.screen() instanceof UiScreen u) || u.shadow() == null) return null;
        try {                                                                     // 팩이 따라갈 수 없는 경로(허용 목록 밖)라 테스트가 직접 읽는다
            var f = net.minecraft.client.gui.screens.ChatScreen.class.getDeclaredField("input");
            f.setAccessible(true);
            return ((net.minecraft.client.gui.components.EditBox) f.get(u.shadow().original)).getValue();
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    /**
     * 깨끗한 인스턴스 확인(2026-11-28): 대체한 채팅에서 명령을 치면 자동 완성 목록이 바닐라와 다르게 동작했다. 바닐라 채팅과 대체한 채팅에 같은 글자를
     * 쳐서 자동 완성 목록이 열렸는지(CommandSuggestions.suggestions)와 입력 글을 비교한다.
     */
    private void chatSuggestionsLikeVanilla(ClientGameTestContext ctx) {
        String vanilla = typeIntoChat(ctx, false);
        Path vanillaShot = lastChatShot;
        String replacedState = typeIntoChat(ctx, true);
        check(vanilla.equals(replacedState), "대체한 채팅의 자동 완성이 바닐라와 같아야 한다: 바닐라 " + vanilla + " / 대체 " + replacedState);
        // 자동 완성(여기서는 권한이 없어 "알 수 없는 명령" 사용법 줄)은 원래 채팅 화면의 CommandSuggestions 가 그린다(vanilla-paint).
        // 입력 줄 바로 위 띠를 바닐라와 견준다. 전에는 대체한 채팅이 이 띠를 그리지 않았다(그리기 소유 경로가 거절됨)
        double diff = bandDiff(vanillaShot, lastChatShot);
        check(diff < 8, "대체한 채팅도 입력 줄 위에 자동 완성·사용법을 바닐라처럼 그려야 한다(평균 차이 " + diff + ")");
    }

    private Path lastChatShot;

    /** 두 스크린샷의 입력 줄 바로 위 띠(왼쪽, 핫바 앞까지)의 평균 색 차이(0~255). */
    private static double bandDiff(Path a, Path b) {
        try {
            java.awt.image.BufferedImage x = javax.imageio.ImageIO.read(a.toFile()), y = javax.imageio.ImageIO.read(b.toFile());
            int h = x.getHeight(), w = x.getWidth();
            int y0 = h - h * 95 / 1080, y1 = h - h * 55 / 1080, x0 = w * 30 / 1920, x1 = w * 560 / 1920;
            long sum = 0, n = 0;
            for (int yy = y0; yy < y1; yy++) {
                for (int xx = x0; xx < x1; xx++) {
                    int p = x.getRGB(xx, yy), q = y.getRGB(xx, yy);
                    sum += Math.abs((p >> 16 & 255) - (q >> 16 & 255)) + Math.abs((p >> 8 & 255) - (q >> 8 & 255)) + Math.abs((p & 255) - (q & 255));
                    n += 3;
                }
            }
            return (double) sum / n;
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private String typeIntoChat(ClientGameTestContext ctx, boolean replace) {
        ctx.runOnClient(mc -> {
            var chat = new net.minecraft.client.gui.screens.ChatScreen("", false);
            if (replace) mc.gui.setScreen(chat);
            else dev.magyul.betteruiux.mc26.screen.ScreenReplacer.openWithoutReplacing(chat);
        });
        if (replace) waitUntil(ctx, mc -> "minecraft:chat".equals(replaced(mc)), "채팅이 대체돼야 한다");
        else ctx.waitFor(mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen);
        ctx.waitTicks(3);
        ctx.getInput().typeChars("/a");
        ctx.waitTicks(20);                                                        // 명령 자동 완성은 비동기로 온다
        String state = ctx.computeOnClient(mc -> {
            var screen = mc.gui.screen() instanceof UiScreen u ? u.shadow().original : mc.gui.screen();
            try {
                var fs = net.minecraft.client.gui.screens.ChatScreen.class.getDeclaredField("commandSuggestions");
                fs.setAccessible(true);
                Object cs = fs.get(screen);
                var fl = net.minecraft.client.gui.components.CommandSuggestions.class.getDeclaredField("suggestions");
                fl.setAccessible(true);
                var fi = net.minecraft.client.gui.screens.ChatScreen.class.getDeclaredField("input");
                fi.setAccessible(true);
                var box = (net.minecraft.client.gui.components.EditBox) fi.get(screen);
                return "list=" + (fl.get(cs) != null) + " text=" + box.getValue();
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        lastChatShot = ctx.takeScreenshot(replace ? "screens-13-chat-suggest-replaced" : "screens-13-chat-suggest-vanilla");
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
        return state;
    }

    private static String guiTitle(Minecraft mc) { return text(mc, ".gui > label[vanilla-field=title]"); }

    /** M5: HUD 문서의 hide 로 바닐라 레이어 숨기기, 채팅 화면(기록, 자동 완성, 보내기), 발전과제 화면. */
    private void hudChatAdvancements(ClientGameTestContext ctx, TestSingleplayerContext world) {
        var health = net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.HEALTH_BAR;
        config(Map.of("hud.ids", "\"better_uiux:vanilla/hud\""));
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> dev.magyul.betteruiux.mc26.hud.HudLayers.hidden(health)), "HUD 문서의 hide 로 체력 막대가 숨겨져야 한다");
        ctx.takeScreenshot("screens-12-hud");
        config(Map.of("hud.ids", "\"\""));
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        ctx.waitTicks(5);
        check(!ctx.computeOnClient(mc -> dev.magyul.betteruiux.mc26.hud.HudLayers.hidden(health)), "HUD 를 끄면 체력 막대가 다시 보여야 한다");

        world.getServer().runCommand("say hello gt");
        ctx.waitTicks(5);
        ctx.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.ChatScreen("/hel", false)));
        waitUntil(ctx, mc -> "minecraft:chat".equals(replaced(mc)), "채팅이 대체돼야 한다");
        waitUntil(ctx, mc -> "/hel".equals(chatInput(mc)), "처음 글(/hel)이 원래 채팅 화면의 입력 칸에 들어가야 한다");
        check(ctx.computeOnClient(mc -> mc.gui.hud.getChat().isChatFocused()), "대체한 채팅 화면이 열려 있으면 채팅 기록이 '채팅 중' 모양이어야 한다(mixin)");
        settled(ctx);
        ctx.waitTicks(5);
        ctx.takeScreenshot("screens-13-chat");
        ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.screen.ScreenReplacer.openWithoutReplacing(new net.minecraft.client.gui.screens.ChatScreen("/hel", false)));
        ctx.waitTicks(5);
        ctx.takeScreenshot("screens-13-chat-vanilla");
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(2);
        ctx.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.ChatScreen("", false)));
        waitUntil(ctx, mc -> "minecraft:chat".equals(replaced(mc)), "채팅이 다시 대체돼야 한다");
        ctx.getInput().typeChars("hi from uiml");
        waitUntil(ctx, mc -> "hi from uiml".equals(chatInput(mc)), "입력이 원래 채팅 화면으로 가야 한다(vanilla-input)");
        // IME 조합도 글자처럼 원래 채팅의 입력 칸이 받아 스스로 그린다(code-issues 8.14-16: 전에는 UiScreen 이 바닐라 기본(포커스 자식, 없음)에만 보냈다).
        // SDL 조합 이벤트와 같은 길(textEditing)로 보낸다: 게임이 마지막 조합을 다시 보내는 때가 있어(Minecraft → resubmitLastPreeditEvent) 직접 부르면 곧 지워진다
        var hangul = new net.minecraft.client.input.PreeditEvent("ㅎ", 1, java.util.List.of("ㅎ"), 0);
        ctx.runOnClient(mc -> mc.keyboardHandler.textEditing(mc.getWindow().handle(), hangul));
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> chatPreedit(mc) != null), "대체한 채팅의 조합은 원래 채팅의 입력 칸이 받아야 한다");
        ctx.takeScreenshot("screens-13-chat-preedit");
        ctx.runOnClient(mc -> mc.keyboardHandler.textEditing(mc.getWindow().handle(), null));
        ctx.waitTicks(1);
        check(ctx.computeOnClient(mc -> chatPreedit(mc) == null), "조합이 끝나면 채팅 입력 칸의 조합창이 없어야 한다");
        ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_RETURN);
        waitUntil(ctx, mc -> mc.gui.screen() == null && mc.gui.hud.getChat().getRecentChat().contains("hi from uiml"), "Enter 로 보내고 닫혀야 한다(바닐라 그대로)");

        chatSuggestionsLikeVanilla(ctx);

        world.getServer().runCommand("advancement grant @a only minecraft:adventure/root");   // 탭이 둘 이상이어야 바닐라가 탭을 그린다
        world.getServer().runCommand("advancement grant @a only minecraft:husbandry/root");
        ctx.waitTicks(10);
        ctx.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.advancements.AdvancementsScreen(mc.getConnection().getAdvancements(), null)));
        waitUntil(ctx, mc -> "minecraft:advancements".equals(replaced(mc)) && doc(mc).queryAll("#tabs .adv-tab").size() > 1
                && doc(mc).queryAll(".adv-tab[vanilla-selected=true]").size() == 1, "발전과제 탭(원래 화면의 탭마다)과 고른 탭 표시가 있어야 한다");
        String window = ctx.computeOnClient(mc -> {
            var o = ((UiScreen) mc.gui.screen()).shadow().original;
            UiElement w = doc(mc).query("#window");
            Object left = dev.magyul.betteruiux.mc26.screen.VanillaBinding.path(o, "leftPos"), top = dev.magyul.betteruiux.mc26.screen.VanillaBinding.path(o, "topPos");
            return w.x() == ((Integer) left) && w.y() == ((Integer) top) ? "" : " window " + w.x() + "," + w.y() + " vs " + left + "," + top;
        });
        check(window.isEmpty(), "발전과제 창이 바닐라 자리여야 한다:" + window);
        boundMatchVanilla(ctx, "advancements", 2);
        // 두 번째 탭을 누르면 원래 화면의 탭이 바뀌고(vanilla-input), 고른 탭 표시도 따라온다
        int[] second = ctx.computeOnClient(mc -> {
            UiElement t = doc(mc).queryAll("#tabs .adv-tab").get(1);
            return new int[] {t.x() + t.width() / 2, t.y() + t.height() / 2};
        });
        clickGui(ctx, second[0], second[1]);
        waitUntil(ctx, mc -> "true".equals(doc(mc).queryAll("#tabs .adv-tab").get(1).attr("vanilla-selected")), "누른 탭이 골라져야 한다");
        settled(ctx);
        ctx.takeScreenshot("screens-14-advancements");
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
        ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.screen.ScreenReplacer.openWithoutReplacing(
                new net.minecraft.client.gui.screens.advancements.AdvancementsScreen(mc.getConnection().getAdvancements(), null)));
        ctx.waitTicks(5);
        ctx.takeScreenshot("screens-14-advancements-vanilla");
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == null);
    }

    /** 대체한 화면(일반/컨테이너)의 원래 id. */
    private static String replacedAny(Minecraft mc) {
        return mc.gui.screen() instanceof dev.magyul.betteruiux.mc26.screen.UiContainerScreen c ? c.replacedScreenId() : replaced(mc);
    }

    /** 메뉴 슬롯의 화면 좌표(가운데). 화면 밖이면 음수. */
    private static int[] slotCenter(ClientGameTestContext ctx, int index) {
        return ctx.computeOnClient(mc -> {
            var screen = (net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) mc.gui.screen();
            var slot = screen.getMenu().getSlot(index);
            int[] origin = dev.magyul.betteruiux.mc26.screen.UiContainerScreen.origin(screen);
            return new int[] {origin[0] + slot.x + 8, origin[1] + slot.y + 8};
        });
    }

    // ---- 도우미 ----

    /** 조건을 기다린다(최대 10초). 못 맞추면 화면, 경고, 주요 글자를 함께 보여 준다. */
    private void waitUntil(ClientGameTestContext ctx, java.util.function.Predicate<Minecraft> cond, String what) {
        java.util.Set<String> seen = new java.util.LinkedHashSet<>();             // 경고는 잠시 뒤 사라지므로 기다리는 동안 모은다
        for (int i = 0; i < 200; i++) {
            if (ctx.computeOnClient(mc -> locked(mc, cond))) return;
            seen.addAll(ctx.computeOnClient(mc -> {
                try {
                    return doc(mc) == null ? java.util.List.<String>of() : new java.util.ArrayList<>(doc(mc).warnings());
                } catch (java.util.ConcurrentModificationException e) {          // 스크립트 스레드가 경고를 더하는 중
                    return java.util.List.<String>of();
                }
            }));
            ctx.waitTick();
        }
        String state = ctx.computeOnClient(mc -> describe(mc) + " warnings=" + seen
                + " version='" + text(mc, "#version") + "' disconnect='" + text(mc, "#disconnect-label") + "'"
                + " busy=" + (doc(mc) != null && doc(mc).scriptBusy())
                + " labels=" + (doc(mc) == null ? "-" : doc(mc).queryAll("label").stream().limit(30).map(UiElement::text).toList()));
        throw new AssertionError(what + ": " + state + scriptThreads());
    }

    private void writeFixtures() {
        write(packs.resolve("gt_screens/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:title\": \"title.uiml\"}}");
        write(packs.resolve("gt_screens/title.uiml"), "<screen><label id=\"t\" anchor=\"center\" text=\"gt title\" /></screen>");
    }

    private void config(Map<String, String> changes) {
        Map<String, String> all = new java.util.LinkedHashMap<>(changes);
        String packs = changes.get("screens.packs");                      // 팩을 적으면 화면 대체도 켠다(기본은 꺼짐), 비우면 끈다
        if (packs != null) all.put("screens.enabled", String.valueOf(!packs.equals("\"\"")));
        try {
            UiConfig.update(base.resolve("config.toml"), all);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static void openTitle(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> mc.gui.setScreen(new TitleScreen()));
        ctx.waitTicks(3);
    }

    private static String replaced(Minecraft mc) { return mc.gui.screen() instanceof UiScreen s ? s.replacedScreenId() : null; }

    private String describe(Minecraft mc) {
        Screen s = mc.gui.screen();
        return s == null ? "null" : s.getClass().getName() + (s instanceof UiScreen u ? " (" + u.uiId() + ")" : "");
    }

    private static UiDocument doc(Minecraft mc) {
        if (mc.gui.screen() instanceof dev.magyul.betteruiux.mc26.screen.UiContainerScreen c) return c.document();
        return mc.gui.screen() instanceof UiScreen s ? s.document() : null;
    }

    private static String text(Minecraft mc, String sel) {
        UiDocument d = doc(mc);
        UiElement e = d == null ? null : d.query(sel);
        String t = e == null ? null : e.text();
        return t == null ? "" : t;
    }

    private static void clickGui(ClientGameTestContext ctx, double x, double y) {
        double gs = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        ctx.getInput().setCursorPos(x * gs, y * gs);
        ctx.waitTicks(2);
        ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
        ctx.waitTicks(2);
    }

    private static String attr(Minecraft mc, String sel, String name) {
        UiDocument d = doc(mc);
        UiElement e = d == null ? null : d.query(sel);
        String v = e == null ? null : e.attr(name);
        return v == null ? "" : v;
    }

    /** 글자가 정확히 같은 label 의 가운데를 누른다(label 을 감싼 버튼이 받는다). */
    private void clickLabel(ClientGameTestContext ctx, String label) { clickLabelMatching(ctx, t -> t.equals(label), label); }

    private void clickLabelStartingWith(ClientGameTestContext ctx, String prefix) { clickLabelMatching(ctx, t -> t.startsWith(prefix), prefix + "..."); }

    private void clickLabelMatching(ClientGameTestContext ctx, java.util.function.Predicate<String> match, String what) {
        settled(ctx);
        int[] at = ctx.computeOnClient(mc -> {
            UiDocument d = doc(mc);
            if (d == null) return null;
            for (UiElement e : d.queryAll("label")) {
                String t = e.text();
                String shown = t.startsWith("{t:") && t.endsWith("}") ? d.translation(t.substring(3, t.length() - 1)) : t;
                if (shown != null && match.test(shown) && e.width() > 0) return new int[] {e.x() + e.width() / 2, e.y() + e.height() / 2};
            }
            return null;
        });
        check(at != null, "글자가 '" + what + "' 인 label 이 있어야 한다: " + ctx.computeOnClient(this::describe) + " busy=" + ctx.computeOnClient(mc -> doc(mc).scriptBusy()) + " pending=" + ctx.computeOnClient(mc -> doc(mc).layoutPending())
                + " viewW=" + ctx.computeOnClient(mc -> doc(mc).viewWidth()) + " screenW=" + ctx.computeOnClient(mc -> mc.gui.screen().width)
                + " warnings=" + ctx.computeOnClient(mc -> doc(mc).warnings())
                + " dom=" + ctx.computeOnClient(mc -> doc(mc).query("#list") == null ? "-" : doc(mc).query("#list").children().stream().limit(4)
                        .map(e -> e.node().tag() + "[" + e.text() + "]").toList()) + "\n" + ctx.computeOnClient(mc -> dump(doc(mc).layout(), "", new StringBuilder()).toString()));
        clickGui(ctx, at[0], at[1]);
    }

    /** 스크립트 스레드들이 지금 어디에 있는가(멈춤 진단). */
    private static String scriptThreads() {
        StringBuilder out = new StringBuilder();
        Thread.getAllStackTraces().forEach((t, st) -> {
            if (!t.getName().startsWith("better-uiux-script")) return;
            out.append("\n[").append(t.getName()).append(' ').append(t.getState()).append("]");
            for (int i = 0; i < Math.min(14, st.length); i++) out.append("\n    at ").append(st[i]);
        });
        return out.toString();
    }

    private static StringBuilder dump(dev.magyul.betteruiux.core.layout.LayoutBox b, String ind, StringBuilder out) {
        if (out.length() > 6000) return out;
        out.append(ind).append(b.tag()).append(b.id() == null ? "" : "#" + b.id()).append(' ').append(b.x).append(',').append(b.y).append(' ')
                .append(b.w).append('x').append(b.h).append(b.node.attr("text") == null ? "" : " '" + b.node.attr("text") + "'").append('\n');
        for (var c : b.children) dump(c, ind + "  ", out);
        return out;
    }

    /** 문서 잠금을 잡고 조건을 본다(스크립트 스레드가 DOM 을 바꾸는 중에 읽지 않게). */
    private static boolean locked(Minecraft mc, java.util.function.Predicate<Minecraft> cond) {
        UiDocument d = doc(mc);
        if (d == null) return cond.test(mc);
        d.lock().lock();
        try {
            return cond.test(mc);
        } finally {
            d.lock().unlock();
        }
    }

    /** 스크립트 작업이 끝나고 바뀐 DOM 이 배치에 반영될 때까지(그 사이 그리기는 이전 배치를 쓴다). */
    private void settled(ClientGameTestContext ctx) {
        waitUntil(ctx, mc -> doc(mc) != null && !doc(mc).scriptBusy() && !doc(mc).layoutPending(), "스크립트가 끝나고 배치가 반영돼야 한다");
    }

    private static void clickElement(ClientGameTestContext ctx, String sel) {
        int[] at = ctx.computeOnClient(mc -> {
            UiElement e = doc(mc) == null ? null : doc(mc).query(sel);
            return e == null ? new int[] {1, 1} : new int[] {e.x() + e.width() / 2, e.y() + e.height() / 2};
        });
        clickGui(ctx, at[0], at[1]);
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
