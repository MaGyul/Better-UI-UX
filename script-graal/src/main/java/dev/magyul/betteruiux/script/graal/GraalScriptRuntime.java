package dev.magyul.betteruiux.script.graal;

import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.script.ScriptDom;
import dev.magyul.betteruiux.core.script.ScriptRuntime;
import dev.magyul.betteruiux.core.script.ScriptStorage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Function;
import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.Engine;
import org.graalvm.polyglot.EnvironmentAccess;
import org.graalvm.polyglot.HostAccess;
import org.graalvm.polyglot.PolyglotAccess;
import org.graalvm.polyglot.PolyglotException;
import org.graalvm.polyglot.ResourceLimits;
import org.graalvm.polyglot.Source;
import org.graalvm.polyglot.Value;
import org.graalvm.polyglot.io.IOAccess;
import org.graalvm.polyglot.proxy.ProxyArray;
import org.graalvm.polyglot.proxy.ProxyObject;

/**
 * GraalJS 로 구현한 {@link ScriptRuntime}. 스크립트는 샌드박스 안에서만 돈다:
 * 호스트(Java) 클래스 조회 없음, {@link HostAccess.Export} 가 붙은 다리 메서드만 보임, 디스크/네트워크/프로세스/환경 변수 없음,
 * 파일 읽기는 팩 전용 읽기 전용 파일 시스템({@link PackFileSystem}, {@code require()} 용)뿐, 문장 수와 시간 상한, {@code eval} 금지.
 *
 * <p>문서 API 는 {@link GraalDomBridge} 를 직접 부른다(JSON 없음). 부트스트랩 JS 는 리소스 {@code dom/*.js} 에 있다.
 *
 * <p><b>알려진 한계</b>: GraalVM Community 는 힙 메모리 상한(maxHeapMemory)을 지원하지 않는다. 문자열 길이는 제한하지만,
 * 악의적으로 거대한 배열을 만드는 스크립트는 메모리를 많이 쓸 수 있다. 신뢰할 수 없는 스크립트는 허용하지 말 것.
 */
public final class GraalScriptRuntime implements ScriptRuntime {
    /** 한 번의 호출/로드에서 실행할 수 있는 문장 수. */
    public static final long STATEMENT_LIMIT = 500_000;
    /** 한 번의 호출/로드의 최대 실행 시간. */
    public static final Duration TIME_LIMIT = Duration.ofMillis(300);
    private static final int STRING_LIMIT = 1_000_000;
    /** 호출 하나에서 콘솔로 보낼 수 있는 줄 수와 줄 길이. */
    static final int MAX_CONSOLE_LINES = 500, MAX_CONSOLE_LINE = 4096;
    /** 부트스트랩 파일(순서대로 실행된다). */
    private static final String[] BOOT = {"00-prelude.js", "10-events.js", "15-require.js", "20-timers.js", "30-dom.js", "40-storage.js",
                                          "50-worker.js", "60-mcv.js", "90-entry.js"};
    /** 팩 모듈과 모듈 래퍼를 감싸는 머리/꼬리(머리는 첫 줄에 붙여 줄 번호가 그대로다). */
    private static final String MODULE_HEAD = "(function (exports, require, module, __filename, __dirname) {",
                                WRAPPER_HEAD = "(function (exports, require, module, host) {", MODULE_TAIL = "\n})";
    private static final List<Source> BOOT_SOURCES = loadBoot();

