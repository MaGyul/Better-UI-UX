package dev.magyul.betteruiux.core.bridge;

import dev.magyul.betteruiux.core.script.Json;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiFunction;
import java.util.function.Supplier;

/**
 * 편집기(VS Code 확장)와 게임을 잇는 개발용 브리지(docs/editor-code-plan.md C3a).
 *
 * <p>전송: TCP 위 JSON 한 줄씩({@code {"t": "...", ...}\n}). 안전:
 * <ul>
 *   <li>{@code 127.0.0.1} 에만 열고(임의 포트), 다른 주소에서 온 연결은 바로 끊는다</li>
 *   <li>첫 줄은 {@code {"t":"hello","token":"…","format":1}} 이어야 하고 토큰이 틀리면 끊는다(토큰은 찾기 파일에만 있다 — 사용자만 읽을 수 있게 둔다)</li>
 *   <li>hello 줄 전체가 연결한 때부터 {@link #HELLO_TIMEOUT_MS} 안에 와야 하고 {@link #MAX_HELLO} 글자까지다. hello 전 연결은 {@link #MAX_PENDING} 개까지(넘으면 가장 오래 기다린 연결을 끊는다 — 토큰 없는 연결들이 편집기를 막아 두지 못하게)</li>
 *   <li>한 줄은 {@link #MAX_LINE} 글자까지, 인증된 연결은 {@link #MAX_CLIENTS} 개까지</li>
 * </ul>
 * 브라우저의 웹 페이지는 생 TCP 를 말하지 못하고, HTTP 요청 줄은 hello 가 아니라 바로 끊긴다.
 *
 * <p>요청 {@code {"t":"이름","id":n,...}} 은 {@code handler} 가 처리하고 결과를 {@code {"t":"reply","id":n,"ok":…,...}} 로 돌려준다.
 * 요청은 연결마다 온 차례로 처리한다. 다만 오래 걸리는 요청(사람의 답을 기다리는 {@code link} 등, 생성자의 {@code slow})은
 * 따로 스레드에서 처리해 그 연결의 다른 요청을 막지 않는다(연결마다 {@link #MAX_SLOW} 개까지, 넘으면 바로 실패로 답한다).
 * 연결이 끊기면 그 연결의 오래 걸리는 요청 스레드를 인터럽트한다(처리기는 기다리기를 그만둔다).
 * 게임이 먼저 보내는 알림은 {@link #broadcast}.
 *
 * <p>보내기는 연결마다 쓰기 스레드가 한다: {@link #broadcast} 와 답은 큐에 넣기만 해서, 렌더·스크립트 스레드가 소켓에 막히지 않는다.
 * 편집기가 읽기를 멈춰 쌓인 보통 줄이 {@link #MAX_QUEUED} 글자를 넘으면 그 연결을 끊는다. 그보다 긴 줄 하나(큰 {@code lang} 답 등)는
 * 따로 세어 한 번에 하나까지 받는다({@code Client.send}).
 */
public final class BridgeServer implements AutoCloseable {
    /** 프로토콜 형식. 찾기 파일과 hello 에서 맞춰 본다. */
    public static final int FORMAT = 1;
    public static final int MAX_LINE = 1_000_000, MAX_CLIENTS = 8;
    public static final int HELLO_TIMEOUT_MS = 5000;
    /** hello 줄 상한(글자), hello 전 연결 수 상한(넘으면 가장 오래된 것을 끊는다). */
    public static final int MAX_HELLO = 4096, MAX_PENDING = 16;
    /** 연결마다 보내지 못하고 쌓인 글자 상한(넘으면 끊는다), 함께 처리 중인 오래 걸리는 요청 수 상한. */
    public static final int MAX_QUEUED = 8_000_000, MAX_SLOW = 2;

    /**
     * 요청 처리: (요청 이름, 요청 전체) → 답 내용(답에 합쳐진다). 실패는 {@link IllegalArgumentException}(메시지가 답의 error).
     * 게임 상태를 건드리는 일은 처리기가 렌더 스레드로 넘긴다(이 호출은 연결 스레드에서 온다).
     */
    public interface Handler extends BiFunction<String, Map<String, Object>, Map<String, Object>> { }

