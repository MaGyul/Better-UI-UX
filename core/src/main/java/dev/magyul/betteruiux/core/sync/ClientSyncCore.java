package dev.magyul.betteruiux.core.sync;

import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.i18n.Msg;

import dev.magyul.betteruiux.core.sync.SyncMessage.Action;
import dev.magyul.betteruiux.core.sync.SyncMessage.BundleChunk;
import dev.magyul.betteruiux.core.sync.SyncMessage.BundleManifest;
import dev.magyul.betteruiux.core.sync.SyncMessage.BundleNeed;
import dev.magyul.betteruiux.core.sync.SyncMessage.ClientHello;
import dev.magyul.betteruiux.core.sync.SyncMessage.CloseUi;
import dev.magyul.betteruiux.core.sync.SyncMessage.OpenUi;
import dev.magyul.betteruiux.core.sync.SyncMessage.ServerHello;
import dev.magyul.betteruiux.core.sync.SyncMessage.StateClear;
import dev.magyul.betteruiux.core.sync.SyncMessage.StateSet;
import dev.magyul.betteruiux.core.sync.SyncMessage.StateSnapshot;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 클라이언트 쪽 동기화 로직(마인크래프트 비의존). 서버가 보낸 모든 것을 검증하고, 어긋나면 서버 기능을 끈다(게임 연결은 그대로).
 * 서버 UI 는 번들 캐시({@link BundleCache})에 해시를 확인해 저장한 파일만 쓸 수 있다.
 */
public final class ClientSyncCore {
    /** 클라이언트의 번들 캐시(서버별 폴더). 구현체는 파일 저장을 원자적으로 해야 한다. */
    public interface BundleCache {
        /** 지금 캐시에 있는 번들 해시(없으면 빈 문자열). */
        String bundleHash();

        /** 캐시에 있는 파일들의 sha256(경로 → 해시). */
        Map<String, byte[]> fileHashes();

        /** 새로 받은 파일을 저장하고, 매니페스트에 없는 옛 파일은 지운다. 번들 해시도 함께 저장한다. */
        void store(BundleManifest manifest, Map<String, byte[]> newFiles);

        /** 이 파일을 받아야 하는가. 클라이언트에 이미 있는 UI 팩의 파일({@code _packs/…})은 받지 않는다. */
        default boolean wanted(String path) { return true; }
    }

    /** 클라이언트 쪽 이벤트. 모두 렌더 스레드에서 처리하도록 글루가 넘긴다. */
    public interface Listener {
        /** 번들이 캐시에 준비됐다(변경 없음 포함). */
        void onBundleReady(BundleManifest manifest, int policy);

        /** 인사를 마쳤고 캐시의 번들이 서버 것과 같다(받을 것이 없어 {@link #onBundleReady} 는 불리지 않는다). */
        default void onBundleCurrent() {}

        /** 발행 조각을 보내는 중(보낸 수 / 전체). */
        default void onPublishProgress(int sent, int total) {}

        void onOpenUi(String id, Map<String, Object> params);

        void onCloseUi(String id);

        /** 서버 값이 바뀌었다(전체 현재 값). */
        void onState(Map<String, Object> values);

        /** 발행 결과(stage 0 = 시작 승인/거부, 1 = 저장 완료/실패). */
        default void onPublishResult(int stage, boolean ok, Msg message) {}

        /** 이 번호의 Display 엔티티에 UI 를 붙인다(이미 있으면 바꾼다, F13d). 엔티티는 조금 늦게 올 수도 있다. */
        default void onDisplay(int entity, DisplayContent content) {}

        /** 표시물 자리가 다 찼다: 이미 없어진 엔티티가 있으면 {@link #displayGone} 으로 알려 자리를 낸다(먼 곳으로 옮기면 한 틱에 모두 바뀐다). */
        default void onDisplaysFull() {}

        /** 엔티티에서 UI 만 뗀다. */
        default void onDisplayClear(int entity) {}

        /** 서버 기능이 꺼졌다(버전 불일치, 프로토콜 위반 등). */
        void onDisabled(String reason);
    }

    private final ServerSyncCore.Outbox out;
    private final BundleCache cache;
    private final Listener listener;
    private boolean active, disabled;
    private int policy;
    private BundleManifest pendingManifest;
    private BundleAssembler assembler;
    private final Map<String, Object> state = new LinkedHashMap<>();
    /** UI 가 붙어 있는 엔티티 번호. */
    private final java.util.Set<Integer> displays = new java.util.HashSet<>();
    /** 서버가 지키는 한도의 두 배(네트워크가 몰아서 전해도 정상 서버의 것은 버리지 않게). */
    private final RateLimiter displayLimiter;
    private boolean manifestSwitched;
    /**
     * 받는 중에 지금 목록으로 바뀌었다(지금 목록이 끝날 때까지 유지). 서버는 바뀌기 전에 보낸 요청에도 새 내용으로 답하므로,
     * 지금 목록에서 요청하지 않은 파일(캐시에 이미 있는 새 파일)의 조각이 올 수 있다: 버린다(code-issues 8.10-6).
     */
    private boolean resynced;
    private java.util.ArrayDeque<BundleChunk> publishQueue;
    private boolean publishWaiting;
    private int publishTotal;

