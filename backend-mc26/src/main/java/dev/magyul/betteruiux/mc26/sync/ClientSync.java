package dev.magyul.betteruiux.mc26.sync;


import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.UiOpener;
import dev.magyul.betteruiux.mc26.display.CarriedDisplays;
import dev.magyul.betteruiux.mc26.display.DisplayManager;
import dev.magyul.betteruiux.mc26.devtest.PackSelfTest;
import dev.magyul.betteruiux.mc26.devtest.ServerSelfTest;
import dev.magyul.betteruiux.mc26.i18n.McI18nClient;
import dev.magyul.betteruiux.mc26.render.McTextMetrics;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import dev.magyul.betteruiux.mc26.script.ScriptBridge;
import dev.magyul.betteruiux.mc26.script.ScriptConsentClient;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.sync.Bundle;
import dev.magyul.betteruiux.core.sync.ClientSyncCore;
import dev.magyul.betteruiux.core.sync.DisplayContent;
import dev.magyul.betteruiux.core.sync.SyncCodec;
import dev.magyul.betteruiux.core.sync.SyncException;
import dev.magyul.betteruiux.core.sync.SyncMessage;
import dev.magyul.betteruiux.core.sync.SyncMessage.BundleManifest;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiDocumentLoader;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.core.doc.UiSources;
import dev.magyul.betteruiux.core.xml.UiParseException;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 클라이언트 쪽 글루. 서버별 번들 캐시를 디스크에 두고, 코어({@link ClientSyncCore})가 하는 일을 마인크래프트에 연결한다. */
public final class ClientSync {
    private static final Logger LOG = LoggerFactory.getLogger("better_uiux");
    private static Path baseDir;
    private static volatile ClientSyncCore core;
    private static volatile Consumer<SyncPayload> sender = p -> {};
    private static final int MAX_C2S = 32_000;
    private static volatile boolean serverFeaturesDisabled;
    private static volatile Path cacheFiles;
    private static volatile Map<String, Object> latestState = Map.of();
    /** 번들을 받는 중이라 미뤄 둔 열기: id → 서버가 넘긴 params(D26). */
    private static final java.util.Map<String, Map<String, Object>> PENDING_OPENS = new java.util.LinkedHashMap<>();
    private static volatile DiskCache diskCache;
    private static int publishStep;

    /** 서버가 배포한 팩(캐시에 받은 것)을 레지스트리에 등록한다: {@code server:<팩>} 과, 내게 없는 uiuxpacks/모드 팩(원래 id). */
    private static void registerServerPacks() {
        DiskCache cache = diskCache;
        if (cache == null) return;
        for (String p : dev.magyul.betteruiux.core.doc.source.UiPacks.setServerRoot(cache.files(), cache.offered())) {
            LOG.warn("[better-uiux] ui pack: {}", p);
        }
    }

    private ClientSync() {}

    public static void init(Path base) {
        baseDir = base;
        if (PackSelfTest.enabled()) PackSelfTest.watch();
    }

    public static void setSender(Consumer<SyncPayload> s) { sender = s; }

    public static ClientSyncCore core() { return core; }

    /** 서버 기능이 켜져 있는가(서버에 모드가 있고 인사가 끝남). */
    public static boolean active() { ClientSyncCore c = core; return c != null && c.active(); }

