package dev.magyul.betteruiux.core.script.api;

import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.script.ScriptDom.DomError;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

/**
 * 문서 하나가 불러온 모듈 세션들. 처음 require 할 때 세션을 열고(지연 연결), 문서가 닫히면 모두 닫는다.
 * 스크립트 컨텍스트가 한도 초과로 다시 만들어져도 이 객체는 그대로라서 세션(구독, 핸들)은 유지된다.
 */
public final class ModuleSessions implements ModuleHost {
    /** 렌더 스레드의 답을 기다리는 최대 시간(ms). */
    public static final long RENDER_WAIT_MILLIS = 250;
    /**
     * 기한에 이미 렌더 스레드에서 돌고 있던 작업을 더 기다리는 시간(ms). 둘을 합쳐도 스크립트 감시 타이머(GraalScriptRuntime.TIME_LIMIT, 300ms)보다
     * 짧아야 한다: 그보다 오래 기다리면 잡을 수 있는 TimeoutError 대신 작업 전체가 멈춘다. 이 시간도 넘기면 TimeoutError 를 주지만,
     * 이미 시작한 작업은 멈출 수 없어서 그 효과(화면 열기, 옵션 바꾸기)는 TimeoutError 뒤에 일어날 수 있다.
     */
    public static final long RENDER_GRACE_MILLIS = 30;
    /** 문서 하나가 동시에 가질 수 있는 핸들 수. */
    public static final int MAX_HANDLES = 4096;

    /** 호스트(ScriptHost)가 주는 연결. */
    public interface Hooks {
        /** 이벤트를 스크립트로 보낸다(스크립트 스레드에 줄을 세운다). */
        void emit(String module, String event, Object payload);

        /** 렌더 스레드 실행기(null 이면 부른 스레드에서 바로 실행한다: 테스트). */
        Executor renderThread();

        /** 내부 오류 기록(사용자에게 보이는 경고와 별개). */
        default void log(String line) { }

        /** 모듈을 쓰는 문서(없으면 null). */
        default dev.magyul.betteruiux.core.doc.UiDocument document() { return null; }

        /** {@link ModuleContext#admitCommand} 를 문서의 명령 정책으로. 기본(문서 없음)은 모두 거절. */
        default void admitCommand(String line) {
            throw new DomError("NotAllowedError", dev.magyul.betteruiux.core.script.CommandPolicy.denyAll().check(line));
        }

        /** {@link ModuleContext#admitChat} 를 문서의 명령 정책으로. 기본(문서 없음)은 거절. */
        default void admitChat(String text) {
            throw new DomError("NotAllowedError", I18n.tr("better_uiux.script.command_sink_missing"));
        }
    }

    private final ScriptModules registry;
    private final ModulePolicy policy;
    private final ModuleOrigin origin;
    private final Hooks hooks;
    private final Map<String, Open> open = new LinkedHashMap<>();
    private final Map<Integer, Object[]> handles = new HashMap<>();     // id → [모듈 이름, 객체]
    private int nextHandle = 1;
    private final java.util.concurrent.atomic.AtomicInteger nextAsync = new java.util.concurrent.atomic.AtomicInteger(1);
    private boolean closed;

    public ModuleSessions(ScriptModules registry, ModulePolicy policy, ModuleOrigin origin, Hooks hooks) {
        this.registry = registry == null ? ScriptModules.global() : registry;
        this.policy = policy == null ? ModulePolicy.allowAll() : policy;
        this.origin = origin == null ? ModuleOrigin.LOCAL : origin;
        this.hooks = hooks;
    }

    public ModuleOrigin origin() { return origin; }

    private record Open(ScriptModule module, ScriptModule.Session session, Descriptor descriptor) {}

