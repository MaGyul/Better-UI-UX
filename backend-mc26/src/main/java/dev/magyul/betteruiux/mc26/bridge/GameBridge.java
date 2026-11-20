package dev.magyul.betteruiux.mc26.bridge;

import dev.magyul.betteruiux.core.bridge.BridgeDiscovery;
import dev.magyul.betteruiux.core.bridge.BridgeServer;
import dev.magyul.betteruiux.core.diag.Diagnostics;
import dev.magyul.betteruiux.core.diag.DiagnosticsHub;
import dev.magyul.betteruiux.core.diag.UiDiagnostic;
import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.doc.source.UiLocation;
import dev.magyul.betteruiux.core.doc.source.UiPack;
import dev.magyul.betteruiux.core.doc.source.UiPacks;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import dev.magyul.betteruiux.mc26.script.TypesWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 게임 쪽 편집기 브리지(docs/editor-code-plan.md C3a, D2). 개발 중일 때만 연다:
 * {@code [editor] bridge = "auto" | "on" | "off"} — auto 는 오류 화면처럼 핫리로드나 에디터가 켜져 있을 때.
 *
 * <p>찾기 파일({@link BridgeDiscovery})에 포트·토큰과 게임 폴더·팩 목록(실제 폴더)·타입 폴더를 쓴다. 팩 목록이 바뀌면 다시 쓴다.
 * 알림: {@code state}(상태가 바뀔 때), {@code diagnostics}(열린 화면과 전역 오류, 바뀔 때), {@code console}(스크립트 console 줄).
 * 요청: {@code state}, {@code lang}(지금 언어·en_us 번역 표), {@code open}({@code screen}: 화면 id — {@code id} 는 요청 번호), {@code reload}(열린 화면 다시 읽기), {@code types}(타입 다시 만들기).
 */
public final class GameBridge {
    private static final Logger LOG = LoggerFactory.getLogger("better_uiux");

    private GameBridge() { }

    private static volatile BridgeServer server;
    private static volatile Path discoveryFile;
    private static boolean tried;
    private static int ticks;
    private static String lastState = "", lastDiagnostics = "", lastPacks = "";

