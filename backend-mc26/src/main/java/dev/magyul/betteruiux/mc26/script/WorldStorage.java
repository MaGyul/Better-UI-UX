package dev.magyul.betteruiux.mc26.script;

import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.source.UiLocation;
import dev.magyul.betteruiux.core.script.ScriptStorage;
import dev.magyul.betteruiux.core.script.StorageLocations;
import dev.magyul.betteruiux.core.script.StorageRegistry;
import dev.magyul.betteruiux.core.script.WorldData;
import java.nio.file.Path;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.storage.LevelResource;

/**
 * 월드별 저장소(F12a, D41, D42). 클라이언트 틱마다 지금 월드를 보고, 바뀌면 앞 월드의 파일을 저장하고 닫은 뒤 열린 스크립트 문서에
 * 새 저장소를 넘긴다({@code storage} 이벤트, {@code key === null}). 월드 키: 싱글(LAN 을 연 쪽 포함)은 세이브 폴더, 멀티는 서버 주소.
 */
public final class WorldStorage {
    private static volatile StorageLocations.WorldKey current;

    private WorldStorage() {}

    /** 지금 월드(월드 밖이면 null). */
    public static StorageLocations.WorldKey current() { return current; }

    /** 렌더 스레드의 클라이언트 틱 끝에서. */
    public static void tick() {
        StorageLocations.WorldKey now = detect(Minecraft.getInstance());
        StorageLocations.WorldKey was = current;
        if (java.util.Objects.equals(now, was)) return;
        current = now;
        Path base = ScriptBridge.configBaseDir;
        if (was != null && base != null) {
            Path dir = was.dir(base).toAbsolutePath().normalize();
            Path serverDir = base.resolve("storage").resolve("server").resolve(StorageLocations.safe(was.server() == null ? "local" : was.server()))
                    .resolve("world").toAbsolutePath().normalize();
            ScriptBridge.LOADER.execute(() -> StorageRegistry.close(p -> p.startsWith(dir) || !was.singleplayer() && p.startsWith(serverDir)));   // 나가는 월드는 바로 쓴다
        }
        ScriptBridge.worldChanged();
    }

    static StorageLocations.WorldKey detect(Minecraft mc) {
        if (mc.level == null) return null;
        var sp = mc.getSingleplayerServer();
        if (sp != null) return StorageLocations.WorldKey.singleplayer(sp.getWorldPath(LevelResource.ROOT));
        return StorageLocations.WorldKey.multiplayer(ScriptBridge.serverKey());
    }

    /** 이 문서 출처의 지금 월드 저장소(월드 밖이거나 설정 폴더를 모르면 null). */
    static ScriptStorage storeFor(UiLocation loc) {
        StorageLocations.WorldKey key = current;
        Path base = ScriptBridge.configBaseDir;
        if (key == null || base == null || loc == null) return null;
        return StorageRegistry.world(StorageLocations.world(loc.source(), base, key));
    }

    /** 문서의 Java 쪽 월드 저장소({@link UiDocument#worldData()})를 이 출처로 정한다. 스크립트가 없는 문서에도. */
    static void bind(UiDocument doc, UiLocation loc) {
        if (doc == null || loc == null) return;
        doc.setWorldDataSource(() -> Optional.ofNullable(storeFor(loc)).map(WorldData::new));
    }

    /** 모드가 팩 없이 쓰는 월드 저장소(D42). 월드 밖이면 빈 값. */
    public static Optional<WorldData> forMod(String modId) {
        StorageLocations.WorldKey key = current;
        Path base = ScriptBridge.configBaseDir;
        if (key == null || base == null || modId == null || modId.isBlank()) return Optional.empty();
        return Optional.of(new WorldData(StorageRegistry.world(StorageLocations.worldMod(modId, base, key))));
    }
}
