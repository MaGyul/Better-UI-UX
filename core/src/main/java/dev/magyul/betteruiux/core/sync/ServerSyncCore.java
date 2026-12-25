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
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * 서버 쪽 동기화 로직(마인크래프트 비의존). 전송은 {@link Outbox} 로 추상화되어 있어, 패킷을 어떻게 보내는지(Fabric/NeoForge)와 무관하게
 * 같은 규칙으로 동작하고 단위 테스트가 된다. 클라이언트가 보낸 모든 것은 검증하며, 어긋나면 위반으로 세고 일정 횟수를 넘으면 그 클라이언트를 무시한다.
 */
public final class ServerSyncCore {
    /** 메시지를 상대에게 보낸다. */
    @FunctionalInterface
    public interface Outbox {
        void send(SyncMessage m);
    }

    /** 서버가 배포하는 번들(파일 내용 + 매니페스트). */
    public record ServerBundle(Map<String, byte[]> files, BundleManifest manifest) {
        public static final ServerBundle EMPTY = new ServerBundle(Map.of(), new BundleManifest(Bundle.bundleHash(List.of()), List.of()));
    }

    /**
     * 서버 액션 처리기. {@code uiId} 는 그 동작을 보낸 화면(그 플레이어에게 열려 있음을 확인한 것)이고, {@code args} 는 스키마를 통과한 값이다.
     * 처리기는 {@code uiId} 로 자기 화면에서 온 동작인지 스스로 확인할 수도 있다.
     */
    @FunctionalInterface
    public interface ActionHandler {
        void handle(String playerId, String uiId, Map<String, Object> args);
    }

    /** @param uiIds 이 동작을 보낼 수 있는 화면(비어 있으면 열린 화면 어디서든) */
    private record ActionEntry(ActionSchema schema, Set<String> uiIds, ActionHandler handler) {}

    /** 위반이 이 횟수를 넘으면 그 클라이언트의 동기화를 끈다(연결은 끊지 않는다). */
    public static final int MAX_VIOLATIONS = 10;
    /** 이 시간 동안 위반이 없으면 위반 횟수를 0 으로 되돌린다(실수로 몇 번 틀린 것과 계속되는 공격을 구분한다). */
    private static final long VIOLATION_DECAY_NANOS = 60_000_000_000L;
    private static final int CHUNKS_PER_TICK = 8;
    /** 세션 하나가 보낼 차례를 기다리는 조각 내용의 상한(바이트). 정상 클라이언트는 번들 하나 크기를 넘지 않는다. */
    static final long MAX_PENDING_BYTES = SyncLimits.MAX_BUNDLE_BYTES;

    private volatile ServerBundle bundle = ServerBundle.EMPTY;
    private volatile int policy;
    private volatile Publisher publisher;
    private final Map<String, ActionEntry> actions = new ConcurrentHashMap<>();

    /** @param policy 0 = server-first(서버 번들이 같은 id 의 로컬 파일을 덮음), 1 = local-first */
    public ServerSyncCore(int policy) { this.policy = policy; }

    public void setPolicy(int policy) { this.policy = policy; }

    /** 에디터 발행을 받는 쪽(서버 글루). 없으면 발행은 모두 거부된다. */
    public interface Publisher {
        /** 이 플레이어가 발행할 권한이 있는가(예: 권한 레벨 4). 호출 시점의 권한을 본다. */
        boolean mayPublish(String playerId);

        /**
         * 발행을 받기 전에 파일 목록만 보고 거절할 이유가 있는지 본다(예: 받고 나면 번들 상한을 넘는다). 다 올린 뒤에 실패하지 않게 한다.
         * @return 거절 사유(받아도 되면 null)
         */
        default Msg checkPublish(String playerId, BundleManifest manifest) { return null; }

        /** 검증과 조립이 끝난 파일을 저장하고 번들에 적용한다. 실패하면 {@link SyncException}. */
        void publish(String playerId, Map<String, byte[]> files) throws SyncException;
    }

    public void setPublisher(Publisher p) { this.publisher = p; }

    /** 배포할 번들을 바꾼다. 검사(경로, 크기, 형식)에 걸리면 {@link SyncException}. */
    public void setBundle(Map<String, byte[]> files) throws SyncException {
        this.bundle = new ServerBundle(Map.copyOf(files), Bundle.manifestOf(files));
    }

    public ServerBundle bundle() { return bundle; }

