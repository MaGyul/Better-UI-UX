package dev.magyul.betteruiux.core.script;

import dev.magyul.betteruiux.core.i18n.I18n;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.function.LongSupplier;

/**
 * 스크립트가 실행하려는 마인크래프트 명령어를 걸러내는 정책. 기본은 <b>아무 명령도 허용하지 않는다</b> —
 * 모드팩/서버가 허용 목록(첫 단어, 예: {@code say}, {@code give})을 명시적으로 켜야 한다.
 * 한 번의 호출당 개수, 초당 개수, 줄 길이에 상한이 있고 줄바꿈 같은 제어 문자와 {@code §} 는 거부한다(서버가 받지 않고 킥한다).
 * 문서 하나에 정책 하나를 두고 스크립트의 명령과 {@code uiux:chat} 의 명령이 같은 초당 창을, 일반 채팅은 따로 채팅 한도({@link #checkChat})를 쓴다.
 * 게임에서는 {@link #shared} 로 만들어 두 한도를 모든 문서가 같이 쓴다(화면을 다시 열거나 HUD 를 여럿 두어 한도를 늘릴 수 없게).
 */
public final class CommandPolicy {
    public static final int MAX_LINE = 256;

    /** {@link #shared} 정책들이 같이 쓰는 한도. */
    private static final RateWindow SHARED_COMMANDS = new RateWindow(20, System::nanoTime);
    private static final ChatThrottle SHARED_CHAT = new ChatThrottle(System::nanoTime);
    /** 게임 안 명령의 킥 방지 한도: 바닐라는 명령에도 채팅과 같은 {@code TickThrottler(20, 200)} 를 두어 op 가 아닌 플레이어를 10개에 내보낸다. */
    private static final ChatThrottle SHARED_COMMAND_BURST = new ChatThrottle(ChatThrottle.COMMAND_BURST, ChatThrottle.COST, System::nanoTime);

    private final Set<String> allowed = new HashSet<>();
    private final int maxPerCall;
    private final RateWindow commandWindow;
    private final ChatThrottle chat;
    /** 명령의 킥 방지 한도(게임 안 정책만). null 이면 초당 창만. */
    private final ChatThrottle commandBurst;

    /** 이 정책만 쓰는 한도(초당 창, 채팅 한도)로 만든다. */
    public CommandPolicy(Set<String> allowedRoots, int maxPerCall, int maxPerSecond, LongSupplier nanoClock) {
        this(allowedRoots, maxPerCall, new RateWindow(maxPerSecond, nanoClock), new ChatThrottle(nanoClock));
    }

    /** 주어진 한도를 쓴다(같은 한도를 받은 정책끼리 같이 센다). */
    public CommandPolicy(Set<String> allowedRoots, int maxPerCall, RateWindow commandWindow, ChatThrottle chat) {
        this(allowedRoots, maxPerCall, commandWindow, chat, null);
    }

    private CommandPolicy(Set<String> allowedRoots, int maxPerCall, RateWindow commandWindow, ChatThrottle chat, ChatThrottle commandBurst) {
        for (String r : allowedRoots) allowed.add(r.toLowerCase(Locale.ROOT).trim());
        this.maxPerCall = maxPerCall;
        this.commandWindow = commandWindow;
        this.chat = chat;
        this.commandBurst = commandBurst;
    }

    /** 허용 명령이 하나도 없는 정책(기본). 채팅 한도는 이 정책만의 것이다. */
    public static CommandPolicy denyAll() { return new CommandPolicy(Set.of(), 0, 0, System::nanoTime); }

    public static CommandPolicy allowing(Set<String> roots) { return new CommandPolicy(roots, 8, 20, System::nanoTime); }

    /**
     * 게임의 문서마다 쓰는 정책: 허용 목록({@code roots}, 비면 명령은 모두 거부)은 그 문서의 것이고, 명령의 초당 창(20개)과 채팅 한도는
     * 모든 {@code shared} 정책이 같이 쓴다. 호출당 한도(8개)는 문서마다 센다.
     */
    public static CommandPolicy shared(Set<String> roots) { return new CommandPolicy(roots, 8, SHARED_COMMANDS, SHARED_CHAT, SHARED_COMMAND_BURST); }

    public int maxPerCall() { return maxPerCall; }

    /** 명령 한 줄을 검사한다. @return 거부 사유(허용이면 null). 허용되면 초당 한도에 한 번 센다. */
    public synchronized String check(String line) {
        if (line == null || line.isBlank()) return I18n.tr("better_uiux.script.cmd_empty");
        if (line.length() > MAX_LINE) return I18n.tr("better_uiux.script.cmd_too_long", line.length());
        if (!chatSafe(line)) return I18n.tr("better_uiux.script.cmd_control_char");
        String t = line.strip();
        if (t.startsWith("/")) t = t.substring(1);
        String root = t.split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
        if (!allowed.contains(root)) return I18n.tr("better_uiux.script.cmd_not_allowed", root);
        if (!commandWindow.admit() || (commandBurst != null && !commandBurst.admit())) return I18n.tr("better_uiux.script.cmd_rate_limited");
        return null;
    }

