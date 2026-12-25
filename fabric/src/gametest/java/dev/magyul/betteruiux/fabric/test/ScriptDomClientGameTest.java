package dev.magyul.betteruiux.fabric.test;

import static com.mojang.blaze3d.platform.InputConstants.KEY_RETURN;
import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;

import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.mc26.UiOpener;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;

/**
 * 스크립트 DOM API 를 실제 게임에서 확인한다: 진짜 마우스/키보드 입력이 스크립트 스레드의 DOM 이벤트로 가고,
 * {@code await event.cancel()} 이 기본 동작(onClick, 글자 입력)을 막고, 타이머가 돌고, 저장소가 디스크(.uidat)에 남는다.
 */
@SuppressWarnings("UnstableApiUsage")
public class ScriptDomClientGameTest implements FabricClientGameTest {
    private Path base;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        base = FabricLoader.getInstance().getConfigDir().resolve("better-uiux");
        Path store = base.resolve("ui").resolve("storage.uidat");
        try {
            Files.createDirectories(base.resolve("ui"));
            Files.writeString(base.resolve("config.toml"), "[editor]\nenabled = true\n[scripting]\nenabled = true\n[scripting.storage]\ndebounceMillis = 200\n");
            Files.deleteIfExists(store);
            Files.writeString(base.resolve("ui/gt_dom.uiml"), """
                    <screen>
                      <script src="gt_dom.uijs"/>
                      <column anchor="top-left" x="10" y="10" gap="4">
                        <label id="init" text="-"/>
                        <label id="opens" text="-"/>
                        <label id="tick" text="0"/>
                        <label id="count" text="0"/>
                        <label id="ptr" text="-"/>
                        <label id="guardState" text="-"/>
                        <label id="keys" text="-"/>
                        <label id="txt">Hi</label>
                        <button id="inc" width="80" height="20" text="inc" onClick="script:inc"/>
                        <checkbox id="armed" text="armed"/>
                        <button id="guard" width="80" height="20" text="guard" onClick="script:fired"/>
                        <textfield id="tf" width="120"/>
                        <item-grid id="data" items="{test}" count="1"/>
                        <item-grid id="bad" items="{script:test}" count="1"/>
                      </column>
                    </screen>
                    """);
            Files.writeString(base.resolve("ui/gt_dom.uijs"), """
                    document.data.test = [{ id: 'minecraft:diamond', count: 64 }];   // F10g-3: items="{test}" 가 읽는다
                    const $ = (s) => document.querySelector(s);
                    const set = (s, v) => { $(s).textContent = String(v); };
                    let clicks = 0, ticks = 0, keys = [];
                    function onInit() {
                      storage.opens = (storage.opens ?? 0) + 1;
                      set('#opens', storage.opens);
                      setInterval(() => set('#tick', ++ticks), 50);
                      document.addEventListener('pointerdown', (e) => set('#ptr', e.button + ':' + (e.target.id || e.target.tagName)));
                      $('#guard').addEventListener('click', async (e) => {
                        if (!$('#armed').checked) { await e.cancel(); set('#guardState', 'blocked'); }
                      });
                      $('#tf').addEventListener('keydown', (e) => { keys.push(e.key + '/' + e.code); set('#keys', keys.join(',')); });
                      $('#tf').addEventListener('beforeinput', async (e) => { if (e.data === 'x') await e.cancel(); });
                      $('#txt').firstChild.appendData('!');           // 텍스트 노드
                      $('#txt').append(' there');
                      set('#init', 'ready');                          // 마지막에: 테스트가 이것을 보고 다음으로 간다
                    }
                    function inc() { set('#count', ++clicks); }
                    function fired() { set('#guardState', 'fired'); }
                    """);
        } catch (IOException e) {
            throw new AssertionError("테스트 파일을 만들지 못했다: " + e, e);
        }
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            ctx.runOnClient(mc -> {
                mc.options.guiScale().set(2);
                mc.resizeGui();
            });
            ctx.waitTicks(3);
            open(ctx);
            check("ready".equals(text(ctx, "#init")), "onInit 이 문서를 바꿨다: " + text(ctx, "#init"));
            check("1".equals(text(ctx, "#opens")), "처음 열었다: " + text(ctx, "#opens"));
            check("Hi! there".equals(text(ctx, "#txt")), "텍스트 노드를 고치고 붙인 글자가 위젯에 보인다: " + text(ctx, "#txt"));
            ctx.waitTicks(3);                                   // 다음 프레임에 다시 레이아웃된다
            int txtWidth = ctx.computeOnClient(mc -> el(mc, "#txt").width());
            check(txtWidth > 20, "바뀐 글자로 다시 레이아웃됐다: " + txtWidth);

