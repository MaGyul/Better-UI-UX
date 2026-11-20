package dev.magyul.betteruiux.core.script;

import dev.magyul.betteruiux.core.i18n.I18n;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.function.LongSupplier;

/**
 * 스크립트가 실행하려는 마인크래프트 명령어를 걸러내는 정책. 기본은 <b>아무 명령도 허용하지 않는다</b> —
 * 모드팩/서버가 허용 목록(첫 단어, 예: {@code say}, {@code give})을 명시적으로 켜야 한다.
 * 한 번의 호출당 개수, 초당 개수, 줄 길이에 상한이 있고 줄바꿈 같은 제어 문자는 거부한다.
 * 문서 하나에 정책 하나를 두고 스크립트의 명령과 {@code uiux:chat} 의 명령·채팅이 같은 초당 창을 쓴다({@link #checkChat}).
 */
public final class CommandPolicy {
    public static final int MAX_LINE = 256;

    private final Set<String> allowed = new HashSet<>();
    private final int maxPerCall, maxPerSecond;
    private final LongSupplier nanoClock;
    private long windowStart;
    private int windowCount;

    public CommandPolicy(Set<String> allowedRoots, int maxPerCall, int maxPerSecond, LongSupplier nanoClock) {
        for (String r : allowedRoots) allowed.add(r.toLowerCase(Locale.ROOT).trim());
        this.maxPerCall = maxPerCall;
        this.maxPerSecond = maxPerSecond;
        this.nanoClock = nanoClock;
        this.windowStart = nanoClock.getAsLong();
    }

    /** 허용 명령이 하나도 없는 정책(기본). 채팅의 초당 한도는 {@link #allowing} 과 같다. */
    public static CommandPolicy denyAll() { return new CommandPolicy(Set.of(), 8, 20, System::nanoTime); }

    public static CommandPolicy allowing(Set<String> roots) { return new CommandPolicy(roots, 8, 20, System::nanoTime); }

    public int maxPerCall() { return maxPerCall; }

    /** 명령 한 줄을 검사한다. @return 거부 사유(허용이면 null). 허용되면 초당 한도에 한 번 센다. */
    public synchronized String check(String line) {
        if (line == null || line.isBlank()) return I18n.tr("better_uiux.script.cmd_empty");
        if (line.length() > MAX_LINE) return I18n.tr("better_uiux.script.cmd_too_long", line.length());
        for (int k = 0; k < line.length(); k++) {
            if (Character.isISOControl(line.charAt(k))) return I18n.tr("better_uiux.script.cmd_control_char");
        }
        String t = line.strip();
        if (t.startsWith("/")) t = t.substring(1);
        String root = t.split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
        if (!allowed.contains(root)) return I18n.tr("better_uiux.script.cmd_not_allowed", root);
        if (!admit()) return I18n.tr("better_uiux.script.cmd_rate_limited");
        return null;
    }

    /**
     * 일반 채팅 한 줄을 검사한다(허용 목록은 보지 않는다). 제어 문자와 {@code §} 는 서버가 받지 않으므로(킥) 거부한다.
     * @return 거부 사유(허용이면 null). 허용되면 명령과 같은 초당 한도에 한 번 센다.
     */
    public synchronized String checkChat(String text) {
        if (text == null || text.isBlank()) return I18n.tr("better_uiux.script.cmd_empty");
        if (text.length() > MAX_LINE) return I18n.tr("better_uiux.script.cmd_too_long", text.length());
        for (int k = 0; k < text.length(); k++) {
            char c = text.charAt(k);
            if (Character.isISOControl(c) || c == '§') return I18n.tr("better_uiux.script.chat_bad_char");
        }
        if (!admit()) return I18n.tr("better_uiux.script.chat_rate_limited");
        return null;
    }

    /** 초당 창에 하나를 센다. 창이 찼으면 false. */
    private boolean admit() {
        long now = nanoClock.getAsLong();
        if (now - windowStart >= 1_000_000_000L) {
            windowStart = now;
            windowCount = 0;
        }
        if (windowCount >= maxPerSecond) return false;
        windowCount++;
        return true;
    }

    /** 실행할 명령 문자열({@code /} 제거). */
    public static String normalize(String line) {
        String t = line.strip();
        return t.startsWith("/") ? t.substring(1) : t;
    }
}
