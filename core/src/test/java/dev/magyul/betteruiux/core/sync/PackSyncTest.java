package dev.magyul.betteruiux.core.sync;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiDocumentLoader;
import dev.magyul.betteruiux.core.doc.source.UiLocation;
import dev.magyul.betteruiux.core.doc.source.UiPack;
import dev.magyul.betteruiux.core.doc.source.UiPacks;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.sync.SyncMessage.BundleManifest;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** UI 팩의 서버 동기화: id 규칙, 서버 번들 만들기, 없는 팩만 받기, 서버 팩 등록, 큰 발행, 스크립트 동의. */
class PackSyncTest {
    @TempDir Path dir;

    @AfterEach
    void closePacks() {
        UiPacks.setServerRoot(null, Set.of());
        UiPacks.rescan(null, List.of());
    }

    private static void write(Path root, String rel, String text) throws IOException {
        Path f = root.resolve(rel);
        Files.createDirectories(f.getParent());
        Files.writeString(f, text);
    }

    private static void pack(Path root, String manifest) throws IOException {
        write(root, "manifest.json", manifest);
        write(root, "index.uiml", "<screen><link href='css/main.uicss'/><label id='x' class='a' text='hi'/><image id='i' src='img/a.png'/></screen>");
        write(root, "css/main.uicss", ".a { color: red }");
        write(root, "img/a.png", "png");
    }

    /** 디스크에 저장하는 캐시(클라이언트 글루의 DiskCache 와 같은 일을 한다). */
    static final class DirCache implements ClientSyncCore.BundleCache {
        final Path files;
        String hash = "";
        Predicate<String> wanted = p -> true;
        final List<String> received = new ArrayList<>();

        DirCache(Path files) { this.files = files; }

        public String bundleHash() { return hash; }

        public Map<String, byte[]> fileHashes() {
            Map<String, byte[]> out = new HashMap<>();
            if (!Files.isDirectory(files)) return out;
            try (var s = Files.walk(files)) {
                for (Path p : (Iterable<Path>) s.filter(Files::isRegularFile)::iterator) {
                    out.put(files.relativize(p).toString().replace('\\', '/'), Bundle.sha256(Files.readAllBytes(p)));
                }
            } catch (IOException e) {
                throw new AssertionError(e);
            }
            return out;
        }

        public void store(BundleManifest manifest, Map<String, byte[]> newFiles) {
            try {
                for (var e : newFiles.entrySet()) {
                    Path f = files.resolve(e.getKey());
                    Files.createDirectories(f.getParent());
                    Files.write(f, e.getValue());
                    received.add(e.getKey());
                }
            } catch (IOException e) {
                throw new AssertionError(e);
            }
            hash = manifest.hash();
        }

        public boolean wanted(String path) { return wanted.test(path); }
    }

    /** 클라이언트 ↔ 서버를 실제 코덱으로 잇는다. 클라이언트 틱마다 시간이 50ms 흐른다(게임과 같은 속도로 조각을 보낸다). */
    static final class Wire {
        final ServerSyncCore.ServerSession ss;
        final ClientSyncCore client;
        final List<SyncMessage> toClient = new ArrayList<>(), toServer = new ArrayList<>();
        final SyncIntegrationTest.Rec rec = new SyncIntegrationTest.Rec();
        long nanos;
        int clientTicks, current;

        Wire(ServerSyncCore server, ClientSyncCore.BundleCache cache) {
            ss = server.connect("p1", m -> toClient.add(SyncIntegrationTest.Link.wire(m)), () -> nanos);
            client = new ClientSyncCore(m -> toServer.add(SyncIntegrationTest.Link.wire(m)), cache, new ClientSyncCore.Listener() {
                public void onBundleReady(BundleManifest m, int policy) { rec.onBundleReady(m, policy); }
                public void onBundleCurrent() { current++; }
                public void onOpenUi(String id, Map<String, Object> p) { rec.onOpenUi(id, p); }
                public void onCloseUi(String id) { rec.onCloseUi(id); }
                public void onState(Map<String, Object> v) { rec.onState(v); }
                public void onDisabled(String r) { rec.onDisabled(r); }
                public void onPublishResult(int stage, boolean ok, dev.magyul.betteruiux.core.i18n.Msg message) { rec.publishResults.add(stage + ":" + ok + (ok ? "" : ":" + message)); }
            });
        }