    /** 서버에 접속했을 때(렌더 스레드). 서버에 채널이 없으면 아무것도 하지 않는다 — 로더가 확인해서 부른다. */
    public static void onJoin() {
        serverFeaturesDisabled = false;
        var server = Minecraft.getInstance().getCurrentServer();
        String key = server != null ? server.ip : "singleplayer";
        DiskCache cache = new DiskCache(baseDir.resolve("server-cache").resolve(sanitize(key)));
        cacheFiles = cache.files();
        diskCache = cache;
        publishStep = 0;
        latestState = Map.of();
        PENDING_OPENS.clear();
        CarriedDisplays.clear();
        core = new ClientSyncCore(ClientSync::send, cache, new ClientSyncCore.Listener() {
            public void onBundleReady(BundleManifest m, int policy) {
                LOG.info("[better-uiux] server UI bundle ready: {} files, hash {}", m.files().size(), m.hash().substring(0, 8));
                registerServerPacks();
                DisplayManager.serverBundleChanged();
                for (var e : java.util.List.copyOf(PENDING_OPENS.entrySet())) openServerUi(e.getKey(), e.getValue());   // 받는 중이라 미뤄 둔 화면
                PENDING_OPENS.clear();
            }
            public void onBundleCurrent() { registerServerPacks(); }               // 캐시가 최신이라 받을 것이 없다: 캐시의 팩을 바로 등록한다
            public void onPublishProgress(int sent, int total) {
                if (total < 64) return;                                              // 1MB 가 안 되는 발행은 금방 끝난다
                int step = sent * 4 / total;
                if (step == publishStep) return;
                publishStep = step;
                if (step < 4) UiOpener.say(Minecraft.getInstance(), I18n.tr("better_uiux.client.publish.progress", step * 25, sent * 16 / 1024, total * 16 / 1024));
            }
            public void onOpenUi(String id, Map<String, Object> params) { openServerUi(id, params); }
            public void onCloseUi(String id) {
                PENDING_OPENS.remove(id);                                            // 받는 중이라 미뤄 둔 열기도 닫는다
                if (Minecraft.getInstance().gui.screen() instanceof UiScreen s && s.isServerUi() && s.uiId().equals(id)) Minecraft.getInstance().gui.setScreen(null);
            }
            public void onPublishResult(int stage, boolean ok, dev.magyul.betteruiux.core.i18n.Msg message) {
                if (stage == 0 && ok) return;                                                  // 승인: 조치 없음(조각을 보내는 중)
                Minecraft mc = Minecraft.getInstance();
                UiOpener.say(mc, I18n.tr(ok ? "better_uiux.client.publish.done" : "better_uiux.client.publish.failed", message.text()));
                LOG.info("[better-uiux] publish stage={} ok={} {}", stage, ok, message);
            }
            public void onState(Map<String, Object> values) {
                latestState = values;
                UiDocument cur = UiApi.current();
                if (cur != null) bindState(cur);                                             // 새로 생긴 키도 바로 쓸 수 있게
                DisplayManager.serverStateChanged();
            }
            public void onDisplay(int entity, DisplayContent content) { CarriedDisplays.set(entity, content); }
            public void onDisplayClear(int entity) { CarriedDisplays.remove(entity); }
            public void onDisplaysFull() { CarriedDisplays.dropGone(); }
            public void onDisabled(String reason) {
                serverFeaturesDisabled = true;
                CarriedDisplays.clear();
                LOG.warn("[better-uiux] turning server features off: {}", reason);
            }
        });
        core.connected();
        if (ServerSelfTest.enabled()) ServerSelfTest.start();
        if (PackSelfTest.enabled()) PackSelfTest.start();
        LOG.info("[better-uiux] sent the server sync hello");
    }

    public static Object stateValue(String key) { return latestState.get(key); }

    public static Path baseDir() { return baseDir; }

    public static Path cacheFiles() { return cacheFiles; }

    /** 클라이언트 틱마다(렌더 스레드): 발행 중인 조각을 조금씩 보낸다. */
    public static void tick() {
        McI18nClient.poll();
        ClientSyncCore c = core;
        if (c != null) c.tick();
    }

    /** 서버가 연 화면이 닫혔다(어떤 이유로든): 서버에 알려 그 화면의 동작을 더 받지 않게 한다. */
    public static void screenClosed(String id) {
        ClientSyncCore c = core;
        if (c != null) c.closedUi(id);
    }

    private static final java.util.regex.Pattern REF = java.util.regex.Pattern.compile(
            "<(?:include)\\b[^>]*?\\bsrc\\s*=\\s*\"([^\"]+)\"|<link\\b[^>]*?\\bhref\\s*=\\s*\"([^\"]+)\"");

