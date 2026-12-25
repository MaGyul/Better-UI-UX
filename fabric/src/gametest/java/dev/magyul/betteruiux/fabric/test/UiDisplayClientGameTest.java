package dev.magyul.betteruiux.fabric.test;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.GpuQueryPool;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.UiOpener;
import dev.magyul.betteruiux.mc26.display.DisplayManager;
import dev.magyul.betteruiux.mc26.display.UiDisplay;
import dev.magyul.betteruiux.mc26.display.UiDisplaySpec;
import dev.magyul.betteruiux.mc26.render.SurfaceRenderer;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Screenshot;
import net.minecraft.world.phys.Vec3;

/**
 * UI Display 의 표면 렌더러(F13a, docs/ui-display-plan.md). 표시물 관리자와 Java API 는 {@link UiDisplayApiClientGameTest}.
 * <ul>
 *   <li>같은 문서를 텍스처에 그린 것과 화면(Screen)으로 연 것이 점 단위로 같다(글자·둥근 모서리·그림자·그라디언트·아이템·스크롤 자르기). 창이 표면보다 작아도 같다.</li>
 *   <li>월드에서: 자리와 크기, 불투명·반투명 색, 겹친 두 장의 앞뒤(놓은 차례와 무관), 뒤에서는 안 보임. "투명도 개선" 끔·켬 둘 다.</li>
 *   <li>표시물을 띄운 채 화면을 열어도, 창 크기와 GUI 배율을 바꿔도 화면이 전과 같다. HUD 도 같다.</li>
 *   <li>환경 변수 {@code UIUX_GT_COST=1}: 위의 것 대신, 표면 8개를 매 프레임 그릴 때의 CPU·GPU 시간만 재서 로그에 남긴다(D51).</li>
 * </ul>
 */
