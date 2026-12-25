package dev.magyul.betteruiux.mc26.sync;

import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.sync.Bundle;
import dev.magyul.betteruiux.core.sync.ServerSyncCore;
import dev.magyul.betteruiux.core.sync.SyncCodec;
import dev.magyul.betteruiux.core.sync.SyncException;
import dev.magyul.betteruiux.core.sync.SyncMessage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 서버 쪽 글루(전용 서버/통합 서버 공통). 클라이언트 클래스를 참조하지 않는다. 로더 모듈이 패킷 송수신과 접속/종료/틱 이벤트를 이어 준다.
 * 실제 규칙(검증, 제한)은 {@link ServerSyncCore} 에 있다.
 */
public final class ServerSync {
    private static final Logger LOG = LoggerFactory.getLogger("better_uiux");
    private static final ServerSyncCore CORE = new ServerSyncCore(0);
    private static final Map<UUID, ServerSyncCore.ServerSession> SESSIONS = new ConcurrentHashMap<>();
    private static volatile BiConsumer<ServerPlayer, SyncPayload> sender = (p, m) -> {};
    /** 세션을 가진 플레이어가 있는 서버(접속할 때 정한다). 플레이어 객체는 담아 두지 않는다: 리스폰·엔드 탈출 때 새 {@link ServerPlayer} 로 바뀐다. */
    private static volatile MinecraftServer server;
    private static volatile Path baseDir;

    static { CORE.setPublisher(new Publisher()); }

    private ServerSync() {}

    public static ServerSyncCore core() { return CORE; }

    /**
     * 서버 동작 처리기(서버 스레드). {@code player} 는 동작을 보낸 플레이어, {@code uiId} 는 그 동작을 보낸 화면(그 플레이어에게 열려 있음을
     * 확인한 것), {@code args} 는 스키마를 통과한 값이다.
     */
    @FunctionalInterface
    public interface ActionHandler {
        void handle(ServerPlayer player, String uiId, Map<String, Object> args);
    }

    /**
     * 서버 동작을 등록한다. XML 의 {@code onClick="server:<id>"} 가 이 id 를 부른다. 이 서버가 연 화면이면 어느 화면에서든 받는다.
     * 같은 id 를 다시 등록하면 처리기가 바뀐다.
     *
     * @throws IllegalArgumentException id 가 올바르지 않을 때
     */
    public static void registerAction(String id, dev.magyul.betteruiux.core.sync.ActionSchema schema, ActionHandler handler) {
        registerAction(id, schema, java.util.Set.of(), handler);
    }

    /**
     * 서버 동작을 등록한다. {@code uiIds} 가 비어 있지 않으면 그 화면에서 보낸 동작만 받고, 다른 화면에서 온 것은 거절한다(위반으로 센다).
     *
     * @param uiIds 이 동작을 보낼 수 있는 화면 id(비면 제한 없음)
     * @throws IllegalArgumentException 동작 id 나 화면 id 가 올바르지 않을 때
     */
    public static void registerAction(String id, dev.magyul.betteruiux.core.sync.ActionSchema schema, java.util.Collection<String> uiIds,
                                      ActionHandler handler) {
        java.util.Objects.requireNonNull(handler, "handler");
        CORE.registerAction(id, schema, uiIds, (playerId, uiId, args) -> {
            ServerPlayer p = player(playerId);
            if (p != null) handler.handle(p, uiId, args);                       // 세션은 접속 중에만 있으므로 보통 늘 찾는다
        });
    }

    /**
     * 접속 중인(서버 동기화 세션이 있는) 플레이어를 UUID 로 찾는다. 없으면 null. 늘 서버 플레이어 목록의 지금 객체를 돌려준다
     * (리스폰하면 {@link ServerPlayer} 가 새로 만들어지므로 접속 때 받은 객체를 오래 들고 있지 않는다).
     */
    public static ServerPlayer player(UUID id) {
        MinecraftServer srv = server;
        if (id == null || srv == null || !SESSIONS.containsKey(id)) return null;
        return srv.getPlayerList().getPlayer(id);
    }

