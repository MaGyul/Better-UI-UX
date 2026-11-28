package dev.magyul.betteruiux.mc26;

import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.net.RemoteException;
import dev.magyul.betteruiux.core.net.RemoteMedia;
import java.io.IOException;
import java.nio.file.Path;

/**
 * 문서의 {@code <image src="https://...">} / {@code <video src="https://...">} / {@code <audio src="https://...">} 를 받아 오는 입구. 로더의 백그라운드 스레드에서만 부른다.
 *
 * <p>설정 {@code [media] remote}: {@code "pinned"}(기본) = {@code #sha256=} 핀이 있는 주소만, {@code "on"} = 핀 없는 주소도, {@code "off"} = 원격 미디어 끔.
 * 주소 규칙/안전 검사/캐시는 {@link RemoteMedia} 참고. 서버가 보낸 화면의 주소도 같은 설정을 따른다(서버가 내 IP 로 임의 사이트를 찌르지 못하도록 기본은 핀 필수).
 */
public final class RemoteAccess {
    private static final long MAX_IMAGE = 8L * 1024 * 1024, MAX_VIDEO = 64L * 1024 * 1024, MAX_AUDIO = 32L * 1024 * 1024;
    private static volatile RemoteMedia media;
    private static volatile Path baseDir;

    private RemoteAccess() {}

    static void init(Path configBaseDir) {
        baseDir = configBaseDir;
        media = RemoteMedia.withDefaults(configBaseDir.resolve("remote-cache"));
    }

    /** 테스트(자동 시험)에서 가짜 네트워크를 끼울 수 있게. */
    static void setMedia(RemoteMedia m) { media = m; }

    /** 설정 {@code [media] remote} 를 {@code pinned | on | off} 로(공백·대소문자 무시, 모르는 값은 경고와 {@code pinned}). */
    public static String mode(UiConfig cfg) {
        return cfg.choice("media.remote", "pinned", java.util.List.of("pinned", "on", "off"));
    }

    /** 지금 {@code config.toml} 의 {@code [media] remote}(파일을 읽는다). 초기화 전이면 {@code pinned}. */
    public static String currentMode() {
        Path base = baseDir;
        return base == null ? "pinned" : mode(UiConfig.load(base.resolve("config.toml")));
    }

    public static byte[] fetch(String src, RemoteMedia.Kind kind) throws IOException {
        RemoteMedia m = media;
        Path base = baseDir;
        if (m == null || base == null) throw new IOException("원격 미디어가 초기화되지 않았습니다");
        String mode = currentMode();
        if (mode.equals("off")) throw new IOException("원격 미디어가 꺼져 있습니다(config.toml [media] remote)");
        try {
            return m.fetch(src, kind, mode.equals("on"), kind == RemoteMedia.Kind.IMAGE ? MAX_IMAGE : kind == RemoteMedia.Kind.AUDIO ? MAX_AUDIO : MAX_VIDEO);
        } catch (RemoteException e) {
            throw new IOException(e.getMessage(), e);
        }
    }
}