    /**
     * 일반 채팅 한 줄을 검사한다(허용 목록은 보지 않는다). 제어 문자와 {@code §} 는 서버가 받지 않으므로(킥) 거부한다.
     * @return 거부 사유(허용이면 null). 허용되면 채팅 한도({@link ChatThrottle})에 한 번 센다.
     */
    public synchronized String checkChat(String text) {
        if (text == null || text.isBlank()) return I18n.tr("better_uiux.script.cmd_empty");
        if (text.length() > MAX_LINE) return I18n.tr("better_uiux.script.cmd_too_long", text.length());
        if (!chatSafe(text)) return I18n.tr("better_uiux.script.chat_bad_char");
        if (!chat.admit()) return I18n.tr("better_uiux.script.chat_rate_limited");
        return null;
    }

    /** 서버가 채팅·명령 패킷에서 받는 글자뿐인가(바닐라 {@code StringUtil.isAllowedChatCharacter}: 제어 문자, DEL, {@code §} 가 아님). */
    private static boolean chatSafe(String s) {
        for (int k = 0; k < s.length(); k++) {
            char c = s.charAt(k);
            if (Character.isISOControl(c) || c == '§') return false;
        }
        return true;
    }

    /** 실행할 명령 문자열({@code /} 제거). */
    public static String normalize(String line) {
        String t = line.strip();
        return t.startsWith("/") ? t.substring(1) : t;
    }

    /** 명령의 초당 개수 창. 여러 정책이 하나를 같이 쓸 수 있다. */
    public static final class RateWindow {
        private final int maxPerSecond;
        private final LongSupplier nanoClock;
        private long windowStart;
        private int windowCount;

        public RateWindow(int maxPerSecond, LongSupplier nanoClock) {
            this.maxPerSecond = maxPerSecond;
            this.nanoClock = nanoClock;
            this.windowStart = nanoClock.getAsLong();
        }

        /** 하나를 센다. 창이 찼으면 false. */
        synchronized boolean admit() {
            long now = nanoClock.getAsLong();
            if (now - windowStart >= 1_000_000_000L) {
                windowStart = now;
                windowCount = 0;
            }
            if (windowCount >= maxPerSecond) return false;
            windowCount++;
            return true;
        }
    }

    /**
     * 일반 채팅 한도. 바닐라 서버는 플레이어마다 채팅에 {@code TickThrottler(20, 20 × chat-spam-threshold-seconds)}(기본 200)를 두어
     * 메시지마다 20 을 더하고 틱마다 1 을 빼며, 200 에 닿으면(한 번에 10개) op 가 아닌 플레이어를 {@code disconnect.spam} 으로 내보낸다.
     * 여기서는 그 절반만 쓴다: 한 번에 {@value #BURST}개, 그 뒤로는 2초에 하나. 바닐라가 빼는 양(20 TPS 에서 1초에 하나)보다 느려서
     * 서버가 느려져도(TPS 가 떨어져 빼는 양이 줄어도) 쌓이지 않는다. 나머지는 플레이어가 직접 치는 채팅 몫이다.
     */
    public static final class ChatThrottle {
        public static final int BURST = 5;
        /** 명령 한 번에 쓸 수 있는 수(호출당 한도와 같다). 바닐라는 10개에 내보낸다. */
        public static final int COMMAND_BURST = 8;
        /** 메시지 하나가 차지하는 시간(2초). */
        public static final long COST = 2_000_000_000L;

        private final int burst;
        private final long cost;
        private final LongSupplier nanoClock;
        private long busyUntil;                                             // 지금까지 보낸 메시지가 다 빠지는 시각

        public ChatThrottle(LongSupplier nanoClock) { this(BURST, COST, nanoClock); }

        public ChatThrottle(int burst, long costNanos, LongSupplier nanoClock) {
            this.burst = burst;
            this.cost = costNanos;
            this.nanoClock = nanoClock;
            this.busyUntil = nanoClock.getAsLong();
        }

        /** 하나를 센다. 한도를 넘으면 false(세지 않는다). */
        synchronized boolean admit() {
            long now = nanoClock.getAsLong();
            long from = busyUntil - now > 0 ? busyUntil : now;
            if (from + cost - now > burst * cost) return false;
            busyUntil = from + cost;
            return true;
        }
    }
}