    /**
     * 서버로 발행한다(권한은 서버가 확인한다). 평면 화면이면 {@code ui/<id>.uiml} 과 그 문서가 쓰는 스타일시트/include 파일,
     * UI 팩 화면({@code packs:<팩>[/…]})이면 그 폴더 팩 전체(이미지 포함)가 서버의 {@code server-ui/<팩>/} 으로 올라간다.
     * @return 시작했으면 true
     */
    public static boolean publishUi(String id) {
        Minecraft mc = Minecraft.getInstance();
        ClientSyncCore c = core;
        if (c == null || !c.active()) {
            UiOpener.say(mc, I18n.tr("better_uiux.client.publish.no_server"));
            return false;
        }
        Map<String, byte[]> files = new java.util.LinkedHashMap<>();
        try {
            var ref = dev.magyul.betteruiux.core.doc.source.UiRef.parse(id);
            String what;
            if (ref != null) {
                what = collectPack(ref, files);
            } else if (UiSources.validId(id)) {
                collect(baseDir.resolve("ui"), id + ".uiml", files, 0);
                what = String.join(", ", files.keySet());
            } else {
                UiOpener.say(mc, I18n.tr("better_uiux.ui.bad_id", id));
                return false;
            }
            publishStep = 0;
            if (c.publish(files)) UiOpener.say(mc, I18n.tr("better_uiux.client.publish.started", what));
            return true;
        } catch (dev.magyul.betteruiux.core.sync.SyncException | java.io.IOException e) {
            UiOpener.say(mc, I18n.tr("better_uiux.client.publish.cannot", e.getMessage()));
            return false;
        }
    }

    /** 폴더 팩의 모든 파일을 {@code <팩>/…} 경로로 모은다(번들에 넣을 수 없는 형식은 건너뛴다). @return 채팅에 보여 줄 요약 */
    private static String collectPack(dev.magyul.betteruiux.core.doc.source.UiRef ref, Map<String, byte[]> out)
            throws java.io.IOException, dev.magyul.betteruiux.core.sync.SyncException {
        var pack = dev.magyul.betteruiux.core.doc.source.UiPacks.get(ref.packId());
        if (pack == null) throw new dev.magyul.betteruiux.core.sync.SyncException(I18n.msg("better_uiux.client.publish.no_pack", ref.packId()));
        if (pack.kind() != dev.magyul.betteruiux.core.doc.source.UiPack.Kind.FOLDER) {
            throw new dev.magyul.betteruiux.core.sync.SyncException(I18n.msg("better_uiux.client.publish.folder_only", ref.packId()));
        }
        java.util.List<String> skipped = new java.util.ArrayList<>();
        long bytes = 0;
        for (String rel : pack.source().files(n -> true)) {
            String path = pack.name() + "/" + rel;
            if (Bundle.checkPath(path) != null) {
                skipped.add(rel);
                continue;
            }
            byte[] data = pack.source().read(rel, dev.magyul.betteruiux.core.sync.SyncLimits.MAX_FILE_BYTES);
            if (data == null) continue;
            out.put(path, data);
            bytes += data.length;
        }
        if (!out.containsKey(pack.name() + "/" + Bundle.PACK_MANIFEST)) throw new dev.magyul.betteruiux.core.sync.SyncException(I18n.msg("better_uiux.client.publish.no_manifest"));
        return skipped.isEmpty()
                ? I18n.tr("better_uiux.client.publish.pack_summary", pack.id(), out.size(), (bytes + 1023) / 1024)
                : I18n.tr("better_uiux.client.publish.pack_summary_skipped", pack.id(), out.size(), (bytes + 1023) / 1024, String.join(", ", skipped));
    }