    /** 서버 액션을 등록한다. XML 의 {@code onClick="server:<id>"} 가 이 id 를 부른다. 이 서버가 연 화면이면 어느 화면에서든 받는다. */
    public void registerAction(String id, ActionSchema schema, ActionHandler handler) {
        registerAction(id, schema, Set.of(), handler);
    }

    /**
     * 서버 액션을 등록한다. {@code uiIds} 가 비어 있지 않으면 그 화면에서 보낸 동작만 받고, 다른 화면에서 온 것은 거절한다(위반으로 센다).
     * 다른 모드의 화면을 연 클라이언트가 이 동작을 부르지 못하게 한다.
     *
     * @param uiIds 이 동작을 보낼 수 있는 화면 id(비면 제한 없음)
     */
    public void registerAction(String id, ActionSchema schema, java.util.Collection<String> uiIds, ActionHandler handler) {
        if (!UiIds.valid(id)) throw new IllegalArgumentException("액션 id 가 올바르지 않습니다: " + id);
        java.util.Objects.requireNonNull(schema, "schema");
        java.util.Objects.requireNonNull(handler, "handler");
        for (String ui : uiIds) {
            if (!UiIds.valid(ui)) throw new IllegalArgumentException("UI id 가 올바르지 않습니다: " + ui);
        }
        actions.put(id, new ActionEntry(schema, Set.copyOf(uiIds), handler));
    }

    public ServerSession connect(String playerId, Outbox out, LongSupplier nanos) { return new ServerSession(playerId, out, nanos); }

    /** 플레이어 한 명과의 동기화 상태. 서버 스레드에서만 쓴다. */
    public final class ServerSession {
        private final String playerId;
        private final Outbox out;
        private final RateLimiter messages, actionLimiter;
        private boolean active, disabled, helloSeen;
        private int violations;
        private long lastViolation;
        private final LongSupplier nanos;
        private final Set<String> openUis = new HashSet<>();
        /**
         * 열려 있는 화면을 같은 id 로 다시 열면 클라이언트는 옛 화면을 닫으며 닫힘을 알린다. 그 닫힘이 새로 연 화면을 지우지 않도록
         * id 마다 그런 닫힘이 몇 번 올지 센다(code-issues 8.10-5). 다른 id 의 화면은 클라이언트가 바꿀 때 닫힘을 알리므로 따로 지우지 않는다.
         */
        private final Map<String, Integer> replacedCloses = new HashMap<>();
        private final Map<String, Object> state = new LinkedHashMap<>();
        /** 이 플레이어에게 보이는 서버 표시물(엔티티 번호 → 내용). 인사 전이면 인사 뒤에 보낼 것이다. */
        private final Map<Integer, DisplayContent> displays = new LinkedHashMap<>();
        private final RateLimiter displayLimiter;
        private final Deque<BundleChunk> pending = new ArrayDeque<>();
        private long pendingBytes;
        private BundleManifest sentManifest;
        private BundleAssembler publishAssembler;
        private Set<String> allowedNeed = Set.of();
        /**
         * resync 전 목록의 경로. 그 목록으로 보낸 요청이 resync 뒤에 도착할 수 있다: 지금 목록에 없는 경로면 위반이 아니라 조용히 넘긴다
         * (지금 목록에도 있는 경로는 새 내용으로 보내고, 클라이언트가 필요 없으면 버린다, code-issues 8.10-6).
         */
        private Set<String> staleNeed = Set.of();
        /** 지금 매니페스트에서 이미 요청받은(보냈거나 대기 중인) 경로. 같은 파일을 거듭 요청해 메모리를 채우지 못하게 한다. */
        private final Set<String> requested = new HashSet<>();

        private ServerSession(String playerId, Outbox out, LongSupplier nanos) {
            this.playerId = playerId;
            this.out = out;
            this.nanos = nanos;
            this.messages = new RateLimiter(100, 200, nanos);
            this.actionLimiter = new RateLimiter(5, 10, nanos);
            this.displayLimiter = new RateLimiter(SyncLimits.DISPLAYS_PER_SECOND, SyncLimits.MAX_DISPLAYS, nanos);
        }

        public String playerId() { return playerId; }

        /** 클라이언트가 모드를 가지고 프로토콜이 맞아 서버 기능이 켜져 있는가. */
        public boolean active() { return active && !disabled; }

        public boolean disabled() { return disabled; }

        /** 아직 인사(hello)를 받지 않았다: {@link #set} 한 값은 남겨 두었다가 인사 뒤 스냅숏으로 보낸다(code-issues 8.16-2). */
        public boolean awaitingHello() { return !helloSeen && !disabled; }