        void pump() {
            for (int guard = 0; guard < 1_000_000; guard++) {
                if (!toServer.isEmpty()) {
                    ss.onMessage(toServer.remove(0));
                } else if (!toClient.isEmpty()) {
                    client.onMessage(toClient.remove(0));
                } else if (ss.pendingChunks() > 0) {
                    ss.tick();
                } else {
                    nanos += 50_000_000L;
                    clientTicks++;
                    client.tick();
                    if (toServer.isEmpty()) return;
                }
            }
            throw new AssertionError("pump 이 끝나지 않습니다");
        }
    }

    @Test
    void idsAndBundlePaths() {
        assertTrue(UiIds.valid("shop"));
        assertTrue(UiIds.valid("packs:shop/pages/buy"));
        assertTrue(UiIds.valid("my-mod:shop"));
        assertFalse(UiIds.valid("packs:shop/../x"));
        assertFalse(UiIds.valid("/shop"));
        assertFalse(UiIds.valid("shop/"));
        assertFalse(UiIds.valid("a//b"));
        assertFalse(UiIds.valid("a b"));
        assertFalse(UiIds.valid("a\\b"));

        assertNull(Bundle.checkPath("shop/manifest.json"));
        assertNull(Bundle.checkPath("_packs/packs/shop/manifest.json"));
        assertNotNull(Bundle.checkPath("shop/other.json"));
        assertNotNull(Bundle.checkPath("shop/manifest.json.bak"));
        assertEquals("packs:shop", Bundle.sharedPackId("_packs/packs/shop/index.uiml"));
        assertEquals("my-mod:shop", Bundle.sharedPackId("_packs/my-mod/shop/a/b.uiml"));
        assertNull(Bundle.sharedPackId("shop/index.uiml"));
        assertNull(Bundle.sharedPackId("_packs/packs/shop"));
    }

    @Test
    void serverBundleCollectsServerUiAndSharedPacks() throws Exception {
        Path serverUi = dir.resolve("server-ui"), packsDir = dir.resolve("uiuxpacks"), mod = dir.resolve("mod/uiux");
        write(serverUi, "flat.uiml", "<screen/>");
        write(serverUi, "sub/note.txt", "x");                            // 허용하지 않는 형식
        pack(serverUi.resolve("shop"), "{\"format\": 1}");
        pack(serverUi.resolve("broken"), "{\"format\": 9}");
        write(serverUi, "_packs/packs/evil/index.uiml", "<screen/>");    // 예약 폴더
        Path zipSrc = dir.resolve("zipsrc");
        pack(zipSrc, "{\"format\": 1}");
        try (OutputStream out = Files.newOutputStream(serverUi.resolve("zipped.zip")); ZipOutputStream z = new ZipOutputStream(out);
             var walk = Files.walk(zipSrc)) {
            for (Path p : (Iterable<Path>) walk.filter(Files::isRegularFile)::iterator) {
                z.putNextEntry(new ZipEntry("zipped-1.0/" + zipSrc.relativize(p).toString().replace('\\', '/')));
                z.write(Files.readAllBytes(p));
                z.closeEntry();
            }
        }
        pack(packsDir.resolve("local"), "{\"format\": 1}");
        write(packsDir.resolve("local"), "readme.md", "x");              // 그 파일만 빠진다
        pack(mod.resolve("modpack"), "{\"format\": 1}");

        ServerBundleBuilder.Result r = ServerBundleBuilder.build(serverUi, true, packsDir, List.of(new UiPacks.ModRoot("my-mod", mod)));
        Set<String> paths = r.files().keySet();
        assertTrue(paths.containsAll(List.of("flat.uiml", "shop/manifest.json", "shop/index.uiml", "shop/css/main.uicss", "shop/img/a.png",
                "zipped/manifest.json", "zipped/css/main.uicss",
                "_packs/packs/local/manifest.json", "_packs/packs/local/img/a.png", "_packs/my-mod/modpack/index.uiml")), paths.toString());
        assertFalse(paths.stream().anyMatch(p -> p.startsWith("broken/") || p.contains("evil") || p.endsWith(".txt") || p.endsWith(".md")), paths.toString());
        assertEquals(3, r.warnings().size(), r.warnings().toString());   // note.txt, _packs/…, broken
        Bundle.manifestOf(r.files());                                    // 번들 검사를 통과한다

        ServerBundleBuilder.Result off = ServerBundleBuilder.build(serverUi, false, packsDir, List.of());
        assertFalse(off.files().keySet().stream().anyMatch(p -> p.startsWith("_packs/")));
        assertTrue(off.files().containsKey("shop/index.uiml"));
        assertTrue(ServerBundleBuilder.build(dir.resolve("none"), true, null, List.of()).files().isEmpty());
    }

