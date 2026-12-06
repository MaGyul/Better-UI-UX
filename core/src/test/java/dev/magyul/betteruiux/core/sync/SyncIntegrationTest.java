package dev.magyul.betteruiux.core.sync;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.sync.SyncMessage.BundleManifest;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 클라이언트 ↔ 서버 코어를 실제 바이너리 코덱으로 이어 붙여 시나리오 단위로 검증한다(네트워크만 메모리). */
class SyncIntegrationTest {
    /** 메모리 캐시. */
    static final class MemCache implements ClientSyncCore.BundleCache {
        String hash = "";
        final Map<String, byte[]> files = new HashMap<>();
        int stores;

        public String bundleHash() { return hash; }

        public Map<String, byte[]> fileHashes() {
            Map<String, byte[]> m = new HashMap<>();
            files.forEach((k, v) -> m.put(k, Bundle.sha256(v)));
            return m;
        }

        public void store(BundleManifest manifest, Map<String, byte[]> newFiles) {
            stores++;
            files.keySet().retainAll(manifest.files().stream().map(SyncMessage.FileEntry::path).toList());
            files.putAll(newFiles);
            hash = manifest.hash();
        }
    }

    static final class Rec implements ClientSyncCore.Listener {
        int ready, disabled;
        String disabledReason;
        final List<String> opened = new ArrayList<>(), closed = new ArrayList<>();
        Map<String, Object> state = Map.of();

        public void onBundleReady(BundleManifest m, int policy) { ready++; }
        public void onOpenUi(String id, Map<String, Object> p) { opened.add(id); }
        public void onCloseUi(String id) { closed.add(id); }
        public void onState(Map<String, Object> v) { state = v; }
        public void onDisabled(String r) { disabled++; disabledReason = r; }
        final List<String> publishResults = new ArrayList<>();
        public void onPublishResult(int stage, boolean ok, dev.magyul.betteruiux.core.i18n.Msg message) { publishResults.add(stage + ":" + ok); }
    }

    /** 한 연결: 양쪽 메시지를 인코딩→디코딩해서 큐로 전달한다. */
    static final class Link {
        final ServerSyncCore server;
        final MemCache cache = new MemCache();
        final Rec rec = new Rec();
        final List<SyncMessage> toClient = new ArrayList<>(), toServer = new ArrayList<>();
        long now;
        ServerSyncCore.ServerSession ss;
        ClientSyncCore client;

        Link(ServerSyncCore server) {
            this.server = server;
            ss = server.connect("p1", m -> toClient.add(wire(m)), () -> now);
            client = new ClientSyncCore(m -> toServer.add(wire(m)), cache, rec);
        }

        static SyncMessage wire(SyncMessage m) {
            try {
                return SyncCodec.decode(SyncCodec.encode(m));
            } catch (SyncException e) {
                throw new AssertionError(e);
            }
        }

        /** 양쪽에 쌓인 메시지를 더 없을 때까지(서버 틱 포함) 주고받는다. */
        void pump() {
            for (int guard = 0; guard < 100000; guard++) {
                if (!toServer.isEmpty()) {
                    ss.onMessage(toServer.remove(0));
                    continue;
                }
                if (!toClient.isEmpty()) {
                    client.onMessage(toClient.remove(0));
                    continue;
                }
                if (ss.pendingChunks() > 0) {
                    ss.tick();
                    continue;
                }
                client.tick();
                if (!toServer.isEmpty()) continue;
                return;
            }
            throw new AssertionError("pump 이 끝나지 않습니다");
        }
    }

    static Map<String, byte[]> files(String... kv) {
        Map<String, byte[]> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put(kv[i], kv[i + 1].getBytes(StandardCharsets.UTF_8));
        return m;
    }