            // 진짜 마우스 클릭 → pointerdown(document 리스너) + 버튼의 onClick(script:inc)
            click(ctx, "#inc");
            ctx.waitTicks(5);
            check("1".equals(text(ctx, "#count")), "onClick 이 실행됐다: " + text(ctx, "#count"));
            check(text(ctx, "#ptr").startsWith("0:inc"), "pointerdown 이 대상과 버튼을 알려 준다: " + text(ctx, "#ptr"));

            // 취소: 체크박스가 꺼져 있으면 click 의 기본 동작(onClick)이 막힌다
            click(ctx, "#guard");
            ctx.waitTicks(10);
            check("blocked".equals(text(ctx, "#guardState")), "await e.cancel() 로 막혔다: " + text(ctx, "#guardState"));
            for (int attempt = 0; attempt < 3 && !"true".equals(attr(ctx, "#armed", "checked")); attempt++) {
                click(ctx, "#armed");                           // 부하가 있으면 앞 스크립트(await e.cancel())가 끝나기 전 클릭이 묻힐 수 있어, 안 켜졌으면 다시 누른다
                for (int i = 0; i < 40 && !"true".equals(attr(ctx, "#armed", "checked")); i++) ctx.waitTick();
            }
            if (!"true".equals(attr(ctx, "#armed", "checked"))) throw new AssertionError("체크박스 클릭은 막지 않았으니 켜진다: " + state(ctx, "#armed"));
            click(ctx, "#guard");
            waitFor(ctx, () -> "fired".equals(text(ctx, "#guardState")), "켜진 뒤에는 onClick 이 실행된다");

            // 키보드: 글자 칸에 포커스 → 글자 입력(beforeinput 에서 x 만 취소) + Enter 는 keydown
            click(ctx, "#tf");
            ctx.waitTicks(3);
            ctx.getInput().typeChars("abxc");
            ctx.waitTicks(10);
            ctx.getInput().pressKey(KEY_RETURN);
            ctx.waitTicks(10);
            check("abc".equals(attr(ctx, "#tf", "value")), "x 만 취소되고 순서는 지켜진다: " + attr(ctx, "#tf", "value"));
            check(text(ctx, "#keys").contains("Enter"), "keydown 이 key 이름과 함께 온다: " + text(ctx, "#keys"));