    private final ServerSocket socket;

    /** 편집기가 붙는 주소(찾기 파일에는 포트만 적고, 확장은 늘 이 주소로 붙는다). */
    public static final InetAddress LOOPBACK_V4;

    static {
        try {
            LOOPBACK_V4 = InetAddress.getByAddress("127.0.0.1", new byte[] {127, 0, 0, 1});
        } catch (java.net.UnknownHostException e) {
            throw new ExceptionInInitializerError(e);
        }
    }
    private final String token;
    private final Handler handler;
    private final Supplier<Map<String, Object>> welcome;
    private final Set<String> slow;
    private final int helloTimeoutMs;
    private final List<Client> clients = new CopyOnWriteArrayList<>();
    private final ArrayDeque<Socket> pending = new ArrayDeque<>();   // hello 전 연결, 받은 차례(자기로 잠근다)
    private volatile boolean closed;

    /**
     * @param welcome hello 에 답할 게임 정보(형식·버전·상태 등). 매번 새로 부른다
     */
    public BridgeServer(Handler handler, Supplier<Map<String, Object>> welcome) throws IOException {
        this(handler, welcome, Set.of());
    }

    /**
     * @param slow 따로 스레드에서 처리할 요청 이름들(오래 기다릴 수 있는 것)
     */
    public BridgeServer(Handler handler, Supplier<Map<String, Object>> welcome, Set<String> slow) throws IOException {
        this(handler, welcome, slow, HELLO_TIMEOUT_MS);
    }

    BridgeServer(Handler handler, Supplier<Map<String, Object>> welcome, Set<String> slow, int helloTimeoutMs) throws IOException {
        this.handler = handler;
        this.welcome = welcome;
        this.slow = Set.copyOf(slow);
        this.helloTimeoutMs = helloTimeoutMs;
        byte[] t = new byte[24];
        new SecureRandom().nextBytes(t);
        this.token = HexFormat.of().formatHex(t);
        this.socket = new ServerSocket();
        // 받기 대기열: 한꺼번에 붙는 연결들로 차서 편집기의 연결이 거절되지 않을 만큼(hello 전 상한 + 인증 상한)
        // IPv4 127.0.0.1 로 못박는다: NeoForge 는 -Djava.net.preferIPv6Addresses=system 으로 띄워 getLoopbackAddress() 가 ::1 이 되고,
        // 127.0.0.1 로 붙는 VS Code 확장이 ECONNREFUSED 로 거절됐다
        socket.bind(new InetSocketAddress(LOOPBACK_V4, 0), MAX_PENDING + MAX_CLIENTS);
        Thread accept = new Thread(this::acceptLoop, "better-uiux-bridge");
        accept.setDaemon(true);
        accept.start();
    }

    public int port() { return socket.getLocalPort(); }

    public String token() { return token; }

    /** 인증된 연결 수. */
    public int clients() { return clients.size(); }

    /** hello 를 기다리는 연결 수. */
    int pendingHellos() {
        synchronized (pending) {
            return pending.size();
        }
    }

    /** 인증된 모든 연결에 알림을 보낸다(큐에 넣기만 한다 — 막히지 않는다. 큐가 넘친 연결은 닫는다). 어느 스레드에서나. */
    public void broadcast(String type, Map<String, Object> body) {
        if (clients.isEmpty()) return;
        String line = line(type, body);
        for (Client c : clients) c.send(line);
    }

    @Override
    public void close() {
        closed = true;
        try {
            socket.close();
        } catch (IOException ignored) {
            // 이미 닫혔다
        }
        for (Client c : clients) c.close();
        clients.clear();
    }

    // ---- 안쪽 ----

    private void acceptLoop() {
        while (!closed) {
            Socket s;
            try {
                s = socket.accept();
            } catch (IOException e) {
                if (closed) return;
                continue;
            }
            if (!s.getInetAddress().isLoopbackAddress() || clients.size() >= MAX_CLIENTS) {
                quietClose(s);
                continue;
            }
            // hello 전 연결도 센다(스레드를 끝없이 만들지 않게). 차면 새 연결이 아니라 가장 오래 기다린 연결을 끊는다:
            // 편집기는 붙자마자 hello 를 보내니, 토큰 없이 붙어만 있는 연결들이 편집기를 계속 밀어내지 못한다
            synchronized (pending) {
                if (pending.size() >= MAX_PENDING) quietClose(pending.removeFirst());   // 그 연결 스레드는 읽기가 풀려 끝난다
                pending.addLast(s);
            }
            Thread t = new Thread(() -> serve(s), "better-uiux-bridge-client");
            t.setDaemon(true);
            t.start();
        }
    }