    /** {@link #player(UUID)} 의 글자판({@link ServerSyncCore.ServerSession#playerId()} 등). 형식이 틀리거나 없으면 null. */
    public static ServerPlayer player(String playerId) {
        if (playerId == null) return null;
        UUID id;
        try { id = UUID.fromString(playerId); } catch (IllegalArgumentException e) { return null; }
        return player(id);
    }

    /** 로더가 패킷 전송 방법을 알려 준다. */
    public static void setSender(BiConsumer<ServerPlayer, SyncPayload> s) { sender = s; }

    private static volatile Path packsDir;
    private static volatile java.util.List<dev.magyul.betteruiux.core.doc.source.UiPacks.ModRoot> modRoots = java.util.List.of();

    /**
     * 서버의 UI 팩이 있는 곳을 알려 준다(로더 진입점). 이 팩들은 원래 id 로 배포되고, 클라이언트는 자기에게 없는 팩만 받는다.
     *
     * @param dir   서버 게임 폴더의 {@code uiuxpacks}
     * @param roots 서버 모드들의 {@code uiux} 리소스 폴더
     */
    public static void setPackSources(Path dir, java.util.List<dev.magyul.betteruiux.core.doc.source.UiPacks.ModRoot> roots) {
        packsDir = dir;
        modRoots = java.util.List.copyOf(roots);
    }

    /** 설정 {@code [server] policy} 가 {@code local-first} 인지(공백·대소문자 무시, 모르는 값은 경고와 기본 {@code server-first}). */
    public static boolean localFirst(dev.magyul.betteruiux.core.doc.UiConfig cfg) {
        return "local-first".equals(cfg.choice("server.policy", "server-first", java.util.List.of("server-first", "local-first")));
    }

    /**
     * 서버가 배포할 번들을 읽는다: {@code <baseDir>/server-ui/}(평면 화면과 UI 팩)과, 설정 {@code [server] sharePacks}(기본 true)가 켜져 있으면
     * 서버의 {@code uiuxpacks/} · 모드 팩. 스크립트 동의 설정도 여기서 읽는다.
     */
    public static void loadBundle(Path base) {
        baseDir = base;
        dev.magyul.betteruiux.core.doc.UiConfig.setWarningSink(w -> LOG.warn("[better-uiux] {}", w));   // 전용 서버는 UiApi.init 을 거치지 않는다
        dev.magyul.betteruiux.core.doc.UiConfig cfg = dev.magyul.betteruiux.core.doc.UiConfig.load(base.resolve("config.toml"));
        CORE.setPolicy(localFirst(cfg) ? 1 : 0);                         // 서버가 클라이언트에 요청하는 정책(기본 server-first)
        ServerConsent.load(base);
        var built = dev.magyul.betteruiux.core.sync.ServerBundleBuilder.build(base.resolve("server-ui"), cfg.bool("server.sharePacks", true), packsDir,
                // 이 모드 자신의 팩(동의 창 등)은 배포하지 않는다: 서버 UI 를 쓰는 클라이언트는 이 모드가 있으니 이미 가지고 있다
                modRoots.stream().filter(r -> !r.modId().equals("better_uiux")).toList());
        // 팩 GLSL 셰이더(F10f S4·S5): 애드온이 없으면 셰이더 팩을 빼고, 오류·확실한 무한 반복이 있는 팩도 뺀다. 증명 못 한 반복은 기억한다(클라이언트 확인 창)
        java.util.Map<String, byte[]> files = new java.util.LinkedHashMap<>(built.files());
        java.util.List<String> shaderWarnings = new java.util.ArrayList<>();
        unprovenShaders = java.util.Set.copyOf(dev.magyul.betteruiux.core.shader.ShaderBundleFilter.filter(files,
                dev.magyul.betteruiux.core.shader.ShaderChecker.find(), shaderWarnings));
        for (String w : built.warnings()) LOG.warn("[better-uiux] server UI bundle: {}", w);
        for (String w : shaderWarnings) LOG.warn("[better-uiux] server UI bundle: {}", w);
        try {
            CORE.setBundle(files);
            long shared = built.files().keySet().stream().filter(p -> p.startsWith(Bundle.SHARED_PACKS + "/")).count();
            LOG.info("[better-uiux] server UI bundle: {} files ({} from uiuxpacks/mod packs), hash {}", built.files().size(), shared,
                    CORE.bundle().manifest().hash().substring(0, 8));
        } catch (SyncException e) {
            LOG.warn("[better-uiux] the server UI bundle is invalid and is not served: {}", e.getMessage());
            try { CORE.setBundle(Map.of()); } catch (SyncException ignored) { }
        }
    }