    public ClientSyncCore(ServerSyncCore.Outbox out, BundleCache cache, Listener listener) { this(out, cache, listener, System::nanoTime); }

    ClientSyncCore(ServerSyncCore.Outbox out, BundleCache cache, Listener listener, java.util.function.LongSupplier nanos) {
        this.displayLimiter = new RateLimiter(2 * SyncLimits.DISPLAYS_PER_SECOND, 2 * SyncLimits.MAX_DISPLAYS, nanos);
        this.out = out;
        this.cache = cache;
        this.listener = listener;
    }

    public boolean active() { return active && !disabled; }

    public Map<String, Object> state() { return Map.copyOf(state); }

    /** 서버가 알린 정책(0 = server-first, 1 = local-first). 인사 전에는 1. */
    public int policy() { return policy; }

    /** 화면을 닫았음을 서버에 알린다. */
    public void closedUi(String id) {
        if (active() && UiIds.valid(id)) out.send(new SyncMessage.UiClosed(id));
    }

    /**
     * 파일들을 서버에 발행한다(서버가 권한을 확인한다). 한 번에 하나만. 파일 수/크기 상한을 넘으면 예외.
     * @return 시작했으면 true(결과는 {@link Listener#onPublishResult})
     */
    public boolean publish(Map<String, byte[]> files) throws SyncException {
        if (!active()) return false;
        if (publishWaiting || publishQueue != null) throw new SyncException(I18n.msg("better_uiux.sync.publish.busy"));
        if (files.isEmpty() || files.size() > SyncLimits.MAX_PUBLISH_FILES) throw new SyncException(I18n.msg("better_uiux.sync.publish.bad_file_count"));
        BundleManifest m = Bundle.manifestOf(files);
        long total = 0;
        for (var f : m.files()) total += f.size();
        if (total > SyncLimits.MAX_PUBLISH_BYTES) throw new SyncException(I18n.msg("better_uiux.sync.publish.too_large", SyncLimits.MAX_PUBLISH_BYTES / 1024));
        SyncMessage.PublishBegin begin = new SyncMessage.PublishBegin(m);
        // 파일 목록은 패킷 하나로 보낸다: 경로가 아주 길거나 많으면 클라이언트→서버 패킷 상한을 넘는다(넘으면 보내지 않는다)
        if (SyncCodec.encode(begin).length > SyncLimits.MAX_C2S) {
            throw new SyncException(I18n.msg("better_uiux.sync.publish.list_too_long"));
        }
        java.util.ArrayDeque<BundleChunk> q = new java.util.ArrayDeque<>();
        for (var f : m.files()) q.addAll(Bundle.chunks(f.path(), files.get(f.path())));
        publishQueue = q;
        publishTotal = q.size();
        publishWaiting = true;
        out.send(begin);
        return true;
    }

    /** 발행 중인가(시작 승인을 기다리거나 조각을 보내는 중). */
    public boolean publishing() { return publishWaiting || publishQueue != null; }

    /** 번들 파일을 받는 중인가(끝나면 {@link Listener#onBundleReady}). */
    public boolean receivingBundle() { return assembler != null; }

    /** 틱마다: 승인된 발행의 조각을 조금씩 보낸다(서버의 메시지 한도를 넘지 않도록). */
    public void tick() {
        if (publishWaiting || publishQueue == null || !active()) return;
        for (int i = 0; i < SyncLimits.PUBLISH_CHUNKS_PER_TICK && !publishQueue.isEmpty(); i++) out.send(publishQueue.poll());
        listener.onPublishProgress(publishTotal - publishQueue.size(), publishTotal);
        if (publishQueue.isEmpty()) publishQueue = null;
    }

    /** 서버에 접속했을 때 부른다: 인사를 보낸다. */
    public void connected() { out.send(new ClientHello(SyncLimits.PROTOCOL, cache.bundleHash())); }

    private void disable(String reason) {
        if (disabled) return;
        disabled = true;
        active = false;
        assembler = null;
        pendingManifest = null;
        listener.onDisabled(reason);
    }

