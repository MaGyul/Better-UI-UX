package dev.magyul.betteruiux.neoforge;

import com.mojang.blaze3d.platform.NativeImage;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.display.CarriedDisplays;
import dev.magyul.betteruiux.mc26.display.DisplayManager;
import dev.magyul.betteruiux.mc26.display.UiDisplaySpec;
import dev.magyul.betteruiux.mc26.render.SurfaceRenderer;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.util.FileUtil;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.phys.Vec3;

/**
 * {@link NeoSmoke} 의 마지막 단계: UI Display(F13)가 NeoForge 의 월드 이벤트와 믹스인으로도 그려지는가. 평평한 월드를 새로 만들어 표시물 하나를 띄우고
 * 네 칸의 색을 "투명도 개선" 끔·켬에서 확인하고, 명령과 스크립트로도 놓아 본 뒤, 만든 월드를 지운다(다른 월드는 건드리지 않는다). 자세한 검사는 Fabric 의 UiDisplayClientGameTest 가 한다.
 */
final class NeoDisplaySmoke {
    private NeoDisplaySmoke() {}

    private static final double X = 0.5, Y = 200, Z = 0.5;
    private static final String SCRIPTING = "betteruiux.scripting.enabled";
    /** 치우는 단계. */
    private static final int END = 13;
    private static String levelId, result, failure;
    private static int step, wait, limit;
    private static boolean improvedBefore, pauseBefore;
    private static volatile String seen;                                   // 읽은 네 칸의 색

