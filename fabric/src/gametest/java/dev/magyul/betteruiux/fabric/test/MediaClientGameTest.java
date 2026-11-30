package dev.magyul.betteruiux.fabric.test;

import dev.magyul.betteruiux.core.layout.LayoutBox;
import dev.magyul.betteruiux.core.media.NativeFfmpeg;
import dev.magyul.betteruiux.mc26.UiOpener;
import dev.magyul.betteruiux.mc26.render.ExternalImages;
import dev.magyul.betteruiux.mc26.render.ExternalVideos;
import dev.magyul.betteruiux.mc26.render.MediaPlayers;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 실제 게임에서 {@code <video>}/{@code <audio>} 재생: 요소마다 따로 재생, 소리가 엔진에서 실제로 나는지, 화면을 닫으면 바로 멈추는지,
 * FFmpeg 가 준비되면 webm(VP9 + Opus)도 재생되는지. 실행: {@code ./gradlew :fabric:runClientGameTest}.
 */
@SuppressWarnings("UnstableApiUsage")
public class MediaClientGameTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("better_uiux-test");
    private Path base;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        base = FabricLoader.getInstance().getConfigDir().resolve("better-uiux");
        writeFixtures();
        perElementPlaybackAndSound(ctx);
        closingStopsSoundAtOnce(ctx);
        loopTurnedOnWhilePlaying(ctx);
        playbackRate(ctx);
        loopToggleOnLongTrack(ctx);
        decodesAtTheDrawnSize(ctx);
        slotsGoToPlayingLargeVideos(ctx);
        seekStormKeepsDecodersBounded(ctx);
        controlsAndPoster(ctx);
        seekBackShowsNewFrames(ctx);
        failingDecodeBacksOff(ctx);
        undrawnDocIsTrackedAgain(ctx);
        scriptApi(ctx);
        packRelativeMedia(ctx);
        scriptMediaAddresses(ctx);
        finishedSoundsFreeSlots(ctx);
        externalVideoRetryAndResize(ctx);
        externalCachesKeepDrawn(ctx);
        evictedDecodersStillCount(ctx);
        scrolledOutImagesKeepSize(ctx);
        remoteImageRetry(ctx);
        remoteRetryTimers(ctx);
        webmWithFfmpeg(ctx);
        builtinDemo(ctx);
        finishedSoundsFreeSlotsWhilePaused(ctx);
    }

    /** 기본 제공 데모(/uiux open video): 예전 무음 영상, 소리 있는 mp4(poster), webm, {@code <audio controls>} ogg 가 모두 열린다. */
    private void builtinDemo(ClientGameTestContext ctx) {
        open(ctx, "video");
        ctx.waitFor(mc -> MediaPlayers.debug(doc(mc)).size() == 4 && MediaPlayers.debug(doc(mc)).stream().noneMatch(d -> d.state().equals("LOADING")), 400);
        ctx.waitTicks(10);
        List<MediaPlayers.Debug> all = ctx.computeOnClient(mc -> MediaPlayers.debug(doc(mc)));
        LOG.info("[gt-media] demo: {}", all);
        boolean ffmpeg = ctx.computeOnClient(mc -> NativeFfmpeg.available());
        check(all.stream().filter(d -> d.state().equals("READY")).count() == (ffmpeg ? 4 : 3), "데모의 재생기가 열림(FFmpeg " + ffmpeg + "): " + all);
        check(all.stream().filter(MediaPlayers.Debug::playing).count() == (ffmpeg ? 2 : 1), "자동 재생은 예전 영상과 webm 뿐: " + all);
        check(ctx.computeOnClient(mc -> MediaPlayers.soundCount()) == (ffmpeg ? 1 : 0), "소리는 webm 만(예전 영상은 음소거): " + all);
        check(ctx.computeOnClient(mc -> doc(mc).warnings()).isEmpty(), "경고 없음: " + ctx.computeOnClient(mc -> doc(mc).warnings()));
        ctx.takeScreenshot("media-3-demo");
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> MediaPlayers.soundCount()) == 0, "닫으면 소리 0");
    }

    /**
     * 스크립트(GraalJS)의 HTMLMediaElement API: canplay 에서 play(), 첫 timeupdate 에서 currentTime 이동, seeked 에서 pause().
     * 받은 이벤트를 라벨에 적어 두고, 재생기 상태와 함께 확인한다.
     */
    private void scriptApi(ClientGameTestContext ctx) {
        open(ctx, "gt_media_script");
        try {
            ctx.waitFor(mc -> doc(mc).query("#log").text().contains("pause"), 200);
        } catch (AssertionError e) {
            LOG.error("[gt-media] script timeout: log='{}' players={} warnings={}", ctx.computeOnClient(mc -> doc(mc).query("#log").text()),
                    ctx.computeOnClient(mc -> MediaPlayers.debug(doc(mc))), ctx.computeOnClient(mc -> doc(mc).warnings()));
            throw e;
        }
        String log = ctx.computeOnClient(mc -> doc(mc).query("#log").text());
        LOG.info("[gt-media] script events: {}", log);
        check(log.matches("init:[0-9],loadedmetadata,canplay,dur=3,play,timeupdate.*"), "이벤트 순서와 duration(초)(init 전에 열렸어도): " + log);
        check(log.contains("seeked") && log.indexOf("seeked") < log.indexOf("pause"), "seeked 뒤 pause: " + log);
        MediaPlayers.Debug d = ctx.computeOnClient(MediaClientGameTest::byId).get("s");
        check(!d.playing() && !d.soundActive(), "스크립트 pause() 로 멈춤: " + d);
        check(d.positionMs() >= 1900 && d.positionMs() <= 2300, "currentTime = 2 로 이동: " + d.positionMs());
        String muted = ctx.computeOnClient(mc -> doc(mc).query("#s").attr("muted"));
        check("true".equals(muted), "el.muted = true 가 속성으로: " + muted);
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(2);
    }

    private static final String PACK = "packs:gt_media";

    /**
     * code-issues 8.7-1: UI 팩 본 문서의 상대 {@code <audio src>} 가 재생되고, {@code <video src poster>} 는 재생기를 한 번만 만들어(전에는 250ms 마다
     * 다시 만들었다) 팩의 poster 를 그린다. 전에는 요소 찾기가 날것의 경로를 넘겨 소리는 "지원하지 않는 주소" 로 실패했다.
     * include 로 들어온 조각의 {@code <video poster>} 는 그 조각 기준이다. 재생기를 다시 만들었는지는 재생기 key({@code media:<번호>})로 본다
     * (멈춘 {@code <video>} 는 재생 위치로 알 수 없고, 다시 만들어도 옛것을 먼저 놓아 재생기 수는 그대로다).
     */
    private void packRelativeMedia(ClientGameTestContext ctx) {
        openPack(ctx, PACK + "/screens/index");
        ctx.waitFor(mc -> byId(mc).size() == 3 && byId(mc).values().stream().noneMatch(d -> d.state().equals("LOADING")), 400);
        Map<String, String> keys = ctx.computeOnClient(mc -> keys(mc));
        ctx.waitTicks(20);                                             // 요소 찾기(250ms)가 네 번 돌아도 그대로인지
        Map<String, MediaPlayers.Debug> m = ctx.computeOnClient(MediaClientGameTest::byId);
        LOG.info("[gt-media] pack: {}", m.values());
        check(m.get("pa").state().equals("READY") && m.get("pa").playing() && m.get("pa").soundActive(), "팩 상대 <audio src> 가 재생된다: " + m.get("pa"));
        check(m.get("pv").state().equals("READY") && !m.get("pv").playing(), "팩 상대 <video src> 가 열린 채 멈춰 있다: " + m.get("pv"));
        check(m.get("iv").state().equals("READY") && !m.get("iv").playing(), "조각의 <video src> 도 열린다: " + m.get("iv"));
        check(ctx.computeOnClient(mc -> keys(mc)).equals(keys), "요소 찾기가 돌아도 재생기를 다시 만들지 않는다: " + keys + " → " + ctx.computeOnClient(mc -> keys(mc)));
        List<String> tex = ctx.computeOnClient(mc -> textures(mc));
        check(tex.contains("uipack://packs/gt_media/media/poster.png"), "팩 상대 poster 를 팩 파일로 그린다: " + tex);
        check(tex.contains("uipack://packs/gt_media/parts/thumb.png"), "조각의 poster 는 그 조각 기준: " + tex);
        long before = ctx.computeOnClient(mc -> byId(mc).get("pa").positionMs());
        ctx.waitTicks(10);
        long after = ctx.computeOnClient(mc -> byId(mc).get("pa").positionMs());
        check(after > before && ctx.computeOnClient(mc -> MediaPlayers.activeCount()) == 3, "재생기를 다시 만들지 않고 이어서 재생: " + before + " → " + after);
        check(ctx.computeOnClient(mc -> keys(mc)).equals(keys), "그린 뒤에도 같은 재생기: " + keys + " → " + ctx.computeOnClient(mc -> keys(mc)));
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> MediaPlayers.soundCount()) == 0, "닫으면 소리 0");
    }

    /**
     * code-issues 2.1(D3): 스크립트가 미디어 주소를 바꾼다. 팩 상대 경로는 재생되고, https 는 SecurityError, {@code file:} 은 내 화면에서는 되지만
     * 서버가 연 화면에서는 SecurityError 다.
     */
    private void scriptMediaAddresses(ClientGameTestContext ctx) {
        openPack(ctx, PACK + "/script");
        String log = waitLog(ctx);
        LOG.info("[gt-media] script addresses: {}", log);
        check(log.equals("rel=ok,https=SecurityError,poster=ok,file=ok"), "내 화면의 스크립트: " + log);
        ctx.waitFor(mc -> byId(mc).containsKey("s") && byId(mc).get("s").playing() && byId(mc).get("s").soundActive(), 400);
        check(ctx.computeOnClient(mc -> doc(mc).query("#s").attr("src")).equals("media/gt_tone.ogg"), "거절한 https 는 src 를 바꾸지 않는다");
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(2);

        ctx.runOnClient(mc -> {                                       // 서버가 연 화면처럼(ClientSync.open 과 같은 방식)
            String id = PACK + "/script";
            dev.magyul.betteruiux.core.doc.source.UiLocation loc = dev.magyul.betteruiux.core.doc.source.UiPacks.locate(id);
            var metrics = new dev.magyul.betteruiux.mc26.render.McTextMetrics(mc.font);
            try {
                var d = dev.magyul.betteruiux.core.doc.UiDocumentLoader.load(loc, metrics);
                d.markServerUi();
                mc.gui.setScreen(new UiScreen(net.minecraft.network.chat.Component.literal(id), id, loc, base, metrics, d, null,
                        new UiScreen.Options(true, false, false, true, List.of(), true)));
            } catch (IOException | dev.magyul.betteruiux.core.xml.UiParseException e) {
                throw new AssertionError(e);
            }
        });
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.isServerUi());
        log = waitLog(ctx);
        LOG.info("[gt-media] server-UI script addresses: {}", log);
        check(log.equals("rel=ok,https=SecurityError,poster=ok,file=SecurityError"), "서버 화면의 스크립트는 팩 상대만: " + log);
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(2);
    }

    /**
     * code-issues 8.7-2: 한 번 재생하고 끝나는 {@code <audio>} 4개가 끝까지 돌면 전역 소리 칸(4개)을 돌려줘, 다섯째가 소리를 낸다.
     * 전에는 끝난 소리가 칸을 계속 차지해 다섯째(그리고 다른 모든 문서의 소리)가 나지 않았다.
     */
    private void finishedSoundsFreeSlots(ClientGameTestContext ctx) {
        oneShots(ctx, "gt_media_oneshots", false);
    }

    /**
     * code-issues 8.7-2(F5i), 게임이 멈춘 동안: 멈춘 게임에서 엔진은 MUSIC 말고는 끝난 채널을 치우지 않아, 끝까지 난 UI 소리도 활성으로 남는다.
     * 그래도 스트림을 다 읽고 미리 채운 버퍼만큼 지나면 칸을 돌려줘, 기다리던 다섯째가 소리를 낸다(전에는 일시정지를 풀 때까지 모든 문서가 조용했다).
     * 시계가 끝난 바로 그때는 아직 칸을 쥐고 있다(끝나자마자 멈추면 마지막 버퍼가 잘린다).
     */
    private void finishedSoundsFreeSlotsWhilePaused(ClientGameTestContext ctx) {
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            oneShots(ctx, "gt_media_oneshots_pause", true);
            gamePauseHoldsTheCategory(ctx);
        }
    }

    /**
     * code-issues 8.7-6: 탐색을 몰아 하면 탐색마다 소리를 다시 열었다. 전에는 상한 없는 풀에서 모두 열고 취소된 것도 닫지 않았다.
     * 이제 열기는 두 스레드로 줄 서고, 취소된 것은 열지 않거나 바로 닫는다. 닫은 뒤에는 열린 해독기가 남지 않는다.
     */
    private void seekStormKeepsDecodersBounded(ClientGameTestContext ctx) {
        open(ctx, "gt_media_rate");
        ctx.waitFor(mc -> byId(mc).containsKey("pr") && byId(mc).get("pr").soundActive(), 400);
        ctx.runOnClient(mc -> {
            var d = doc(mc);
            var node = d.query("#pr").node();
            for (int i = 0; i < 40; i++) d.mediaHost().control(node, "seek", 1000.0 * (i + 1));
        });
        ctx.waitTicks(60);
        int open = dev.magyul.betteruiux.mc26.render.MediaSoundInstance.openDecoders();
        MediaPlayers.Debug d = ctx.computeOnClient(MediaClientGameTest::byId).get("pr");
        LOG.info("[gt-media] seek storm: open decoders={} {}", open, d);
        check(open <= 2, "탐색 40번 뒤 열린 소리 해독기는 지금 것(과 닫히는 하나)뿐이어야 한다: " + open);
        check(d.soundActive() && Math.abs(d.positionMs() - 40_000 - 3_000) < 3_000, "마지막 탐색 위치(40초)에서 소리가 나야 한다: " + d);
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        for (int i = 0; i < 100 && dev.magyul.betteruiux.mc26.render.MediaSoundInstance.openDecoders() > 0; i++) ctx.waitTick();
        check(dev.magyul.betteruiux.mc26.render.MediaSoundInstance.openDecoders() == 0, "화면을 닫으면 소리 해독기가 남지 않아야 한다");
    }

    /**
     * code-issues 8.7-8: 게임이 일시 정지하면 엔진은 음악·UI 말고는 소리를 멈춘다. 그 범주(ambient)의 재생기는 시계도 세워 소리와 어긋나지 않고,
     * 재생 상태는 그대로다. 멈춘 동안 바꾼 볼륨은 엔진 틱 없이도 소리 객체에 바로 들어간다. UI 범주는 계속 간다.
     */
    private void gamePauseHoldsTheCategory(ClientGameTestContext ctx) {
        open(ctx, "gt_media_ambient");                                          // pause="false" 로 열어 두 소리가 나게 한 뒤 게임을 멈춘다
        ctx.waitFor(mc -> !mc.isPaused() && byId(mc).containsKey("am") && byId(mc).get("am").soundActive()
                && byId(mc).containsKey("ui") && byId(mc).get("ui").soundActive(), 400);
        int starts = ctx.computeOnClient(mc -> byId(mc).get("am").soundStarts());
        ctx.runOnClient(mc -> doc(mc).query("screen").setAttr("pause", "true"));
        ctx.waitFor(mc -> mc.isPaused(), 100);
        ctx.waitTicks(3);
        long a0 = ctx.computeOnClient(mc -> byId(mc).get("am").positionMs()), u0 = ctx.computeOnClient(mc -> byId(mc).get("ui").positionMs());
        ctx.waitTicks(30);
        MediaPlayers.Debug am = ctx.computeOnClient(MediaClientGameTest::byId).get("am"), ui = ctx.computeOnClient(MediaClientGameTest::byId).get("ui");
        LOG.info("[gt-media] paused: ambient {} -> {}, ui {} -> {}", a0, am.positionMs(), u0, ui.positionMs());
        check(am.playing() && Math.abs(am.positionMs() - a0) < 100, "일시 정지 동안 ambient 재생기의 시계는 서야 한다(재생 상태는 그대로): " + a0 + " -> " + am);
        check(ui.positionMs() - u0 > 1000, "UI 범주는 일시 정지에도 계속 가야 한다: " + u0 + " -> " + ui.positionMs());
        ctx.runOnClient(mc -> doc(mc).query("#ui").setAttr("volume", "0.2"));
        ctx.waitTicks(10);                                                      // 속성은 250ms 마다 재생기에 들어간다
        float vol = ctx.computeOnClient(mc -> MediaPlayers.soundVolume(doc(mc), "ui"));
        check(Math.abs(vol - 0.2f) < 0.01f, "일시 정지 중 바꾼 볼륨이 바로 소리에 들어가야 한다: " + vol);
        ctx.runOnClient(mc -> doc(mc).query("screen").setAttr("pause", "false"));
        ctx.waitFor(mc -> !mc.isPaused(), 100);
        ctx.waitTicks(30);
        am = ctx.computeOnClient(MediaClientGameTest::byId).get("am");
        check(am.positionMs() - a0 > 1000 && am.soundActive() && am.soundStarts() == starts,
                "다시 움직이면 멈춘 곳부터 이어 가고, 엔진이 이어 내는 소리를 다시 만들지 않는다: " + a0 + " -> " + am);
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(2);
    }

    /**
     * 한 번 재생하는 o1..o4 가 칸 4개를 쥔 동안 ▶ 로 시작한 o5(반복)는 재생 중이지만 소리가 없다. 넷이 끝나면 o5 가 다시 누르지 않아도 스스로 칸을 얻는다.
     * {@code paused}: 문서가 게임을 멈추는 화면이다(멈췄는지 확인하고, 시계가 끝난 때 넷이 아직 칸을 쥐고 엔진에서 활성인지도 본다).
     */
    private void oneShots(ClientGameTestContext ctx, String id, boolean paused) {
        check(ctx.computeOnClient(mc -> MediaPlayers.soundCount()) == 0, "시작 전 소리 0");
        open(ctx, id);
        if (paused) ctx.waitFor(mc -> mc.isPaused(), 100);
        ctx.waitFor(mc -> byId(mc).size() == 5 && byId(mc).values().stream().allMatch(d -> d.state().equals("READY")), 400);
        ctx.waitFor(mc -> MediaPlayers.soundCount() == 4, 100);
        check(!ctx.computeOnClient(MediaClientGameTest::byId).get("o5").playing(), "다섯째는 멈춘 채 열린다");
        clickPlay(ctx, "o5");                                         // ▶: 칸이 없으니 소리 없이 재생
        ctx.waitFor(mc -> byId(mc).get("o5").playing(), 100);
        ctx.waitTicks(5);
        Map<String, MediaPlayers.Debug> m = ctx.computeOnClient(MediaClientGameTest::byId);
        check(m.get("o5").playing() && !m.get("o5").soundActive() && ctx.computeOnClient(mc -> MediaPlayers.soundCount()) == 4,
                "칸 4개가 찬 동안 다섯째는 소리 없이 재생: " + m.get("o5"));
        ctx.waitFor(mc -> byId(mc).entrySet().stream().filter(e -> !e.getKey().equals("o5")).noneMatch(e -> e.getValue().playing()), 200);   // 3초짜리 넷이 끝남
        if (paused) {
            Map<String, MediaPlayers.Debug> end = ctx.computeOnClient(MediaClientGameTest::byId);
            int sounds = ctx.computeOnClient(mc -> MediaPlayers.soundCount());
            check(sounds == 4 && end.entrySet().stream().filter(e -> !e.getKey().equals("o5")).allMatch(e -> e.getValue().soundActive())
                    && !end.get("o5").soundActive(), "시계가 끝난 때는 아직 칸을 쥔다(마지막 버퍼를 자르지 않는다): sounds=" + sounds + " " + end.values());
        }
        // 넷은 서로 다른 프레임에 시작해 칸도 따로 돌려준다. o5 는 매 프레임 칸을 찾다가 처음 비는 칸을 바로 쥐므로(엔진 play 는 즉시 활성),
        // o5 가 소리를 내기 시작한 때는 나머지 셋이 아직 칸을 쥐고 있을 수 있다: 셋도 돌려줄 때까지 기다린다(끝난 소리가 칸을 쥐고 있으면 여기서 실패)
        try {
            ctx.waitFor(mc -> byId(mc).get("o5").soundActive(), 300);   // 엔진이 마지막 버퍼까지 들려준 뒤, 다섯째가 스스로
            ctx.waitFor(mc -> MediaPlayers.soundCount() == 1, 300);     // 나머지 셋도 칸을 돌려줘 다섯째만 소리 칸을 쓴다
        } catch (AssertionError e) {
            LOG.error("[gt-media] one-shots: sounds={} players={}", ctx.computeOnClient(mc -> MediaPlayers.soundCount()), ctx.computeOnClient(MediaClientGameTest::byId).values());
            throw e;
        }
        check(ctx.computeOnClient(mc -> byId(mc).get("o5").soundActive()), "다섯째는 계속 소리를 낸다");
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> MediaPlayers.soundCount()) == 0, "닫으면 소리 0");
    }

    /**
     * code-issues 8.7-9, 8.7-4: 요소가 아닌 영상({@code <image src="x.mp4">}, 배경 영상과 같은 {@link ExternalVideos})이 처음에 없던 파일이면 실패하지만,
     * 그리는 동안 파일이 생기면 다시 열린다(전에는 매 프레임 그려 실패 항목을 다시 시도하지 않았다). 쉬었다가 크기가 다른 파일로 다시 열면
     * 텍스처를 그 크기로 다시 만든다(전에는 처음 크기의 텍스처에 써서 그림이 비틀리거나, 더 작으면 프레임마다 ArrayIndexOutOfBounds).
     */
    private void externalVideoRetryAndResize(ClientGameTestContext ctx) {
        String src = "file:gt_late.mp4";
        Path late = base.resolve("images/gt_late.mp4");
        try {
            Files.deleteIfExists(late);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        open(ctx, "gt_media_bgvideo");
        ctx.waitFor(mc -> ExternalVideos.debug(src) != null && ExternalVideos.debug(src).state().equals("FAILED"), 200);
        copyWithRetry(ctx, "/assets/better_uiux/images/demo.mp4", late);   // 192x108
        try {
            ctx.waitFor(mc -> ExternalVideos.debug(src).uploaded(), 400);   // 다시 시도(5초) + 열기
        } catch (AssertionError e) {
            LOG.error("[gt-media] background video retry: {}", (Object) ctx.computeOnClient(mc -> ExternalVideos.debug(src)));
            throw e;
        }
        ExternalVideos.Debug d = ctx.computeOnClient(mc -> ExternalVideos.debug(src));
        check(d.state().equals("READY") && d.texW() == 192 && d.texH() == 108, "그리는 동안 생긴 파일을 다시 연다: " + d);

        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitFor(mc -> !ExternalVideos.debug(src).running(), 200);    // 2.5초 그리지 않으면 해독을 쉰다
        copyWithRetry(ctx, "/gt-media/gt_av.mp4", late);                  // 160x90(더 작다)
        open(ctx, "gt_media_bgvideo");
        try {
            ctx.waitFor(mc -> ExternalVideos.debug(src).texW() == 160, 200);
        } catch (AssertionError e) {
            LOG.error("[gt-media] background video resize: {}", (Object) ctx.computeOnClient(mc -> ExternalVideos.debug(src)));
            throw e;
        }
        ctx.waitTicks(10);
        d = ctx.computeOnClient(mc -> ExternalVideos.debug(src));
        check(d.state().equals("READY") && d.texW() == 160 && d.texH() == 90 && d.uploaded(), "다시 열면 프레임 크기로 텍스처를 다시 만든다: " + d);
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(2);
    }

    /**
     * code-issues 8.7-10: 한 화면이 캐시 상한보다 많이 그려도(영상 7개 &gt; 6, 이미지 36개 &gt; 32) 그 프레임에 그린 항목은 쫓아내지 않아,
     * 쫓아내기·다시 열기가 반복되지 않는다. 해독 스레드는 쫓겨난 항목 것까지 전역으로 세어 상한(3)을 넘지 않는다. 화면을 닫으면 상한으로 줄어든다.
     */
    private void externalCachesKeepDrawn(ClientGameTestContext ctx) {
        open(ctx, "gt_media_manyvideos");
        ctx.waitTicks(40);
        int created = ctx.computeOnClient(mc -> ExternalVideos.createdCount());
        int threads = ctx.computeOnClient(mc -> ExternalVideos.decoderThreads());
        ctx.waitTicks(40);
        int created2 = ctx.computeOnClient(mc -> ExternalVideos.createdCount());
        int threads2 = ctx.computeOnClient(mc -> ExternalVideos.decoderThreads());
        int cached = ctx.computeOnClient(mc -> ExternalVideos.cachedCount());
        LOG.info("[gt-media] many videos: created {} → {}, threads {} / {}, cached {}", created, created2, threads, threads2, cached);
        check(created2 == created, "그리는 영상을 쫓아냈다 다시 만들지 않는다: " + created + " → " + created2);
        check(cached >= 7, "그 프레임에 그린 영상 7개를 모두 둔다: " + cached);
        check(threads <= 3 && threads2 <= 3, "해독 스레드는 3개까지: " + threads + ", " + threads2);
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> ExternalVideos.cachedCount()) <= 6, "닫으면 상한(6)으로 줄어든다");
        ctx.waitFor(mc -> ExternalVideos.decoderThreads() == 0, 200);

        open(ctx, "gt_media_manyimages");
        ctx.waitTicks(40);
        int loads = ctx.computeOnClient(mc -> ExternalImages.loadCount());
        ctx.waitTicks(40);
        int loads2 = ctx.computeOnClient(mc -> ExternalImages.loadCount());
        int images = ctx.computeOnClient(mc -> ExternalImages.cachedCount());
        LOG.info("[gt-media] many images: loads {} → {}, cached {}", loads, loads2, images);
        check(loads2 == loads, "그리는 이미지를 쫓아냈다 다시 해독하지 않는다: " + loads + " → " + loads2);
        check(images >= 36, "그 프레임에 그린 이미지 36개를 모두 둔다: " + images);
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> ExternalImages.cachedCount()) <= 32, "닫으면 상한(32)으로 줄어든다");
    }

    /**
     * code-issues 8.7-10 (F5j): 영상 3개를 재생하다 곧바로 다른 영상 6개 화면으로 바꾸면 앞의 3개가 쫓겨나지만, 그 해독 스레드는 끝날 때까지 세어
     * 전체가 3개를 넘지 않는다(캐시에 남은 것만 세면 쫓겨난 스레드가 끝나기 전에 새 영상 3개를 더 연다). 처음에 상한 때문에 열지 못한 새 영상은
     * 자리가 나면 그리는 동안 열린다.
     */
    private void evictedDecodersStillCount(ClientGameTestContext ctx) {
        ctx.waitFor(mc -> ExternalVideos.decoderThreads() == 0, 200);
        open(ctx, "gt_media_threevideos");
        try {
            ctx.waitFor(mc -> uploadedVideos("gt_a", 3) == 3, 400);
        } catch (AssertionError e) {
            LOG.error("[gt-media] three videos: {}", (Object) ctx.computeOnClient(mc -> videoDebug("gt_a", 3)));
            throw e;
        }
        var max = new java.util.concurrent.atomic.AtomicInteger();
        var done = new java.util.concurrent.atomic.AtomicBoolean();
        Thread sampler = new Thread(() -> {                              // 틱 사이의 짧은 겹침도 보도록 따로 계속 센다
            while (!done.get()) {
                max.accumulateAndGet(ExternalVideos.decoderThreads(), Math::max);
                Thread.onSpinWait();
            }
        }, "gt-media-decoder-sampler");
        sampler.setDaemon(true);
        sampler.start();
        try {
            open(ctx, "gt_media_sixvideos");
            ctx.waitFor(mc -> uploadedVideos("gt_b", 6) >= 3, 400);
        } catch (AssertionError e) {
            LOG.error("[gt-media] six videos: {}", (Object) ctx.computeOnClient(mc -> videoDebug("gt_b", 6)));
            throw e;
        } finally {
            done.set(true);
            try {
                sampler.join(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        LOG.info("[gt-media] evicted decoders: max threads {}, six {}", max.get(), ctx.computeOnClient(mc -> videoDebug("gt_b", 6)));
        check(ctx.computeOnClient(mc -> videoDebug("gt_a", 3)).stream().allMatch(java.util.Objects::isNull), "앞 화면의 영상 3개를 쫓아냈다");
        check(max.get() <= 3, "쫓겨난 항목의 해독 스레드도 세어 3개를 넘지 않는다: " + max.get());
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitFor(mc -> ExternalVideos.decoderThreads() == 0, 200);
    }

    private static int uploadedVideos(String prefix, int n) {
        return (int) videoDebug(prefix, n).stream().filter(d -> d != null && d.uploaded()).count();
    }

    private static List<ExternalVideos.Debug> videoDebug(String prefix, int n) {
        List<ExternalVideos.Debug> out = new java.util.ArrayList<>();
        for (int i = 1; i <= n; i++) out.add(ExternalVideos.debug("file:" + prefix + i + ".mp4"));
        return out;
    }

    /**
     * code-issues 8.7-10 (F5j): 스크롤 밖에서 잘려 그리지 않는 이미지도 배치는 다시 배치할 때마다 크기를 묻는다. 상한(32)을 넘어 쫓아낸 이미지는
     * 기억해 둔 크기로 답해, 다시 배치해도 다시 해독하지 않는다(전에는 크기를 물으면 항목을 다시 만들어 해독 → 다시 배치 → 쫓아냄이 반복됐다).
     */
    private void scrolledOutImagesKeepSize(ClientGameTestContext ctx) {
        open(ctx, "gt_media_scrollimages");
        ctx.waitTicks(60);
        int loads = ctx.computeOnClient(mc -> ExternalImages.loadCount());
        for (int i = 0; i < 10; i++) {
            ctx.runOnClient(mc -> doc(mc).requestRelayout());
            ctx.waitTicks(4);
        }
        int loads2 = ctx.computeOnClient(mc -> ExternalImages.loadCount());
        int cached = ctx.computeOnClient(mc -> ExternalImages.cachedCount());
        String sizes = ctx.computeOnClient(mc -> {                     // 40개 모두(쫓아낸 것 포함)
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 40; i++) {
                int[] s = ExternalImages.size("file:gt_scroll/s" + i + ".png", null);
                if (s == null || s[0] != 4 || s[1] != 4) sb.append(i).append('=').append(s == null ? "null" : s[0] + "x" + s[1]).append(' ');
            }
            return sb.toString();
        });
        int loads3 = ctx.computeOnClient(mc -> ExternalImages.loadCount());
        LOG.info("[gt-media] scrolled-out images: loads {} → {} → {}, cached {}", loads, loads2, loads3, cached);
        check(cached <= 32, "그리지 않는 이미지는 상한(32)까지 쫓아낸다: " + cached);
        check(loads2 == loads, "다시 배치해도 쫓아낸 이미지를 다시 해독하지 않는다: " + loads + " → " + loads2);
        check(sizes.isEmpty() && loads3 == loads2, "쫓아낸 이미지도 크기를 안다: [" + sizes + "], loads " + loads2 + " → " + loads3);
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(2);
    }

    /**
     * code-issues 8.7-9: 실패한 https 이미지는 {@code [media] remote} 가 바뀌면 다시 받는다(전에는 stamp 가 늘 0 이라 다시 받지 않았다).
     * 네트워크 없이 확인하려고 {@code localhost} 를 쓴다: {@code off} 면 "꺼져 있음", 기본({@code pinned})이면 주소 검사에서 다른 까닭으로 실패한다.
     */
    private void remoteImageRetry(ClientGameTestContext ctx) {
        String src = "https://localhost/gt_remote.png";
        String sep = System.lineSeparator();
        try {
            Files.writeString(base.resolve("config.toml"), "[scripting]" + sep + "enabled = true" + sep + "[media]" + sep + "remote = \"off\"" + sep);
            open(ctx, "gt_media_remoteimg");
            ctx.waitFor(mc -> ExternalImages.failure(src) != null, 200);
            String off = ctx.computeOnClient(mc -> ExternalImages.failure(src));
            LOG.info("[gt-media] remote off: {}", off);
            Files.writeString(base.resolve("config.toml"), "[scripting]" + sep + "enabled = true" + sep);
            try {
                ctx.waitFor(mc -> ExternalImages.failure(src) != null && !ExternalImages.failure(src).equals(off), 200);
            } catch (AssertionError e) {
                LOG.error("[gt-media] remote retry: still '{}'", (Object) ctx.computeOnClient(mc -> ExternalImages.failure(src)));
                throw e;
            }
            LOG.info("[gt-media] remote pinned: {}", (Object) ctx.computeOnClient(mc -> ExternalImages.failure(src)));
        } catch (IOException e) {
            throw new AssertionError(e);
        } finally {
            try {
                Files.writeString(base.resolve("config.toml"), "[scripting]" + sep + "enabled = true" + sep);
            } catch (IOException ignored) {
                // 위에서 이미 실패했다
            }
        }
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(2);
    }

    /**
     * code-issues 8.7-9 (F5j): 실패한 https 이미지는 30초마다 다시 받는다. 실패한 https 영상은 다시 열 때마다 파일을 다시 받으므로 로컬 파일처럼
     * 5초마다가 아니라 30초부터(그 뒤로 두 배씩) 다시 연다. 네트워크 없이 확인하려고 기본({@code pinned})에서 주소 검사로 실패하는 {@code localhost} 를 쓴다.
     */
    private void remoteRetryTimers(ClientGameTestContext ctx) {
        String video = "https://localhost/gt_retry.mp4", image = "https://localhost/gt_retry.png";
        open(ctx, "gt_media_remoteretry");
        try {
            ctx.waitFor(mc -> ExternalVideos.debug(video) != null && ExternalVideos.debug(video).state().equals("FAILED")
                    && ExternalImages.failure(image) != null, 200);
        } catch (AssertionError e) {
            LOG.error("[gt-media] remote retry: video {}, image {}", ctx.computeOnClient(mc -> ExternalVideos.debug(video)),
                    ctx.computeOnClient(mc -> ExternalImages.failure(image)));
            throw e;
        }
        long t0 = System.currentTimeMillis();
        int loads = ctx.computeOnClient(mc -> ExternalImages.loadCount());
        check(ctx.computeOnClient(mc -> ExternalVideos.debug(video)).failures() == 1, "https 영상이 한 번 실패했다");
        ctx.waitTicks(160);                                              // 8초: 로컬 파일이면 벌써 다시 열었다
        ExternalVideos.Debug early = ctx.computeOnClient(mc -> ExternalVideos.debug(video));
        check(early.failures() == 1, "https 영상은 5초마다 다시 받지 않는다: " + early);
        check(ctx.computeOnClient(mc -> ExternalImages.loadCount()) == loads, "https 이미지도 30초 전에는 다시 받지 않는다");
        try {
            ctx.waitFor(mc -> ExternalImages.loadCount() > loads && ExternalVideos.debug(video).failures() >= 2, 1000);
        } catch (AssertionError e) {
            LOG.error("[gt-media] remote retry timer: video {}, loads {} → {}", ctx.computeOnClient(mc -> ExternalVideos.debug(video)), loads,
                    ctx.computeOnClient(mc -> ExternalImages.loadCount()));
            throw e;
        }
        long waited = System.currentTimeMillis() - t0;
        ExternalVideos.Debug later = ctx.computeOnClient(mc -> ExternalVideos.debug(video));
        LOG.info("[gt-media] remote retry timers: {} ms, video {}", waited, later);
        check(waited >= 25_000 && later.failures() == 2, "30초 뒤에 이미지와 영상을 한 번씩 다시 받는다: " + waited + " ms, " + later);
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(2);
    }

    /** 리소스를 파일로 복사한다. 방금까지 해독기가 열었던 파일이면(Windows 공유 위반) 잠깐 기다렸다 다시 한다. */
    private static void copyWithRetry(ClientGameTestContext ctx, String resource, Path to) {
        for (int i = 0; ; i++) {
            try (InputStream in = MediaClientGameTest.class.getResourceAsStream(resource)) {
                if (in == null) throw new AssertionError("테스트 리소스 없음: " + resource);
                Files.copy(in, to, StandardCopyOption.REPLACE_EXISTING);
                return;
            } catch (IOException e) {
                if (i >= 20) throw new AssertionError("복사하지 못했다: " + to + ": " + e, e);
                ctx.waitTicks(5);
            }
        }
    }

    private static String waitLog(ClientGameTestContext ctx) {
        try {
            ctx.waitFor(mc -> !"-".equals(doc(mc).query("#log").attr("text")), 200);
        } catch (AssertionError e) {
            String warnings = ctx.computeOnClient(mc -> String.valueOf(doc(mc).warnings()));
            LOG.error("[gt-media] script timeout: warnings={}", warnings);
            throw e;
        }
        return ctx.computeOnClient(mc -> doc(mc).query("#log").attr("text"));
    }

    private void openPack(ClientGameTestContext ctx, String id) {
        ctx.runOnClient(mc -> {
            dev.magyul.betteruiux.mc26.UiApi.reloadPacks();
            UiOpener.open(id, base, false);
        });
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.uiId().equals(id));
        ctx.waitTicks(2);
    }

    /** 컨트롤 바: 멈춘 채 열린 {@code <audio controls>} 를 ▶ 로 재생, 진행 바를 눌러 이동. {@code <video poster>} 는 시작 전 poster 만 그린다. */
    private void controlsAndPoster(ClientGameTestContext ctx) {
        open(ctx, "gt_media_controls");
        ctx.waitFor(mc -> byId(mc).size() == 2 && byId(mc).values().stream().allMatch(d -> d.state().equals("READY")), 400);
        ctx.waitTicks(5);
        Map<String, MediaPlayers.Debug> m = ctx.computeOnClient(MediaClientGameTest::byId);
        check(!m.get("bar").playing() && !m.get("bar").soundActive(), "autoplay 없는 audio 는 멈춘 채: " + m.get("bar"));
        check(!m.get("pv").playing(), "autoplay=false 인 video 는 멈춘 채: " + m.get("pv"));
        List<String> before = ctx.computeOnClient(mc -> textures(mc));
        check(before.contains("file:demo.png") && before.stream().noneMatch(t -> t.startsWith("media:")), "시작 전에는 poster 만: " + before);
        ctx.takeScreenshot("media-3-controls-paused");

        clickPlay(ctx, "bar");                                        // ▶
        ctx.waitFor(mc -> byId(mc).get("bar").playing() && byId(mc).get("bar").soundActive(), 100);
        clickTrack(ctx, "bar", 0.75);                                 // 진행 바 3/4 지점(길이 3초)
        ctx.waitTicks(2);
        long pos = ctx.computeOnClient(mc -> byId(mc).get("bar").positionMs());
        check(pos >= 2000 && pos < 3000, "진행 바로 이동: " + pos);
        check(ctx.computeOnClient(mc -> byId(mc).get("bar").soundActive()), "이동 뒤에도 소리");

        ctx.runOnClient(mc -> {                                       // 영상 위를 눌러 재생
            LayoutBox b = doc(mc).findById("pv");
            doc(mc).mousePressed(b.x + b.w / 2, b.y + 10, 0);
            doc(mc).mouseReleased(b.x + b.w / 2, b.y + 10, 0);
        });
        ctx.waitFor(mc -> byId(mc).get("pv").playing() && byId(mc).get("pv").textureReady(), 100);
        ctx.waitTicks(5);
        List<String> after = ctx.computeOnClient(mc -> textures(mc));
        check(after.stream().anyMatch(t -> t.startsWith("media:")) && !after.contains("file:demo.png"), "재생하면 영상(poster 걷힘): " + after);
        ctx.takeScreenshot("media-4-controls-playing");
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> MediaPlayers.soundCount()) == 0, "닫으면 소리 0");
    }

    /**
     * code-issues 8.7-3: 뒤로 탐색하면 바로 새 위치의 프레임이 보인다. 전에는 비운 대기열에 탐색 전 프레임이 늦게 들어가 맨 앞을 막아,
     * 시계가 옛 위치에 닿을 때까지(여기서는 약 2.5초) 그림이 멈췄다.
     */
    private void seekBackShowsNewFrames(ClientGameTestContext ctx) {
        open(ctx, "gt_media_seek");
        ctx.waitFor(mc -> byId(mc).containsKey("sv") && byId(mc).get("sv").framePtsMs() >= 2500, 400);
        MediaPlayers.Debug before = ctx.computeOnClient(MediaClientGameTest::byId).get("sv");
        check(before.framePtsMs() < 4000, "아직 첫 회차(길이 4초): " + before);
        ctx.runOnClient(mc -> doc(mc).mediaHost().control(doc(mc).query("#sv").node(), "seek", 0));
        try {
            ctx.waitFor(mc -> byId(mc).get("sv").framePtsMs() < 1000, 15);
        } catch (AssertionError e) {
            LOG.error("[gt-media] seek back: {}", ctx.computeOnClient(MediaClientGameTest::byId).get("sv"));
            throw e;
        }
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(2);
    }

    /**
     * code-issues 8.7-7: 영상 해독이 실패하면(쉬는 동안 파일이 망가짐) 프레임마다 새 스레드를 띄우지 않고 2초 × 횟수만큼 쉬었다 다시 열며,
     * 세 번 실패하면 FAILED 로 멈춘다. 파일이 바뀌면 다시 열어 재생한다. 실패 횟수는 1초 넘게 해독해야 0 으로 돌아간다
     * (프레임 하나만 내고 늘 터지는 파일이 매번 첫 실패로 세어져 끝없이 다시 열지 않게).
     */
    private void failingDecodeBacksOff(ClientGameTestContext ctx) {
        Path f = base.resolve("images/gt_break.mp4");
        copyWithRetry(ctx, "/gt-media/gt_av.mp4", f);
        open(ctx, "gt_media_break");
        ctx.waitFor(mc -> byId(mc).containsKey("bv") && byId(mc).get("bv").textureReady(), 400);
        byte[] junk = new byte[50_000];
        java.util.Arrays.fill(junk, (byte) 0x5A);
        breakWhileHidden(ctx, f, junk);
        ctx.waitFor(mc -> byId(mc).get("bv").videoFailures() >= 1, 400);
        ctx.waitTicks(20);                                                 // 첫 실패 뒤 2초는 쉰다: 1초 뒤에도 한 번뿐
        MediaPlayers.Debug d = ctx.computeOnClient(MediaClientGameTest::byId).get("bv");
        check(d.videoFailures() == 1 && d.state().equals("READY"), "실패한 뒤 바로 다시 열지 않는다: " + d);
        copyWithRetry(ctx, "/gt-media/gt_av.mp4", f);                      // 쉬는 동안 고치면 다음 시도가 1초 넘게 해독하고 실패 횟수가 0 으로 돌아간다
        try {
            ctx.waitFor(mc -> byId(mc).get("bv").videoFailures() == 0, 400);
        } catch (AssertionError e) {
            LOG.error("[gt-media] recovered video: {}", ctx.computeOnClient(MediaClientGameTest::byId).get("bv"));
            throw e;
        }
        check(ctx.computeOnClient(MediaClientGameTest::byId).get("bv").state().equals("READY"), "다시 해독한다");
        breakWhileHidden(ctx, f, junk);                                    // 다시 망가뜨리면 처음부터 센다: 2초, 4초 쉬고 세 번째에 멈춘다
        ctx.waitFor(mc -> byId(mc).get("bv").videoFailures() >= 1, 400);
        long firstFailMs = System.currentTimeMillis();
        try {
            ctx.waitFor(mc -> byId(mc).get("bv").state().equals("FAILED"), 400);
        } catch (AssertionError e) {
            LOG.error("[gt-media] broken video: {}", ctx.computeOnClient(MediaClientGameTest::byId).get("bv"));
            throw e;
        }
        long backoffMs = System.currentTimeMillis() - firstFailMs;
        d = ctx.computeOnClient(MediaClientGameTest::byId).get("bv");
        check(d.videoFailures() == 3 && d.error() != null, "세 번 실패하고 멈춘다: " + d);
        check(backoffMs >= 5000, "다시 열기 전에 2초 × 횟수만큼 쉰다(첫 실패부터 " + backoffMs + "ms)");
        ctx.waitTicks(60);
        d = ctx.computeOnClient(MediaClientGameTest::byId).get("bv");
        check(d.state().equals("FAILED") && d.videoFailures() == 3, "파일이 그대로면 다시 열지 않는다: " + d);
        copyWithRetry(ctx, "/gt-media/gt_av.mp4", f);
        try {
            ctx.waitFor(mc -> byId(mc).get("bv").state().equals("READY") && byId(mc).get("bv").videoFailures() == 0
                    && byId(mc).get("bv").framePtsMs() >= 0 && byId(mc).get("bv").textureReady(), 400);   // 다시 열면 비우므로 새로 해독한 프레임이다
        } catch (AssertionError e) {
            LOG.error("[gt-media] repaired video: {}", ctx.computeOnClient(MediaClientGameTest::byId).get("bv"));
            throw e;
        }
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(2);
    }

    /**
     * code-issues 2.2: 1.5초 넘게 안 그려져 정리된 문서가 다시 그려지면 재생기를 다시 추적한다(D4: 처음부터 다시 재생).
     * 전에는 추적 밖의 Host 가 재생기를 만들어 {@code playerOf()} 가 null 이고, 화면을 닫아도 소리가 멈추지 않았다.
     */
    private void undrawnDocIsTrackedAgain(ClientGameTestContext ctx) {
        open(ctx, "gt_media_redraw");
        ctx.waitFor(mc -> byId(mc).containsKey("ra") && byId(mc).get("ra").soundActive(), 400);
        String key = ctx.computeOnClient(mc -> keys(mc).get("ra"));
        ctx.runOnClient(mc -> MediaPlayers.tick(System.currentTimeMillis() + 2000));   // 오래 안 그려진 것처럼 정리
        check(ctx.computeOnClient(mc -> MediaPlayers.soundCount()) == 0 && ctx.computeOnClient(MediaClientGameTest::byId).isEmpty(), "정리됨");
        try {
            ctx.waitFor(mc -> byId(mc).containsKey("ra") && byId(mc).get("ra").soundActive(), 400);
        } catch (AssertionError e) {
            LOG.error("[gt-media] redraw: players={} sounds={}", ctx.computeOnClient(MediaClientGameTest::byId), ctx.computeOnClient(mc -> MediaPlayers.soundCount()));
            throw e;
        }
        check(!key.equals(ctx.computeOnClient(mc -> keys(mc).get("ra"))), "새 재생기(처음부터 재생)");
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> MediaPlayers.soundCount()) == 0 && ctx.computeOnClient(mc -> MediaPlayers.activeCount()) == 0, "닫으면 다시 만든 재생기도 멈춘다");
    }

    /** #bv 를 1초 넘게 숨겨 해독 스레드를 끝내고, 파일을 망가뜨린 뒤 다시 보인다(다시 그리면 해독기를 다시 연다: 실패). */
    private static void breakWhileHidden(ClientGameTestContext ctx, Path f, byte[] junk) {
        ctx.runOnClient(mc -> doc(mc).query("#bv").setVisible(false));
        ctx.waitTicks(40);
        writeWithRetry(ctx, f, junk);
        ctx.runOnClient(mc -> doc(mc).query("#bv").setVisible(true));
    }

    /** 파일을 쓴다. 방금까지 해독기가 열었던 파일이면(Windows 공유 위반) 잠깐 기다렸다 다시 한다. */
    private static void writeWithRetry(ClientGameTestContext ctx, Path to, byte[] data) {
        for (int i = 0; ; i++) {
            try {
                Files.write(to, data);
                return;
            } catch (IOException e) {
                if (i >= 20) throw new AssertionError("쓰지 못했다: " + to + ": " + e, e);
                ctx.waitTicks(5);
            }
        }
    }

    private static void clickPlay(ClientGameTestContext ctx, String id) {
        ctx.runOnClient(mc -> {
            LayoutBox b = doc(mc).findById(id);
            int x = b.x + 6, y = b.y + b.h / 2;
            doc(mc).mousePressed(x, y, 0);
            doc(mc).mouseReleased(x, y, 0);
        });
    }

    private static void clickTrack(ClientGameTestContext ctx, String id, double ratio) {
        ctx.runOnClient(mc -> {
            LayoutBox b = doc(mc).findById(id);
            var w = (dev.magyul.betteruiux.core.doc.BuiltinWidgets.MediaControls) b.widget;
            var l = w.layout(new int[] {b.x, b.y, b.w, b.h}, doc(mc).mediaHost().state(doc(mc).query("#" + id).node()));
            int x = l.trackX() + (int) Math.round(l.trackW() * ratio), y = b.y + b.h / 2;
            doc(mc).mousePressed(x, y, 0);
            doc(mc).mouseReleased(x, y, 0);
        });
    }

    /** 문서를 DrawList 로 그려 텍스처 이름들을 모은다. */
    private static List<String> textures(net.minecraft.client.Minecraft mc) {
        dev.magyul.betteruiux.api.DrawList l = new dev.magyul.betteruiux.api.DrawList();
        doc(mc).paint(l, 0, 0);
        return l.commands().stream().filter(c -> c instanceof dev.magyul.betteruiux.api.DrawCommand.DrawTexture)
                .map(c -> ((dev.magyul.betteruiux.api.DrawCommand.DrawTexture) c).texture()).toList();
    }

    /** 같은 파일을 둔 두 영상이 따로 재생되고, 음소거를 끈 쪽과 {@code <audio autoplay>} 만 소리가 난다. */
    private void perElementPlaybackAndSound(ClientGameTestContext ctx) {
        open(ctx, "gt_media");
        ctx.waitFor(mc -> byId(mc).values().stream().allMatch(d -> !d.state().equals("LOADING")) && byId(mc).size() == 3, 400);
        ctx.waitTicks(30);                                             // 1.5초 재생
        Map<String, MediaPlayers.Debug> m = ctx.computeOnClient(MediaClientGameTest::byId);
        LOG.info("[gt-media] {}", m.values());
        MediaPlayers.Debug loud = m.get("loud"), quiet = m.get("quiet"), tone = m.get("tone");
        check(loud != null && quiet != null && tone != null, "재생기 3개: " + m.keySet());
        for (MediaPlayers.Debug d : m.values()) check(d.state().equals("READY"), "열림: " + d);
        check(loud.playing() && quiet.playing() && tone.playing(), "셋 다 자동 재생: " + m.values());
        check(loud.soundActive(), "muted=false 인 영상은 소리가 난다: " + loud);
        check(!quiet.soundActive(), "속성이 없는 영상은 예전처럼 음소거: " + quiet);
        check(tone.soundActive(), "<audio autoplay> 는 소리가 난다: " + tone);
        check(loud.textureReady() && quiet.textureReady(), "영상 프레임이 올라갔다: " + m.values());
        check(loud.positionMs() > 800, "재생 위치가 흐른다: " + loud.positionMs());
        check(ctx.computeOnClient(mc -> MediaPlayers.soundCount()) == 2, "엔진에 넘긴 소리 2개");
        ctx.takeScreenshot("media-1-playing");

        // 일시정지 상태의 위치는 멈춰 있다(스크립트 API 전이라 재생기를 직접은 못 건드리므로, 속성 변경으로 음소거만 확인)
        ctx.runOnClient(mc -> doc(mc).query("#loud").setAttr("muted", "true"));
        ctx.waitTicks(10);
        check(!ctx.computeOnClient(MediaClientGameTest::byId).get("loud").soundActive(), "muted 속성을 켜면 소리가 멈춘다");
        ctx.runOnClient(mc -> doc(mc).query("#loud").setAttr("muted", "false"));
        ctx.waitFor(mc -> byId(mc).get("loud").soundActive(), 100);
    }

    /** 화면을 닫으면 다음 틱 안에 재생기와 소리가 모두 사라진다(2.5초 기다리지 않는다). */
    /**
     * 깨끗한 인스턴스 확인(2026-11-28): 재생 중에 반복을 켜면({@code el.loop = true}) 끝에서 시간은 0 으로 돌아가는데 소리가 다시 나지 않았다.
     * 소리 스트림은 만들 때의 반복 여부로 읽으므로 반복을 바꾸면 지금 위치에서 다시 만든다. 3초짜리 소리가 끝을 지나도 소리가 나야 하고,
     * 반복을 끄면 그 회차 끝에서 멈춰야 한다.
     */
    /**
     * 배속(playbackrate): 시계가 그 빠르기로 가고, 소리는 새 빠르기로 한 번 다시 만들어 계속 난다(음높이 유지). 음높이 유지를 끄면 엔진이 받는
     * 0.5~2 밖에서는 소리를 내지 않고 재생만 한다. 다시 범위 안으로 오면 소리가 돌아온다.
     */
    private void playbackRate(ClientGameTestContext ctx) {
        open(ctx, "gt_media_rate");
        ctx.waitFor(mc -> byId(mc).containsKey("pr") && byId(mc).get("pr").playing() && byId(mc).get("pr").soundActive(), 400);
        int starts = ctx.computeOnClient(mc -> byId(mc).get("pr").soundStarts());
        ctx.runOnClient(mc -> doc(mc).query("#pr").setAttr("playbackrate", "2"));
        ctx.waitTicks(5);
        long p0 = ctx.computeOnClient(mc -> byId(mc).get("pr").positionMs()), t0 = System.nanoTime();
        ctx.waitTicks(40);
        long p1 = ctx.computeOnClient(mc -> byId(mc).get("pr").positionMs()), t1 = System.nanoTime();
        double ratio = (p1 - p0) / ((t1 - t0) / 1_000_000.0);
        MediaPlayers.Debug d = ctx.computeOnClient(MediaClientGameTest::byId).get("pr");
        LOG.info("[gt-media] rate 2: ratio={} {}", ratio, d);
        check(Math.abs(ratio - 2) < 0.15, "2배속이면 재생 위치가 벽시계의 2배로 간다: " + ratio);
        check(d.soundActive() && d.soundStarts() == starts + 1, "배속을 바꾸면 소리를 새 빠르기로 한 번 다시 만들고 계속 낸다: " + starts + " -> " + d);
        ctx.runOnClient(mc -> doc(mc).query("#pr").setAttr("preservespitch", "false"));
        ctx.runOnClient(mc -> doc(mc).query("#pr").setAttr("playbackrate", "3"));
        ctx.waitTicks(30);
        d = ctx.computeOnClient(MediaClientGameTest::byId).get("pr");
        check(d.playing() && !d.soundActive(), "음높이 유지를 끄면 0.5~2 밖에서는 소리 없이 재생만: " + d);
        ctx.runOnClient(mc -> doc(mc).query("#pr").setAttr("playbackrate", "1.5"));
        ctx.waitFor(mc -> byId(mc).get("pr").soundActive(), 100);              // 범위 안(음높이도 바뀌는 엔진 배속)
        ctx.runOnClient(mc -> doc(mc).query("#pr").setAttr("preservespitch", null));
        ctx.runOnClient(mc -> doc(mc).query("#pr").setAttr("playbackrate", "0.5"));
        ctx.waitTicks(5);
        ctx.waitFor(mc -> byId(mc).get("pr").soundActive(), 100);              // 0.5배속, 음높이 유지
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(2);
    }

    private void loopTurnedOnWhilePlaying(ClientGameTestContext ctx) {
        open(ctx, "gt_media_loopon");
        ctx.waitFor(mc -> byId(mc).containsKey("lo") && byId(mc).get("lo").playing() && byId(mc).get("lo").soundActive(), 400);
        ctx.runOnClient(mc -> doc(mc).query("#lo").setAttr("loop", "true"));
        ctx.waitTicks(100);                                                     // 5초: 3초짜리 소리의 끝을 지난다
        MediaPlayers.Debug d = ctx.computeOnClient(MediaClientGameTest::byId).get("lo");
        check(d.playing() && d.soundActive(), "재생 중에 반복을 켜면 끝을 지나도 소리가 계속 나야 한다: " + d);
        // 3초짜리는 엔진이 처음 몇 초를 미리 채우며 끝까지 읽어 버려(반복 아님) 켤 때 한 번은 다시 만든다. 긴 소리의 끊김 없는 전환은 loopToggleOnLongTrack
        int starts = d.soundStarts();
        ctx.runOnClient(mc -> doc(mc).query("#lo").setAttr("loop", null));
        ctx.waitFor(mc -> !byId(mc).get("lo").playing(), 120);                 // 반복을 끄면 그 회차 끝에서 멈춘다
        check(ctx.computeOnClient(mc -> byId(mc).get("lo").soundStarts()) == starts, "반복을 꺼도 소리를 다시 시작하지 않는다");
        ctx.waitTicks(100);                                                     // 미리 채운 다음 회차가 남아 소리를 내면 안 된다
        check(!ctx.computeOnClient(mc -> byId(mc).get("lo").soundActive()), "반복을 끈 뒤 끝나면 소리도 멈춘다");
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(2);
    }

    /** F10v: 작게 그린 영상은 작은 크기로, 크게 그린 영상은 큰 크기로 해독한다(전에는 모두 최대 960px). */
    private void decodesAtTheDrawnSize(ClientGameTestContext ctx) {
        open(ctx, "gt_media_sizes");
        ctx.waitFor(mc -> byId(mc).containsKey("small") && byId(mc).get("small").textureReady() && byId(mc).get("big").textureReady(), 400);
        ctx.waitTicks(20);
        MediaPlayers.Debug small = ctx.computeOnClient(MediaClientGameTest::byId).get("small"), big = ctx.computeOnClient(MediaClientGameTest::byId).get("big");
        double scale = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        LOG.info("[gt-media] decode sizes: small {} big {} (gui scale {})", small.decodeSide(), big.decodeSide(), scale);
        check(small.decodeSide() <= 240 && small.decodeSide() >= 40 * scale, "작게(40px) 그린 영상은 작은 크기로 해독한다: " + small.decodeSide());
        check(big.decodeSide() > small.decodeSide(), "크게 그린 영상은 더 큰 크기로 해독한다: " + big.decodeSide());
        // F10g-1: 작은 영상을 전체 화면으로 하면 화면 크기로 그리므로 크게 다시 해독하고, Esc 는 화면을 닫지 않고 전체 화면만 끝낸다
        ctx.runOnClient(mc -> doc(mc).requestFullscreen(doc(mc).query("#small").node()));
        for (int i = 0; i < 200 && ctx.computeOnClient(mc -> byId(mc).get("small").decodeSide()) <= small.decodeSide(); i++) ctx.waitTick();
        int fs = ctx.computeOnClient(mc -> byId(mc).get("small").decodeSide());
        ctx.takeScreenshot("media-fullscreen");
        check(fs > small.decodeSide(), "전체 화면 영상은 더 크게 해독한다: " + small.decodeSide() + " → " + fs);
        ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiScreen && doc(mc).fullscreenNode() == null), "Esc 는 전체 화면만 끝낸다(화면은 그대로)");
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(2);
    }

    /**
     * F10v: 해독 자리는 상한까지만(여기서는 maxVideos = 2). 넘는 영상도 빈칸이 아니라 첫 프레임을 보여 주고, 자리는 재생 중인 큰 영상이 먼저 받는다.
     * 전에는 먼저 시작한 3개만 해독하고 나머지는 빈칸이었다.
     */
    private void slotsGoToPlayingLargeVideos(ClientGameTestContext ctx) {
        config(Map.of("media.maxVideos", "2"));
        ctx.runOnClient(mc -> MediaPlayers.reloadConfig());
        try {
            open(ctx, "gt_media_many");
            for (int i = 0; i < 600 && !ctx.computeOnClient(mc -> byId(mc).size() == 6 && byId(mc).values().stream().allMatch(MediaPlayers.Debug::textureReady)); i++) ctx.waitTick();
            ctx.waitTicks(20);
            Map<String, MediaPlayers.Debug> m = ctx.computeOnClient(MediaClientGameTest::byId);
            int decoding = ctx.computeOnClient(mc -> MediaPlayers.decodingCount());
            ctx.takeScreenshot("media-slots");
            LOG.info("[gt-media] slots: decoding {} {}", decoding, m.values());
            check(decoding <= 2, "상한(2)보다 많이 해독하지 않는다: " + decoding);
            check(m.values().stream().allMatch(MediaPlayers.Debug::textureReady), "자리가 없는 영상도 첫 프레임을 보여 준다: " + m.values());
            check(m.get("big").decoding(), "가장 크게 그린 재생 중 영상이 자리를 받는다: " + m.get("big"));
        } finally {
            config(Map.of("media.maxVideos", "0"));
            ctx.runOnClient(mc -> MediaPlayers.reloadConfig());
            ctx.runOnClient(mc -> mc.gui.setScreen(null));
            ctx.waitTicks(2);
        }
    }

    /** 아직 끝까지 읽지 않은 긴 소리는 반복을 켜고 꺼도 소리를 다시 만들지 않는다(그 자리에서 다시 재생되는 끊김이 없다). */
    private void loopToggleOnLongTrack(ClientGameTestContext ctx) {
        open(ctx, "gt_media_rate");
        ctx.waitFor(mc -> byId(mc).containsKey("pr") && byId(mc).get("pr").soundActive(), 400);
        ctx.waitTicks(10);
        int starts = ctx.computeOnClient(mc -> byId(mc).get("pr").soundStarts());
        ctx.runOnClient(mc -> doc(mc).query("#pr").setAttr("loop", "true"));
        ctx.waitTicks(20);
        ctx.runOnClient(mc -> doc(mc).query("#pr").setAttr("loop", null));
        ctx.waitTicks(20);
        MediaPlayers.Debug d = ctx.computeOnClient(MediaClientGameTest::byId).get("pr");
        check(d.soundActive() && d.soundStarts() == starts, "긴 소리는 반복을 켜고 꺼도 소리를 다시 시작하지 않는다(끊김 없음): " + starts + " -> " + d);
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(2);
    }

    private void closingStopsSoundAtOnce(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(2);
        int players = ctx.computeOnClient(mc -> MediaPlayers.activeCount());
        int sounds = ctx.computeOnClient(mc -> MediaPlayers.soundCount());
        check(players == 0 && sounds == 0, "닫으면 바로 정리: 재생기 " + players + ", 소리 " + sounds);
    }

    /** FFmpeg 가 준비되면(최대 3분) webm(VP9 + Opus)을 FFmpeg 로 재생한다. 오프라인이면 건너뛴다. */
    private void webmWithFfmpeg(ClientGameTestContext ctx) {
        ctx.waitFor(mc -> {
            NativeFfmpeg n = NativeFfmpeg.get();
            return n == null || n.status().state() != NativeFfmpeg.State.DOWNLOADING && n.status().state() != NativeFfmpeg.State.LOADING
                    && n.status().state() != NativeFfmpeg.State.MISSING;
        }, 20 * 180);
        NativeFfmpeg.Status st = ctx.computeOnClient(mc -> NativeFfmpeg.get().status());
        LOG.info("[gt-media] FFmpeg: {}", st);
        if (!st.ready()) {
            LOG.warn("[gt-media] FFmpeg 를 쓸 수 없어 webm 확인을 건너뜀: {}", st.reason());
            return;
        }
        open(ctx, "gt_media_webm");
        ctx.waitFor(mc -> byId(mc).containsKey("webm") && !byId(mc).get("webm").state().equals("LOADING"), 400);
        ctx.waitTicks(30);
        MediaPlayers.Debug d = ctx.computeOnClient(MediaClientGameTest::byId).get("webm");
        LOG.info("[gt-media] {}", d);
        check(d.state().equals("READY") && d.decoder().startsWith("ffmpeg:"), "FFmpeg 로 열림: " + d);
        check(d.textureReady() && d.soundActive(), "VP9 프레임과 Opus 소리: " + d);
        ctx.takeScreenshot("media-2-webm");
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> MediaPlayers.soundCount()) == 0, "닫으면 소리 0");
    }

    // ---- 준비/도우미 ----

    private void writeFixtures() {
        try {
            Files.createDirectories(base.resolve("ui"));
            Files.createDirectories(base.resolve("images"));
            for (String f : List.of("gt_av.mp4", "gt_tone.ogg", "gt_vp9.webm")) {
                try (InputStream in = MediaClientGameTest.class.getResourceAsStream("/gt-media/" + f)) {
                    if (in == null) throw new IOException("테스트 리소스 없음: " + f);
                    Files.copy(in, base.resolve("images").resolve(f), StandardCopyOption.REPLACE_EXISTING);
                }
            }
            Files.writeString(base.resolve("ui/gt_media.uiml"), """
                    <screen>
                      <column gap="4" anchor="top-left" x="10" y="10">
                        <video id="loud" src="file:gt_av.mp4" muted="false" width="160" height="90"/>
                        <video id="quiet" src="file:gt_av.mp4" width="80" height="45"/>
                        <audio id="tone" src="file:gt_tone.ogg" autoplay="" loop=""/>
                      </column>
                    </screen>
                    """);
            Files.writeString(base.resolve("ui/gt_media_controls.uiml"), """
                    <screen>
                      <column gap="4" anchor="top-left" x="10" y="10">
                        <audio id="bar" src="file:gt_tone.ogg" controls="" loop="" width="220"/>
                        <video id="pv" src="file:gt_av.mp4" poster="file:demo.png" controls="" autoplay="false" muted="false" width="160" height="90"/>
                      </column>
                    </screen>
                    """);
            Files.writeString(base.resolve("ui/gt_media_seek.uiml"), """
                    <screen>
                      <column gap="4" anchor="top-left" x="10" y="10">
                        <video id="sv" src="file:gt_av.mp4" width="160" height="90"/>
                      </column>
                    </screen>
                    """);
            Files.writeString(base.resolve("ui/gt_media_break.uiml"), """
                    <screen>
                      <column gap="4" anchor="top-left" x="10" y="10">
                        <video id="bv" src="file:gt_break.mp4" width="160" height="90"/>
                      </column>
                    </screen>
                    """);
            Files.writeString(base.resolve("ui/gt_media_sizes.uiml"), """
                    <screen>
                      <column gap="4" anchor="top-left" x="10" y="10">
                        <video id="small" src="file:gt_av.mp4" width="40" height="22"/>
                        <video id="big" src="file:gt_av.mp4" width="300" height="168"/>
                      </column>
                    </screen>
                    """);
            Files.writeString(base.resolve("ui/gt_media_many.uiml"), """
                    <screen>
                      <row gap="4" anchor="top-left" x="10" y="10">
                        <video id="v1" src="file:gt_av.mp4" width="40" height="22"/>
                        <video id="v2" src="file:gt_av.mp4" width="40" height="22"/>
                        <video id="v3" src="file:gt_av.mp4" width="40" height="22"/>
                        <video id="v4" src="file:gt_av.mp4" width="40" height="22"/>
                        <video id="v5" src="file:gt_av.mp4" width="40" height="22"/>
                        <video id="big" src="file:gt_av.mp4" width="160" height="90"/>
                      </row>
                    </screen>
                    """);
            Files.writeString(base.resolve("ui/gt_media_ambient.uiml"), """
                    <screen pause="false">
                      <column gap="4" anchor="top-left" x="10" y="10">
                        <audio id="am" src="file:Aurea-Carmina.mp3" autoplay="" category="ambient" controls="" width="220"/>
                        <audio id="ui" src="file:Aurea-Carmina.mp3" autoplay="" controls="" width="220"/>
                      </column>
                    </screen>
                    """);
            Files.writeString(base.resolve("ui/gt_media_rate.uiml"), """
                    <screen>
                      <column gap="4" anchor="top-left" x="10" y="10">
                        <audio id="pr" src="file:Aurea-Carmina.mp3" autoplay="" controls="" width="220"/>
                      </column>
                    </screen>
                    """);
            Files.writeString(base.resolve("ui/gt_media_loopon.uiml"), """
                    <screen>
                      <column gap="4" anchor="top-left" x="10" y="10">
                        <audio id="lo" src="file:gt_tone.ogg" autoplay="" controls="" width="220"/>
                      </column>
                    </screen>
                    """);
            Files.writeString(base.resolve("ui/gt_media_redraw.uiml"), """
                    <screen>
                      <column gap="4" anchor="top-left" x="10" y="10">
                        <audio id="ra" src="file:gt_tone.ogg" autoplay="" loop=""/>
                      </column>
                    </screen>
                    """);
            Files.writeString(base.resolve("config.toml"), "[scripting]" + System.lineSeparator() + "enabled = true" + System.lineSeparator());
            Files.writeString(base.resolve("ui/gt_media_script.uiml"), """
                    <screen>
                      <column gap="4" anchor="top-left" x="10" y="10">
                        <audio id="s" src="file:gt_tone.ogg" controls="" width="220"/>
                        <label id="log" text=""/>
                      </column>
                      <script>
                        const s = document.getElementById('s'), log = document.getElementById('log');
                        const seen = [];
                        const note = (t) => { seen.push(t); log.textContent = seen.join(','); };
                        note('init:' + s.readyState);
                        let moved = false;
                        for (const t of ['loadedmetadata', 'play', 'pause', 'seeked', 'ended']) s.addEventListener(t, () => note(t));
                        s.addEventListener('canplay', () => { note('canplay'); note('dur=' + Math.round(s.duration)); s.play(); });
                        s.addEventListener('timeupdate', () => {
                          if (!seen.includes('timeupdate')) note('timeupdate');
                          if (!moved) { moved = true; s.currentTime = 2; }
                        });
                        s.addEventListener('seeked', () => { s.muted = true; s.pause(); });
                      </script>
                    </screen>
                    """);
            Files.writeString(base.resolve("ui/gt_media_oneshots.uiml"), """
                    <screen>
                      <column gap="4" anchor="top-left" x="10" y="10">
                        <audio id="o1" src="file:gt_tone.ogg" autoplay=""/>
                        <audio id="o2" src="file:gt_tone.ogg" autoplay=""/>
                        <audio id="o3" src="file:gt_tone.ogg" autoplay=""/>
                        <audio id="o4" src="file:gt_tone.ogg" autoplay=""/>
                        <audio id="o5" src="file:gt_tone.ogg" controls="" loop="" width="220"/>
                      </column>
                    </screen>
                    """);
            Files.writeString(base.resolve("ui/gt_media_oneshots_pause.uiml"), """
                    <screen pause="true">
                      <column gap="4" anchor="top-left" x="10" y="10">
                        <audio id="o1" src="file:gt_tone.ogg" autoplay=""/>
                        <audio id="o2" src="file:gt_tone.ogg" autoplay=""/>
                        <audio id="o3" src="file:gt_tone.ogg" autoplay=""/>
                        <audio id="o4" src="file:gt_tone.ogg" autoplay=""/>
                        <audio id="o5" src="file:gt_tone.ogg" controls="" loop="" width="220"/>
                      </column>
                    </screen>
                    """);
            Files.writeString(base.resolve("ui/gt_media_webm.uiml"), """
                    <screen>
                      <video id="webm" src="file:gt_vp9.webm" muted="false" anchor="center" width="160" height="90"/>
                    </screen>
                    """);
            // 요소가 아닌 영상·이미지(8.7-4, 8.7-9, 8.7-10)
            Files.writeString(base.resolve("ui/gt_media_bgvideo.uiml"), """
                    <screen>
                      <image id="iv" src="file:gt_late.mp4" anchor="top-left" x="10" y="10" width="160" height="90"/>
                    </screen>
                    """);
            StringBuilder videos = new StringBuilder("<screen>\n  <column gap=\"2\" anchor=\"top-left\" x=\"10\" y=\"10\">\n");
            for (int r = 0; r < 2; r++) {
                videos.append("    <row gap=\"2\">\n");
                for (int i = r * 4 + 1; i <= Math.min(7, r * 4 + 4); i++) {
                    Files.copy(base.resolve("images/gt_av.mp4"), base.resolve("images/gt_v" + i + ".mp4"), StandardCopyOption.REPLACE_EXISTING);
                    videos.append("      <image src=\"file:gt_v").append(i).append(".mp4\" width=\"32\" height=\"18\"/>\n");
                }
                videos.append("    </row>\n");
            }
            Files.writeString(base.resolve("ui/gt_media_manyvideos.uiml"), videos.append("  </column>\n</screen>\n").toString());
            Files.createDirectories(base.resolve("images/gt_many"));
            StringBuilder images = new StringBuilder("<screen>\n  <column gap=\"2\" anchor=\"top-left\" x=\"10\" y=\"10\">\n");
            for (int r = 0; r < 4; r++) {
                images.append("    <row gap=\"2\">\n");
                for (int i = r * 9; i < r * 9 + 9; i++) {
                    java.awt.image.BufferedImage tile = new java.awt.image.BufferedImage(4, 4, java.awt.image.BufferedImage.TYPE_INT_ARGB);
                    for (int y = 0; y < 4; y++) for (int x = 0; x < 4; x++) tile.setRGB(x, y, 0xFF000000 | (i * 7 << 16) | (i * 3 << 8));
                    javax.imageio.ImageIO.write(tile, "png", base.resolve("images/gt_many/i" + i + ".png").toFile());
                    images.append("      <image src=\"file:gt_many/i").append(i).append(".png\" width=\"8\" height=\"8\"/>\n");
                }
                images.append("    </row>\n");
            }
            Files.writeString(base.resolve("ui/gt_media_manyimages.uiml"), images.append("  </column>\n</screen>\n").toString());
            for (String set : List.of("a3", "b6")) {                       // 쫓겨난 해독 스레드 세기(8.7-10)
                String p = set.substring(0, 1);
                int n = set.charAt(1) - '0';
                StringBuilder sb = new StringBuilder("<screen>\n  <row gap=\"2\" anchor=\"top-left\" x=\"10\" y=\"10\">\n");
                for (int i = 1; i <= n; i++) {
                    Files.copy(base.resolve("images/gt_av.mp4"), base.resolve("images/gt_" + p + i + ".mp4"), StandardCopyOption.REPLACE_EXISTING);
                    sb.append("    <image src=\"file:gt_").append(p).append(i).append(".mp4\" width=\"32\" height=\"18\"/>\n");
                }
                Files.writeString(base.resolve("ui/gt_media_" + (n == 3 ? "three" : "six") + "videos.uiml"), sb.append("  </row>\n</screen>\n").toString());
            }
            // 스크롤 밖에서 잘리는 크기 auto 이미지 40개(8.7-10)
            Files.createDirectories(base.resolve("images/gt_scroll"));
            StringBuilder scrolled = new StringBuilder("<screen><style>scroll { width: 60; height: 24; }</style>\n  <scroll anchor=\"top-left\" x=\"10\" y=\"10\">\n");
            for (int i = 0; i < 40; i++) {
                java.awt.image.BufferedImage tile = new java.awt.image.BufferedImage(4, 4, java.awt.image.BufferedImage.TYPE_INT_ARGB);
                for (int y = 0; y < 4; y++) for (int x = 0; x < 4; x++) tile.setRGB(x, y, 0xFF000000 | (i * 5 << 8) | 0x40);
                javax.imageio.ImageIO.write(tile, "png", base.resolve("images/gt_scroll/s" + i + ".png").toFile());
                scrolled.append("    <image src=\"file:gt_scroll/s").append(i).append(".png\"/>\n");
            }
            Files.writeString(base.resolve("ui/gt_media_scrollimages.uiml"), scrolled.append("  </scroll>\n</screen>\n").toString());
            Files.writeString(base.resolve("ui/gt_media_remoteretry.uiml"), """
                    <screen>
                      <row gap="2" anchor="top-left" x="10" y="10">
                        <image id="rv" src="https://localhost/gt_retry.mp4" width="32" height="18"/>
                        <image id="rp" src="https://localhost/gt_retry.png" width="16" height="16"/>
                      </row>
                    </screen>
                    """);
            Files.writeString(base.resolve("ui/gt_media_remoteimg.uiml"), """
                    <screen>
                      <image id="ri" src="https://localhost/gt_remote.png" anchor="top-left" x="10" y="10" width="16" height="16"/>
                    </screen>
                    """);
            // UI 팩(8.7-1, 2.1): 본 문서가 하위 폴더에 있어 ../ 로 팩의 media/ 를 가리킨다
            Path pack = FabricLoader.getInstance().getGameDir().resolve("uiuxpacks/gt_media");
            Files.createDirectories(pack.resolve("media"));
            Files.createDirectories(pack.resolve("screens"));
            Files.writeString(pack.resolve("manifest.json"), "{\"format\": 1}");
            for (String f : List.of("gt_av.mp4", "gt_tone.ogg")) Files.copy(base.resolve("images").resolve(f), pack.resolve("media").resolve(f), StandardCopyOption.REPLACE_EXISTING);
            java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(16, 9, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < 9; y++) for (int x = 0; x < 16; x++) img.setRGB(x, y, 0xFF3366CC);
            javax.imageio.ImageIO.write(img, "png", pack.resolve("media/poster.png").toFile());
            // include 조각의 poster 는 그 조각(parts/) 기준
            Files.createDirectories(pack.resolve("parts"));
            javax.imageio.ImageIO.write(img, "png", pack.resolve("parts/thumb.png").toFile());
            Files.writeString(pack.resolve("parts/clip.uiml"), """
                    <fragment><video id="iv" src="../media/gt_av.mp4" poster="thumb.png" autoplay="false" width="80" height="45"/></fragment>
                    """);
            Files.writeString(pack.resolve("screens/index.uiml"), """
                    <screen>
                      <column gap="4" anchor="top-left" x="10" y="10">
                        <audio id="pa" src="../media/gt_tone.ogg" autoplay="" loop=""/>
                        <video id="pv" src="../media/gt_av.mp4" poster="../media/poster.png" autoplay="false" muted="false" width="160" height="90"/>
                        <include src="../parts/clip"/>
                      </column>
                    </screen>
                    """);
            Files.writeString(pack.resolve("script.uiml"), """
                    <screen>
                      <column gap="4" anchor="top-left" x="10" y="10">
                        <audio id="s" autoplay="" loop=""/>
                        <video id="v" src="media/gt_av.mp4" autoplay="false" width="80" height="45"/>
                        <audio id="f"/>
                        <label id="log" text="-"/>
                      </column>
                      <script><![CDATA[
                        const r = [];
                        const t = (name, f) => { try { f(); r.push(name + '=ok'); } catch (e) { r.push(name + '=' + e.name); } };
                        const s = document.getElementById('s');
                        t('rel', () => { s.src = 'media/gt_tone.ogg'; });
                        t('https', () => { s.src = 'https://example.com/gt.ogg'; });
                        t('poster', () => { document.getElementById('v').poster = 'media/poster.png'; });
                        t('file', () => { document.getElementById('f').src = 'file:gt_tone.ogg'; });
                        document.getElementById('log').setAttribute('text', r.join(','));
                      ]]></script>
                    </screen>
                    """);
        } catch (IOException e) {
            throw new AssertionError("테스트 파일을 만들지 못했다: " + e, e);
        }
    }

    private void config(Map<String, String> changes) {
        try {
            dev.magyul.betteruiux.core.doc.UiConfig.update(base.resolve("config.toml"), changes);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private void open(ClientGameTestContext ctx, String id) {
        ctx.runOnClient(mc -> UiOpener.open(id, base, false));
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.uiId().equals(id));
        ctx.waitTicks(2);
    }

    private static dev.magyul.betteruiux.core.doc.UiDocument doc(net.minecraft.client.Minecraft mc) {
        return ((UiScreen) mc.gui.screen()).document();
    }

    private static Map<String, MediaPlayers.Debug> byId(net.minecraft.client.Minecraft mc) {
        if (!(mc.gui.screen() instanceof UiScreen)) return Map.of();
        return MediaPlayers.debug(doc(mc)).stream().filter(d -> d.id() != null).collect(Collectors.toMap(MediaPlayers.Debug::id, d -> d, (a, b) -> a));
    }

    /** 요소 id → 재생기 key({@code media:<번호>}). 바뀌면 재생기를 다시 만든 것이다. */
    private static Map<String, String> keys(net.minecraft.client.Minecraft mc) {
        return byId(mc).entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey, e -> e.getValue().key()));
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