    /**
     * {@code /serverui reload}: {@code server-ui/}·{@code uiuxpacks/}·모드 팩과 {@code [server]} 설정(정책, 스크립트 동의, sharePacks)을 다시 읽고,
     * 접속 중인 모든 클라이언트에 새 목록을 알린다(바뀐 파일만 받는다). 서버 스레드에서 부른다.
     */
    public static dev.magyul.betteruiux.core.i18n.Msg reload() {
        Path base = baseDir;
        if (base == null) return I18n.msg("better_uiux.sync.publish.no_folder");
        loadBundle(base);
        for (var s : SESSIONS.values()) s.resync();
        var b = CORE.bundle();
        return I18n.msg("better_uiux.server.cmd.reloaded", b.files().size(), b.manifest().hash().substring(0, 8));
    }

    private static volatile java.util.Set<String> unprovenShaders = java.util.Set.of();

    /** 보내는 셰이더 중 끝남을 증명하지 못한 반복이 있는 것의 번들 경로(F10f S4). */
    public static java.util.Set<String> unprovenShaders() { return unprovenShaders; }

    /** 배포할 번들을 읽었는가(비어 있어도 읽었으면 true). */
    public static boolean bundleLoaded() { return baseDir != null; }

    public static void onJoin(ServerPlayer p) {
        server = p.level().getServer();
        UUID id = p.getUUID();
        SESSIONS.put(id, CORE.connect(id.toString(), m -> {
            ServerPlayer live = player(id);                                     // 리스폰 뒤에는 새 객체로 보낸다
            send(live != null ? live : p, m);
        }, System::nanoTime));
    }

    /**
     * 서버가 멈췄다(싱글플레이 월드를 나갈 때도): 멈춘 서버와 남은 세션을 놓는다. 전에는 정적 필드가 멈춘 내장 서버를
     * 다음 월드까지 잡고 있었다(code-issues 8.10-4).
     */
    public static void onServerStopped() {
        server = null;
        DisplayCarriers.clear();
        SESSIONS.clear();
    }

    public static void onDisconnect(ServerPlayer p) {
        ServerConsent.forget(p.getGameProfile());
        SESSIONS.remove(p.getUUID());
    }

    public static ServerSyncCore.ServerSession session(ServerPlayer p) { return SESSIONS.get(p.getUUID()); }

    static ServerSyncCore.ServerSession session(UUID player) { return SESSIONS.get(player); }

    public static ServerSyncCore.ServerSession sessionById(String playerId) {
        try { return SESSIONS.get(UUID.fromString(playerId)); } catch (IllegalArgumentException e) { return null; }
    }

    /** 플레이어에게 화면을 연다(그 플레이어 클라이언트에 이 모드와 서버 기능이 켜져 있을 때만). @return 열었으면 true */
    public static boolean open(ServerPlayer p, String id, Map<String, Object> params) throws SyncException {
        var s = session(p);
        return s != null && s.open(id, params);
    }