    @Test
    void sharedPackOverTheBundleLimitIsDroppedWhole() throws Exception {
        Path packsDir = dir.resolve("uiuxpacks");
        pack(packsDir.resolve("a_small"), "{\"format\": 1}");
        pack(packsDir.resolve("b_huge"), "{\"format\": 1}");
        byte[] blob = new byte[6 * 1024 * 1024];
        for (String n : List.of("1.png", "2.png", "3.png")) Files.write(packsDir.resolve("b_huge/img/" + n), blob);   // 18MB > 16MB
        pack(packsDir.resolve("c_small"), "{\"format\": 1}");
        ServerBundleBuilder.Result r = ServerBundleBuilder.build(null, true, packsDir, List.of());
        assertFalse(r.files().keySet().stream().anyMatch(p -> p.contains("b_huge")));
        assertTrue(r.files().containsKey("_packs/packs/a_small/index.uiml"));
        assertTrue(r.files().containsKey("_packs/packs/c_small/index.uiml"));   // 큰 팩 뒤의 팩은 그대로 실린다
        assertEquals(1, r.warnings().size(), r.warnings().toString());
        assertTrue(r.warnings().get(0).contains("packs:b_huge"));
    }

    @Test
    void clientFetchesOnlyPacksItDoesNotHave() throws Exception {
        Path serverUi = dir.resolve("server-ui"), packsDir = dir.resolve("uiuxpacks");
        pack(serverUi.resolve("shop"), "{\"format\": 1}");
        pack(packsDir.resolve("have"), "{\"format\": 1}");
        pack(packsDir.resolve("lack"), "{\"format\": 1}");
        ServerSyncCore server = new ServerSyncCore(0);
        server.setBundle(ServerBundleBuilder.build(serverUi, true, packsDir, List.of()).files());

        DirCache cache = new DirCache(dir.resolve("cache/files"));
        cache.wanted = p -> !"packs:have".equals(Bundle.sharedPackId(p));        // 클라이언트에 packs:have 가 이미 있다
        Wire w = new Wire(server, cache);
        w.client.connected();
        w.pump();
        assertEquals(1, w.rec.ready);
        assertTrue(cache.received.contains("shop/index.uiml"));
        assertTrue(cache.received.contains("_packs/packs/lack/index.uiml"));
        assertFalse(cache.received.stream().anyMatch(p -> p.contains("/have/")), cache.received.toString());
        assertEquals(0, w.rec.disabled);

        // 다시 접속: 받지 않은 파일이 있어도 번들 해시가 같으니 아무것도 다시 받지 않는다
        cache.received.clear();
        Wire again = new Wire(server, cache);
        again.client.connected();
        again.pump();
        assertTrue(cache.received.isEmpty());
        assertEquals(1, again.current);                                          // "캐시가 최신" 통지
        assertEquals(0, again.rec.ready);

        // 로컬 팩이 없어졌다(캐시가 해시를 비운다): 목록을 다시 받아 빠져 있던 팩을 받는다
        cache.wanted = p -> true;
        cache.hash = "";
        Wire third = new Wire(server, cache);
        third.client.connected();
        third.pump();
        assertTrue(cache.received.contains("_packs/packs/have/index.uiml"));
        assertFalse(cache.received.contains("shop/index.uiml"));                 // 이미 가진 파일은 다시 받지 않는다
    }