    @Test
    void firstJoinDownloadsBundleThenCachedJoinSkipsIt() throws Exception {
        ServerSyncCore s = new ServerSyncCore(0);
        byte[] big = new byte[SyncLimits.CHUNK * 3 + 17];
        for (int i = 0; i < big.length; i++) big[i] = (byte) (i * 31);
        Map<String, byte[]> f = files("shop.uiml", "<ui/>");
        f.put("img/big.png", big);
        s.setBundle(f);

        Link a = new Link(s);
        a.client.connected();
        a.pump();
        assertTrue(a.client.active());
        assertEquals(1, a.rec.ready);
        assertArrayEquals(big, a.cache.files.get("img/big.png"));
        assertEquals(s.bundle().manifest().hash(), a.cache.hash);

        // 같은 캐시로 다시 접속: 파일 전송 없이 준비 완료(서버는 해시가 같으면 매니페스트도 보내지 않는다)
        Link b = new Link(s);
        b.cache.hash = a.cache.hash;
        b.cache.files.putAll(a.cache.files);
        b.client.connected();
        b.pump();
        assertTrue(b.client.active());
        assertEquals(0, b.cache.stores);
    }

    @Test
    void changedFileDownloadsOnlyThatFile() throws Exception {
        ServerSyncCore s = new ServerSyncCore(0);
        s.setBundle(files("a.uiml", "<ui id='a'/>", "b.uiml", "<ui id='b'/>"));
        Link a = new Link(s);
        a.client.connected();
        a.pump();

        s.setBundle(files("a.uiml", "<ui id='a'/>", "b.uiml", "<ui id='b2'/>"));
        Link b = new Link(s);
        b.cache.hash = a.cache.hash;
        b.cache.files.putAll(a.cache.files);
        b.client.connected();
        b.pump();
        assertEquals("<ui id='b2'/>", new String(b.cache.files.get("b.uiml"), StandardCharsets.UTF_8));
        assertEquals(1, b.rec.ready);
    }

    @Test
    void openStateAndAction() throws Exception {
        ServerSyncCore s = new ServerSyncCore(0);
        List<Object> got = new ArrayList<>();
        s.registerAction("buy", ActionSchema.none().with("item", ActionSchema.Arg.string(32)).with("n", ActionSchema.Arg.integer(1, 64)),
            (p, ui, args) -> got.add(p + ":" + ui + ":" + args.get("item") + "x" + args.get("n")));
        Link l = new Link(s);
        l.client.connected();
        l.pump();

        l.ss.set("coins", 100L);
        l.ss.open("shop", Map.of("tab", "weapons"));
        l.pump();
        assertEquals(List.of("shop"), l.rec.opened);
        assertEquals(100L, l.rec.state.get("coins"));

        assertTrue(l.client.sendAction("shop", "buy", Map.of("item", "sword", "n", 2L)));
        l.pump();
        assertEquals(List.of("p1:shop:swordx2"), got);

        // 서버가 닫으면 이후 동작은 거부
        l.ss.close("shop");
        l.pump();
        assertEquals(List.of("shop"), l.rec.closed);
        l.client.sendAction("shop", "buy", Map.of("item", "sword", "n", 1L));
        l.pump();
        assertEquals(1, got.size());
    }

    @Test
    void lateStateSnapshotOnReconnect() throws Exception {
        ServerSyncCore s = new ServerSyncCore(0);
        Link l = new Link(s);
        assertFalse(l.ss.set("k", "v"));     // 아직 인사 전: 보내지 않고 저장만(보내지 않았음을 돌려준다)
        assertTrue(l.toClient.isEmpty());
        l.client.connected();
        l.pump();
        assertEquals("v", l.rec.state.get("k"));
        assertTrue(l.ss.set("k", "w"));      // 인사 뒤: 보냈다
        l.pump();
        assertEquals("w", l.rec.state.get("k"));
    }

    @Test
    void serverWithoutClientModeNeverSends() throws Exception {
        ServerSyncCore s = new ServerSyncCore(0);
        Link l = new Link(s);                // 클라이언트가 인사를 안 함 = 모드 없음
        assertFalse(l.ss.open("shop", Map.of()));
        assertFalse(l.ss.set("k", 1L));
        assertTrue(l.toClient.isEmpty());
    }