    private static void collect(Path ui, String file, Map<String, byte[]> out, int depth)
            throws java.io.IOException, dev.magyul.betteruiux.core.sync.SyncException {
        if (out.containsKey(file) || depth > 5) return;
        if (!UiSources.validName(file)) throw new dev.magyul.betteruiux.core.sync.SyncException(I18n.msg("better_uiux.client.publish.bad_file_name", file));
        Path p = ui.resolve(file);
        if (!Files.isRegularFile(p)) {
            if (depth == 0) throw new java.io.FileNotFoundException(file + " (config/better-uiux/ui/)");
            return;                                                                    // 기본 제공 파일(include/스타일)은 서버에도 있다고 보고 건너뛴다
        }
        byte[] data = Files.readAllBytes(p);
        out.put(file, data);
        if (!file.endsWith(".uiml")) return;
        var m = REF.matcher(new String(data, StandardCharsets.UTF_8));
        while (m.find()) {
            String ref = m.group(1) != null ? m.group(1) + (m.group(1).endsWith(".uiml") ? "" : ".uiml") : m.group(2);
            // 평범한 로컬 이름이 아닌 참조(packs:…, 게임 리소스, ${매개변수}·{바인딩})는 이 폴더의 파일이 아니다: 거절하지 않고 건너뛴다(2.6-collect-refs)
            if (!UiSources.validName(ref)) {
                LOG.info("[better-uiux] publish '{}': '{}' is not a file in ui/, not sent", file, ref);
                continue;
            }
            collect(ui, ref, out, depth + 1);
        }
    }

    public static void onDisconnect() {
        // 서버 팩을 놓기 전에 그 문서부터 닫는다. 연결이 갑자기 끊기면 네트워크 스레드에서 오기도 한다: 그때는 다음 틱에 엔티티가 없어진 것을 보고 닫는다
        if (Minecraft.getInstance().isSameThread()) CarriedDisplays.clear();
        core = null;
        latestState = Map.of();
        PENDING_OPENS.clear();
        diskCache = null;
        dev.magyul.betteruiux.core.doc.source.UiPacks.setServerRoot(null, java.util.Set.of());   // 서버가 보낸 팩은 접속 중에만 쓴다
        ScriptConsentClient.onDisconnect();
        ScriptBridge.flushServerStorage();                                                  // 서버 팩의 저장소는 접속을 끝낼 때 바로 저장한다
        if (Minecraft.getInstance().gui.screen() instanceof UiScreen s && s.isServerUi()) Minecraft.getInstance().gui.setScreen(null);
    }

    /** 서버 값({@code {server.키}})을 문서에 연결한다. 키가 새로 생길 때마다 다시 부른다. */
    public static void bindState(UiDocument doc) {
        for (String key : latestState.keySet()) {
            if (!key.matches("[A-Za-z0-9_.\\-]+")) continue;
            doc.bindJson("server." + key, () -> latestState.getOrDefault(key, ""));   // JSON 배열·객체 글자면 <for each="server.키"> 로 쓸 수 있다
        }
        // 문서가 쓰는데 서버가 아직 보내지 않은 {server.키} 는 {server.키} 글자 그대로 보이지 않게 빈 값으로 둔다.
        java.util.Set<String> used = new java.util.HashSet<>();
        collectServerKeys(doc.root(), used);
        for (String name : used) {
            String key = name.substring(7);
            if (!latestState.containsKey(key)) doc.bindJson(name, () -> latestState.getOrDefault(key, ""));
        }
    }

    private static final java.util.regex.Pattern SERVER_REF = java.util.regex.Pattern.compile("\\{(server\\.[A-Za-z0-9_.\\-]+)\\}");
    private static final java.util.regex.Pattern PARAMS_REF = java.util.regex.Pattern.compile("\\{(params\\.[A-Za-z0-9_.\\-]+)\\}");

    /**
     * 서버가 넘긴 params 를 {@code {params.키}} 로 묶고 스크립트 {@code screen.params} 에 둔다(D26). 문서가 쓰는데 서버가 넘기지 않은 키는
     * 빈 값으로 둔다({@code {params.키}} 글자 그대로 보이지 않게).
     */
    public static void bindParams(UiDocument doc, Map<String, Object> params) {
        doc.setOpenParams(params);
        for (Map.Entry<String, Object> e : params.entrySet()) {
            if (!e.getKey().matches("[A-Za-z0-9_.\\-]+")) continue;
            Object v = e.getValue() == null ? "" : e.getValue();
            doc.bindJson("params." + e.getKey(), () -> v);
        }
        java.util.Set<String> used = new java.util.HashSet<>();
        collectRefs(doc.root(), PARAMS_REF, "{params.", used);
        for (String name : used) if (!params.containsKey(name.substring(7))) doc.bindJson(name, () -> "");
    }

