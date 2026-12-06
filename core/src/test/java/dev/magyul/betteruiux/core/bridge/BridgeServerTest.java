package dev.magyul.betteruiux.core.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.script.Json;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 브리지 서버: 토큰 hello, HTTP 거절, 요청/답, 알림, 줄 길이 제한, 찾기 파일, 막히지 않는 보내기, 오래 걸리는 요청, hello 전 연결 상한. */
class BridgeServerTest {
    private static final class Conn implements AutoCloseable {
        final Socket s;
        final BufferedReader in;
        final OutputStream out;

        Conn(int port) throws Exception {
            s = new Socket(InetAddress.getLoopbackAddress(), port);
            s.setSoTimeout(3000);
            in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            out = s.getOutputStream();
        }

        void send(String line) throws Exception {
            out.write((line + "\n").getBytes(StandardCharsets.UTF_8));
            out.flush();
        }

        /** 다음 줄(서버가 끊었으면 null: 깨끗한 끝이든, 읽지 않은 데이터가 남아 RST 로 끊겼든). */
        @SuppressWarnings("unchecked")
        Map<String, Object> read() throws Exception {
            String l;
            try {
                l = in.readLine();
            } catch (java.net.SocketException e) {
                return null;
            }
            return l == null ? null : (Map<String, Object>) Json.parse(l);
        }

        @Override public void close() throws Exception { s.close(); }
    }

    private static void waitUntil(BooleanSupplier cond) throws InterruptedException {
        long end = System.currentTimeMillis() + 3000;
        while (!cond.getAsBoolean() && System.currentTimeMillis() < end) Thread.sleep(10);
    }

    private static void hello(Conn c, BridgeServer srv) throws Exception {
        c.send("{\"t\":\"hello\",\"token\":\"" + srv.token() + "\"}");
        assertEquals("welcome", c.read().get("t"));
    }

    private static BridgeServer server() throws Exception {
        return new BridgeServer((type, req) -> switch (type) {
            case "echo" -> Map.of("value", req.get("value"));
            case "fail" -> throw new IllegalArgumentException("nope");
            case "sneaky" -> Map.of("id", "not-the-request-number", "ok", false, "value", 1);
            default -> throw new IllegalArgumentException("unknown request: " + type);
        }, () -> Map.of("state", "title"));
    }

    @Test
    void helloWithTokenGetsWelcomeAndRequestsAreAnswered() throws Exception {
        try (BridgeServer srv = server(); Conn c = new Conn(srv.port())) {
            c.send("{\"t\":\"hello\",\"token\":\"" + srv.token() + "\",\"format\":1}");
            Map<String, Object> w = c.read();
            assertEquals("welcome", w.get("t"));
            assertEquals(1.0, w.get("format"));
            assertEquals("title", w.get("state"));
            c.send("{\"t\":\"echo\",\"id\":7,\"value\":\"한글\"}");
            Map<String, Object> r = c.read();
            assertEquals("reply", r.get("t"));
            assertEquals(7.0, r.get("id"));
            assertEquals(true, r.get("ok"));
            assertEquals("한글", r.get("value"));
            c.send("{\"t\":\"fail\",\"id\":8}");
            Map<String, Object> f = c.read();
            assertEquals(false, f.get("ok"));
            assertEquals("nope", f.get("error"));
            c.send("{\"t\":\"sneaky\",\"id\":9}");
            Map<String, Object> s2 = c.read();
            assertEquals(9.0, s2.get("id"), "처리기 답의 id 가 요청 번호를 덮지 못한다(덮이면 클라이언트가 답을 못 찾는다)");
            assertEquals(true, s2.get("ok"));
            assertEquals(1.0, s2.get("value"));
            assertEquals(1, srv.clients());
        }
    }

    @Test
    void wrongTokenOrHttpIsDisconnected() throws Exception {
        try (BridgeServer srv = server()) {
            try (Conn c = new Conn(srv.port())) {
                c.send("{\"t\":\"hello\",\"token\":\"guess\"}");
                assertNull(c.read(), "틀린 토큰은 끊는다");
            }
            try (Conn c = new Conn(srv.port())) {
                c.send("GET / HTTP/1.1\r\nHost: 127.0.0.1\r\n");
                assertNull(c.read(), "HTTP 요청 줄은 hello 가 아니다");
            }
            assertEquals(0, srv.clients());
        }
    }

