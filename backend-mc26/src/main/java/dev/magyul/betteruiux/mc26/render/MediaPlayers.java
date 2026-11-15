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
 *   <li>안전망: 1.5초 넘게 그려지지 않은 문서(닫는 경로에서 {@link #release} 를 못 부른 경우)는 {@link #tick} 이 정리한다.</li>
 *   <li>속성: {@code autoplay loop muted volume category}. {@code <video>} 는 예전과 같게 속성이 없으면 자동·반복 재생 + 음소거,
 *       {@code <audio>} 는 HTML 처럼 속성을 써야 켜진다. 값 {@code "false"}/{@code "0"} 은 끔, 그 밖(빈 값 포함)은 켬.</li>
 * </ul>
 */
public final class MediaPlayers {
    static final long SCAN_MS = 250, STALE_MS = 1500;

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

    /** 문서를 닫거나 바꿀 때(렌더 스레드): 소리를 바로 멈추고 텍스처를 놓는다. */
    public static void release(UiDocument doc) {
        if (doc == null) return;
        Host h = DOCS.remove(doc);
        if (h != null) h.releaseAll();
    }

    /** 클라이언트 틱마다(렌더 스레드): 한동안 그려지지 않은 문서를 정리한다. */
    public static void tick() {
        long now = System.currentTimeMillis();
        List<UiDocument> stale = new ArrayList<>();
        synchronized (DOCS) {
            for (Map.Entry<UiDocument, Host> e : DOCS.entrySet()) {
                if (!e.getValue().players.isEmpty() && now - e.getValue().lastFrameMs > STALE_MS) stale.add(e.getKey());
            }
        }
        for (UiDocument d : stale) release(d);
    }

    /** 모든 재생을 멈춘다(월드를 나갈 때 등). */
    public static void releaseAll() {
        List<UiDocument> all;
        synchronized (DOCS) { all = new ArrayList<>(DOCS.keySet()); }
        for (UiDocument d : all) release(d);
    }

    // ---- 텍스처(McGfx) ----

    public static boolean handles(String texture) { return texture != null && texture.startsWith("media:"); }

    static ExternalImages.Frame frame(String texture) {
        MediaPlayer p = BY_KEY.get(texture);
        return p == null ? null : p.texture();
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

    /** 재생기 상태(테스트/디버그). */
    public record Debug(String id, boolean video, String state, boolean playing, boolean soundActive, boolean textureReady,
                        long positionMs, String decoder, String error) {}

    /** 문서의 재생기들 상태(렌더 스레드). */
    public static List<Debug> debug(UiDocument doc) {
        Host h = DOCS.get(doc);
        List<Debug> out = new ArrayList<>();
        if (h == null) return out;
        for (Map.Entry<Integer, MediaPlayer> e : h.players.entrySet()) {
            MediaPlayer p = e.getValue();
            var info = p.info();
            out.add(new Debug(h.ids.get(e.getKey()), p.video, p.state().name(), !p.paused(), p.soundActive(), p.textureReady(),
                    p.currentMs(), info == null ? null : info.decoder(), p.error()));
        }
        return out;
    }

    // ---- 문서 하나 ----

    static final class Host implements UiDocument.MediaHost {
        final Map<Integer, MediaPlayer> players = new HashMap<>();
        final Map<Integer, String> ids = new HashMap<>();             // 요소 id(확인용)
        volatile long lastFrameMs = System.currentTimeMillis();
        private long lastScanMs;

        @Override
        public void frame(UiDocument doc) {
            long now = System.currentTimeMillis();
            lastFrameMs = now;
            if (now - lastScanMs >= SCAN_MS) {
                lastScanMs = now;
                scan(doc);
            }
            for (MediaPlayer p : players.values()) p.frame();
        }

        private void scan(UiDocument doc) {
            Set<Integer> seen = new HashSet<>();
            for (String tag : new String[] {"video", "audio"}) {
                for (UiElement el : doc.queryAll(tag)) {
                    UiNode n = el.node();
                    String src = n.attr("src");
                    if (src == null || src.isBlank()) {
                        if (players.containsKey(n.uid())) seen.add(n.uid());   // CSS 의 src 로 그려지는 <video>
                        continue;
                    }
                    seen.add(n.uid());
                    MediaPlayer p = ensure(n, tag.equals("video"), src);
                    applyAttributes(p, n);
                }
            }
            players.entrySet().removeIf(e -> {
                if (seen.contains(e.getKey())) return false;
                ids.remove(e.getKey());
                BY_KEY.remove(e.getValue().key);
                e.getValue().release();
                return true;
            });
        }

        @Override
        public UiDocument.MediaState state(UiNode node) {
            MediaPlayer p = players.get(node.uid());
            return p == null ? null : p.mediaState();
        }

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
            applyAttributes(p, n);
            players.put(n.uid(), p);
            ids.put(n.uid(), n.attr("id"));
            BY_KEY.put(p.key, p);
            return p;
        }

        void releaseAll() {
            for (MediaPlayer p : players.values()) {
                BY_KEY.remove(p.key);
                p.release();
            }
            players.clear();
            ids.clear();
        }
    }

    /** 노드 속성 → 재생기(바뀐 것만 반영). 스크립트가 바꾼 속성도 다음 찾기 때 반영된다. */
    static void applyAttributes(MediaPlayer p, UiNode n) {
        boolean v = p.video;
        p.autoplay = flag(n.attr("autoplay"), v);
        p.loop = flag(n.attr("loop"), v);
        p.setMuted(flag(n.attr("muted"), v));
        p.volume = volume(n.attr("volume"));
        p.category = MediaPlayer.category(n.attr("category"));
    }

    static boolean flag(String value, boolean absentDefault) { return BuiltinWidgets.MediaAttrs.flag(value, absentDefault); }   // 컨트롤 바와 같은 규칙

    static float volume(String value) { return BuiltinWidgets.MediaAttrs.volume(value); }
}