    private static void collectRefs(dev.magyul.betteruiux.core.xml.UiNode n, java.util.regex.Pattern p, String marker, java.util.Set<String> out) {
        for (String v : n.attributes().values()) scanRefs(v, p, marker, out);
        scanRefs(n.text(), p, marker, out);
        for (var c : n.children()) collectRefs(c, p, marker, out);
    }

    private static void scanRefs(String s, java.util.regex.Pattern p, String marker, java.util.Set<String> out) {
        if (s == null || s.indexOf(marker) < 0) return;
        var m = p.matcher(s);
        while (m.find() && out.size() < 256) out.add(m.group(1));
    }

    private static void collectServerKeys(dev.magyul.betteruiux.core.xml.UiNode n, java.util.Set<String> out) {
        for (String v : n.attributes().values()) scan(v, out);
        scan(n.text(), out);
        for (var c : n.children()) collectServerKeys(c, out);
    }

    private static void scan(String s, java.util.Set<String> out) {
        if (s == null || s.indexOf("{server.") < 0) return;
        var m = SERVER_REF.matcher(s);
        while (m.find() && out.size() < 256) out.add(m.group(1));
    }

    /**
     * 서버가 연 화면을 연다. 평면 id 는 번들 캐시({@code <id>.uiml})에서, 팩 id({@code <ns>:<팩>[/<경로>]})는 UI 팩에서 읽는다:
     * 서버가 배포한 팩({@code server:<팩>}, 내게 없어서 받은 uiuxpacks/모드 팩)이거나 내가 이미 가진 팩이다.
     * 번들을 아직 받는 중이면 끝난 뒤에 연다.
     */
    static void openServerUi(String id) { openServerUi(id, Map.of()); }

    /** 번들을 받는 중인가. */
    public static boolean receivingBundle() {
        ClientSyncCore c = core;
        return c != null && c.receivingBundle();
    }

    /** 서버 화면의 스크립트: 이 서버의 스크립트를 허용했을 때만 돈다(접속할 때 확인 창으로 묻는다. 명령은 어떤 경우에도 못 쓴다). */
    public static UiScreen.Options serverUiOptions() {
        return new UiScreen.Options(true, false, false, ScriptConsentClient.scriptsAllowed(), java.util.List.of(), true, false);
    }

    /**
     * 서버가 이름으로 가리킨 화면의 자리. 없으면 null(번들을 받는 중이면 나중에는 있을 수 있다).
     *
     * <p>정책: 같은 id 의 로컬 파일(config/better-uiux/ui/<id>.uiml, 팩이면 packs:<같은 이름>)이 있을 때 어느 쪽을 쓸까.
     * 기본(local-first)은 내 파일이 이긴다: 플레이어가 서버 화면을 자기 취향대로 꾸밀 수 있다(서버 동작/값은 그대로 동작).
     * 서버가 server-first 를 요청해도, 내가 설정 server.allowOverride=true 로 허락한 경우에만 서버 파일이 이긴다.
     */
    public static dev.magyul.betteruiux.core.doc.source.UiLocation locateServerUi(String id) {
        Path dir = cacheFiles;
        ClientSyncCore c = core;
        if (dir == null || c == null) return null;
        boolean serverWins = c.policy() == 0 && UiConfig.load(baseDir.resolve("config.toml")).bool("server.allowOverride", false);
        if (dev.magyul.betteruiux.core.doc.source.UiRef.parse(id) != null) return packLocation(id, serverWins);
        if (!UiSources.validId(id) || !Files.isRegularFile(dir.resolve(id + ".uiml"))) return null;
        Path localUi = baseDir.resolve("ui");
        if (!serverWins && Files.isRegularFile(localUi.resolve(id + ".uiml"))) {
            dir = localUi;
            LOG.info("[better-uiux] server screen '{}': using the local file first (local-first)", id);
        }
        return dev.magyul.betteruiux.core.doc.source.UiLocation.legacy(dir, id + ".uiml");
    }

