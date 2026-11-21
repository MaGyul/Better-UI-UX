package dev.magyul.betteruiux.fabric.test;

import dev.magyul.betteruiux.core.layout.LayoutBox;
import dev.magyul.betteruiux.core.media.NativeFfmpeg;
import dev.magyul.betteruiux.mc26.UiOpener;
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
        controlsAndPoster(ctx);
        scriptApi(ctx);
        packRelativeMedia(ctx);
        scriptMediaAddresses(ctx);
        finishedSoundsFreeSlots(ctx);
        webmWithFfmpeg(ctx);
        builtinDemo(ctx);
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
     */
    private void packRelativeMedia(ClientGameTestContext ctx) {
        openPack(ctx, PACK + "/screens/index");
        ctx.waitFor(mc -> byId(mc).size() == 2 && byId(mc).values().stream().noneMatch(d -> d.state().equals("LOADING")), 400);
        ctx.waitTicks(20);                                             // 요소 찾기(250ms)가 네 번 돌아도 그대로인지
        Map<String, MediaPlayers.Debug> m = ctx.computeOnClient(MediaClientGameTest::byId);
        LOG.info("[gt-media] pack: {}", m.values());
        check(m.get("pa").state().equals("READY") && m.get("pa").playing() && m.get("pa").soundActive(), "팩 상대 <audio src> 가 재생된다: " + m.get("pa"));
        check(m.get("pv").state().equals("READY") && !m.get("pv").playing(), "팩 상대 <video src> 가 열린 채 멈춰 있다: " + m.get("pv"));
        List<String> tex = ctx.computeOnClient(mc -> textures(mc));
        check(tex.contains("uipack://packs/gt_media/media/poster.png"), "팩 상대 poster 를 팩 파일로 그린다: " + tex);
        long before = ctx.computeOnClient(mc -> byId(mc).get("pa").positionMs());
        ctx.waitTicks(10);
        long after = ctx.computeOnClient(mc -> byId(mc).get("pa").positionMs());
        check(after > before && ctx.computeOnClient(mc -> MediaPlayers.activeCount()) == 2, "재생기를 다시 만들지 않고 이어서 재생: " + before + " → " + after);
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
        check(ctx.computeOnClient(mc -> MediaPlayers.soundCount()) == 0, "시작 전 소리 0");
        open(ctx, "gt_media_oneshots");
        ctx.waitFor(mc -> byId(mc).size() == 5 && byId(mc).values().stream().allMatch(d -> d.state().equals("READY")), 400);
        ctx.waitFor(mc -> MediaPlayers.soundCount() == 4, 100);
        Map<String, MediaPlayers.Debug> m = ctx.computeOnClient(MediaClientGameTest::byId);
        check(!m.get("o5").playing() && !m.get("o5").soundActive(), "다섯째는 멈춘 채: " + m.get("o5"));
        ctx.waitFor(mc -> byId(mc).entrySet().stream().filter(e -> !e.getKey().equals("o5")).noneMatch(e -> e.getValue().playing()), 200);   // 3초짜리 넷이 끝남
        try {
            ctx.waitFor(mc -> MediaPlayers.soundCount() == 0, 200);   // 엔진이 마지막 버퍼까지 들려준 뒤
        } catch (AssertionError e) {
            LOG.error("[gt-media] one-shots: sounds={} players={}", ctx.computeOnClient(mc -> MediaPlayers.soundCount()), ctx.computeOnClient(MediaClientGameTest::byId).values());
            throw e;
        }
        clickPlay(ctx, "o5");                                         // ▶
        ctx.waitFor(mc -> byId(mc).get("o5").playing() && byId(mc).get("o5").soundActive(), 100);
        check(ctx.computeOnClient(mc -> MediaPlayers.soundCount()) == 1, "다섯째만 소리 칸을 쓴다");
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> MediaPlayers.soundCount()) == 0, "닫으면 소리 0");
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
                        <audio id="o5" src="file:gt_tone.ogg" controls="" width="220"/>
                      </column>
                    </screen>
                    """);
            Files.writeString(base.resolve("ui/gt_media_webm.uiml"), """
                    <screen>
                      <video id="webm" src="file:gt_vp9.webm" muted="false" anchor="center" width="160" height="90"/>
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
            Files.writeString(pack.resolve("screens/index.uiml"), """
                    <screen>
                      <column gap="4" anchor="top-left" x="10" y="10">
                        <audio id="pa" src="../media/gt_tone.ogg" autoplay="" loop=""/>
                        <video id="pv" src="../media/gt_av.mp4" poster="../media/poster.png" autoplay="false" muted="false" width="160" height="90"/>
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

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
