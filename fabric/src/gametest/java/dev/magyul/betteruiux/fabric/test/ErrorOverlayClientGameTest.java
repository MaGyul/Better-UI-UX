package dev.magyul.betteruiux.fabric.test;

import static com.mojang.blaze3d.platform.InputConstants.KEY_A;
import static com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE;
import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;

import dev.magyul.betteruiux.core.diag.ErrorPanel;
import dev.magyul.betteruiux.core.diag.UiDiagnostic;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.mc26.UiOpener;
import dev.magyul.betteruiux.mc26.screen.UiErrorScreen;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;

/**
 * 개발 모드 오류 화면을 실제 게임에서 확인한다: XML 오류 → 패널(위치·코드 프레임), Esc 로 닫기, 파일을 고치면 핫리로드로 사라짐,
 * 스크립트 예외 → 입력을 막는 패널, CSS 경고 → 배지만, {@code /uiux open} 실패 → 오류 화면, {@code overlay = "off"} → 예전 띠.
 */
@SuppressWarnings("UnstableApiUsage")
public class ErrorOverlayClientGameTest implements FabricClientGameTest {
    private Path base;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        base = FabricLoader.getInstance().getConfigDir().resolve("better-uiux");
        config("");
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            ctx.runOnClient(mc -> {
                mc.options.guiScale().set(2);
                mc.resizeGui();
            });
            ctx.waitTicks(3);

            // 1) XML 문법 오류: 화면을 열고 오류 패널을 덮는다. 위치(파일:줄)와 코드 프레임이 있다.
            write("gt_err.uiml", "<screen>\n  <label text='a'>\n</screen>\n");
            open(ctx, "gt_err");
            waitFor(ctx, () -> panelOpen(ctx), "XML 오류면 오류 패널이 열린다");
            UiDiagnostic xml = firstItem(ctx).diagnostic();
            check(xml.kind() == UiDiagnostic.Kind.XML && xml.pos() != null && xml.pos().file().endsWith("gt_err.uiml") && xml.pos().line() == 3,
                    "XML 오류의 위치: " + xml);
            check(xml.frame() != null, "코드 프레임이 있다");
            ctx.takeScreenshot("error-overlay-xml");