        public Set<String> openUis() { return Set.copyOf(openUis); }

        /** 지금까지 센 위반 수(테스트용). */
        int violationCount() { return violations; }

        private void violation(String why) {
            long now = nanos.getAsLong();
            if (violations > 0 && now - lastViolation > VIOLATION_DECAY_NANOS) violations = 0;
            lastViolation = now;
            if (++violations > MAX_VIOLATIONS) {
                disabled = true;
                clearPending();                                                 // 꺼진 세션은 더 보내지 않으므로 쌓인 조각을 들고 있지 않는다
                publishAssembler = null;
            }
        }

        private void clearPending() {
            pending.clear();
            pendingBytes = 0;
        }

        /** 새 매니페스트를 보낸다: 그 목록의 파일만, 파일마다 한 번씩 요청할 수 있다. */
        private void sendManifest(BundleManifest m) {
            staleNeed = sentManifest == null ? Set.of() : allowedNeed;
            sentManifest = m;
            allowedNeed = new HashSet<>();
            for (var f : m.files()) allowedNeed.add(f.path());
            requested.clear();
            out.send(m);
        }

        /** 패킷 해독에 실패했을 때(잘못된 메시지) 글루가 부른다. */
        public void protocolViolation(String why) { violation(why); }

        /** 클라이언트가 보낸 메시지를 처리한다. */
        public void onMessage(SyncMessage m) {
            if (disabled) return;
            if (!messages.allow()) {
                violation("메시지가 너무 많습니다");
                return;
            }
            switch (m) {
                case ClientHello h -> hello(h);
                case BundleNeed n -> need(n);
                case Action a -> action(a);
                case SyncMessage.UiClosed c -> uiClosed(c.id());
                case SyncMessage.PublishBegin p -> publishBegin(p.manifest());
                case BundleChunk c -> publishChunk(c);
                default -> violation("클라이언트가 보낼 수 없는 메시지: " + m.getClass().getSimpleName());
            }
        }

        private void hello(ClientHello h) {
            if (helloSeen) {                                                    // 인사는 접속마다 한 번: 반복하면 매니페스트를 다시 받아 같은 파일을 또 요청할 수 있다
                violation("인사를 반복했습니다");
                return;
            }
            helloSeen = true;
            out.send(new ServerHello(SyncLimits.PROTOCOL, bundle.manifest().hash(), policy));
            if (h.protocol() != SyncLimits.PROTOCOL) return;                  // 버전이 다르면 서버 기능을 켜지 않는다
            active = true;
            ServerBundle b = bundle;
            // 빈 번들도 보낸다: 클라이언트가 지난 접속의 캐시(옛 화면)를 지우게 한다
            if (!b.manifest().hash().equals(h.bundleHash())) sendManifest(b.manifest());
            if (!state.isEmpty()) out.send(new StateSnapshot(new LinkedHashMap<>(state)));
            displays.forEach((entity, content) -> out.send(new SyncMessage.DisplaySet(entity, content)));
        }

        /** 번들이 바뀌었다: 클라이언트가 가진 것과 비교하도록 새 매니페스트를 다시 보낸다. */
        public void resync() {
            if (!active()) return;
            clearPending();
            sendManifest(bundle.manifest());
        }

        private void publishBegin(BundleManifest m) {
            if (!active()) {
                violation("활성화되지 않은 클라이언트의 발행");
                return;
            }
            Publisher p = publisher;
            publishAssembler = null;
            if (p == null || !p.mayPublish(playerId)) {
                violation("발행 권한이 없습니다");
                out.send(new SyncMessage.PublishResult(0, false, I18n.msg("better_uiux.sync.publish.no_permission")));
                return;
            }
            try {
                if (m.files().isEmpty() || m.files().size() > SyncLimits.MAX_PUBLISH_FILES) throw new SyncException(I18n.msg("better_uiux.sync.publish.bad_file_count"));
                Bundle.validate(m);
                long total = 0;
                for (var f : m.files()) total += f.size();
                if (total > SyncLimits.MAX_PUBLISH_BYTES) throw new SyncException(I18n.msg("better_uiux.sync.publish.too_large", SyncLimits.MAX_PUBLISH_BYTES / 1024));
                Msg why = p.checkPublish(playerId, m);
                if (why != null) throw new SyncException(why);
                List<String> all = new java.util.ArrayList<>();
                for (var f : m.files()) all.add(f.path());
                publishAssembler = new BundleAssembler(m, all);
                out.send(new SyncMessage.PublishResult(0, true, new Msg("", List.of())));
            } catch (SyncException e) {
                violation("발행 목록 오류: " + e.getMessage());
                out.send(new SyncMessage.PublishResult(0, false, e.msg()));
            }
        }

