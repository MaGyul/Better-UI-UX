package dev.magyul.betteruiux.core.sync;

import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.i18n.Msg;

import dev.magyul.betteruiux.core.doc.AtomicFiles;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * 서버 스크립트 동의(마인크래프트 비의존). 서버가 "스크립트를 써서 UI 를 작동시킨다" 고 알리면, 클라이언트는 월드에 들어가기 전에
 * 확인 창으로 허용/거절을 묻고 답한다. 서버가 필수({@link Mode#REQUIRED})로 정했으면 허용해야만 접속된다.
 *
 * <p>플레이 단계의 동기화 채널과는 별도의 채널(설정 단계)로 요청 한 번, 답 한 번을 주고받는다.
 * 서버는 클라이언트의 답을 믿는다(클라이언트가 실제로 스크립트를 돌리는지 확인할 방법은 없다).
 */
public final class ScriptConsent {
    private ScriptConsent() {}

    /** 서버 설정 {@code [server] scripts}. */
    public enum Mode {
        OFF, OPTIONAL, REQUIRED;

        public static Mode parse(String raw) {
            if (raw == null) return OFF;
            return switch (raw.trim().toLowerCase(Locale.ROOT)) {
                case "optional" -> OPTIONAL;
                case "required" -> REQUIRED;
                default -> OFF;
            };
        }
    }

    /** 클라이언트 설정 {@code [server] allowScripts}: {@code "ask"}(기본) / {@code true} / {@code false}. */
    public enum Setting {
        ASK, ALWAYS, NEVER;

        public static Setting parse(String raw) {
            if (raw == null) return ASK;
            return switch (raw.trim().toLowerCase(Locale.ROOT)) {
                case "true" -> ALWAYS;
                case "false" -> NEVER;
                default -> ASK;
            };
        }
    }

    /** 클라이언트가 요청을 받고 할 일. */
    public enum Decision { ALLOW, ASK, DECLINE, DECLINE_DISABLED, DECLINE_NO_RUNTIME }

    /** 답의 값. 거절은 이유를 구분해서 서버가 접속을 끊을 때 알맞은 문구를 보여 줄 수 있게 한다. */
    public static final int DECLINED = 0, ACCEPTED = 1, DISABLED_BY_CONFIG = 2, NO_RUNTIME = 3;

    public static final int MAX_MESSAGE = 256;

    /**
     * @param remembered 이 서버에 대해 기억해 둔 선택(없으면 null)
     * @param runtime    스크립트 런타임(script-graal)이 설치되어 있는가
     */
    public static Decision decide(Setting setting, Mode mode, Boolean remembered, boolean runtime) {
        if (!runtime) return Decision.DECLINE_NO_RUNTIME;
        if (setting == Setting.NEVER) return Decision.DECLINE_DISABLED;
        if (setting == Setting.ALWAYS || Boolean.TRUE.equals(remembered)) return Decision.ALLOW;
        // 필수 서버의 거절은 기억하지 않는다: 기억하면 창도 없이 계속 접속이 끊긴다
        if (Boolean.FALSE.equals(remembered) && mode == Mode.OPTIONAL) return Decision.DECLINE;
        return Decision.ASK;
    }

    public static int replyOf(Decision d) {
        return switch (d) {
            case ALLOW -> ACCEPTED;
            case DECLINE_DISABLED -> DISABLED_BY_CONFIG;
            case DECLINE_NO_RUNTIME -> NO_RUNTIME;
            default -> DECLINED;
        };
    }

    /**
     * 서버: 답을 받고 접속을 끊어야 하면 그 사유(접속 끊김 화면에 보인다). 들여보내도 되면 null.
     * 필수가 아니면 어떤 답이든 들여보낸다(그 플레이어에게만 서버 스크립트가 꺼진다).
     */
    public static Msg refusal(Mode mode, int reply) {
        if (mode != Mode.REQUIRED || reply == ACCEPTED) return null;
        return switch (reply) {
            case DISABLED_BY_CONFIG -> I18n.msg("better_uiux.consent.refusal.disabled_by_config", "config/better-uiux/config.toml", "[server] allowScripts");
            case NO_RUNTIME -> I18n.msg("better_uiux.consent.refusal.no_runtime", "better-uiux-script");
            default -> I18n.msg("better_uiux.consent.refusal.required");
        };
    }

    // ---- 접속별 상태 ----

    /**
     * 클라이언트: 이번 접속의 동의 상태. 서버가 {@code scripts = "off"} 면 동의 요청을 보내지 않으므로, 요청을 받지 않은 접속에서는
     * 설정이 "항상 허용" 이어도 서버 화면의 스크립트를 돌리지 않는다(싱글플레이 제외).
     *
     * <p>configuration 단계가 시작될 때와 끊길 때(configuration·play 모두) {@link #reset} 한다. 요청은 configuration 단계
     * (월드에 들어가기 전)에 오므로 play 단계에 들어갈 때 지우면 방금 받은 허용이 사라진다. 여러 스레드에서 불려도 된다.
     */
    public static final class ClientSession {
        /** {@code unreadable}: 이번 접속의 마지막 요청을 읽지 못해 거절했다({@link #scriptsOffReason} 가 "서버가 묻지 않았다" 와 구분한다). */
        private volatile boolean requested, allowed, unreadable;
        /** 확인 창을 열지 못해 거절로 답했다(사용자가 거절한 것이 아니다, code-issues 8.14-14). */
        private volatile boolean promptFailed;

        /** 새 접속(configuration 시작) 또는 끊김: 이번 접속의 요청과 허용을 잊는다. */
        public void reset() {
            requested = false;
            allowed = false;
            unreadable = false;
            promptFailed = false;
        }

        /** 서버의 동의 요청이 왔다. 답은 {@link #answered} 로 따로 알린다. */
        public void requested() {
            allowed = false;
            unreadable = false;
            promptFailed = false;
            requested = true;
        }

        /** 확인 창을 열지 못해 거절로 답했다. 안내가 "거절했다" 가 아니라 창을 열지 못했다고 알린다. */
        public void promptFailed() {
            if (!requested) return;
            allowed = false;
            promptFailed = true;
        }

        /**
         * 서버의 동의 요청을 읽지 못해 거절로 답했다. 요청으로 치지 않는다: 서버에 거절했으니 "항상 허용" 이어도 이 접속에서
         * 서버 화면 스크립트를 돌리지 않는다(같은 접속에서 앞서 받은 허용도 잊는다).
         */
        public void unreadableRequest() {
            reset();
            unreadable = true;
        }

        /** 이번 요청에 답했다. 요청이 없던 접속(이미 {@link #reset} 됨)이면 무시한다. */
        public void answered(boolean allow) {
            if (requested) allowed = allow;
        }

        /**
         * 서버가 연 화면에서 스크립트를 돌려도 되는가. 설정이 "항상 거절" 이면 늘 아니다. 싱글플레이(내 파일)는 묻지 않으므로 허용이다.
         * 그 밖에는 이번 접속에서 요청을 받았고, 설정이 "항상 허용" 이거나 허용으로 답했을 때만이다.
         */
        public boolean scriptsAllowed(Setting setting, boolean singleplayer) {
            if (setting == Setting.NEVER) return false;
            if (singleplayer) return true;
            return requested && (setting == Setting.ALWAYS || allowed);
        }

        /**
         * 서버 화면의 스크립트가 꺼진 까닭(문서 경고로 보인다). 허용이면 null. 서버 화면은 {@code [scripting] enabled} 가 아니라
         * 이 동의로 정해지므로 그 설정을 켜라고 안내하지 않는다(code-issues {@code 5-script-consent-msg}).
         *
         * <p>까닭은 {@link #decide} 와 같은 차례로 고른다: 런타임이 없으면 묻지 않고 거절했으므로 동의를 다시 받아도 소용없다(설치하라고 한다).
         * 요청을 읽지 못해 거절한 접속은 "서버가 묻지 않았다" 가 아니다.
         *
         * @param runtime 스크립트 런타임(script-graal)이 설치되어 있는가
         */
        public Msg scriptsOffReason(Setting setting, boolean singleplayer, boolean runtime) {
            if (scriptsAllowed(setting, singleplayer)) return null;
            if (!runtime) return I18n.msg("better_uiux.script.host.no_runtime", "script-graal");
            if (setting == Setting.NEVER)
                return I18n.msg("better_uiux.script.host.server_setting_off", "config/better-uiux/config.toml", "[server] allowScripts = \"ask\"");
            if (unreadable) return I18n.msg("better_uiux.script.host.server_request_unreadable");
            if (!requested) return I18n.msg("better_uiux.script.host.server_not_asked");
            if (promptFailed) return I18n.msg("better_uiux.script.host.server_prompt_failed");
            return I18n.msg("better_uiux.script.host.server_declined", "/uiux consent reset");
        }
    }

    /**
     * 서버: 접속별 동의 작업과 답. 답은 그 접속의 동의 작업이 대기 중일 때만 받는다(모드 {@code off}, 이미 끝난 작업, 두 번째 답은 버린다).
     * configuration 시작({@link #begin})과 끊김(configuration·play, {@link #forget})에서 그 접속의 것만 지운다. 여러 스레드에서 불려도 된다.
     *
     * <p>키는 접속마다 하나인 객체(서버는 로그인마다 새 {@code GameProfile} 을 만들고, configuration 의 {@code getOwner()} 와
     * play 의 {@code ServerPlayer.getGameProfile()} 은 같은 객체다)이고 {@code ==} 로 비교한다. 플레이어 UUID 로 묶지 않는다:
     * 같은 계정의 두 접속이 동시에 configuration 단계에 있을 수 있어서(바닐라는 play 단계의 중복만 끊는다),
     * UUID 로 묶으면 한 접속의 시작·끊김이 다른 접속의 대기를 지워 그 접속의 답이 버려진다.
     */
    public static final class ServerAnswers {
        private static final class State {
            boolean pending;
            Integer answer;
        }

        private final Map<Object, State> states = Collections.synchronizedMap(new IdentityHashMap<>());

        /** 이 접속의 설정 단계가 시작됐다: 이 접속의 지난 작업과 답을 잊는다(같은 플레이어의 다른 접속은 건드리지 않는다). */
        public void begin(Object connection) { forget(connection); }

        /** 이 접속에 동의 요청을 보냈다: 이제부터 답을 받는다. */
        public void await(Object connection) {
            synchronized (states) {
                states.computeIfAbsent(connection, k -> new State()).pending = true;
            }
        }

        /** 이 접속의 동의 작업이 답을 기다리는 중인가. */
        public boolean pending(Object connection) {
            synchronized (states) {
                State s = states.get(connection);
                return s != null && s.pending;
            }
        }

        /** @return 기다리던 답이면 true(기록하고 대기를 끝낸다). 기다리지 않았으면 false(버린다) */
        public boolean answer(Object connection, int reply) {
            synchronized (states) {
                State s = states.get(connection);
                if (s == null || !s.pending) return false;
                s.pending = false;
                s.answer = reply;
                return true;
            }
        }

        /** @return 이 접속의 답(없으면 null) */
        public Integer answerOf(Object connection) {
            synchronized (states) {
                State s = states.get(connection);
                return s == null ? null : s.answer;
            }
        }

        /** 이 접속이 끝났다: 이 접속의 작업과 답을 잊는다. */
        public void forget(Object connection) { states.remove(connection); }

        /** 이 접속의 동의 작업을 만든다(아직 기다리지 않는다: {@link Task#started} 부터 답을 받는다). */
        public Task task(Object connection, long timeoutNanos) { return new Task(connection, timeoutNanos); }

        /** 받은 답. {@code refusal} 이 null 이 아니면 접속을 끊는다(필수 서버에서 허용하지 않음). */
        public record Received(int reply, Msg refusal) {}

        /**
         * 클라이언트의 답 패킷. 읽지 못하면 거절로 본다.
         *
         * @return 이 접속의 동의 작업이 기다리던 답이면 그 결과(대기를 끝낸다). 기다리지 않았으면 null(버린다: 끝낼 작업이 없다)
         */
        public Received receive(Object connection, Mode mode, byte[] data) {
            int reply;
            try {
                reply = decodeReply(data);
            } catch (SyncException e) {
                reply = DECLINED;
            }
            return answer(connection, reply) ? new Received(reply, refusal(mode, reply)) : null;
        }

        /** 제한 시간 검사의 결과. */
        public enum Tick { WAIT, ENTER, DISCONNECT }

        /** 접속 하나의 동의 작업: 요청을 보낸 때부터 답을 받고 제한 시간을 센다. 로더의 설정 작업이 감싼다(설정 단계 스레드에서만 부른다). */
        public final class Task {
            private final Object connection;
            private final long timeoutNanos;
            private long deadline;
            private boolean started, timedOut;

            private Task(Object connection, long timeoutNanos) {
                this.connection = connection;
                this.timeoutNanos = timeoutNanos;
            }

            /** 요청을 보냈다: 이때부터 이 접속의 답을 받고 제한 시간을 센다. */
            public void started(long nowNanos) {
                deadline = nowNanos + timeoutNanos;
                started = true;
                await(connection);
            }

            /**
             * @return {@link Tick#WAIT}(계속 기다린다), {@link Tick#ENTER}(선택 서버의 시간 초과: 거절로 기록하고 들여보낸다. 이 뒤의 답은 버린다),
             *         {@link Tick#DISCONNECT}(필수 서버의 시간 초과: 접속을 끊는다)
             */
            public Tick tick(long nowNanos, Mode mode) {
                if (!started || timedOut || nowNanos - deadline < 0) return Tick.WAIT;
                timedOut = true;
                if (mode == Mode.REQUIRED) {
                    synchronized (states) {
                        State s = states.get(connection);
                        if (s != null) s.pending = false;          // 끊는 중에 온 답도 받지 않는다
                    }
                    return Tick.DISCONNECT;
                }
                answer(connection, DECLINED);
                return Tick.ENTER;
            }
        }

        /** 기억하고 있는 접속 수(테스트용: 끊긴 접속이 남지 않는지 본다). */
        public int size() { return states.size(); }
    }

    // ---- 메시지 ----

    /** S2C: {@code mode} 는 OPTIONAL 또는 REQUIRED. {@code message} 는 서버가 창에 같이 보여 주려는 안내(일반 글자). */
    public record Request(Mode mode, String message) {}

    public static byte[] encodeRequest(Request r) {
        try {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(buf);
            out.writeByte(r.mode() == Mode.REQUIRED ? 2 : 1);
            String msg = r.message() == null ? "" : r.message();
            out.writeUTF(msg.length() > MAX_MESSAGE ? msg.substring(0, MAX_MESSAGE) : msg);
            return buf.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static Request decodeRequest(byte[] data) throws SyncException {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(data))) {
            int mode = in.readUnsignedByte();
            if (mode != 1 && mode != 2) throw new SyncException("알 수 없는 동의 방식: " + mode);
            String msg = in.readUTF();
            if (msg.length() > MAX_MESSAGE) throw new SyncException("동의 안내 문구가 너무 깁니다");
            if (in.available() > 0) throw new SyncException("동의 요청 뒤에 남는 내용이 있습니다");
            return new Request(mode == 2 ? Mode.REQUIRED : Mode.OPTIONAL, clean(msg));
        } catch (IOException e) {
            throw new SyncException("동의 요청을 읽을 수 없습니다");
        }
    }

    public static byte[] encodeReply(int reply) { return new byte[] {(byte) reply}; }

    public static int decodeReply(byte[] data) throws SyncException {
        if (data.length != 1 || data[0] < DECLINED || data[0] > NO_RUNTIME) throw new SyncException("동의 답이 올바르지 않습니다");
        return data[0];
    }

    /** 서버가 보낸 글자에서 제어 문자와 서식 코드(§)를 뺀다(창에는 일반 글자로만 보인다). */
    private static String clean(String s) {
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '§' || (c < 0x20 && c != '\n')) continue;
            out.append(c);
        }
        return out.toString().trim();
    }

    // ---- 선택 기억 ----

    /**
     * 서버별 선택({@code config/better-uiux/server-consent.toml}). 한 줄에 {@code "<서버 키>" = "allow"|"deny"}.
     * 파일을 읽지 못하면 기억이 없는 것으로 본다(다시 묻는다).
     */
    public static final class Store {
        private final Path file;

        public Store(Path file) { this.file = file; }

        public Map<String, Boolean> all() {
            Map<String, Boolean> out = new TreeMap<>();
            try {
                if (!Files.isRegularFile(file)) return out;
                for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                    String t = line.trim();
                    int eq = t.lastIndexOf('=');
                    if (t.isEmpty() || t.startsWith("#") || eq < 0) continue;
                    String key = unquote(t.substring(0, eq).trim()), value = unquote(t.substring(eq + 1).trim());
                    if (key.isEmpty()) continue;
                    if (value.equals("allow")) out.put(key, true);
                    else if (value.equals("deny")) out.put(key, false);
                }
            } catch (IOException | RuntimeException e) {
                out.clear();
            }
            return out;
        }

        /** @return 기억한 선택(없으면 null) */
        public Boolean get(String server) { return all().get(server); }

        public void put(String server, boolean allow) throws IOException {
            Map<String, Boolean> all = all();
            all.put(server, allow);
            write(all);
        }

        /** @return 지웠으면 true */
        public boolean remove(String server) throws IOException {
            Map<String, Boolean> all = all();
            if (all.remove(server) == null) return false;
            write(all);
            return true;
        }

        public void clear() throws IOException { write(new TreeMap<>()); }

        private void write(Map<String, Boolean> all) throws IOException {
            StringBuilder sb = new StringBuilder("# 서버 스크립트 동의: 서버별로 기억한 선택(/uiux consent reset 으로 지울 수 있다)\n");
            for (Map.Entry<String, Boolean> e : all.entrySet()) {
                sb.append('"').append(e.getKey().replace("\"", "")).append("\" = \"").append(e.getValue() ? "allow" : "deny").append("\"\n");
            }
            AtomicFiles.write(file, sb.toString());
        }

        private static String unquote(String s) {
            return s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"") ? s.substring(1, s.length() - 1) : s;
        }
    }
}