    @Test
    void serverPacksRegisterReadOnlyUnderTheirIds() throws Exception {
        Path cache = dir.resolve("cache/files"), local = dir.resolve("uiuxpacks");
        pack(cache.resolve("shop"), "{\"format\": 1, \"hud\": [\"index.uiml\"], \"dependencies\": [\"packs:shared\", \"packs:mine\"]}");
        write(cache.resolve("shop"), "deps.uiml", "<screen><link href='packs:shared/css/main.uicss'/><link href='packs:mine/css/main.uicss'/></screen>");
        write(cache, "flat.uiml", "<screen/>");
        write(cache, "plainfolder/a.uiml", "<screen/>");                         // manifest 없는 폴더: 팩이 아니다(문제로 세지 않는다)
        pack(cache.resolve("_packs/packs/shared"), "{\"format\": 1}");
        pack(cache.resolve("_packs/packs/stale"), "{\"format\": 1}");           // 서버가 더 이상 배포하지 않는 팩
        pack(cache.resolve("_packs/packs/mine"), "{\"format\": 1, \"name\": \"server copy\"}");
        pack(local.resolve("mine"), "{\"format\": 1, \"name\": \"local copy\"}");
        UiPacks.rescan(local, List.of());
        List<String> problems = UiPacks.setServerRoot(cache, Set.of("packs:shared", "packs:mine"));
        assertTrue(problems.isEmpty(), problems.toString());

        UiPack shop = UiPacks.get("server:shop");
        assertEquals(UiPack.Kind.SERVER, shop.kind());
        assertFalse(shop.writable());
        assertThrows(IOException.class, () -> shop.source().write("index.uiml", "<screen/>"));
        assertTrue(shop.source().watchRoot().isPresent());                       // 번들이 갱신되면 다시 읽는다
        assertEquals(UiPack.Kind.SERVER, UiPacks.get("packs:shared").kind());
        assertNull(UiPacks.get("packs:stale"));
        assertEquals("local copy", UiPacks.get("packs:mine").manifest().name()); // 로컬 팩이 이긴다
        assertTrue(UiPacks.hudIds().isEmpty());                                  // 서버 팩의 hud 는 무시

        UiLocation loc = UiPacks.locate("server:shop");
        UiDocument d = UiDocumentLoader.load(loc, new FixedMetrics());
        d.layout(100, 100);
        assertTrue(d.warnings().isEmpty(), d.warnings().toString());
        assertEquals("red", d.findById("x").style.get("color"));
        assertEquals("uipack://server/shop/img/a.png", d.findById("i").style.get("src"));   // 번들에 실린 이미지
        assertArrayEquals("png".getBytes(StandardCharsets.UTF_8), UiPacks.readAsset("uipack://server/shop/img/a.png", 100));

        // 서버 팩은 서버가 배포한 팩만 참조할 수 있다(로컬 팩으로 대체된 경우 포함)
        UiDocument deps = UiDocumentLoader.load(UiPacks.locate("server:shop/deps"), new FixedMetrics());
        assertTrue(deps.warnings().isEmpty(), deps.warnings().toString());
        UiPacks.setServerRoot(cache, Set.of("packs:shared"));                    // packs:mine 은 이제 배포하지 않는다 → 순수 로컬 팩
        deps = UiDocumentLoader.load(UiPacks.locate("server:shop/deps"), new FixedMetrics());
        assertEquals(1, deps.warnings().size(), deps.warnings().toString());

        UiPacks.setServerRoot(null, Set.of());                                   // 접속 종료
        assertNull(UiPacks.get("server:shop"));
        assertNull(UiPacks.get("packs:shared"));
        assertNotNull(UiPacks.get("packs:mine"));
    }

    /** 발행 받는 쪽: 서버 글루와 같은 확인을 한다. */
    static final class Pub implements ServerSyncCore.Publisher {
        final ServerSyncCore core;
        Map<String, byte[]> last;

        Pub(ServerSyncCore core) { this.core = core; }

        public boolean mayPublish(String playerId) { return true; }

        public dev.magyul.betteruiux.core.i18n.Msg checkPublish(String playerId, BundleManifest m) { return ServerBundleBuilder.checkPublish(core.bundle().files(), m); }

        public void publish(String playerId, Map<String, byte[]> files) throws SyncException {
            last = files;
            Map<String, byte[]> all = new LinkedHashMap<>(core.bundle().files());
            all.putAll(files);
            core.setBundle(all);
        }
    }

