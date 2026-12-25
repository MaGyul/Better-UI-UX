package dev.magyul.betteruiux.mc26.render;

import dev.magyul.betteruiux.core.doc.BuiltinWidgets;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.core.xml.UiNode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 문서별 {@code <video>}/{@code <audio>} 재생기 목록. 문서가 열릴 때 {@link #attach} 로 문서의 {@link UiDocument.MediaHost} 가 되고,
 * 닫힐 때 {@link #release} 로 모든 소리를 바로 멈춘다.
 *
 * <ul>
 *   <li>요소 찾기: 250ms 마다 문서에서 {@code video, audio} 를 찾아 재생기를 만들고(그려지지 않는 {@code <audio>} 도 재생되게),
 *       문서에서 빠진 요소의 재생기는 정리한다.</li>
 *   <li>안전망: 1.5초 넘게 그려지지 않은 문서(닫는 경로에서 {@link #release} 를 못 부른 경우)는 {@link #tick} 이 정리한다.
 *       그 문서가 다시 그려지면(HUD 를 F1 로 숨겼다 켬 등) Host 가 다시 등록되고 재생기를 새로 만든다(처음부터 재생).</li>
 *   <li>속성: {@code autoplay loop muted volume category}. {@code <video>} 는 예전과 같게 속성이 없으면 자동·반복 재생 + 음소거,
 *       {@code <audio>} 는 HTML 처럼 속성을 써야 켜진다. 값 {@code "false"}/{@code "0"}/{@code "off"}/{@code "no"}(대소문자 무시)는 끔, 그 밖(빈 값 포함)은 켬({@code BuiltinWidgets.MediaAttrs.flag}).</li>
 * </ul>
 */
public final class MediaPlayers {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("better_uiux");
    static final long SCAN_MS = 250, STALE_MS = 1500, TIMEUPDATE_MS = 250;

    private static final Map<UiDocument, Host> DOCS = java.util.Collections.synchronizedMap(new IdentityHashMap<>());
    private static final Map<String, MediaPlayer> BY_KEY = new ConcurrentHashMap<>();

    private MediaPlayers() {}

    /** 문서가 열릴 때(렌더 스레드). */
    public static void attach(UiDocument doc) {
        Host h = new Host();
        Host old = DOCS.put(doc, h);
        if (old != null) old.releaseAll();
        doc.setMediaHost(h);
    }

    /** 이 문서의 소리를 늘 끈다(UI Display, D54). {@code muted="false"} 와 스크립트보다 앞선다. {@link #attach} 다음에 부른다. */
    public static void silence(UiDocument doc) {
        Host h = DOCS.get(doc);
        if (h != null) h.silent = true;
    }

    /** 문서를 닫거나 바꿀 때(렌더 스레드): 소리를 바로 멈추고 텍스처를 놓는다. */
    public static void release(UiDocument doc) {
        if (doc == null) return;
        Host h = DOCS.remove(doc);
        if (h != null) h.releaseAll();
    }

    /** 클라이언트 틱마다(렌더 스레드): 한동안 그려지지 않은 문서를 정리한다. */
    public static void tick() { tick(System.currentTimeMillis()); }

    /** {@link #tick()} 을 주어진 시각으로(테스트: 오래 안 그려진 것처럼). */
    public static void tick(long now) {
        rankVideos();
        List<UiDocument> stale = new ArrayList<>();
        synchronized (DOCS) {
            for (Map.Entry<UiDocument, Host> e : DOCS.entrySet()) {
                if (!e.getValue().players.isEmpty() && now - e.getValue().lastFrameMs > STALE_MS) stale.add(e.getKey());
            }
        }
        for (UiDocument d : stale) release(d);
    }

    // ---- 해독 자리(F10v) ----

    private static volatile int maxVideos = -1;

    /** 동시에 해독하는 요소 영상 수. 설정 {@code [media] maxVideos}(1~16), 없거나 0 이면 코어 수의 절반(3~8). */
    public static int maxVideos() {
        int m = maxVideos;
        if (m < 0) m = reloadConfig();
        return m;
    }

    /** 설정을 다시 읽는다(시작, 설정 저장, {@code /uiux packs reload}). @return 새 상한 */
    public static int reloadConfig() {
        int auto = Math.max(3, Math.min(8, Runtime.getRuntime().availableProcessors() / 2));
        int m = auto;
        java.nio.file.Path base = dev.magyul.betteruiux.mc26.UiApi.baseDirOrNull();
        String v = base == null ? null : dev.magyul.betteruiux.core.doc.UiConfig.load(base.resolve("config.toml")).get("media.maxVideos");
        if (v != null) {
            try {
                int n = Integer.parseInt(v.trim().replace("\"", ""));
                if (n > 0) m = Math.min(16, n);
            } catch (NumberFormatException e) {
                LOG.warn("[better-uiux] config media.maxVideos must be a number: {}", v);
            }
        }
        maxVideos = m;
        return m;
    }

    /**
     * 해독 자리를 나눈다(클라이언트 틱마다): 자리를 원하는 요소 영상(최근에 그림) 가운데 재생 중인 것 먼저, 그다음 그린 넓이가 큰 것 순으로 상한까지.
     * 자리를 못 받은 영상은 해독하지 않고 첫 프레임이나 마지막 그림을 보여 준다. 전에는 먼저 시작한 3개만 해독해 나머지는 빈칸이었다.
     */
    static void rankVideos() {
        List<MediaPlayer> want = new ArrayList<>();
        for (MediaPlayer p : BY_KEY.values()) if (p.wantsVideoSlot()) want.add(p);
        want.sort(java.util.Comparator.comparing((MediaPlayer p) -> p.paused())
                .thenComparing(java.util.Comparator.comparingLong(MediaPlayer::drawArea).reversed())
                .thenComparing(p -> p.key));
        int max = maxVideos();
        for (int i = 0; i < want.size(); i++) want.get(i).setSlotAllowed(i < max);
    }

    /** 모든 재생을 멈춘다(월드를 나갈 때 등). */
    public static void releaseAll() {
        List<UiDocument> all;
        synchronized (DOCS) { all = new ArrayList<>(DOCS.keySet()); }
        for (UiDocument d : all) release(d);
    }

    // ---- 텍스처(McGfx) ----

    public static boolean handles(String texture) { return texture != null && texture.startsWith("media:"); }

    static ExternalImages.Frame frame(String texture, int w, int h) {
        MediaPlayer p = BY_KEY.get(texture);
        if (p == null) return null;
        p.noteDraw(w, h);
        return p.texture();
    }

    /** 지금 해독 중인 요소 영상 수(GameTest 용). */
    public static int decodingCount() {
        int n = 0;
        for (MediaPlayer p : BY_KEY.values()) if (p.decoding()) n++;
        return n;
    }

    /** 재생하지 못한 요소 재생기면 {원래 src, 까닭}, 아니면 null. */
    static String[] failure(String texture) {
        MediaPlayer p = BY_KEY.get(texture);
        return p != null && p.state() == MediaPlayer.State.FAILED ? new String[] {p.src, String.valueOf(p.error())} : null;
    }

    /** 문서의 이 요소 재생기(스크립트 API). 없으면 null. */
    static MediaPlayer playerOf(UiDocument doc, UiNode node) {
        Host h = DOCS.get(doc);
        return h == null ? null : h.players.get(node.uid());
    }

    /** 지금 재생기 수(테스트/디버그). */
    public static int activeCount() { return BY_KEY.size(); }

    /** 지금 엔진에 넘긴 소리 수(테스트/디버그). */
    public static int soundCount() { return MediaPlayer.soundCount(); }

    /** 재생기 상태(테스트/디버그). {@code key} 는 재생기마다 새로 붙는 텍스처 이름({@code media:<번호>}): 바뀌면 재생기를 다시 만든 것이다.
     * {@code soundStarts}: 소리 스트림을 만든 횟수(늘면 그 자리에서 다시 재생한 것이다). */
    public record Debug(String id, boolean video, String state, boolean playing, boolean soundActive, boolean textureReady,
                        long positionMs, String decoder, String error, String key, long framePtsMs, int videoFailures, int soundStarts,
                        int decodeSide, boolean decoding, boolean slotAllowed, long drawArea, boolean wantsSlot) {}

    /** 문서에서 그 id 의 재생기가 내는 소리 객체의 지금 볼륨(소리가 없으면 -1, GameTest 용). */
    public static float soundVolume(UiDocument doc, String id) {
        Host h = DOCS.get(doc);
        if (h == null) return -1;
        for (Map.Entry<Integer, MediaPlayer> e : h.players.entrySet()) {
            UiNode n = h.nodes.get(e.getKey());
            if (n != null && id.equals(n.attr("id"))) return e.getValue().soundVolume();
        }
        return -1;
    }

    /** 문서의 재생기들 상태(렌더 스레드). */
    public static List<Debug> debug(UiDocument doc) {
        Host h = DOCS.get(doc);
        List<Debug> out = new ArrayList<>();
        if (h == null) return out;
        for (Map.Entry<Integer, MediaPlayer> e : h.players.entrySet()) {
            MediaPlayer p = e.getValue();
            var info = p.info();
            UiNode n = h.nodes.get(e.getKey());
            out.add(new Debug(n == null ? null : n.attr("id"), p.video, p.state().name(), !p.paused(), p.soundActive(), p.textureReady(),
                    p.currentMs(), info == null ? null : info.decoder(), p.error(), p.key, p.shownPtsMs(), p.videoFailures(), p.soundStarts(),
                    p.decodeSide(), p.decoding(), p.slotAllowed(), p.drawArea(), p.wantsVideoSlot()));
        }
        return out;
    }

    // ---- 문서 하나 ----

    static final class Host implements UiDocument.MediaHost {
        final Map<Integer, MediaPlayer> players = new HashMap<>();
        final Map<Integer, UiNode> nodes = new HashMap<>();
        /** 스크립트 스레드가 읽는 상태(프레임마다, 조작 직후 갱신). */
        final Map<Integer, UiDocument.MediaState> snapshots = new ConcurrentHashMap<>();
        /** 이벤트를 낸 마지막 상태(렌더 스레드만): 프레임 사이에 바뀐 것(스크립트의 play() 등)도 이벤트가 나가게 따로 둔다. */
        private final Map<Integer, UiDocument.MediaState> evented = new HashMap<>();
        boolean silent;
        volatile long lastFrameMs = System.currentTimeMillis();
        private long lastScanMs;

        @Override
        public void frame(UiDocument doc) {
            long now = System.currentTimeMillis();
            lastFrameMs = now;
            // 오래 안 그려져 tick 이 정리한 뒤 다시 그려지면 다시 등록한다(안 그러면 추적 밖에서 재생기를 만들어 release 가 못 멈춘다)
            if (doc.mediaHost() == this && DOCS.get(doc) != this) {
                Host old = DOCS.put(doc, this);
                if (old != null) old.releaseAll();
            }
            if (now - lastScanMs >= SCAN_MS) {
                lastScanMs = now;
                scan(doc);
            }
            for (Map.Entry<Integer, MediaPlayer> e : players.entrySet()) {
                MediaPlayer p = e.getValue();
                p.frame();
                UiDocument.MediaState st = p.mediaState();
                snapshots.put(e.getKey(), st);
                UiNode n = nodes.get(e.getKey());
                if (n != null) events(doc, n, p, evented.put(e.getKey(), st), st, now);
            }
        }

        private static String unquote(String v) {
        if (v.length() >= 2 && (v.charAt(0) == '"' || v.charAt(0) == '\'') && v.charAt(v.length() - 1) == v.charAt(0)) return v.substring(1, v.length() - 1);
        return v;
    }

    private void scan(UiDocument doc) {
            Set<Integer> seen = new HashSet<>();
            for (String tag : new String[] {"video", "audio"}) {
                for (UiElement el : doc.queryAll(tag)) {
                    UiNode n = el.node();
                    // 그리기와 같은 값: 계산된 스타일의 src(시트 규칙이 속성을 덮을 수 있다, code-issues 8.12-7). 아직 놓이지 않았으면 속성(팩 본 문서의 상대 경로를 푼다)
                    String styled = el.style("src");
                    String src = styled != null && !styled.isBlank() ? unquote(styled.trim()) : doc.assetUrl(n.attr("src"));
                    if (src == null || src.isBlank()) {
                        if (players.containsKey(n.uid())) seen.add(n.uid());   // CSS 의 src 로 그려지는 <video>
                        continue;
                    }
                    seen.add(n.uid());
                    MediaPlayer p = ensure(n, tag.equals("video"), src);
                    applyAttributes(p, n, silent);
                }
            }
            players.entrySet().removeIf(e -> {
                if (seen.contains(e.getKey())) return false;
                nodes.remove(e.getKey());
                snapshots.remove(e.getKey());
                evented.remove(e.getKey());
                BY_KEY.remove(e.getValue().key);
                e.getValue().release();
                return true;
            });
        }

        @Override
        public UiDocument.MediaState state(UiNode node) { return snapshots.get(node.uid()); }   // 어느 스레드에서든 읽을 수 있다

        @Override
        public void control(UiNode node, String action, double value) {
            MediaPlayer p = players.get(node.uid());
            if (p == null) return;
            switch (action) {
                case "play" -> p.play();
                case "pause" -> p.pause();
                case "seek" -> p.seek(Math.round(value));
                default -> { }
            }
            snapshots.put(node.uid(), p.mediaState());
        }

        @Override
        public String texture(UiNode node, String src) {
            MediaPlayer p = ensure(node, true, src);
            return p.key;
        }

        private MediaPlayer ensure(UiNode n, boolean video, String src) {
            MediaPlayer p = players.get(n.uid());
            if (p != null && p.src.equals(src.trim()) && p.video == video) return p;
            if (p != null) {                                           // src 가 바뀌었다
                BY_KEY.remove(p.key);
                p.release();
            }
            p = new MediaPlayer(video, src);
            applyAttributes(p, n, silent);
            players.put(n.uid(), p);
            nodes.put(n.uid(), n);
            snapshots.put(n.uid(), p.mediaState());
            evented.remove(n.uid());
            BY_KEY.put(p.key, p);
            return p;
        }

        void releaseAll() {
            for (MediaPlayer p : players.values()) {
                BY_KEY.remove(p.key);
                p.release();
            }
            players.clear();
            nodes.clear();
            snapshots.clear();
            evented.clear();
        }

        /**
         * 상태 변화 → 스크립트 이벤트(리스너가 있을 때만 실제로 나간다). 순서는 HTML 과 같게:
         * 준비 {@code loadedmetadata → canplay}, 실패 {@code error}, 재생 {@code play}, 멈춤 {@code pause}(끝이면 이어서 {@code ended}),
         * 시간 이동 {@code seeked → timeupdate}, 재생 중 {@code timeupdate}(250ms 마다), 음소거/볼륨 {@code volumechange}, 배속 {@code ratechange}.
         */
        private static void events(UiDocument doc, UiNode n, MediaPlayer p, UiDocument.MediaState a, UiDocument.MediaState b, long now) {
            if (a == null) a = new UiDocument.MediaState(false, false, false, false, false, false, 0, 0, b.muted(), b.volume(), null, b.playbackRate());
            if (!a.ready() && b.ready()) {
                doc.fireMediaEvent(n, "loadedmetadata");
                doc.fireMediaEvent(n, "canplay");
            }
            if (!a.failed() && b.failed()) doc.fireMediaEvent(n, "error");
            if (!a.playing() && b.playing()) doc.fireMediaEvent(n, "play");
            if (a.playing() && !b.playing()) doc.fireMediaEvent(n, "pause");
            if (!a.ended() && b.ended()) doc.fireMediaEvent(n, "ended");
            if (p.takeSeeked()) {
                doc.fireMediaEvent(n, "seeked");
                doc.fireMediaEvent(n, "timeupdate");
                p.lastTimeupdateMs = now;
            } else if (b.playing() && now - p.lastTimeupdateMs >= TIMEUPDATE_MS) {
                doc.fireMediaEvent(n, "timeupdate");
                p.lastTimeupdateMs = now;
            }
            if (a.muted() != b.muted() || a.volume() != b.volume()) doc.fireMediaEvent(n, "volumechange");
            if (a.playbackRate() != b.playbackRate()) doc.fireMediaEvent(n, "ratechange");
        }
    }

    /** 노드 속성 → 재생기(바뀐 것만 반영). 스크립트가 바꾼 속성도 다음 찾기 때 반영된다. */
    static void applyAttributes(MediaPlayer p, UiNode n, boolean silent) {
        boolean v = p.video;
        p.autoplay = flag(n.attr("autoplay"), v);
        p.setLoop(flag(n.attr("loop"), v));
        p.setMuted(silent || flag(n.attr("muted"), v));
        p.setPlaybackRate(rate(n.attr("playbackrate")));
        p.setPreservesPitch(flag(n.attr("preservespitch"), true));
        p.setVolume(volume(n.attr("volume")));
        p.category = MediaPlayer.category(n.attr("category"));
    }

    static boolean flag(String value, boolean absentDefault) { return BuiltinWidgets.MediaAttrs.flag(value, absentDefault); }   // 컨트롤 바와 같은 규칙

    static float volume(String value) { return BuiltinWidgets.MediaAttrs.volume(value); }

    /** {@code playbackrate} 속성: 숫자가 아니면 1(재생기가 0.25~4 로 자른다). */
    static double rate(String value) {
        if (value == null || value.isBlank()) return 1;
        try {
            double d = Double.parseDouble(value.trim());
            return Double.isFinite(d) && d > 0 ? d : 1;
        } catch (NumberFormatException e) {
            return 1;
        }
    }
}