    private void serve(Socket s) {
        Client c = null;
        Set<Thread> slowThreads = java.util.concurrent.ConcurrentHashMap.newKeySet();
        try (s) {
            BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            // hello 는 줄 전체에 기한을 둔다(읽기마다가 아니라: 한 바이트씩 보내 붙잡아 두지 못하게)
            String first = readLine(in, MAX_HELLO, s, System.nanoTime() + helloTimeoutMs * 1_000_000L);
            Map<String, Object> hello = first == null ? null : object(first);
            if (hello == null || !"hello".equals(hello.get("t")) || !sameToken(hello.get("token"))) return;
            if (!unpend(s)) return;                                 // 기다리는 사이 밀려났다
            s.setSoTimeout(0);
            synchronized (clients) {                                // 세기와 넣기를 함께(동시에 인증한 연결들이 상한을 넘지 못하게)
                if (clients.size() >= MAX_CLIENTS) return;
                c = new Client(s);
                clients.add(c);
            }
            Map<String, Object> w = new LinkedHashMap<>(welcome.get());
            w.put("format", FORMAT);
            c.send(line("welcome", w));
            AtomicInteger slowNow = new AtomicInteger();
            String l;
            while (!closed && (l = readLine(in, MAX_LINE, null, 0)) != null) {
                Map<String, Object> req = object(l);
                if (req == null || !(req.get("t") instanceof String type)) continue;
                if (!slow.contains(type)) {
                    answer(c, type, req);
                    continue;
                }
                // 오래 걸리는 요청은 따로: 기다리는 동안에도 이 연결의 다른 요청에 답한다
                if (slowNow.incrementAndGet() > MAX_SLOW) {
                    slowNow.decrementAndGet();
                    Map<String, Object> busy = new LinkedHashMap<>();
                    busy.put("ok", false);
                    busy.put("error", "busy: too many pending " + type + " requests");
                    reply(c, req.get("id"), busy);
                    continue;
                }
                Client cc = c;
                Thread t = new Thread(() -> {
                    try {
                        answer(cc, type, req);
                    } finally {
                        slowThreads.remove(Thread.currentThread());
                        slowNow.decrementAndGet();
                    }
                }, "better-uiux-bridge-request");
                t.setDaemon(true);
                slowThreads.add(t);
                t.start();
            }
        } catch (SocketTimeoutException e) {
            // hello 가 늦었다
        } catch (IOException e) {
            // 연결이 끊겼다
        } finally {
            unpend(s);
            if (c != null) {
                clients.remove(c);
                c.close();
            }
            // 끊긴 연결의 오래 걸리는 요청(link 의 확인 창 기다리기, 최대 120초)을 멈춘다(code-issues 8.10-7). 답할 곳이 없다
            for (Thread t : slowThreads) t.interrupt();
        }
    }

    /** hello 전 연결 목록에서 뺀다. 아직 있었으면 true(밀려나 끊긴 연결이면 false). */
    private boolean unpend(Socket s) {
        synchronized (pending) {
            return pending.remove(s);
        }
    }

    /** 요청 하나를 처리하고 답을 큐에 넣는다. */
    private void answer(Client c, String type, Map<String, Object> req) {
        Map<String, Object> reply = new LinkedHashMap<>();
        try {
            Map<String, Object> r = handler.apply(type, req);
            if (r != null) reply.putAll(r);
            reply.put("ok", true);
        } catch (RuntimeException e) {
            reply.clear();
            reply.put("ok", false);
            reply.put("error", String.valueOf(e.getMessage()));
        }
        reply(c, req.get("id"), reply);
    }

    private static void reply(Client c, Object id, Map<String, Object> reply) {
        reply.put("id", id);                                        // 처리기 답이 "id" 를 덮지 못하게 마지막에(요청 번호로 답을 찾는다)
        if (id != null) c.send(line("reply", reply));
    }

