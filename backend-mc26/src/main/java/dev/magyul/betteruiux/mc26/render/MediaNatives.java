package dev.magyul.betteruiux.mc26.render;

import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.media.FfmpegNatives;
import dev.magyul.betteruiux.core.media.NativeFfmpeg;
import java.nio.file.Path;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 게임 시작 때 FFmpeg 네이티브 설치/불러오기를 시작하고({@code config.toml [media] ffmpeg = auto | off}), 상태가 바뀔 때 로그를 남긴다.
 * 준비되기 전이나 실패(오프라인 등)했을 때 미디어는 순수 Java 해독기로 재생한다.
 */
public final class MediaNatives {
    private static final Logger LOG = LoggerFactory.getLogger("better_uiux");

    private MediaNatives() {}

    public static void init(Path configBaseDir) {
        String mode = UiConfig.load(configBaseDir.resolve("config.toml")).get("media.ffmpeg");
        boolean enabled = mode == null || mode.isBlank() || !mode.trim().toLowerCase(Locale.ROOT).equals("off");
        NativeFfmpeg.State[] last = {null};
        NativeFfmpeg n = NativeFfmpeg.init(configBaseDir, enabled, s -> {
            if (s.state() == last[0]) return;                          // 받는 중 진행률은 로그에 남기지 않는다
            last[0] = s.state();
            switch (s.state()) {
                case DOWNLOADING -> LOG.info("[better-uiux] downloading FFmpeg {} ({}): {}MB", FfmpegNatives.FFMPEG_VERSION,
                        FfmpegNatives.currentPlatform(), s.total() / (1024 * 1024));
                case READY -> {
                    LOG.info("[better-uiux] FFmpeg {} ready", FfmpegNatives.FFMPEG_VERSION);
                    net.minecraft.client.Minecraft.getInstance().execute(() -> {   // "FFmpeg 필요" 로 실패한 것을 다시 열게
                        MediaSources.forgetFailures();
                        ExternalVideos.retryFailures();                       // 배경 영상 등(url(x.webm))도
                    });
                }
                case FAILED -> LOG.warn("[better-uiux] {} - using the pure-Java decoders", s.reason());
                default -> { }
            }
        });
        NativeFfmpeg.Status s = n.status();
        if (s.state() == NativeFfmpeg.State.DISABLED || s.state() == NativeFfmpeg.State.UNSUPPORTED)
            LOG.info("[better-uiux] {} - using the pure-Java decoders", s.reason());
    }
}
