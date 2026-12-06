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
 *
 * <p>월드 저장소({@code worldStorage}, F12a, D41)는 {@link #world} 참고.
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

    /**
     * 지금 들어가 있는 월드. 싱글플레이는 세이브 폴더({@code saveDir}), 멀티플레이는 서버 키({@link #serverKey}). 한 서버 안의 차원·월드는 나누지 않는다.
     */
    public record WorldKey(Path saveDir, String server) {
        public WorldKey {
            if (saveDir != null) saveDir = saveDir.toAbsolutePath().normalize();
            if (saveDir == null && (server == null || server.isBlank())) server = "local";
        }

        public static WorldKey singleplayer(Path saveDir) { return new WorldKey(saveDir, null); }

        public static WorldKey multiplayer(String serverKey) { return new WorldKey(null, serverKey); }

        public boolean singleplayer() { return saveDir != null; }

        /** 이 월드의 저장소 파일이 모이는 폴더(서버 팩 자리는 {@link #world} 가 따로 정한다). */
        public Path dir(Path configDir) {
            return singleplayer() ? saveDir.resolve("better-uiux") : configDir.resolve("storage").resolve("world").resolve(safe(server));
        }
    }

    /** 저장소 파일 이름에 쓸 문서 출처 이름(팩 id, 기존 폴더는 ui·builtin). */
    private static String sourceName(UiSource src) {
        if (src instanceof PackSource ps) return safe(ps.pack().id());
        if (src instanceof LegacyDirSource legacy) return legacy.userDir() == null ? "builtin" : "ui";
        return "other_" + safe(src == null ? "unknown" : src.key());
    }

    /**
     * 이 문서의 {@code worldStorage} 파일(F12a, D41). 팩마다 따로라 같은 월드라도 다른 팩의 값은 읽을 수 없다.
     * <ul>
     *   <li>싱글플레이: {@code <세이브 폴더>/better-uiux/<팩 id>.uidat}(월드를 복사·백업하면 함께 간다)</li>
     *   <li>멀티플레이: {@code config/better-uiux/storage/world/<서버 키>/<팩 id>.uidat}</li>
     *   <li>서버가 보낸 팩: 싱글은 {@code <세이브 폴더>/better-uiux/server/<팩 id>.uidat},
     *       멀티는 {@code storage/server/<서버 키>/world/<팩 id>.uidat}(로컬 팩과 섞이지 않는다)</li>
     * </ul>
     */
    public static Path world(UiSource src, Path configDir, WorldKey key) {
        String name = sourceName(src) + ".uidat";
        if (server(src)) {
            if (key.singleplayer()) return key.dir(configDir).resolve("server").resolve(name);
            return configDir.resolve("storage").resolve("server").resolve(safe(key.server())).resolve("world").resolve(name);
        }
        return key.dir(configDir).resolve(name);
    }

    /** 모드가 팩 없이 쓰는 월드 저장소({@code UiApi.worldData(modId)}, D42): 같은 자리의 {@code mods/<모드 id>.uidat}. */
    public static Path worldMod(String modId, Path configDir, WorldKey key) {
        return key.dir(configDir).resolve("mods").resolve(safe(modId) + ".uidat");
    }

    /** 이 문서의 {@code globalStorage} 파일. */
    public static Path global(UiSource src, Path configDir, String serverKey) {
        if (server(src)) return configDir.resolve("storage").resolve("server").resolve(safe(serverKey)).resolve("global.uidat");
        return configDir.resolve(StorageRegistry.FILE_NAME);
    }
}