    @Test
    void protocolMismatchDisablesBothSides() throws Exception {
        ServerSyncCore s = new ServerSyncCore(0);
        Link l = new Link(s);
        l.toServer.add(new SyncMessage.ClientHello(SyncLimits.PROTOCOL + 1, ""));
        l.pump();
        assertFalse(l.ss.active());
        // 서버 인사에 담긴 버전은 서버 것: 같으니 클라이언트가 활성, 서버는 비활성 → open 은 false
        assertFalse(l.ss.open("shop", Map.of()));

        Link m = new Link(s);
        m.client.onMessage(new SyncMessage.ServerHello(SyncLimits.PROTOCOL + 1, "", 0));
        assertFalse(m.client.active());
        assertEquals(1, m.rec.disabled);
        assertFalse(m.client.sendAction("shop", "buy", Map.of()));
    }

    @Test
    void maliciousServerIsRejectedAndSyncDisabled() throws Exception {
        ServerSyncCore s = new ServerSyncCore(0);
        Link l = new Link(s);
        l.client.connected();
        l.pump();

        // 요청하지 않은 조각
        l.client.onMessage(new SyncMessage.BundleChunk("evil.uiml", 0, 1, new byte[] {1}));
        assertEquals(1, l.rec.disabled);
        assertFalse(l.client.active());
        l.client.onMessage(new SyncMessage.OpenUi("shop", Map.of()));
        assertTrue(l.rec.opened.isEmpty());

        // 경로 탈출이 담긴 매니페스트
        Link n = new Link(s);
        n.client.onMessage(new SyncMessage.ServerHello(SyncLimits.PROTOCOL, "", 0));
        BundleManifest bad = new BundleManifest("00", List.of(new SyncMessage.FileEntry("../evil.uiml", Bundle.sha256(new byte[0]), 0)));
        n.client.onMessage(bad);
        assertEquals(1, n.rec.disabled);
        assertTrue(n.cache.files.isEmpty());
    }

    @Test
    void tamperedChunkIsRejected() throws Exception {
        ServerSyncCore s = new ServerSyncCore(0);
        s.setBundle(files("a.uiml", "<ui/>"));
        Link l = new Link(s);
        l.client.connected();
        // 수동으로 진행해 청크 내용을 바꾼다
        l.ss.onMessage(l.toServer.remove(0));
        l.client.onMessage(l.toClient.remove(0));                  // hello
        l.client.onMessage(l.toClient.remove(0));                  // manifest
        l.ss.onMessage(l.toServer.remove(0));                      // need
        l.ss.tick();
        SyncMessage.BundleChunk c = (SyncMessage.BundleChunk) l.toClient.remove(0);
        byte[] d = c.data().clone();
        d[0] ^= 1;
        l.client.onMessage(new SyncMessage.BundleChunk(c.path(), c.index(), c.total(), d));
        assertEquals(1, l.rec.disabled);
        assertTrue(l.cache.files.isEmpty());
    }

    @Test
    void buttonMashingIsDroppedButNotPunished() throws Exception {
        ServerSyncCore s = new ServerSyncCore(0);
        List<Object> got = new ArrayList<>();
        s.registerAction("ping", ActionSchema.none(), (p, ui, a) -> got.add(1));
        Link l = new Link(s);
        l.client.connected();
        l.pump();
        l.ss.open("ui", Map.of());
        l.pump();

        for (int i = 0; i < 100; i++) l.ss.onMessage(new SyncMessage.Action("ui", "ping", Map.of()));
        assertTrue(got.size() <= 10, "burst 한도를 넘어 처리됨: " + got.size());
        assertFalse(l.ss.disabled());
        int before = got.size();
        l.now += 10_000_000_000L;                 // 시간이 지나면 다시 처리된다
        l.ss.onMessage(new SyncMessage.Action("ui", "ping", Map.of()));
        assertEquals(before + 1, got.size());
    }

    @Test
    void repeatedInvalidActionsDisableButOldMistakesDecay() throws Exception {
        ServerSyncCore s = new ServerSyncCore(0);
        Link l = new Link(s);
        l.client.connected();
        l.pump();
        l.ss.open("ui", Map.of());
        l.pump();

        for (int i = 0; i < 5; i++) { l.ss.onMessage(new SyncMessage.Action("ui", "nope", Map.of())); l.now += 1_000_000_000L; }
        assertFalse(l.ss.disabled());
        l.now += 120_000_000_000L;                // 오래 조용했으면 기록이 지워진다
        for (int i = 0; i < 5; i++) { l.ss.onMessage(new SyncMessage.Action("ui", "nope", Map.of())); l.now += 1_000_000_000L; }
        assertFalse(l.ss.disabled());
        for (int i = 0; i < 20; i++) { l.ss.onMessage(new SyncMessage.Action("ui", "nope", Map.of())); l.now += 100_000_000L; }
        assertTrue(l.ss.disabled());
    }

