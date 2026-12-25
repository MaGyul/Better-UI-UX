package dev.magyul.betteruiux.neoforge;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.mc26.UiOpener;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 개발용 스모크 테스트(NeoForge 에는 Fabric 의 클라이언트 GameTest 가 없다): {@code -Dbetteruiux.smoke=true} 로 띄우면
 * 타이틀 화면에서 CSS3 데모 화면을 열어 실제 렌더링 경로(McGfx)로 몇 프레임 그린 뒤, 그리기 명령을 확인하고 결과를 한 줄로 찍고 종료한다.
 * 실행: {@code ./gradlew :neoforge:runSmokeClient} — 로그의 {@code [SMOKE] PASS/FAIL} 를 본다. 일반 실행에는 아무 영향이 없다.
 */
final class NeoSmoke {
    private static int tick, openedAt = -1;
    private static boolean done;

    static void install(Path baseDir) {
        if (!Boolean.getBoolean("betteruiux.smoke")) return;
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            if (done) return;
            Minecraft mc = Minecraft.getInstance();
            tick++;
            try {
                if (mcvPass != null) display(mc);
                else if (mcvOpenedAt >= 0) mcv(mc);
                else if (cssPass != null) startMcv(mc, baseDir);
                else if (openedAt < 0 && dev.magyul.betteruiux.mc26.screen.VanillaScreens.isTitle(mc.gui.screen()) && tick > 20) {
                    write(baseDir);
                    UiOpener.open("smoke_css", baseDir, false);
                    openedAt = tick;
                } else if (openedAt >= 0 && tick - openedAt > 40) {
                    if (!checked) finish(mc);
                    else pixels(mc, pass);
                }
            } catch (Throwable t) {
                fail(mc, t.toString());
            }
        });
    }

    private static void write(Path baseDir) throws IOException {
        Files.createDirectories(baseDir.resolve("ui"));
        Files.writeString(baseDir.resolve("ui/smoke_css.uiml"),
                "<screen><style>#d { width: 80; height: 30; background: linear-gradient(#2255AA, #112244); border-radius: 6;"
                        + " border: 1 solid #FFFFFF; box-shadow: 0 2 4 #000000AA; } #d::before { content: \"* \"; }"
                        + " .row { flex-wrap: wrap; width: 60; } .row > panel { width: 25; height: 8; background: #888888; }</style>"
                        + "<column anchor=\"top-left\" x=\"10\" y=\"10\" gap=\"4\"><label id=\"d\" text=\"smoke\"/>"
                        + "<panel id=\"solid\" width=\"80\" height=\"30\" background=\"#00DD00\" style=\"border-radius: 10\"/>"
                        + "<panel id=\"grad\" width=\"80\" height=\"40\" style=\"background: linear-gradient(#FF0000, #0000FF)\"/>"
                        + "<row class=\"row\"><panel id=\"a\"/><panel id=\"b\"/><panel id=\"c\"/></row></column></screen>");
    }

    private static java.awt.image.BufferedImage shot;
    private static int shotAt = -1;
    private static long shotTime;

    /** 화면 합성은 위에서 확인했고, 이어서 F2 와 같은 스크린샷 파일을 읽어 실제 픽셀을 확인한다(Fabric 의 Css3VisualClientGameTest 와 같은 검사). */
    private static void pixels(Minecraft mc, String why) {
        if (shotAt < 0) {
            shotAt = tick;
            shotTime = System.currentTimeMillis() - 1000;
            net.minecraft.client.Screenshot.grab(mc, false);
            return;
        }
        if (shot == null) {
            java.io.File[] files = new java.io.File(mc.gameDirectory, "screenshots").listFiles((d, n) -> n.endsWith(".png"));
            if (files != null) for (java.io.File f : files) {
                if (f.lastModified() >= shotTime && f.length() > 0) {
                    try { shot = javax.imageio.ImageIO.read(f); } catch (IOException | RuntimeException e) { shot = null; }
                }
            }
            if (shot == null) {
                if (tick - shotAt > 200) fail(mc, "스크린샷 파일을 읽지 못했다");
                return;
            }
        }
        UiScreen s = (UiScreen) mc.gui.screen();
        int sc = (int) mc.getWindow().getGuiScale();
        var solid = s.document().findById("solid");
        var grad = s.document().findById("grad");
        int[] center = rgb(solid.x + solid.w / 2, solid.y + solid.h / 2, sc), corner = rgb(solid.x, solid.y, sc);
        int[] top = rgb(grad.x + grad.w / 2, grad.y + 4, sc), bottom = rgb(grad.x + grad.w / 2, grad.y + grad.h - 5, sc);
        boolean green = center[1] > center[0] + 100 && center[1] > center[2] + 100;
        boolean cornerEmpty = !(corner[1] > corner[0] + 100 && corner[1] > corner[2] + 100);
        int diff = Math.abs(top[0] - bottom[0]) + Math.abs(top[2] - bottom[2]);       // 위(빨강)와 아래(파랑)가 크게 달라야 한다
        if (!green) fail(mc, "단색 상자 가운데가 초록이 아니다: " + java.util.Arrays.toString(center));
        else if (!cornerEmpty) fail(mc, "둥근 모서리 끝이 비어 있지 않다: " + java.util.Arrays.toString(corner));
        else if (diff < 200) fail(mc, "그라디언트 위/아래 색이 같다: " + java.util.Arrays.toString(top) + " / " + java.util.Arrays.toString(bottom));
        else {
            cssPass = "rects=" + why + " pixels ok (scale " + sc + ")";      // 이어서 <mc-viewer> 를 확인한다
        }
    }

    // ---- <mc-viewer>: 타이틀 화면에서 가상 월드(블록 + 블록 엔티티 + 엔티티)를 그리고, 유체 흐름과 길찾기가 도는지 본다 ----

    private static String cssPass;
    private static Path mcvDir;
    private static int mcvOpenedAt = -1, mcvShotAt = -1;
    private static long mcvShotTime;

    /** 개발용 설정(config.toml)을 건드리지 않도록 따로 둔 폴더에 스크립트를 켠 설정과 화면을 쓰고 연다. */
    private static void startMcv(Minecraft mc, Path baseDir) throws IOException {
        mcvDir = baseDir.resolveSibling("better-uiux-smoke");
        Files.createDirectories(mcvDir.resolve("ui"));
        Files.writeString(mcvDir.resolve("config.toml"), "[scripting]\nenabled = true\n");
        Files.writeString(mcvDir.resolve("ui/smoke_mcv.uiml"), "<screen><script src=\"smoke_mcv.uijs\"/>"
                + "<column anchor=\"top-left\" x=\"4\" y=\"4\" gap=\"2\"><label id=\"r\" text=\"r\"/><label id=\"a\" text=\"a\"/><label id=\"f\" text=\"f\"/></column>"
                + "<mc-viewer id=\"view\" anchor=\"center\" width=\"300\" height=\"200\"/></screen>");
        Files.writeString(mcvDir.resolve("ui/smoke_mcv.uijs"), "var w, cow;\nfunction onInit() {\n"
                + "  w = mcv.createWorld(12, 4, 9);\n  w.fill(0, 0, 0, 11, 0, 8, 'white_concrete');\n"
                + "  w.fill(5, 1, 0, 5, 2, 3, 'stone_bricks');\n  w.fill(8, 1, 0, 11, 1, 5, 'red_concrete');\n"
                + "  w.fill(0, 1, 6, 11, 1, 6, 'stone_bricks');\n  w.setBlock(0, 1, 7, 'water');\n  w.setFluidFlow(true);\n  w.setSunAngle(-45, 60);\n"
                + "  w.setBlock(3, 1, 0, 'chest[facing=south]');\n  w.spawnEntity(2.5, 1, 4.5, 'pig');\n"
                + "  cow = w.spawnEntity(1.5, 1, 2.5, 'cow');\n  (document.querySelector('#r').textContent = 'path ' + cow.pathTo(9.5, 2, 2.5, 6));\n}\n"
                + "function onTick() {\n  (document.querySelector('#a').textContent = (cow.navigating ? 'going ' : 'idle ') + Math.floor(cow.x) + ',' + cow.y + ',' + Math.floor(cow.z));\n"
                + "  (document.querySelector('#f').textContent = w.getBlock(3, 1, 7).block);\n}\n");
        UiOpener.open("smoke_mcv", mcvDir, false);
        mcvOpenedAt = tick;
    }

    private static void mcv(Minecraft mc) {
        if (tick - mcvOpenedAt < 300) return;                           // 스크립트 런타임·가상 레벨 준비 + 소가 걸어가는 시간
        if (!(mc.gui.screen() instanceof UiScreen s) || !s.uiId().equals("smoke_mcv")) { fail(mc, "mc-viewer 화면이 열리지 않았다: " + mc.gui.screen()); return; }
        if (mcvShotAt < 0) {
            mcvShotAt = tick;
            mcvShotTime = System.currentTimeMillis() - 1000;
            net.minecraft.client.Screenshot.grab(mc, false);
            return;
        }
        java.awt.image.BufferedImage img = null;
        java.io.File[] files = new java.io.File(mc.gameDirectory, "screenshots").listFiles((d, n) -> n.endsWith(".png"));
        if (files != null) for (java.io.File f : files) {
            if (f.lastModified() >= mcvShotTime && f.length() > 0) {
                try { img = javax.imageio.ImageIO.read(f); } catch (IOException | RuntimeException e) { img = null; }
            }
        }
        if (img == null) {
            if (tick - mcvShotAt > 200) fail(mc, "mc-viewer 스크린샷 파일을 읽지 못했다");
            return;
        }
        int sc = (int) mc.getWindow().getGuiScale();
        var view = s.document().findById("view");
        int red = 0;
        for (int gy = view.y; gy < view.y + view.h; gy++) {
            for (int gx = view.x; gx < view.x + view.w; gx++) {
                int p = img.getRGB(Math.min(img.getWidth() - 1, gx * sc), Math.min(img.getHeight() - 1, gy * sc));
                int r = p >> 16 & 0xFF, g = p >> 8 & 0xFF, b = p & 0xFF;
                if (r > 55 && r > g * 2.2 && r > b * 2.2) red++;
            }
        }
        String path = s.document().query("#r").text(), at = s.document().query("#a").text(), fluid = s.document().query("#f").text();
        String got = "red=" + red + " " + path + " / " + at + " / " + fluid;
        if (!s.document().warnings().isEmpty()) fail(mc, "mc-viewer 경고: " + s.document().warnings());
        else if (red < 100) fail(mc, "mc-viewer 의 빨간 블록이 그려지지 않았다: " + got);
        else if (!path.equals("path true") || !at.equals("idle 9,2,2")) fail(mc, "길찾기가 도착하지 못했다: " + got);
        else if (!fluid.equals("minecraft:water[level=3]")) fail(mc, "유체가 흐르지 않았다: " + got);
        else {
            mcvPass = got;                                                   // 이어서 월드에서 UI Display 를 확인한다
            mc.gui.setScreen(null);
            try { NeoDisplaySmoke.start(mc); } catch (Exception e) { fail(mc, "UI Display 용 월드를 열지 못했다: " + e); }
        }
    }

    private static String mcvPass;

    private static void display(Minecraft mc) throws Exception {
        String got = NeoDisplaySmoke.tick(mc);
        if (got == null) return;
        System.out.println("[SMOKE] PASS " + cssPass + " | mc-viewer " + mcvPass + " | " + got);
        done = true;
        mc.stop();
    }

    private static int[] rgb(int gx, int gy, int sc) {
        int x = Math.min(shot.getWidth() - 1, gx * sc + sc / 2), y = Math.min(shot.getHeight() - 1, gy * sc + sc / 2);
        int p = shot.getRGB(x, y);
        return new int[] {p >> 16 & 0xFF, p >> 8 & 0xFF, p & 0xFF};
    }

    private static void finish(Minecraft mc) {
        if (!(mc.gui.screen() instanceof UiScreen s)) { fail(mc, "UiScreen 이 열리지 않았다: " + mc.gui.screen()); return; }
        DrawList l = new DrawList();
        s.document().paint(l, 0, 0);
        long rects = l.commands().stream().filter(c -> c instanceof DrawCommand.FillRect).count();
        boolean text = l.commands().stream().anyMatch(c -> c instanceof DrawCommand.DrawText t && t.text().startsWith("* "));
        var a = s.document().findById("a");
        var c = s.document().findById("c");
        boolean wrapped = a != null && c != null && c.y > a.y;
        if (rects < 10) fail(mc, "둥근 모서리/그림자가 합성되지 않았다: rect=" + rects);
        else if (!text) fail(mc, "::before 글자가 없다");
        else if (!wrapped) fail(mc, "flex-wrap 이 동작하지 않았다");
        else if (!s.document().warnings().isEmpty()) fail(mc, "경고: " + s.document().warnings());
        else {
            pass = "rects=" + rects;
            checked = true;
        }
    }

    private static String pass = "";
    private static boolean checked;

    private static void fail(Minecraft mc, String why) {
        System.out.println("[SMOKE] FAIL " + why);
        done = true;
        mc.stop();
    }
}