    public static boolean close(ServerPlayer p, String id) {
        var s = session(p);
        return s != null && s.close(id);
    }

    /**
     * 플레이어별 값을 설정한다(문서에서 {@code {server.키}} 로 읽는다).
     *
     * @return 그 플레이어 클라이언트에 지금 보냈으면 true. 모드가 없거나 서버 기능이 꺼졌으면 false. 세션이 인사 전이어도 false 지만 값은 남겨 두었다가
     *         인사 뒤에 보낸다({@code session(p).awaitingHello()} 로 구분한다)
     * @throws SyncException 키가 너무 많거나, 값의 형식이 맞지 않거나 너무 길 때
     */
    public static boolean set(ServerPlayer p, String key, Object value) throws SyncException {
        var s = session(p);
        return s != null && s.set(key, value);
    }

    /** 서버 스레드에서 매 틱: 번들 조각을 조금씩 보낸다. 1초에 한 번은 표시물의 태그가 바뀌었는지 본다. */
    public static void tick() {
        for (var s : SESSIONS.values()) s.tick();
        if (++ticks % 20 == 0) DisplayCarriers.check();
    }

    private static int ticks;

    // ---- 월드에 놓인 UI(F13d) ----

    /**
     * Display 엔티티({@code item_display}·{@code block_display}·{@code text_display})에 UI 를 붙인다(이미 있으면 바꾼다). 엔티티의 {@code data} 태그에
     * 쓰므로 월드와 함께 저장된다. 서버 스레드에서 부른다. 이 모드가 있는 클라이언트에만 보인다. 자리·방향·크기 변환·밝기·보이는 거리는 엔티티의 것을 따른다.
     * 자주 바뀌는 값은 {@code params} 대신 {@link #set} 과 {@code {server.키}} 로 준다: {@code params} 를 바꾸면 문서를 새로 읽는다.
     *
     * <pre>{@code ServerSync.setDisplay(display, DisplayContent.of("server:shop").size(160, 90).params(Map.of("shop", 3)));}</pre>
     */
    public static void setDisplay(net.minecraft.world.entity.Display entity, dev.magyul.betteruiux.core.sync.DisplayContent content) {
        DisplayCarriers.write(entity, java.util.Objects.requireNonNull(content, "content"));
    }

    /** 엔티티는 두고 UI 만 뗀다. */
    public static void clearDisplay(net.minecraft.world.entity.Display entity) { DisplayCarriers.write(entity, null); }