@SuppressWarnings("UnstableApiUsage")
public class UiDisplayClientGameTest implements FabricClientGameTest {
    /** 표시물이 놓이는 자리(하늘 한가운데)와 카메라까지의 거리(블록). */
    private static final double X = 0.5, Y = 200, Z = 0.5, DISTANCE = 4;
    private static final double EYE = 1.62;
    private Path base, shots;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        base = FabricLoader.getInstance().getConfigDir().resolve("better-uiux");
        shots = FabricLoader.getInstance().getGameDir().resolve("ui-display");
        writeFixtures();
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            guiScale(ctx, 2);
            var server = world.getServer();
            server.runCommand("gamerule advance_time false");
            server.runCommand("gamerule advance_weather false");
            server.runCommand("time set noon");
            server.runCommand("gamemode spectator @a");
            server.runCommand("tp @a " + X + " " + (Y - EYE) + " " + (Z + DISTANCE) + " 180 0");
            ctx.runOnClient(mc -> {
                mc.options.fov().set(70);
                mc.options.fovEffectScale().set(0.0);
                mc.options.bobView().set(false);
                mc.options.vignette().set(false);                          // 밝기를 따라 수백 틱에 걸쳐 서서히 바뀐다(앞뒤 그림 비교를 흐린다)
                mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);   // 구름이 움직이면 앞뒤 그림을 비교할 수 없다
            });
            ctx.waitTicks(40);

            if (System.getenv("UIUX_GT_COST") != null) {                   // 시간만 잰다(다른 시험과 동시에 돌리지 않을 때)
                cost(ctx);
                return;
            }
            BufferedImage hudBefore = hud(ctx, world, "before");           // 표시물이 하나도 없을 때의 HUD 와 화면(기준)
            BufferedImage[] before = screens(ctx, "before");
            sameAsScreen(ctx, before[0]);
            for (boolean improved : new boolean[] {false, true}) inWorld(ctx, world, improved);
            screensUnchanged(ctx, before);
            hudUnchanged(ctx, world, hudBefore);
        } finally {
            ctx.runOnClient(mc -> {
                DisplayManager.clear();
                mc.options.improvedTransparency().set(false);
                mc.options.vignette().set(true);
                mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.FANCY);
            });
            guiScale(ctx, 2);
        }
    }

    /**
     * 창 크기를 바꿔 볼 수 있는가. Vulkan 에서는 GameTest 가 창 크기를 바꾸면 게임이 VK_ERROR_DEVICE_LOST 로 끝난다(UI Display 와 무관: 이 기능이 없던 커밋과
     * 다른 GameTest 에서도 같다, 2026-12-25). 그래서 Vulkan 에서는 GUI 배율만 바꾼다.
     */
    private static boolean canResize() { return !RenderSystem.getDevice().getDeviceInfo().backendName().toLowerCase(java.util.Locale.ROOT).contains("vulkan"); }

    // ---- 텍스처의 그림 = 화면의 그림 ----

    private void sameAsScreen(ClientGameTestContext ctx, BufferedImage screen) {
        UiDisplay s = show(ctx, spec("gt_disp_look", 960, 540), 0, 0);      // 창(1920x1080)의 GUI 배율 2 와 같은 크기
        ctx.waitTicks(5);
        compare("창 크기와 같은 표면", screen, texture(ctx, s, "surface"), 0);

        guiScale(ctx, 4);                                                  // 창이 480x270 GUI px: 자르기의 바탕이 창 크기면 여기서 잘린다
        compare("창보다 큰 표면", screen, texture(ctx, s, "surface-small-window"), 0);
        guiScale(ctx, 2);
        check(ctx.computeOnClient(mc -> SurfaceRenderer.failures()) == 0, "표면 그리기가 실패하지 않아야 한다");
        ctx.runOnClient(mc -> DisplayManager.clear());
    }

    /** 표시물이 있는 채로 연 화면이 없을 때와 같다: 창 크기와 GUI 배율을 바꾼 뒤에도. */
    private void screensUnchanged(ClientGameTestContext ctx, BufferedImage[] before) {
        show(ctx, spec("gt_disp_look", 200, 120), 0, 0);
        show(ctx, spec("gt_disp_board", 160, 80), 0, 0.5);
        ctx.waitTicks(5);
        ctx.runOnClient(mc -> UiOpener.open("gt_disp_look", base, false));
        ctx.waitTicks(5);
        stillPainting(ctx, "화면이 열려 있어도");
        BufferedImage[] now = screens(ctx, "with-displays");
        for (int i = 0; i < now.length; i++) compare("표시물을 띄운 채 연 화면 " + i, before[i], now[i], 0);
        ctx.runOnClient(mc -> DisplayManager.clear());
    }

    /** 표시물이 보이는 채로도 바닐라 HUD(단축바의 아이템, 체력, 배고픔)가 전과 같다. */
    private void hudUnchanged(ClientGameTestContext ctx, TestSingleplayerContext world, BufferedImage before) {
        show(ctx, spec("gt_disp_look", 200, 120), 0.2, 0);          // 화면 위쪽: 단축바와 겹치지 않는다
        show(ctx, spec("gt_disp_board", 160, 80), 0.2, -1);
        BufferedImage now = hud(ctx, world, "with-displays");
        stillPainting(ctx, "HUD 를 찍을 때도");
        compare("표시물을 띄운 채 그린 HUD", before, now, 2);
        ctx.runOnClient(mc -> DisplayManager.clear());
    }

    /** 단축바 둘레(가운데 아래 200x60 GUI px)만 잘라 온다. 공중에 서 있도록 중력을 끈다. */
    private static BufferedImage hud(ClientGameTestContext ctx, TestSingleplayerContext world, String name) {
        var server = world.getServer();
        server.runCommand("attribute @a[limit=1] minecraft:gravity base set 0");
        server.runCommand("item replace entity @a hotbar.0 with minecraft:diamond_sword");
        server.runCommand("item replace entity @a hotbar.1 with minecraft:grass_block 64");
        server.runCommand("item replace entity @a hotbar.2 with minecraft:shield");
        server.runCommand("gamemode survival @a");
        server.runCommand("tp @a " + X + " " + (Y - EYE) + " " + (Z + DISTANCE) + " 180 0");
        ctx.waitTicks(80);                                                 // 들고 있는 아이템의 이름이 사라질 때까지
        BufferedImage all = read(ctx.takeScreenshot("disp-hud-" + name));
        server.runCommand("gamemode spectator @a");
        ctx.waitTicks(10);
        return all.getSubimage(all.getWidth() / 2 - 200, all.getHeight() - 120, 400, 120);
    }

    /** 같은 화면을 배율 2, 배율 3, 작은 창에서 찍는다. */
    private BufferedImage[] screens(ClientGameTestContext ctx, String name) {
        List<BufferedImage> out = new ArrayList<>();
        ctx.runOnClient(mc -> UiOpener.open("gt_disp_look", base, false));
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.uiId().equals("gt_disp_look"));
        ctx.getInput().setCursorPos(0, 0);
        ctx.waitTicks(5);
        out.add(read(ctx.takeScreenshot("disp-screen-" + name + "-2")));
        guiScale(ctx, 3);
        out.add(read(ctx.takeScreenshot("disp-screen-" + name + "-3")));
        guiScale(ctx, 2);
        if (ctx.computeOnClient(mc -> canResize())) {
            ctx.getInput().resizeWindow(1600, 900);
            ctx.waitTicks(5);
            out.add(read(ctx.takeScreenshot("disp-screen-" + name + "-small")));
            ctx.getInput().resizeWindow(1920, 1080);
            ctx.waitTicks(5);
        }
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(2);
        return out.toArray(BufferedImage[]::new);
    }

    /** 두 표시물이 지금도 다시 그려지고 있는가(초당 30번까지라 몇 틱을 본다). */
    private static void stillPainting(ClientGameTestContext ctx, String when) {
        check(ctx.computeOnClient(mc -> DisplayManager.stats().textures()) == 2, when + " 두 표면이 있어야 한다");
        long before = ctx.computeOnClient(mc -> SurfaceRenderer.drawn());
        ctx.waitTicks(10);
        check(ctx.computeOnClient(mc -> SurfaceRenderer.drawn()) >= before + 4, when + " 표면이 계속 그려져야 한다");
    }

    // ---- 월드에서 ----

    private void inWorld(ClientGameTestContext ctx, TestSingleplayerContext world, boolean improved) {
        String mode = improved ? "oit" : "classic";
        ctx.runOnClient(mc -> mc.options.improvedTransparency().set(improved));
        ctx.waitTicks(10);
        check(ctx.computeOnClient(mc -> mc.gameRenderer.useImprovedTransparency()) == improved, "투명도 개선 설정이 먹어야 한다: " + mode);
        int tol = improved ? 26 : 12;                                      // OIT 는 반투명 색을 근사한다

        BufferedImage sky = read(ctx.takeScreenshot("disp-" + mode + "-sky"));
        // 160x80px = 4x2 블록: 네 칸(빨강, 초록, 파랑, 흰색 50%)이 각각 2x1 블록
        UiDisplaySpec board = spec("gt_disp_board", 160, 80);
        show(ctx, board, -1, 0);                                           // 아래 가운데가 눈높이에서 1블록 아래 → 가운데가 화면 가운데
        ctx.waitTicks(5);
        BufferedImage img = read(ctx.takeScreenshot("disp-" + mode + "-board"));
        near(img, -1, 0.5, 0, 0xFF0000, tol, mode + " 왼쪽 위는 빨강");
        near(img, 1, 0.5, 0, 0x00FF00, tol, mode + " 오른쪽 위는 초록");
        near(img, -1, -0.5, 0, 0x0000FF, tol, mode + " 왼쪽 아래는 파랑");
        near(img, 1, -0.5, 0, mix(0xFFFFFF, at(sky, 1, -0.5, 0), 0.5), tol, mode + " 오른쪽 아래는 하늘과 반씩 섞인 흰색");
        near(img, -1.95, 0.95, 0, 0xFF0000, tol, mode + " 모서리 안쪽까지 채워진다(자리와 크기)");
        near(img, -2.05, 0.95, 0, at(sky, -2.05, 0.95, 0), 6, mode + " 모서리 바깥은 하늘");
        near(img, 1.95, 1.05, 0, at(sky, 1.95, 1.05, 0), 6, mode + " 위쪽 바깥은 하늘");
        ctx.runOnClient(mc -> DisplayManager.clear());
        ctx.waitTicks(2);

        // 겹친 두 장: 먼 빨강 앞에 가까운 반투명 파랑. 놓은 차례가 달라도 같다
        for (boolean nearFirst : new boolean[] {true, false}) {
            UiDisplaySpec red = spec("gt_disp_red", 120, 120), glass = spec("gt_disp_blue50", 40, 40);
            if (nearFirst) show(ctx, glass, -0.5, 1);
            show(ctx, red, -1.5, 0);
            if (!nearFirst) show(ctx, glass, -0.5, 1);
            ctx.waitTicks(5);
            BufferedImage o = read(ctx.takeScreenshot("disp-" + mode + "-overlap-" + (nearFirst ? "near-first" : "far-first")));
            near(o, 0, 0, 1, mix(0x0000FF, 0xFF0000, 0.5), tol, mode + " 앞의 반투명 파랑으로 뒤의 빨강이 비친다(가까운 것을 " + (nearFirst ? "먼저" : "나중에") + " 놓음)");
            near(o, 1, 0, 0, 0xFF0000, tol, mode + " 겹치지 않은 곳은 빨강");
            ctx.runOnClient(mc -> DisplayManager.clear());
            ctx.waitTicks(2);
        }

        // 색유리 사이: 뒤의 유리는 불투명한 칸에 비치지 않고, 앞의 유리는 물들인다. 눈으로 볼 그림도 남긴다
        world.getServer().runCommand("fill -3 198 -2 4 202 -2 minecraft:lime_stained_glass");
        ctx.waitTicks(20);
        show(ctx, spec("gt_disp_board", 160, 80), -1, 0);
        ctx.waitTicks(5);
        BufferedImage behind = read(ctx.takeScreenshot("disp-" + mode + "-glass-behind"));
        near(behind, -1, 0.5, 0, 0xFF0000, tol, mode + " 뒤의 색유리는 불투명한 칸에 비치지 않는다");
        world.getServer().runCommand("fill -3 198 -2 4 202 -2 minecraft:air");
        world.getServer().runCommand("fill -3 198 2 4 202 2 minecraft:lime_stained_glass");
        ctx.waitTicks(20);
        BufferedImage front = read(ctx.takeScreenshot("disp-" + mode + "-glass-front"));
        int tinted = at(front, -1, 0.5, 0);
        check((tinted >> 16 & 0xFF) < 0xF0 && (tinted >> 8 & 0xFF) > 20, mode + " 앞의 색유리는 빨간 칸을 물들인다: " + Integer.toHexString(tinted));
        world.getServer().runCommand("fill -3 198 2 4 202 2 minecraft:air");
        ctx.runOnClient(mc -> DisplayManager.clear());
        ctx.waitTicks(20);

        // 뒷면은 보이지 않는다(D53)
        UiDisplaySpec back = spec("gt_disp_red", 120, 120);
        ctx.runOnClient(mc -> UiApi.displays().show(back.at(mc.level.dimension(), new Vec3(X, Y - 1.5, Z), 180, 0)));
        ctx.waitTicks(5);
        near(read(ctx.takeScreenshot("disp-" + mode + "-back")), 0, 0, 0, at(sky, 0, 0, 0), 6, mode + " 뒤에서는 보이지 않는다");
        ctx.runOnClient(mc -> DisplayManager.clear());
        check(ctx.computeOnClient(mc -> SurfaceRenderer.failures()) == 0, "표면 그리기가 실패하지 않아야 한다: " + mode);
    }

    // ---- 비용 ----

    /** 320x180px 표면 1개와 8개(한 프레임의 상한)를 매 프레임 다시 그리는 시간(가운데 값). 판정하지 않고 로그에 남긴다. */
    private void cost(ClientGameTestContext ctx) {
        System.setProperty("betteruiux.displays.maxFps", "240");
        ctx.runOnClient(mc -> DisplayManager.reset());
        for (int n : new int[] {1, 8}) {
            for (int i = 0; i < n; i++) show(ctx, spec("gt_disp_look", 320, 180).params(Map.of("n", i)), -2, -i * 0.05);   // 여는 값이 달라 표면도 따로다
            ctx.waitTicks(20);
            List<Long> cpu = new ArrayList<>(), gpu = new ArrayList<>();
            AtomicReference<GpuQueryPool> pool = new AtomicReference<>();
            int ring = 8;
            int[] frame = {0};
            ctx.runOnClient(mc -> {
                pool.set(RenderSystem.getDevice().createTimestampQueryPool(ring * 2));
                SurfaceRenderer.setPass(() -> {
                    int slot = frame[0]++ % ring;
                    if (frame[0] > ring) {                                 // 여덟 프레임 전 결과
                        var a = pool.get().getValue(slot * 2);
                        var b = pool.get().getValue(slot * 2 + 1);
                        if (a.isPresent() && b.isPresent()) gpu.add(b.getAsLong() - a.getAsLong());
                    }
                    var encoder = RenderSystem.getDevice().createCommandEncoder();
                    encoder.writeTimestamp(pool.get(), slot * 2);
                    long t = System.nanoTime();
                    DisplayManager.repaint();
                    cpu.add(System.nanoTime() - t);
                    encoder.writeTimestamp(pool.get(), slot * 2 + 1);
                });
            });
            ctx.waitTicks(100);
            ctx.runOnClient(mc -> {
                DisplayManager.init();
                pool.get().close();
                DisplayManager.clear();
            });
            System.out.println("[ui-display] " + n + " surface(s) of 320x180 px at scale 2: CPU median " + median(cpu) / 1000 + " us, GPU median "
                    + (gpu.isEmpty() ? "?" : median(gpu) / 1000 + " us") + " (" + cpu.size() + " frames, " + gpu.size() + " GPU samples)");
            check(!cpu.isEmpty(), "표면을 그린 프레임이 있어야 한다");
        }
    }

    private static long median(List<Long> v) {
        long[] a = v.stream().mapToLong(Long::longValue).toArray();
        Arrays.sort(a);
        return a[a.length / 2];
    }

    // ---- 도우미 ----

    private static UiDisplaySpec spec(String id, int w, int h) { return UiDisplaySpec.of(id).size(w, h).fullBright(true); }

    /** 카메라 정면에 놓는다. {@code up} 은 눈높이에서 사각형 아래까지, {@code closer} 는 기준 자리에서 카메라 쪽으로(블록). */
    private static UiDisplay show(ClientGameTestContext ctx, UiDisplaySpec s, double up, double closer) {
        // 다음 프레임에 텍스처에 그려지고 그다음 프레임에 월드에 보인다. 느린 PC 에서는 몇 틱 안에 안 될 수 있어 그려질 때까지 기다린다
        UiDisplay d = ctx.computeOnClient(mc -> UiApi.displays().show(s.at(mc.level.dimension(), new Vec3(X, Y + up, Z + closer), 0, 0)));
        try {
            ctx.waitFor(mc -> DisplayManager.texture(d).target() != null);
        } catch (AssertionError e) {
            throw new AssertionError(d.screen() + " 이 그려지지 않았다: " + ctx.computeOnClient(mc -> {
                var c = mc.gameRenderer.mainCamera();
                return "표시물 " + d.position() + " 카메라 " + c.position() + " yaw " + c.yRot() + " pitch " + c.xRot() + " screen " + mc.gui.screen() + " fps " + mc.getFps()
                        + " " + DisplayManager.stats() + " 문서 " + (d.document() != null) + " 오류 " + DisplayManager.error(d) + " 열림 " + d.isOpen()
                        + " 그린 표면 " + SurfaceRenderer.drawn() + " 실패 " + SurfaceRenderer.failures();
            }), e);
        }
        check(ctx.computeOnClient(mc -> DisplayManager.error(d)) == null && ctx.computeOnClient(mc -> d.document().warnings()).isEmpty(),
                d.screen() + " 은 경고 없이 읽혀야 한다");
        return d;
    }

    private BufferedImage texture(ClientGameTestContext ctx, UiDisplay s, String name) {
        Path f = shots.resolve(name + ".png");
        AtomicReference<Boolean> done = new AtomicReference<>(false);
        ctx.runOnClient(mc -> Screenshot.takeScreenshot(DisplayManager.texture(s).target(), img -> {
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

    /** 점 단위 비교. 플레이어 모델(마우스와 시간에 따라 움직인다)이 있는 오른쪽 아래만 뺀다. */
    private static void compare(String what, BufferedImage a, BufferedImage b, int tolerance) {
        check(a.getWidth() == b.getWidth() && a.getHeight() == b.getHeight(), what + ": 크기가 같아야 한다 " + a.getWidth() + "x" + a.getHeight() + " / " + b.getWidth() + "x" + b.getHeight());
        int bad = 0, worst = 0, wx = 0, wy = 0;
        for (int y = 0; y < a.getHeight(); y++) {
            for (int x = 0; x < a.getWidth(); x++) {
                if (a.getWidth() > 1000 && x > a.getWidth() * 3 / 4 && y > a.getHeight() / 2) continue;
                int d = diff(a.getRGB(x, y), b.getRGB(x, y));
                if (d > tolerance) bad++;
                if (d > worst) {
                    worst = d;
                    wx = x;
                    wy = y;
                }
            }
        }
        System.out.println("[ui-display] " + what + ": " + bad + " different pixel(s), worst " + worst + " at " + wx + "," + wy);
        check(bad == 0, what + ": 다른 점 " + bad + "개, 가장 큰 차이 " + worst + " (" + wx + "," + wy + ")");
    }

    private static int diff(int p, int q) {
        return Math.max(Math.abs((p >> 16 & 0xFF) - (q >> 16 & 0xFF)), Math.max(Math.abs((p >> 8 & 0xFF) - (q >> 8 & 0xFF)), Math.abs((p & 0xFF) - (q & 0xFF))));
    }

    /** 카메라 정면(기준 자리에서 {@code closer} 만큼 앞)에서 오른쪽·위로 몇 블록인 곳의 색. 시야각 70도. */
    private static int at(BufferedImage img, double right, double up, double closer) {
        double f = img.getHeight() / 2.0 / Math.tan(Math.toRadians(35)), depth = DISTANCE - closer;
        return img.getRGB((int) Math.round(img.getWidth() / 2.0 + f * right / depth), (int) Math.round(img.getHeight() / 2.0 - f * up / depth)) & 0xFFFFFF;
    }

    private static void near(BufferedImage img, double right, double up, double closer, int want, int tolerance, String what) {
        int got = at(img, right, up, closer);
        check(diff(got, want) <= tolerance, what + ": " + Integer.toHexString(got) + " (바라는 값 " + Integer.toHexString(want) + ")");
    }

    private static int mix(int a, int b, double t) {
        int r = 0;
        for (int s = 16; s >= 0; s -= 8) r |= (int) Math.round((a >> s & 0xFF) * t + (b >> s & 0xFF) * (1 - t)) << s;
        return r;
    }

    private static void guiScale(ClientGameTestContext ctx, int scale) {
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(scale);
            mc.resizeGui();
        });
        ctx.waitTicks(5);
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

    private void writeFixtures() {
        try {
            Files.createDirectories(base.resolve("ui"));
            Files.writeString(base.resolve("ui/gt_disp_look.uiml"), """
                    <screen use="none">
                      <style>
                        screen { background: linear-gradient(180deg, #203050, #604020); }
                        #card { width: 150; height: 60; background: #3060C0; border-radius: 12; border: 2 solid #FFFFFF; box-shadow: 0 4 12 #000000; }
                        #half { width: 60; height: 40; background: #FF000080; border-radius: 6; }
                        #cone { width: 40; height: 40; border-radius: 20; background: conic-gradient(#FF0000, #00FF00, #0000FF, #FF0000); }
                        item { width: 32; height: 32; }
                      </style>
                      <column anchor="top-left" x="12" y="10" gap="8">
                        <label text="UI Display 월드 화면 123"/>
                        <row gap="10"><panel id="card"/><panel id="half"/><panel id="cone"/></row>
                        <row gap="6"><item item="minecraft:diamond_sword"/><item item="minecraft:grass_block"/><item item="minecraft:obsidian" style="opacity: 0.5"/></row>
                        <scroll style="width: 120; height: 34; background: #00000060">
                          <column gap="2"><label text="첫째 줄"/><label text="둘째 줄"/><label text="셋째 줄"/><label text="넷째 줄"/><label text="다섯째 줄"/></column>
                        </scroll>
                      </column>
                      <panel anchor="center" style="width: 900; height: 14; background: #FFFFFF; overflow: hidden"><label text="창보다 넓은 자르기" style="color: #000000"/></panel>
                      <player-model anchor="bottom-right" x="-20" y="-20" width="60" height="90"/>
                    </screen>
                    """);
            Files.writeString(base.resolve("ui/gt_disp_board.uiml"), """
                    <screen use="none">
                      <style>panel { width: 80; height: 40; }</style>
                      <column anchor="top-left">
                        <row><panel style="background: #FF0000"/><panel style="background: #00FF00"/></row>
                        <row><panel style="background: #0000FF"/><panel style="background: #FFFFFF80"/></row>
                      </column>
                    </screen>
                    """);
            Files.writeString(base.resolve("ui/gt_disp_red.uiml"), "<screen use=\"none\"><style>screen { background: #FF0000; }</style></screen>");
            Files.writeString(base.resolve("ui/gt_disp_blue50.uiml"), "<screen use=\"none\"><style>screen { background: #0000FF80; }</style></screen>");
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }
}