    /** 서버 메시지를 처리한다. 패킷 해독 실패는 {@link #protocolViolation} 로. */
    public void onMessage(SyncMessage m) {
        if (disabled) return;
        try {
            switch (m) {
                case ServerHello h -> hello(h);
                case BundleManifest b -> manifest(b);
                case BundleChunk c -> chunk(c);
                case OpenUi o -> {
                    if (!active) throw new SyncException("인사 전의 화면 열기");
                    if (!UiIds.valid(o.id())) throw new SyncException("UI id 가 올바르지 않습니다");
                    listener.onOpenUi(o.id(), o.params());
                }
                case CloseUi c -> {
                    if (!active) throw new SyncException("인사 전의 화면 닫기");
                    listener.onCloseUi(c.id());
                }
                case StateSet s -> {
                    if (!active) throw new SyncException("인사 전의 상태");
                    if (!state.containsKey(s.key()) && state.size() >= SyncLimits.MAX_STATE_KEYS) throw new SyncException("상태 키가 너무 많습니다");
                    state.put(s.key(), s.value());
                    listener.onState(Map.copyOf(state));
                }
                case StateClear s -> {
                    if (!active) throw new SyncException("인사 전의 상태");
                    state.remove(s.key());
                    listener.onState(Map.copyOf(state));
                }
                case StateSnapshot s -> {
                    if (!active) throw new SyncException("인사 전의 상태");
                    state.clear();
                    state.putAll(s.values());
                    listener.onState(Map.copyOf(state));
                }
                case SyncMessage.DisplaySet d -> {
                    if (!active) throw new SyncException("인사 전의 표시물");
                    boolean more = !displays.contains(d.entity());
                    if (more && displays.size() >= SyncLimits.MAX_DISPLAYS) listener.onDisplaysFull();
                    if (more && displays.size() >= SyncLimits.MAX_DISPLAYS || !displayLimiter.allow()) return;   // 넘치는 것은 버린다
                    displays.add(d.entity());
                    listener.onDisplay(d.entity(), d.content());
                }
                case SyncMessage.DisplayClear d -> {
                    if (!active) throw new SyncException("인사 전의 표시물");
                    if (displays.remove(d.entity())) listener.onDisplayClear(d.entity());
                }
                case SyncMessage.PublishResult r -> {
                    if (!active) throw new SyncException("인사 전의 발행 결과");
                    if (r.stage() == 0) {
                        publishWaiting = false;
                        if (!r.ok()) publishQueue = null;
                    } else {
                        publishQueue = null;
                    }
                    listener.onPublishResult(r.stage(), r.ok(), r.message());
                }
                default -> throw new SyncException("서버가 보낼 수 없는 메시지: " + m.getClass().getSimpleName());
            }
        } catch (SyncException e) {
            disable(e.getMessage());
        }
    }

    /** 그 엔티티가 이 클라이언트에서 없어졌다(서버는 따로 알리지 않는다). */
    public void displayGone(int entity) { displays.remove(entity); }

    public void protocolViolation(String reason) { disable(reason); }

    private void hello(ServerHello h) throws SyncException {
        if (h.protocol() != SyncLimits.PROTOCOL) {
            disable("서버 동기화 프로토콜 버전이 다릅니다(서버 " + h.protocol() + ", 클라이언트 " + SyncLimits.PROTOCOL + ")");
            return;
        }
        active = true;
        policy = h.policy();
        if (h.policy() != 0 && h.policy() != 1) throw new SyncException("알 수 없는 정책: " + h.policy());
        if (h.bundleHash().equals(cache.bundleHash())) listener.onBundleCurrent();   // 서버는 목록을 다시 보내지 않는다
    }

    private void manifest(BundleManifest b) throws SyncException {
        if (!active) throw new SyncException("인사 전의 번들 목록");
        Bundle.validate(b);                                                       // 경로/크기/중복/해시
        List<String> need = new java.util.ArrayList<>(Bundle.missing(b, cache.fileHashes()));
        need.removeIf(path -> !cache.wanted(path));                               // 이미 가진 UI 팩의 파일은 받지 않는다
        manifestSwitched = pendingManifest != null || assembler != null;      // 받는 중에 새 목록이 왔다: 이전 목록의 조각이 아직 도착할 수 있다
        resynced = manifestSwitched;
        pendingManifest = b;
        assembler = null;
        if (need.isEmpty()) {
            cache.store(b, Map.of());
            pendingManifest = null;
            listener.onBundleReady(b, policy);
            return;
        }
        assembler = new BundleAssembler(b, need);
        // 클라이언트→서버 패킷은 로더에 따라 32KB 로 제한되므로 요청 목록을 나눠 보낸다(서버는 도착 순서대로 보낸다).
        for (int i = 0; i < need.size(); i += 32) out.send(new BundleNeed(need.subList(i, Math.min(need.size(), i + 32))));
    }

    private void chunk(BundleChunk c) throws SyncException {
        if (assembler == null || pendingManifest == null) {
            if (manifestSwitched) return;                                     // 목록이 바뀌기 전의 조각: 조용히 버린다
            throw new SyncException("요청하지 않은 번들 조각");
        }
        if (resynced && !assembler.wants(c.path())) return;                  // 옛 요청에 대한 새 내용: 이 목록은 그 파일을 이미 가졌다
        try {
            assembler.accept(c);
        } catch (SyncException e) {
            if (manifestSwitched) return;
            throw e;
        }
        manifestSwitched = false;
        if (!assembler.complete()) return;
        BundleManifest m = pendingManifest;
        Map<String, byte[]> files = assembler.files();
        assembler = null;
        pendingManifest = null;
        cache.store(m, files);
        listener.onBundleReady(m, policy);
    }

    /** 버튼 동작을 서버로 보낸다(서버 기능이 켜져 있을 때만). */
    public boolean sendAction(String uiId, String actionId, Map<String, Object> args) {
        if (!active()) return false;
        if (!UiIds.valid(uiId) || !UiIds.valid(actionId)) return false;
        out.send(new Action(uiId, actionId, args));
        return true;
    }
}