    @Test
    void broadcastReachesOnlyAuthenticatedClients() throws Exception {
        try (BridgeServer srv = server(); Conn ok = new Conn(srv.port()); Conn stranger = new Conn(srv.port())) {
            ok.send("{\"t\":\"hello\",\"token\":\"" + srv.token() + "\"}");
            ok.read();
            long end = System.currentTimeMillis() + 2000;
            while (srv.clients() < 1 && System.currentTimeMillis() < end) Thread.sleep(10);
            srv.broadcast("state", Map.of("state", "world"));
            Map<String, Object> m = ok.read();
            assertEquals("state", m.get("t"));
            assertEquals("world", m.get("state"));
            stranger.s.setSoTimeout(300);
            boolean got;
            try {
                got = stranger.in.readLine() != null;
            } catch (java.net.SocketTimeoutException e) {
                got = false;
            }
            assertFalse(got, "hello 전에는 아무것도 받지 않는다");
        }
    }

    @Test
    void tooLongLineClosesTheConnection() throws Exception {
        try (BridgeServer srv = server(); Conn c = new Conn(srv.port())) {
            c.send("{\"t\":\"hello\",\"token\":\"" + srv.token() + "\"}");
            c.read();
            try {
                c.send("{\"t\":\"echo\",\"value\":\"" + "x".repeat(BridgeServer.MAX_LINE + 10) + "\"}");
            } catch (java.io.IOException e) {
                // 서버가 이미 끊었을 수 있다
            }
            Map<String, Object> r;
            try {
                r = c.read();
            } catch (java.io.IOException e) {
                r = null;
            }
            assertNull(r);
        }
    }