            ctx.getInput().pressKey(KEY_ESCAPE);
            waitFor(ctx, () -> !panelOpen(ctx), "Esc 로 패널을 닫는다");
            check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiScreen), "패널을 닫아도 화면은 남는다");

            write("gt_err.uiml", "<screen>\n  <label id='ok' text='fixed'/>\n</screen>\n");
            waitFor(ctx, () -> el(ctx, "#ok") != null, "고치고 저장하면 핫리로드로 나타난다", 200);
            check(!panelOpen(ctx), "오류가 없으면 패널은 닫혀 있다");

            // 2) 스크립트 예외(클릭 핸들러): 입력을 막는 패널, 메시지와 위치
            write("gt_err_js.uiml", """
                    <screen>
                      <button id="boom" anchor="center" width="80" height="20" text="boom"/>
                      <label id="ready" text="-" anchor="top-left"/>
                      <script>
                        document.getElementById('boom').addEventListener('click', function () {
                          throw new Error('kaboom');
                        });
                        document.getElementById('ready').textContent = 'ready';
                      </script>
                    </screen>
                    """);
            open(ctx, "gt_err_js");
            waitFor(ctx, () -> el(ctx, "#ready") != null && "ready".equals(el(ctx, "#ready").text()), "스크립트가 준비된다", 200);
            check(!panelOpen(ctx), "오류가 나기 전에는 패널이 없다");
            click(ctx, "#boom");
            waitFor(ctx, () -> panelOpen(ctx), "잡히지 않은 스크립트 오류로 패널이 열린다");
            UiDiagnostic js = firstItem(ctx).diagnostic();
            check(js.kind() == UiDiagnostic.Kind.SCRIPT && js.message().contains("kaboom"), "스크립트 오류: " + js);
            check(js.pos() != null && js.pos().line() == 6, "문서 안 <script> 의 줄(문서 기준): " + js.pos());
            check(!js.stack().isEmpty(), "JS 스택이 있다");
            ctx.takeScreenshot("error-overlay-script");
            ctx.getInput().pressKey(KEY_A);
            ctx.waitTicks(3);
            check(panelOpen(ctx), "다른 키는 패널이 먹는다(완전 차단)");
            ctx.getInput().pressKey(KEY_ESCAPE);
            waitFor(ctx, () -> !panelOpen(ctx), "Esc 로 닫는다");
            click(ctx, "#boom");                                  // 같은 오류가 또 나도 다시 열지 않는다
            ctx.waitTicks(10);
            check(!panelOpen(ctx), "닫은 오류는 다시 띄우지 않는다");

            // 3) CSS 경고는 막지 않는다(배지만)
            write("gt_err_css.uiml", "<screen>\n<style>\n.a { colr: red }\n</style>\n<label class='a' text='x'/>\n</screen>\n");
            open(ctx, "gt_err_css");
            ctx.waitTicks(5);
            check(!panelOpen(ctx), "경고만으로는 패널을 열지 않는다");
            check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiScreen s && !s.document().diagnostics().isEmpty()), "경고는 남아 있다(배지)");
            ctx.takeScreenshot("error-overlay-css-badge");

            // 4) /uiux open 실패 → 오류 화면, 닫으면 이전 화면
            ctx.runOnClient(mc -> mc.gui.setScreen(null));
            ctx.waitTicks(2);
            ctx.runOnClient(mc -> UiOpener.open("gt_missing_nope", base, false));
            waitFor(ctx, () -> ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiErrorScreen), "파일이 없으면 오류 화면");
            ctx.takeScreenshot("error-overlay-open-failed");
            ctx.getInput().pressKey(KEY_ESCAPE);
            waitFor(ctx, () -> ctx.computeOnClient(mc -> mc.gui.screen() == null), "닫으면 이전 화면(게임)으로");

            // 5) overlay = "off": 예전 띠(패널 없음)
            config("[errors]\noverlay = \"off\"\n");
            write("gt_err.uiml", "<screen>\n  <label text='a'>\n</screen>\n");
            open(ctx, "gt_err");
            ctx.waitTicks(5);
            check(!panelOpen(ctx), "꺼 두면 패널이 없다");
            ctx.runOnClient(mc -> mc.gui.setScreen(null));
            ctx.waitTicks(5);
        } finally {
            config("");
        }
    }

    private void config(String extra) {
        try {
            Files.createDirectories(base.resolve("ui"));
            Files.writeString(base.resolve("config.toml"), "[hotReload]\nenabled = true\n[scripting]\nenabled = true\n" + extra);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private void write(String name, String text) {
        try {
            Files.writeString(base.resolve("ui").resolve(name), text);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private void open(ClientGameTestContext ctx, String id) {
        ctx.runOnClient(mc -> UiOpener.open(id, base, false));
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.uiId().equals(id));
        ctx.waitTicks(2);
    }

    private static boolean panelOpen(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiScreen s && s.errorPanelOpen());
    }

    private static ErrorPanel.Item firstItem(ClientGameTestContext ctx) {
        List<ErrorPanel.Item> items = ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiScreen s ? s.errorPanelItems() : List.of());
        check(!items.isEmpty(), "패널에 항목이 있다");
        return items.get(0);
    }

    private static UiElement el(ClientGameTestContext ctx, String sel) {
        return ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiScreen s ? s.document().query(sel) : null);
    }

    private static void click(ClientGameTestContext ctx, String sel) {
        double[] at = ctx.computeOnClient(mc -> {
            UiElement e = mc.gui.screen() instanceof UiScreen s ? s.document().query(sel) : null;
            double gs = mc.getWindow().getGuiScale();
            return e == null ? new double[] {2, 2} : new double[] {(e.x() + e.width() / 2.0) * gs, (e.y() + e.height() / 2.0) * gs};
        });
        ctx.getInput().setCursorPos(at[0], at[1]);
        ctx.waitTicks(2);
        ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
    }

    private static void waitFor(ClientGameTestContext ctx, java.util.function.BooleanSupplier cond, String what) { waitFor(ctx, cond, what, 100); }

    private static void waitFor(ClientGameTestContext ctx, java.util.function.BooleanSupplier cond, String what, int ticks) {
        for (int i = 0; i < ticks; i++) {
            if (cond.getAsBoolean()) return;
            ctx.waitTick();
        }
        throw new AssertionError(what);
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