    @Override
    public Descriptor require(String name) {
        Open o;
        synchronized (this) {
            if (closed) throw new DomError("InvalidStateError", I18n.tr("better_uiux.script.module.closed"));
            o = open.get(name);
            if (o != null) return o.descriptor();
        }
        if (name == null || !ScriptModules.NAME.matcher(name).matches()) {
            throw new DomError("NotFoundError", I18n.tr("better_uiux.script.module.not_found", String.valueOf(name)));
        }
        ScriptModule m = registry.lookup(name);
        if (m == null) throw new DomError("NotFoundError", I18n.tr("better_uiux.script.module.not_found", name));
        String why = policy.denyRequire(m, origin);
        if (why != null) throw new DomError("SecurityError", why);
        ScriptModule.Session s;
        try {
            s = m.open(new Context(name));
        } catch (DomError e) {
            throw e;
        } catch (RuntimeException e) {
            hooks.log("script module " + name + " failed to open: " + e);
            throw new DomError("OperationError", I18n.tr("better_uiux.script.module.internal_error", name));
        }
        if (s == null) throw new DomError("OperationError", I18n.tr("better_uiux.script.module.internal_error", name));
        Descriptor d = new Descriptor(name, m.functions(), m.wrapper());
        synchronized (this) {
            if (closed) {
                closeQuietly(name, s);
                throw new DomError("InvalidStateError", I18n.tr("better_uiux.script.module.closed"));
            }
            open.put(name, new Open(m, s, d));
        }
        return d;
    }

    @Override
    public Object call(String name, String function, List<Object> args) {
        Open o;
        synchronized (this) {
            if (closed) throw new DomError("InvalidStateError", I18n.tr("better_uiux.script.module.closed"));
            o = open.get(name);
        }
        if (o == null) throw new DomError("InvalidStateError", I18n.tr("better_uiux.script.module.not_required", String.valueOf(name)));
        if (function == null || !o.module().functions().contains(function)) {
            throw new DomError("TypeError", I18n.tr("better_uiux.script.module.function_unknown", name, String.valueOf(function)));
        }
        String why = policy.denyCall(o.module(), function, origin);
        if (why != null) throw new DomError("SecurityError", why);
        try {
            return o.session().call(function, args == null ? List.of() : args);
        } catch (DomError e) {
            throw e;
        } catch (IllegalArgumentException e) {
            throw new DomError("TypeError", String.valueOf(e.getMessage()));
        } catch (RuntimeException e) {
            hooks.log("script module " + name + "." + function + " failed: " + e);
            throw new DomError("OperationError", I18n.tr("better_uiux.script.module.internal_error", name));
        }
    }

    @Override
    public synchronized void release(String name, int handle) {
        Object[] h = handles.get(handle);
        if (h != null && h[0].equals(name)) handles.remove(handle);
    }

    /** 불러온 모듈 이름들(불러온 순서). */
    public synchronized List<String> loaded() { return new ArrayList<>(open.keySet()); }

    /** 모든 세션을 닫는다(문서가 닫힐 때). 다시 열 수 없다. */
    public void close() {
        List<Map.Entry<String, Open>> list;
        synchronized (this) {
            if (closed) return;
            closed = true;
            list = new ArrayList<>(open.entrySet());
            open.clear();
            handles.clear();
        }
        for (Map.Entry<String, Open> e : list) closeQuietly(e.getKey(), e.getValue().session());
    }

    private void closeQuietly(String name, ScriptModule.Session s) {
        try {
            s.close();
        } catch (RuntimeException e) {
            hooks.log("script module " + name + " failed to close: " + e);
        }
    }

    private synchronized boolean isClosed() { return closed; }

    /** 모듈 하나가 받는 문맥. */
    private final class Context implements ModuleContext {
        private final String name;

        Context(String name) { this.name = name; }

        @Override public ModuleOrigin origin() { return origin; }

        @Override public dev.magyul.betteruiux.core.doc.UiDocument document() { return hooks.document(); }

        @Override public void admitCommand(String line) { hooks.admitCommand(line); }

        @Override public void admitChat(String text) { hooks.admitChat(text); }

        @Override public void emit(String event, Object payload) {
            if (event == null || isClosed()) return;
            hooks.emit(name, event, payload);
        }