    static void start(Minecraft mc) throws Exception {
        improvedBefore = mc.options.improvedTransparency().get();
        pauseBefore = mc.options.pauseOnLostFocus;
        mc.options.pauseOnLostFocus = false;                               // 다른 창이 앞에 와도 일시정지 화면이 표시물을 가리지 않게
        levelId = FileUtil.findAvailableName(mc.getLevelSource().getBaseDir(), "better-uiux-smoke", "");
        // 서버 표시물(F13d): 서버가 시작할 때 읽으므로 월드보다 먼저 쓴다. 색의 차례를 달리해 앞의 것과 구분한다
        Files.createDirectories(serverFile().getParent());
        Files.writeString(serverFile(), four("#FFFFFF", "#0000FF", "#00FF00", "#FF0000"));
        var settings = new LevelSettings(levelId, GameType.SPECTATOR, LevelSettings.DifficultySettings.DEFAULT, true, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(levelId, settings, new WorldOptions(1, false, false), WorldPresets::createTestWorldDimensions, mc.gui.screen());
        step = 1;
    }

    /** 틱마다. 끝나면 결과({@code null} 이면 아직), 실패하면 예외(만든 월드를 지운 뒤에). */
    static String tick(Minecraft mc) throws Exception {
        try {
            return step(mc);
        } catch (Exception e) {
            if (failure != null || step >= END) throw e;
            failure = e.toString();
            step = END;
            wait = 0;
            return null;
        }
    }

    private static String step(Minecraft mc) throws Exception {
        if (++limit > 2400) throw new IllegalStateException("UI Display 확인이 끝나지 않았다: 단계 " + step);
        if (wait > 0) {
            wait--;
            return null;
        }
        switch (step) {
            case 1 -> {                                                    // 월드가 열리면 하늘로 옮긴다
                if (mc.level == null || mc.player == null || mc.gui.screen() != null) return null;
                var server = mc.getSingleplayerServer();
                server.execute(() -> {
                    for (String c : new String[] {"time set noon", "tp @a " + X + " " + (Y - 1.62) + " " + (Z + 4) + " 180 0"})
                        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), c);
                });
                next(40);
            }
            case 2 -> {
                Files.createDirectories(file().getParent());                // 공개 API 는 설정 폴더에서 찾는다
                Files.writeString(file(), four("#FF0000", "#00FF00", "#0000FF", "#FFFFFF"));
                var d = UiApi.displays().show(UiDisplaySpec.of("smoke_display").size(160, 80).at(mc.level.dimension(), new Vec3(X, Y - 1, Z), 0, 0).fullBright(true));
                if (DisplayManager.error(d) != null) throw new IllegalStateException(DisplayManager.error(d));
                mc.options.improvedTransparency().set(false);
                next(20);
            }
            case 3, 5, 8 -> {
                seen = null;
                Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), img -> {
                    try (img) {
                        int dx = img.getHeight() / 20, x = img.getWidth() / 2, y = img.getHeight() / 2;
                        seen = hex(img, x - dx, y - dx) + " " + hex(img, x + dx, y - dx) + " " + hex(img, x - dx, y + dx) + " " + hex(img, x + dx, y + dx);
                    }
                });
                next(0);
            }
            case 4, 6 -> {
                if (seen == null) return null;
                String mode = step == 4 ? "classic" : "oit";
                if (!close(seen, 0xFF0000, 0x00FF00, 0x0000FF, 0xFFFFFF)) throw new IllegalStateException("UI Display 의 색이 다르다(" + mode + "): " + seen);
                if (SurfaceRenderer.failures() != 0) throw new IllegalStateException("UI Display 표면 그리기가 실패했다(" + mode + ")");
                mc.options.improvedTransparency().set(true);
                next(20);
            }
            case 7 -> {                                                    // 명령으로 놓는다: 추적 이벤트 → 메시지 → 그리기까지 이어지는가
                DisplayManager.clear();
                var server = mc.getSingleplayerServer();
                server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),
                        "serverui display spawn smoke_server_display 160 80 " + X + " " + (Y - 1) + " " + Z + " 0 0"));
                next(60);
            }
            case 9 -> {
                if (seen == null) return null;
                if (CarriedDisplays.count() != 1) throw new IllegalStateException("서버 표시물이 오지 않았다: " + CarriedDisplays.count());
                // 그 자리의 밝기(하늘, 정오)를 따르므로 조금 어두울 수 있다: 어느 색인지만 본다
                if (!hue(seen, 0xFFFFFF, 0x0000FF, 0x00FF00, 0xFF0000)) throw new IllegalStateException("서버 표시물의 색이 다르다: " + seen);
                next(0);
            }
            case 10 -> {                                                   // 스크립트가 놓는다(uiux:display): 화면이 열려 있는 동안만 있다
                DisplayManager.clear();
                Files.writeString(scriptFile(), """
                        <screen use="none"><script><![CDATA[
                        require('uiux:display').show('./smoke_display.uiml', {x: %s, y: %s, z: %s, yaw: 0, width: 160, height: 80, data: {n: 1}});
                        ]]></script></screen>
                        """.formatted(X, Y - 1, Z));
                System.setProperty(SCRIPTING, "true");
                UiApi.open("smoke_display_script");
                next(0);
            }
            case 11 -> {
                if (UiApi.displays().all().size() != 1 || UiApi.displays().all().getFirst().document() == null) return null;
                mc.gui.setScreen(null);
                next(5);
            }
            case 12 -> {
                if (!UiApi.displays().all().isEmpty()) throw new IllegalStateException("화면을 닫으면 스크립트가 놓은 표시물도 닫혀야 한다");
                next(0);
            }
            case END -> {
                close(mc);
                result = "ui display ok (classic, oit, server, script)";
                next(20);
            }
            default -> {
                if (mc.level != null || mc.getSingleplayerServer() != null) return null;
                try (LevelStorageSource.LevelStorageAccess made = mc.getLevelSource().createAccess(levelId)) { made.deleteLevel(); }
                if (failure != null) throw new IllegalStateException(failure);
                return result;
            }
        }
        return null;
    }

    /** 읽은 색이 기대와 같은가. 가까워도 안개가 1/255 쯤 섞이므로(바닐라 글자도 같다) 4 까지는 같게 본다. */
    private static boolean close(String got, int... want) {
        String[] parts = got.split(" ");
        for (int i = 0; i < want.length; i++) {
            int p = Integer.parseInt(parts[i], 16);
            for (int s = 0; s <= 16; s += 8) if (Math.abs((p >> s & 0xFF) - (want[i] >> s & 0xFF)) > 4) return false;
        }
        return true;
    }

    /** 네 칸의 색(160x80px). */
    private static String four(String a, String b, String c, String d) {
        return "<screen use=\"none\"><style>panel { width: 80; height: 40; }</style><column anchor=\"top-left\">"
                + "<row><panel style=\"background: " + a + "\"/><panel style=\"background: " + b + "\"/></row>"
                + "<row><panel style=\"background: " + c + "\"/><panel style=\"background: " + d + "\"/></row></column></screen>";
    }

    /** 읽은 색의 각 성분이 기대와 같은 쪽(밝음/어두움)인가. */
    private static boolean hue(String got, int... want) {
        String[] parts = got.split(" ");
        for (int i = 0; i < want.length; i++) {
            int p = Integer.parseInt(parts[i], 16);
            for (int s = 0; s <= 16; s += 8) if ((p >> s & 0xFF) > 0x80 != (want[i] >> s & 0xFF) > 0x80) return false;
        }
        return true;
    }

    private static Path serverFile() { return UiApi.baseDirOrNull().resolve("server-ui/smoke_server_display.uiml"); }

    private static Path file() { return UiApi.baseDirOrNull().resolve("ui/smoke_display.uiml"); }

    private static Path scriptFile() { return UiApi.baseDirOrNull().resolve("ui/smoke_display_script.uiml"); }

    private static void close(Minecraft mc) throws java.io.IOException {
        DisplayManager.clear();
        Files.deleteIfExists(file());
        Files.deleteIfExists(serverFile());
        Files.deleteIfExists(scriptFile());
        System.clearProperty(SCRIPTING);
        if (mc.gui.screen() != null) mc.gui.setScreen(null);
        mc.options.improvedTransparency().set(improvedBefore);
        mc.options.pauseOnLostFocus = pauseBefore;
        mc.disconnectWithSavingScreen();
    }

    private static void next(int ticks) {
        step++;
        wait = ticks;
    }

    private static String hex(NativeImage img, int x, int y) { return String.format("%06x", img.getPixel(x, y) & 0xFFFFFF); }
}
