package dev.magyul.betteruiux.core.bridge;

import dev.magyul.betteruiux.core.script.Json;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.LongPredicate;

/**
 * 실행 중인 게임을 편집기가 찾게 하는 파일(docs/editor-code-plan.md D2): {@code ~/.better-uiux/bridges/<pid>.json}.
 * 게임 설치 폴더가 아니라 사용자 홈의 정해진 곳이라, 게임 설치 밖에서 연 VS Code 도 찾을 수 있다.
 * 토큰이 들어 있으므로 POSIX 에서는 사용자만 읽게(600, 폴더 700) 둔다(Windows 는 사용자 홈의 ACL).
 * 환경 변수 {@code BETTERUIUX_BRIDGE_DIR} 로 폴더를 바꿀 수 있다(시험용).
 */
public final class BridgeDiscovery {
    private BridgeDiscovery() { }

    /** 찾기 폴더. */
    public static Path dir() {
        String override = System.getenv("BETTERUIUX_BRIDGE_DIR");
        if (override != null && !override.isBlank()) return Path.of(override);
        return Path.of(System.getProperty("user.home", "."), ".better-uiux", "bridges");
    }

    /**
     * 찾기 파일을 쓴다(원자적으로, 사용자만 읽게).
     *
     * @param info 포트·토큰 말고 더 알릴 것(게임 폴더, 팩 목록 등)
     * @return 쓴 파일
     */
    public static Path write(Path dir, long pid, int port, String token, Map<String, Object> info) throws IOException {
        Files.createDirectories(dir);
        restrict(dir, true);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("format", BridgeServer.FORMAT);
        m.put("pid", (double) pid);
        m.put("port", (double) port);
        m.put("token", token);
        m.putAll(info);
        Path f = dir.resolve(pid + ".json"), tmp = dir.resolve(pid + ".json.tmp");
        createPrivate(tmp);                                         // 토큰을 쓰기 전에 사용자만 읽게 만든다
        Files.writeString(tmp, Json.write(m), StandardCharsets.UTF_8, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
        restrict(tmp, false);
        Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        return f;
    }

    /** 이제 없는 프로세스의 파일을 지운다(게임이 비정상 종료돼 남은 것). @return 지운 수 */
    public static int cleanStale(Path dir, LongPredicate alive) {
        int n = 0;
        if (!Files.isDirectory(dir)) return 0;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.json")) {
            for (Path f : ds) {
                String name = f.getFileName().toString();
                long pid;
                try {
                    pid = Long.parseLong(name.substring(0, name.length() - ".json".length()));
                } catch (NumberFormatException e) {
                    continue;
                }
                if (!alive.test(pid)) {
                    try {
                        Files.deleteIfExists(f);
                        n++;
                    } catch (IOException ignored) {
                        // 다음 번에
                    }
                }
            }
        } catch (IOException ignored) {
            // 폴더를 못 읽으면 건너뛴다
        }
        return n;
    }

    /** 프로세스가 살아 있는가. */
    public static boolean alive(long pid) { return ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false); }

    /**
     * 빈 파일을 새로 만든다: POSIX 에서는 만들 때부터 600 이다(쓰고 나서 바꾸면 그사이 umask 기본 권한으로 남이 읽을 수 있다).
     * 남은 같은 이름의 파일(지난번에 비정상 종료)은 지우고 만든다.
     */
    static void createPrivate(Path f) throws IOException {
        Files.deleteIfExists(f);
        if (f.getFileSystem().supportedFileAttributeViews().contains("posix")) {
            Files.createFile(f, PosixFilePermissions.asFileAttribute(EnumSet.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)));
        } else {
            Files.createFile(f);                                    // Windows: 사용자 홈의 ACL 을 따른다
        }
    }

    private static void restrict(Path p, boolean directory) {
        try {
            Files.setPosixFilePermissions(p, directory
                    ? EnumSet.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE, PosixFilePermission.OWNER_EXECUTE)
                    : EnumSet.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE));
        } catch (UnsupportedOperationException | IOException ignored) {
            // Windows: 사용자 홈의 ACL 을 따른다
        }
    }
}
