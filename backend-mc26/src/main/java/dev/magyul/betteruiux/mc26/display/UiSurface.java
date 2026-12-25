package dev.magyul.betteruiux.mc26.display;

import dev.magyul.betteruiux.core.diag.DiagnosticsHub;
import dev.magyul.betteruiux.core.diag.UiDiagnostic;
import dev.magyul.betteruiux.core.display.DisplayBudget;
import dev.magyul.betteruiux.core.display.SurfaceKey;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiDocumentLoader;
import dev.magyul.betteruiux.core.doc.UiFileWatcher;
import dev.magyul.betteruiux.core.doc.source.UiLocation;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.xml.UiParseException;
import dev.magyul.betteruiux.mc26.DocumentFiles;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.hud.HudLayers;
import dev.magyul.betteruiux.mc26.render.DisplayPipelines;
import dev.magyul.betteruiux.mc26.render.McGfx;
import dev.magyul.betteruiux.mc26.render.McTextMetrics;
import dev.magyul.betteruiux.mc26.render.MediaPlayers;
import dev.magyul.betteruiux.mc26.render.SurfaceRenderer;
import dev.magyul.betteruiux.mc26.render.SurfaceTexture;
import dev.magyul.betteruiux.mc26.script.ScriptBridge;
import dev.magyul.betteruiux.mc26.sync.ClientSync;
import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 문서 하나와 그것을 그린 텍스처 하나(F13). 키가 같은 표시물들이 함께 쓴다. 언제 읽고 그릴지는 {@link DisplayManager} 가 정한다. */
final class UiSurface {
    private static final Logger LOG = LoggerFactory.getLogger("better_uiux");
    /** 화면 id 별로 로그에 남긴 마지막 오류(같은 것을 되풀이해 적지 않는다). */
    private static final Map<String, String> LOGGED = new HashMap<>();
    /** 표시물 안에 보이는 문서들. 스크립트 스레드도 묻는다. */
    private static final Set<UiDocument> DOCUMENTS = ConcurrentHashMap.newKeySet();

    private final SurfaceKey key;
    private final Map<String, Supplier<?>> bindings;
    /** 스크립트가 준 {@code document.data}(F13c). 문서를 다시 읽어도 이어진다. 주지 않았으면 null 이고 문서를 나눠 쓴다. */
    private final Map<String, Object> data;
    private final SurfaceTexture texture = new SurfaceTexture();
    private RenderType type;
    private boolean ready;

    private UiDocument doc;
    private UiLocation location;
    private ScriptBridge.Attached script;
    /** 읽기를 해 보았는가(실패했어도). 파일이 바뀌거나 설정을 다시 읽을 때만 다시 해 본다. */
    private boolean tried;
    /** 문서 대신 보일 오류. */
    private UiDiagnostic error;
    private boolean scriptWaiting;

    /** 이 표면을 쓰는 표시물 수. */
    int users;
    /** 마지막으로 그린 시각({@code System.nanoTime}). */
    long lastPaint = DisplayBudget.NEVER;
    long lastSeen;
    /** 마지막으로 보였을 때 가장 가까운 표시물까지의 거리, 가장 크게 보인 비율. */
    double distance, coverage;

    UiSurface(SurfaceKey key, Map<String, Supplier<?>> bindings, Map<String, Object> data) {
        this.key = key;
        this.bindings = bindings;
        this.data = data == null ? null : new LinkedHashMap<>(data);
        lastSeen = System.nanoTime() - (key.server() ? DisplayManager.IDLE : 0);      // 서버의 것은 정말로 보일 때까지 읽지 않는다
    }

    SurfaceKey key() { return key; }

    int width() { return key.width(); }

    int height() { return key.height(); }

    UiDocument document() { return doc; }

    /** 표시물 안에 보이는 문서인가. 아무 스레드에서나. */
    static boolean shows(UiDocument doc) { return doc != null && DOCUMENTS.contains(doc); }

    SurfaceTexture texture() { return texture; }

    boolean tried() { return tried; }

    UiDiagnostic error() { return error; }

    boolean scripted() { return script != null; }

    boolean hasData() { return data != null; }

    void setData(Map<String, Object> values) {
        if (data == null) return;
        data.putAll(values);
        if (doc != null) values.forEach(doc::setScriptData);
    }

    /** 스크립트가 있는데 자리가 없어 아직 못 붙였는가. */
    boolean scriptWaiting() { return scriptWaiting; }

    /** 오류 화면·로그에 보일 출처 이름. */
    String source() { return "Display '" + key.screen() + "'"; }

    /** 그린 그림이 있어 월드에 붙일 수 있는가. */
    boolean ready() { return ready; }

    RenderType renderType() {
        if (type == null) type = DisplayPipelines.renderType(texture);
        return type;
    }

    // ---- 문서 ----