    private static final ScheduledExecutorService WATCHDOG = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "better-uiux-script-watchdog");
        t.setDaemon(true);
        return t;
    });

    private static List<Source> loadBoot() {
        List<Source> out = new ArrayList<>();
        for (String f : BOOT) {
            try (InputStream in = GraalScriptRuntime.class.getResourceAsStream("dom/" + f)) {
                if (in == null) throw new IllegalStateException("missing bootstrap " + f);
                out.add(Source.newBuilder("js", new String(in.readAllBytes(), StandardCharsets.UTF_8), "uiux:" + f).buildLiteral());
            } catch (IOException e) {
                throw new IllegalStateException("cannot read bootstrap " + f, e);
            }
        }
        return List.copyOf(out);
    }

    /** 스크립트에 보이는 호스트 멤버: @Export 다리 메서드 + 예외의 메시지/DOM 이름(스크립트가 DOMException 으로 바꾼다). */
    private static final HostAccess ACCESS = buildAccess();

    private static HostAccess buildAccess() {
        try {
            return HostAccess.newBuilder()
                    .allowAccessAnnotatedBy(HostAccess.Export.class)
                    .allowAccess(Throwable.class.getMethod("getMessage"))
                    .allowAccess(ScriptDom.DomError.class.getMethod("domName"))
                    .build();
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 감시 타이머 스레드도 읽는다(다시 만들기 중에 새 컨텍스트를 끊어야 한다). */
    private volatile Context context;
    private Value entry;
    private boolean closed, needsRebuild;
    /** {@code init} 진입점을 한 번 돌렸다(한도에 걸리지 않고). 다시 만들 때 소스 뒤에 init 도 다시 돌려 새로 연 것과 같은 상태로 만든다. */
    private boolean initRan;
    /** 불러온 스크립트 소스(이름, 내용). 한도로 컨텍스트가 닫히면 이것으로 새 컨텍스트를 만든다(스크립트 상태는 초기화). */
    private final List<String[]> sources = new ArrayList<>();
    private final GraalDomBridge bridge = new GraalDomBridge();
    private final PackFileSystem packFs = new PackFileSystem();
    /** 지금 컨텍스트에서 컴파일한 모듈 래퍼(이름 → 함수). 컨텍스트를 새로 만들면 비운다. */
    private final Map<String, Value> wrappers = new java.util.HashMap<>();
    private String moduleCwd = "";
    private volatile BiConsumer<String, String> console = (level, line) -> { };
    private final ConsoleStream out = new ConsoleStream("log"), err = new ConsoleStream("error");
    private int consoleLines;

    private static Engine engine;

    /**
     * 모든 런타임이 하나의 엔진을 나눠 쓴다: 엔진(언어 초기화, 파싱 캐시)은 처음 한 번만 비싸고, 컨텍스트는 엔진 위에서 금방 만들어진다.
     * 컨텍스트끼리는 전역 상태를 공유하지 않는다.
     */
    private static synchronized Engine sharedEngine() {
        if (engine == null) {
            ClassLoader old = Thread.currentThread().getContextClassLoader();
            Thread.currentThread().setContextClassLoader(GraalScriptRuntime.class.getClassLoader());
            try {
                engine = Engine.newBuilder("js")
                        .allowExperimentalOptions(true)
                        .option("engine.WarnInterpreterOnly", "false")
                        .build();
            } finally {
                Thread.currentThread().setContextClassLoader(old);
            }
        }
        return engine;
    }

    /**
     * 게임이 켜질 때 백그라운드에서 불러 둔다: 엔진과 JS 언어를 미리 초기화해서, 처음 스크립트 화면을 열 때 기다리지 않게 한다.
     * 실패해도 조용히 넘어가고 실제로 쓸 때 다시 시도한다.
     */
    public static void prewarm() {
        try {
            GraalScriptRuntime rt = new GraalScriptRuntime();
            try {
                rt.load("prewarm", "function __warm() { return 1; }");
                rt.invoke("call", "__warm");
            } catch (ScriptException ignored) {
                // 예열이 목적이라 결과는 상관없다
            } finally {
                rt.close();
            }
        } catch (RuntimeException | LinkageError ignored) {
            // 실제 사용할 때 다시 시도된다
        }
    }

    private final long statementLimit;
    private final Duration timeLimit;
    private volatile Runnable mcvBegin;

    public GraalScriptRuntime() {
        this(STATEMENT_LIMIT, TIME_LIMIT);
    }

    /** mc-viewer 처럼 무거운 스크립트를 위해 한도를 직접 정한다(워치독 상한은 그대로 적용된다). */
    public GraalScriptRuntime(long statementLimit, Duration timeLimit) {
        this.statementLimit = statementLimit;
        this.timeLimit = timeLimit;
        bridge.setCompiler(new Compiler());
        withLoader(this::create);
    }

    /** 생성자가 받는 한도 인자(리플렉션용): (long 문장 수, long 밀리초). */
    public GraalScriptRuntime(long statementLimit, long timeLimitMillis) {
        this(statementLimit, Duration.ofMillis(timeLimitMillis));
    }

    @Override
    public void setMcv(Function<Map<String, Object>, Object> call, Runnable beginCall) {
        bridge.setMcv(call);
        this.mcvBegin = beginCall;
    }

    @Override
    public void setDom(ScriptDom dom) { bridge.setDom(dom); }

    @Override
    public void setModuleHost(dev.magyul.betteruiux.core.script.api.ModuleHost host) { bridge.setModuleHost(host); }

    /** 직접 만든 require 로더가 쓰는 컴파일러. 스크립트 스레드에서(호출 중에) 불린다. */
    private final class Compiler implements GraalDomBridge.ModuleCompiler {
        @Override
        public Object[] module(String rel) {
            String text;
            try {
                text = packFs.source(rel);
            } catch (IOException e) {
                throw new ScriptDom.DomError("QuotaExceededError", String.valueOf(e.getMessage()));
            }
            if (text == null) return null;
            if (rel.toLowerCase(java.util.Locale.ROOT).endsWith(".json")) return new Object[] {"json", text};
            if (text.startsWith("#!")) text = "//" + text.substring(2);
            Value fn = context.eval(Source.newBuilder("js", MODULE_HEAD + text + MODULE_TAIL, "/" + rel).buildLiteral());
            return new Object[] {"js", fn};
        }

        @Override
        public Value wrapper(String name, String source) {
            Value fn = wrappers.get(name);
            if (fn == null) {
                fn = context.eval(Source.newBuilder("js", WRAPPER_HEAD + source + MODULE_TAIL, name + ".js").buildLiteral());
                wrappers.put(name, fn);
            }
            return fn;
        }

        @Override
        public String cwd() { return moduleCwd; }

        @Override
        public String scriptDir(String fileName) { return GraalScriptRuntime.this.scriptDir(fileName); }
    }

    @Override
    public void setMaxWorkers(int max) { bridge.setMaxWorkers(max); }

    @Override
    public void setConsole(BiConsumer<String, String> c) { this.console = c == null ? (level, line) -> { } : c; }

    @Override
    public void setStorage(ScriptStorage local, ScriptStorage global) { bridge.setStorage(local, global); }

    @Override
    public Object storageOrigin() { return bridge.origin; }

    @Override
    public void setMutations(java.util.function.Supplier<List<Object[]>> source, java.util.function.Consumer<Boolean> onOff) {
        bridge.setMutationSource(source, onOff);
    }

    @Override
    public synchronized void setModules(Function<String, String> reader, String cwd) {
        packFs.setReader(reader);
        String c = cwd == null ? "" : cwd.replace('\\', '/');
        while (c.startsWith("/")) c = c.substring(1);
        if (c.contains("..")) c = "";
        if (!c.equals(moduleCwd)) {
            moduleCwd = c;
            needsRebuild = true;                                          // cwd 는 컨텍스트 옵션이다
        }
    }

    /**
     * Truffle 은 언어/구현을 컨텍스트 클래스로더에서 서비스로 찾는다. 모드 로더(Fabric Knot 등) 환경에서는 이 jar 가
     * 스레드의 기본 클래스로더에게 보이지 않으므로, 우리 클래스를 읽은 로더로 잠시 바꿔 놓고 실행한다.
     */
    private static void withLoader(Runnable r) {
        Thread t = Thread.currentThread();
        ClassLoader old = t.getContextClassLoader();
        t.setContextClassLoader(GraalScriptRuntime.class.getClassLoader());
        try {
            r.run();
        } finally {
            t.setContextClassLoader(old);
        }
    }

    private void create() {
        ResourceLimits limits = ResourceLimits.newBuilder().statementLimit(statementLimit, null).build();
        Path cwd = PackFileSystem.root().resolve(moduleCwd).normalize();
        this.context = Context.newBuilder("js")
                .engine(sharedEngine())
                .allowHostAccess(ACCESS)
                .allowHostClassLookup(name -> false)
                .allowIO(IOAccess.newBuilder().fileSystem(packFs).allowHostSocketAccess(false).build())
                .allowCreateThread(true)                               // Worker 전용(부트스트랩이 개수를 제한한다)
                .allowCreateProcess(false)
                .allowNativeAccess(false)
                .allowEnvironmentAccess(EnvironmentAccess.NONE)
                .allowPolyglotAccess(PolyglotAccess.NONE)
                .allowExperimentalOptions(true)                       // 아래 실험적 옵션을 쓰기 위해(스크립트는 옵션을 바꿀 수 없다)
                .resourceLimits(limits)
                .out(out)
                .err(err)
                .option("js.string-length-limit", Integer.toString(STRING_LIMIT))
                .option("js.allow-eval", "false")
                .option("js.load", "false")
                .option("js.polyglot-evalfile", "false")
                .option("js.java-package-globals", "false")
                .option("js.global-property", "true")
                .option("js.v8-compat", "true")
                .option("js.performance", "true")
                .option("js.text-encoding", "true")
                .option("js.crypto", "true")
                .option("js.class-fields", "true")
                .option("js.regexp-unicode-sets", "true")
                .option("js.explicit-resource-management", "true")
                .option("js.worker", "true")
                .option("js.commonjs-require", "true")
                .option("js.commonjs-require-cwd", cwd.toString())
                .option("js.unhandled-rejections", "handler")
                .build();
        wrappers.clear();
        Value bindings = context.getBindings("js");
        bindings.putMember("__bridge", bridge);
        for (Source s : BOOT_SOURCES) context.eval(s);
        this.entry = bindings.getMember("__entry");
        bindings.removeMember("__entry");
        needsRebuild = false;
    }

    /**
     * 한도 초과로 닫힌(또는 시간 한도로 끊긴) 컨텍스트를 버리고 같은 스크립트로 새로 만든다.
     * 처음 불러올 때처럼 소스마다 따로 한도(시간, 문장 수)를 받고, init 을 이미 돌린 문서면 그것도 다시 돌린다
     * (init 에서 단 리스너/타이머가 사라지지 않게). 중간에 실패하면 반쯤 만든 컨텍스트를 쓰지 않도록 다음 호출에서 다시 만든다.
     */
    private void rebuild() throws ScriptException {
        Context old = context;
        context = null;                                                   // 감시 타이머가 닫힌 옛 컨텍스트를 끊지 않게
        try {
            if (old != null) old.close(true);
        } catch (RuntimeException ignored) {
            // 이미 닫힘
        }
        boolean done = false;
        try {
            step("uiux:bootstrap", () -> {
                create();
                return null;
            });
            for (String[] src : sources) step(src[0], () -> context.eval(Source.newBuilder("js", src[1], src[0]).buildLiteral()));
            if (initRan) {
                try {
                    step("init", () -> entry.execute("init"));
                } catch (ScriptException e) {
                    if (!(e.getCause() instanceof PolyglotException p) || limitHit(p)) throw e;   // 한도에 걸렸다
                    // 새로 연 문서에서도 init 의 오류는 문서를 멈추지 않는다: 알리고 이어 간다
                    console.accept("error", I18n.tr("better_uiux.script.reset_init_failed", e.getMessage()));
                }
            }
            done = true;
        } finally {
            needsRebuild = !done;                                         // 끝까지 성공해야 내린다
        }
    }

    /** 다시 만들기의 한 단계(부트스트랩, 소스 하나, init)를 처음 불러올 때처럼 자기 한도(시간, 문장 수) 안에서 돌린다. */
    private void step(String what, Job job) throws ScriptException {
        Context c = context;
        if (c != null) c.resetLimits();
        consoleLines = 0;
        Watchdog timer = armWatchdog();
        try {
            job.run();
        } catch (PolyglotException e) {
            throw new ScriptException(describe(e, what), e, location(e), guestStack(e));
        } finally {
            timer.cancel();
        }
    }

    /** 문장 수 한도(컨텍스트가 닫힌다) 또는 시간 한도(interrupt)에 걸렸는지. */
    private static boolean limitHit(PolyglotException e) { return e.isResourceExhausted() || e.isCancelled() || e.isInterrupted(); }

    /** 파일에서 읽은 문서 스크립트의 이름(소스 이름 = src). require 가 부른 곳의 파일 폴더를 찾을 때 쓴다. */
    private final java.util.Set<String> fileScripts = java.util.concurrent.ConcurrentHashMap.newKeySet();

    @Override
    public synchronized void loadFile(String path, String source) throws ScriptException {
        fileScripts.add(path);
        load(path, source);
    }

    /** 파일 스크립트의 폴더(팩 루트 기준, "" = 루트). 파일 스크립트가 아니거나 팩 밖이면 null. */
    String scriptDir(String fileName) {
        if (fileName == null || !fileScripts.contains(fileName)) return null;
        String rel = fileName.replace('\\', '/');
        int slash = rel.lastIndexOf('/');
        String dir = (moduleCwd.isEmpty() ? "" : moduleCwd + "/") + (slash < 0 ? "" : rel.substring(0, slash));
        java.util.Deque<String> out = new java.util.ArrayDeque<>();
        for (String part : dir.split("/")) {
            if (part.isEmpty() || part.equals(".")) continue;
            if (part.equals("..")) {
                if (out.isEmpty()) return null;                                  // 팩 밖
                out.removeLast();
            } else {
                out.addLast(part);
            }
        }
        return String.join("/", out);
    }

    @Override
    public synchronized void load(String name, String source) throws ScriptException {
        run(() -> context.eval(Source.newBuilder("js", source, name).buildLiteral()), name);
        sources.add(new String[] {name, source});
    }

    @Override
    public synchronized Object invoke(String name, Object... args) throws ScriptException {
        Runnable begin = mcvBegin;
        if (begin != null) begin.run();                                          // mcv 호출 횟수 예산을 새로 시작
        Object[] guest = new Object[args.length + 1];
        guest[0] = name;
        for (int i = 0; i < args.length; i++) guest[i + 1] = toGuest(args[i], 0);
        Value result;
        boolean[] started = {false};
        try {
            result = run(() -> {
                started[0] = true;                                               // 앞선 다시 만들기가 실패하면 여기까지 오지 않는다
                return entry.execute(guest);
            }, name);
        } catch (ScriptException e) {
            // 일반 오류로 끝난 init 도 돌린 것이다(새로 열어도 그렇게 끝난다). 한도에 걸린 init 은 다시 만들 때 다시 돌리지 않는다.
            if ("init".equals(name) && started[0] && e.getCause() instanceof PolyglotException p && !limitHit(p)) initRan = true;
            throw e;
        }
        if ("init".equals(name)) initRan = true;
        return toJava(result);
    }

    /** Java 값 → 스크립트 값(원시값, 문자열, Map/List/배열은 프록시). */
    static Object toGuest(Object v, int depth) {
        if (v == null || v instanceof String || v instanceof Boolean || v instanceof Character) return v instanceof Character c ? String.valueOf(c) : v;
        if (v instanceof Number n) return n instanceof Integer || n instanceof Double || n instanceof Long || n instanceof Float || n instanceof Short || n instanceof Byte
                ? n : n.doubleValue();
        if (depth > 32) return null;
        if (v instanceof int[] a) {
            Object[] o = new Object[a.length];
            for (int i = 0; i < a.length; i++) o[i] = a[i];
            return ProxyArray.fromArray(o);
        }
        if (v instanceof Object[] a) {
            Object[] o = new Object[a.length];
            for (int i = 0; i < a.length; i++) o[i] = toGuest(a[i], depth + 1);
            return ProxyArray.fromArray(o);
        }
        if (v instanceof List<?> l) {
            List<Object> o = new ArrayList<>(l.size());
            for (Object x : l) o.add(toGuest(x, depth + 1));
            return ProxyArray.fromList(o);
        }
        if (v instanceof Map<?, ?> m) {
            Map<String, Object> o = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : m.entrySet()) o.put(String.valueOf(e.getKey()), toGuest(e.getValue(), depth + 1));
            return ProxyObject.fromMap(o);
        }
        return String.valueOf(v);
    }

    private static Object toJava(Value v) {
        if (v == null || v.isNull()) return null;
        if (v.isBoolean()) return v.asBoolean();
        if (v.isNumber()) return v.fitsInDouble() ? v.asDouble() : null;
        if (v.isString()) return v.asString();
        return v.toString();
    }

    private interface Job {
        Value run();
    }

    private Value run(Job job, String what) throws ScriptException {
        if (closed) throw new ScriptException(I18n.tr("better_uiux.script.runtime_closed"));
        Thread thread = Thread.currentThread();
        ClassLoader old = thread.getContextClassLoader();
        thread.setContextClassLoader(GraalScriptRuntime.class.getClassLoader());
        try {
            return runInLoader(job, what);
        } finally {
            thread.setContextClassLoader(old);
            out.flushLine();
            err.flushLine();
        }
    }

    private Value runInLoader(Job job, String what) throws ScriptException {
        if (needsRebuild) rebuild();                                           // 단계마다 자기 시간 한도 안에서(rebuild 참고)
        context.resetLimits();
        consoleLines = 0;
        Watchdog timer = armWatchdog();
        try {
            return job.run();
        } catch (PolyglotException e) {
            // 문장 수 한도면 컨텍스트가 닫히고, 시간 한도(interrupt)면 반쯤 끝난 상태가 남는다. 둘 다 새로 만든다(상태 초기화).
            if (limitHit(e)) needsRebuild = true;
            throw new ScriptException(describe(e, what), e, location(e), guestStack(e));
        } finally {
            timer.cancel();
        }
    }

    private Watchdog armWatchdog() { return new Watchdog(); }

    /**
     * 시간 한도가 지나면 그때의 컨텍스트에서 실행 중인 호출을 끊는다. 컨텍스트를 아직 만드는 중(null)이면 다 만들어질 때까지 조금씩 다시 본다.
     * {@link #cancel} 은 이미 돌기 시작한 끊기가 끝날 때까지 기다리므로, 끝난 단계의 타이머가 다음 호출을 끊지 않는다.
     */
    private final class Watchdog implements Runnable {
        private boolean cancelled;
        private ScheduledFuture<?> future;

        Watchdog() {
            synchronized (this) {
                future = WATCHDOG.schedule(this, timeLimit.toMillis(), TimeUnit.MILLISECONDS);
            }
        }

        @Override
        public synchronized void run() {
            if (cancelled) return;
            Context c = context;
            if (c == null) {
                future = WATCHDOG.schedule(this, 5, TimeUnit.MILLISECONDS);
                return;
            }
            try {
                c.interrupt(Duration.ofSeconds(1));
            } catch (java.util.concurrent.TimeoutException | RuntimeException ignored) {
                // 이미 끝났거나 닫힘
            }
        }

        synchronized void cancel() {
            cancelled = true;
            future.cancel(false);
        }
    }

    /** 오류가 난 스크립트 위치(모르면 null). */
    private static dev.magyul.betteruiux.core.diag.SourcePos location(PolyglotException e) {
        org.graalvm.polyglot.SourceSection ss = e.getSourceLocation();
        if (ss == null || !ss.isAvailable()) return null;
        return new dev.magyul.betteruiux.core.diag.SourcePos(ss.getSource().getName(), ss.getStartLine(), ss.getStartColumn());
    }

    /** 스크립트 쪽 스택 프레임만("at fn (file:line:col)"). */
    private static List<String> guestStack(PolyglotException e) {
        List<String> out = new ArrayList<>();
        for (PolyglotException.StackFrame f : e.getPolyglotStackTrace()) {
            if (!f.isGuestFrame()) continue;
            org.graalvm.polyglot.SourceSection ss = f.getSourceLocation();
            String fn = f.getRootName() == null || f.getRootName().isEmpty() ? "<anonymous>" : f.getRootName();
            out.add(ss == null || !ss.isAvailable() ? "at " + fn
                    : "at " + fn + " (" + ss.getSource().getName() + ":" + ss.getStartLine() + ":" + ss.getStartColumn() + ")");
            if (out.size() >= 40) break;
        }
        return out;
    }

    private String describe(PolyglotException e, String what) {
        if (e.isResourceExhausted()) return I18n.tr("better_uiux.script.statement_limit", statementLimit);
        if (e.isCancelled() || e.isInterrupted()) return I18n.tr("better_uiux.script.time_limit", timeLimit.toMillis());
        if (e.isSyntaxError()) return I18n.tr("better_uiux.script.syntax_error", e.getMessage());
        if (e.isHostException()) {
            Throwable h = e.asHostException();
            return h.getMessage() == null ? h.toString() : h.getMessage();
        }
        return e.getMessage();
    }

    /** 콘솔 출력(out/err) → 줄 단위로 콘솔 싱크에. 호출 하나에 줄 수 상한을 둔다. */
    private final class ConsoleStream extends OutputStream {
        private final String level;
        private final ByteArrayOutputStream buf = new ByteArrayOutputStream();

        ConsoleStream(String level) { this.level = level; }

        @Override
        public synchronized void write(int b) {
            if (b == '\n') {
                flushLine();
                return;
            }
            if (buf.size() < MAX_CONSOLE_LINE * 4) buf.write(b);
        }

        @Override
        public synchronized void write(byte[] b, int off, int len) {
            for (int i = off; i < off + len; i++) write(b[i]);
        }

        synchronized void flushLine() {
            if (buf.size() == 0) return;
            String line = buf.toString(StandardCharsets.UTF_8);
            buf.reset();
            if (line.endsWith("\r")) line = line.substring(0, line.length() - 1);
            if (line.length() > MAX_CONSOLE_LINE) line = line.substring(0, MAX_CONSOLE_LINE) + "…";
            int n = ++consoleLines;
            if (n > MAX_CONSOLE_LINES) {
                if (n == MAX_CONSOLE_LINES + 1) console.accept("warn", I18n.tr("better_uiux.script.console_flood", MAX_CONSOLE_LINES));
                return;
            }
            console.accept(level, line);
        }
    }

    @Override
    public synchronized void close() {
        if (closed) return;
        closed = true;
        ClassLoader old = Thread.currentThread().getContextClassLoader();
        Thread.currentThread().setContextClassLoader(GraalScriptRuntime.class.getClassLoader());
        try {
            context.close(true);
        } catch (RuntimeException ignored) {
            // 이미 닫혔거나 실행 중단 중
        } finally {
            Thread.currentThread().setContextClassLoader(old);
        }
    }
}