    @Test
    void invalidActionsAreNotDispatched() throws Exception {
        ServerSyncCore s = new ServerSyncCore(0);
        List<Object> got = new ArrayList<>();
        s.registerAction("buy", ActionSchema.none().with("n", ActionSchema.Arg.integer(1, 5)), (p, ui, a) -> got.add(a));
        Link l = new Link(s);
        l.client.connected();
        l.pump();
        l.ss.open("ui", Map.of());
        l.pump();

        l.ss.onMessage(new SyncMessage.Action("ui", "buy", Map.of("n", 99L)));         // 범위 밖
        l.ss.onMessage(new SyncMessage.Action("ui", "buy", Map.of("n", 1L, "x", "y"))); // 모르는 인자
        l.ss.onMessage(new SyncMessage.Action("ui", "nope", Map.of()));                 // 미등록
        l.ss.onMessage(new SyncMessage.Action("other", "buy", Map.of("n", 1L)));        // 열리지 않은 UI
        assertTrue(got.isEmpty());
        l.ss.onMessage(new SyncMessage.Action("ui", "buy", Map.of("n", 3L)));
        assertEquals(1, got.size());
        assertNotNull(l.ss.openUis());
        assertNull(null);
    }

    @Test
    void actionLimitedToUisIsRefusedFromOtherUis() throws Exception {
        ServerSyncCore s = new ServerSyncCore(0);
        List<String> got = new ArrayList<>();
        s.registerAction("shop:buy", ActionSchema.none(), List.of("shop"), (p, ui, a) -> got.add("buy@" + ui));
        s.registerAction("any:ping", ActionSchema.none(), (p, ui, a) -> got.add("ping@" + ui));
        Link l = new Link(s);
        l.client.connected();
        l.pump();
        l.ss.open("shop", Map.of());
        l.ss.open("other", Map.of());
        l.pump();

        l.ss.onMessage(new SyncMessage.Action("other", "shop:buy", Map.of()));   // 열린 다른 화면에서 shop 전용 동작: 거절
        assertTrue(got.isEmpty());
        l.ss.onMessage(new SyncMessage.Action("shop", "shop:buy", Map.of()));
        l.ss.onMessage(new SyncMessage.Action("other", "any:ping", Map.of()));   // 제한 없는 동작은 열린 화면 어디서든, 처리기는 보낸 화면을 안다
        assertEquals(List.of("buy@shop", "ping@other"), got);
        // 거절은 위반으로 센다: 계속하면 꺼진다
        for (int i = 0; i < ServerSyncCore.MAX_VIOLATIONS + 1; i++) {
            l.ss.onMessage(new SyncMessage.Action("other", "shop:buy", Map.of()));
            l.now += 1_000_000_000L;                                              // 연타 한도에 걸리지 않게
        }
        assertTrue(l.ss.disabled());
        assertEquals(2, got.size());
    }