        @Override public <T> T onRender(Callable<T> job) {
            Executor ex = hooks.renderThread();
            if (ex == null) {
                try {
                    return job.call();
                } catch (RuntimeException e) {
                    throw e;
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }
            CompletableFuture<T> f = new CompletableFuture<>();
            // 시작과 취소 가운데 먼저 온 쪽만 이긴다: 스크립트가 TimeoutError 를 받은 작업은 나중에 렌더 스레드에 와도 실행하지 않는다(code-issues 8.1-10)
            java.util.concurrent.atomic.AtomicBoolean claimed = new java.util.concurrent.atomic.AtomicBoolean();
            ex.execute(() -> {
                if (!claimed.compareAndSet(false, true)) return;
                try {
                    f.complete(job.call());
                } catch (Throwable t) {
                    f.completeExceptionally(t);
                }
            });
            try {
                try {
                    return f.get(RENDER_WAIT_MILLIS, TimeUnit.MILLISECONDS);
                } catch (TimeoutException e) {
                    if (claimed.compareAndSet(false, true)) throw e;           // 아직 시작 전: 이제 시작하지 않는다
                    return f.get(RENDER_GRACE_MILLIS, TimeUnit.MILLISECONDS); // 이미 렌더 스레드에서 도는 중: 감시 타이머 안에서 조금 더 기다려 결과를 준다
                }
            } catch (TimeoutException e) {
                throw new DomError("TimeoutError", I18n.tr("better_uiux.script.module.render_timeout", name, RENDER_WAIT_MILLIS));
            } catch (InterruptedException e) {
                claimed.set(true);                                             // 감시 타이머가 멈춘 호출: 남은 작업도 하지 않는다
                Thread.currentThread().interrupt();
                throw new DomError("AbortError", I18n.tr("better_uiux.script.module.render_timeout", name, RENDER_WAIT_MILLIS));
            } catch (ExecutionException e) {
                Throwable c = e.getCause();
                if (c instanceof RuntimeException re) throw re;
                if (c instanceof Error err) throw err;
                throw new IllegalStateException(c);
            }
        }

        @Override public Async async() {
            int id = nextAsync.getAndIncrement();
            java.util.concurrent.atomic.AtomicBoolean done = new java.util.concurrent.atomic.AtomicBoolean();
            return new Async() {
                @Override public int id() { return id; }

                @Override public void resolve(Object value) {
                    if (!done.compareAndSet(false, true)) return;
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", id);
                    m.put("ok", true);
                    m.put("value", value);
                    emit("$async", m);
                }

                @Override public void reject(String name, String message) {
                    if (!done.compareAndSet(false, true)) return;
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", id);
                    m.put("ok", false);
                    m.put("name", name == null ? "Error" : name);
                    m.put("message", message == null ? "" : message);
                    emit("$async", m);
                }

                @Override public void reject(Throwable t) {
                    // call 과 같이: DomError·IllegalArgumentException 만 그대로 보이고, 예상하지 못한 오류는 기록하고 내부 오류 문구로
                    if (t instanceof DomError d) reject(d.domName(), d.getMessage());
                    else if (t instanceof IllegalArgumentException) reject("TypeError", String.valueOf(t.getMessage()));
                    else {
                        if (!done.get()) hooks.log("script module " + name + " async job failed: " + t);
                        reject("OperationError", I18n.tr("better_uiux.script.module.internal_error", name));
                    }
                }
            };
        }

        @Override public void onRenderLater(Runnable job) {
            Executor ex = hooks.renderThread();
            if (ex == null) job.run();
            else ex.execute(job);
        }

        @Override public int handle(Object value) {
            synchronized (ModuleSessions.this) {
                if (handles.size() >= MAX_HANDLES) {
                    throw new DomError("QuotaExceededError", I18n.tr("better_uiux.script.module.too_many_handles", MAX_HANDLES));
                }
                int id = nextHandle++;
                if (nextHandle <= 0) nextHandle = 1;
                handles.put(id, new Object[] {name, value});
                return id;
            }
        }

        @Override public Object resolve(int id) {
            synchronized (ModuleSessions.this) {
                Object[] h = handles.get(id);
                return h != null && h[0].equals(name) ? h[1] : null;
            }
        }

        @Override public void release(int id) { ModuleSessions.this.release(name, id); }
    }
}
