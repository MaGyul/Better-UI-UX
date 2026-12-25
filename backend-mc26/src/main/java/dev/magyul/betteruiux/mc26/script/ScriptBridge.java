package dev.magyul.betteruiux.mc26.script;


import dev.magyul.betteruiux.mc26.screen.UiScreen;
import dev.magyul.betteruiux.mc26.viewer.McViewerRegistry;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.source.UiLocation;
import dev.magyul.betteruiux.core.mcv.McvHost;
import dev.magyul.betteruiux.core.script.CommandPolicy;
import dev.magyul.betteruiux.core.script.ScriptHost;
import dev.magyul.betteruiux.core.script.ScriptRuntime;
import dev.magyul.betteruiux.core.script.ScriptStorage;
import dev.magyul.betteruiux.core.script.api.ModuleOrigin;
import dev.magyul.betteruiux.core.script.api.ModulePolicy;
import dev.magyul.betteruiux.core.script.api.ScriptModules;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * UI 문서에 JavaScript 스크립트를 연결한다. 스크립트 런타임(GraalJS)은 선택 모듈({@code script-graal})이라
 * 클래스패스에 없으면 {@code <script>} 는 무시되고 경고만 나온다. 설정({@code scripting.enabled})이 꺼져 있으면 아무것도 하지 않는다.
 */
public final class ScriptBridge {
    private static final Logger LOG = LoggerFactory.getLogger("better_uiux");
    private static final String RUNTIME_CLASS = "dev.magyul.betteruiux.script.graal.GraalScriptRuntime";

    private ScriptBridge() {}

    /**
     * 게임이 켜질 때(스크립트가 켜져 있고 런타임 모드가 있을 때만) 백그라운드에서 GraalJS 엔진을 미리 데워 둔다.
     * 낮은 우선순위의 데몬 스레드라 게임 로딩을 거의 방해하지 않고, 스크립트를 안 쓰면 아무 일도 하지 않는다.
     */
    public static void prewarm(Path baseDir) {
        configBaseDir = baseDir;
        installShutdownFlush();
        try {
            var config = dev.magyul.betteruiux.core.doc.UiConfig.load(baseDir.resolve("config.toml"));
            // 대체 화면 팩(내장 타이틀 등)은 [scripting] enabled 없이도 스크립트를 쓴다: 그때도 데운다. 안 데우면 첫 화면이 1~2초 비어 보인다(screen-replace-plan 7-5)
            boolean screens = !dev.magyul.betteruiux.mc26.screen.ScreenReplacer.activePacks(config).isEmpty();
            if (!config.bool("scripting.enabled", false) && !screens) return;
            Class.forName(RUNTIME_CLASS, false, ScriptBridge.class.getClassLoader());   // 설치되어 있는지만 확인(초기화는 하지 않는다)
        } catch (ClassNotFoundException | LinkageError | RuntimeException e) {
            return;
        }
        LOADER.execute(() -> {
            long t0 = System.nanoTime();
            try {
                Class.forName(RUNTIME_CLASS).getMethod("prewarm").invoke(null);
                LOG.info("[better-uiux] script runtime warmed up in {} ms", (System.nanoTime() - t0) / 1_000_000);
            } catch (ReflectiveOperationException | LinkageError e) {
                LOG.debug("[better-uiux] script prewarm skipped: {}", e.toString());
            }
        });
    }

    /** 화면이 닫히거나 문서가 바뀔 때 부르는 핸들. 런타임이 준비되기 전에 닫아도 안전하다. */
    /** 닫히지 않은 스크립트 호스트(GameTest 가 버려진 화면의 스크립트가 남지 않는지 센다). */
    private static final java.util.Set<Attached> LIVE = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** 이 문서에 붙어 아직 닫히지 않은 스크립트 호스트 수(시험용). */
    public static int liveFor(UiDocument doc) {
        int n = 0;
        for (Attached a : LIVE) if (a.doc == doc && !a.closed) n++;
        return n;
    }

    /** 스크립트가 붙어 있는 문서가 온 곳(없으면 null): 모듈이 상대 경로를 풀 때. */
    public static UiLocation locationOf(UiDocument doc) {
        for (Attached a : LIVE) if (a.doc == doc && !a.closed) return a.loc;
        return null;
    }