        private void publishChunk(BundleChunk c) {
            if (publishAssembler == null) {
                violation("요청하지 않은 발행 조각");
                return;
            }
            Publisher p = publisher;
            try {
                publishAssembler.accept(c);
                if (!publishAssembler.complete()) return;
                Map<String, byte[]> files = publishAssembler.files();
                publishAssembler = null;
                if (p == null || !p.mayPublish(playerId)) throw new SyncException(I18n.msg("better_uiux.sync.publish.no_permission"));   // 전송 중 권한이 바뀐 경우
                p.publish(playerId, files);
                out.send(new SyncMessage.PublishResult(1, true, I18n.msg("better_uiux.sync.publish.done", files.size())));
            } catch (SyncException e) {
                publishAssembler = null;
                violation("발행 실패: " + e.getMessage());
                out.send(new SyncMessage.PublishResult(1, false, e.msg()));
            }
        }

        private void need(BundleNeed n) {
            if (!active() || sentManifest == null) {
                violation("요청하지 않은 번들 요청");
                return;
            }
            Set<String> paths = new java.util.LinkedHashSet<>();
            for (String p : n.paths()) {
                if (!allowedNeed.contains(p)) {
                    if (staleNeed.contains(p)) continue;                        // 바뀌기 전 목록의 요청이 늦게 왔다
                    violation("매니페스트에 없는 파일 요청: " + p);
                    return;
                }
                if (!paths.add(p)) {                                            // 정상 클라이언트는 한 요청에 같은 경로를 두 번 넣지 않는다
                    violation("같은 파일을 두 번 요청했습니다: " + p);
                    return;
                }
            }
            // 이번 매니페스트에서 이미 보냈거나 대기 중인 파일은 다시 쌓지 않는다. 위반으로는 세지 않는다: 매니페스트를 다시 보낸 직후(resync)
            // 옛 목록의 요청이 늦게 도착해 새 목록 아래에서 먼저 처리되면, 정상 클라이언트의 새 요청에도 같은 경로가 들어 있다.
            paths.removeAll(requested);
            ServerBundle b = bundle;
            if (!b.manifest().hash().equals(sentManifest.hash())) return;       // 그 사이 번들이 바뀌었다: 클라이언트는 새 매니페스트를 받는다
            long bytes = 0;
            for (String p : paths) bytes += b.files().get(p).length;
            if (pendingBytes + bytes > MAX_PENDING_BYTES) {
                violation("보낼 조각이 너무 많이 쌓였습니다");
                return;
            }
            requested.addAll(paths);
            pendingBytes += bytes;
            for (String p : paths) pending.addAll(Bundle.chunks(p, b.files().get(p)));
        }

        /** 서버 틱마다 불러 쌓인 조각을 조금씩 보낸다(한 번에 16MB 를 쏟아내지 않도록). */
        public void tick() {
            if (disabled) return;
            for (int i = 0; i < CHUNKS_PER_TICK && !pending.isEmpty(); i++) {
                BundleChunk c = pending.poll();
                pendingBytes -= c.data().length;
                out.send(c);
            }
        }

        /** 보낼 조각이 남았는가(테스트/진행 표시용). */
        public int pendingChunks() { return pending.size(); }

        private void action(Action a) {
            if (!active()) {
                violation("활성화되지 않은 클라이언트의 동작");
                return;
            }
            if (!actionLimiter.allow()) return;                                 // 연타: 넘치는 것은 조용히 버린다(위반으로 세지 않는다)
            if (!openUis.contains(a.uiId())) {                                  // 그 플레이어에게 그 UI 가 열려 있어야 한다
                violation("열려 있지 않은 UI 의 동작: " + a.uiId());
                return;
            }
            ActionEntry e = actions.get(a.actionId());
            if (e == null) {
                violation("등록되지 않은 동작: " + a.actionId());
                return;
            }
            if (!e.uiIds().isEmpty() && !e.uiIds().contains(a.uiId())) {         // 그 동작을 등록한 모드가 허락한 화면에서만
                violation("이 화면에서 부를 수 없는 동작: " + a.actionId() + " (" + a.uiId() + ")");
                return;
            }
            Map<String, Object> args = e.schema().coerce(a.args());
            String why = e.schema().validate(args);
            if (why != null) {
                violation("동작 인자 오류(" + a.actionId() + "): " + why);
                return;
            }
            try {
                e.handler().handle(playerId, a.uiId(), args);
            } catch (RuntimeException ex) {
                violation("동작 처리 중 오류: " + ex);
            }
        }

