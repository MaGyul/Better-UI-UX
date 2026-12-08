package dev.magyul.betteruiux.core.script;

import dev.magyul.betteruiux.core.diag.JsStack;
import dev.magyul.betteruiux.core.diag.SourcePos;
import dev.magyul.betteruiux.core.diag.UiDiagnostic;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.script.api.ModuleOrigin;
import dev.magyul.betteruiux.core.script.api.ModulePolicy;
import dev.magyul.betteruiux.core.script.api.ModuleSessions;
import dev.magyul.betteruiux.core.script.api.ScriptModules;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * 문서와 스크립트 런타임을 잇는다. 스크립트는 {@link ScriptDom} 을 직접 호출해 문서를 읽고 쓴다(검증은 ScriptDom 이 한다).
 * 호스트는 스크립트의 진입점(init, 인라인 핸들러, DOM 이벤트, 타이머, 프레임, mc-viewer 이벤트)을 <b>스크립트 스레드</b>에서 부르고,
 * 그동안 문서를 {@link UiDocument#setScriptBusy busy} 로 표시해 입력이 끼어들지 않게 한다(실행 완료 보장).
 *
 * 문서의 {@code onClick="script:fn"} / {@code onChange="script:fn"} 이 이 호스트로 연결된다.
 */
public final class ScriptHost {
    private final UiDocument doc;
    private final ScriptRuntime runtime;
    private final ScriptDom dom;
    private final Consumer<String> commandSink;
    private volatile boolean broken;
    private Consumer<String> logSink = line -> { };
    private Executor scriptThread = new Trampoline();    // 기본은 호출한 스레드에서 바로 실행(동기, 중첩 호출은 줄을 세운다)
    private ScheduledExecutorService scheduler;          // 타이머 깨우기(없으면 runTimers 를 직접 부른다)
    private Executor mainThread = Runnable::run;         // 렌더 스레드(명령 실행, 경고)
    private volatile boolean threaded;
    private final AtomicBoolean tickQueued = new AtomicBoolean(), frameQueued = new AtomicBoolean();
    private ScheduledFuture<?> wake;
    private volatile long wakeAt = -1;                   // 다음 타이머 시각(문서 시계 기준 ms, 없으면 -1)
    private volatile ModuleSessions modules;             // 내장 모듈 세션(require('uiux:...'))

    /**
     * @param commandSink 허용된 명령 한 줄(앞의 / 없이)을 실제로 실행하는 쪽(백엔드가 연결). 렌더 스레드에서 불린다. null 이면 명령은 모두 거부된다.
     */
    public ScriptHost(UiDocument doc, ScriptRuntime runtime, CommandPolicy policy, Consumer<String> commandSink) {
        this.doc = doc;
        this.runtime = runtime;
        this.commandSink = commandSink;
        this.dom = new ScriptDom(doc, policy, commandSink == null ? null : line -> mainThread.execute(() -> commandSink.accept(line)));
        runtime.setDom(dom);
        runtime.setConsole(this::console);
        dom.setErrorSink(this::uncaught);
        doc.setScriptDispatcher(this::dispatch);
        doc.setFrameListener(this::frame);
        doc.setScriptEvents(new Events());
        dom.setEventHooks(() -> mainThread.execute(doc::pumpDefaults), el -> mainThread.execute(() -> doc.activate(el)));
        runtime.setMutations(this::takeMutations, on -> observing = on);
        setModules(ScriptModules.global(), ModulePolicy.allowAll(), ModuleOrigin.LOCAL);
        doc.setMutationListener(new UiDocument.MutationListener() {
            @Override public void attribute(dev.magyul.betteruiux.core.xml.UiNode n, String name, String oldValue) {
                if (observing) record(new Object[] {"attributes", dom.handle(n), name, oldValue, new int[0], new int[0]});
            }

            @Override public void childList(dev.magyul.betteruiux.core.xml.UiNode parent, dev.magyul.betteruiux.core.xml.UiNode added,
                                            dev.magyul.betteruiux.core.xml.UiNode removed) {
                if (!observing) return;
                record(new Object[] {"childList", dom.handle(parent), null, null,
                                     added == null ? new int[0] : new int[] {dom.handle(added)},
                                     removed == null ? new int[0] : new int[] {dom.handle(removed)}});
            }

            @Override public void characterData(dev.magyul.betteruiux.core.xml.UiNode text, String oldValue) {
                if (observing) record(new Object[] {"characterData", dom.handle(text), null, oldValue, new int[0], new int[0]});
            }
        });
    }

    private volatile boolean observing;
    private final List<Object[]> mutationBuffer = new java.util.ArrayList<>();
    private final AtomicBoolean mutationsQueued = new AtomicBoolean();

    private void record(Object[] r) {
        if (broken) return;                                      // 닫힌 뒤(실행기도 닫혔을 수 있다): 위젯·서버 동기화의 변경이 그 스레드에서 던지지 않게(code-issues 8.1-11)
        synchronized (mutationBuffer) {
            if (mutationBuffer.size() < 10_000) mutationBuffer.add(r);
        }
        // 스크립트 작업 밖(위젯, 서버 동기화)에서 생긴 변경은 스크립트를 깨워 전달한다. 작업 안의 변경은 작업이 끝날 때 넘어간다.
        if (!doc.scriptBusy() && mutationsQueued.compareAndSet(false, true)) {
            try {
                scriptThread.execute(() -> {
                    mutationsQueued.set(false);
                    invoke("mutations");
                });
            } catch (java.util.concurrent.RejectedExecutionException e) {
                // 다른 스레드에서 막 닫혔다(위의 검사와 실행기 종료 사이): 버린다
            }
        }
    }

    private List<Object[]> takeMutations() {
        synchronized (mutationBuffer) {
            List<Object[]> out = new java.util.ArrayList<>(mutationBuffer);
            mutationBuffer.clear();
            return out;
        }
    }

    /** 문서 → 스크립트 DOM 이벤트. 렌더 스레드에서 불린다. */
    private final class Events implements UiDocument.ScriptEvents {
        @Override public boolean wants(String type, dev.magyul.betteruiux.core.xml.UiNode target) { return !broken && dom.wants(type, target); }

        @Override public boolean wantsOnElement(String type, dev.magyul.betteruiux.core.xml.UiNode target) { return !broken && dom.wantsOnElement(type, target); }

        @Override public boolean holds(String type, dev.magyul.betteruiux.core.xml.UiNode target) { return !broken && dom.holds(type, target); }

        @Override public int reserve() { return dom.reserve(); }

        @Override public void dispatch(String type, dev.magyul.betteruiux.core.xml.UiNode target, Map<String, Object> fields, int eventId) {
            int[] path = dom.path(target);
            if (eventId == 0 && "pointermove".equals(type)) {        // 자주 오는 이동은 밀리면 가장 최근 것만 보낸다
                Object[] fresh = {type, 0, path, fields};
                if (latestMove.getAndSet(fresh) != null) return;
                scriptThread.execute(() -> {
                    Object[] e = latestMove.getAndSet(null);
                    if (e != null && !broken) invoke("event", e);
                });
                return;
            }
            send("event", type, eventId, path, fields);
        }

        @Override public int resolve(int eventId, boolean expired) { return dom.resolve(eventId, expired); }

        @Override public boolean ready() { return initialized || broken; }
    }

    /** init(최상위 코드)이 끝났는가(재생 이벤트를 그때까지 문서가 모아 둔다). */
    private volatile boolean initialized;

    private final java.util.concurrent.atomic.AtomicReference<Object[]> latestMove = new java.util.concurrent.atomic.AtomicReference<>();

    private final List<Runnable> storageSubscriptions = new java.util.ArrayList<>();

    /**
     * 영구 저장소를 연결한다. 다른 문서(같은 저장소)가 바꾸면 이 문서의 window 에 {@code storage} 이벤트가 간다.
     * 스크립트를 불러오기 전에 부를 것.
     */
    public void setStorage(ScriptStorage local, ScriptStorage global) {
        runtime.setStorage(local, global);
        Object me = runtime.storageOrigin();
        for (int area = 0; area < 2; area++) {
            ScriptStorage st = area == 0 ? local : global;
            if (st == null) continue;
            int a = area;
            storageSubscriptions.add(st.addListener((storage, key, oldValue, newValue, origin) -> {
                if (origin == me || broken) return;
                send("storage", a, key, encode(oldValue), encode(newValue));
            }));
            String w = st.takeLoadWarning();
            if (w != null) doc.warn(w);
        }
    }

    private Runnable worldSubscription;
    private ScriptStorage worldStore;

    /**
     * 월드 저장소를 연결하거나 바꾼다(F12a). 같은 저장소면 아무 일도 하지 않는다. {@code announce} 면 바뀐 것을 window 의 {@code storage}
     * 이벤트({@code key === null}, 통째로 바뀜)로 알린다: 월드를 넘어 살아 있는 문서(HUD)가 값을 다시 읽게.
     */
    public synchronized void setWorldStorage(ScriptStorage world, boolean announce) {
        if (world == worldStore) return;
        worldStore = world;
        Runnable old = worldSubscription;
        worldSubscription = null;
        if (old != null) old.run();
        runtime.setWorldStorage(world);
        if (world != null) {
            Object me = runtime.storageOrigin();
            worldSubscription = world.addListener((storage, key, oldValue, newValue, origin) -> {
                if (origin == me || broken) return;
                send("storage", 2, key, encode(oldValue), encode(newValue));
            });
            String w = world.takeLoadWarning();
            if (w != null) doc.warn(w);
        }
        if (announce && !broken) send("storage", 2, null, null, null);
    }

    /** 저장소 값 → [태그, 값](없으면 null). 태그: u n b d s i. */
    static List<Object> encode(Object v) {
        if (v == null) return null;
        if (v == ScriptStorage.UNDEFINED) return java.util.Arrays.asList("u", null);
        if (v == ScriptStorage.NULL) return java.util.Arrays.asList("n", null);
        if (v instanceof Boolean) return List.of("b", v);
        if (v instanceof Double) return List.of("d", v);
        if (v instanceof java.math.BigInteger) return List.of("i", v.toString());
        return List.of("s", v);
    }

    public ScriptDom dom() { return dom; }

    /**
     * 내장 모듈을 어디서 찾고 무엇을 허용할지 정한다(기본: 전역 레지스트리, 모두 허용, 로컬 팩). 스크립트를 불러오기 전에 부를 것.
     * 이미 연 세션은 닫힌다.
     */
    public void setModules(ScriptModules registry, ModulePolicy policy, ModuleOrigin origin) {
        ModuleSessions old = modules;
        if (old != null) old.close();
        ModuleSessions m = new ModuleSessions(registry, policy, origin, new ModuleSessions.Hooks() {
            @Override public void emit(String module, String event, Object payload) { send("apiEvent", module, event, payload); }

            @Override public Executor renderThread() { return threaded ? mainThread : null; }

            @Override public void log(String line) { logSink.accept(line); }

            @Override public UiDocument document() { return doc; }

            @Override public void admitCommand(String line) { dom.admitCommand(line); }      // 스크립트 명령과 같은 정책·창

            @Override public void admitChat(String text) { dom.admitChat(text); }
        });
        this.modules = m;
        runtime.setModuleHost(m);
    }

    /** 이 문서의 내장 모듈 세션들. */
    public ModuleSessions modules() { return modules; }

    /**
     * 스레드를 쓰지 않을 때의 실행기: 바로 실행하되, 실행 중에 들어온 일(스크립트가 부른 click 의 기본 동작이 다시 스크립트를 부르는 경우)은
     * 지금 일이 끝난 뒤에 차례로 실행한다(스크립트 호출이 겹치지 않는다).
     */
    private static final class Trampoline implements Executor {
        private final java.util.ArrayDeque<Runnable> queue = new java.util.ArrayDeque<>();
        private boolean running;

        @Override
        public void execute(Runnable r) {
            queue.add(r);
            if (running) return;
            running = true;
            try {
                for (Runnable next; (next = queue.poll()) != null; ) next.run();
            } finally {
                running = false;
            }
        }
    }

    /**
     * 스크립트를 전용 스레드에서 돌린다: 스크립트 호출은 {@code script} 실행기로 가고, 명령 실행·경고는 {@code main}(렌더 스레드)으로 간다.
     * {@code script} 가 {@link ScheduledExecutorService} 이면 타이머도 그 스레드에서 깨운다.
     * 설정하지 않으면 모두 호출한 스레드에서 동기로 실행되고, 타이머는 {@link #runTimers()} 로 직접 돌린다(테스트용).
     */
    public void setThreading(Executor script, Executor main) {
        this.threaded = script != null;
        this.scriptThread = script == null ? new Trampoline() : script;
        this.scheduler = script instanceof ScheduledExecutorService s ? s : null;
        this.mainThread = main == null ? Runnable::run : main;
        dom.setRenderThread(script == null ? null : this.mainThread);
    }

    public void setLogSink(Consumer<String> sink) { this.logSink = sink == null ? line -> { } : sink; }

    private void console(String level, String line) {
        logSink.accept(line);
        if ("warn".equals(level) || "error".equals(level)) {
            String msg = line.length() > ScriptDom.MAX_STRING ? line.substring(0, ScriptDom.MAX_STRING) : line;
            // console.warn/error 는 경고(차단하지 않음): 런타임에서 둘 다 같은 stderr 로 와 구분할 수 없고, 잡히지 않은 오류만 오류 화면을 연다(Vite 와 같다)
            UiDiagnostic d = UiDiagnostic.warning(UiDiagnostic.Kind.SCRIPT, msg);
            mainThread.execute(() -> doc.report(d));
        }
    }

    /** 불러온 스크립트: 오류 위치를 사람이 보는 파일·줄로 옮기고 코드 프레임을 뽑는 데 쓴다. */
    private record ScriptSource(String display, int lineOffset, String frameText) {}

    /** 런타임에 준 소스 이름 → 소스. 스크립트 스레드와 렌더 스레드가 함께 본다. */
    private final Map<String, ScriptSource> scriptSources = new java.util.concurrent.ConcurrentHashMap<>();

    /** 잡히지 않은 스크립트 오류(이벤트 핸들러, 타이머, Promise 등): 로그에 남기고 오류로 보고한다. */
    private void uncaught(String text) {
        for (String l : text.split("\r?\n")) logSink.accept(l);
        StringBuilder head = new StringBuilder();
        for (String l : text.split("\r?\n")) {
            if (l.trim().startsWith("at ")) break;
            if (!head.isEmpty()) head.append('\n');
            head.append(l);
        }
        JsStack.Parsed st = JsStack.parse(text);
        UiDiagnostic d = locate(UiDiagnostic.error(UiDiagnostic.Kind.SCRIPT, head.toString()).withStack(st.frames()), st.top());
        mainThread.execute(() -> doc.report(d));
    }

    /** 스크립트 예외 → 오류(위치·스택·코드 프레임). */
    private UiDiagnostic scriptError(String message, ScriptRuntime.ScriptException e) {
        SourcePos at = e.pos();
        if (at == null || JsStack.internal(at.file())) {                    // 런타임 안쪽에서 났으면 스택에서 사용자 위치를 찾는다
            SourcePos fromStack = null;
            for (String f : e.scriptStack()) {
                SourcePos p = JsStack.location(f);
                if (p != null && !JsStack.internal(p.file())) {
                    fromStack = p;
                    break;
                }
            }
            if (fromStack != null || at == null) at = fromStack;
        }
        return locate(UiDiagnostic.error(UiDiagnostic.Kind.SCRIPT, message).withStack(e.scriptStack()), at);
    }

    private UiDiagnostic locate(UiDiagnostic d, SourcePos p) {
        if (p == null) return d;
        ScriptSource src = scriptSources.get(p.file());
        if (src == null) return d.at(p);
        int col = p.line() == 1 && src.lineOffset() > 0 ? 0 : p.column();    // <script> 과 같은 줄이면 열은 정확하지 않다
        return d.at(new SourcePos(src.display(), p.line() + src.lineOffset(), col)).withFrameFrom(src.frameText());
    }

    /** 문서의 {@code <script src="..."/>} 와 본문 스크립트를 모두 불러온다. @param loader 이름 → 소스(없으면 null) */
    public void loadScripts(Function<String, String> loader) {
        loadScripts((node, name) -> loader.apply(name));
    }

    /**
     * 위치 {@code at} 에서 읽은 문서의 스크립트를 불러온다. {@code <script src>} 는 그 위치의 소스 규칙으로 읽고, UI 팩 조각에서 온 요소의
     * 절대 참조는 그 조각의 팩에서도 찾는다({@link dev.magyul.betteruiux.core.doc.source.PackAssets#readScript}).
     *
     * @param onError 읽다가 난 입출력 오류(이름, 오류): 그 스크립트는 없는 것으로 친다
     */
    public void loadScripts(dev.magyul.betteruiux.core.doc.source.UiLocation at, java.util.function.BiConsumer<String, java.io.IOException> onError) {
        loadScripts((node, name) -> {
            try {
                return dev.magyul.betteruiux.core.doc.source.PackAssets.readScript(node, at, name).orElse(null);
            } catch (java.io.IOException e) {
                onError.accept(name, e);
                return null;
            }
        });
    }

    /** @param loader (요소, 이름) → 소스(없으면 null) */
    private void loadScripts(java.util.function.BiFunction<dev.magyul.betteruiux.core.xml.UiNode, String, String> loader) {
        List<UiElement> scripts = doc.queryAll("script");
        int inlineCount = 0;
        for (UiElement el : scripts) {
            String src = el.attr("src");
            String text;
            String name;
            if (src != null && !src.isBlank()) {
                name = src.trim();
                text = loader.apply(el.node(), name);
                if (text == null) {
                    doc.report(UiDiagnostic.error(UiDiagnostic.Kind.SCRIPT, I18n.tr("better_uiux.script.not_found", name))
                            .at(SourcePos.of(el.node().sourceFile() != null ? el.node().sourceFile() : doc.sourcePath(), el.node().sourceLine()))
                            .withFrameFrom(el.node().sourceFile() == null ? doc.sourceText() : null));
                    continue;
                }
            } else {
                text = el.node().text();
                if (text == null || text.isBlank()) continue;
                inlineCount++;
                name = inlineCount == 1 ? "inline-script.js" : "inline-script-" + inlineCount + ".js";   // 스택의 "file:line:col" 로 읽히는 이름
            }
            if (text == null || text.isBlank()) continue;
            boolean inlineScript = src == null || src.isBlank();
            boolean fromInclude = el.node().sourceFile() != null;
            scriptSources.put(name, inlineScript
                    ? new ScriptSource(fromInclude ? el.node().sourceFile() : doc.sourcePath().isEmpty() ? name : doc.sourcePath(),
                                       Math.max(0, el.node().sourceLine() - 1), fromInclude ? null : doc.sourceText())
                    : new ScriptSource(name, 0, text));
            String n = name, t = text;
            boolean inline = src == null || src.isBlank();
            scriptThread.execute(() -> {
                doc.setScriptBusy(true);
                dom.beginTask();
                try {
                    if (inline) runtime.load(n, t);
                    else runtime.loadFile(n, t);                     // require('./x') 는 이 파일의 폴더 기준
                } catch (ScriptRuntime.ScriptException e) {
                    broken = true;
                    for (String l : String.valueOf(e.getMessage()).split("\r?\n")) logSink.accept(l);
                    UiDiagnostic d = scriptError(inline ? I18n.tr("better_uiux.script.inline_load_failed", e.getMessage()) : I18n.tr("better_uiux.script.load_failed", n, e.getMessage()), e);
                    mainThread.execute(() -> doc.report(d));
                } finally {
                    doc.setScriptBusy(false);
                }
            });
        }
    }

    /** 스크립트에 {@code init} 을 보낸다(문서가 열린 직후 한 번): {@code onInit()} 과 window 의 {@code load} 이벤트. */
    public void init() {
        if (broken) return;
        scriptThread.execute(() -> {
            invoke("init");
            initialized = true;
            mainThread.execute(doc::flushMediaEvents);                // init 전에 난 재생 이벤트(loadedmetadata, canplay ...)를 이제 보낸다
        });
    }

    /** {@code script:fn} 액션이 눌렸을 때 문서가 부른다(렌더 스레드). */
    void dispatch(UiElement source, String fn) {
        if (!validName(fn)) {
            doc.warn(I18n.tr("better_uiux.script.bad_function_name", fn));
            return;
        }
        int uid = dom.path(source.node())[0];                     // 핸들로 등록한다
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("type", "action");
        send("inline", fn, uid, event);
    }

    private static boolean validName(String fn) { return fn != null && fn.matches("[A-Za-z_$][A-Za-z0-9_$]{0,63}"); }

    /**
     * 위젯(mc-viewer 등)이 스크립트 함수를 직접 부른다: {@code fn(event)}. 함수가 없으면 아무 일도 없다.
     * {@code event} 는 원시값/문자열/Map/List 로만 이루어져야 한다.
     */
    public void callFunction(String fn, Map<String, Object> event) {
        if (broken || !validName(fn)) return;
        send("mcvCall", fn, event == null ? Map.of() : event);
    }

    private final Map<String, Map<String, Object>> latestCalls = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * {@link #callFunction} 과 같지만, 같은 함수의 호출이 아직 실행되지 않고 기다리는 중이면 <b>새로 쌓지 않고 그 호출의 이벤트를 바꿔치기</b>한다
     * (포인터 이동·휠처럼 자주 오는 신호). {@code sumKeys} 의 숫자 필드(movementX, deltaY ...)는 버려진 이벤트의 값을 더해 넘긴다.
     */
    public void callLatest(String fn, Map<String, Object> event, String... sumKeys) {
        if (broken || !validName(fn)) return;
        Map<String, Object> fresh = new LinkedHashMap<>(event == null ? Map.of() : event);
        boolean[] queued = {false};
        latestCalls.compute(fn, (k, old) -> {
            if (old == null) return fresh;
            queued[0] = true;
            for (String key : sumKeys) {
                if (old.get(key) instanceof Number a && fresh.get(key) instanceof Number b) fresh.put(key, a.doubleValue() + b.doubleValue());
            }
            return fresh;
        });
        if (queued[0]) return;
        scriptThread.execute(() -> {
            Map<String, Object> e = latestCalls.remove(fn);
            if (e == null || broken) return;
            invoke("mcvCall", fn, e);
        });
    }

    /** 월드 틱 같은 주기적 신호를 {@code onTick(tick, world)} 로 보낸다. 스크립트가 아직 이전 틱을 처리 중이면 이번 틱은 버린다. */
    public void tick(long tick) { tick(tick, 0); }

    public void tick(long tick, int world) {
        if (broken || !tickQueued.compareAndSet(false, true)) return;
        scriptThread.execute(() -> {
            try {
                invoke("tick", (double) tick, world);
            } finally {
                tickQueued.set(false);
            }
        });
    }

    /** 렌더 스레드가 그릴 때마다 부른다: 스크립트가 requestAnimationFrame 을 기다리면 프레임 콜백을 돌린다. */
    private void frame() {
        if (broken || !dom.wantsFrame() || !frameQueued.compareAndSet(false, true)) return;
        double now = doc.clock().nowMillis();
        scriptThread.execute(() -> {
            try {
                invoke("frame", now);
            } finally {
                frameQueued.set(false);
            }
        });
    }

    /** 기한이 된 타이머를 돌린다(스레드를 쓰지 않을 때 테스트가 직접 부른다). */
    public void runTimers() { if (!broken) scriptThread.execute(() -> invoke("timers")); }

    /** 다음 타이머 시각(문서 시계 ms, 없으면 -1). */
    public long nextTimerAt() { return wakeAt; }

    private void send(String entry, Object... args) {
        if (broken) return;
        scriptThread.execute(() -> invoke(entry, args));
    }

    /**
     * 편집기 브리지의 eval(docs/editor-code-plan.md C3c, 설정 {@code [editor] bridgeEval} 이 켜져 있을 때만 불린다).
     * 이 문서의 스크립트 샌드박스(같은 전역·같은 제한) 안에서 스크립트 스레드로 돌린다. 먼저 식으로 보고 결과를 {@code console.log("⇐ …")} 로 내고,
     * 식이 아니면(문법 오류) 프로그램으로 한 번 더 돌린다. 오류는 {@code console.error} 로 — 결과와 오류 모두 콘솔 받이(브리지 출력 창)로 간다.
     */
    public void evalForBridge(String code) {
        if (broken || code == null || code.isBlank()) return;
        String expr = "(function () { const __uiuxR = (\n" + code + "\n);"
                + " let __s; try { __s = typeof __uiuxR === 'string' ? __uiuxR : JSON.stringify(__uiuxR); } catch (e) { __s = String(__uiuxR); }"
                + " console.log('⇐ ' + (__s === undefined ? String(__uiuxR) : __s)); })();";
        scriptThread.execute(() -> {
            doc.setScriptBusy(true);
            dom.beginTask();
            try {
                try {
                    runtime.load("bridge-eval.js", expr);
                } catch (ScriptRuntime.ScriptException e) {
                    if (!String.valueOf(e.getMessage()).contains("SyntaxError")) throw e;   // 실행 중 오류는 다시 돌리지 않는다(부작용이 두 번 생긴다)
                    runtime.load("bridge-eval.js", code);
                }
            } catch (ScriptRuntime.ScriptException | RuntimeException e) {
                console("error", "⇐ " + e.getMessage());
            } finally {
                doc.setScriptBusy(false);
            }
        });
    }

    /** 스크립트 스레드에서: 진입점을 부르고, 다음 타이머를 예약한다. */
    private void invoke(String entry, Object... args) {
        if (broken) return;
        Object next;
        doc.setScriptBusy(true);
        dom.beginTask();
        try {
            next = runtime.invoke(entry, args);
        } catch (ScriptRuntime.ScriptException e) {
            UiDiagnostic d = scriptError(I18n.tr("better_uiux.script.error", e.getMessage()), e);
            mainThread.execute(() -> doc.report(d));
            next = null;
        } catch (RuntimeException e) {
            UiDiagnostic d = UiDiagnostic.error(UiDiagnostic.Kind.SCRIPT, I18n.tr("better_uiux.script.call_failed", e)).withStack(UiDiagnostic.javaStack(e, 16));
            mainThread.execute(() -> doc.report(d));
            next = null;
        } finally {
            doc.setScriptBusy(false);
        }
        scheduleWake(next instanceof Number n ? n.doubleValue() : -1);
    }

    private synchronized void scheduleWake(double delay) {
        if (delay < 0) {
            wakeAt = -1;
            return;
        }
        long at = doc.clock().nowMillis() + (long) Math.ceil(delay);
        if (wake != null && !wake.isDone() && wakeAt >= 0 && wakeAt <= at) return;   // 더 이른 깨우기가 이미 있다
        if (wake != null) wake.cancel(false);
        wakeAt = at;
        if (scheduler != null && !broken) {
            wake = scheduler.schedule(() -> {
                synchronized (this) {                                    // 지금 도는 깨우기는 끝난 것으로 친다(안에서 다음 깨우기를 다시 건다)
                    wake = null;
                    wakeAt = -1;
                }
                invoke("timers");
            }, Math.max(0, (long) Math.ceil(delay)), TimeUnit.MILLISECONDS);
        }
    }

    /**
     * 런타임을 닫는다. 스크립트가 실행 중이면 닫는 쪽이 기다리게 되므로, 스레드를 나눠 쓰는 중에는 렌더 스레드를 막지 않도록
     * 별도 데몬 스레드에서 닫는다(실행 중인 호출은 워치독 시간 안에 끝난다).
     */
    public void close() {
        broken = true;
        synchronized (this) {
            if (wake != null) wake.cancel(false);
        }
        doc.setFrameListener(null);
        doc.setScriptEvents(null);
        doc.setMutationListener(null);                           // 실행기를 닫기 전에(ScriptBridge.Attached.close 는 이 뒤에 닫는다)
        observing = false;
        storageSubscriptions.forEach(Runnable::run);
        Runnable world;
        synchronized (this) {
            world = worldSubscription;
            worldSubscription = null;
        }
        if (world != null) world.run();
        ModuleSessions m = modules;
        if (m != null) m.close();
        if (!threaded) {
            runtime.close();
            return;
        }
        Thread t = new Thread(runtime::close, "better-uiux-script-closer");
        t.setDaemon(true);
        t.start();
    }
}
