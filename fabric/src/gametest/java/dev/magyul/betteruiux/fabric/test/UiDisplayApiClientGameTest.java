package dev.magyul.betteruiux.fabric.test;

import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.display.DisplayManager;
import dev.magyul.betteruiux.mc26.display.UiDisplay;
import dev.magyul.betteruiux.mc26.display.UiDisplaySpec;
import dev.magyul.betteruiux.mc26.render.MediaPlayers;
import dev.magyul.betteruiux.mc26.render.ShaderDraws;
import dev.magyul.betteruiux.mc26.render.SurfaceRenderer;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * UI Display 의 관리자와 Java API(F13b, docs/ui-display-plan.md): 문서 나눠 쓰기, 바인딩과 핫리로드, 오류 판, 엔티티 따라가기, 빌보드, 안 보이는 것 빼기,
 * 한도(보이는 수·텍스처·스크립트), 소리 끄기, 팩 셰이더, 설정, 차원 이동, 월드를 나가면 문서·텍스처·스레드가 남지 않는 것.
 */
@SuppressWarnings("UnstableApiUsage")
public class UiDisplayApiClientGameTest implements FabricClientGameTest {
    private static final double X = 0.5, Y = 200, Z = 0.5, DISTANCE = 4, EYE = 1.62;
    private static final int RED = 0xFF0000;
    /** 열리고 아직 닫히지 않은 gt_disp 문서(모드의 훅으로 센다). */
    private static final Set<UiDocument> OPEN = Collections.newSetFromMap(new IdentityHashMap<>());
    private static boolean listening;
    private Path base, packs, shots;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        base = FabricLoader.getInstance().getConfigDir().resolve("better-uiux");
        packs = FabricLoader.getInstance().getGameDir().resolve("uiuxpacks");
        shots = FabricLoader.getInstance().getGameDir().resolve("ui-display");
        writeFixtures();
        System.setProperty("betteruiux.scripting.enabled", "true");
        ctx.runOnClient(mc -> {
            if (!listening) {
                UiApi.onDocumentOpened((id, doc) -> { if (id.contains("gt_disp")) OPEN.add(doc); });
                UiApi.onDocumentClosed((id, doc) -> OPEN.remove(doc));
                UiApi.registerWidget("gt-disp-boom", el -> (gfx, x, y, w, h, frame) -> { throw new IllegalStateException("boom"); });
                listening = true;
            }
            UiApi.reloadPacks();
        });
        try {
            try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
                world.getConnection().waitForChunksRender();
                var server = world.getServer();
                server.runCommand("gamerule advance_time false");
                server.runCommand("time set noon");
                server.runCommand("gamemode spectator @a");
                server.runCommand("tp @a " + X + " " + (Y - EYE) + " " + (Z + DISTANCE) + " 180 0");
                ctx.runOnClient(mc -> {
                    mc.options.fov().set(70);
                    mc.options.fovEffectScale().set(0.0);
                    mc.options.vignette().set(false);
                });
                ctx.waitTicks(40);
                sharing(ctx);
                bindingsSurviveReload(ctx);
                errors(ctx);
                paintFailure(ctx);
                followsAnEntity(ctx, world);
                billboard(ctx);
                culling(ctx, world);
                limits(ctx);
                scripts(ctx);
                silent(ctx);
                shaders(ctx);
                config(ctx);
                otherDimension(ctx, world);
                show(ctx, spec("gt_disp_script").params(Map.of("n", 1)), 0);          // 켜 둔 채로 월드를 나간다
                show(ctx, spec("gt_disp_red"), 0.5);
                waitFor(ctx, mc -> DisplayManager.stats().scripts() == 1, "스크립트가 붙는다");
            }
            ctx.waitTicks(20);
            check(ctx.computeOnClient(mc -> DisplayManager.stats()).equals(new DisplayManager.Stats(0, 0, 0, 0)), "월드를 나가면 남는 것이 없어야 한다: " + stats(ctx));
            check(ctx.computeOnClient(mc -> OPEN.isEmpty()), "모든 문서에 닫힘 훅이 왔어야 한다: " + ctx.computeOnClient(mc -> OPEN.size()));
            waitFor(ctx, mc -> scriptThreads() == 0, "스크립트 스레드가 남지 않아야 한다");
            check(ctx.computeOnClient(mc -> refuses(() -> UiApi.displays().show(UiDisplaySpec.of("gt_disp_red").at(net.minecraft.world.level.Level.OVERWORLD, Vec3.ZERO, 0, 0)))),
                    "월드 밖에서는 놓을 수 없다");
        } finally {
            for (String k : new String[] {"scripting.enabled", "displays.enabled", "displays.maxVisible", "displays.maxTextureMB"}) System.clearProperty("betteruiux." + k);
            ctx.runOnClient(mc -> {
                DisplayManager.clear();
                DisplayManager.reset();
                mc.options.vignette().set(true);
            });
        }
    }

    /** 화면·크기·여는 값이 같으면 문서와 텍스처 하나를 나눠 쓴다. 마지막 표시물이 닫힐 때 문서가 닫힌다. */
    private void sharing(ClientGameTestContext ctx) {
        UiDisplay a = show(ctx, spec("gt_disp_red"), 0), b = show(ctx, spec("gt_disp_red"), 0.2), c = show(ctx, spec("gt_disp_red").params(Map.of("n", 1)), 0.4);
        UiDisplay d = show(ctx, spec("gt_disp_red").bind("x", () -> 1), 0.6), e = show(ctx, spec("gt_disp_red").size(80, 41), 0.8);
        check(ctx.computeOnClient(mc -> a.document() == b.document()), "같은 화면은 문서를 나눠 쓴다");
        check(ctx.computeOnClient(mc -> DisplayManager.stats().surfaces()) == 4, "여는 값, 바인딩, 크기가 다르면 따로: " + stats(ctx));
        check(ctx.computeOnClient(mc -> OPEN.size()) == 4 && ctx.computeOnClient(mc -> UiApi.displays().all().size()) == 5, "문서 4, 표시물 5");
        ctx.runOnClient(mc -> {
            a.close();
            a.close();                                                     // 두 번 닫아도 된다
            check(!a.isOpen() && b.document() != null && OPEN.size() == 4, "하나를 닫아도 나머지가 쓴다");
            b.close();
            check(OPEN.size() == 3, "마지막이 닫히면 문서도 닫힌다");
            c.close();
            d.close();
            e.close();
        });
        empty(ctx, "모두 닫은 뒤");
        check(ctx.computeOnClient(mc -> refuses(() -> UiApi.displays().show(spec("gt_disp_red")))), "자리가 없으면 거절한다");
        check(refuses(() -> UiDisplaySpec.of("x").size(0, 10)) && refuses(() -> UiDisplaySpec.of("x").size(10, 5000)), "크기 범위");
        check(refuses(() -> UiApi.displays().show(spec("gt_disp_red").at(net.minecraft.world.level.Level.OVERWORLD, Vec3.ZERO, 0, 0))), "렌더 스레드 밖에서는 놓을 수 없다");
    }

    /** 표시물만의 값이 보이고, 파일을 고치면 새 문서에도 이어진다. 고치다 틀리면 이전 문서가 남는다. */
    private void bindingsSurviveReload(ClientGameTestContext ctx) {
        int[] price = {5};
        write("gt_disp_live", "<screen use=\"none\"><label id=\"t\" text=\"old {price}\"/></screen>");
        UiDisplay d = show(ctx, spec("gt_disp_live").bind("price", () -> price[0]), 0);
        waitFor(ctx, mc -> shown(d, "t").equals("old 5"), "값이 보인다");
        price[0] = 6;
        waitFor(ctx, mc -> shown(d, "t").equals("old 6"), "값이 바뀌면 따라간다");
        write("gt_disp_live", "<screen use=\"none\"><label id=\"t\" text=\"new {price}\"/></screen>");
        waitFor(ctx, mc -> shown(d, "t").equals("new 6"), "고친 파일이 보이고 값이 이어진다");
        check(ctx.computeOnClient(mc -> OPEN.size()) == 1, "옛 문서는 닫힌다");
        write("gt_disp_live", "<screen use=\"none\"><label></screen>");
        waitFor(ctx, mc -> !dev.magyul.betteruiux.core.diag.DiagnosticsHub.items("Display 'gt_disp_live'").isEmpty(), "틀린 파일은 오류로 남는다");
        check(ctx.computeOnClient(mc -> shown(d, "t").equals("new 6") && DisplayManager.error(d) == null), "이전 문서가 그대로 보인다");
        ctx.runOnClient(mc -> d.close());
        empty(ctx, "핫리로드 뒤");
    }

    /** 없는 화면은 예외 대신 같은 크기의 오류 판이고, 파일이 생기면 바뀐다. */
    private void errors(ClientGameTestContext ctx) {
        UiDisplay d = show(ctx, spec("gt_disp_missing"), 0);
        check(ctx.computeOnClient(mc -> d.document() == null && DisplayManager.error(d) != null), "읽지 못한 까닭이 있다");
        ctx.waitTicks(5);
        int got = center(ctx.takeScreenshot("disp-api-error"), 0, 0.35);
        check((got >> 16 & 0xFF) > 40 && (got & 0xFF) < 60 && (got >> 8 & 0xFF) < 60, "오류 판은 어두운 빨강: " + Integer.toHexString(got));
        write("gt_disp_missing", "<screen use=\"none\"><style>screen { background: #00FF00; }</style></screen>");
        waitFor(ctx, mc -> d.document() != null, "파일이 생기면 읽는다");
        ctx.waitTicks(10);
        near(ctx.takeScreenshot("disp-api-error-fixed"), 0x00FF00, "고친 화면이 보인다");
        ctx.runOnClient(mc -> d.close());
        delete("gt_disp_missing");
        empty(ctx, "오류 뒤");
    }

    /** 그리다가 예외를 내는 문서는 자기 오류로 남고(/uiux errors), 다른 표시물과 표면 렌더러에는 번지지 않는다. */
    private void paintFailure(ClientGameTestContext ctx) {
        int before = ctx.computeOnClient(mc -> SurfaceRenderer.failures());
        write("gt_disp_boom", "<screen use=\"none\"><gt-disp-boom/></screen>");
        UiDisplay ok = show(ctx, spec("gt_disp_red"), 0.5);
        UiDisplay bad = ctx.computeOnClient(mc -> UiApi.displays().show(spec("gt_disp_boom").at(mc.level.dimension(), new Vec3(X, Y - 0.5, Z), 0, 0)));
        waitFor(ctx, mc -> DisplayManager.diagnosticItems().stream().anyMatch(i -> i.source().equals("Display 'gt_disp_boom'") && i.diagnostic().message().contains("boom")), "문서의 오류로 남는다");
        long drawn = ctx.computeOnClient(mc -> SurfaceRenderer.drawn());
        ctx.waitTicks(10);
        check(ctx.computeOnClient(mc -> SurfaceRenderer.drawn()) > drawn && ctx.computeOnClient(mc -> SurfaceRenderer.failures()) == before && ok.isOpen(), "다른 표면은 계속 그린다");
        write("gt_disp_boom", "<screen use=\"none\"/>");
        waitFor(ctx, mc -> bad.document() != null && DisplayManager.diagnosticItems().isEmpty(), "고치면 오류가 사라진다");
        ctx.runOnClient(mc -> UiApi.displays().closeAll());
        empty(ctx, "그리기 실패 뒤");
    }

    /** 엔티티를 따라 움직이고, 엔티티가 없어지면 닫힌다. */
    private void followsAnEntity(ClientGameTestContext ctx, TestSingleplayerContext world) {
        world.getServer().runCommand("summon minecraft:armor_stand " + (X + 10) + " " + (Y - 3) + " " + Z + " {NoGravity:1b,Marker:1b,Tags:[\"gt\"]}");
        AtomicReference<Entity> found = new AtomicReference<>();
        waitFor(ctx, mc -> {
            for (Entity e : mc.level.entitiesForRendering()) if (e instanceof net.minecraft.world.entity.decoration.ArmorStand) found.set(e);
            return found.get() != null;
        }, "갑옷 거치대가 보인다");
        UiDisplay d = ctx.computeOnClient(mc -> UiApi.displays().show(spec("gt_disp_red").follow(found.get(), new Vec3(0, 2.5, 0))));
        check(ctx.computeOnClient(mc -> d.position().distanceTo(new Vec3(X + 10, Y - 0.5, Z))) < 0.05, "엔티티 위에 있다");
        world.getServer().runCommand("tp @e[type=armor_stand,tag=gt] " + X + " " + (Y - 3) + " " + Z);
        waitFor(ctx, mc -> d.position().distanceTo(new Vec3(X, Y - 0.5, Z)) < 0.05 && DisplayManager.texture(d).target() != null, "엔티티를 따라간다");
        ctx.waitTicks(5);
        near(ctx.takeScreenshot("disp-api-follow"), RED, "따라간 자리에 보인다");
        world.getServer().runCommand("kill @e[type=armor_stand,tag=gt]");
        waitFor(ctx, mc -> !d.isOpen(), "엔티티가 없어지면 닫힌다");
        empty(ctx, "따라간 뒤");
    }

    /** 뒤를 보고 있어도 세로축 빌보드는 카메라 쪽으로 돈다. */
    private void billboard(ClientGameTestContext ctx) {
        UiDisplay d = ctx.computeOnClient(mc -> UiApi.displays().show(spec("gt_disp_red").at(mc.level.dimension(), new Vec3(X, Y - 0.5, Z), 180, 0)));
        ctx.waitTicks(10);
        check(ctx.computeOnClient(mc -> DisplayManager.texture(d).target()) == null, "뒷면만 보이면 그리지도 않는다");
        ctx.runOnClient(mc -> d.close());
        for (var b : new Display.BillboardConstraints[] {Display.BillboardConstraints.VERTICAL, Display.BillboardConstraints.CENTER}) {
            UiDisplay t = ctx.computeOnClient(mc -> UiApi.displays().show(spec("gt_disp_red").billboard(b).at(mc.level.dimension(), new Vec3(X, Y - 0.5, Z), 180, 0)));
            waitFor(ctx, mc -> DisplayManager.texture(t).target() != null, "빌보드가 그려진다: " + b);
            ctx.waitTicks(5);
            near(ctx.takeScreenshot("disp-api-billboard-" + b.getSerializedName()), RED, "카메라 쪽으로 돈다: " + b);
            ctx.runOnClient(mc -> t.close());
        }
    }

    /** 카메라 뒤, 보이는 거리 밖은 그리지 않는다. 10초 넘게 안 보이면 텍스처를 놓고, 다시 보이면 다시 그린다. */
    private void culling(ClientGameTestContext ctx, TestSingleplayerContext world) {
        UiDisplay behind = ctx.computeOnClient(mc -> UiApi.displays().show(spec("gt_disp_red").at(mc.level.dimension(), new Vec3(X, Y - 1, Z + DISTANCE + 5), 180, 0)));
        UiDisplay far = ctx.computeOnClient(mc -> UiApi.displays().show(spec("gt_disp_red").params(Map.of("n", 2)).viewRange(10).at(mc.level.dimension(), new Vec3(X, Y - 1, Z - 20), 0, 0)));
        UiDisplay front = show(ctx, spec("gt_disp_red").params(Map.of("n", 3)), 0);
        ctx.waitTicks(10);
        check(ctx.computeOnClient(mc -> DisplayManager.texture(behind).target() == null && DisplayManager.texture(far).target() == null), "안 보이는 것은 그리지 않는다");
        ctx.runOnClient(mc -> far.move(new Vec3(X, Y - 1, Z - 4), 0, 0));
        waitFor(ctx, mc -> DisplayManager.texture(far).target() != null, "가까이 옮기면 보인다");
        world.getServer().runCommand("tp @a " + X + " " + (Y - EYE) + " " + (Z + DISTANCE) + " 0 0");
        waitFor(ctx, mc -> DisplayManager.texture(behind).target() != null, "뒤로 돌면 뒤에 있던 것이 보인다");
        check(ctx.computeOnClient(mc -> DisplayManager.texture(front).target()) != null, "막 안 보이게 된 것의 텍스처는 잠깐 둔다");
        long limit = System.currentTimeMillis() + 20_000;
        while (ctx.computeOnClient(mc -> DisplayManager.texture(front).target()) != null) {
            check(System.currentTimeMillis() < limit, "오래 안 보인 텍스처는 놓는다");
            ctx.waitTicks(10);
        }
        check(ctx.computeOnClient(mc -> front.document()) != null, "문서는 닫지 않는다");
        world.getServer().runCommand("tp @a " + X + " " + (Y - EYE) + " " + (Z + DISTANCE) + " 180 0");
        waitFor(ctx, mc -> DisplayManager.texture(front).target() != null, "다시 보이면 다시 그린다");
        ctx.runOnClient(mc -> UiApi.displays().closeAll());
        empty(ctx, "가리기 뒤");
    }

    /** 가까운 것부터 maxVisible 개, maxTextureMB 까지. */
    private void limits(ClientGameTestContext ctx) {
        List<UiDisplay> all = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            int n = i;
            all.add(ctx.computeOnClient(mc -> UiApi.displays().show(spec("gt_disp_red").params(Map.of("n", n)).at(mc.level.dimension(), new Vec3(X, Y - 1, Z - n * 0.5), 0, 0))));
        }
        waitFor(ctx, mc -> DisplayManager.stats().textures() == 32, "32개까지 그린다");
        ctx.waitTicks(20);
        check(ctx.computeOnClient(mc -> DisplayManager.stats().textures() == 32 && drawn(all.get(0)) && drawn(all.get(31)) && !drawn(all.get(32))), "가까운 32개: " + stats(ctx));
        // 80x40 표면 하나 = 160x80 점 x 8바이트 = 100KB → 1MB 에는 10개
        System.setProperty("betteruiux.displays.maxTextureMB", "1");
        System.setProperty("betteruiux.displays.maxVisible", "20");
        ctx.runOnClient(mc -> DisplayManager.reset());
        waitFor(ctx, mc -> DisplayManager.stats().textures() == 10, "1MB 에 맞게 놓는다");
        waitFor(ctx, mc -> all.get(0).document() != null, "설정을 다시 읽으면 문서도 다시 읽는다");
        check(ctx.computeOnClient(mc -> drawn(all.get(0)) && drawn(all.get(9)) && !drawn(all.get(10))), "가까운 10개");
        System.clearProperty("betteruiux.displays.maxTextureMB");
        System.clearProperty("betteruiux.displays.maxVisible");
        ctx.runOnClient(mc -> {
            UiApi.displays().closeAll();
            DisplayManager.reset();
        });
        empty(ctx, "한도 뒤");
    }

    /** 스크립트 문서는 8개까지 돌고, 자리가 나면 나머지가 붙는다. 여는 값이 전해진다. */
    private void scripts(ClientGameTestContext ctx) {
        List<UiDisplay> all = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            int n = i;
            all.add(ctx.computeOnClient(mc -> UiApi.displays().show(spec("gt_disp_script").params(Map.of("n", n)).at(mc.level.dimension(), new Vec3(X, Y - 1, Z - n * 0.5), 0, 0))));
        }
        check(ctx.computeOnClient(mc -> DisplayManager.stats().scripts()) == 8, "스크립트는 8개까지: " + stats(ctx));
        waitFor(ctx, mc -> shown(all.get(0), "t").equals("n=0") && shown(all.get(7), "t").equals("n=7"), "스크립트가 여는 값을 읽는다");
        ctx.waitTicks(20);
        check(ctx.computeOnClient(mc -> shown(all.get(8), "t").equals("wait 8") && DisplayManager.texture(all.get(8)).target() != null), "아홉째는 스크립트 없이 보인다");
        ctx.runOnClient(mc -> all.get(0).close());
        waitFor(ctx, mc -> shown(all.get(8), "t").equals("n=8"), "자리가 나면 붙는다");

        // 자리를 쥔 여덟이 모두 멀어지면 10초 뒤 하나가 자리를 내주고, 다시 다가오면 처음부터 읽는다
        ctx.runOnClient(mc -> { for (UiDisplay d : UiApi.displays().all()) d.move(d.position().add(0, 0, -500), 0, 0); });
        UiDisplay late = ctx.computeOnClient(mc -> UiApi.displays().show(spec("gt_disp_script").params(Map.of("n", 9)).at(mc.level.dimension(), new Vec3(X, Y - 1, Z), 0, 0)));
        ctx.waitTicks(20);
        check(ctx.computeOnClient(mc -> shown(late, "t")).equals("wait 9"), "막 안 보이게 된 것의 자리는 빼앗지 않는다");
        waitFor(ctx, mc -> shown(late, "t").equals("n=9"), "오래 안 보인 것의 자리를 받는다");
        check(ctx.computeOnClient(mc -> DisplayManager.stats().scripts() == 8 && UiApi.displays().all().stream().filter(d -> d.document() == null).count() == 1), "하나만 닫는다: " + stats(ctx));
        UiDisplay gaveUp = ctx.computeOnClient(mc -> UiApi.displays().all().stream().filter(d -> d.document() == null).findFirst().orElseThrow());
        ctx.runOnClient(mc -> gaveUp.move(new Vec3(X, Y - 1, Z - 1), 0, 0));
        waitFor(ctx, mc -> shown(gaveUp, "t").startsWith("n="), "다시 보이면 다시 읽고 스크립트도 붙는다");
        ctx.runOnClient(mc -> UiApi.displays().closeAll());
        empty(ctx, "스크립트 뒤");
        waitFor(ctx, mc -> scriptThreads() == 0, "닫으면 스크립트 스레드도 끝난다");
    }

    /** 소리는 언제나 꺼져 있다(D54): muted="false" 여도. */
    private void silent(ClientGameTestContext ctx) {
        UiDisplay d = show(ctx, spec("gt_disp_sound"), 0);
        waitFor(ctx, mc -> MediaPlayers.debug(d.document()).stream().anyMatch(p -> p.state().equals("READY") && p.playing() && p.positionMs() > 0), "재생은 된다");
        for (int i = 0; i < 20; i++) {
            check(ctx.computeOnClient(mc -> MediaPlayers.soundCount()) == 0, "소리는 나지 않는다");
            ctx.waitTicks(1);
        }
        ctx.runOnClient(mc -> d.close());
        check(ctx.computeOnClient(mc -> MediaPlayers.activeCount()) == 0, "닫으면 재생기도 없다");
    }

    /** 팩 셰이더가 표면에서도 그려지고, 한 프레임에 그린 표면들의 값이 섞이지 않는다. 표면 위에서는 마우스가 없다. */
    private void shaders(ClientGameTestContext ctx) {
        check(ctx.computeOnClient(mc -> ShaderDraws.addonPresent()), "개발 실행에는 shader-glsl 애드온이 있어야 한다");
        int[] want = {0xFF0000, 0x00FF00, 0x0000FF, 0xFFFF00};
        List<UiDisplay> all = new ArrayList<>();
        for (int i = 0; i < want.length; i++) all.add(show(ctx, UiDisplaySpec.of("packs:gt_disp/c" + i).size(80, 40).fullBright(true), i * 0.1));
        ctx.waitTicks(20);
        for (int i = 0; i < want.length; i++) {
            BufferedImage img = texture(ctx, all.get(i), "shader-" + i);
            int left = img.getRGB(20, 40) & 0xFFFFFF, right = img.getRGB(120, 40) & 0xFFFFFF;
            check(diff(left, want[i]) <= 2, "셰이더 " + i + " 의 색: " + Integer.toHexString(left));
            check(diff(right, want[(i + 1) % want.length]) <= 2, "한 문서의 두 번째 셰이더 " + i + ": " + Integer.toHexString(right));
        }
        check(ctx.computeOnClient(mc -> all.get(0).document().warnings()).isEmpty(), "경고 없음: " + ctx.computeOnClient(mc -> all.get(0).document().warnings()));
        ctx.runOnClient(mc -> UiApi.displays().closeAll());
        empty(ctx, "셰이더 뒤");
        check(ctx.computeOnClient(mc -> SurfaceRenderer.failures()) == 0, "표면 그리기가 실패하지 않아야 한다");
    }

    /** [displays] enabled = false 면 문서를 닫고 보이지 않는다. 다시 켜면 같은 표시물이 돌아온다. */
    private void config(ClientGameTestContext ctx) {
        UiDisplay d = show(ctx, spec("gt_disp_red"), 0);
        System.setProperty("betteruiux.displays.enabled", "false");
        ctx.runOnClient(mc -> DisplayManager.reset());
        waitFor(ctx, mc -> d.document() == null && DisplayManager.stats().textures() == 0, "끄면 문서와 텍스처를 놓는다");
        check(ctx.computeOnClient(mc -> d.isOpen() && OPEN.isEmpty()), "표시물은 남는다");
        System.clearProperty("betteruiux.displays.enabled");
        ctx.runOnClient(mc -> DisplayManager.reset());
        waitFor(ctx, mc -> d.document() != null && drawn(d), "켜면 돌아온다");
        ctx.runOnClient(mc -> d.close());
        empty(ctx, "설정 뒤");
    }

    /** 다른 차원에서는 보이지 않고, 돌아오면 다시 보인다. */
    private void otherDimension(ClientGameTestContext ctx, TestSingleplayerContext world) {
        UiDisplay d = show(ctx, spec("gt_disp_red"), 0);
        world.getServer().runCommand("execute in minecraft:the_end run tp @a " + X + " " + (Y - EYE) + " " + (Z + DISTANCE) + " 180 0");
        waitFor(ctx, mc -> mc.level != null && mc.level.dimension() == net.minecraft.world.level.Level.END && mc.gui.screen() == null, "엔드로 간다");
        ctx.waitTicks(20);
        int c = center(ctx.takeScreenshot("disp-api-end"), 0, 0);
        check(d.isOpen() && diff(c, RED) > 100, "다른 차원에서는 보이지 않는다: " + Integer.toHexString(c));
        world.getServer().runCommand("execute in minecraft:overworld run tp @a " + X + " " + (Y - EYE) + " " + (Z + DISTANCE) + " 180 0");
        waitFor(ctx, mc -> mc.level != null && mc.level.dimension() == net.minecraft.world.level.Level.OVERWORLD && mc.gui.screen() == null, "돌아온다");
        waitFor(ctx, mc -> drawn(d), "다시 그린다");
        ctx.waitTicks(40);
        near(ctx.takeScreenshot("disp-api-back"), RED, "돌아오면 보인다");
        ctx.runOnClient(mc -> d.close());
        empty(ctx, "차원 뒤");
    }

    // ---- 도우미 ----

    /** 80x40px = 2x1 블록. */
    private static UiDisplaySpec spec(String id) { return UiDisplaySpec.of(id).size(80, 40).fullBright(true); }

    private static UiDisplay show(ClientGameTestContext ctx, UiDisplaySpec s, double closer) {
        UiDisplay d = ctx.computeOnClient(mc -> UiApi.displays().show(s.at(mc.level.dimension(), new Vec3(X, Y - 0.5, Z + closer), 0, 0)));
        waitFor(ctx, mc -> drawn(d), d.screen() + " 이 그려진다");
        return d;
    }

    private static boolean drawn(UiDisplay d) { return DisplayManager.texture(d).target() != null; }

    private static String shown(UiDisplay d, String id) {
        UiDocument doc = d.document();
        if (doc == null || doc.query("#" + id) == null) return "";
        String text = doc.query("#" + id).text();
        return text == null ? "" : doc.resolveText(text);
    }

    private static void empty(ClientGameTestContext ctx, String when) {
        check(ctx.computeOnClient(mc -> DisplayManager.stats()).equals(new DisplayManager.Stats(0, 0, 0, 0)) && ctx.computeOnClient(mc -> OPEN.isEmpty()),
                when + " 남는 것이 없어야 한다: " + stats(ctx) + ", 열린 문서 " + ctx.computeOnClient(mc -> OPEN.size()));
    }

    private static String stats(ClientGameTestContext ctx) { return ctx.computeOnClient(mc -> DisplayManager.stats()).toString(); }

    /** 문서의 스크립트 스레드 수(공용 감시·닫기 스레드는 세지 않는다). */
    private static long scriptThreads() { return Thread.getAllStackTraces().keySet().stream().filter(t -> t.getName().equals("better-uiux-script")).count(); }

    /** 문서의 첫 글자(시험이 실패했을 때 무엇이 보였는지). */
    private static String texts(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> UiApi.displays().all().stream().map(d -> shown(d, "t") + (d.document() == null ? "" : d.document().warnings())).toList().toString());
    }

    private static void waitFor(ClientGameTestContext ctx, Predicate<Minecraft> cond, String what) {
        try {
            ctx.waitFor(cond, 400);
        } catch (AssertionError e) {
            throw new AssertionError(what + " (기다렸지만 되지 않았다): " + stats(ctx) + " " + texts(ctx), e);
        }
    }

    private static boolean refuses(Runnable r) {
        try {
            r.run();
            return false;
        } catch (IllegalArgumentException | IllegalStateException e) {
            return true;
        }
    }

    private BufferedImage texture(ClientGameTestContext ctx, UiDisplay d, String name) {
        Path f = shots.resolve("api-" + name + ".png");
        AtomicReference<Boolean> done = new AtomicReference<>(false);
        ctx.runOnClient(mc -> Screenshot.takeScreenshot(DisplayManager.texture(d).target(), img -> {
            try (img) {
                Files.createDirectories(shots);
                img.writeToFile(f);
                done.set(true);
            } catch (IOException e) {
                throw new AssertionError(e);
            }
        }));
        ctx.waitFor(mc -> done.get());
        return read(f);
    }

    /** 화면 가운데에서 오른쪽·위로 몇 블록(카메라에서 {@link #DISTANCE} 떨어진 면)인 곳의 색. */
    private static int center(Path shot, double right, double up) {
        BufferedImage img = read(shot);
        double f = img.getHeight() / 2.0 / Math.tan(Math.toRadians(35)) / DISTANCE;
        return img.getRGB((int) Math.round(img.getWidth() / 2.0 + f * right), (int) Math.round(img.getHeight() / 2.0 - f * up)) & 0xFFFFFF;
    }

    private static void near(Path shot, int want, String what) {
        int got = center(shot, 0.3, 0.2);
        check(diff(got, want) <= 12, what + ": " + Integer.toHexString(got) + " (바라는 값 " + Integer.toHexString(want) + ")");
    }

    private static int diff(int p, int q) {
        return Math.max(Math.abs((p >> 16 & 0xFF) - (q >> 16 & 0xFF)), Math.max(Math.abs((p >> 8 & 0xFF) - (q >> 8 & 0xFF)), Math.abs((p & 0xFF) - (q & 0xFF))));
    }

    private static BufferedImage read(Path p) {
        try {
            return ImageIO.read(p.toFile());
        } catch (IOException e) {
            throw new AssertionError(p.toString(), e);
        }
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private void write(String id, String text) {
        try {
            Files.writeString(base.resolve("ui/" + id + ".uiml"), text);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private void delete(String id) {
        try {
            Files.deleteIfExists(base.resolve("ui/" + id + ".uiml"));
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private void writeFixtures() {
        try {
            Files.createDirectories(base.resolve("ui"));
            delete("gt_disp_missing");
            write("gt_disp_red", "<screen use=\"none\"><style>screen { background: #FF0000; }</style></screen>");
            write("gt_disp_script", """
                    <screen use="none">
                      <label id="t" text="wait {params.n}"/>
                      <script><![CDATA[ document.getElementById('t').setAttribute('text', 'n=' + require('uiux:screen').params.n); ]]></script>
                    </screen>
                    """);
            write("gt_disp_sound", "<screen use=\"none\"><audio id=\"a\" src=\"file:gt_tone.ogg\" autoplay=\"\" loop=\"\" muted=\"false\"/></screen>");
            Files.createDirectories(base.resolve("images"));
            try (InputStream in = UiDisplayApiClientGameTest.class.getResourceAsStream("/gt-media/gt_tone.ogg")) {
                Files.write(base.resolve("images/gt_tone.ogg"), in.readAllBytes());
            }
            Path pack = packs.resolve("gt_disp");
            Files.createDirectories(pack);
            Files.writeString(pack.resolve("manifest.json"), "{\"format\": 1}");
            // 마우스가 있으면 검게: 표면에는 마우스가 없어야 한다
            Files.writeString(pack.resolve("flat.fsh"), """
                    uniform vec4 tint;
                    vec4 effect(vec2 uv, vec4 color) {
                        return uMouse.x >= 0.0 || uHover > 0.0 ? vec4(0.0, 0.0, 0.0, 1.0) : tint;
                    }
                    """);
            String[] colors = {"#FF0000", "#00FF00", "#0000FF", "#FFFF00"};
            for (int i = 0; i < colors.length; i++) {
                Files.writeString(pack.resolve("c" + i + ".uiml"), "<screen use=\"none\"><style>panel { width: 40; height: 40; } #a { background-image: shader(\"flat.fsh\", " + colors[i]
                        + "); } #b { background-image: shader(\"flat.fsh\", " + colors[(i + 1) % colors.length] + "); }</style><row anchor=\"top-left\"><panel id=\"a\"/><panel id=\"b\"/></row></screen>");
            }
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }
}
