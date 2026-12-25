package dev.magyul.betteruiux.core.sync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.sync.SyncMessage.DisplayClear;
import dev.magyul.betteruiux.core.sync.SyncMessage.DisplaySet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 서버 표시물(F13d)의 메시지, 한도, 다시 보내기. */
class DisplaySyncTest {
    private static final DisplayContent SHOP = DisplayContent.of("server:shop");
    private static final long SECOND = 1_000_000_000L;

    /** 클라이언트가 받은 것. */
    private static final class Seen implements ClientSyncCore.Listener {
        final Map<Integer, DisplayContent> displays = new LinkedHashMap<>();
        final List<String> log = new ArrayList<>();
        String disabled;
        Runnable gone = () -> {};

        public void onDisplaysFull() { gone.run(); }

        public void onDisplay(int entity, DisplayContent content) {
            displays.put(entity, content);
            log.add("+" + entity);
        }

        public void onDisplayClear(int entity) {
            displays.remove(entity);
            log.add("-" + entity);
        }

        public void onState(Map<String, Object> values) {}
        public void onOpenUi(String id, Map<String, Object> params) {}
        public void onCloseUi(String id) {}
        public void onBundleReady(SyncMessage.BundleManifest manifest, int policy) {}

        public void onDisabled(String reason) { disabled = reason; }
    }

    private static final class Link {
        final List<SyncMessage> toClient = new ArrayList<>(), toServer = new ArrayList<>();
        final Seen seen = new Seen();
        long now;
        final ServerSyncCore.ServerSession server = new ServerSyncCore(0).connect("p", m -> toClient.add(wire(m)), () -> now);
        final ClientSyncCore client = new ClientSyncCore(m -> toServer.add(wire(m)), new SyncIntegrationTest.MemCache(), seen, () -> now);

        static SyncMessage wire(SyncMessage m) { return SyncIntegrationTest.Link.wire(m); }

        Link join() {
            client.connected();
            return pump();
        }

        Link pump() {
            while (!toServer.isEmpty() || !toClient.isEmpty()) {
                if (!toServer.isEmpty()) server.onMessage(toServer.remove(0));
                else client.onMessage(toClient.remove(0));
            }
            return this;
        }
    }

    @Test
    void messagesRoundTrip() throws Exception {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("who", "스티브");
        params.put("n", 3);
        params.put("ratio", 0.1f);
        params.put("on", true);
        DisplaySet m = new DisplaySet(-7, SHOP.size(16, 1024).params(params));
        assertEquals(m, SyncCodec.decode(SyncCodec.encode(m)), "숫자는 Long 과 Double 로 맞춰 두므로 받은 것과 같다");
        assertEquals(Map.of("who", "스티브", "n", 3L, "ratio", 0.1, "on", true), m.content().params());
        assertEquals(new DisplayClear(12), SyncCodec.decode(SyncCodec.encode(new DisplayClear(12))));
    }

    @Test
    void badContentCannotBeMade() {
        assertThrows(IllegalArgumentException.class, () -> SHOP.size(15, 90));
        assertThrows(IllegalArgumentException.class, () -> SHOP.size(160, 1025));
        assertThrows(IllegalArgumentException.class, () -> DisplayContent.of("../etc"));
        assertThrows(IllegalArgumentException.class, () -> DisplayContent.of("a".repeat(SyncLimits.MAX_ID + 1)));
        assertThrows(IllegalArgumentException.class, () -> DisplayContent.of(null));
        assertThrows(IllegalArgumentException.class, () -> SHOP.params(Map.of("list", List.of(1))));
        assertThrows(IllegalArgumentException.class, () -> SHOP.params(Map.of("n", Double.NaN)));
        assertThrows(IllegalArgumentException.class, () -> SHOP.params(Map.of("n", Float.POSITIVE_INFINITY)));
        assertThrows(IllegalArgumentException.class, () -> SHOP.params(Map.of("", 1)));
        assertThrows(IllegalArgumentException.class, () -> SHOP.params(Map.of("t", "가".repeat(SyncLimits.MAX_VALUE / 3 + 1))), "글자 수가 아니라 바이트로 센다");
        Map<String, Object> many = new HashMap<>();
        for (int i = 0; i <= SyncLimits.MAX_PARAMS; i++) many.put("k" + i, 1);
        assertThrows(IllegalArgumentException.class, () -> SHOP.params(many));
        String half = "x".repeat(SyncLimits.MAX_VALUE);
        assertThrows(IllegalArgumentException.class, () -> SHOP.params(Map.of("a", half, "b", half)), "합계 상한");
        assertNull(DisplayContent.problem("server:shop", 160, 90, Map.of("a", half)));
    }

    @Test
    void aForgedMessageIsRefused() throws Exception {
        byte[] ok = SyncCodec.encode(new DisplaySet(1, SHOP));
        int size = 1 + 4 + 2 + "server:shop".length();                     // 종류, 엔티티, 글자 길이, 글자 다음이 폭
        for (int[] wh : new int[][] {{0, 0}, {15, 90}, {160, 1025}, {65535, 65535}}) {
            byte[] bad = ok.clone();
            bad[size] = (byte) (wh[0] >> 8);
            bad[size + 1] = (byte) wh[0];
            bad[size + 2] = (byte) (wh[1] >> 8);
            bad[size + 3] = (byte) wh[1];
            assertThrows(SyncException.class, () -> SyncCodec.decode(bad), wh[0] + "x" + wh[1]);
        }
        byte[] id = ok.clone();
        id[7] = '.';
        id[8] = '.';
        assertThrows(SyncException.class, () -> SyncCodec.decode(id), "id 규칙");
        assertThrows(SyncException.class, () -> SyncCodec.decode(java.util.Arrays.copyOf(ok, ok.length - 1)));
    }

