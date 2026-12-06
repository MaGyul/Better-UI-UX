package dev.magyul.betteruiux.fabric.test;

import dev.magyul.betteruiux.mc26.UiOpener;
import dev.magyul.betteruiux.mc26.render.PackShaders;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;

/**
 * 팩 GLSL 셰이더 0단계 시제품(docs/shader-plan.md): (a) 모드의 ShaderSource 로 컴파일, (b) 프레임 값 블록 + 요소 번호, (c) 바닐라 blit 의 텍스처 칸.
 * 플라스마(uTime·크기), 상한을 넣은 {@code while (true)}(게임이 멈추지 않고 상한에서 끝난다), 문법 오류(게임이 죽지 않고 오류만 남는다)를 본다.
 */
@SuppressWarnings("UnstableApiUsage")
public class ShaderProtoClientGameTest implements FabricClientGameTest {
    private static final String PLASMA = """
            vec4 effect(vec2 uv, vec4 color) {
                float t = uTime * 2.0;
                vec2 p = uv * uSize / 16.0;
                float v = sin(p.x + t) + sin(p.y + t * 0.7) + sin((p.x + p.y) * 0.5 + t * 1.3);
                return vec4(0.5 + 0.5 * sin(v), 0.5 + 0.5 * sin(v + 2.094), 0.5 + 0.5 * sin(v + 4.189), 1.0);
            }
            """;

    /** 상한은 S4 에서 애드온이 넣을 줄을 손으로 넣었다. 상한 256 이면 x = 0.256. */
    private static final String LOOP = """
            vec4 effect(vec2 uv, vec4 color) {
                float x = 0.0;
                while (true) {
                    if (++_uiuxIter > uIterMax) break;
                    x += 0.001;
                }
                return vec4(x, 0.2, 0.8, 1.0);
            }
            """;