    /**
     * 줄 하나(최대 {@code max} 글자, 넘으면 연결을 끊는다).
     *
     * @param s null 이 아니면 {@code deadline}({@link System#nanoTime}) 까지 줄 전체가 와야 한다
     */
    private static String readLine(BufferedReader in, int max, Socket s, long deadline) throws IOException {
        StringBuilder sb = new StringBuilder();
        int ch;
        while (true) {
            if (s != null) {
                long left = (deadline - System.nanoTime()) / 1_000_000L;
                if (left <= 0) throw new SocketTimeoutException("hello too late");
                s.setSoTimeout((int) left);
            }
            if ((ch = in.read()) < 0) break;
            if (ch == '\n') return sb.toString();
            if (ch != '\r') sb.append((char) ch);
            if (sb.length() > max) throw new IOException("line too long");
        }
        return sb.isEmpty() ? null : sb.toString();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> object(String line) {
        try {
            return Json.parse(line) instanceof Map<?, ?> m ? (Map<String, Object>) m : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private boolean sameToken(Object given) {
        return given instanceof String g && MessageDigest.isEqual(g.getBytes(StandardCharsets.UTF_8), token.getBytes(StandardCharsets.UTF_8));
    }

    static String line(String type, Map<String, Object> body) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("t", type);
        if (body != null) body.forEach((k, v) -> {
            if (!"t".equals(k)) m.put(k, v);
        });
        return Json.write(m) + "\n";
    }

    private static void quietClose(Socket s) {
        try {
            s.close();
        } catch (IOException ignored) {
            // 닫는 중
        }
    }

    /** 인증된 연결: 보낼 줄은 큐에 넣고 쓰기 스레드가 소켓에 쓴다. */
    private static final class Client {
        private final Socket socket;
        private final OutputStream out;
        private final LinkedBlockingQueue<String> queue = new LinkedBlockingQueue<>();
        private final Thread writer;
        private long queued;                                        // 큐와 쓰는 중인 보통 줄의 글자 수(this 로 잠근다)
        private boolean big;                                        // MAX_QUEUED 보다 긴 줄이 큐에 있거나 쓰는 중(this 로 잠근다)
        private volatile boolean closed;

        Client(Socket socket) throws IOException {
            this.socket = socket;
            this.out = socket.getOutputStream();
            this.writer = new Thread(this::writeLoop, "better-uiux-bridge-writer");
            writer.setDaemon(true);
            writer.start();
        }

        /**
         * 큐에 넣는다(막히지 않는다). 쌓인 보통 줄이 {@link #MAX_QUEUED} 를 넘으면 연결을 끊는다.
         * {@link #MAX_QUEUED} 보다 긴 줄(큰 {@code lang} 답 등)은 따로 세어 한 번에 하나까지 받는다: 그것을 쓰는 동안 오는 알림·답이
         * 연결을 끊지 않게(끊으면 확장이 다시 붙어 같은 것을 또 묻는다, code-issues 8.6-8). 쌓이는 글은 많아야 {@link #MAX_QUEUED} + 큰 줄 하나.
         */
        void send(String line) {
            if (closed) return;
            synchronized (this) {
                if (line.length() > MAX_QUEUED) {
                    if (!big) {
                        big = true;
                        queue.add(line);
                        return;
                    }
                } else if (queued + line.length() <= MAX_QUEUED) {
                    queued += line.length();
                    queue.add(line);
                    return;
                }
            }
            close();                                                // 편집기가 읽지 않는다
        }

        private void writeLoop() {
            try {
                while (!closed) {
                    String line = queue.take();
                    out.write(line.getBytes(StandardCharsets.UTF_8));
                    out.flush();
                    synchronized (this) {
                        if (line.length() > MAX_QUEUED) big = false;
                        else queued -= line.length();
                    }
                }
            } catch (IOException | InterruptedException e) {
                // 끊겼거나 닫는 중
            } finally {
                close();
            }
        }

        void close() {
            closed = true;
            quietClose(socket);                                     // 쓰는 중인 write 도 풀린다
            writer.interrupt();
            queue.clear();
        }
    }
}