    /**
     * @param params 서버가 {@code ServerSync.open(player, id, params)} 로 넘긴 값: 문서의 {@code {params.키}} 바인딩과 스크립트 {@code screen.params}(D26)
     */
    static void openServerUi(String id, Map<String, Object> params) {
        Map<String, Object> openParams = params == null ? Map.of() : params;
        Minecraft mc = Minecraft.getInstance();
        ClientSyncCore c0 = core;
        if (cacheFiles == null || c0 == null || !(dev.magyul.betteruiux.core.doc.source.UiRef.parse(id) != null || UiSources.validId(id))) {
            UiOpener.say(mc, I18n.tr("better_uiux.client.server_bad_id", id));
            return;
        }
        dev.magyul.betteruiux.core.doc.source.UiLocation loc = locateServerUi(id);
        if (loc == null) {
            missing(mc, c0, id, openParams);
            return;
        }
        UiScreen.Options options = serverUiOptions();
        McTextMetrics metrics = new McTextMetrics(mc.font);
        try {
            UiDocument doc = UiDocumentLoader.load(loc, metrics);
            doc.markServerUi();                                                   // onDocumentOpened 훅도 서버 화면인지 안다
            bindParams(doc, openParams);
            UiApi.fireOpened(id, doc);
            // 문서 id 는 서버가 보낸 그대로 둔다(정규화하지 않는다): 서버는 그 id 로 동작과 닫힘을 추적한다
            mc.gui.setScreen(new UiScreen(Component.literal(id), id, loc, baseDir, metrics, doc, null, options));
        } catch (java.io.IOException | UiParseException e) {
            String msg = I18n.tr("better_uiux.client.server_screen_failed", id, e.getMessage());
            dev.magyul.betteruiux.mc26.screen.DevErrors.openFailed(mc, "server UI " + id,
                    e instanceof UiParseException pe ? pe.diagnostic() : dev.magyul.betteruiux.core.diag.UiDiagnostic.error(dev.magyul.betteruiux.core.diag.UiDiagnostic.Kind.SCREEN, msg), msg);
            c0.closedUi(id);
        }
    }

    /**
     * 열 화면 파일이 없다. 번들을 받는 중이면 끝난 뒤에 열고({@link #pendOpen}), 아니면 받을 것이 없으므로 알리고
     * 서버에 닫혔다고 알린다: 서버가 이 화면을 열린 것으로 두고 동작을 계속 받거나, 나중의 재동기화 때 튀어나오지 않게.
     */
    private static void missing(Minecraft mc, ClientSyncCore c0, String id, Map<String, Object> params) {
        if (!c0.receivingBundle() || !pendOpen(id, params)) {
            UiOpener.say(mc, I18n.tr("better_uiux.client.server_screen_missing", id));
            c0.closedUi(id);
        }
    }

    /** @return 미뤘는지(미뤄 둔 화면이 이미 많으면 false: 서버가 이 화면을 열린 것으로 두지 않게 {@link #missing} 이 닫혔다고 알린다) */
    private static boolean pendOpen(String id, Map<String, Object> params) {
        if (!PENDING_OPENS.containsKey(id) && PENDING_OPENS.size() >= 8) return false;
        PENDING_OPENS.put(id, params);                                            // 다시 열기를 요청하면 새 params 로
        LOG.info("[better-uiux] '{}' opens shortly: the bundle is still downloading", id);
        return true;
    }