    private static final String BROKEN = """
            vec4 effect(vec2 uv, vec4 color) {
                return vec4(nope, 1.0);
            }
            """;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        Path base = FabricLoader.getInstance().getConfigDir().resolve("better-uiux");
        try {
            Files.createDirectories(base.resolve("ui"));
            Files.writeString(base.resolve("ui/gt_shader.uiml"), "<screen use=\"none\"><label text=\"shader proto\"/></screen>");
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        ctx.runOnClient(mc -> UiOpener.open("gt_shader", base, false));
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.uiId().equals("gt_shader"));
        try {
            PackShaders.testOverlay = g -> {
                var plasma = PackShaders.pipeline("gt_plasma", PLASMA);
                PackShaders.draw(g, plasma, 20, 30, 160, 100, 1f, -1, -1, 4096);
                var loop = PackShaders.pipeline("gt_loop", LOOP);
                PackShaders.draw(g, loop, 200, 30, 100, 100, 1f, -1, -1, 256);
                var half = PackShaders.pipeline("gt_plasma", PLASMA);
                PackShaders.draw(g, half, 320, 30, 60, 100, 0.4f, -1, -1, 4096);   // 같은 파이프라인 둘째 요소(다른 번호·불투명도)
                PackShaders.pipeline("gt_broken", BROKEN);
            };
            ctx.waitTicks(20);                                              // while (true) 가 상한에서 끝나지 않으면 여기서 멈춘다
            String plasmaErr = ctx.computeOnClient(mc -> PackShaders.error("gt_plasma"));
            String loopErr = ctx.computeOnClient(mc -> PackShaders.error("gt_loop"));
            String brokenErr = ctx.computeOnClient(mc -> PackShaders.error("gt_broken"));
            int bound = ctx.computeOnClient(mc -> PackShaders.boundDraws());
            ctx.takeScreenshot("shader-proto");
            long nanos = ctx.computeOnClient(mc -> PackShaders.lastGpuNanos());
            System.out.println("[shader-proto] GPU time of pack shaders in one frame: " + nanos + " ns, latency " + ctx.computeOnClient(mc -> PackShaders.lastLatencyFrames()) + " frames");
            check(nanos >= 0, "GPU 타임스탬프로 셰이더 시간을 읽을 수 있어야 한다: " + nanos);
            check(plasmaErr == null, "플라스마가 컴파일돼야 한다: " + plasmaErr);
            check(loopErr == null, "상한을 넣은 반복이 컴파일돼야 한다: " + loopErr);
            check(brokenErr != null, "문법 오류는 오류로 남아야 한다(게임은 계속)");
            check(bound > 0, "그리기 직전에 값 블록이 묶여야 한다: " + bound);
            check(brokenErr.contains("gt_broken:2:") && brokenErr.contains("nope"), "오류 줄은 제작자 코드 기준(2번째 줄)이어야 한다: " + brokenErr);
        } finally {
            PackShaders.testOverlay = null;
        }
        packShaders(ctx);
        demoPack(ctx);
        ctx.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.TitleScreen()));
    }

    /**
     * 1단계 끝에서 끝까지: 팩 문서의 CSS {@code shader("fx/plasma.fsh", 2, #FF8000)}(팩 상대 경로, uniform 선언 순서의 인자, 둥근 모서리),
     * 애드온이 넣은 상한으로 끝나는 {@code while (true)}, 오류 셰이더는 그 층만 비우고 제작자 줄로 알린다.
     */
    private void packShaders(ClientGameTestContext ctx) {
        Path packs = FabricLoader.getInstance().getGameDir().resolve("uiuxpacks/gt_shader");
        try {
            Files.createDirectories(packs.resolve("fx"));
            Files.writeString(packs.resolve("manifest.json"), "{\"format\": 1}");
            Files.writeString(packs.resolve("fx/plasma.fsh"), """
                    uniform float speed = 1.0;
                    uniform vec4 tint;
                    vec4 effect(vec2 uv, vec4 color) {
                        float t = uTime * speed;
                        vec2 p = uPixel / 16.0;
                        float v = sin(p.x + t) + sin(p.y + t * 0.7);
                        return mix(vec4(0.5 + 0.5 * sin(v), 0.5 + 0.5 * sin(v + 2.0), 0.5 + 0.5 * sin(v + 4.0), 1.0), tint, 0.3);
                    }
                    """);
            Files.writeString(packs.resolve("fx/spin.fsh"), """
                    vec4 effect(vec2 uv, vec4 color) {
                        float x = 0.0;
                        while (x >= 0.0) { x += 0.001; }        // 증명 못 하는 반복: 상한에서만 끝난다
                        return vec4(x, 0.3, 0.3, 1.0);
                    }
                    """);
            Files.writeString(packs.resolve("fx/forever.fsh"), """
                    vec4 effect(vec2 uv, vec4 color) {
                        float x = 0.0;
                        while (true) { x += 0.001; }            // 확실한 무한 반복: 거절
                        return vec4(x);
                    }
                    """);
            Files.writeString(packs.resolve("fx/bad.fsh"), """
                    // 둘째 줄이 아니라 넷째 줄에 오류
                    vec4 effect(vec2 uv, vec4 color) {
                        float a = 1.0;
                        return vec4(nope, a);
                    }
                    """);
            Files.writeString(packs.resolve("main.uiml"), """
                    <screen use="none">
                      <style>
                        #a { width: 160; height: 90; border-radius: 16; background-image: shader("fx/plasma.fsh", 2, #FF8000); }
                        #b { width: 90; height: 90; background-image: shader("fx/spin.fsh"); }
                        #c { width: 60; height: 90; background: #335; background-image: shader("fx/bad.fsh"); }
                        #d { width: 40; height: 90; background: #533; background-image: shader("fx/forever.fsh"); }
                      </style>
                      <row anchor="center" gap="10"><panel id="a"/><panel id="b"/><panel id="c"/><panel id="d"/></row>
                    </screen>
                    """);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        check(ctx.computeOnClient(mc -> dev.magyul.betteruiux.mc26.render.ShaderDraws.addonPresent()), "개발 실행에는 shader-glsl 애드온이 있어야 한다");
        ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.UiApi.reloadPacks());
        ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.UiApi.open("packs:gt_shader/main"));
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.document() != null && !s.document().layoutPending());
        ctx.waitTicks(30);                                                  // while (true) 가 상한에서 끝나지 않으면 여기서 멈춘다
        ctx.takeScreenshot("shader-pack");
        java.util.List<String> warnings = ctx.computeOnClient(mc -> ((UiScreen) mc.gui.screen()).document().warnings());
        String bad = warnings.stream().filter(w -> w.contains("bad.fsh")).findFirst().orElse("");
        check(warnings.stream().noneMatch(w -> w.contains("plasma.fsh") || w.contains("spin.fsh")), "plasma·spin 은 경고 없이 그려야 한다: " + warnings);
        check(bad.contains("nope") && bad.contains("line 4"), "오류는 제작자 줄(4)로 알린다: " + warnings);
        check(warnings.stream().anyMatch(w -> w.contains("forever.fsh") && w.contains("never ends")), "확실한 무한 반복은 거절한다: " + warnings);
        // F11g: 폴더 팩의 셰이더 오류는 그 파일의 절대 경로·제작자 줄을 달아 편집기(VS Code)가 .fsh 파일에 표시한다
        String pos = ctx.computeOnClient(mc -> ((UiScreen) mc.gui.screen()).document().diagnostics().stream()
                .map(e -> e.diagnostic()).filter(d -> d.message().contains("bad.fsh") && d.pos() != null)
                .map(d -> d.pos().file() + "@" + d.pos().line()).findFirst().orElse(""));
        check(pos.endsWith("@4") && java.nio.file.Path.of(pos.substring(0, pos.lastIndexOf('@'))).isAbsolute()
                && pos.replace('\\', '/').contains("fx/bad.fsh@"), "셰이더 오류는 파일 위치를 단다: " + pos);
        int iter = ctx.computeOnClient(mc -> PackShaders.iterMax());
        System.out.println("[shader-pack] iterMax after 30 ticks: " + iter + ", GPU " + ctx.computeOnClient(mc -> PackShaders.lastGpuNanos()) + " ns");
    }

    /**
     * 예제 관문(docs/shader-plan.md S1): 내장 팩 {@code better_uiux:shader_demo} 의 예제가 모두 경고 없이 {@code effect()} 만으로 그려진다.
     * 호버 예제(빛, 물결, shader() 전환, 디졸브)는 마우스를 올린 뒤 다시 찍는다.
     */
    private void demoPack(ClientGameTestContext ctx) {
        // 예제 팩은 애드온 jar 의 uiux/shader_demo(설치하면 better_uiux_shader:shader_demo). 개발 실행에서는 애드온이 모드로 잡히지 않으므로 클래스패스에서 팩 폴더로 옮긴다
        Path demo = FabricLoader.getInstance().getGameDir().resolve("uiuxpacks/shader_demo");
        try {
            for (String f : new String[] {"manifest.json", "index.uiml", "fx/flow.fsh", "fx/water.fsh", "fx/spotlight.fsh", "fx/border.fsh", "fx/ripple.fsh",
                    "fx/wave.fsh", "fx/dissolve.fsh", "fx/mask.fsh"}) {
                try (var in = ShaderProtoClientGameTest.class.getClassLoader().getResourceAsStream("uiux/shader_demo/" + f)) {
                    check(in != null, "애드온 리소스에 예제 팩 파일이 있어야 한다: " + f);
                    Files.createDirectories(demo.resolve(f).getParent());
                    Files.write(demo.resolve(f), in.readAllBytes());
                }
            }
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.UiApi.reloadPacks());
        ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.UiApi.open("packs:shader_demo/index"));
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.document() != null && !s.document().layoutPending());
        ctx.waitTicks(20);
        ctx.takeScreenshot("shader-demo");
        java.util.List<String> warnings = ctx.computeOnClient(mc -> ((UiScreen) mc.gui.screen()).document().warnings());
        check(warnings.isEmpty(), "예제 팩은 경고 없이 그려져야 한다: " + warnings);
        for (String id : new String[] {"#spot", "#ripple", "#speed", "#dissolve"}) {
            int[] c = ctx.computeOnClient(mc -> {
                var e = ((UiScreen) mc.gui.screen()).document().query(id);
                return new int[] {e.x() + e.width() / 3, e.y() + e.height() / 3};
            });
            double gs = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
            ctx.getInput().setCursorPos(c[0] * gs, c[1] * gs);
            ctx.waitTicks(12);
            ctx.takeScreenshot("shader-demo-hover-" + id.substring(1));
        }
        warnings = ctx.computeOnClient(mc -> ((UiScreen) mc.gui.screen()).document().warnings());
        check(warnings.isEmpty(), "호버 뒤에도 경고가 없어야 한다: " + warnings);
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
