package dev.magyul.betteruiux.fabric.test;

import static com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE;
import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;

import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.UiScreen;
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
            config(Map.of("screens.packs", "\"better_uiux:vanilla\"", "screens.foreignWidgets", "\"overlay\""));
            titleIsReplaced(ctx);
            modButtonSitsInSlotAndWorks(ctx);
            childScreenReturnsAndScriptsReattach(ctx);
            optionScreens(ctx);
            keybindScreen(ctx);
            worldSelect(ctx);
            multiplayer(ctx);
            subclassIsLeftAlone(ctx);
            vanillaPolicyKeepsVanillaScreen(ctx);
            overlayPolicyDrawsAtOriginalPlace(ctx);
            pauseIsReplaced(ctx);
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

    /** 다른 모드가 붙인 버튼은 <mod-widgets id="mods"> 안에 놓이고, 누르면 원래 버튼이 동작한다. */
    private void modButtonSitsInSlotAndWorks(ClientGameTestContext ctx) {
        int[] slot = ctx.computeOnClient(mc -> {
            UiElement e = doc(mc).query("#mods");
            return e == null ? null : new int[] {e.x(), e.y(), e.width(), e.height()};
        });
        Button b = modButton;
        check(slot != null && b != null, "슬롯과 모드 버튼이 있어야 한다");
        int[] at = ctx.computeOnClient(mc -> new int[] {b.getX(), b.getY(), b.getWidth()});
        check(at[0] == slot[0] && at[1] >= slot[1] && at[1] < slot[1] + Math.max(1, slot[3]), "모드 버튼이 <mod-widgets> 자리에 있어야 한다: button="
                + at[0] + "," + at[1] + " slot=" + slot[0] + "," + slot[1] + " " + slot[2] + "x" + slot[3]);
        check(at[2] == slot[2], "fill=true 면 버튼 너비가 자리 너비와 같다: " + at[2] + " vs " + slot[2]);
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
        waitUntil(ctx, mc -> "minecraft:options".equals(replaced(mc)) && !attr(mc, "#fov", "text").isEmpty(), "옵션 화면의 FOV 슬라이더(uiux:options.get)");
        clickLabel(ctx, Component.translatable("options.video").getString());
        waitUntil(ctx, mc -> "minecraft:video_settings".equals(replaced(mc)) && doc(mc).query("#list").children().size() > 5,
                "비디오 설정 목록이 만들어져야 한다");
        settled(ctx);
        ctx.takeScreenshot("screens-5-video");
        String caption = Component.translatable("options.entityShadows").getString();
        boolean before = ctx.computeOnClient(mc -> mc.options.entityShadows().get());
        clickLabelStartingWith(ctx, caption);
        waitUntil(ctx, mc -> mc.options.entityShadows().get() != before, "엔티티 그림자 버튼을 누르면 게임 설정이 바뀌어야 한다");
        clickLabelStartingWith(ctx, caption);                                  // 되돌린다
        waitUntil(ctx, mc -> mc.options.entityShadows().get() == before, "다시 누르면 되돌아온다");
        ctx.getInput().pressKey(KEY_ESCAPE);
        waitUntil(ctx, mc -> "minecraft:options".equals(replaced(mc)), "Esc 로 (대체한) 옵션 화면에 돌아와야 한다");
    }

    /** 조작 → 키 설정: 키 버튼을 누르고 새 키를 누르면 바뀌고, 되돌리기로 기본값으로 돌아온다. */
    private void keybindScreen(ClientGameTestContext ctx) {
        clickLabel(ctx, Component.translatable("options.controls").getString());
        waitUntil(ctx, mc -> "minecraft:controls".equals(replaced(mc)), "조작 화면");
        clickLabel(ctx, Component.translatable("controls.keybinds").getString());
        waitUntil(ctx, mc -> "minecraft:keybinds".equals(replaced(mc)) && doc(mc).queryAll("#list row").size() > 10, "키 설정 목록");
        settled(ctx);
        String jumpKey = ctx.computeOnClient(mc -> mc.options.keyJump.getTranslatedKeyMessage().getString());
        int[] keyButton = ctx.computeOnClient(mc -> {
            for (UiElement row : doc(mc).queryAll("#list row")) {
                java.util.List<UiElement> kids = row.children();
                if (kids.size() == 3 && kids.get(0).text().equals(Component.translatable("key.jump").getString())) {
                    UiElement k = kids.get(1);
                    return new int[] {k.x() + k.width() / 2, k.y() + k.height() / 2};
                }
            }
            return null;
        });
        check(keyButton != null, "점프 줄이 있어야 한다");
        clickGui(ctx, keyButton[0], keyButton[1]);
        settled(ctx);                                                           // 버튼이 "> 키 <" 로 바뀌고 capture 를 기다린다
        ctx.waitTicks(3);
        ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_J);
        waitUntil(ctx, mc -> mc.options.keyJump.saveString().equals("key.keyboard.j"), "점프 키가 J 로 바뀌어야 한다");
        settled(ctx);
        ctx.takeScreenshot("screens-6-keybinds");
        clickLabel(ctx, Component.translatable("controls.resetAll").getString());
        waitUntil(ctx, mc -> mc.options.keyJump.isDefault(), "모두 되돌리기로 기본 키(" + jumpKey + ")가 돌아와야 한다");
        ctx.getInput().pressKey(KEY_ESCAPE);
        waitUntil(ctx, mc -> "minecraft:controls".equals(replaced(mc)), "Esc 로 조작 화면에");
        ctx.getInput().pressKey(KEY_ESCAPE);
        waitUntil(ctx, mc -> "minecraft:options".equals(replaced(mc)), "Esc 로 옵션 화면에");
        ctx.getInput().pressKey(KEY_ESCAPE);
        waitUntil(ctx, mc -> "minecraft:title".equals(replaced(mc)), "Esc 로 타이틀에");
    }

    /** 타이틀 → 싱글플레이: uiux:worlds.list(Promise)로 줄이 생기거나, 월드가 없으면 빈 목록 문구가 나온다. */
    private void worldSelect(ClientGameTestContext ctx) {
        openTitle(ctx);
        clickElement(ctx, "#singleplayer");
        waitUntil(ctx, mc -> "minecraft:select_world".equals(replaced(mc))
                && (doc(mc).query("#list").children().size() > 0 || !doc(mc).query("#empty").text().isEmpty()), "월드 목록(Promise)이 채워져야 한다");
        settled(ctx);
        ctx.takeScreenshot("screens-7-worlds");
        ctx.getInput().pressKey(KEY_ESCAPE);
        waitUntil(ctx, mc -> "minecraft:title".equals(replaced(mc)), "Esc 로 타이틀에");
    }

    /** 타이틀 → 멀티플레이: servers.dat 의 서버가 줄로 나오고, 핑 결과(연결 불가)가 이벤트로 들어오며, 지우기(두 번)로 목록에서 빠진다. */
    private void multiplayer(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> {
            var list = new net.minecraft.client.multiplayer.ServerList(mc);
            list.load();
            list.add(new net.minecraft.client.multiplayer.ServerData("GT Server", "127.0.0.1:1", net.minecraft.client.multiplayer.ServerData.Type.OTHER), false);
            list.save();
        });
        openTitle(ctx);
        clickElement(ctx, "#multiplayer");
        waitUntil(ctx, mc -> "minecraft:multiplayer".equals(replaced(mc)) && doc(mc).query("#list").children().stream()
                .anyMatch(r -> r.queryAll("label").stream().anyMatch(l -> l.text().equals("GT Server"))), "추가한 서버 줄이 있어야 한다");
        waitUntil(ctx, mc -> doc(mc).queryAll("rich-text").stream().anyMatch(r -> r.attr("json") != null), "핑 결과(MOTD)가 rich-text 로 들어와야 한다");
        settled(ctx);
        ctx.takeScreenshot("screens-8-multiplayer");
        clickLabel(ctx, "GT Server");
        settled(ctx);
        clickElement(ctx, "#delete");
        settled(ctx);
        clickElement(ctx, "#delete");
        waitUntil(ctx, mc -> {
            var list = new net.minecraft.client.multiplayer.ServerList(mc);
            list.load();
            return list.get("127.0.0.1:1") == null;
        }, "지우기를 두 번 누르면 servers.dat 에서 빠져야 한다");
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
            ctx.runOnClient(mc -> mc.gui.setScreen(new PauseScreen(true)));
            ctx.waitFor(mc -> "minecraft:pause".equals(replaced(mc)));
            ctx.waitFor(mc -> mc.gui.screen().isPauseScreen() && mc.isPaused());
            waitUntil(ctx, mc -> text(mc, "#disconnect-label").equals(net.minecraft.network.chat.Component.translatable("menu.returnToMenu").getString()),
                    "pause.uijs 가 싱글플레이 문구로 바꿔야 한다");
            check(ctx.computeOnClient(mc -> doc(mc).warnings()).isEmpty(), "경고가 없어야 한다: " + ctx.computeOnClient(mc -> doc(mc).warnings()));
            ctx.takeScreenshot("screens-4-pause");
            ctx.getInput().pressKey(KEY_ESCAPE);
            ctx.waitFor(mc -> mc.gui.screen() == null);
        }
    }

    // ---- 도우미 ----

    /** 조건을 기다린다(최대 10초). 못 맞추면 화면, 경고, 주요 글자를 함께 보여 준다. */
    private void waitUntil(ClientGameTestContext ctx, java.util.function.Predicate<Minecraft> cond, String what) {
        java.util.Set<String> seen = new java.util.LinkedHashSet<>();             // 경고는 잠시 뒤 사라지므로 기다리는 동안 모은다
        for (int i = 0; i < 200; i++) {
            if (ctx.computeOnClient(cond::test)) return;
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
        try {
            UiConfig.update(base.resolve("config.toml"), changes);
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

    private static UiDocument doc(Minecraft mc) { return mc.gui.screen() instanceof UiScreen s ? s.document() : null; }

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