    @Test
    void largePackPublishGoesThroughAtGameSpeed() throws Exception {
        ServerSyncCore server = new ServerSyncCore(0);
        Pub pub = new Pub(server);
        server.setPublisher(pub);
        Wire w = new Wire(server, new DirCache(dir.resolve("c")));
        w.client.connected();
        w.pump();

        // 15MB 남짓: 8MB(파일 상한) 하나 + 여러 크기의 파일들 + 작은 UI 파일 200개
        Random rnd = new Random(7);
        Map<String, byte[]> files = new LinkedHashMap<>();
        files.put("big/manifest.json", "{\"format\": 1}".getBytes(StandardCharsets.UTF_8));
        for (int size : new int[] {SyncLimits.MAX_FILE_BYTES, 4 * 1024 * 1024, 3 * 1024 * 1024 - 5, SyncLimits.CHUNK, SyncLimits.CHUNK + 1, 1, 0}) {
            byte[] b = new byte[size];
            rnd.nextBytes(b);
            files.put("big/img/" + size + ".png", b);
        }
        for (int i = 0; i < 200; i++) files.put("big/pages/p" + i + ".uiml", ("<screen><label text='" + i + "'/></screen>").getBytes(StandardCharsets.UTF_8));
        long total = files.values().stream().mapToLong(b -> b.length).sum();
        assertTrue(total > 15L * 1024 * 1024 && total <= SyncLimits.MAX_PUBLISH_BYTES, "크기 " + total);

        int before = w.clientTicks;
        assertTrue(w.client.publish(files));
        w.pump();
        assertEquals(List.of("0:true", "1:true"), w.rec.publishResults);
        assertFalse(w.ss.disabled());                                            // 수신 제한에 걸리지 않았다
        assertTrue(w.client.active());
        assertFalse(w.client.publishing());
        assertEquals(files.keySet(), pub.last.keySet());
        for (var e : files.entrySet()) assertArrayEquals(e.getValue(), pub.last.get(e.getKey()), e.getKey());
        int ticks = w.clientTicks - before;
        assertTrue(ticks < 20 * 20, "16MB 는 20초 안에 올라가야 한다: " + ticks + "틱");

        // 위반이 한 번도 없었는지: 위반 10번까지는 꺼지지 않으므로, 남은 여유를 다 써도 꺼지지 않는지로 확인한다
        for (int i = 0; i < ServerSyncCore.MAX_VIOLATIONS; i++) w.ss.protocolViolation("test");
        assertFalse(w.ss.disabled(), "발행 중에 위반이 쌓였다");
    }

    @Test
    void publishIsRefusedBeforeUploadWhenItCannotWork() throws Exception {
        ServerSyncCore server = new ServerSyncCore(0);
        Pub pub = new Pub(server);
        server.setPublisher(pub);
        Map<String, byte[]> existing = new LinkedHashMap<>();
        byte[] six = new byte[6 * 1024 * 1024];
        existing.put("a.png", six);
        existing.put("b.png", six);
        server.setBundle(existing);                                              // 서버 번들에 이미 12MB
        Wire w = new Wire(server, new DirCache(dir.resolve("c")));
        w.client.connected();
        w.pump();

        // 받으면 번들 상한(16MB)을 넘는다: 올리기 전에 거절
        assertTrue(w.client.publish(Map.of("new.png", six)));
        w.pump();
        assertEquals(1, w.rec.publishResults.size());
        assertTrue(w.rec.publishResults.get(0).startsWith("0:false") && w.rec.publishResults.get(0).contains("크기 상한"), w.rec.publishResults.toString());
        assertNull(pub.last);
        // 같은 경로를 덮어쓰는 것은 크기가 늘지 않으니 된다
        w.rec.publishResults.clear();
        assertTrue(w.client.publish(Map.of("a.png", new byte[6 * 1024 * 1024])));
        w.pump();
        assertEquals(List.of("0:true", "1:true"), w.rec.publishResults);

        // 예약 폴더에는 발행할 수 없다
        w.rec.publishResults.clear();
        assertTrue(w.client.publish(Map.of("_packs/packs/x/index.uiml", new byte[] {1})));
        w.pump();
        assertTrue(w.rec.publishResults.get(0).startsWith("0:false"), w.rec.publishResults.toString());

        // 파일 목록이 패킷 하나(32KB)에 들어가지 않으면 보내기 전에 거절한다
        Map<String, byte[]> longPaths = new LinkedHashMap<>();
        String deep = ("d".repeat(40) + "/").repeat(5);
        for (int i = 0; i < 200; i++) longPaths.put(deep + "f" + i + ".uiml", new byte[] {1});
        SyncException e = assertThrows(SyncException.class, () -> w.client.publish(longPaths));
        assertTrue(e.getMessage().contains("파일 목록"), e.getMessage());
        assertFalse(w.client.publishing());

        // 보통 길이의 경로 256개는 들어간다
        Map<String, byte[]> many = new LinkedHashMap<>();
        for (int i = 0; i < SyncLimits.MAX_PUBLISH_FILES; i++) many.put("pack/pages/section" + (i % 8) + "/page" + i + ".uiml", new byte[] {1});
        assertTrue(SyncCodec.encode(new SyncMessage.PublishBegin(Bundle.manifestOf(many))).length <= SyncLimits.MAX_C2S);
    }