    @Test
    void broadcastDoesNotBlockOnAnEditorThatStopsReadingAndDropsIt() throws Exception {
        try (BridgeServer srv = server(); Conn c = new Conn(srv.port())) {
            hello(c, srv);
            waitUntil(() -> srv.clients() == 1);
            String big = "x".repeat(100_000);
            // 8.6-3: 렌더·스크립트 스레드가 부르는 broadcast 는 소켓 버퍼가 차도 막히지 않는다(큐에 넣기만)
            assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
                for (int i = 0; i < 640 && srv.clients() > 0; i++) srv.broadcast("console", Map.of("line", big));
            }, "읽지 않는 편집기 때문에 broadcast 가 막혔다");
            waitUntil(() -> srv.clients() == 0);
            assertEquals(0, srv.clients(), "큐가 넘친 연결은 끊는다");
        }
    }

    @Test
    void oneLineLongerThanTheQueueCapDoesNotDropTheConnectionWhenOthersFollow() throws Exception {
        try (BridgeServer srv = server(); Conn c = new Conn(srv.port())) {
            hello(c, srv);
            waitUntil(() -> srv.clients() == 1);
            c.s.setSoTimeout(20_000);
            // 8.6-8: 큰 lang 답(MAX_QUEUED 보다 긴 줄)을 쓰는 동안 온 알림이 연결을 끊으면 확장이 다시 붙어 또 묻는다
            String huge = "x".repeat(BridgeServer.MAX_QUEUED + 1000);
            srv.broadcast("console", Map.of("line", huge));
            for (int i = 0; i < 5; i++) srv.broadcast("console", Map.of("line", "after " + i));
            assertEquals(1, srv.clients(), "큰 줄 뒤의 알림 때문에 끊겼다");
            String raw = c.in.readLine();                           // Json.parse 의 길이 상한보다 길어 날 줄로 본다
            assertTrue(raw != null && raw.startsWith("{\"t\":\"console\"") && raw.contains(huge), "큰 줄이 온전히 오지 않았다");
            for (int i = 0; i < 5; i++) assertEquals("after " + i, c.read().get("line"));
            assertEquals(1, srv.clients());
        }
    }

    @Test
    void anEditorThatStopsReadingIsStillDroppedWhenBigLinesPileUp() throws Exception {
        try (BridgeServer srv = server(); Conn c = new Conn(srv.port())) {
            hello(c, srv);
            waitUntil(() -> srv.clients() == 1);
            String huge = "x".repeat(BridgeServer.MAX_QUEUED + 1000);
            // 큰 줄은 한 번에 하나까지: 읽지 않는 편집기에 큰 줄이 끝없이 쌓이지 않는다
            assertTimeoutPreemptively(Duration.ofSeconds(20), () -> {
                for (int i = 0; i < 40 && srv.clients() > 0; i++) srv.broadcast("console", Map.of("line", huge));
            });
            waitUntil(() -> srv.clients() == 0);
            assertEquals(0, srv.clients(), "큰 줄이 쌓인 연결은 끊는다");
        }
    }

    @Test
    void aSlowRequestDoesNotHoldUpTheOthersOnTheSameConnection() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        BridgeServer.Handler h = (type, req) -> switch (type) {
            case "wait" -> {
                try {
                    release.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                yield Map.of("waited", true);
            }
            case "echo" -> Map.of("value", req.get("value"));
            default -> throw new IllegalArgumentException("unknown request: " + type);
        };
        try (BridgeServer srv = new BridgeServer(h, Map::of, Set.of("wait")); Conn c = new Conn(srv.port())) {
            hello(c, srv);
            c.send("{\"t\":\"wait\",\"id\":1}");
            c.send("{\"t\":\"echo\",\"id\":2,\"value\":\"a\"}");
            Map<String, Object> r = c.read();
            assertEquals(2.0, r.get("id"), "8.6-6: 기다리는 link 가 다른 요청을 막지 않는다");
            assertEquals("a", r.get("value"));
            c.send("{\"t\":\"wait\",\"id\":3}");
            c.send("{\"t\":\"wait\",\"id\":4}");
            Map<String, Object> busy = c.read();
            assertEquals(4.0, busy.get("id"));
            assertEquals(false, busy.get("ok"), "오래 걸리는 요청은 연결마다 " + BridgeServer.MAX_SLOW + " 개까지");
            release.countDown();
            Set<Object> done = Set.of(c.read().get("id"), c.read().get("id"));
            assertEquals(Set.of(1.0, 3.0), done);
        }
    }

    @Test
    void aSlowRequestIsInterruptedWhenItsConnectionCloses() throws Exception {
        // code-issues 8.10-7: 끊긴 연결의 link 가 확인 창을 120초 동안 붙잡지 않는다
        CountDownLatch started = new CountDownLatch(1), interrupted = new CountDownLatch(1);
        BridgeServer.Handler h = (type, req) -> {
            started.countDown();
            try {
                Thread.sleep(30_000);
            } catch (InterruptedException e) {
                interrupted.countDown();
            }
            return Map.of();
        };
        try (BridgeServer srv = new BridgeServer(h, Map::of, Set.of("wait"))) {
            Conn c = new Conn(srv.port());
            hello(c, srv);
            c.send("{\"t\":\"wait\",\"id\":1}");
            assertTrue(started.await(3, TimeUnit.SECONDS));
            c.close();
            assertTrue(interrupted.await(3, TimeUnit.SECONDS), "연결이 끊기면 기다리는 요청을 멈춘다");
        }
    }

    /**
     * 서버가 끊을 때까지 기다린 밀리초({@code waitMs} 안에 끊지 않으면 -1). 줄이 오면 실패.
     */
    private static long closedAfterMs(Conn c, int waitMs) throws Exception {
        long t0 = System.nanoTime();
        c.s.setSoTimeout(waitMs);
        try {
            assertNull(c.read(), "끊기 전에 받은 것이 없어야 한다");
        } catch (java.net.SocketTimeoutException e) {
            return -1;
        }
        return (System.nanoTime() - t0) / 1_000_000L;
    }

    @Test
    void helloHasATotalDeadline() throws Exception {
        try (BridgeServer srv = new BridgeServer((t, r) -> Map.of(), Map::of, Set.of(), 600); Conn c = new Conn(srv.port())) {
            // 8.6-9: 읽기마다의 시간 제한(600ms)보다 짧은 200ms 마다 한 바이트씩 보내도, 연결한 때부터 600ms 인 hello 기한에 끊긴다.
            // 읽기마다의 기한이면 보내기가 다 끝난(4초) 뒤에야 끊긴다
            CompletableFuture<Long> closed = CompletableFuture.supplyAsync(() -> {
                try {
                    return closedAfterMs(c, 10_000);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
            long t0 = System.nanoTime();
            try {
                for (int i = 0; i < 20 && !closed.isDone(); i++) {
                    c.out.write('{');
                    c.out.flush();
                    Thread.sleep(200);
                }
            } catch (java.io.IOException e) {
                // 이미 끊겼다
            }
            long sentFor = (System.nanoTime() - t0) / 1_000_000L;
            long after = closed.get(15, TimeUnit.SECONDS);
            assertTrue(after >= 0 && after < 2000, "hello 기한(600ms)에 끊어야 하는데 " + after + "ms 걸렸다");
            assertTrue(sentFor < 3000, "보내는 중에 끊겨야 한다(보낸 시간 " + sentFor + "ms)");
            waitUntil(() -> srv.pendingHellos() == 0);
            assertEquals(0, srv.pendingHellos());
        }
    }

    @Test
    void helloLineHasALengthCap() throws Exception {
        // hello 기한을 길게(20초) 두어, 빨리 끊기는 것은 줄 길이 상한 때문일 수밖에 없게 한다
        try (BridgeServer srv = new BridgeServer((t, r) -> Map.of(), Map::of, Set.of(), 20_000); Conn c = new Conn(srv.port())) {
            c.out.write("x".repeat(BridgeServer.MAX_HELLO * 2).getBytes(StandardCharsets.UTF_8));   // 줄바꿈 없이
            c.out.flush();
            long after = closedAfterMs(c, 3000);
            assertTrue(after >= 0, "8.6-9: hello 줄은 " + BridgeServer.MAX_HELLO + " 글자까지 — 넘으면 바로 끊는다");
            waitUntil(() -> srv.pendingHellos() == 0);
            assertEquals(0, srv.pendingHellos());
        }
    }

    @Test
    void connectionsBeforeHelloAreCappedByDroppingTheOldest() throws Exception {
        try (BridgeServer srv = server()) {
            List<Conn> idle = new ArrayList<>();
            try {
                for (int i = 0; i < BridgeServer.MAX_PENDING; i++) {
                    idle.add(new Conn(srv.port()));
                    int n = i + 1;
                    waitUntil(() -> srv.pendingHellos() == n);              // 받은 차례가 연 차례와 같게
                }
                assertEquals(BridgeServer.MAX_PENDING, srv.pendingHellos());
                // 8.6-9: 상한이 차도 새 연결(편집기)은 받고, 가장 오래 기다린 연결을 끊는다 — 토큰 없는 연결들이 편집기를 막아 두지 못한다
                try (Conn editor = new Conn(srv.port())) {
                    editor.send("{\"t\":\"hello\",\"token\":\"" + srv.token() + "\"}");
                    Map<String, Object> w = editor.read();
                    assertNotNull(w, "hello 전 연결이 상한이어도 새 연결은 hello 할 수 있다");
                    assertEquals("welcome", w.get("t"));
                    assertTrue(closedAfterMs(idle.get(0), 3000) >= 0, "가장 오래 기다린 연결이 끊긴다");
                    waitUntil(() -> srv.pendingHellos() == BridgeServer.MAX_PENDING - 1);
                    assertEquals(BridgeServer.MAX_PENDING - 1, srv.pendingHellos());
                    assertEquals(1, srv.clients());
                }
            } finally {
                for (Conn c : idle) c.close();
            }
        }
    }

    @Test
    void discoveryFileAndStaleCleanup(@TempDir Path dir) throws Exception {
        Path f = BridgeDiscovery.write(dir, 4242, 51234, "tok", Map.of("gameDir", "C:/game", "packs", java.util.List.of()));
        assertEquals("4242.json", f.getFileName().toString());
        @SuppressWarnings("unchecked")
        Map<String, Object> m = (Map<String, Object>) Json.parse(Files.readString(f));
        assertEquals(51234.0, m.get("port"));
        assertEquals("tok", m.get("token"));
        assertEquals("C:/game", m.get("gameDir"));
        assertEquals(1.0, m.get("format"));
        assertFalse(Files.exists(dir.resolve("4242.json.tmp")));
        Files.writeString(dir.resolve("99.json"), "{}");
        Files.writeString(dir.resolve("notes.json"), "{}");
        assertEquals(1, BridgeDiscovery.cleanStale(dir, pid -> pid == 4242));
        assertTrue(Files.exists(f));
        assertFalse(Files.exists(dir.resolve("99.json")));
        assertTrue(Files.exists(dir.resolve("notes.json")), "pid 이름이 아닌 파일은 건드리지 않는다");
        assertTrue(BridgeDiscovery.alive(ProcessHandle.current().pid()));
    }
}