    /**
     * 팩 화면의 위치. {@code server:<팩>} 은 서버가 이기는 경우가 아니면 로컬의 {@code packs:<같은 이름>} 에 같은 화면이 있을 때 그것을 쓴다(팩 단위 local-first).
     * @return 팩이나 화면 파일이 없으면 null
     */
    private static dev.magyul.betteruiux.core.doc.source.UiLocation packLocation(String id, boolean serverWins) {
        var ref = dev.magyul.betteruiux.core.doc.source.UiRef.parse(id);
        if (ref.ns().equals(dev.magyul.betteruiux.core.doc.source.UiRef.SERVER_NS) && !serverWins) {
            var local = existing(dev.magyul.betteruiux.core.doc.source.UiPacks.locate(
                    dev.magyul.betteruiux.core.doc.source.UiRef.PACKS_NS + ":" + ref.pack() + (ref.path().isEmpty() ? "" : "/" + ref.path())));
            if (local != null) {
                LOG.info("[better-uiux] server screen '{}': using the local pack first (local-first)", id);
                return local;
            }
        }
        return existing(dev.magyul.betteruiux.core.doc.source.UiPacks.locate(id));
    }

    private static dev.magyul.betteruiux.core.doc.source.UiLocation existing(dev.magyul.betteruiux.core.doc.source.UiLocation loc) {
        return loc != null && loc.source() instanceof dev.magyul.betteruiux.core.doc.source.PackSource ps && ps.exists(loc.path()) ? loc : null;
    }

    /** {@code onClick="server:액션"} 이 눌렸다: {@code arg-이름="값"} 속성을 인자로 모아 서버에 보낸다. */
    public static void sendUiAction(String uiId, UiElement el, String actionId) {
        ClientSyncCore c = core;
        Map<String, Object> args = new java.util.LinkedHashMap<>();
        for (var e : el.node().attributes().entrySet()) {
            String k = e.getKey();
            if (k.length() > 4 && k.regionMatches(true, 0, "arg-", 0, 4)) args.put(k.substring(4), guess(e.getValue()));
        }
        if (c == null || !c.sendAction(uiId, actionId, args)) el.document().warn(I18n.tr("better_uiux.client.action_failed", actionId));
    }

    private static Object guess(String v) {
        if (v.equals("true") || v.equals("false")) return Boolean.parseBoolean(v);
        try { return Long.parseLong(v); } catch (NumberFormatException ignored) { }
        try {
            double d = Double.parseDouble(v);
            if (!Double.isNaN(d) && !Double.isInfinite(d) && v.matches("-?\\d+\\.\\d+")) return d;
        } catch (NumberFormatException ignored) { }
        return v;
    }

    public static void onPayload(SyncPayload payload) {
        ClientSyncCore c = core;
        if (c == null) return;
        try {
            c.onMessage(SyncCodec.decode(payload.data()));
        } catch (SyncException e) {
            c.protocolViolation("해독할 수 없는 패킷: " + e.getMessage());
        }
    }

    private static void send(SyncMessage m) {
        try {
            byte[] data = SyncCodec.encode(m);
            if (data.length > MAX_C2S) {                                              // 클라이언트→서버 패킷 상한(로더/바닐라 32KB)
                LOG.warn("[better-uiux] message too large to send to the server ({} bytes)", data.length);
                return;
            }
            sender.accept(new SyncPayload(data));
        } catch (SyncException e) {
            LOG.warn("[better-uiux] could not build a sync message: {}", e.getMessage());
        }
    }

    public static String sanitize(String s) {
        String r = s.replaceAll("[^A-Za-z0-9._-]", "_");
        return r.isEmpty() || r.startsWith(".") ? "_" + r : r;
    }

    /** {@code server-cache/<서버>/files/**} + {@code bundle.hash}. 파일은 임시 파일을 거쳐 옮기고, 해시는 마지막에 쓴다. */
    static final class DiskCache implements ClientSyncCore.BundleCache {
        private final Path dir;

        DiskCache(Path dir) { this.dir = dir; }

        Path files() { return dir.resolve("files"); }

        /** 로컬(서버가 보낸 것이 아닌)에 그 id 의 팩이 있는가. */
        private static boolean haveLocally(String packId) {
            var p = dev.magyul.betteruiux.core.doc.source.UiPacks.get(packId);
            return p != null && p.kind() != dev.magyul.betteruiux.core.doc.source.UiPack.Kind.SERVER;
        }

