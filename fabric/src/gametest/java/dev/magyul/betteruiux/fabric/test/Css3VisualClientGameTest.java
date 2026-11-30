package dev.magyul.betteruiux.fabric.test;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.edit.EditorController;
import dev.magyul.betteruiux.core.layout.LayoutBox;
import dev.magyul.betteruiux.mc26.UiOpener;
import dev.magyul.betteruiux.mc26.render.FilterPipelines;
import dev.magyul.betteruiux.mc26.render.GradientTextures;
import dev.magyul.betteruiux.mc26.render.RoundPipelines;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import java.awt.image.BufferedImage;
import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import net.minecraft.resources.Identifier;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;

/**
 * 스크린샷의 실제 픽셀로 렌더링을 확인한다(창 1920x1080 — build.gradle.kts 의 --width/--height — 에서 GUI 배율 1~4): 둥근 모서리의 모서리 픽셀이 비어 있고 가운데는 채워지며,
 * 그라디언트의 위/아래 색이 다르고, 배율이 달라도 같은 모양으로 그려진다. 그리고 View 메뉴의 상태 미리보기(hover/active/focus)를 실제로 눌러 본다.
 */
@SuppressWarnings("UnstableApiUsage")
public class Css3VisualClientGameTest implements FabricClientGameTest {
    private Path base;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        base = FabricLoader.getInstance().getConfigDir().resolve("better-uiux");
        writeFixtures();
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
                        for (int scale : new int[] {1, 2, 3, 4}) pixels(ctx, scale);
            ctx.runOnClient(mc -> {
                mc.options.guiScale().set(1);
                mc.resizeGui();
            });
            ctx.waitTicks(3);
            statePreviewMenu(ctx);
            ctx.runOnClient(mc -> {
                mc.options.guiScale().set(2);
                mc.resizeGui();
            });
            ctx.waitTicks(3);
            newFeatures(ctx);
            phase8(ctx);
            shaderCaches(ctx);
            translucentItems(ctx);
        }
    }

    /**
     * F10c 반투명 아이템: opacity 0.5 인 아이템은 흰 바탕과 섞여 그려지고(전에는 50% 아래에서 숨기고 그 위는 불투명), 0.25 도 보인다.
     * 아이템 아틀라스 조각을 붙이는 믹스인이 미리 곱한 색을 쓴다.
     */
    private void translucentItems(ClientGameTestContext ctx) {
        open(ctx, "gt_vis_items", false);
        ctx.waitTicks(5);
        BufferedImage img = read(ctx.takeScreenshot("vis-translucent-items"));
        int s = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        double sx = img.getWidth() / (double) ctx.computeOnClient(mc -> mc.getWindow().getWidth());
        int[][] c = new int[3][];
        String[] ids = {"i100", "i50", "i25"};
        for (int i = 0; i < 3; i++) {
            LayoutBox b = box(ctx, ids[i]);
            c[i] = px(img, sx, b.x + b.w / 2, b.y + b.h / 2, s);
        }
        int bright0 = c[0][0] + c[0][1] + c[0][2], bright50 = c[1][0] + c[1][1] + c[1][2], bright25 = c[2][0] + c[2][1] + c[2][2];
        check(bright0 < 3 * 90, "불투명한 흑요석은 어둡다: " + hex(c[0]));
        check(bright50 > bright0 + 3 * 60 && bright50 < 3 * 230, "opacity 0.5 의 아이템은 흰 바탕과 섞인다: " + hex(c[1]) + " (불투명 " + hex(c[0]) + ")");
        check(bright25 > bright50 + 3 * 25 && bright25 < 3 * 250, "opacity 0.25 는 더 옅지만 보인다: " + hex(c[2]));
    }

    /**
     * code-issues 8.4-4 / 8.4-8: border-radius·그림자 흐림·그라디언트 각도·불투명도를 프레임마다 다른 값으로 움직여도
     * (1) 둥근 모양 파이프라인 캐시가 차서 멈추지 않고 오래 안 쓴 것을 지우며, 그 뒤 처음 보는 정적인 둥근 모양·그라디언트도 근사가 아니라 셰이더로 정확히 그린다.
     * (2) 불투명도는 색 띠에 굽지 않아 페이드가 띠 텍스처를 새로 만들지 않는다.
     * (3) 한 프레임에 색 띠가 64개보다 많이 필요해도 그 프레임이 쓰는 띠를 중간에 해제하지 않는다(해제는 프레임 끝, 쓰지 않은 것만).
     */
    private void shaderCaches(ClientGameTestContext ctx) {
        open(ctx, "gt_vis_bands", false);
        ctx.waitTicks(5);
        int held = ctx.computeOnClient(mc -> GradientTextures.cachedCount());
        check(held >= 70, "한 프레임에 쓰는 색 띠(70개)는 그 프레임 동안 모두 남아 있어야 한다: " + held);
        BufferedImage img = read(ctx.takeScreenshot("vis-gradient-bands"));
        int s = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        double sx = img.getWidth() / (double) ctx.computeOnClient(mc -> mc.getWindow().getWidth());
        int[] reds = new int[3];
        int[] which = {0, 35, 69};
        for (int n = 0; n < which.length; n++) {
            LayoutBox b = box(ctx, "b" + which[n]);
            int[] top = px(img, sx, b.x + b.w / 2, b.y + 3, s), bottom = px(img, sx, b.x + b.w / 2, b.y + b.h - 4, s);
            check(top[0] > top[2] + 60 && bottom[2] > bottom[0] + 60, "띠 #" + which[n] + " 는 빨강 → 파랑으로 그려져야 한다: " + hex(top) + " / " + hex(bottom));
            reds[n] = top[0];
        }
        // 첫 색의 빨강이 #0(FF) > #35(DC) > #69(BA) 로 줄어든다. 프레임 중간에 해제된 텍스처는 GL 이 이름을 다시 쓰므로 앞 상자가 뒤 상자의 띠로 그려진다
        check(reds[0] > reds[1] + 15 && reds[1] > reds[2] + 15, "상자마다 자기 색 띠로 그려져야 한다(해제된 텍스처를 쓰지 않음): " + java.util.Arrays.toString(reds));

        // 캐시가 차기 전에는 한 프레임 몫 없이 만든다: 처음 보는 반지름 20개·필터 10개를 연 첫 프레임부터 모두 정확히 그린다(근사·필터 없음으로 넘기지 않는다)
        int rounds0 = ctx.computeOnClient(mc -> RoundPipelines.cachedCount()), filters0 = ctx.computeOnClient(mc -> FilterPipelines.cachedCount());
        check(rounds0 + 20 <= 64 && filters0 + 10 <= 48, "앞 단계가 캐시를 너무 채웠다(테스트 전제): " + rounds0 + " / " + filters0);
        int rDenied0 = ctx.computeOnClient(mc -> RoundPipelines.deniedCount()), fDenied0 = ctx.computeOnClient(mc -> FilterPipelines.deniedCount());
        open(ctx, "gt_vis_burst", false);
        int rDenied = ctx.computeOnClient(mc -> RoundPipelines.deniedCount()) - rDenied0, fDenied = ctx.computeOnClient(mc -> FilterPipelines.deniedCount()) - fDenied0;
        check(rDenied == 0 && fDenied == 0, "캐시가 차기 전에는 새 조합을 미루지 않는다(둥근 모양 / 필터 거절 수): " + rDenied + " / " + fDenied);

        open(ctx, "gt_vis_churn", false);
        int created0 = ctx.computeOnClient(mc -> GradientTextures.createdCount());
        int rClosed0 = ctx.computeOnClient(mc -> RoundPipelines.closedCount());
        for (int i = 0; i < 120; i++) {
            int k = i;
            ctx.runOnClient(mc -> {
                var el = ((UiScreen) mc.gui.screen()).document().query("#anim");
                el.setStyle("border-radius", Integer.toString(1 + k % 60));
                el.setStyle("box-shadow", "0 0 " + (1 + k % 47) + " #000000");
                el.setStyle("background", "linear-gradient(" + (k * 3 % 360) + "deg, #FF0000, #0000FF)");
                el.setStyle("opacity", String.format(java.util.Locale.ROOT, "%.2f", 0.2 + (k % 80) / 100.0));
            });
            ctx.waitTick();
        }
        ctx.waitTicks(3);
        int pipelines = ctx.computeOnClient(mc -> RoundPipelines.cachedCount());
        check(pipelines <= 64 + 8, "둥근 모양 파이프라인은 오래 안 쓴 것부터 지워져야 한다: " + pipelines);
        // 지운 것은 게임의 파이프라인 캐시에서도 빠져 닫힌다(우리 캐시에서만 지우면 컴파일된 것이 게임 쪽에 끝없이 쌓인다)
        int rClosed = ctx.computeOnClient(mc -> RoundPipelines.closedCount()) - rClosed0, rCompiled = ctx.computeOnClient(mc -> RoundPipelines.compiledCount());
        check(rClosed >= 30, "지운 둥근 모양 파이프라인의 컴파일된 것을 닫아야 한다: " + rClosed);
        check(rCompiled >= 0 && rCompiled <= 64 + 16, "게임 캐시에 남은 둥근 모양 파이프라인도 상한 안이어야 한다: " + rCompiled);
        int created = ctx.computeOnClient(mc -> GradientTextures.createdCount()) - created0;
        check(created <= 2, "불투명도·각도만 바뀌는 그라디언트는 색 띠를 새로 만들지 않아야 한다: " + created);
        int after = ctx.computeOnClient(mc -> GradientTextures.cachedCount());
        check(after <= 64, "쓰지 않는 색 띠는 프레임 끝에 64개까지 정리된다: " + after);

        open(ctx, "gt_vis_static", false);
        ctx.waitTicks(5);
        img = read(ctx.takeScreenshot("vis-shader-caches"));
        LayoutBox con = box(ctx, "scon"), solid = box(ctx, "ssolid");
        int[] conBottom = px(img, sx, con.x + con.w / 2, con.y + con.h - 4, s), conTop = px(img, sx, con.x + con.w / 2 + 3, con.y + 3, s);
        check(conBottom[1] > conBottom[0] + 60 && conBottom[1] > conBottom[2] + 60,
                "애니메이션 뒤에 처음 보는 원뿔 그라디언트도 셰이더로 그린다(근사면 한 색): 아래쪽은 초록 쪽: " + hex(conBottom));
        check(conTop[2] > conTop[1] + 40 || conTop[0] > conTop[1] + 40, "원뿔 그라디언트 위쪽은 초록이 아니다: " + hex(conTop));
        int[] sc = px(img, sx, solid.x + solid.w / 2, solid.y + solid.h / 2, s), sk = px(img, sx, solid.x, solid.y, s);
        check(isNear(sc, 0x00, 0xDD, 0x00, 30) && !isNear(sk, 0x00, 0xDD, 0x00, 60), "처음 보는 반지름(23)의 둥근 상자: " + hex(sc) + " / " + hex(sk));

        quietBurst(ctx);
        unrelatedPipelines(ctx);
        filterCaches(ctx, s, sx);
    }

    /**
     * 캐시가 한 번 찬 뒤에도 애니메이션이 멈추고 한동안(60 프레임) 지운 것이 없으면 한 프레임 몫(16)을 다시 풀어, 처음 보는 반지름 20개를 연 첫 프레임부터 모두 정확히 그린다.
     */
    private void quietBurst(ClientGameTestContext ctx) {
        ctx.waitTicks(80);
        int rounds = ctx.computeOnClient(mc -> RoundPipelines.cachedCount());
        check(rounds >= 64, "애니메이션 뒤에는 둥근 모양 캐시가 차 있어야 한다(테스트 전제): " + rounds);
        int denied0 = ctx.computeOnClient(mc -> RoundPipelines.deniedCount());
        open(ctx, "gt_vis_burst2", false);
        int denied = ctx.computeOnClient(mc -> RoundPipelines.deniedCount()) - denied0;
        check(denied == 0, "애니메이션이 멈춘 뒤에는 캐시가 차 있어도 새 조합을 미루지 않는다(거절 수): " + denied);
    }

    /**
     * 게임의 파이프라인 캐시에 이 모드와 상관없는 파이프라인이 1200 개 더 생겨도(큰 모드팩이 나중에 컴파일하는 것) 재활용이 꺼지지 않는다:
     * 누수 감시는 이 모드의 파이프라인만 센다.
     */
    private void unrelatedPipelines(ClientGameTestContext ctx) {
        List<RenderPipeline> added = new java.util.ArrayList<>();
        ctx.runOnClient(mc -> {
            Map<RenderPipeline, CompiledRenderPipeline> m = gamePipelineCache();
            RenderPipeline vanilla = m.keySet().stream().filter(k -> "minecraft".equals(k.getLocation().getNamespace())).findFirst()
                    .orElseThrow(() -> new AssertionError("게임 캐시에 바닐라 파이프라인이 없다"));
            CompiledRenderPipeline compiled = m.get(vanilla);      // 맵의 항목 객체는 넣으면(재해시) 다른 칸을 가리키므로 값을 먼저 꺼내 둔다
            for (int i = 0; i < 1200; i++) {
                RenderPipeline p = RenderPipeline.builder().withLocation(Identifier.parse("minecraft:gt_unrelated_" + i))
                        .withVertexShader(vanilla.getShaders().get(ShaderType.VERTEX))
                        .withFragmentShader(vanilla.getShaders().get(ShaderType.FRAGMENT))
                        .withPrimitiveTopology(vanilla.getPrimitiveTopology()).build();   // 컴파일하지 않는다: 값은 바닐라 것을 같이 쓴다
                m.put(p, compiled);
                added.add(p);
            }
        });
        try {
            open(ctx, "gt_vis_churn", false);
            int closed0 = ctx.computeOnClient(mc -> RoundPipelines.closedCount()), denied0 = ctx.computeOnClient(mc -> RoundPipelines.deniedCount());
            for (int i = 0; i < 40; i++) {
                int k = i;
                ctx.runOnClient(mc -> {
                    var el = ((UiScreen) mc.gui.screen()).document().query("#anim");
                    el.setStyle("border-radius", Integer.toString(2 + k));
                    el.setStyle("box-shadow", "0 0 " + (3 + k) + " #000000");
                });
                ctx.waitTick();
            }
            ctx.waitTicks(3);
            int closed = ctx.computeOnClient(mc -> RoundPipelines.closedCount()) - closed0, denied = ctx.computeOnClient(mc -> RoundPipelines.deniedCount()) - denied0;
            check(closed >= 40, "상관없는 파이프라인이 늘어도 지운 둥근 모양 파이프라인을 계속 닫아야 한다: " + closed);
            check(denied == 0, "상관없는 파이프라인이 늘어도 재활용이 꺼져 새 조합을 거절하면 안 된다: " + denied);
        } finally {
            ctx.runOnClient(mc -> {
                Map<RenderPipeline, CompiledRenderPipeline> m = gamePipelineCache();
                for (RenderPipeline p : added) m.remove(p);         // 값은 바닐라 것을 같이 쓰므로 닫지 않는다
            });
        }
    }

    /** 게임의 지금 파이프라인 캐시(없으면 대체 캐시)의 내용. 비공개 필드라 이름으로 읽는다(26.x 는 난독화가 없다). */
    @SuppressWarnings("unchecked")
    private static Map<RenderPipeline, CompiledRenderPipeline> gamePipelineCache() {
        try {
            Field cur = RenderSystem.class.getDeclaredField("currentPipelineCache"), fb = RenderSystem.class.getDeclaredField("fallbackPipelineCache");
            Field map = PipelineCache.class.getDeclaredField("cache");
            cur.setAccessible(true);
            fb.setAccessible(true);
            map.setAccessible(true);
            Object pc = cur.get(null) != null ? cur.get(null) : fb.get(null);
            return (Map<RenderPipeline, CompiledRenderPipeline>) map.get(pc);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("게임의 파이프라인 캐시를 읽지 못했다", e);
        }
    }

    /**
     * 색 필터 쪽(code-issues 8.4-4 / 8.4-8): {@code filter: hue-rotate()} 를 48개보다 많은 값으로 움직여도 필터 파이프라인은 오래 안 쓴 것을 지우고(게임 캐시에서도 닫는다),
     * 그 뒤 처음 보는 필터를 건 이미지도 필터대로 그린다. 필터 아래 그라디언트는 색 행렬을 띠에 굽는데, 한 프레임에 그런 띠가 64개보다 많아도 그 프레임이 쓰는 띠를 해제하지 않는다.
     */
    private void filterCaches(ClientGameTestContext ctx, int s, double sx) {
        open(ctx, "gt_vis_fchurn", false);
        int fClosed0 = ctx.computeOnClient(mc -> FilterPipelines.closedCount());
        for (int i = 0; i < 120; i++) {
            int k = i;
            ctx.runOnClient(mc -> {
                var doc = ((UiScreen) mc.gui.screen()).document();
                String f = "hue-rotate(" + (k * 3) + "deg)";
                doc.query("#fimg").setStyle("filter", f);
                doc.query("#fgrad").setStyle("filter", f);
            });
            ctx.waitTick();
        }
        ctx.waitTicks(3);
        int filters = ctx.computeOnClient(mc -> FilterPipelines.cachedCount()), fCompiled = ctx.computeOnClient(mc -> FilterPipelines.compiledCount());
        int fClosed = ctx.computeOnClient(mc -> FilterPipelines.closedCount()) - fClosed0;
        check(filters <= 48 + 8, "색 필터 파이프라인은 오래 안 쓴 것부터 지워져야 한다: " + filters);
        check(fClosed >= 10, "지운 색 필터 파이프라인의 컴파일된 것을 닫아야 한다: " + fClosed);
        check(fCompiled >= 0 && fCompiled <= 48 + 8, "게임 캐시에 남은 색 필터 파이프라인도 상한 안이어야 한다: " + fCompiled);
        int bands = ctx.computeOnClient(mc -> GradientTextures.cachedCount());
        check(bands <= 64, "움직이는 필터가 만든 색 띠도 프레임 끝에 64개까지 정리된다: " + bands);

        open(ctx, "gt_vis_fstatic", false);
        BufferedImage img = read(ctx.takeScreenshot("vis-filter-caches"));
        LayoutBox fs = box(ctx, "fs"), fsg = box(ctx, "fsg");
        int[] dim = px(img, sx, fs.x + fs.w / 2, fs.y + fs.h / 2, s);
        check(isNear(dim, 0x80, 0x00, 0x80, 30), "애니메이션 뒤에 처음 보는 필터(brightness(0.5))도 셰이더로 입힌다(마젠타의 절반): " + hex(dim));
        int[] gTop = px(img, sx, fsg.x + fsg.w / 2, fsg.y + 3, s), gBottom = px(img, sx, fsg.x + fsg.w / 2, fsg.y + fsg.h - 4, s);
        check(gTop[1] > gTop[0] + 60 && gTop[2] > gTop[0] + 60 && gBottom[0] > gBottom[2] + 60 && gBottom[1] > gBottom[2] + 60,
                "invert(1) 를 건 빨강 → 파랑 그라디언트는 청록 → 노랑: " + hex(gTop) + " / " + hex(gBottom));

        open(ctx, "gt_vis_fbands", false);
        ctx.waitTicks(5);
        int held = ctx.computeOnClient(mc -> GradientTextures.cachedCount());
        check(held >= 70, "필터를 구운 색 띠(70개)는 그 프레임 동안 모두 남아 있어야 한다: " + held);
        img = read(ctx.takeScreenshot("vis-filter-bands"));
        int[] reds = new int[3];
        int[] which = {0, 35, 69};
        for (int n = 0; n < which.length; n++) {
            LayoutBox b = box(ctx, "fb" + which[n]);
            int[] top = px(img, sx, b.x + b.w / 2, b.y + 3, s);
            reds[n] = top[0];
        }
        // brightness 1 → 0.825 → 0.655: 빨강 FF > D2 > A7. 해제된 띠를 쓰면 앞 상자가 뒤 상자의 띠로 그려진다
        check(reds[0] > reds[1] + 15 && reds[1] > reds[2] + 15, "필터 상자마다 자기 색 띠로 그려져야 한다(해제된 텍스처를 쓰지 않음): " + java.util.Arrays.toString(reds));
    }

    /**
     * CSS3 2차 계획(8A~8E)이 실제 화면에서 맞게 나온다(GUI 배율 2): 색 필터 셰이더(이미지), transform(이동·기울이기)과 그 자리의 히트 테스트,
     * 배경 이미지(크기/위치), border-image, object-fit, visibility, grid 영역.
     */
    private void phase8(ClientGameTestContext ctx) {
        open(ctx, "gt_vis_p8", false);
        ctx.waitTicks(30);
        Path shot = ctx.takeScreenshot("vis-phase8");
        BufferedImage img = read(shot);
        int s = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        double sx = img.getWidth() / (double) ctx.computeOnClient(mc -> mc.getWindow().getWidth());
        java.util.List<String> warnings = ctx.computeOnClient(mc -> ((UiScreen) mc.gui.screen()).document().warnings());
        check(warnings.isEmpty(), "경고 없이 읽혀야 한다: " + warnings);

        LayoutBox inv = box(ctx, "inv"), gray = box(ctx, "gray"), plain = box(ctx, "plain");
        int[] pInv = px(img, sx, inv.x + 20, inv.y + 20, s), pGray = px(img, sx, gray.x + 20, gray.y + 20, s), pPlain = px(img, sx, plain.x + 20, plain.y + 20, s);
        check(isNear(pPlain, 0xFF, 0x00, 0xFF, 30), "필터 없는 이미지는 마젠타: " + hex(pPlain));
        check(isNear(pInv, 0x00, 0xFF, 0x00, 40), "filter: invert(1) 인 이미지는 초록(마젠타의 반대)이어야 한다: " + hex(pInv));
        check(Math.abs(pGray[0] - pGray[1]) < 12 && Math.abs(pGray[1] - pGray[2]) < 12 && pGray[0] > 40 && pGray[0] < 110,
                "filter: grayscale(1) 인 이미지는 회색(밝기 0.28 근처)이어야 한다: " + hex(pGray));

        LayoutBox mv = box(ctx, "mv"), sk = box(ctx, "sk");
        int[] moved = px(img, sx, mv.x + 60 + 20, mv.y + 10, s), origin = px(img, sx, mv.x + 20, mv.y + 10, s);
        check(isNear(moved, 0xFF, 0x00, 0x00, 40), "transform: translate(60px) 로 옮겨진 자리에 그려져야 한다: " + hex(moved));
        check(!isNear(origin, 0xFF, 0x00, 0x00, 80), "원래 자리는 비어 있어야 한다: " + hex(origin));
        String hitMoved = ctx.computeOnClient(mc -> {
            LayoutBox h = ((UiScreen) mc.gui.screen()).document().hitTest(mv.x + 60 + 20, mv.y + 10);
            return h == null ? null : h.id();
        });
        check("mv".equals(hitMoved), "옮겨진 자리에서 마우스가 맞아야 한다: " + hitMoved);
        int[] skOut = px(img, sx, sk.x + sk.w + 10, sk.y + sk.h - 3, s), skIn = px(img, sx, sk.x + sk.w - 3, sk.y + 2, s);
        check(isNear(skOut, 0x00, 0xFF, 0x00, 50), "skewX(45deg): 아래쪽은 오른쪽으로 밀려 상자 밖에 그려진다: " + hex(skOut));
        check(!isNear(skIn, 0x00, 0xFF, 0x00, 80), "skewX(45deg): 위쪽 오른쪽 끝은 비어 있다: " + hex(skIn));

        LayoutBox tile = box(ctx, "tile"), frame = box(ctx, "frame"), fit = box(ctx, "fit"), hid = box(ctx, "hid");
        int[] tCorner = px(img, sx, tile.x + tile.w - 4, tile.y + tile.h - 4, s), tBack = px(img, sx, tile.x + 4, tile.y + 4, s);
        check(isNear(tCorner, 0xFF, 0x00, 0xFF, 40), "배경 이미지(오른쪽 아래, 16px): " + hex(tCorner));
        check(isNear(tBack, 0x00, 0x00, 0x80, 40), "배경색은 그대로: " + hex(tBack));
        int[] fCorner = px(img, sx, frame.x + 1, frame.y + 1, s), fMid = px(img, sx, frame.x + frame.w / 2, frame.y + frame.h / 2, s),
                fEdge = px(img, sx, frame.x + frame.w / 2, frame.y + 1, s);
        check(isNear(fCorner, 0x00, 0xFF, 0x00, 40) && isNear(fEdge, 0x00, 0xFF, 0x00, 40), "border-image: 테두리 조각(초록): " + hex(fCorner) + " / " + hex(fEdge));
        check(isNear(fMid, 0x00, 0x00, 0xFF, 40), "border-image fill: 가운데(파랑): " + hex(fMid));
        int[] fitMid = px(img, sx, fit.x + fit.w / 2, fit.y + fit.h / 2, s), fitSide = px(img, sx, fit.x + 3, fit.y + fit.h / 2, s);
        check(isNear(fitMid, 0xFF, 0x00, 0xFF, 40), "object-fit: contain - 가운데에 이미지: " + hex(fitMid));
        check(isNear(fitSide, 0x10, 0x10, 0x10, 30), "object-fit: contain - 양옆은 비어 있다: " + hex(fitSide));
        int[] hidden = px(img, sx, hid.x + 10, hid.y + 5, s);
        check(isNear(hidden, 0x10, 0x10, 0x10, 30), "visibility: hidden 은 그리지 않는다: " + hex(hidden));
        check(hid.w == 40 && hid.h == 10, "visibility: hidden 도 자리는 차지한다");

        LayoutBox ga = box(ctx, "ga"), gb = box(ctx, "gb"), gc = box(ctx, "gc"), grid = box(ctx, "areas");
        check(ga.w == grid.w && ga.y == grid.y, "grid-template-areas: head 는 윗줄 전체: " + ga.x + "," + ga.y + " " + ga.w + "x" + ga.h);
        check(gb.x == grid.x && gb.y == grid.y + 10 && gb.w == 30, "side 는 둘째 줄 왼쪽 30px: " + gb.x + "," + gb.y + " " + gb.w);
        check(gc.x == grid.x + 30 && gc.w == grid.w - 30, "main 은 둘째 줄 나머지: " + gc.x + " " + gc.w);
    }

    /** 이미지 둥근 모서리, 안쪽 그림자, :has(), row-reverse, 겹치는 애니메이션이 실제 화면에서 맞게 나온다(GUI 배율 2). */
    private void newFeatures(ClientGameTestContext ctx) {
        open(ctx, "gt_vis_new", false);
        ctx.waitTicks(30);                                                  // 외부 이미지는 비동기로 불러온다
        Path shot = ctx.takeScreenshot("vis-new-features");
        BufferedImage img = read(shot);
        int s = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        double sx = img.getWidth() / (double) ctx.computeOnClient(mc -> mc.getWindow().getWidth());
        LayoutBox pic = box(ctx, "pic"), inset = box(ctx, "inset");
        int[] center = px(img, sx, pic.x + pic.w / 2, pic.y + pic.h / 2, s), corner = px(img, sx, pic.x, pic.y, s);
        check(isNear(center, 0xFF, 0x00, 0xFF, 40), "이미지 가운데는 마젠타여야 한다: " + hex(center));
        check(!isNear(corner, 0xFF, 0x00, 0xFF, 80), "둥근 이미지의 모서리 끝 픽셀은 비어 있어야 한다: " + hex(corner));
        int[] edge = px(img, sx, inset.x + 1, inset.y + inset.h / 2, s), mid = px(img, sx, inset.x + inset.w / 2, inset.y + inset.h / 2, s);
        check(edge[0] > edge[1] + 80, "안쪽 그림자(빨강)가 가장자리에 보여야 한다: " + hex(edge));
        check(isNear(mid, 0x00, 0xDD, 0x00, 40), "상자 가운데는 배경(초록) 그대로여야 한다: " + hex(mid));
        LayoutBox rad = box(ctx, "rad");
        int[] rc = px(img, sx, rad.x + rad.w / 2, rad.y + rad.h / 2, s), rk = px(img, sx, rad.x + 1, rad.y + 1, s);
        check(rc[0] > rc[2] + 60, "방사형 그라디언트 가운데는 빨강 쪽이어야 한다: " + hex(rc));
        check(rk[2] > rk[0] + 60, "방사형 그라디언트 모서리는 파랑 쪽이어야 한다: " + hex(rk));
        LayoutBox asym = box(ctx, "asym");
        int[] tlc = px(img, sx, asym.x, asym.y, s), trc = px(img, sx, asym.x + asym.w - 1, asym.y, s);
        check(!isNear(tlc, 0x00, 0xDD, 0x00, 60), "반지름이 다른 모서리: 왼쪽 위(14)는 비어 있어야 한다: " + hex(tlc));
        check(isNear(trc, 0x00, 0xDD, 0x00, 40), "반지름이 다른 모서리: 오른쪽 위(0)는 채워져야 한다: " + hex(trc));
        LayoutBox rg = box(ctx, "rg"), hg = box(ctx, "hg"), con = box(ctx, "con");
        int[] rgTop = px(img, sx, rg.x + rg.w / 2, rg.y + 3, s), rgBot = px(img, sx, rg.x + rg.w / 2, rg.y + rg.h - 4, s), rgCorner = px(img, sx, rg.x, rg.y, s);
        check(rgTop[0] > rgTop[2] + 60 && rgBot[2] > rgBot[0] + 60, "둥근 세로 그라디언트: 위 빨강 → 아래 파랑: " + hex(rgTop) + " / " + hex(rgBot));
        check(!(rgCorner[0] > 200 && rgCorner[2] < 80), "둥근 그라디언트의 모서리 끝은 비어 있어야 한다: " + hex(rgCorner));
        int[] hgL = px(img, sx, hg.x + 3, hg.y + hg.h / 2, s), hgR = px(img, sx, hg.x + hg.w - 4, hg.y + hg.h / 2, s);
        check(hgL[0] > hgL[2] + 60 && hgR[2] > hgR[0] + 60, "가로 그라디언트: 왼쪽 빨강 → 오른쪽 파랑: " + hex(hgL) + " / " + hex(hgR));
        LayoutBox ins2 = box(ctx, "ins2");
        int[] insEdge = px(img, sx, ins2.x + ins2.w / 2, ins2.y + 1, s), insMid = px(img, sx, ins2.x + ins2.w / 2, ins2.y + ins2.h / 2, s);
        check(insEdge[1] < insMid[1] - 60, "블러 안쪽 그림자: 가장자리가 가운데보다 어두워야 한다: " + hex(insEdge) + " vs " + hex(insMid));
        check(isNear(insMid, 0x00, 0xDD, 0x00, 70), "블러 안쪽 그림자: 가운데는 배경색에 가까워야 한다: " + hex(insMid));
        LayoutBox ang = box(ctx, "ang"), rep = box(ctx, "rep"), rcs = box(ctx, "rcs"), cfr = box(ctx, "cfr");
        int[] angBL = px(img, sx, ang.x + 3, ang.y + ang.h - 4, s), angTR = px(img, sx, ang.x + ang.w - 4, ang.y + 3, s);
        check(angBL[0] > angBL[2] + 60 && angTR[2] > angTR[0] + 60, "45도 선형: 왼쪽 아래 빨강 → 오른쪽 위 파랑: " + hex(angBL) + " / " + hex(angTR));
        int[] r2 = px(img, sx, rep.x + 2, rep.y + 8, s), r23 = px(img, sx, rep.x + 23, rep.y + 8, s), r27 = px(img, sx, rep.x + 27, rep.y + 8, s);
        check(r2[0] > r2[2] + 60 && r23[2] > r23[0] + 60 && r27[0] > r27[2] + 60, "반복 그라디언트(25% 주기): 빨강 → 파랑 → 다시 빨강: " + hex(r2) + " " + hex(r23) + " " + hex(r27));
        int[] rcsC = px(img, sx, rcs.x + 20, rcs.y + 20, s), rfar = px(img, sx, rcs.x + 70, rcs.y + 20, s);
        check(rcsC[0] > rcsC[2] + 60 && rfar[2] > rfar[0] + 60, "방사형(circle closest-side at 25% 50%): 중심 빨강, 반지름 밖 파랑: " + hex(rcsC) + " / " + hex(rfar));
        int[] cfRight = px(img, sx, cfr.x + cfr.w - 3, cfr.y + cfr.h / 2 + 2, s), cfTop = px(img, sx, cfr.x + cfr.w / 2, cfr.y + 3, s);
        check(cfRight[0] > cfRight[1] + 60, "원뿔(from 90deg): 오른쪽에서 시작(빨강): " + hex(cfRight));
        check(cfTop[2] > 60 && cfTop[1] > 60 && cfTop[0] < 80, "원뿔(from 90deg): 위쪽은 초록→파랑 사이: " + hex(cfTop));
        int[] conTop = px(img, sx, con.x + con.w / 2 + 2, con.y + 3, s), conBottom = px(img, sx, con.x + con.w / 2, con.y + con.h - 4, s);
        check(conTop[0] > conTop[1] + 60, "원뿔 그라디언트: 위쪽(0도)은 첫 색(빨강)이어야 한다: " + hex(conTop));
        check(conBottom[1] > conBottom[0] + 60 && conBottom[1] > conBottom[2] + 60, "원뿔 그라디언트: 아래쪽(180도)은 가운데 색(초록)이어야 한다: " + hex(conBottom));
        LayoutBox fx = box(ctx, "fx");
        int[] ring = px(img, sx, fx.x + 1, fx.y + fx.h / 2, s), inner = px(img, sx, fx.x + fx.w / 2, fx.y + fx.h / 2, s);
        int[] nearShadow = px(img, sx, fx.x - 3, fx.y + fx.h / 2, s), farBg = px(img, sx, fx.x - 15, fx.y + fx.h / 2, s);
        check(ring[0] > 200 && ring[1] > 200 && ring[2] > 200, "둥근 테두리 고리(흰색)가 가장자리에 보여야 한다: " + hex(ring));
        check(isNear(inner, 0x00, 0xDD, 0x00, 40), "테두리 안쪽은 배경(초록)이어야 한다: " + hex(inner));
        int lumNear = nearShadow[0] + nearShadow[1] + nearShadow[2], lumFar = farBg[0] + farBg[1] + farBg[2];
        check(lumNear < lumFar - 40, "그림자가 상자 바깥을 어둡게 해야 한다: " + hex(nearShadow) + " vs " + hex(farBg));
        LayoutBox clip = box(ctx, "clipbox");
        int[] cc = px(img, sx, clip.x + clip.w / 2, clip.y + clip.h / 2, s), ck = px(img, sx, clip.x, clip.y, s);
        check(cc[0] > cc[1] + 100, "클립 상자 가운데는 자식(빨강)이 보여야 한다: " + hex(cc));
        check(!(ck[0] > ck[1] + 100 && ck[0] > 200), "둥근 클립: 모서리 끝에는 자식(빨강)이 안 보여야 한다: " + hex(ck));
        List<DrawCommand> cmds = paint(ctx);
        check(hasFill(cmds, box(ctx, "w1"), 0xFF0000FF), ":has(> .flag) 인 상자는 파랑이어야 한다");
        check(!hasFill(cmds, box(ctx, "w2"), 0xFF0000FF), ":has 에 안 맞는 상자는 파랑이 아니어야 한다");
        LayoutBox ra = box(ctx, "ra"), rb = box(ctx, "rb");
        check(rb.x < ra.x && ra.x + ra.w == box(ctx, "rv").x + box(ctx, "rv").w, "row-reverse: 순서가 뒤집혀 오른쪽 끝에 붙어야 한다");
    }

    /** 화면 픽셀로: 단색 둥근 상자(모서리는 비고 가운데는 참)와 그라디언트(위는 빨강 쪽, 아래는 파랑 쪽). */
    private void pixels(ClientGameTestContext ctx, int scale) {
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(scale);
            mc.resizeGui();
        });
        ctx.waitTicks(3);
        open(ctx, "gt_vis", false);
        Path shot = ctx.takeScreenshot("vis-pixels-scale" + scale);
        BufferedImage img = read(shot);
        LayoutBox solid = box(ctx, "solid"), grad = box(ctx, "grad");
        int s = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        check(s == scale, "GUI 배율이 " + scale + " 이어야 한다: " + s);
        double sx = img.getWidth() / (double) ctx.computeOnClient(mc -> mc.getWindow().getWidth());    // 스크린샷 크기와 창 크기가 다를 수 있다
        int[] c = px(img, sx, solid.x + solid.w / 2, solid.y + solid.h / 2, s);
        check(isNear(c, 0x00, 0xDD, 0x00, 30), "scale " + scale + ": 단색 상자 가운데가 초록이어야 한다: " + hex(c));
        int[] corner = px(img, sx, solid.x, solid.y, s);                     // 맨 모서리 한 점: 반지름 10 이면 비어 있어야 한다
        check(!isNear(corner, 0x00, 0xDD, 0x00, 60), "scale " + scale + ": 둥근 모서리 끝 픽셀은 초록이 아니어야 한다: " + hex(corner));
        int[] edge = px(img, sx, solid.x + solid.w / 2, solid.y, s);        // 위쪽 변 가운데는 차 있다
        check(isNear(edge, 0x00, 0xDD, 0x00, 40), "scale " + scale + ": 위쪽 변은 채워져야 한다: " + hex(edge));

        int[] top = px(img, sx, grad.x + grad.w / 2, grad.y + 4, s), bottom = px(img, sx, grad.x + grad.w / 2, grad.y + grad.h - 5, s);
        check(top[0] > top[2] + 60, "scale " + scale + ": 그라디언트 위쪽은 빨강 쪽이어야 한다: " + hex(top));
        check(bottom[2] > bottom[0] + 60, "scale " + scale + ": 그라디언트 아래쪽은 파랑 쪽이어야 한다: " + hex(bottom));
        // 구조: 배율이 달라도 GUI 좌표의 배치는 같다(layout 이 배율에 무관)
        check(solid.w == 80 && solid.h == 30 && grad.h == 40, "scale " + scale + ": 크기가 GUI 좌표 그대로여야 한다: " + solid.w + "x" + solid.h);
    }

    /** View 메뉴 > 상태 미리보기: hover 를 고르면 선택한 요소가 :hover 규칙 색으로 보이고, 없음을 고르면 돌아온다. */
    private void statePreviewMenu(ClientGameTestContext ctx) {
        open(ctx, "gt_vis_editor", true);
        selectById(ctx, "card");
        ctx.waitTicks(2);
        LayoutBox card = box(ctx, "card");
        ctx.getInput().setCursorPos(2, 2);                              // 앞 시나리오에서 남은 마우스 위치가 카드 위면 :hover 가 켜진다
        ctx.waitTicks(3);
        check(hasFill(paint(ctx), card, 0xFF00AA00), "처음에는 기본(초록)이어야 한다");

        click(ctx, find(ctx, "View"));
        ctx.waitTicks(2);
        ctx.takeScreenshot("vis-view-menu");
        int[] hover = findContaining(ctx, "hover");
        check(hover != null, "View 메뉴에 hover 상태 미리보기가 있어야 한다: " + editorTexts(ctx));
        click(ctx, hover);
        ctx.waitTicks(3);
        ctx.takeScreenshot("vis-preview-hover");
        check(hasFill(paint(ctx), card, 0xFFFF0000), "hover 미리보기에서는 :hover 규칙(빨강)이 보여야 한다");

        click(ctx, find(ctx, "View"));
        ctx.waitTicks(2);
        int[] active = findContaining(ctx, "active");
        check(active != null, "메뉴에 active 가 있어야 한다");
        click(ctx, active);
        ctx.waitTicks(3);
        check(hasFill(paint(ctx), card, 0xFF0000FF), "active 미리보기에서는 :active 규칙(파랑)이 보여야 한다");

        click(ctx, find(ctx, "View"));
        ctx.waitTicks(2);
        int[] focus = findContaining(ctx, "focus");
        check(focus != null, "메뉴에 focus 가 있어야 한다");
        click(ctx, focus);
        ctx.waitTicks(3);
        check(hasFill(paint(ctx), card, 0xFFFFFF00), "focus 미리보기에서는 :focus 규칙(노랑)이 보여야 한다");

        click(ctx, find(ctx, "View"));
        ctx.waitTicks(2);
        int[] none = findContaining(ctx, "없음");
        check(none != null, "메뉴에 '없음' 이 있어야 한다");
        click(ctx, none);
        ctx.waitTicks(3);
        check(hasFill(paint(ctx), card, 0xFF00AA00), "미리보기를 끄면 기본(초록)으로 돌아와야 한다");
    }

    // ---- 준비/도우미 ----

    private void writeFixtures() {
        try {
            Files.createDirectories(base.resolve("ui"));
            Files.writeString(base.resolve("config.toml"), "[editor]\nenabled = true\n");
            Files.writeString(base.resolve("ui/gt_vis.uiml"), """
                    <screen>
                      <style>
                        #solid { width: 80; height: 30; background: #00DD00; border-radius: 10; }
                        #grad { width: 80; height: 40; background: linear-gradient(#FF0000, #0000FF); }
                      </style>
                      <column gap="8" anchor="top-left" x="20" y="20">
                        <panel id="solid"/>
                        <panel id="grad"/>
                      </column>
                    </screen>
                    """);
            Path images = base.resolve("images");
            Files.createDirectories(images);
            BufferedImage magenta = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) magenta.setRGB(x, y, 0xFFFF00FF);
            ImageIO.write(magenta, "png", images.resolve("gt_magenta.png").toFile());
            Files.writeString(base.resolve("ui/gt_vis_new.uiml"), """
                    <screen>
                      <style>
                        #pic { border-radius: 14; }
                        #inset { width: 60; height: 30; background: #00DD00; box-shadow: inset 0 0 0 4 #FF0000; }
                        .wrap { width: 30; height: 20; }
                        .wrap:has(> .flag) { background: #0000FF; }
                        .flag { width: 4; height: 4; background: #FFFFFF; }
                        #rv { width: 100; height: 10; flex-direction: row-reverse; }
                        #rv > panel { width: 10; height: 10; background: #888888; }
                      </style>
                      <column gap="6" anchor="top-left" x="20" y="20">
                        <image id="pic" src="file:gt_magenta.png" width="40" height="40"/>
                        <panel id="inset"/>
                        <row gap="4"><panel id="w1" class="wrap"><panel class="flag"/></panel><panel id="w2" class="wrap"><label text="x"/></panel></row>
                        <row id="rv"><panel id="ra"/><panel id="rb"/></row>
                        <panel id="rad" width="60" height="60" style="background: radial-gradient(#FF0000, #0000FF)"/>
                        <panel id="fx" width="60" height="30" style="background: #00DD00; border-radius: 10; border: 3 solid #FFFFFF; box-shadow: 0 0 8 #000000FF"/>
                        <panel id="clipbox" width="40" height="40" style="border-radius: 10; overflow: hidden; background: #202020"><panel width="40" height="40" style="background: #FF0000"/></panel>
                      </column>
                      <column gap="6" anchor="top-left" x="160" y="20">
                        <panel id="asym" width="40" height="40" style="background: #00DD00; border-radius: 14 0 0 0"/>
                        <panel id="rg" width="60" height="40" style="background: linear-gradient(#FF0000, #0000FF); border-radius: 12"/>
                        <panel id="hg" width="60" height="20" style="background: linear-gradient(to right, #FF0000, #0000FF)"/>
                        <panel id="ins2" width="60" height="30" style="background: #00DD00; border-radius: 8; box-shadow: inset 0 2 10 #000000FF"/>
                        <panel id="con" width="50" height="50" style="background: conic-gradient(#FF0000, #00FF00, #0000FF)"/>
                      </column>
                      <column gap="6" anchor="top-left" x="300" y="20">
                        <panel id="ang" width="60" height="60" style="background: linear-gradient(45deg, #FF0000, #0000FF)"/>
                        <panel id="rep" width="100" height="16" style="background: repeating-linear-gradient(to right, #FF0000 0%, #0000FF 25%)"/>
                        <panel id="rcs" width="80" height="40" style="background: radial-gradient(circle closest-side at 25% 50%, #FF0000, #0000FF)"/>
                        <panel id="cfr" width="50" height="50" style="background: conic-gradient(from 90deg, #FF0000, #00FF00, #0000FF)"/>
                      </column>
                    </screen>
                    """);
            BufferedImage frameImg = new BufferedImage(12, 12, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < 12; y++) {
                for (int x = 0; x < 12; x++) frameImg.setRGB(x, y, x < 4 || x >= 8 || y < 4 || y >= 8 ? 0xFF00FF00 : 0xFF0000FF);
            }
            ImageIO.write(frameImg, "png", images.resolve("gt_frame.png").toFile());
            Files.writeString(base.resolve("ui/gt_vis_p8.uiml"), """
                    <screen>
                      <style>
                        screen { background: #101010; }
                        image { width: 40; height: 40; }
                        #inv { filter: invert(1); }
                        #gray { filter: grayscale(1); }
                        #mv { width: 40; height: 20; background: #FF0000; transform: translate(60px, 0); }
                        #sk { width: 40; height: 40; background: #00FF00; transform: skewX(45deg); }
                        #tile { width: 60; height: 40; background: #000080 url(gt_magenta.png) right bottom / 16px 16px no-repeat; }
                        #frame { width: 60; height: 40; border: 4 solid #FF0000; border-image: url(gt_frame.png) 4 fill; }
                        #fit { width: 80; height: 30; object-fit: contain; }
                        #hid { width: 40; height: 10; background: #FFFF00; visibility: hidden; }
                        #areas { width: 100; grid-template-columns: 30px 1fr; grid-template-rows: 10px 20px; grid-template-areas: "head head" "side main"; }
                        #areas > panel { width: fill; height: fill; }
                        #ga { grid-area: head; background: #884400; } #gb { grid-area: side; background: #448800; } #gc { grid-area: main; background: #004488; }
                      </style>
                      <column gap="8" anchor="top-left" x="20" y="20">
                        <row gap="8"><image id="plain" src="file:gt_magenta.png"/><image id="inv" src="file:gt_magenta.png"/><image id="gray" src="file:gt_magenta.png"/></row>
                        <panel id="mv"/>
                        <panel id="sk"/>
                        <panel id="hid"/>
                      </column>
                      <column gap="8" anchor="top-left" x="220" y="20">
                        <panel id="tile"/>
                        <panel id="frame"/>
                        <image id="fit" src="file:gt_magenta.png"/>
                        <grid id="areas"><panel id="gc"/><panel id="ga"/><panel id="gb"/></grid>
                      </column>
                    </screen>
                    """);
            Files.writeString(base.resolve("ui/gt_vis_churn.uiml"), """
                    <screen>
                      <style>
                        screen { background: #101010; }
                        #anim { width: 80; height: 40; background: linear-gradient(0deg, #FF0000, #0000FF); border-radius: 1; box-shadow: 0 0 1 #000000; }
                      </style>
                      <panel id="anim" anchor="top-left" x="40" y="40"/>
                    </screen>
                    """);
            Files.writeString(base.resolve("ui/gt_vis_static.uiml"), """
                    <screen>
                      <style>
                        screen { background: #101010; }
                        #scon { width: 50; height: 50; border-radius: 13; background: conic-gradient(from 17deg, #FF0000, #00FF00, #0000FF); }
                        #ssolid { width: 60; height: 50; border-radius: 23; background: #00DD00; box-shadow: 0 0 7 #000000; }
                      </style>
                      <row gap="20" anchor="top-left" x="40" y="40"><panel id="scon"/><panel id="ssolid"/></row>
                    </screen>
                    """);
            StringBuilder bands = new StringBuilder("<screen><style>screen { background: #101010; } .b { width: 40; height: 20; border-radius: 4; }</style>"
                    + "<column gap=\"4\" anchor=\"top-left\" x=\"20\" y=\"20\">");
            for (int i = 0; i < 70; i++) {                          // 70개 모두 정지점 색이 달라 색 띠가 70개 필요하다
                if (i % 10 == 0) bands.append(i == 0 ? "" : "</row>").append("<row gap=\"4\">");
                bands.append(String.format(java.util.Locale.ROOT, "<panel id=\"b%d\" class=\"b\" style=\"background: linear-gradient(#%02X0000, #0000FF)\"/>", i, 255 - i));
            }
            Files.writeString(base.resolve("ui/gt_vis_bands.uiml"), bands.append("</row></column></screen>").toString());
            StringBuilder burst = new StringBuilder("<screen><style>screen { background: #101010; } .r { width: 42; height: 42; background: #00DD00; }"
                    + " image { width: 16; height: 16; }</style><column gap=\"4\" anchor=\"top-left\" x=\"20\" y=\"20\"><row gap=\"2\">");
            for (int i = 0; i < 20; i++) {                          // 처음 보는 반지름 조합 20개(한 프레임에 16개보다 많다). 상자가 42 라 줄어들지 않는다
                if (i == 10) burst.append("</row><row gap=\"2\">");
                burst.append(String.format(java.util.Locale.ROOT, "<panel id=\"r%d\" class=\"r\" style=\"border-radius: %d 1 %d 1\"/>", i, 20 + i, 20 + i));
            }
            burst.append("</row><row gap=\"2\">");
            for (int i = 0; i < 10; i++) {                          // 처음 보는 색 필터 10개(한 프레임에 8개보다 많다)
                burst.append(String.format(java.util.Locale.ROOT, "<image id=\"f%d\" src=\"file:gt_magenta.png\" style=\"filter: brightness(%.2f)\"/>", i, 0.30 + 0.02 * i));
            }
            Files.writeString(base.resolve("ui/gt_vis_burst.uiml"), burst.append("</row></column></screen>").toString());
            StringBuilder burst2 = new StringBuilder("<screen><style>screen { background: #101010; } .r { width: 42; height: 42; background: #00DD00; }</style>"
                    + "<column gap=\"4\" anchor=\"top-left\" x=\"20\" y=\"20\"><row gap=\"2\">");
            for (int i = 0; i < 20; i++) {                          // 앞에서 쓰지 않은 반지름 조합 20개(한 프레임 몫 16개보다 많다)
                if (i == 10) burst2.append("</row><row gap=\"2\">");
                burst2.append(String.format(java.util.Locale.ROOT, "<panel id=\"q%d\" class=\"r\" style=\"border-radius: 2 %d 2 %d\"/>", i, 1 + i, 1 + i));
            }
            Files.writeString(base.resolve("ui/gt_vis_burst2.uiml"), burst2.append("</row></column></screen>").toString());
            Files.writeString(base.resolve("ui/gt_vis_fchurn.uiml"), """
                    <screen>
                      <style>
                        screen { background: #101010; }
                        #fimg { width: 40; height: 40; }
                        #fgrad { width: 80; height: 40; background: linear-gradient(#FF0000, #0000FF); }
                      </style>
                      <row gap="20" anchor="top-left" x="40" y="40"><image id="fimg" src="file:gt_magenta.png"/><panel id="fgrad"/></row>
                    </screen>
                    """);
            Files.writeString(base.resolve("ui/gt_vis_fstatic.uiml"), """
                    <screen>
                      <style>
                        screen { background: #101010; }
                        #fs { width: 40; height: 40; filter: brightness(0.5); }
                        #fsg { width: 80; height: 40; background: linear-gradient(#FF0000, #0000FF); filter: invert(1); }
                      </style>
                      <row gap="20" anchor="top-left" x="40" y="40"><image id="fs" src="file:gt_magenta.png"/><panel id="fsg"/></row>
                    </screen>
                    """);
            StringBuilder fbands = new StringBuilder("<screen><style>screen { background: #101010; } .b { width: 40; height: 20; border-radius: 4;"
                    + " background: linear-gradient(#FF0000, #0000FF); }</style><column gap=\"4\" anchor=\"top-left\" x=\"20\" y=\"20\">");
            for (int i = 0; i < 70; i++) {                          // 정지점은 같고 필터만 달라 색 행렬을 구운 색 띠가 70개 필요하다
                if (i % 10 == 0) fbands.append(i == 0 ? "" : "</row>").append("<row gap=\"4\">");
                fbands.append(String.format(java.util.Locale.ROOT, "<panel id=\"fb%d\" class=\"b\" style=\"filter: brightness(%.3f)\"/>", i, 1 - 0.005 * i));
            }
            Files.writeString(base.resolve("ui/gt_vis_fbands.uiml"), fbands.append("</row></column></screen>").toString());
            Files.writeString(base.resolve("ui/gt_vis_items.uiml"), """
                    <screen use="none">
                      <style>screen { background: #FFFFFF; } item { width: 48; height: 48; }</style>
                      <row gap="10" anchor="center">
                        <item id="i100" item="minecraft:obsidian"/>
                        <item id="i50" item="minecraft:obsidian" style="opacity: 0.5"/>
                        <item id="i25" item="minecraft:obsidian" style="opacity: 0.25"/>
                      </row>
                    </screen>
                    """);
            Files.writeString(base.resolve("ui/gt_vis_editor.uiml"), """
                    <screen>
                      <style>
                        #card { width: 80; height: 30; background: #00AA00; }
                        #card:hover { background: #FF0000; }
                        #card:active { background: #0000FF; }
                        #card:focus { background: #FFFF00; }
                      </style>
                      <panel id="card" anchor="center"/>
                    </screen>
                    """);
        } catch (IOException e) {
            throw new AssertionError("테스트 파일을 만들지 못했다: " + e, e);
        }
    }

    private static BufferedImage read(Path p) {
        try {
            return ImageIO.read(p.toFile());
        } catch (IOException e) {
            throw new AssertionError("스크린샷을 읽지 못했다: " + p + " " + e, e);
        }
    }

    /** GUI 좌표 → 스크린샷 픽셀(배율 s, 스크린샷/창 비율 sx)의 [r,g,b]. 상자 안쪽으로 반 칸 들여서 읽는다. */
    private static int[] px(BufferedImage img, double sx, int gx, int gy, int s) {
        int x = (int) Math.min(img.getWidth() - 1, Math.round((gx * s + s / 2.0) * sx)), y = (int) Math.min(img.getHeight() - 1, Math.round((gy * s + s / 2.0) * sx));
        int p = img.getRGB(x, y);
        return new int[] {p >> 16 & 0xFF, p >> 8 & 0xFF, p & 0xFF};
    }

    private static boolean isNear(int[] c, int r, int g, int b, int tol) {
        return Math.abs(c[0] - r) <= tol && Math.abs(c[1] - g) <= tol && Math.abs(c[2] - b) <= tol;
    }

    private static String hex(int[] c) {
        return String.format("#%02X%02X%02X", c[0], c[1], c[2]);
    }

    private void open(ClientGameTestContext ctx, String id, boolean editor) {
        ctx.runOnClient(mc -> UiOpener.open(id, base, editor));
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.uiId().equals(id) && (!editor || s.editor() != null));
        ctx.waitTicks(5);
    }

    private void selectById(ClientGameTestContext ctx, String elementId) {
        ctx.runOnClient(mc -> {
            EditorController ed = ((UiScreen) mc.gui.screen()).editor();
            int idx = ed.document().layout().children.stream().filter(b -> elementId.equals(b.id())).findFirst()
                    .orElseThrow(() -> new AssertionError("요소 #" + elementId + " 없음")).node.sourceIndex();
            ed.select(idx);
        });
    }

    private LayoutBox box(ClientGameTestContext ctx, String id) {
        LayoutBox b = ctx.computeOnClient(mc -> findBox(((UiScreen) mc.gui.screen()).document().layout(), id));
        check(b != null, "요소 #" + id + " 없음");
        return b;
    }

    private static LayoutBox findBox(LayoutBox root, String id) {
        if (id.equals(root.id())) return root;
        for (LayoutBox c : root.children) {
            LayoutBox f = findBox(c, id);
            if (f != null) return f;
        }
        return null;
    }

    private List<DrawCommand> paint(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> {
            DrawList l = new DrawList();
            double s = mc.getWindow().getGuiScale();
            ((UiScreen) mc.gui.screen()).document().paint(l, (int) (mc.mouseHandler.xpos() / s), (int) (mc.mouseHandler.ypos() / s));
            return l.commands();
        });
    }

    private List<String> editorTexts(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> {
            DrawList l = new DrawList();
            ((UiScreen) mc.gui.screen()).editor().paint(l);
            return l.commands().stream().filter(c -> c instanceof DrawCommand.DrawText).map(c -> ((DrawCommand.DrawText) c).text()).toList();
        });
    }

    private int[] find(ClientGameTestContext ctx, String text) {
        return ctx.computeOnClient(mc -> {
            DrawList l = new DrawList();
            ((UiScreen) mc.gui.screen()).editor().paint(l);
            return l.commands().stream().filter(c -> c instanceof DrawCommand.DrawText d && d.text().equals(text))
                    .map(c -> (DrawCommand.DrawText) c).reduce((a, b) -> b).map(d -> new int[] {d.x(), d.y()}).orElse(null);
        });
    }

    private int[] findContaining(ClientGameTestContext ctx, String text) {
        return ctx.computeOnClient(mc -> {
            DrawList l = new DrawList();
            ((UiScreen) mc.gui.screen()).editor().paint(l);
            return l.commands().stream().filter(c -> c instanceof DrawCommand.DrawText d && d.text().contains(text))
                    .map(c -> (DrawCommand.DrawText) c).reduce((a, b) -> b).map(d -> new int[] {d.x(), d.y()}).orElse(null);
        });
    }

    private void click(ClientGameTestContext ctx, int[] at) {
        check(at != null, "누를 대상을 찾지 못했다");
        double scale = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
        var in = ctx.getInput();
        in.setCursorPos((at[0] + 2) * scale, (at[1] + 2) * scale);
        ctx.waitTick();
        in.pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTick();
    }

    private static boolean hasFill(List<DrawCommand> cmds, LayoutBox b, int argb) {
        return cmds.stream().anyMatch(c -> c instanceof DrawCommand.FillRect r && r.argb() == argb
                && r.x() >= b.x && r.x() < b.x + b.w && r.y() >= b.y && r.y() < b.y + b.h);
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