    @Test
    void registerActionRejectsBadUiIds() {
        ServerSyncCore s = new ServerSyncCore(0);
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> s.registerAction("a", ActionSchema.none(), List.of("bad id"), (p, ui, a) -> { }));
    }

    @Test
    void repeatedBundleRequestsAreQueuedOnlyOnce() throws Exception {
        ServerSyncCore s = new ServerSyncCore(0);
        s.setBundle(files("a.uiml", "<ui/>", "b.uiml", "<ui id='b'/>"));
        Link l = new Link(s);
        l.client.connected();
        l.ss.onMessage(l.toServer.remove(0));                      // hello
        l.client.onMessage(l.toClient.remove(0));                  // server hello
        l.client.onMessage(l.toClient.remove(0));                  // manifest → need
        SyncMessage.BundleNeed need = (SyncMessage.BundleNeed) l.toServer.remove(0);
        l.ss.onMessage(need);
        int queued = l.ss.pendingChunks();
        assertEquals(2, queued);

        // 같은 요청을 반복해도 다시 쌓이지 않는다(조각을 이미 보낸 뒤에도)
        for (int i = 0; i < 50; i++) l.ss.onMessage(need);
        assertEquals(queued, l.ss.pendingChunks());
        l.ss.tick();
        l.ss.onMessage(need);
        assertEquals(0, l.ss.pendingChunks());
        assertFalse(l.ss.disabled());
        l.pump();
        assertEquals(1, l.rec.ready);

        // 한 요청 안의 중복 경로는 위반: 계속하면 동기화가 꺼지고 쌓인 조각도 버린다
        Link m = new Link(s);
        m.client.connected();
        m.ss.onMessage(m.toServer.remove(0));
        m.ss.onMessage(new SyncMessage.BundleNeed(List.of("a.uiml")));
        assertEquals(1, m.ss.pendingChunks());
        for (int i = 0; i <= ServerSyncCore.MAX_VIOLATIONS; i++) m.ss.onMessage(new SyncMessage.BundleNeed(List.of("b.uiml", "b.uiml")));
        assertTrue(m.ss.disabled());
        assertEquals(0, m.ss.pendingChunks());
    }

    @Test
    void repeatedHelloIsAViolation() throws Exception {
        ServerSyncCore s = new ServerSyncCore(0);
        s.setBundle(files("a.uiml", "<ui/>"));
        Link l = new Link(s);
        l.client.connected();
        l.pump();
        assertEquals(1, l.rec.ready);

        // 인사를 다시 해도 매니페스트를 다시 보내지 않는다(그러면 같은 파일을 또 요청할 수 있다)
        l.ss.onMessage(new SyncMessage.ClientHello(SyncLimits.PROTOCOL, ""));
        assertTrue(l.toClient.isEmpty());
        for (int i = 0; i < ServerSyncCore.MAX_VIOLATIONS; i++) l.ss.onMessage(new SyncMessage.ClientHello(SyncLimits.PROTOCOL, ""));
        assertTrue(l.ss.disabled());
        assertTrue(l.toClient.isEmpty());
    }

    @Test
    void emptyBundleClearsTheOldClientCache() throws Exception {
        ServerSyncCore s = new ServerSyncCore(0);
        s.setBundle(files("shop.uiml", "<ui/>"));
        Link a = new Link(s);
        a.client.connected();
        a.pump();
        assertTrue(a.cache.files.containsKey("shop.uiml"));

        // 서버 번들이 비었다(server-ui 를 지웠거나 번들이 거절됐다): 지난 접속의 캐시 화면을 열면 안 된다
        s.setBundle(Map.of());
        Link b = new Link(s);
        b.cache.hash = a.cache.hash;
        b.cache.files.putAll(a.cache.files);
        b.client.connected();
        b.pump();
        assertTrue(b.client.active());
        assertTrue(b.cache.files.isEmpty());
        assertEquals(ServerSyncCore.ServerBundle.EMPTY.manifest().hash(), b.cache.hash);
        assertEquals(1, b.rec.ready);
    }

    /** 테스트용 발행 처리기: 권한 여부를 바꿀 수 있고, 받은 파일을 서버 번들에 합친다. */
    static final class TestPublisher implements ServerSyncCore.Publisher {
        boolean allowed = true;
        final ServerSyncCore core;
        final List<ServerSyncCore.ServerSession> sessions = new ArrayList<>();

        TestPublisher(ServerSyncCore core) { this.core = core; }

        public boolean mayPublish(String playerId) { return allowed; }

        public void publish(String playerId, Map<String, byte[]> files) throws SyncException {
            Map<String, byte[]> all = new LinkedHashMap<>();
            core.bundle().files().forEach(all::put);
            all.putAll(files);
            core.setBundle(all);
            for (var s : sessions) s.resync();
        }
    }

    @Test
    void clientClosingScreenStopsServerActions() throws Exception {
        ServerSyncCore s = new ServerSyncCore(0);
        List<Object> got = new ArrayList<>();
        s.registerAction("ping", ActionSchema.none(), (p, ui, a) -> got.add(1));
        Link l = new Link(s);
        l.client.connected();
        l.pump();
        l.ss.open("ui", Map.of());
        l.pump();
        l.client.sendAction("ui", "ping", Map.of());
        l.pump();
        assertEquals(1, got.size());
        l.client.closedUi("ui");
        l.pump();
        assertFalse(l.ss.openUis().contains("ui"));
        l.client.sendAction("ui", "ping", Map.of());
        l.pump();
        assertEquals(1, got.size());
    }

    @Test
    void publishRequiresPermissionAndUpdatesBundleForEveryone() throws Exception {
        ServerSyncCore s = new ServerSyncCore(0);
        s.setBundle(files("a.uiml", "<screen/>"));
        TestPublisher pub = new TestPublisher(s);
        s.setPublisher(pub);
        Link editor = new Link(s), viewer = new Link(s);
        pub.sessions.add(editor.ss);
        pub.sessions.add(viewer.ss);
        for (Link l : List.of(editor, viewer)) { l.client.connected(); l.pump(); }

        // 권한 없음: 거부되고 아무것도 바뀌지 않는다
        pub.allowed = false;
        assertTrue(editor.client.publish(files("b.uiml", "<screen id='b'/>")));
        editor.pump();
        assertEquals(List.of("0:false"), editor.rec.publishResults);
        assertEquals(1, s.bundle().files().size());

        // 권한 있음: 서버 번들에 합쳐지고, 접속 중인 다른 클라이언트도 새 파일을 받는다
        pub.allowed = true;
        editor.rec.publishResults.clear();
        assertTrue(editor.client.publish(files("b.uiml", "<screen id='b'/>", "style.uicss", ".x{}")));
        editor.pump();
        viewer.pump();
        assertEquals(List.of("0:true", "1:true"), editor.rec.publishResults);
        assertEquals(3, s.bundle().files().size());
        assertTrue(viewer.cache.files.containsKey("b.uiml"));
        assertTrue(viewer.cache.files.containsKey("style.uicss"));
        assertTrue(viewer.client.active());
    }

    @Test
    void publishLimitsAndBadFilesAreRejected() throws Exception {
        ServerSyncCore s = new ServerSyncCore(0);
        TestPublisher pub = new TestPublisher(s);
        s.setPublisher(pub);
        Link l = new Link(s);
        pub.sessions.add(l.ss);
        l.client.connected();
        l.pump();

        // 클라이언트가 스스로 큰 발행을 거부한다
        byte[] big = new byte[(int) SyncLimits.MAX_PUBLISH_BYTES + 1];
        boolean threw = false;
        try { l.client.publish(Map.of("big.png", big)); } catch (SyncException e) { threw = true; }
        assertTrue(threw);

        // 악의적인 클라이언트: 경로 탈출 / 조각을 보내지 않고 시작만 / 승인 없이 조각만
        l.ss.onMessage(new SyncMessage.PublishBegin(new BundleManifest("00", List.of(new SyncMessage.FileEntry("../evil.uiml", Bundle.sha256(new byte[0]), 0)))));
        l.ss.onMessage(new SyncMessage.BundleChunk("a.uiml", 0, 1, new byte[] {1}));
        l.pump();
        assertTrue(s.bundle().files().isEmpty());
        assertTrue(l.rec.publishResults.contains("0:false"));
    }

    /** 인사와 첫 목록까지 주고받고, 클라이언트가 보낸 요청은 서버에 아직 보내지 않는다(resync 와 엇갈린 요청). */
    private static List<SyncMessage> joinHoldingNeeds(Link l) {
        l.client.connected();
        l.ss.onMessage(l.toServer.remove(0));                                 // hello
        while (!l.toClient.isEmpty()) l.client.onMessage(l.toClient.remove(0));
        List<SyncMessage> held = new ArrayList<>(l.toServer);
        l.toServer.clear();
        assertFalse(held.isEmpty(), "첫 목록의 요청");
        return held;
    }

    @Test
    void needSentBeforeResyncForARemovedFileIsNotAViolation() throws Exception {
        // code-issues 8.10-6: 옛 목록으로 보낸 요청이 resync 뒤에 와도 위반이 아니고, 새 목록을 끝까지 받는다
        ServerSyncCore s = new ServerSyncCore(0);
        s.setBundle(files("a.uiml", "<a1/>", "b.uiml", "<b/>"));
        Link l = new Link(s);
        List<SyncMessage> held = joinHoldingNeeds(l);
        s.setBundle(files("a.uiml", "<a2/>"));
        l.ss.resync();
        l.toServer.addAll(0, held);                                            // 옛 요청이 새 목록보다 먼저 서버에 닿는다
        l.pump();
        assertEquals(0, l.ss.violationCount());
        assertEquals(0, l.rec.disabled);
        assertEquals(s.bundle().manifest().hash(), l.cache.hash);
        assertEquals("<a2/>", new String(l.cache.files.get("a.uiml"), StandardCharsets.UTF_8));
        assertNull(l.cache.files.get("b.uiml"));
    }

    @Test
    void lateNeedForAFileTheClientAlreadyHasIsDropped() throws Exception {
        // 클라이언트 캐시에 새 목록의 파일이 이미 있다: 옛 요청 때문에 서버가 보낸 그 파일의 조각은 버리고 끊지 않는다
        ServerSyncCore s = new ServerSyncCore(0);
        s.setBundle(files("a.uiml", "<a1/>", "b.uiml", "<b/>"));
        Link l = new Link(s);
        l.cache.files.put("a.uiml", "<a2/>".getBytes(StandardCharsets.UTF_8));
        List<SyncMessage> held = joinHoldingNeeds(l);
        s.setBundle(files("a.uiml", "<a2/>", "c.uiml", "<c/>"));
        l.ss.resync();
        l.toServer.addAll(0, held);
        l.pump();
        assertEquals(0, l.ss.violationCount());
        assertEquals(0, l.rec.disabled, l.rec.disabledReason);
        assertEquals(s.bundle().manifest().hash(), l.cache.hash);
        assertEquals("<c/>", new String(l.cache.files.get("c.uiml"), StandardCharsets.UTF_8));
        assertEquals("<a2/>", new String(l.cache.files.get("a.uiml"), StandardCharsets.UTF_8));
    }

    @Test
    void reopeningTheSameScreenKeepsItOpenAfterTheOldOneCloses() throws Exception {
        // code-issues 8.10-5: 열린 화면을 같은 id 로 다시 열면 클라이언트는 옛 화면의 닫힘을 알린다. 새 화면의 동작은 계속 받는다
        ServerSyncCore s = new ServerSyncCore(0);
        List<Object> got = new ArrayList<>();
        s.registerAction("ping", ActionSchema.none(), (p, ui, a) -> got.add(ui));
        Link l = new Link(s);
        l.client.connected();
        l.pump();
        l.ss.open("ui", Map.of());
        l.pump();
        l.ss.open("ui", Map.of("page", 2.0));                                  // 다시 연다
        l.pump();
        l.client.closedUi("ui");                                               // 옛 화면이 바뀌며 닫혔다
        l.pump();
        assertTrue(l.ss.openUis().contains("ui"));
        l.client.sendAction("ui", "ping", Map.of());
        l.pump();
        assertEquals(List.of("ui"), got);
        assertEquals(0, l.ss.violationCount());
        l.client.closedUi("ui");                                               // 새 화면도 닫혔다
        l.pump();
        assertFalse(l.ss.openUis().contains("ui"));
    }

    @Test
    void setBeforeHelloIsQueuedAndTheSessionSaysSo() throws Exception {
        // code-issues 8.16-2: 인사 전의 set 은 false 지만 값은 남는다. 명령은 awaitingHello 로 "모드가 없다" 와 구분한다
        ServerSyncCore s = new ServerSyncCore(0);
        Link l = new Link(s);
        assertTrue(l.ss.awaitingHello());
        assertFalse(l.ss.set("coins", 5L));
        l.client.connected();
        l.pump();
        assertFalse(l.ss.awaitingHello());
        assertEquals(5L, ((Number) l.rec.state.get("coins")).longValue());
    }
}
