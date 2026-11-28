package dev.magyul.betteruiux.core.script;

import dev.magyul.betteruiux.core.doc.source.LegacyDirSource;
import dev.magyul.betteruiux.core.doc.source.PackSource;
import dev.magyul.betteruiux.core.doc.source.UiPack;
import dev.magyul.betteruiux.core.doc.source.UiSource;
import java.nio.file.Path;
import java.util.Locale;

/**
 * 스크립트 저장소 파일이 놓일 자리. 스크립트는 경로를 정할 수 없고, 문서가 온 곳(UI 팩 종류)으로 정해진다.
 *
 * <ul>
 *   <li>쓰기 가능한 폴더 팩: {@code <팩 루트>/storage.uidat}(manifest.json 옆)</li>
 *   <li>기존 폴더({@code config/better-uiux/ui}): 그 폴더의 {@code storage.uidat}. 기본 제공 UI 는 {@code storage/builtin.uidat}</li>
 *   <li>zip / 모드 jar 팩(읽기 전용): {@code config/better-uiux/storage/<팩 id>.uidat}</li>
 *   <li>서버가 배포한 팩: {@code config/better-uiux/storage/server/<서버 키>/<팩 id>.uidat}</li>
 * </ul>
 * 전역 저장소는 {@code config/better-uiux/storage.uidat} 이고, 서버 팩은 서버마다 따로({@code storage/server/<서버 키>/global.uidat}).
 * 그래서 다른 사람이 보낸 UI 는 로컬 UI 의 데이터를 읽을 수 없다.
 */
public final class StorageLocations {
    private StorageLocations() {}

    /** 파일 이름 한 조각으로 쓸 수 있게 바꾼다(경로 이동 문자, 구분자, 예약 문자를 남기지 않는다). */
    public static String safe(String s) {
        if (s == null) return "_";
        String r = s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]+", "_").replaceAll("\\.{2,}", "_");
        r = r.replaceAll("^[._]+|[._]+$", "");
        if (r.length() > 80) r = r.substring(0, 80);
        return r.isEmpty() ? "_" : r;
    }

    /** 접속한 서버를 나타내는 키(주소 "host:port" → host_port). 싱글플레이는 "local". */
    public static String serverKey(String address) {
        if (address == null || address.isBlank()) return "local";
        return safe(address.trim().replace(':', '_'));
    }

    private static boolean server(UiSource src) {
        return src instanceof PackSource ps && ps.pack().kind() == UiPack.Kind.SERVER;
    }

    /** 이 문서의 {@code storage} 파일. */
    public static Path local(UiSource src, Path configDir, String serverKey) {
        Path store = configDir.resolve("storage");
        if (src instanceof PackSource ps) {
            UiPack pack = ps.pack();
            if (pack.kind() == UiPack.Kind.SERVER) return store.resolve("server").resolve(safe(serverKey)).resolve(safe(pack.id()) + ".uidat");
            if (pack.writable() && pack.onDisk()) return pack.root().resolve(StorageRegistry.FILE_NAME);
            return store.resolve(safe(pack.id()) + ".uidat");
        }
        if (src instanceof LegacyDirSource legacy) {
            return legacy.userDir() == null ? store.resolve("builtin.uidat") : legacy.userDir().resolve(StorageRegistry.FILE_NAME);
        }
        return store.resolve("other").resolve(safe(src == null ? "unknown" : src.key()) + ".uidat");
    }

    /** 이 문서의 {@code globalStorage} 파일. */
    public static Path global(UiSource src, Path configDir, String serverKey) {
        if (server(src)) return configDir.resolve("storage").resolve("server").resolve(safe(serverKey)).resolve("global.uidat");
        return configDir.resolve(StorageRegistry.FILE_NAME);
    }
}