        // ---- 서버 → 클라이언트 ----

        /** 화면을 연다(클라이언트가 서버 기능을 켠 경우에만). */
        public boolean open(String id, Map<String, Object> params) throws SyncException {
            if (!UiIds.valid(id)) throw new SyncException(I18n.msg("better_uiux.sync.ui_id_invalid", id));
            if (!active()) return false;
            if (!openUis.add(id)) replacedCloses.merge(id, 1, Integer::sum);   // 옛 화면의 닫힘이 한 번 온다
            out.send(new OpenUi(id, params));
            return true;
        }

        public boolean close(String id) {
            if (!active()) return false;
            openUis.remove(id);
            replacedCloses.remove(id);
            out.send(new CloseUi(id));
            return true;
        }

        /** 클라이언트가 화면을 닫았음을 서버가 알게 되었을 때(예: 접속 종료) 열림 표시를 지운다. */
        public void forgetUi(String id) {
            openUis.remove(id);
            replacedCloses.remove(id);
        }

        /** 클라이언트가 화면을 닫았다. 같은 id 로 다시 열어 옛 화면이 닫힌 것이면 새 화면은 열린 채로 둔다. */
        private void uiClosed(String id) {
            Integer n = replacedCloses.get(id);
            if (n != null) {
                if (n <= 1) replacedCloses.remove(id);
                else replacedCloses.put(id, n - 1);
                return;
            }
            openUis.remove(id);
        }

        /**
         * 값을 설정한다. 키 수/값 크기 상한은 인코딩에서 강제된다. 인사 전이면 값만 남겨 두고 인사가 끝날 때 한꺼번에 보낸다.
         * @return 지금 클라이언트에 보냈으면 true(서버 기능이 켜지지 않았거나 꺼졌으면 false)
         */
        public boolean set(String key, Object value) throws SyncException {
            if (!state.containsKey(key) && state.size() >= SyncLimits.MAX_STATE_KEYS) throw new SyncException(I18n.msg("better_uiux.sync.too_many_state_keys"));
            StateSet msg = new StateSet(key, value);
            SyncCodec.encode(msg);                                              // 형식/길이 검증(예외면 상태를 바꾸지 않는다)
            state.put(key, value);
            if (!active()) return false;
            out.send(msg);
            return true;
        }

        public void clear(String key) {
            if (state.remove(key) != null && active()) out.send(new StateClear(key));
        }

        public Map<String, Object> state() { return Map.copyOf(state); }

        /**
         * 이 플레이어가 보고 있는 Display 엔티티에 UI 를 보인다(F13d). 같은 내용이면 다시 보내지 않는다. 인사 전이면 남겨 두었다가 인사가 끝날 때 보낸다.
         *
         * @return 이 내용이 전해졌거나 전해질 것이면 true. 한도(표시물 수, 초당 메시지)에 걸렸거나 서버 기능이 꺼져 있으면 false 이고, 나중에 다시 부르면 된다
         */
        public boolean showDisplay(int entity, DisplayContent content) {
            if (disabled || helloSeen && !active) return false;
            DisplayContent old = displays.get(entity);
            if (content.equals(old)) return true;
            if (old == null && displays.size() >= SyncLimits.MAX_DISPLAYS) return false;
            if (active) {
                if (!displayLimiter.allow()) return false;
                out.send(new SyncMessage.DisplaySet(entity, content));
            }
            displays.put(entity, content);
            return true;
        }

        /** 엔티티에서 UI 를 뗐다: 보이던 것이면 알린다. */
        public void clearDisplay(int entity) {
            if (displays.remove(entity) != null && active()) out.send(new SyncMessage.DisplayClear(entity));
        }

        /** 플레이어가 그 엔티티를 더 보지 않는다. 클라이언트는 엔티티가 없어진 것으로 알므로 알리지 않는다. */
        public void forgetDisplay(int entity) { displays.remove(entity); }

        /** 지금 보이는(인사 전이면 보일) 표시물의 엔티티 번호. */
        public Set<Integer> displays() { return Set.copyOf(displays.keySet()); }
    }
}