    /** 클라이언트 틱마다(로더가 부른다). 로딩이 끝나면 한 번 연다. 1초마다 상태·진단을 보고 바뀌었으면 알린다. */
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!tried) {
            boolean loaded = mc.gui.screen() instanceof net.minecraft.client.gui.screens.TitleScreen || mc.level != null;
            if (!loaded || UiApi.baseDirOrNull() == null) return;
            tried = true;
            if (enabled(UiConfig.load(UiApi.baseDirOrNull().resolve("config.toml")))) start();
            return;
        }
        BridgeServer s = server;
        if (s == null || ++ticks % 20 != 0) return;
        String packs = dev.magyul.betteruiux.core.script.Json.write(packs());
        if (!packs.equals(lastPacks)) {
            lastPacks = packs;
            writeDiscovery();
        }
        if (s.clients() == 0) return;
        Map<String, Object> st = state();
        String sj = dev.magyul.betteruiux.core.script.Json.write(st);
        if (!sj.equals(lastState)) {
            lastState = sj;
            s.broadcast("state", st);
        }
        List<Object> diags = diagnostics();
        String dj = dev.magyul.betteruiux.core.script.Json.write(diags);
        if (!dj.equals(lastDiagnostics)) {
            lastDiagnostics = dj;
            s.broadcast("diagnostics", Map.of("items", diags));
        }
    }

    /** {@code [editor] bridge = "off"}(또는 false)로 분명히 끈 상태인가. 이때는 {@code /uiux bridge} 로도 켜지 않는다(code-issues 1.3). */
    public static boolean disabledByConfig() {
        java.nio.file.Path base = UiApi.baseDirOrNull();
        if (base == null) return false;
        String mode = UiConfig.load(base.resolve("config.toml")).get("editor.bridge");
        mode = mode == null ? "" : mode.trim().toLowerCase(java.util.Locale.ROOT);
        return mode.equals("off") || mode.equals("false");
    }

    static boolean enabled(UiConfig config) {
        String mode = config.get("editor.bridge");
        mode = mode == null ? "auto" : mode.trim().toLowerCase(java.util.Locale.ROOT);
        return switch (mode) {
            case "on", "true" -> true;
            case "off", "false" -> false;
            default -> config.bool("hotReload.enabled", true) || config.bool("editor.enabled", false);
        };
    }

    /** 지금 열려 있는가(시험·명령용). */
    public static BridgeServer server() { return server; }

    public static Path discoveryFile() { return discoveryFile; }

    /** 브리지를 연다(이미 열려 있으면 그대로). */
    public static synchronized void start() {
        if (server != null) return;
        try {
            loadLinked();                                            // 지난번에 허락한 게임 밖 팩 폴더
            server = new BridgeServer(GameBridge::handle, GameBridge::state, java.util.Set.of("link"));   // link 는 사람의 답을 기다린다
            Path dir = BridgeDiscovery.dir();
            int stale = BridgeDiscovery.cleanStale(dir, BridgeDiscovery::alive);
            lastPacks = dev.magyul.betteruiux.core.script.Json.write(packs());
            writeDiscovery();
            Runtime.getRuntime().addShutdownHook(new Thread(GameBridge::stop, "better-uiux-bridge-stop"));
            LOG.info("[better-uiux] editor bridge on 127.0.0.1:{} ({}; removed {} stale file(s))", server.port(), discoveryFile, stale);
        } catch (IOException | RuntimeException e) {
            LOG.warn("[better-uiux] editor bridge not started: {}", e.toString());
            stop();
        }
    }

    public static synchronized void stop() {
        BridgeServer s = server;
        server = null;
        if (s != null) s.close();
        Path f = discoveryFile;
        discoveryFile = null;
        if (f != null) {
            try {
                Files.deleteIfExists(f);
            } catch (IOException ignored) {
                // 다음 실행이 지운다(cleanStale)
            }
        }
    }

    /** 스크립트 console 줄(ScriptBridge 의 로그 받이). 어느 스레드에서나. */
    public static void console(String screen, String line) {
        BridgeServer s = server;
        if (s == null || s.clients() == 0) return;
        s.broadcast("console", Map.of("screen", screen, "line", line.length() > 4000 ? line.substring(0, 4000) : line));
    }

    private static void writeDiscovery() {
        BridgeServer s = server;
        if (s == null) return;
        Map<String, Object> info = new LinkedHashMap<>();
        Minecraft mc = Minecraft.getInstance();
        info.put("gameDir", mc.gameDirectory.toPath().toAbsolutePath().normalize().toString());
        Path base = UiApi.baseDirOrNull();
        if (base != null) info.put("typesDir", base.resolve("types").toAbsolutePath().normalize().toString());
        info.put("packs", packs());
        try {
            discoveryFile = BridgeDiscovery.write(BridgeDiscovery.dir(), ProcessHandle.current().pid(), s.port(), s.token(), info);
        } catch (IOException e) {
            LOG.warn("[better-uiux] bridge discovery file not written: {}", e.toString());
        }
    }

    /** 팩 목록: 기존 UI 폴더 + 디스크에 있는 팩(id, 종류, 실제 폴더, 쓸 수 있는가). */
    static List<Object> packs() {
        List<Object> out = new ArrayList<>();
        Path base = UiApi.baseDirOrNull();
        if (base != null) out.add(Map.of("id", "ui", "kind", "legacy", "root", base.resolve("ui").toAbsolutePath().normalize().toString(), "writable", true));
        for (UiPack p : UiPacks.all()) {
            if (p.root() == null || !p.onDisk()) continue;
            out.add(Map.of("id", p.id(), "kind", p.kind().name().toLowerCase(java.util.Locale.ROOT),
                    "root", p.root().toAbsolutePath().normalize().toString(), "writable", p.writable()));
        }
        return out;
    }

    /** 게임 상태: title | menu | world | paused, 열린 UI 화면 id, 에디터가 열렸는가, 핫리로드. */
    static Map<String, Object> state() {
        Minecraft mc = Minecraft.getInstance();
        Map<String, Object> m = new LinkedHashMap<>();
        var screen = mc.gui.screen();
        String state = mc.level == null ? screen instanceof net.minecraft.client.gui.screens.TitleScreen ? "title" : "menu" : mc.isPaused() ? "paused" : "world";
        m.put("state", state);
        if (screen instanceof UiScreen u) {
            m.put("screen", u.uiId());
            m.put("editor", u.editor() != null);
        }
        Path base = UiApi.baseDirOrNull();
        m.put("hotReload", base == null || UiConfig.load(base.resolve("config.toml")).bool("hotReload.enabled", true));
        return m;
    }

    /** 열린 화면의 오류·경고와 전역 오류. 파일은 가능하면 절대 경로. */
    static List<Object> diagnostics() {
        List<Object> out = new ArrayList<>();
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() instanceof UiScreen u) {
            UiLocation loc = u.location();
            String screen = u.uiId();
            if (u.loadError() != null) out.add(item(screen, u.loadError(), loc, 1));
            var doc = u.document();
            if (doc != null) for (Diagnostics.Entry e : doc.diagnostics()) out.add(item(screen, e.diagnostic(), loc, e.count()));
        }
        for (DiagnosticsHub.Item i : DiagnosticsHub.items()) out.add(item(i.source(), i.diagnostic(), null, i.count()));
        return out;
    }

    private static Map<String, Object> item(String source, UiDiagnostic d, UiLocation loc, int count) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("source", source);
        m.put("severity", d.isError() ? "error" : "warning");
        m.put("kind", d.kind().name().toLowerCase(java.util.Locale.ROOT));
        m.put("message", d.message());
        m.put("count", count);
        if (d.pos() != null) {
            String file = d.pos().file();
            String abs = null;
            if (loc != null && !file.isEmpty()) abs = loc.source().file(file).map(p -> p.toAbsolutePath().normalize().toString()).orElse(null);
            m.put("file", abs != null ? abs : file);
            m.put("absolute", abs != null);
            m.put("line", d.pos().line());
            m.put("column", d.pos().column());
        }
        if (!d.stack().isEmpty()) m.put("stack", d.stack());
        return m;
    }

    /** 요청 처리(연결 스레드에서 온다: 게임 상태는 렌더 스레드에서 읽고 바꾼다). */
    static Map<String, Object> handle(String type, Map<String, Object> req) {
        Minecraft mc = Minecraft.getInstance();
        return switch (type) {
            case "state" -> onMain(mc, () -> {
                Map<String, Object> m = new LinkedHashMap<>(state());
                m.put("packs", packs());
                m.put("diagnostics", diagnostics());
                return m;
            });
            case "lang" -> onMain(mc, () -> {
                String locale = mc.getLanguageManager().getSelected();
                Map<String, String> english = TypesWriter.lang(List.of("en_us"));
                Map<String, String> current = "en_us".equals(locale) ? english : TypesWriter.lang(List.of("en_us", locale));
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("locale", locale);
                m.put("values", new LinkedHashMap<>(current));
                if (!"en_us".equals(locale)) m.put("en_us", new LinkedHashMap<>(english));
                return m;
            });
            case "open" -> {
                // "id" 는 요청 번호라서 화면 id 는 "screen" 으로 받는다
                if (!(req.get("screen") instanceof String id) || id.isBlank()) throw new IllegalArgumentException("screen required");
                mc.execute(() -> UiApi.open(id.trim()));     // 다음 프레임에(불러오는 중이면 그 뒤에) 연다
                yield Map.of("queued", true);
            }
            case "reload" -> onMain(mc, () -> {
                if (mc.gui.screen() instanceof UiScreen u) {
                    u.reloadNow();
                    return Map.of("reloaded", u.uiId());
                }
                return Map.of("reloaded", "");
            });
            case "types" -> {
                try {
                    var r = TypesWriter.generate();
                    yield Map.of("dir", r.dir().toAbsolutePath().toString(), "changed", r.changed());
                } catch (IOException e) {
                    throw new IllegalArgumentException(e.getMessage());
                }
            }
            case "link" -> link(mc, req);
            case "unlink" -> onMain(mc, () -> {
                Path dir = folderArg(req);
                List<Path> list = new ArrayList<>(UiPacks.linked());
                boolean removed = list.removeIf(p -> p.toAbsolutePath().normalize().equals(dir));
                if (removed) applyLinked(list);
                return Map.of("unlinked", removed);
            });
            case "dom" -> onMain(mc, () -> {
                if (!(mc.gui.screen() instanceof UiScreen u) || u.document() == null || u.document().layout() == null) return Map.of("screen", "");
                int[] budget = {5000};
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("screen", u.uiId());
                u.location().source().file(u.location().path()).ifPresent(f -> m.put("file", f.toAbsolutePath().normalize().toString()));
                m.put("root", node(u.document().layout(), budget));
                return m;
            });
            case "highlight" -> onMain(mc, () -> {
                if (!(req.get("index") instanceof Double d)) throw new IllegalArgumentException("index required");
                if (mc.gui.screen() instanceof UiScreen u) u.highlight(d.intValue());
                return Map.of();
            });
            case "eval" -> {
                Path base = UiApi.baseDirOrNull();
                if (base == null || !UiConfig.load(base.resolve("config.toml")).bool("editor.bridgeEval", false)) {
                    throw new IllegalArgumentException("eval is off: set [editor] bridgeEval = true in config.toml");
                }
                if (!(req.get("code") instanceof String code) || code.isBlank()) throw new IllegalArgumentException("code required");
                yield onMain(mc, () -> Map.of("sent", mc.gui.screen() instanceof UiScreen u && u.evalScript(code)));
            }
            default -> throw new IllegalArgumentException("unknown request: " + type);
        };
    }

    // ---- 게임 밖 폴더 연결(D2) ----

    private static Path folderArg(Map<String, Object> req) {
        if (!(req.get("root") instanceof String r) || r.isBlank()) throw new IllegalArgumentException("root required");
        return Path.of(r).toAbsolutePath().normalize();
    }

    /** 폴더를 개발 팩으로 연결한다: 게임 화면에서 사람이 허락해야 한다(2분 안에 답이 없으면 거절). 따로 스레드에서 답을 기다린다(브리지의 slow 요청: 그동안 다른 요청은 막히지 않는다). */
    private static Map<String, Object> link(Minecraft mc, Map<String, Object> req) {
        Path dir = folderArg(req);
        if (!Files.isDirectory(dir)) throw new IllegalArgumentException("not a folder: " + dir);
        try {
            dev.magyul.betteruiux.core.doc.source.PackManifest.parse(Files.readString(dir.resolve("manifest.json")));
        } catch (IOException | RuntimeException e) {
            throw new IllegalArgumentException("not a UI pack (manifest.json format 1): " + e.getMessage());
        }
        String id = dev.magyul.betteruiux.core.doc.source.UiRef.PACKS_NS + ":" + UiPacks.linkedName(dir);
        if (UiPacks.linked().stream().anyMatch(p -> p.toAbsolutePath().normalize().equals(dir))) return Map.of("linked", true, "pack", id);
        CompletableFuture<Boolean> answer = new CompletableFuture<>();
        mc.execute(() -> {
            var previous = mc.gui.screen();
            mc.gui.setScreen(new net.minecraft.client.gui.screens.ConfirmScreen(ok -> {
                answer.complete(ok);
                mc.gui.setScreen(previous);
            }, net.minecraft.network.chat.Component.literal(dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.bridge.link.title")),
                    net.minecraft.network.chat.Component.literal(dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.bridge.link.message", dir, id))));
        });
        boolean ok;
        try {
            ok = answer.get(120, TimeUnit.SECONDS);
        } catch (Exception e) {
            ok = false;
            mc.execute(() -> {
                if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.ConfirmScreen) mc.gui.setScreen(null);
            });
        }
        if (!ok) return Map.of("linked", false, "pack", id);
        onMain(mc, () -> {
            List<Path> list = new ArrayList<>(UiPacks.linked());
            list.add(dir);
            applyLinked(list);
            return Map.of();
        });
        LOG.info("[better-uiux] linked development pack {} -> {}", id, dir);
        return Map.of("linked", true, "pack", id);
    }

    /** 연결 목록을 적용하고 config 에 남기고, 팩을 다시 찾고, 찾기 파일을 다시 쓴다. 렌더 스레드에서. */
    private static void applyLinked(List<Path> list) {
        for (String p : UiPacks.setLinked(list)) LOG.warn("[better-uiux] ui pack: {}", p);
        UiApi.reloadPacks();
        Path base = UiApi.baseDirOrNull();
        if (base != null) {
            try {
                UiConfig.update(base.resolve("config.toml"), Map.of("editor.linkedPacks",
                        String.join("|", list.stream().map(p -> p.toAbsolutePath().normalize().toString()).toList())));
            } catch (IOException e) {
                LOG.warn("[better-uiux] linkedPacks not saved: {}", e.toString());
            }
        }
        lastPacks = dev.magyul.betteruiux.core.script.Json.write(packs());
        writeDiscovery();
    }

    /** 시작할 때 config 의 linkedPacks 를 적용한다(브리지가 켜질 때만 — 개발 중일 때). */
    private static void loadLinked() {
        Path base = UiApi.baseDirOrNull();
        String v = base == null ? null : UiConfig.load(base.resolve("config.toml")).get("editor.linkedPacks");
        if (v == null || v.isBlank()) return;
        List<Path> list = new ArrayList<>();
        for (String s : v.split("\\|")) if (!s.isBlank()) list.add(Path.of(s.trim()).toAbsolutePath().normalize());
        for (String p : UiPacks.setLinked(list)) LOG.warn("[better-uiux] ui pack: {}", p);
        UiApi.reloadPacks();
    }

    // ---- DOM 트리 ----

    private static Map<String, Object> node(dev.magyul.betteruiux.core.layout.LayoutBox b, int[] budget) {
        Map<String, Object> m = new LinkedHashMap<>();
        budget[0]--;
        m.put("i", b.node == null ? -1 : b.node.sourceIndex());
        m.put("tag", b.tag());
        String id = b.id(), cls = b.node == null ? null : b.node.attr("class");
        if (id != null && !id.isEmpty()) m.put("id", id);
        if (cls != null && !cls.isEmpty()) m.put("class", cls);
        if (b.node != null && b.node.sourceLine() > 0) m.put("line", b.node.sourceLine());
        m.put("rect", List.of(b.x, b.y, b.w, b.h));
        if (!b.children.isEmpty() && budget[0] > 0) {
            List<Object> kids = new ArrayList<>();
            for (var c : b.children) {
                if (budget[0] <= 0) break;
                kids.add(node(c, budget));
            }
            m.put("children", kids);
        }
        return m;
    }

    // ---- 오류 위치 열기 ----

    /**
     * 오류 화면의 위치(파일:줄)를 눌렀을 때: 브리지에 연결된 편집기가 있으면 그쪽에 {@code reveal} 을 보내고, 없으면 바깥 편집기({@code [editor] externalEditor})로 연다.
     */
    public static void reveal(UiLocation loc, dev.magyul.betteruiux.core.diag.SourcePos pos) {
        if (loc == null || pos == null || pos.file().isEmpty()) return;
        Path file = loc.source().file(pos.file()).map(p -> p.toAbsolutePath().normalize()).orElse(null);
        if (file == null) return;
        BridgeServer s = server;
        if (s != null && s.clients() > 0) {
            s.broadcast("reveal", Map.of("file", file.toString(), "line", pos.line(), "column", pos.column()));
            return;
        }
        Path base = UiApi.baseDirOrNull();
        try {
            dev.magyul.betteruiux.core.edit.ExternalEditor.open(base == null ? null : UiConfig.load(base.resolve("config.toml")).get("editor.externalEditor"),
                    file, Math.max(1, pos.line()), loc.source().watchRoot().orElse(file.getParent()));
        } catch (IOException e) {
            LOG.warn("[better-uiux] could not open {}: {}", file, e.toString());
        }
    }

    private static Map<String, Object> onMain(Minecraft mc, java.util.function.Supplier<Map<String, Object>> work) {
        CompletableFuture<Map<String, Object>> f = new CompletableFuture<>();
        mc.execute(() -> {
            try {
                f.complete(work.get());
            } catch (RuntimeException e) {
                f.completeExceptionally(e);
            }
        });
        try {
            return f.get(10, TimeUnit.SECONDS);
        } catch (java.util.concurrent.ExecutionException e) {
            throw new IllegalArgumentException(String.valueOf(e.getCause() == null ? e : e.getCause().getMessage()));
        } catch (Exception e) {
            throw new IllegalArgumentException("game did not answer: " + e);
        }
    }
}
