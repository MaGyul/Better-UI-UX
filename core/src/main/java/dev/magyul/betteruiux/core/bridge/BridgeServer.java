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
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiFunction;
import java.util.function.Supplier;

/**
 * 편집기(VS Code 확장)와 게임을 잇는 개발용 브리지(docs/editor-code-plan.md C3a).
 *
 * <p>전송: TCP 위 JSON 한 줄씩({@code {"t": "...", ...}\n}). 안전:
 * <ul>
 *   <li>{@code 127.0.0.1} 에만 열고(임의 포트), 다른 주소에서 온 연결은 바로 끊는다</li>
 *   <li>첫 줄은 {@code {"t":"hello","token":"…","format":1}} 이어야 하고 토큰이 틀리면 끊는다(토큰은 찾기 파일에만 있다 — 사용자만 읽을 수 있게 둔다)</li>
 *   <li>hello 는 {@link #HELLO_TIMEOUT_MS} 안에 와야 한다. 한 줄은 {@link #MAX_LINE} 글자까지, 동시 연결은 {@link #MAX_CLIENTS} 개까지</li>
 * </ul>
 * 브라우저의 웹 페이지는 생 TCP 를 말하지 못하고, HTTP 요청 줄은 hello 가 아니라 바로 끊긴다.
 *
 * <p>요청 {@code {"t":"이름","id":n,...}} 은 {@code handler} 가 처리하고 결과를 {@code {"t":"reply","id":n,"ok":…,...}} 로 돌려준다.
 * 게임이 먼저 보내는 알림은 {@link #broadcast}.
 */
public final class BridgeServer implements AutoCloseable {
    /** 프로토콜 형식. 찾기 파일과 hello 에서 맞춰 본다. */
    public static final int FORMAT = 1;
    public static final int MAX_LINE = 1_000_000, MAX_CLIENTS = 8;
    public static final int HELLO_TIMEOUT_MS = 5000;

    /**
     * 요청 처리: (요청 이름, 요청 전체) → 답 내용(답에 합쳐진다). 실패는 {@link IllegalArgumentException}(메시지가 답의 error).
     * 게임 상태를 건드리는 일은 처리기가 렌더 스레드로 넘긴다(이 호출은 연결 스레드에서 온다).
     */
    public interface Handler extends BiFunction<String, Map<String, Object>, Map<String, Object>> { }

    private final ServerSocket socket;
    private final String token;
    private final Handler handler;
    private final Supplier<Map<String, Object>> welcome;
    private final List<Client> clients = new CopyOnWriteArrayList<>();
    private volatile boolean closed;

    /**
     * @param welcome hello 에 답할 게임 정보(형식·버전·상태 등). 매번 새로 부른다
     */
    public BridgeServer(Handler handler, Supplier<Map<String, Object>> welcome) throws IOException {
        this.handler = handler;
        this.welcome = welcome;
        byte[] t = new byte[24];
        new SecureRandom().nextBytes(t);
        this.token = HexFormat.of().formatHex(t);
        this.socket = new ServerSocket();
        socket.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 8);
        Thread accept = new Thread(this::acceptLoop, "better-uiux-bridge");
        accept.setDaemon(true);
        accept.start();
    }

    public int port() { return socket.getLocalPort(); }

    public String token() { return token; }

    /** 인증된 연결 수. */
    public int clients() { return clients.size(); }

    /** 인증된 모든 연결에 알림을 보낸다(보내지 못한 연결은 닫는다). */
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
            Thread t = new Thread(() -> serve(s), "better-uiux-bridge-client");
            t.setDaemon(true);
            t.start();
        }
    }

    private void serve(Socket s) {
        Client c = null;
        try (s) {
            s.setSoTimeout(HELLO_TIMEOUT_MS);
            BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            String first = readLine(in);
            Map<String, Object> hello = first == null ? null : object(first);
            if (hello == null || !"hello".equals(hello.get("t")) || !sameToken(hello.get("token"))) return;
            c = new Client(s);
            clients.add(c);
            Map<String, Object> w = new LinkedHashMap<>(welcome.get());
            w.put("format", FORMAT);
            c.send(line("welcome", w));
            s.setSoTimeout(0);
            String l;
            while (!closed && (l = readLine(in)) != null) {
                Map<String, Object> req = object(l);
                if (req == null || !(req.get("t") instanceof String type)) continue;
                Object id = req.get("id");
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
                reply.put("id", id);                                  // 처리기 답이 "id" 를 덮지 못하게 마지막에(요청 번호로 답을 찾는다)
                if (id != null) c.send(line("reply", reply));
            }
        } catch (SocketTimeoutException e) {
            // hello 가 늦었다
        } catch (IOException e) {
            // 연결이 끊겼다
        } finally {
            if (c != null) {
                clients.remove(c);
                c.close();
            }
        }
    }

    /** 줄 하나(최대 {@link #MAX_LINE} 글자, 넘으면 연결을 끊는다). */
    private static String readLine(BufferedReader in) throws IOException {
        StringBuilder sb = new StringBuilder();
        int ch;
        while ((ch = in.read()) >= 0) {
            if (ch == '\n') return sb.toString();
            if (ch != '\r') sb.append((char) ch);
            if (sb.length() > MAX_LINE) throw new IOException("line too long");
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

    private static final class Client {
        private final Socket socket;
        private final OutputStream out;

        Client(Socket socket) throws IOException {
            this.socket = socket;
            this.out = socket.getOutputStream();
        }

        synchronized void send(String line) {
            try {
                out.write(line.getBytes(StandardCharsets.UTF_8));
                out.flush();
            } catch (IOException e) {
                close();
            }
        }

        void close() { quietClose(socket); }
    }
}