            // F10g-3: 스크립트가 document.data 로 준 목록을 items="{test}" 칸이 그린다. {script:test} 는 문서 값이 아니라 고치는 법을 경고한다
            String data = ctx.computeOnClient(mc -> {
                var d = ((UiScreen) mc.gui.screen()).document();
                var s = dev.magyul.betteruiux.mc26.widget.ContainerWidgets.paintedStack(d.query("#data"));
                boolean warned = d.diagnostics().stream().anyMatch(e -> e.diagnostic().message().contains("script:test") && e.diagnostic().message().contains("document.data"));
                return (s == null ? "null" : s.getCount() + "x" + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem())) + "|" + warned
                        + (warned ? "" : " " + d.diagnostics().stream().map(e -> e.diagnostic().message()).toList());
            });
            check(data.startsWith("64xminecraft:diamond|true"), "items 칸: " + data);

            // F10e(3.6): 만들고 보이지 않은 화면은 스크립트를 시작하지 않는다(다른 모드가 버린 대체 화면이 타이머·스레드를 남기지 않게). 보이면 시작한다
            Object[] built = ctx.computeOnClient(mc -> {
                try {
                    var loc = dev.magyul.betteruiux.core.doc.source.UiLocation.legacy(base.resolve("ui"), "gt_dom.uiml");
                    var d = dev.magyul.betteruiux.core.doc.UiDocumentLoader.load(loc, new dev.magyul.betteruiux.mc26.render.McTextMetrics(mc.font));
                    var opts = dev.magyul.betteruiux.mc26.UiOpener.options(dev.magyul.betteruiux.core.doc.UiConfig.load(base.resolve("config.toml")), false);
                    return new Object[] {new UiScreen(net.minecraft.network.chat.Component.literal("x"), "gt_dom", loc, base, new dev.magyul.betteruiux.mc26.render.McTextMetrics(mc.font), d, null, opts), d};
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
            });
            ctx.waitTicks(40);
            var unshownDoc = (dev.magyul.betteruiux.core.doc.UiDocument) built[1];
            check(dev.magyul.betteruiux.mc26.script.ScriptBridge.liveFor(unshownDoc) == 0, "보이지 않은 화면은 스크립트를 시작하지 않는다");
            ctx.runOnClient(mc -> mc.gui.setScreen((UiScreen) built[0]));
            ctx.waitTicks(5);
            check(dev.magyul.betteruiux.mc26.script.ScriptBridge.liveFor(unshownDoc) == 1, "화면이 붙으면 스크립트가 시작한다");
            ctx.runOnClient(mc -> mc.gui.setScreen(null));
            ctx.waitTicks(3);
            check(dev.magyul.betteruiux.mc26.script.ScriptBridge.liveFor(unshownDoc) == 0, "닫으면 스크립트가 닫힌다");
            open(ctx);

            // 타이머
            int before = Integer.parseInt(text(ctx, "#tick"));
            ctx.waitTicks(20);
            int after = Integer.parseInt(text(ctx, "#tick"));
            check(after > before + 5, "setInterval 이 계속 돈다: " + before + " → " + after);

            // 저장소: 닫으면 디스크에 쓰이고, 다시 열면 이어서 센다
            int opensBefore = Integer.parseInt(text(ctx, "#opens"));
            ctx.runOnClient(mc -> mc.gui.setScreen(null));
            ctx.waitTicks(20);
            check(Files.isRegularFile(store), "닫으면 storage.uidat 가 저장된다: " + store);
            open(ctx);
            check(String.valueOf(opensBefore + 1).equals(text(ctx, "#opens")), "저장된 값을 이어서 쓴다: " + opensBefore + " → " + text(ctx, "#opens"));
            ctx.runOnClient(mc -> mc.gui.setScreen(null));
            ctx.waitTicks(5);
        }
    }

    private void open(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> UiOpener.open("gt_dom", base, false));
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.uiId().equals("gt_dom"));
        for (int i = 0; i < 200 && !"ready".equals(text(ctx, "#init")); i++) ctx.waitTicks(1);   // 스크립트 런타임은 비동기로 준비된다
    }

    private static UiElement el(net.minecraft.client.Minecraft mc, String sel) {
        return mc.gui.screen() instanceof UiScreen s ? s.document().query(sel) : null;
    }

    private static String text(ClientGameTestContext ctx, String sel) {
        return ctx.computeOnClient(mc -> {
            UiElement e = el(mc, sel);
            return e == null ? "" : e.text();
        });
    }

    /** 조건이 맞을 때까지 기다린다(최대 5초). 고정 대기는 부하가 있으면 모자란다. */
    private static void waitFor(ClientGameTestContext ctx, java.util.function.BooleanSupplier cond, String what) {
        for (int i = 0; i < 100; i++) {
            if (cond.getAsBoolean()) return;
            ctx.waitTick();
        }
        throw new AssertionError(what);
    }

    private static String attr(ClientGameTestContext ctx, String sel, String name) {
        return ctx.computeOnClient(mc -> {
            UiElement e = el(mc, sel);
            return e == null ? null : e.attr(name);
        });
    }

    /** 요소의 가운데를 진짜 마우스로 누른다(GUI 좌표 × GUI 배율 = 창 좌표). */
    private static void click(ClientGameTestContext ctx, String sel) {
        double[] at = ctx.computeOnClient(mc -> {
            UiElement e = el(mc, sel);
            double gs = mc.getWindow().getGuiScale();
            return e == null ? new double[] {2, 2} : new double[] {(e.x() + e.width() / 2.0) * gs, (e.y() + e.height() / 2.0) * gs};
        });
        ctx.getInput().setCursorPos(at[0], at[1]);
        ctx.waitTicks(2);
        ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
    }

    /** 클릭이 듣지 않았을 때 까닭을 가릴 수 있게: 화면, 요소의 자리, 마우스, 마지막 pointerdown, 스크립트가 살아 있는지(틱 수). */
    private static String state(ClientGameTestContext ctx, String sel) {
        String ticks = text(ctx, "#tick");
        ctx.waitTicks(10);
        String more = text(ctx, "#tick");
        return ctx.computeOnClient(mc -> {
            UiElement e = el(mc, sel);
            return "screen=" + mc.gui.screen() + " element=" + (e == null ? null : e.x() + "," + e.y() + " " + e.width() + "x" + e.height() + " checked=" + e.attr("checked"))
                    + " mouse=" + mc.mouseHandler.xpos() + "," + mc.mouseHandler.ypos() + " scale=" + mc.getWindow().getGuiScale()
                    + " active=" + mc.isWindowActive() + " ptr=" + (el(mc, "#ptr") == null ? null : el(mc, "#ptr").text()) + " tick=" + ticks + "->" + more;
        });
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