    /** 문서를 읽는다(다시 읽기 포함). 다시 읽다 실패하면 이전 문서를 그대로 둔다. */
    void load(DisplayManager.Settings settings, DocumentFiles.Watch watch) {
        tried = true;
        UiDocument next = null;
        try {
            UiLocation loc = key.server() ? ClientSync.locateServerUi(key.screen()) : DocumentFiles.locate(settings.baseDir(), key.screen());
            if (loc == null) throw new IOException(I18n.tr("better_uiux.client.server_screen_missing", key.screen()));
            watch.add(roots(loc, null));                                   // 읽지 못해도 고치면 알아챈다
            next = UiDocumentLoader.load(loc, new McTextMetrics(Minecraft.getInstance().font));
            if (key.server()) next.markServerUi();                         // 훅보다 먼저: 훅도 서버 화면인지 안다
            watch.add(roots(loc, next));
            next.diagnosticStore().setStickyErrors(settings.devErrors());
            ClientSync.bindParams(next, key.params());                      // {params.키}
            DiagnosticsHub.clear(source());
            UiApi.fireOpened(key.screen(), next);                          // 데이터 소스와 모드의 훅
            MediaPlayers.silence(next);
            bindings.forEach(next::bind);
            if (data != null) data.forEach(next::setScriptData);          // 모드의 바인딩은 덮지 못한다
            next.layout(key.width(), key.height());
            closeDocument();
            doc = next;
            DOCUMENTS.add(next);
            location = loc;
            error = null;
            lastPaint = DisplayBudget.NEVER;
            scriptWaiting = !next.queryAll("script").isEmpty();
            LOGGED.remove(key.screen());
            for (String w : next.warnings()) LOG.warn("[better-uiux] display '{}': {}", key.screen(), w);
        } catch (IOException | UiParseException | RuntimeException e) {
            if (next != null && next != doc) release(next);
            fail(e, doc == null ? "" : " (keeping the previous one)");
        }
    }

    /** 감시할 폴더. 서버가 보낸 파일은 번들을 다 받았을 때 {@link DisplayManager#serverBundleChanged} 가 알리므로 뺀다. */
    private Map<Path, Boolean> roots(UiLocation loc, UiDocument doc) {
        Map<Path, Boolean> roots = UiFileWatcher.rootsOf(loc, doc);
        Path cache = ClientSync.cacheFiles();
        if (key.server() && cache != null) roots.keySet().removeIf(p -> p.startsWith(cache));
        return roots;
    }

    /** 스크립트를 붙인다(자리가 있을 때 {@link DisplayManager} 가 부른다). */
    void attachScript(DisplayManager.Settings settings) {
        scriptWaiting = false;
        try {
            script = ScriptBridge.attach(doc, location, key.server() ? ClientSync.serverUiOptions() : settings.scripts());
        } catch (RuntimeException e) {
            fail(e, " (script)");
        }
    }

    private void fail(Exception e, String note) {
        UiDiagnostic d = DocumentFiles.diagnostic(e);
        if (doc == null) {
            error = d;
            lastPaint = DisplayBudget.NEVER;
        }
        if (!d.key().equals(LOGGED.put(key.screen(), d.key()))) LOG.warn("[better-uiux] display '{}' failed{}: {}", key.screen(), note, e.toString());
        DiagnosticsHub.clear(source());
        DiagnosticsHub.report(source(), d, System.currentTimeMillis());
    }

    private void release(UiDocument d) {
        UiApi.fireClosed(key.screen(), d);
        HudLayers.release(d);
        MediaPlayers.release(d);
    }

    private void closeDocument() {
        UiDocument old = doc;
        ScriptBridge.Attached s = script;
        doc = null;
        script = null;
        scriptWaiting = false;
        if (old != null) {
            DOCUMENTS.remove(old);
            release(old);
        }
        if (s != null) s.close();
    }

    /** 문서를 닫고 처음 상태로: 다음에 보일 때 다시 읽는다. 그려 둔 그림은 남는다. */
    void unload() {
        closeDocument();
        error = null;
        tried = false;
    }

    // ---- 그림 ----

    /** 텍스처에 다시 그린다(주 GUI 를 그린 직후에만). */
    void paint(long now, long interval) {
        lastPaint = now;
        if (SurfaceRenderer.draw(texture, key.width(), key.height(), g -> paint(g, interval))) ready = true;
    }

    private void paint(McGfx g, long interval) {
        if (error != null) {
            paintError(g);
            return;
        }
        if (doc == null) return;
        doc.setMaxFrameStep(Math.max(34, interval * 3 / 2 / 1_000_000));    // 드물게 그려도 애니메이션이 제 빠르기로 간다
        doc.paint(g, -1, -1);                                              // 그리는 중의 예외는 문서가 자기 오류로 남긴다
    }

    /** 읽지 못한 화면 대신: 무엇이 왜 안 되는지. */
    private void paintError(McGfx g) {
        int w = key.width(), h = key.height();
        g.fillRect(0, 0, w, h, 0xE0400000);
        g.fillRect(0, 0, w, 1, 0xFFFF5555);
        g.fillRect(0, h - 1, w, 1, 0xFFFF5555);
        g.fillRect(0, 0, 1, h, 0xFFFF5555);
        g.fillRect(w - 1, 0, 1, h, 0xFFFF5555);
        McTextMetrics metrics = new McTextMetrics(Minecraft.getInstance().font);
        int y = 4;
        for (String text : new String[] {key.screen(), error.describe()}) {
            int color = y == 4 ? 0xFFFF9999 : 0xFFFFFFFF;
            for (int from = 0; from < text.length() && y + 9 <= h - 2; y += 10) {
                int to = from + 1;
                while (to < text.length() && text.charAt(to) != '\n' && metrics.width(text.substring(from, to + 1)) <= w - 8) to++;
                g.drawText(text.substring(from, to), 4, y, color, false);
                from = to < text.length() && text.charAt(to) == '\n' ? to + 1 : to;
            }
        }
    }

    void releaseTexture() {
        ready = false;
        lastPaint = DisplayBudget.NEVER;
        texture.release();
    }

    void close() {
        closeDocument();
        releaseTexture();
    }
}
