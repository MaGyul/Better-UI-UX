package dev.magyul.betteruiux.core.media;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 내려받을 FFmpeg 네이티브(bytedeco)의 고정 표. 버전·주소·크기·sha256 을 모드 안에 박아 두고, 원격 매니페스트로는 바꾸지 않는다
 * (받은 파일은 네이티브 코드로 실행되므로, 모드를 만든 사람이 확인한 바로 그 파일만 받는다).
 *
 * <p>버전을 올릴 때: {@code core/build.gradle.kts} 의 bytedeco 버전과 함께 이 표를 바꾼다. sha256 은 Maven Central 의 jar 를 받아
 * {@code sha256sum} 으로 구하고, 같은 경로의 {@code .sha1} 과도 맞춰 본다. 버전이 바뀌면 설치된 옛 폴더는 자동으로 지우고 새로 받는다.
 */
public final class FfmpegNatives {
    /** bytedeco ffmpeg 버전(= 설치 폴더 이름의 일부). */
    public static final String FFMPEG_VERSION = "8.1.2-1.5.14";
    public static final String JAVACPP_VERSION = "1.5.14";
    /** 내려받기를 허용하는 유일한 호스트. */
    public static final String HOST = "repo1.maven.org";

    /** 내려받을 jar 하나. */
    public record Artifact(String fileName, String url, long size, String sha256) {}

    private static final String BASE = "https://" + HOST + "/maven2/org/bytedeco/";

    private static Artifact javacpp(String platform, long size, String sha256) {
        String f = "javacpp-" + JAVACPP_VERSION + "-" + platform + ".jar";
        return new Artifact(f, BASE + "javacpp/" + JAVACPP_VERSION + "/" + f, size, sha256);
    }

    private static Artifact ffmpeg(String platform, long size, String sha256) {
        String f = "ffmpeg-" + FFMPEG_VERSION + "-" + platform + ".jar";
        return new Artifact(f, BASE + "ffmpeg/" + FFMPEG_VERSION + "/" + f, size, sha256);
    }

    /** 플랫폼 → 받을 jar 들(JavaCPP 네이티브 + FFmpeg 네이티브). LGPL 빌드(분류자에 -gpl 없음). */
    public static final Map<String, List<Artifact>> PLATFORMS = Map.of(
            "windows-x86_64", List.of(
                    javacpp("windows-x86_64", 2031831, "69bb4b0322aa807199485a9bf394ffe2117bb9ef5c34762b7d6567d7053087b5"),
                    ffmpeg("windows-x86_64", 30441678, "67ebc3e6940add83b1b8a9dfd337a5c67556f2b72cb3225efe91a26874445c8e")),
            "linux-x86_64", List.of(
                    javacpp("linux-x86_64", 47603, "1efab617735a44529bb85daaaefabe46c8686582989c46593c36569e9786fdaa"),
                    ffmpeg("linux-x86_64", 26915834, "6d0f000c4ddede3b669aa7c5c585e9b71f69b7f621fed7ab28ec01045dc336d0")),
            "linux-arm64", List.of(
                    javacpp("linux-arm64", 42779, "30f63f17bb05cba4bdf488b77a3d9785b2ec261d4d528cf219b6c7081d20d636"),
                    ffmpeg("linux-arm64", 26304735, "c8729978c862b0e2e5643ade1b41266c5ba8c34b791f41104e5794ad3cefd0bf")),
            "macosx-x86_64", List.of(
                    javacpp("macosx-x86_64", 39995, "ce2e642c0317d08f08fc97ba44b2c18d2a22a85516fdec6b9854f3a930c5127b"),
                    ffmpeg("macosx-x86_64", 23977215, "b5a8f5124fb2d04412bd01eb5ca469d153d1c396fd0c67a33d3f9a1501c94c0c")),
            "macosx-arm64", List.of(
                    javacpp("macosx-arm64", 38712, "75d755656d3ddafaa51c5d2d8d340c731a0bf2d742b033a37641a905aa2a7332"),
                    ffmpeg("macosx-arm64", 20582183, "af57468c0bb7b2e9c8c93547e6d599e2b4faa4117118555be92675850972420c")));

    private FfmpegNatives() {}

    /** 이 JVM 의 플랫폼 이름(bytedeco 분류자). 표에 없는 플랫폼이면 null. */
    public static String currentPlatform() { return platformOf(System.getProperty("os.name", ""), System.getProperty("os.arch", "")); }

    static String platformOf(String osName, String osArch) {
        String os = osName.toLowerCase(Locale.ROOT), arch = osArch.toLowerCase(Locale.ROOT);
        String o = os.startsWith("windows") ? "windows" : os.startsWith("mac") || os.startsWith("darwin") ? "macosx" : os.startsWith("linux") ? "linux" : null;
        String a = switch (arch) {
            case "amd64", "x86_64", "x64" -> "x86_64";
            case "aarch64", "arm64" -> "arm64";
            default -> null;
        };
        if (o == null || a == null) return null;
        String p = o + "-" + a;
        return PLATFORMS.containsKey(p) ? p : null;
    }

    /** 설치 폴더 이름: {@code ffmpeg-<버전>-<플랫폼>}. */
    public static String installDirName(String platform) { return "ffmpeg-" + FFMPEG_VERSION + "-" + platform; }
}
