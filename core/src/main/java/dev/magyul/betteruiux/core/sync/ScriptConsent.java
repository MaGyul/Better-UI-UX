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