        /** 서버의 uiuxpacks/모드 팩({@code _packs/<ns>/<팩>/…}) 중 내가 이미 가진 팩의 파일은 받지 않는다. */
        public boolean wanted(String path) {
            String packId = Bundle.sharedPackId(path);
            return packId == null || !haveLocally(packId);
        }

        private Set<String> lines(String file) {
            try {
                Set<String> out = new java.util.TreeSet<>();
                for (String l : Files.readAllLines(dir.resolve(file), StandardCharsets.UTF_8)) if (!l.isBlank()) out.add(l.trim());
                return out;
            } catch (IOException e) {
                return new java.util.TreeSet<>();
            }
        }

        /** 서버가 지금 배포하는 uiuxpacks/모드 팩 id(마지막으로 받은 목록 기준). */
        Set<String> offered() { return lines("offered.txt"); }

        /**
         * 캐시의 번들 해시. 받지 않고 건너뛴 팩의 구성이 그때와 달라졌으면(로컬 팩을 지웠거나 새로 넣었다) 빈 값을 돌려줘서
         * 서버가 목록을 다시 보내게 한다: 그래야 빠져 있던 팩을 받는다.
         */
        public String bundleHash() {
            try {
                String hash = Files.readString(dir.resolve("bundle.hash"), StandardCharsets.UTF_8).trim();
                Set<String> skippedNow = new java.util.TreeSet<>();
                for (String id : offered()) if (haveLocally(id)) skippedNow.add(id);
                return skippedNow.equals(lines("skipped.txt")) ? hash : "";
            } catch (IOException e) {
                return "";
            }
        }

        public Map<String, byte[]> fileHashes() {
            Map<String, byte[]> out = new HashMap<>();
            Path f = files();
            if (!Files.isDirectory(f)) return out;
            try (var s = Files.walk(f)) {
                for (Path p : (Iterable<Path>) s.filter(Files::isRegularFile)::iterator) {
                    out.put(f.relativize(p).toString().replace('\\', '/'), Bundle.sha256(Files.readAllBytes(p)));
                }
            } catch (IOException e) {
                out.clear();
            }
            return out;
        }

        public void store(BundleManifest manifest, Map<String, byte[]> newFiles) {
            try {
                Path f = files().toAbsolutePath().normalize();                  // 상대/비정규 경로여도 startsWith 비교가 맞도록
                Files.createDirectories(f);
                Set<String> keep = new HashSet<>();
                for (var e : manifest.files()) keep.add(e.path());
                for (var e : newFiles.entrySet()) {
                    Path target = f.resolve(e.getKey()).normalize();
                    if (!target.startsWith(f)) continue;                         // 경로는 이미 검증됐지만 한 번 더 막는다
                    Files.createDirectories(target.getParent());
                    Path tmp = Files.createTempFile(target.getParent(), ".dl", ".tmp");
                    Files.write(tmp, e.getValue());
                    Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
                }
                try (var s = Files.walk(f)) {
                    for (Path p : (Iterable<Path>) s.filter(Files::isRegularFile)::iterator) {
                        if (!keep.contains(f.relativize(p).toString().replace('\\', '/'))) Files.delete(p);
                    }
                }
                Set<String> offered = new java.util.TreeSet<>(), skipped = new java.util.TreeSet<>();
                for (var e : manifest.files()) {
                    String packId = Bundle.sharedPackId(e.path());
                    if (packId != null) offered.add(packId);
                }
                for (String id : offered) if (haveLocally(id)) skipped.add(id);
                Files.writeString(dir.resolve("offered.txt"), String.join("\n", offered), StandardCharsets.UTF_8);
                Files.writeString(dir.resolve("skipped.txt"), String.join("\n", skipped), StandardCharsets.UTF_8);
                Files.writeString(dir.resolve("bundle.hash"), manifest.hash(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                LOG.warn("[better-uiux] could not save the server UI cache: {}", e.toString());
            }
        }
    }
}
