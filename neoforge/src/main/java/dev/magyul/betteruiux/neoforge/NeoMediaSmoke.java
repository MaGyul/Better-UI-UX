package dev.magyul.betteruiux.neoforge;

import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.layout.LayoutBox;
import dev.magyul.betteruiux.mc26.UiOpener;
import dev.magyul.betteruiux.mc26.render.MediaPlayers;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 개발용 미디어 스모크(NeoForge 에는 클라이언트 GameTest 가 없다): {@code -Dbetteruiux.smoke.media=true} 로 띄우면 타이틀 화면에서
 * {@code <audio controls>}(만든 사인파 WAV)와 {@code <video controls>}(기본 demo.mp4)를 열고, NeoForge 의 {@code SoundInstance.getStream} 경로로
 * 소리가 실제로 나는지, 컨트롤 바 클릭으로 멈추는지, 화면을 닫으면 바로 정리되는지 확인한 뒤 {@code [SMOKE-MEDIA] PASS/FAIL} 을 찍고 끝낸다.
 * 실행: {@code ./gradlew :neoforge:runSmokeMediaClient}.
 */
final class NeoMediaSmoke {
    private static int tick, openedAt = -1, clickedAt = -1, closedAt = -1;
    private static boolean done;

    private NeoMediaSmoke() {}

    static void install(Path baseDir) {
        if (!Boolean.getBoolean("betteruiux.smoke.media")) return;
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            if (done) return;
            Minecraft mc = Minecraft.getInstance();
            tick++;
            try {
                if (openedAt < 0 && mc.gui.screen() instanceof TitleScreen && tick > 20) {
                    write(baseDir);
                    UiOpener.open("smoke_media", baseDir, false);
                    openedAt = tick;
                } else if (openedAt >= 0 && clickedAt < 0 && tick - openedAt > 60) {
                    Map<String, MediaPlayers.Debug> m = byId(mc);
                    System.out.println("[SMOKE-MEDIA] playing " + m.values());
                    MediaPlayers.Debug tone = m.get("tone"), vid = m.get("vid");
                    check(mc, tone != null && tone.state().equals("READY") && tone.playing() && tone.soundActive(), "audio 소리: " + tone);
                    check(mc, vid != null && vid.state().equals("READY") && vid.textureReady(), "video 프레임: " + vid);
                    LayoutBox b = doc(mc).findById("tone");                  // 컨트롤 바의 ▶/❚❚ 버튼을 누른다
                    doc(mc).mousePressed(b.x + 6, b.y + b.h / 2, 0);
                    doc(mc).mouseReleased(b.x + 6, b.y + b.h / 2, 0);
                    clickedAt = tick;
                } else if (clickedAt >= 0 && closedAt < 0 && tick - clickedAt > 10) {
                    MediaPlayers.Debug tone = byId(mc).get("tone");
                    check(mc, tone != null && !tone.playing() && !tone.soundActive(), "컨트롤 바로 멈춤: " + tone);
                    mc.gui.setScreen(null);
                    closedAt = tick;
                } else if (closedAt >= 0 && tick - closedAt > 2) {
                    check(mc, MediaPlayers.activeCount() == 0 && MediaPlayers.soundCount() == 0,
                            "닫으면 정리: 재생기 " + MediaPlayers.activeCount() + ", 소리 " + MediaPlayers.soundCount());
                    System.out.println("[SMOKE-MEDIA] PASS");
                    done = true;
                    mc.stop();
                }
            } catch (Throwable t) {
                fail(mc, t.toString());
            }
        });
    }

    private static void write(Path baseDir) throws IOException {
        Files.createDirectories(baseDir.resolve("ui"));
        Files.createDirectories(baseDir.resolve("images"));
        Files.write(baseDir.resolve("images/smoke_tone.wav"), sineWav(440, 3, 44100));
        Files.writeString(baseDir.resolve("ui/smoke_media.uiml"), """
                <screen>
                  <column anchor="top-left" x="10" y="10" gap="4">
                    <audio id="tone" src="file:smoke_tone.wav" autoplay="" loop="" controls=""/>
                    <video id="vid" src="file:demo.mp4" controls="" width="160" height="90"/>
                  </column>
                </screen>
                """);
    }

    /** 16비트 모노 PCM WAV(진폭 1/8). */
    static byte[] sineWav(double hz, double seconds, int rate) {
        int n = (int) (seconds * rate);
        ByteBuffer b = ByteBuffer.allocate(44 + n * 2).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(36 + n * 2).put("WAVE".getBytes());
        b.put("fmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1).putInt(rate).putInt(rate * 2).putShort((short) 2).putShort((short) 16);
        b.put("data".getBytes()).putInt(n * 2);
        for (int i = 0; i < n; i++) b.putShort((short) Math.round(4096 * Math.sin(2 * Math.PI * hz * i / rate)));
        return b.array();
    }

    private static UiDocument doc(Minecraft mc) { return ((UiScreen) mc.gui.screen()).document(); }

    private static Map<String, MediaPlayers.Debug> byId(Minecraft mc) {
        if (!(mc.gui.screen() instanceof UiScreen)) return Map.of();
        return MediaPlayers.debug(doc(mc)).stream().filter(d -> d.id() != null).collect(Collectors.toMap(MediaPlayers.Debug::id, d -> d, (a, c) -> a));
    }

    private static void check(Minecraft mc, boolean ok, String what) {
        if (!ok) throw new IllegalStateException(what);
    }

    private static void fail(Minecraft mc, String why) {
        System.out.println("[SMOKE-MEDIA] FAIL " + why);
        done = true;
        mc.stop();
    }
}