    @Test
    void consentDecisionCodecAndStore() throws Exception {
        var ask = ScriptConsent.Setting.ASK;
        var opt = ScriptConsent.Mode.OPTIONAL;
        var req = ScriptConsent.Mode.REQUIRED;
        assertEquals(ScriptConsent.Decision.ASK, ScriptConsent.decide(ask, opt, null, true));
        assertEquals(ScriptConsent.Decision.ALLOW, ScriptConsent.decide(ask, req, true, true));
        assertEquals(ScriptConsent.Decision.DECLINE, ScriptConsent.decide(ask, opt, false, true));
        assertEquals(ScriptConsent.Decision.ASK, ScriptConsent.decide(ask, req, false, true));           // 필수 서버의 거절은 다시 묻는다
        assertEquals(ScriptConsent.Decision.ALLOW, ScriptConsent.decide(ScriptConsent.Setting.ALWAYS, req, null, true));
        assertEquals(ScriptConsent.Decision.DECLINE_DISABLED, ScriptConsent.decide(ScriptConsent.Setting.NEVER, req, true, true));
        assertEquals(ScriptConsent.Decision.DECLINE_NO_RUNTIME, ScriptConsent.decide(ScriptConsent.Setting.ALWAYS, opt, true, false));
        assertEquals(ScriptConsent.Setting.ASK, ScriptConsent.Setting.parse(null));
        assertEquals(ScriptConsent.Setting.ALWAYS, ScriptConsent.Setting.parse("true"));
        assertEquals(ScriptConsent.Setting.NEVER, ScriptConsent.Setting.parse(" False "));
        assertEquals(ScriptConsent.Mode.OFF, ScriptConsent.Mode.parse("nonsense"));
        assertEquals(req, ScriptConsent.Mode.parse("Required"));

        // 필수가 아니면 어떤 답이든 들여보낸다. 필수면 허용만.
        for (int reply = 0; reply <= 3; reply++) assertNull(ScriptConsent.refusal(opt, reply));
        assertNull(ScriptConsent.refusal(req, ScriptConsent.ACCEPTED));
        assertNotNull(ScriptConsent.refusal(req, ScriptConsent.DECLINED));
        assertTrue(ScriptConsent.refusal(req, ScriptConsent.NO_RUNTIME).text().contains("런타임"));
        assertTrue(ScriptConsent.refusal(req, ScriptConsent.DISABLED_BY_CONFIG).text().contains("allowScripts"));

        ScriptConsent.Request r = ScriptConsent.decodeRequest(ScriptConsent.encodeRequest(new ScriptConsent.Request(req, "상점 UI 에 필요합니다§c!")));
        assertEquals(req, r.mode());
        assertEquals("상점 UI 에 필요합니다c!", r.message());                    // 서식 코드는 뺀다
        assertEquals(ScriptConsent.MAX_MESSAGE, ScriptConsent.decodeRequest(ScriptConsent.encodeRequest(new ScriptConsent.Request(opt, "가".repeat(999)))).message().length());
        assertThrows(SyncException.class, () -> ScriptConsent.decodeRequest(new byte[] {9, 0, 0}));
        assertThrows(SyncException.class, () -> ScriptConsent.decodeRequest(new byte[0]));
        assertEquals(ScriptConsent.NO_RUNTIME, ScriptConsent.decodeReply(ScriptConsent.encodeReply(ScriptConsent.NO_RUNTIME)));
        assertThrows(SyncException.class, () -> ScriptConsent.decodeReply(new byte[] {7}));
        assertThrows(SyncException.class, () -> ScriptConsent.decodeReply(new byte[] {1, 1}));

        ScriptConsent.Store store = new ScriptConsent.Store(dir.resolve("cfg/server-consent.toml"));
        assertNull(store.get("play.example.com"));
        store.put("play.example.com", true);
        store.put("10.0.0.1_25565", false);
        assertEquals(true, new ScriptConsent.Store(dir.resolve("cfg/server-consent.toml")).get("play.example.com"));
        assertEquals(false, store.get("10.0.0.1_25565"));
        assertTrue(store.remove("play.example.com"));
        assertFalse(store.remove("play.example.com"));
        assertNull(store.get("play.example.com"));
        store.clear();
        assertTrue(store.all().isEmpty());
        Files.writeString(dir.resolve("cfg/server-consent.toml"), "garbage\n\"a\" = \"maybe\"\n\"b\" = \"allow\"\n");
        assertEquals(Map.of("b", true), store.all());
    }
}