    public static final class Attached {
        { LIVE.add(this); }

        private volatile boolean closed;
        private volatile ScriptHost host;
        /** 스크립트 전용 스레드. 타이머(setTimeout)도 이 스레드에서 깨운다. */
        private final java.util.concurrent.ScheduledExecutorService scriptThread = java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "better-uiux-script");
            t.setDaemon(true);
            return t;
        });
        /** 이 문서가 쓰는 저장소 파일(닫을 때 바로 저장한다). */
        volatile Path localStore, globalStore;
        /** 문서가 온 곳: 월드가 바뀌면 이걸로 새 월드 저장소를 찾는다(F12a). */
        volatile UiLocation loc;
        /** {@code <mc-viewer>} 가 있는 문서에서만 만들어진다. 위젯이 이 월드들을 그린다. */
        volatile McvHost mcv;
        volatile UiDocument doc;

        // ---- 첫 실행 기다리기(깜빡임 없애기) ----
        // 스크립트가 onInit 에서 요소를 만들면, 기다리지 않을 때 첫 프레임은 스크립트가 만들기 전의 문서다(옵션 화면의 빈 목록이 한 프레임 보였다).
        // 화면이 처음 그리기 전에 렌더 스레드에서 awaitInit 을 부르면 onInit 이 끝날 때까지(상한까지) 기다린다. 그동안 이전 화면이 그대로 보인다.
        // 스크립트가 렌더 스레드에 맡기는 일(모듈의 onRender, DOM, 호스트 만들기)은 이 실행기로 와서, 기다리는 동안에는 기다리는 쪽이 직접 돌린다
        // (그러지 않으면 렌더 스레드가 막혀 서로 기다린다).
        private final java.util.concurrent.ConcurrentLinkedQueue<Runnable> held = new java.util.concurrent.ConcurrentLinkedQueue<>();
        private volatile boolean holding, initDone;
        private volatile Thread waiter;
        /** 아직 돌지 않은 "호스트 만들기" 일: 기다리기 전에 이미 게임 큐로 갔으면 기다리는 쪽이 먼저 돌린다(한 번만 돈다). */
        private volatile Runnable pendingStart;

        /** 렌더 스레드로 보내는 실행기: 기다리는 중이면 기다리는 쪽이, 아니면 게임이 돌린다. */
        final java.util.concurrent.Executor render = task -> {
            if (holding) {
                held.add(task);
                Thread w = waiter;
                if (w != null) java.util.concurrent.locks.LockSupport.unpark(w);
            } else {
                Minecraft.getInstance().execute(task);
            }
        };

        void markInitDone() {
            initDone = true;
            Thread w = waiter;
            if (w != null) java.util.concurrent.locks.LockSupport.unpark(w);
        }

        /**
         * 렌더 스레드에서: 스크립트의 첫 실행(onInit)이 끝날 때까지 최대 {@code maxMillis} 기다린다. 화면의 레이아웃·원래 화면 준비가 끝난 뒤,
         * 첫 그리기 전에 부른다. 스크립트가 없거나 이미 끝났거나 닫혔으면 바로 돌아온다.
         */
        public void awaitInit(long maxMillis) {
            if (initDone || closed || maxMillis <= 0) return;
            long deadline = System.nanoTime() + maxMillis * 1_000_000L;
            waiter = Thread.currentThread();
            holding = true;
            try {
                Runnable start = pendingStart;
                if (start != null) start.run();                        // 게임 큐에 먼저 간 호스트 만들기(한 번만 돈다)
                while (!initDone && !closed) {
                    Runnable r;
                    while ((r = held.poll()) != null) r.run();
                    if (initDone || closed) break;
                    long left = deadline - System.nanoTime();
                    if (left <= 0) break;
                    java.util.concurrent.locks.LockSupport.parkNanos(Math.min(left, 1_000_000L));
                }
            } finally {
                holding = false;
                waiter = null;
                Runnable r;
                while ((r = held.poll()) != null) Minecraft.getInstance().execute(r);   // 상한에 걸렸으면 남은 일은 게임 큐로(순서 그대로)
            }
        }

        public void close() {
            closed = true;
            LIVE.remove(this);
            if (doc != null) McViewerRegistry.remove(doc);
            ScriptHost h = host;
            host = null;
            if (h != null) h.close();
            scriptThread.shutdown();
            Path l = localStore, g = globalStore;
            ScriptStorage w = h == null ? null : WorldStorage.storeFor(loc);
            if (w != null) LOADER.execute(w::save);
            if (l != null || g != null) {
                LOADER.execute(() -> dev.magyul.betteruiux.core.script.StorageRegistry.flush(p -> p.equals(l) || p.equals(g)));   // 디스크 쓰기는 렌더 스레드 밖에서
            }
            if (mcv != null) mcv.clear();
        }

        /** 편집기 브리지의 eval(설정으로 켰을 때만 GameBridge 가 부른다). 스크립트가 없거나 아직 준비 전이면 false. */
        public boolean eval(String code) {
            ScriptHost h = host;
            if (h == null) return false;
            h.evalForBridge(code);
            return true;
        }

        /** 월드 틱 같은 주기 신호를 스크립트의 onTick 으로 보낸다(스크립트가 바쁘면 그 틱은 버려진다). */
        void call(String fn, java.util.Map<String, Object> event) {
            ScriptHost h = host;
            if (h != null) h.callFunction(fn, event);
        }

        void tick(int world, long tick) {
            ScriptHost h = host;
            if (h != null) h.tick(tick, world);
        }

        void callLatest(String fn, java.util.Map<String, Object> event, String... sumKeys) {
            ScriptHost h = host;
            if (h != null) h.callLatest(fn, event, sumKeys);
        }
    }

    // mc-viewer 문서의 스크립트 한도: 큰 월드를 만들 수 있게 기본(300ms/50만 문장)보다 넉넉하게. 전용 스레드라 프레임은 멈추지 않는다.
    // config.toml 의 [scripting] maxCallMillis / maxStatements / maxHostCalls 로 바꿀 수 있고, 범위를 벗어난 값은 가까운 한계로 맞춘다.
    static final long DEFAULT_MCV_STATEMENTS = 5_000_000L, DEFAULT_MCV_MILLIS = 1_500L, DEFAULT_MCV_HOST_CALLS = 200_000L;
    static volatile Path configBaseDir;

    /** config.toml 의 숫자 설정. 없거나 숫자가 아니면 기본값, 범위 밖이면 {min,max} 로 맞춘다. */
    /** 화면이 처음 그리기 전에 스크립트의 onInit 을 기다리는 상한(ms, {@code [scripting] initWaitMillis}, 0 이면 기다리지 않는다). */
    public static long initWaitMillis() { return configNumber("scripting.initWaitMillis", 300, 0, 2_000); }

    /** 렌더 스레드에서: 핸들이 있으면 첫 실행을 설정의 상한까지 기다린다. */
    public static void awaitInit(Attached handle) {
        if (handle != null) handle.awaitInit(initWaitMillis());
    }

    static long configNumber(String key, long def, long min, long max) {
        Path dir = configBaseDir;
        if (dir == null) return def;
        String v = dev.magyul.betteruiux.core.doc.UiConfig.load(dir.resolve("config.toml")).get(key);
        if (v == null) return def;
        try {
            return Math.max(min, Math.min(max, Long.parseLong(v.trim())));
        } catch (NumberFormatException e) {
            LOG.warn("[better-uiux] config {} must be a number: {}", key, v);
            return def;
        }
    }

    /** config.toml 의 문자열 설정(없으면 null). */
    public static String configString(String key) {
        Path dir = configBaseDir;
        return dir == null ? null : dev.magyul.betteruiux.core.doc.UiConfig.load(dir.resolve("config.toml")).get(key);
    }

    /** 스크립트 런타임(script-graal)이 설치되어 있는가(초기화는 하지 않는다). */
    public static boolean runtimeAvailable() {
        try {
            Class.forName(RUNTIME_CLASS, false, ScriptBridge.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    /** 이보다 오래 걸린 스크립트 시작만 로그에 남긴다(ms). */
    private static final long SLOW_START_MILLIS = 300;

    static final java.util.concurrent.ExecutorService LOADER = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "better-uiux-script-loader");
        t.setDaemon(true);
        return t;
    });

    /**
     * 문서에 스크립트를 연결한다. GraalJS 는 처음 켜는 데 1~2초 걸리므로 <b>백그라운드 스레드</b>에서 만들어 화면은 바로 띄우고,
     * 준비가 끝나면 렌더 스레드에서 스크립트를 불러와 {@code onInit} 을 부른다(그 전에 누른 스크립트 버튼은 "준비 중" 경고만 낸다).
     *
     * @return 핸들(스크립트가 없거나 꺼져 있으면 null)
     */
    public static Attached attach(UiDocument doc, UiLocation loc, UiScreen.Options options) {
        WorldStorage.bind(doc, loc);                                   // Java 쪽 doc.worldData()(F12a): 스크립트가 없어도
        if (doc.queryAll("script").isEmpty()) return null;
        if (!options.scripting()) {
            // 서버 화면은 [scripting] enabled 가 아니라 서버 스크립트 동의로 정해진다: 그 까닭을 알린다(code-issues 5-script-consent-msg)
            var consent = options.serverUi() ? ScriptConsentClient.scriptsOffReason() : null;
            doc.warn(consent != null ? consent.text() : I18n.tr("better_uiux.script.host.disabled", "config.toml", "[scripting] enabled = true"));
            return null;
        }
        Attached handle = new Attached();
        doc.setScriptDispatcher((el, fn) -> doc.warn(I18n.tr("better_uiux.script.host.preparing")));
        doc.setScriptsPending(true);                                   // 런타임 준비 중에 난 재생 이벤트(canplay 등)는 init 뒤에 보낸다
        Minecraft mc = Minecraft.getInstance();
        CommandPolicy policy = CommandPolicy.shared(Set.copyOf(options.scriptCommands()));   // 초당 한도는 모든 문서가 같이 쓴다(다시 열어 늘릴 수 없게)
        boolean hasViewer = !doc.queryAll("mc-viewer").isEmpty();
        long mcvStatements = configNumber("scripting.maxStatements", DEFAULT_MCV_STATEMENTS, 10_000L, 100_000_000L);
        long mcvMillis = configNumber("scripting.maxCallMillis", DEFAULT_MCV_MILLIS, 100L, 30_000L);
        int mcvCalls = (int) configNumber("scripting.maxHostCalls", DEFAULT_MCV_HOST_CALLS, 100L, 5_000_000L);
        int workers = (int) configNumber("scripting.maxWorkers", 4, 0, 64);
        McvHost mcvHost = hasViewer ? new McvHost(mcvCalls) : null;
        if (mcvHost != null) mcvHost.setStructureLoader(name -> readStructure(loc, name));   // 문서가 UI 팩 안에 있으면 그 팩의 파일부터
        handle.mcv = mcvHost;
        handle.doc = doc;
        handle.loc = loc;
        if (mcvHost != null) McViewerRegistry.put(doc, mcvHost, new McViewerRegistry.ScriptEvents() {
            @Override public void tick(int world, long tick) { handle.tick(world, tick); }

            @Override public void call(String fn, java.util.Map<String, Object> event) { handle.call(fn, event); }

            @Override public void callLatest(String fn, java.util.Map<String, Object> event, String... sumKeys) { handle.callLatest(fn, event, sumKeys); }
        });
        final long t0 = System.nanoTime();
        LOADER.execute(() -> {
            ScriptRuntime runtime;
            try {
                Class<?> cls = Class.forName(RUNTIME_CLASS);
                runtime = (ScriptRuntime) (hasViewer
                        ? cls.getDeclaredConstructor(long.class, long.class).newInstance(mcvStatements, mcvMillis)
                        : cls.getDeclaredConstructor().newInstance());
                if (mcvHost != null) runtime.setMcv(mcvHost::call, mcvHost::beginCall);                            // mcv
                runtime.setModules(rel -> readModule(loc, rel), folderOf(loc.path()));                               // require()
                runtime.setMaxWorkers(workers);                                                                      // Worker 수
            } catch (ReflectiveOperationException | LinkageError e) {
                Throwable cause = e instanceof java.lang.reflect.InvocationTargetException && e.getCause() != null ? e.getCause() : e;
                boolean missing = cause instanceof ClassNotFoundException || cause instanceof NoClassDefFoundError;
                // 선택 모듈(script-graal)을 넣지 않은 것은 고장이 아니다: 스택 없이 한 줄만 남긴다. 그 밖의 실패만 스택을 남긴다
                if (missing) LOG.warn("[better-uiux] script runtime (script-graal) is not installed: {}", cause.toString());
                else LOG.warn("[better-uiux] script runtime unavailable", cause);
                handle.markInitDone();                                 // 기다리는 화면을 놓아 준다
                mc.execute(() -> {
                    doc.setScriptsPending(false);
                    doc.warn(missing ? I18n.tr("better_uiux.script.host.no_runtime", "script-graal")
                            : I18n.tr("better_uiux.script.host.start_failed", cause));
                });
                return;
            }
            ScriptRuntime rt = runtime;
            final long tRuntime = System.nanoTime();
            java.util.concurrent.atomic.AtomicBoolean started = new java.util.concurrent.atomic.AtomicBoolean();
            Runnable start = () -> {
                if (!started.compareAndSet(false, true)) return;       // 게임 큐와 awaitInit 중 먼저 온 쪽만 돈다
                handle.pendingStart = null;
                if (handle.closed) {                                   // 준비되기 전에 화면이 닫혔다
                    doc.setScriptsPending(false);
                    rt.close();
                    handle.markInitDone();
                    return;
                }
                ScriptHost host = new ScriptHost(doc, rt, policy, ScriptBridge::runCommand);
                String consoleId = loc.id();
                host.setLogSink(line -> {
                    LOG.info("[better-uiux][script] {}", line);
                    dev.magyul.betteruiux.mc26.bridge.GameBridge.console(consoleId, line);   // 편집기 브리지의 출력 창
                });
                host.setThreading(handle.scriptThread, handle.render); // 스크립트는 전용 스레드, 명령/경고는 렌더 스레드(awaitInit 중이면 기다리는 쪽이 돌린다)
                // 내장 모듈(require('uiux:...')): 서버가 연 화면은 READ 모듈만, 사용자는 [scripting] modules 로 고른다
                String origin = loc.id();
                // 이 모드의 내장 팩(better_uiux:vanilla 의 title.uijs 등)은 사용자가 modules 를 좁혀도 그대로 돈다: 막으면 대체한 화면이 빈 채 열린다(code-issues 8.10-1).
                // 서버가 연 화면은 아래 ModuleOrigin.server 가 따로 막는다
                boolean builtin = !options.serverUi() && origin.startsWith("better_uiux:");
                host.setModules(ScriptModules.global(), builtin ? ModulePolicy.allowAll() : ModulePolicy.parse(configString("scripting.modules")),
                        options.serverUi() ? ModuleOrigin.server(origin) : ModuleOrigin.local(origin));
                doc.setDefaultHoldMillis(configNumber("scripting.defaultHoldMillis", 250, 0, 5_000));
                attachStorage(handle, host, loc);
                host.loadScripts(loc, (name, e) -> LOG.warn("[better-uiux] cannot read script {}: {}", name, e.toString()));   // 팩 조각의 <script src> 는 그 조각의 팩에서도 찾는다
                host.init();
                // 스크립트 스레드는 차례대로 돈다: init 뒤에 붙인 이 일은 onInit 이 끝난 뒤 돈다. 느린 시작만 남겨 원인을 좁힌다(깨끗한 인스턴스 확인)
                handle.scriptThread.execute(() -> {
                    handle.markInitDone();
                    long total = (System.nanoTime() - t0) / 1_000_000;
                    if (total >= SLOW_START_MILLIS) LOG.info("[better-uiux] scripts of {} ready after {} ms (runtime {} ms, then load and onInit {} ms)",
                            loc.id(), total, (tRuntime - t0) / 1_000_000, (System.nanoTime() - tRuntime) / 1_000_000);
                });
                handle.host = host;
            };
            handle.pendingStart = start;
            handle.render.execute(start);
        });
        return handle;
    }

    /**
     * 구조물 파일({@code <이름>.nbt}, 스트럭처 블록이 저장하는 것)을 읽는다: {@code config/better-uiux/structures/} 먼저, 없으면 기본 제공 리소스.
     * 이름 검사는 호스트가 이미 했지만 폴더 밖으로 나가지 않는지 한 번 더 확인한다. 스크립트 스레드에서 불린다.
     */
    static byte[] readStructure(UiLocation doc, String name) throws IOException {
        byte[] packed = dev.magyul.betteruiux.core.mcv.McvStructureFiles.fromPack(doc, name, dev.magyul.betteruiux.core.mcv.McvNbt.MAX_COMPRESSED);
        if (packed != null) return packed;
        if (!dev.magyul.betteruiux.core.mcv.McvStructureFiles.plainName(name)) return null;   // 팩 경로("/x", "ns:pack/x", "../x")는 아래 자리에서 찾지 않는다
        return readStructure(name);
    }

    /** 기존 자리: {@code config/better-uiux/structures/<이름>.nbt}, 없으면 기본 제공 리소스. */
    static byte[] readStructure(String name) throws IOException {
        Path base = configBaseDir;
        if (base != null) {
            Path dir = base.resolve("structures").normalize();
            Path f = dir.resolve(name + ".nbt").normalize();
            if (f.startsWith(dir) && Files.isRegularFile(f)) {
                if (Files.size(f) > dev.magyul.betteruiux.core.mcv.McvNbt.MAX_COMPRESSED) throw new IOException("too large");
                return Files.readAllBytes(f);
            }
        }
        try (InputStream in = ScriptBridge.class.getResourceAsStream("/assets/better_uiux/structures/" + name + ".nbt")) {
            return in == null ? null : in.readNBytes(dev.magyul.betteruiux.core.mcv.McvNbt.MAX_COMPRESSED + 1);
        }
    }

    /** config 의 [scripting.storage] 값을 읽어 저장소 한도/주기를 맞추고, 이 문서의 storage / globalStorage 를 연결한다. */
    private static void attachStorage(Attached handle, ScriptHost host, UiLocation loc) {
        Path base = configBaseDir;
        if (base == null) {
            host.setStorage(null, null);                                         // 설정 폴더를 모르면 메모리에만 둔다
            return;
        }
        long debounce = configNumber("scripting.storage.debounceMillis", 1000, 100, 60_000);
        long maxWait = configNumber("scripting.storage.maxWaitMillis", 5000, debounce, 600_000);
        int entries = (int) configNumber("scripting.storage.maxEntries", 10_000, 1, 1_000_000);
        long maxBytes = configNumber("scripting.storage.maxBytes", 5L * 1024 * 1024, 4096, dev.magyul.betteruiux.core.script.UidatFormat.MAX_FILE);
        long globalBytes = configNumber("scripting.storage.globalMaxBytes", 5L * 1024 * 1024, 4096, dev.magyul.betteruiux.core.script.UidatFormat.MAX_FILE);
        dev.magyul.betteruiux.core.script.StorageRegistry.configure(
                new dev.magyul.betteruiux.core.script.ScriptStorage.Limits(maxBytes, entries, debounce, maxWait),
                new dev.magyul.betteruiux.core.script.ScriptStorage.Limits(globalBytes, entries, debounce, maxWait));
        String server = serverKey();
        Path local = dev.magyul.betteruiux.core.script.StorageLocations.local(loc.source(), base, server);
        Path global = dev.magyul.betteruiux.core.script.StorageLocations.global(loc.source(), base, server);
        handle.localStore = local.toAbsolutePath().normalize();
        handle.globalStore = global.toAbsolutePath().normalize();
        host.setStorage(dev.magyul.betteruiux.core.script.StorageRegistry.local(local), dev.magyul.betteruiux.core.script.StorageRegistry.global(global));
        host.setWorldStorage(WorldStorage.storeFor(loc), false);
    }

    /** 월드에 들어가거나 나갔다(F12a): 열린 스크립트 문서에 새 월드 저장소를 넘기고 {@code storage} 이벤트로 알린다. 렌더 스레드에서. */
    static void worldChanged() {
        for (Attached a : LIVE) {
            ScriptHost h = a.host;
            if (h == null || a.closed || a.localStore == null) continue;   // 아직 준비 중이면 attachStorage 가 지금 월드를 읽는다
            h.setWorldStorage(WorldStorage.storeFor(a.loc), true);
        }
    }

    /** 서버 팩의 저장소({@code storage/server/...})를 지금 저장한다(저장 스레드에서). */
    public static void flushServerStorage() {
        Path base = configBaseDir;
        if (base == null) return;
        Path server = base.resolve("storage").resolve("server").toAbsolutePath().normalize();
        LOADER.execute(() -> dev.magyul.betteruiux.core.script.StorageRegistry.flush(p -> p.startsWith(server)));
    }

    private static final java.util.concurrent.atomic.AtomicBoolean SHUTDOWN_HOOK = new java.util.concurrent.atomic.AtomicBoolean();

    /** 게임이 꺼질 때 모든 스크립트 저장소를 저장한다(한 번만 등록). */
    static void installShutdownFlush() {
        if (!SHUTDOWN_HOOK.compareAndSet(false, true)) return;
        Runtime.getRuntime().addShutdownHook(new Thread(dev.magyul.betteruiux.core.script.StorageRegistry::flushAll, "better-uiux-storage-flush"));
    }

    /** 접속한 서버의 저장소 키(서버 목록에 적은 주소). 싱글플레이는 local. */
    static String serverKey() {
        Minecraft mc = Minecraft.getInstance();
        var server = mc.getCurrentServer();
        if (server == null || mc.isLocalServer() || server.ip == null) return "local";
        return dev.magyul.betteruiux.core.script.StorageLocations.serverKey(server.ip);
    }

    /** require() 가 읽는 팩 파일(팩 루트 기준 상대 경로). 스크립트 스레드에서 불린다. */
    private static String readModule(UiLocation loc, String rel) {
        if (dev.magyul.betteruiux.core.script.StorageRegistry.isStorageFile(rel)) return null;
        try {
            return loc.source().readText(rel).orElse(null);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** 문서 경로의 폴더 부분("screens/shop.uiml" → "screens"). */
    private static String folderOf(String path) {
        if (path == null) return "";
        int i = path.replace('\\', '/').lastIndexOf('/');
        return i < 0 ? "" : path.substring(0, i);
    }

    /** 플레이어 본인 권한으로 명령어를 실행한다(월드 안에 있을 때만). */
    private static void runCommand(String line) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.connection == null) return;
        mc.player.connection.sendCommand(line);
    }

    private static final java.util.regex.Pattern SCRIPT_SRC = java.util.regex.Pattern.compile("<script[^>]*\\ssrc\\s*=\\s*[\"']([^\"']+)[\"']");
    private static final java.util.regex.Pattern FUNCTION = java.util.regex.Pattern.compile("function\\s+([A-Za-z_$][A-Za-z0-9_$]*)\\s*\\(");

    /** 문서가 불러오는 스크립트들의 함수 이름을 {@code script:이름} 으로 모은다(에디터의 onClick/onChange 자동 완성용). */
    public static java.util.List<String> functionActions(String xml, UiLocation loc) {
        java.util.Set<String> out = new java.util.TreeSet<>();
        java.util.regex.Matcher m = SCRIPT_SRC.matcher(xml);
        while (m.find()) {
            String src = read(loc, m.group(1));
            if (src == null) continue;
            java.util.regex.Matcher f = FUNCTION.matcher(src);
            while (f.find()) if (!f.group(1).equals("onInit")) out.add("script:" + f.group(1));
        }
        return new java.util.ArrayList<>(out);
    }

    /**
     * 문서 위치를 기준으로 스크립트를 읽는다. 기존 폴더는 사용자 폴더 → 기본 제공 리소스 순서, UI 팩은 그 팩 안(상대 경로는 문서 기준).
     * 폴더/팩 밖으로 나가는 이름은 소스가 거부한다.
     */
    static String read(UiLocation loc, String name) {
        try {
            return loc.source().readScript(loc.path(), name).orElse(null);
        } catch (IOException e) {
            LOG.warn("[better-uiux] cannot read script {}: {}", name, e.toString());
            return null;
        }
    }
}
