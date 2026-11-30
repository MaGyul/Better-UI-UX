package dev.magyul.betteruiux.mc26.hud;


import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.UiOpener;
import dev.magyul.betteruiux.mc26.render.McGfx;
import dev.magyul.betteruiux.mc26.render.McTextMetrics;
import dev.magyul.betteruiux.mc26.script.ScriptBridge;
import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiDocumentLoader;
import dev.magyul.betteruiux.core.doc.UiFileWatcher;
import dev.magyul.betteruiux.core.doc.source.UiLocation;
import dev.magyul.betteruiux.core.doc.source.UiPacks;
import dev.magyul.betteruiux.core.doc.source.UiRef;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * XML 로 정의한 HUD 를 게임 화면(인게임)에 그린다. 평소에는 입력을 받지 않고, HUD 마우스 키(기본 왼쪽 Alt, 조작 설정에서 바꿀 수 있다)를
 * 누르고 있는 동안에만 마우스(누르기·떼기·끌기·휠·hover)를 받는다({@link HudInput}). 키보드는 어느 때도 받지 않는다.
 *
 * <p>설정({@code config.toml}): {@code [hud] ids = "hud_demo,my_hud"} — 켤 문서 id 들({@code config/better-uiux/ui/<id>.uiml} 또는 기본 제공).
 * 값은 {@link DataSources} 의 {@code {player.health}} 같은 바인딩으로 채우고, 파일을 고치면 바로 다시 불러온다(핫리로드).
 * 로더(Fabric/NeoForge)가 자기 HUD 훅에서 {@link #render} 를 부른다.
 */
public final class HudManager {
    private static final Logger LOG = LoggerFactory.getLogger("better_uiux");

    private static Path baseDir;
    private static List<String> ids = List.of();
    private static final Map<String, UiDocument> DOCS = new LinkedHashMap<>();
    /** HUD 문서의 스크립트(설정 [scripting] enabled 일 때). 입력은 HUD 마우스 키를 누른 동안의 마우스뿐이고 READ/WRITE 모듈은 로컬 화면과 같은 규칙이다. */
    private static final Map<String, ScriptBridge.Attached> SCRIPTS = new LinkedHashMap<>();
    private static final List<UiFileWatcher> WATCHERS = new ArrayList<>();
    /** 감시 중인 폴더(같은 폴더·팩은 한 번만). */
    private static final java.util.Set<Path> WATCHED = new java.util.HashSet<>();
    private static boolean loadedConfig;
    /**
     * 설정을 읽은 뒤 불러오기를 해 보았는가(실패했어도). 실패한 HUD({@code [hud] ids} 오타, 파싱 오류, 서버 팩 id)는 매 프레임이 아니라 감시자가
     * 바뀜을 알릴 때나 {@link #reset} 뒤(설정 저장, {@code /uiux packs reload})에만 다시 읽는다(code-issues 8.5-4).
     */
    private static boolean tried;
    /** 개발 모드 오류 표시({@code [errors] overlay}): HUD 는 오류 화면을 누를 수 없으니 오른쪽 위 배지 + {@code /uiux errors}. */
    private static boolean devErrors;
    private static int lastW = -1, lastH = -1;

    private HudManager() {}

    /** 설정 폴더({@code config/better-uiux})를 알려 준다. */
    public static void init(Path configBaseDir) { baseDir = configBaseDir; }

    /** 설정/팩 목록을 다시 읽게 한다(팩을 다시 찾은 뒤). 렌더 스레드에서 부른다. */
    public static void reset() {
        Minecraft.getInstance().execute(() -> {
            for (UiFileWatcher w : WATCHERS) w.close();
            WATCHERS.clear();
            WATCHED.clear();
            for (Map.Entry<String, UiDocument> e : DOCS.entrySet()) UiApi.fireClosed(e.getKey(), e.getValue());   // 모드의 닫힘 훅
            for (UiDocument d : DOCS.values()) {
                HudLayers.release(d);
                dev.magyul.betteruiux.mc26.render.MediaPlayers.release(d);
            }
            DOCS.clear();
            SCRIPTS.values().forEach(ScriptBridge.Attached::close);
            SCRIPTS.clear();
            loadedConfig = false;
            tried = false;
        });
    }

    /** 아직 보지 않는 폴더만 감시한다. 문서가 include 한 다른 팩(의존 팩)의 폴더도 여기로 온다(8.3-9). */
    private static void watchRoots(Map<Path, Boolean> roots) {
        for (Map.Entry<Path, Boolean> r : roots.entrySet()) {
            if (WATCHED.add(r.getKey())) watch(r.getKey(), r.getValue());
        }
    }

    private static void watch(Path dir, boolean recursive) {
        try {
            WATCHERS.add(UiFileWatcher.start(dir, recursive));
        } catch (IOException e) {
            LOG.warn("[better-uiux] hud hot reload disabled ({}): {}", dir, e.toString());
        }
    }

    private static UiLocation locate(String id) {
        if (UiRef.parse(id) == null) return UiLocation.legacy(baseDir.resolve("ui"), id + ".uiml");
        UiLocation loc = UiPacks.locate(id);
        boolean server = loc != null && loc.source() instanceof dev.magyul.betteruiux.core.doc.source.PackSource ps
                && ps.pack().kind() == dev.magyul.betteruiux.core.doc.source.UiPack.Kind.SERVER;
        return server ? null : loc;                                    // 서버가 보낸 팩은 HUD 로 쓰지 않는다
    }

    private static void ensureConfig() {
        if (loadedConfig || baseDir == null) return;
        loadedConfig = true;
        UiConfig cfg = UiConfig.load(baseDir.resolve("config.toml"));
        devErrors = dev.magyul.betteruiux.mc26.screen.DevErrors.enabled(cfg);
        String raw = cfg.get("hud.ids");
        java.util.Set<String> list = new java.util.LinkedHashSet<>();
        if (raw != null) for (String part : raw.split(",")) if (!part.isBlank()) list.add(part.trim());
        list.addAll(UiPacks.hudIds());                                  // 팩 manifest 의 hud
        ids = List.copyOf(list);
        if (!ids.isEmpty()) {
            for (String id : ids) {
                UiLocation loc = locate(id);
                if (loc != null) watchRoots(UiFileWatcher.rootsOf(loc, null));
            }
            LOG.info("[better-uiux] hud documents: {}", ids);
        }
    }

    private static void reloadAll() {
        Minecraft mc = Minecraft.getInstance();
        McTextMetrics metrics = new McTextMetrics(mc.font);
        for (String id : ids) {
            try {
                UiLocation loc = locate(id);
                if (loc == null) throw new IOException("UI 팩 화면을 찾을 수 없습니다");
                if (UiRef.parse(id) == null && !dev.magyul.betteruiux.core.doc.UiSources.validId(id)) throw new IOException("잘못된 UI id");
                UiDocument doc = UiDocumentLoader.load(loc, metrics);
                watchRoots(UiFileWatcher.rootsOf(loc, doc));
                doc.diagnosticStore().setStickyErrors(devErrors);
                dev.magyul.betteruiux.core.diag.DiagnosticsHub.clear(source(id));   // 다시 읽었으니 이전 읽기 오류는 지운다
                UiApi.fireOpened(id, doc);                       // 데이터 소스 바인딩과 모드의 훅을 적용한다
                doc.layout(lastW, lastH);
                UiDocument old = DOCS.put(id, doc);
                if (old != null) {
                    UiApi.fireClosed(id, old);
                    HudLayers.release(old);
                    dev.magyul.betteruiux.mc26.render.MediaPlayers.release(old);                      // 옛 HUD 문서의 소리를 바로 멈춘다
                }
                // <hud hide="minecraft:hotbar, minecraft:health_bar">: 이 HUD 가 켜져 있는 동안 바닐라 레이어를 숨긴다
                String hide = doc.root().attr("hide");
                if (hide != null) for (String layer : hide.split("[,\\s]+")) if (!layer.isBlank()) HudLayers.hide(doc, layer.trim());
                ScriptBridge.Attached prev = SCRIPTS.remove(id);
                if (prev != null) prev.close();
                ScriptBridge.Attached script = ScriptBridge.attach(doc, loc, UiOpener.options(UiConfig.load(baseDir.resolve("config.toml")), false));
                if (script != null) SCRIPTS.put(id, script);
                for (String w : doc.warnings()) LOG.warn("[better-uiux] hud '{}': {}", id, w);
            } catch (IOException | dev.magyul.betteruiux.core.xml.UiParseException | RuntimeException e) {
                LOG.warn("[better-uiux] could not load hud '{}' (keeping the previous one): {}", id, e.toString());
                dev.magyul.betteruiux.core.diag.UiDiagnostic d = e instanceof dev.magyul.betteruiux.core.xml.UiParseException pe ? pe.diagnostic()
                        : e instanceof RuntimeException re ? dev.magyul.betteruiux.core.diag.UiDiagnostic.error(dev.magyul.betteruiux.core.diag.UiDiagnostic.Kind.RUNTIME, re.toString()).withStack(dev.magyul.betteruiux.core.diag.UiDiagnostic.javaStack(re, 16))
                        : dev.magyul.betteruiux.core.diag.UiDiagnostic.error(dev.magyul.betteruiux.core.diag.UiDiagnostic.Kind.SCREEN, e.toString());
                dev.magyul.betteruiux.core.diag.DiagnosticsHub.clear(source(id));
                dev.magyul.betteruiux.core.diag.DiagnosticsHub.report(source(id), d, System.currentTimeMillis());
            }
        }
    }

    /** 로더의 HUD 훅에서 매 프레임 부른다. 켜 둔 HUD 문서가 없으면 아무것도 하지 않는다. */
    public static void render(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        ensureConfig();
        if (ids.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;               // F1 로 HUD 를 숨기면 게임이 HUD 훅 자체를 부르지 않는다
        int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
        boolean changed = false;
        for (UiFileWatcher watcher : WATCHERS) changed |= watcher.pollChanged(300);
        if (!tried || changed) {
            tried = true;
            lastW = w;
            lastH = h;
            reloadAll();
        } else if (w != lastW || h != lastH) {
            lastW = w;
            lastH = h;
            for (UiDocument d : DOCS.values()) d.layout(w, h);
        }
        McGfx gfx = new McGfx(graphics, mc.font);
        int[] mouse = HudInput.frame(mc);                // HUD 마우스 키를 누른 동안만 마우스 위치(hover)와 끌기가 있다
        int mx = mouse == null ? -1 : mouse[0], my = mouse == null ? -1 : mouse[1];
        for (UiDocument d : DOCS.values()) {
            d.paintHudBackground(gfx);                   // <hud use="dim">(3.1-hud-use)
            d.paint(gfx, mx, my);
        }
        if (devErrors) paintBadge(gfx, new McTextMetrics(mc.font), w, h);
    }

    /** 불러온 HUD 문서들(그리는 차례: 뒤의 것이 위에 있다). */
    static List<UiDocument> documents() { return List.copyOf(DOCS.values()); }

    /** 불러온 HUD 문서가 있는가. */
    static boolean hasDocuments() { return !DOCS.isEmpty(); }

    /** 오류 화면·로그에 보일 출처 이름. */
    private static String source(String id) { return "HUD '" + id + "'"; }

    /** HUD 문서의 오류/경고와 읽기 실패({@code /uiux errors} 가 함께 보여 준다). */
    public static List<dev.magyul.betteruiux.core.diag.ErrorPanel.Item> diagnosticItems() {
        List<dev.magyul.betteruiux.core.diag.ErrorPanel.Item> out = new ArrayList<>();
        for (Map.Entry<String, UiDocument> e : DOCS.entrySet()) {
            for (var en : e.getValue().diagnostics()) out.add(new dev.magyul.betteruiux.core.diag.ErrorPanel.Item(source(e.getKey()), en.diagnostic(), en.count()));
        }
        return out;
    }

    private static void paintBadge(McGfx gfx, McTextMetrics tm, int w, int h) {
        int errors = 0, warnings = 0;
        for (var i : diagnosticItems()) {
            if (i.diagnostic().isError()) errors++;
            else warnings++;
        }
        for (String id : ids) {
            for (var i : dev.magyul.betteruiux.core.diag.DiagnosticsHub.items(source(id))) {
                if (i.diagnostic().isError()) errors++;
                else warnings++;
            }
        }
        if (errors + warnings == 0) return;
        String text = "HUD: " + dev.magyul.betteruiux.core.diag.ErrorPanel.badgeText(errors, warnings) + " — /uiux errors";
        dev.magyul.betteruiux.core.diag.ErrorPanel.paintBadge(gfx, tm, w, h, text, errors > 0, true);
    }
}