    @Test
    void displaysSetBeforeTheHelloArriveAfterIt() {
        Link l = new Link();
        assertTrue(l.server.showDisplay(5, SHOP));                          // 접속 직후: 추적이 인사보다 먼저다
        assertTrue(l.server.showDisplay(6, SHOP));
        l.server.forgetDisplay(6);                                          // 그 사이에 멀어졌다
        assertTrue(l.toClient.isEmpty(), "인사 전에는 아무것도 보내지 않는다");
        l.join();
        assertEquals(Map.of(5, SHOP), l.seen.displays);
        assertNull(l.seen.disabled);
    }

    @Test
    void onlyChangesAreSent() {
        Link l = new Link().join();
        l.server.showDisplay(5, SHOP);
        l.server.showDisplay(5, DisplayContent.of("server:shop"));          // 같은 내용
        l.server.showDisplay(5, SHOP.size(80, 40));
        l.server.clearDisplay(5);
        l.server.clearDisplay(5);
        l.server.clearDisplay(99);
        l.pump();
        assertEquals(List.of("+5", "+5", "-5"), l.seen.log);
        l.server.showDisplay(5, SHOP);
        l.pump();
        l.server.forgetDisplay(5);                                          // 멀어졌다: 알리지 않지만 다시 가까워지면 다시 보낸다
        l.client.displayGone(5);
        assertTrue(l.toClient.isEmpty());
        l.server.showDisplay(5, SHOP);
        l.pump();
        assertEquals(List.of("+5", "+5", "-5", "+5", "+5"), l.seen.log);
        assertEquals(Set.of(5), l.server.displays());
    }

    @Test
    void theServerKeepsItsOwnLimitsAndCatchesUpLater() {
        Link l = new Link().join();
        int sent = 0;
        for (int i = 0; i < SyncLimits.MAX_DISPLAYS + 10; i++) if (l.server.showDisplay(i, SHOP)) sent++;
        assertEquals(SyncLimits.MAX_DISPLAYS, sent, "수 상한");
        assertFalse(l.server.showDisplay(0, SHOP.size(80, 40)), "초당 상한: 다음에 다시 부르면 된다");
        assertEquals(SHOP, l.pump().seen.displays.get(0));
        l.now += SECOND;
        int changed = 0;
        for (int i = 0; i < SyncLimits.MAX_DISPLAYS; i++) if (l.server.showDisplay(i, SHOP.size(80, 40))) changed++;
        assertEquals(SyncLimits.DISPLAYS_PER_SECOND, changed, 1);
        l.server.forgetDisplay(400);
        l.client.displayGone(400);
        l.now += SECOND;
        assertTrue(l.server.showDisplay(9999, SHOP), "하나가 빠지면 들어간다");
        l.pump();
        assertTrue(l.seen.displays.containsKey(9999));
        assertNull(l.seen.disabled);
    }

    @Test
    void theClientDropsWhatIsOverItsLimits() {
        Link l = new Link().join();
        for (int i = 0; i < SyncLimits.MAX_DISPLAYS + 5; i++) l.client.onMessage(new DisplaySet(i, SHOP));
        assertEquals(SyncLimits.MAX_DISPLAYS, l.seen.displays.size());
        for (int i = 0; i < 10_000; i++) l.client.onMessage(new DisplaySet(0, SHOP.size(16 + i % 100, 40)));
        assertTrue(l.seen.log.size() <= 2 * SyncLimits.MAX_DISPLAYS, "초당 상한: " + l.seen.log.size());
        assertNull(l.seen.disabled, "버릴 뿐 끄지는 않는다");
        l.now += SECOND;
        l.seen.gone = () -> l.client.displayGone(7);
        l.client.onMessage(new DisplaySet(8888, SHOP));
        assertTrue(l.seen.displays.containsKey(8888), "없어진 엔티티의 자리를 쓴다");
        l.seen.gone = () -> {};
        l.client.onMessage(new DisplayClear(3));
        l.client.onMessage(new DisplaySet(9999, SHOP));
        assertTrue(l.seen.displays.containsKey(9999) && !l.seen.displays.containsKey(3));
    }

    @Test
    void nothingIsSentToAConnectionWithoutServerFeatures() {
        Link other = new Link();                                            // 프로토콜이 다르다
        other.server.showDisplay(1, SHOP);
        other.server.onMessage(new SyncMessage.ClientHello(SyncLimits.PROTOCOL - 1, ""));
        assertFalse(other.server.showDisplay(2, SHOP));
        assertFalse(other.toClient.stream().anyMatch(m -> m instanceof DisplaySet));
        Link silent = new Link();                                           // 모드가 없어 인사가 오지 않는다
        for (int i = 0; i < 100; i++) silent.server.showDisplay(i, SHOP.size(100 + i, 40));
        silent.server.clearDisplay(3);
        assertTrue(silent.toClient.isEmpty());
    }

    @Test
    void displaysBeforeTheHelloAreAViolation() {
        Link l = new Link();
        l.client.onMessage(new DisplaySet(1, SHOP));
        assertTrue(l.seen.displays.isEmpty());
        assertNotEquals(null, l.seen.disabled);
    }
}
