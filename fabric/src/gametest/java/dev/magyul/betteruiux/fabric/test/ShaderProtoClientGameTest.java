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
            ctx.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.TitleScreen()));
        }
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