    /** 엔티티에 붙은 UI. 없거나 태그가 잘못됐으면 null. */
    public static dev.magyul.betteruiux.core.sync.DisplayContent display(net.minecraft.world.entity.Display entity) {
        try {
            return DisplayCarriers.read(entity);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** 플레이어의 클라이언트에 엔티티를 보낸 뒤(로더의 추적 이벤트). */
    public static void onStartTracking(ServerPlayer p, net.minecraft.world.entity.Entity e) { DisplayCarriers.startTracking(p, e); }

    /** 플레이어의 클라이언트에서 엔티티를 치울 때(로더의 추적 이벤트). */
    public static void onStopTracking(ServerPlayer p, net.minecraft.world.entity.Entity e) { DisplayCarriers.stopTracking(p, e); }

    public static void onPayload(ServerPlayer p, SyncPayload payload) {
        var s = SESSIONS.get(p.getUUID());
        if (s == null) return;
        try {
            s.onMessage(SyncCodec.decode(payload.data()));
        } catch (SyncException e) {
            s.protocolViolation(e.getMessage());
            LOG.debug("[better-uiux] bad sync packet from {}: {}", p.getName().getString(), e.getMessage());
        }
    }

    /**
     * 에디터 발행을 받는 쪽. 권한: 노드 {@code better_uiux:publish}(권한 플러그인이 값을 주지 않으면 기본 권한 레벨 4).
     * 파일은 {@code server-ui/} 에 임시 파일을 거쳐 저장하고(경로는 번들 검사를 이미 통과한 것), 접속 중인 모든 클라이언트에 새 목록을 알린다.
     */
    private static final class Publisher implements ServerSyncCore.Publisher {
        @Override
        public boolean mayPublish(String playerId) {
            ServerPlayer p = player(playerId);
            return p != null && Perms.has(p, Perms.Node.PUBLISH);                  // 시작할 때와 저장할 때 둘 다 확인된다
        }

        /** 올리기 전에 목록만 보고 거절한다: 예약 폴더, 받은 뒤 번들 상한을 넘는 경우, 대소문자만 다른 경로, 그 이름을 차지한 server-ui/<이름>.zip. */
        @Override
        public dev.magyul.betteruiux.core.i18n.Msg checkPublish(String playerId, dev.magyul.betteruiux.core.sync.SyncMessage.BundleManifest manifest) {
            var why = dev.magyul.betteruiux.core.sync.ServerBundleBuilder.checkPublish(CORE.bundle().files(), manifest);
            Path base = baseDir;
            if (why != null || base == null) return why;
            return dev.magyul.betteruiux.core.sync.ServerBundleBuilder.checkPublishZips(base.toAbsolutePath().normalize().resolve("server-ui"),
                    CORE.bundle().files(), manifest.files().stream().map(dev.magyul.betteruiux.core.sync.SyncMessage.FileEntry::path).toList());
        }

        @Override
        public void publish(String playerId, Map<String, byte[]> files) throws SyncException {
            Path base = baseDir;
            if (base == null) throw new SyncException(I18n.msg("better_uiux.sync.publish.no_folder"));
            Path dir = base.toAbsolutePath().normalize().resolve("server-ui");   // 상대 경로면 startsWith 비교가 어긋나므로 절대 경로로
            Map<String, byte[]> all = new LinkedHashMap<>(CORE.bundle().files());
            // 깨진 manifest.json 의 팩은 시작할 때처럼 빼야 한다: 저장하지 않고 거절한다(저장하면 다음 재시작까지 배포된다)
            var broken = dev.magyul.betteruiux.core.sync.ServerBundleBuilder.checkPublishedPacks(all, files);
            if (broken != null) throw new SyncException(broken);
            // server-ui/<이름>.zip 이 차지한 이름의 폴더에 쓰면 지금 번들(zip 의 파일과 섞임)과 재시작한 뒤의 번들이 달라진다
            var zip = dev.magyul.betteruiux.core.sync.ServerBundleBuilder.checkPublishZips(dir, all, files.keySet());
            if (zip != null) throw new SyncException(zip);
            try {
                Files.createDirectories(dir);
                for (var e : files.entrySet()) {
                    Path target = dir.resolve(e.getKey()).normalize();
                    if (!target.startsWith(dir)) throw new SyncException(I18n.msg("better_uiux.sync.publish.bad_path", e.getKey()));
                    Files.createDirectories(target.getParent());
                    Path tmp = Files.createTempFile(target.getParent(), ".pub", ".tmp");
                    Files.write(tmp, e.getValue());
                    Files.move(tmp, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    all.put(e.getKey(), e.getValue());
                }
            } catch (IOException e) {
                throw new SyncException(I18n.msg("better_uiux.sync.publish.save_failed", e.getMessage()));
            }
            CORE.setBundle(all);
            ServerPlayer p = player(playerId);
            LOG.info("[better-uiux] {} published server UI: {}", p == null ? playerId : p.getName().getString(), files.keySet());
            for (var s : SESSIONS.values()) s.resync();
        }
    }

    private static void send(ServerPlayer p, SyncMessage m) {
        try {
            sender.accept(p, new SyncPayload(SyncCodec.encode(m)));
        } catch (SyncException e) {
            LOG.warn("[better-uiux] could not build a sync message: {}", e.getMessage());
        }
    }
}
