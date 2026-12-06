package dev.magyul.betteruiux.core.script;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.doc.source.LegacyDirSource;
import dev.magyul.betteruiux.core.doc.source.UiPack;
import dev.magyul.betteruiux.core.doc.source.UiPacks;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 스크립트 저장소: .uidat 바이너리 형식, 복구, 한도, 저장 주기(디바운스 + 최대 대기), 저장 위치. */
class StorageTest {
    @TempDir
    Path tmp;
    private final long[] now = {1_000};

    @AfterEach
    void reset() {
        UiPacks.rescan(null, List.of());
        UiPacks.setServerRoot(null, Set.of());
    }

    private ScriptStorage open(Path file, ScriptStorage.Limits limits) { return new ScriptStorage(file, limits, () -> now[0]); }

    private static Map<String, Object> sample() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("s", "hello 한글 😀");
        m.put("lone", "a\uD800b");                                 // 짝 없는 서로게이트(UTF-8 로 쓸 수 없다)
        m.put("neg0", -0.0);
        m.put("nan", Double.NaN);
        m.put("inf", Double.NEGATIVE_INFINITY);
        m.put("pi", Math.PI);
        m.put("t", true);
        m.put("f", false);
        m.put("null", ScriptStorage.NULL);
        m.put("undef", ScriptStorage.UNDEFINED);
        m.put("big", new BigInteger("-123456789012345678901234567890"));
        m.put("", "empty key");
        return m;
    }

    // ---- 형식 ----

    @Test
    void everyPrimitiveRoundTripsExactly() throws Exception {
        Map<String, Object> in = sample();
        byte[] bytes = UidatFormat.encode(in);
        Map<String, Object> out = UidatFormat.decode(bytes);
        assertEquals(in.keySet(), out.keySet());
        for (String k : in.keySet()) {
            Object a = in.get(k), b = out.get(k);
            if (a instanceof Double x) assertEquals(Double.doubleToRawLongBits(x), Double.doubleToRawLongBits((Double) b), k);
            else assertEquals(a, b, k);
        }
        assertSame(ScriptStorage.NULL, out.get("null"));
        assertSame(ScriptStorage.UNDEFINED, out.get("undef"));
        long size = UidatFormat.HEADER;
        for (Map.Entry<String, Object> e : in.entrySet()) size += UidatFormat.entrySize(e.getKey(), e.getValue());
        assertEquals(bytes.length, size, "계산한 크기 = 실제 바이트 수");
    }

    @Test
    void corruptOrForgedFilesAreRejectedWithoutBlowingUp() {
        byte[] good = UidatFormat.encode(sample());
        Random r = new Random(42);
        for (int i = 0; i < 2000; i++) {
            byte[] bad;
            switch (i % 5) {
                case 0 -> {                                              // 비트 하나 뒤집기
                    bad = good.clone();
                    bad[r.nextInt(bad.length)] ^= (byte) (1 << r.nextInt(8));
                }
                case 1 -> bad = java.util.Arrays.copyOf(good, r.nextInt(good.length));   // 잘린 파일
                case 2 -> {                                              // 무작위 바이트
                    bad = new byte[r.nextInt(200)];
                    r.nextBytes(bad);
                }
                case 3 -> {                                              // 체크섬은 맞추고 본문을 망가뜨린다(거짓 길이/태그/개수)
                    bad = good.clone();
                    bad[UidatFormat.HEADER + r.nextInt(bad.length - UidatFormat.HEADER)] = (byte) r.nextInt(256);
                    fixCrc(bad);
                }
                default -> {                                             // 엄청난 항목 수
                    bad = good.clone();
                    java.nio.ByteBuffer.wrap(bad).putInt(8, Integer.MAX_VALUE);
                }
            }
            byte[] b = bad;
            try {
                Map<String, Object> m = UidatFormat.decode(b);
                assertTrue(java.util.Arrays.equals(b, good) || m.size() <= sample().size(), "뒤집어도 우연히 맞는 경우만 통과");
            } catch (UidatFormat.FormatException expected) {
                // 거부됐다
            }
        }
    }

    private static void fixCrc(byte[] b) {
        java.util.zip.CRC32C c = new java.util.zip.CRC32C();
        c.update(b, UidatFormat.HEADER, b.length - UidatFormat.HEADER);
        java.nio.ByteBuffer.wrap(b).putInt(16, (int) c.getValue());
    }

    @Test
    void duplicateKeysAndTrailingBytesAreRejected() {
        Map<String, Object> one = new LinkedHashMap<>();
        one.put("k", "v");
        byte[] a = UidatFormat.encode(one);
        byte[] body = java.util.Arrays.copyOfRange(a, UidatFormat.HEADER, a.length);
        byte[] twice = new byte[UidatFormat.HEADER + body.length * 2];
        System.arraycopy(a, 0, twice, 0, a.length);
        System.arraycopy(body, 0, twice, a.length, body.length);
        java.nio.ByteBuffer.wrap(twice).putInt(8, 2).putInt(12, body.length * 2);
        fixCrc(twice);
        assertThrows(UidatFormat.FormatException.class, () -> UidatFormat.decode(twice), "중복 키");
        byte[] trailing = java.util.Arrays.copyOf(twice, twice.length);
        java.nio.ByteBuffer.wrap(trailing).putInt(8, 1);
        fixCrc(trailing);
        assertThrows(UidatFormat.FormatException.class, () -> UidatFormat.decode(trailing), "남는 바이트");
    }

    // ---- 저장소 ----

    @Test
    void savesLoadsAndSizesMatchTheFile() throws Exception {
        Path f = tmp.resolve("storage.uidat");
        ScriptStorage s = open(f, ScriptStorage.Limits.DEFAULT);
        sample().forEach((k, v) -> s.set(k, v, null));
        assertTrue(s.save());
        assertEquals(Files.size(f), s.bytesUsed());
        ScriptStorage again = open(f, ScriptStorage.Limits.DEFAULT);
        assertEquals(sample().size(), again.size());
        assertEquals("a\uD800b", again.get("lone"));
        assertFalse(again.save(), "바뀐 것이 없으면 쓰지 않는다");
        again.set("s", "hello 한글 😀", null);
        assertFalse(again.dirtyNow(), "같은 값을 다시 넣어도 바뀐 것이 아니다");
    }

    @Test
    void aBrokenFileIsRestoredFromTheBackupOrMovedAside() throws Exception {
        Path f = tmp.resolve("storage.uidat");
        ScriptStorage s = open(f, ScriptStorage.Limits.DEFAULT);
        s.set("v", 1.0, null);
        s.save();
        s.set("v", 2.0, null);
        s.save();                                                    // 이제 .bak 에는 v=1
        Files.write(f, new byte[] {1, 2, 3});
        ScriptStorage restored = open(f, ScriptStorage.Limits.DEFAULT);
        assertEquals(1.0, restored.get("v"), "본 파일이 깨지면 직전 파일로");
        assertNotNull(restored.takeLoadWarning());
        assertTrue(restored.dirtyNow(), "복구한 내용은 다시 저장한다");

        Files.write(f, new byte[] {9});
        Files.write(tmp.resolve("storage.uidat.bak"), new byte[] {9});
        ScriptStorage empty = open(f, ScriptStorage.Limits.DEFAULT);
        assertEquals(0, empty.size());
        assertNotNull(empty.takeLoadWarning());
        try (var files = Files.list(tmp)) {
            assertTrue(files.anyMatch(p -> p.getFileName().toString().startsWith("storage.uidat.broken-")), "깨진 파일은 옆으로 옮겨 둔다");
        }
    }

    @Test
    void anInterruptedWriteLeavesTheOldFileIntact() throws Exception {
        Path f = tmp.resolve("storage.uidat");
        ScriptStorage s = open(f, ScriptStorage.Limits.DEFAULT);
        s.set("v", "old", null);
        s.save();
        Files.write(tmp.resolve("storage.uidat123.tmp"), new byte[] {1, 2});   // 쓰다 만 임시 파일
        assertEquals("old", open(f, ScriptStorage.Limits.DEFAULT).get("v"));
    }

    @Test
    void limitsAreEnforcedOnWritesOnly() throws Exception {
        Path f = tmp.resolve("storage.uidat");
        ScriptStorage s = open(f, new ScriptStorage.Limits(200, 3, 1000, 5000));
        s.set("a", "x".repeat(50), null);
        ScriptDom.DomError e = assertThrows(ScriptDom.DomError.class, () -> s.set("b", "x".repeat(500), null));
        assertEquals("QuotaExceededError", e.domName());
        assertNull(s.get("b"), "한도를 넘는 쓰기는 맵을 바꾸지 않는다");
        s.set("b", 1.0, null);
        s.set("c", 2.0, null);
        assertEquals("QuotaExceededError", assertThrows(ScriptDom.DomError.class, () -> s.set("d", 3.0, null)).domName(), "항목 수");
        assertEquals("TypeError", assertThrows(ScriptDom.DomError.class, () -> s.set("o", new Object(), null)).domName());
        assertEquals("QuotaExceededError", assertThrows(ScriptDom.DomError.class, () -> s.set("k".repeat(300), 1.0, null)).domName());
        s.save();

        ScriptStorage tighter = open(f, new ScriptStorage.Limits(40, 3, 1000, 5000));
        assertEquals(3, tighter.size(), "한도를 낮춰도 기존 데이터는 불러온다");
        assertThrows(ScriptDom.DomError.class, () -> tighter.set("a", "x".repeat(60), null), "늘리는 쓰기는 거부");
        tighter.set("a", "short", null);
        tighter.remove("b", null);
        assertEquals("short", tighter.get("a"), "줄이기와 지우기는 된다");
    }

    @Test
    void savingIsDebouncedButNeverStarvedByContinuousWrites() {
        ScriptStorage s = open(tmp.resolve("storage.uidat"), new ScriptStorage.Limits(1 << 20, 100, 1000, 5000));
        s.set("k", 1.0, null);
        assertEquals(2000, s.dueAt(), "마지막 변경 + 1초");
        now[0] = 1500;
        s.set("k", 2.0, null);
        assertFalse(s.pollSave(2400), "계속 바뀌면 기다린다");
        assertEquals(2500, s.dueAt());
        for (long t = 1600; t <= 6000; t += 400) {                   // 1초가 지나기 전에 계속 바꾼다
            now[0] = t;
            s.set("k", (double) t, null);
        }
        assertEquals(6000, s.dueAt(), "첫 변경 + 5초면 바뀌는 중이어도 저장한다");
        assertTrue(s.pollSave(6000));
        assertEquals(-1, s.dueAt());
    }

    @Test
    void theRegistrySharesOneInstancePerFile() {
        try {
            Path f = tmp.resolve("shared.uidat");
            assertSame(StorageRegistry.local(f), StorageRegistry.local(tmp.resolve("x/../shared.uidat")));
            StorageRegistry.local(f).set("k", "v", null);
            StorageRegistry.flushAll();
            assertTrue(Files.isRegularFile(f));
        } finally {
            StorageRegistry.resetForTests();
        }
    }

    @Test
    void storageFilesAreRecognized() {
        for (String n : List.of("storage.uidat", "a/b/storage.uidat.bak", "storage.uidat123.tmp", "storage.uidat.broken-1", "x.uidat")) {
            assertTrue(StorageRegistry.isStorageFile(n), n);
        }
        assertFalse(StorageRegistry.isStorageFile("main.uijs"));
    }

    // ---- 저장 위치 ----

    @Test
    void locationsDependOnWhereTheUiCameFrom() throws Exception {
        Path config = tmp.resolve("config");
        Path packs = tmp.resolve("uiuxpacks");
        Path folder = packs.resolve("shop");
        Files.createDirectories(folder);
        Files.writeString(folder.resolve("manifest.json"), "{\"format\": 1, \"name\": \"Shop\"}");
        Files.writeString(folder.resolve("index.uiml"), "<screen/>");
        UiPacks.rescan(packs, List.of());
        UiPack shop = UiPacks.get("packs:shop");
        assertNotNull(shop);
        assertEquals(folder.resolve("storage.uidat"), StorageLocations.local(shop.source(), config, "local"));
        assertEquals(config.resolve("storage.uidat"), StorageLocations.global(shop.source(), config, "local"));

        Path legacyDir = config.resolve("ui");
        assertEquals(legacyDir.resolve("storage.uidat"), StorageLocations.local(new LegacyDirSource(legacyDir), config, "local"));
        assertEquals(config.resolve("storage").resolve("builtin.uidat"), StorageLocations.local(new LegacyDirSource(null), config, "local"));

        Path serverRoot = tmp.resolve("server-cache");
        Files.createDirectories(serverRoot.resolve("arena"));
        Files.writeString(serverRoot.resolve("arena/manifest.json"), "{\"format\": 1, \"name\": \"Arena\"}");
        Files.writeString(serverRoot.resolve("arena/index.uiml"), "<screen/>");
        UiPacks.setServerRoot(serverRoot, Set.of());
        UiPack arena = UiPacks.all().stream().filter(p -> p.kind() == UiPack.Kind.SERVER).findFirst().orElseThrow();
        String key = StorageLocations.serverKey("play.example.com:25565");
        assertEquals("play.example.com_25565", key);
        Path serverLocal = StorageLocations.local(arena.source(), config, key);
        Path serverGlobal = StorageLocations.global(arena.source(), config, key);
        assertTrue(serverLocal.startsWith(config.resolve("storage/server/play.example.com_25565")), serverLocal.toString());
        assertEquals(config.resolve("storage/server/play.example.com_25565/global.uidat"), serverGlobal, "서버 팩은 로컬 전역 저장소를 못 본다");
    }

    @Test
    void worldStorageLivesInTheSaveOrPerServerAndPerPack() throws Exception {
        Path config = tmp.resolve("config");
        Path packs = tmp.resolve("uiuxpacks");
        Files.createDirectories(packs.resolve("shop"));
        Files.writeString(packs.resolve("shop/manifest.json"), "{\"format\": 1, \"name\": \"Shop\"}");
        Files.writeString(packs.resolve("shop/index.uiml"), "<screen/>");
        UiPacks.rescan(packs, List.of());
        UiPack shop = UiPacks.get("packs:shop");
        Path save = tmp.resolve("saves/My World");
        var sp = StorageLocations.WorldKey.singleplayer(save.resolve("."));
        var mp = StorageLocations.WorldKey.multiplayer(StorageLocations.serverKey("play.example.com:25565"));

        assertEquals(save.toAbsolutePath().normalize().resolve("better-uiux/packs_shop.uidat"), StorageLocations.world(shop.source(), config, sp), "싱글: 세이브 폴더 안");
        assertEquals(config.resolve("storage/world/play.example.com_25565/packs_shop.uidat"), StorageLocations.world(shop.source(), config, mp), "멀티: 서버마다");
        assertEquals(save.toAbsolutePath().normalize().resolve("better-uiux/ui.uidat"), StorageLocations.world(new LegacyDirSource(config.resolve("ui")), config, sp));
        assertEquals(config.resolve("storage/world/play.example.com_25565/mods/my_mod.uidat"), StorageLocations.worldMod("my_mod", config, mp), "모드(D42)");
        assertEquals(sp, StorageLocations.WorldKey.singleplayer(save), "세이브 경로는 정규화해 비교한다");

        Path serverRoot = tmp.resolve("server-cache");
        Files.createDirectories(serverRoot.resolve("arena"));
        Files.writeString(serverRoot.resolve("arena/manifest.json"), "{\"format\": 1, \"name\": \"Arena\"}");
        Files.writeString(serverRoot.resolve("arena/index.uiml"), "<screen/>");
        UiPacks.setServerRoot(serverRoot, Set.of());
        UiPack arena = UiPacks.all().stream().filter(p -> p.kind() == UiPack.Kind.SERVER).findFirst().orElseThrow();
        Path mpArena = StorageLocations.world(arena.source(), config, mp);
        assertTrue(mpArena.startsWith(config.resolve("storage/server/play.example.com_25565/world")), "서버 팩은 서버 자리 아래 world/: " + mpArena);
        Path spArena = StorageLocations.world(arena.source(), config, sp);
        assertTrue(spArena.startsWith(save.toAbsolutePath().normalize().resolve("better-uiux/server")), "싱글의 서버 팩은 로컬 팩과 섞이지 않는다: " + spArena);
    }

    @Test
    void closingWorldStoresSavesAndReopensFromDisk() throws Exception {
        StorageRegistry.resetForTests();
        Path a = tmp.resolve("a/better-uiux/x.uidat"), b = tmp.resolve("b/better-uiux/x.uidat");
        ScriptStorage sa = StorageRegistry.world(a);
        sa.set("coins", 5.0, null);
        StorageRegistry.world(b).set("coins", 1.0, null);
        StorageRegistry.close(p -> p.startsWith(tmp.resolve("a").toAbsolutePath().normalize()));
        assertTrue(Files.isRegularFile(a), "나가는 월드는 바로 쓴다");
        ScriptStorage again = StorageRegistry.world(a);
        assertNotSame(sa, again, "닫은 저장소는 잊고 다시 읽는다");
        assertEquals(5.0, again.get("coins"));
        assertSame(StorageRegistry.world(b), StorageRegistry.world(b), "다른 월드는 그대로");
        var data = new WorldData(again);
        data.set("name", "Steve");
        data.set("n", 3);
        assertEquals("Steve", data.getString("name", null));
        assertEquals(3.0, data.getNumber("n", 0));
        data.set("name", null);
        assertFalse(data.has("name"));
        assertThrows(IllegalArgumentException.class, () -> data.set("o", new Object()));
        StorageRegistry.resetForTests();
    }

    @Test
    void serverKeysAndPackIdsCannotEscapeTheStorageFolder() {
        for (String evil : List.of("../../etc", "..\\..\\x", "/abs/path", "C:\\Windows", "a/../../b", "....", "")) {
            String s = StorageLocations.safe(evil);
            assertFalse(s.contains("/") || s.contains("\\") || s.contains("..") || s.contains(":"), evil + " → " + s);
            assertFalse(s.isEmpty());
        }
        assertEquals("local", StorageLocations.serverKey(null));
    }
}
