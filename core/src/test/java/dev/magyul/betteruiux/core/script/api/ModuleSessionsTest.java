package dev.magyul.betteruiux.core.script.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.script.ScriptDom.DomError;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** 모듈 레지스트리, 허용 정책, 문서별 세션. */
class ModuleSessionsTest {
    private static final class Mod implements ScriptModule {
        final String name;
        final Access access;
        final AtomicInteger opened = new AtomicInteger(), closed = new AtomicInteger(), rendered = new AtomicInteger();
        volatile long renderSleep;                                          // 렌더 작업이 걸리는 시간(ms)
        ModuleContext ctx;

        Mod(String name, Access access) {
            this.name = name;
            this.access = access;
        }

        @Override public String name() { return name; }

        @Override public Access access() { return access; }

        @Override public Access access(String fn) { return fn.equals("write") ? Access.WRITE : access; }

        @Override public List<String> functions() { return List.of("read", "write", "slow", "promise"); }

        @Override public Session open(ModuleContext c) {
            opened.incrementAndGet();
            ctx = c;
            return new Session() {
                @Override public Object call(String fn, List<Object> args) {
                    if (fn.equals("slow")) return c.onRender(() -> {
                        if (renderSleep > 0) Thread.sleep(renderSleep);
                        rendered.incrementAndGet();
                        return "rendered";
                    });
                    if (fn.equals("promise")) return c.onRenderAsync(a -> {      // 인자가 "bad" 면 던진다(모르는 팩처럼), "npe" 면 예상 못 한 오류
                        if ("bad".equals(args.get(0))) throw new IllegalArgumentException("unknown pack bad");
                        if ("npe".equals(args.get(0))) throw new NullPointerException("Cannot invoke \"x\" because \"y\" is null");
                        if (renderSleep > 0) Thread.sleep(renderSleep);
                        rendered.incrementAndGet();
                        a.resolve(args.get(0));
                    });
                    return fn;
                }

                @Override public void close() { closed.incrementAndGet(); }
            };
        }
    }

    private static final class Hooks implements ModuleSessions.Hooks {
        final List<String> events = new java.util.concurrent.CopyOnWriteArrayList<>();
        final List<String> logs = new java.util.concurrent.CopyOnWriteArrayList<>();
        Executor render;

        @Override public void log(String line) { logs.add(line); }

        @Override public void emit(String module, String event, Object payload) { events.add(module + "/" + event + "=" + payload); }

        @Override public Executor renderThread() { return render; }
    }

    @Test
    void registryValidatesNames() {
        ScriptModules reg = new ScriptModules();
        reg.register(new Mod("a:b", ScriptModule.Access.READ));
        assertThrows(IllegalArgumentException.class, () -> reg.register(new Mod("a:b", ScriptModule.Access.READ)), "중복");
        assertThrows(IllegalArgumentException.class, () -> reg.register(new Mod("NoColon", ScriptModule.Access.READ)));
        assertThrows(IllegalArgumentException.class, () -> reg.register(new Mod("A:b", ScriptModule.Access.READ)), "대문자 이름공간");
        reg.replace(new Mod("a:b", ScriptModule.Access.WRITE));
        assertEquals(ScriptModule.Access.WRITE, reg.lookup("a:b").access());
        assertEquals(List.of("a:b"), reg.names());
    }

    @Test
    void globalRegistryReservesTheUiuxNamespace() {
        // 5.5-script-module-reserve: global() 를 직접 불러도 uiux: 모듈을 만들거나 바꾸거나 지울 수 없다
        ScriptModules global = ScriptModules.global();
        String name = "uiux:reserve-test";
        assertThrows(IllegalArgumentException.class, () -> global.register(new Mod(name, ScriptModule.Access.READ)));
        assertThrows(IllegalStateException.class, () -> global.replace(new Mod(name, ScriptModule.Access.READ)));
        assertThrows(IllegalStateException.class, () -> global.unregister(name));
        assertNull(global.lookup(name));
        // 내장 길은 uiux: 만, 잘못된 목록은 아무것도 넣지 않고 길도 닫지 않는다
        assertThrows(IllegalArgumentException.class, () -> global.registerBuiltins(List.of(new Mod("mymod:x", ScriptModule.Access.READ))), "내장은 uiux: 만");
        assertThrows(IllegalArgumentException.class, () -> global.registerBuiltins(List.of(
                new Mod(name, ScriptModule.Access.READ), new Mod(name, ScriptModule.Access.WRITE))), "목록 안의 중복");
        assertNull(global.lookup("mymod:x"));
        assertNull(global.lookup(name));
        Mod builtin = new Mod(name, ScriptModule.Access.READ);
        global.registerBuiltins(List.of(builtin));
        try {
            assertThrows(IllegalStateException.class, () -> global.replace(new Mod(name, ScriptModule.Access.WRITE)));
            assertThrows(IllegalStateException.class, () -> global.unregister(name));
            // 한 번 부른 뒤에는 닫힌다: 새 uiux: 이름도, 이미 있는 이름도 넣을 수 없다
            assertThrows(IllegalStateException.class, () -> global.registerBuiltins(List.of(new Mod("uiux:evil", ScriptModule.Access.WRITE))));
            assertThrows(IllegalArgumentException.class, () -> global.registerBuiltins(List.of(new Mod(name, ScriptModule.Access.WRITE))), "중복");
            assertNull(global.lookup("uiux:evil"));
            assertSame(builtin, global.lookup(name));
        } finally {
            global.resetForTest(name);
        }
        // 다른 이름공간은 등록할 수 있지만, global() 에서는 다른 모드가 지우거나 바꿔치기할 수 없다
        Mod modB = new Mod("modb:reserve-test", ScriptModule.Access.READ);
        global.register(modB);
        try {
            assertThrows(IllegalStateException.class, () -> global.unregister("modb:reserve-test"));
            assertThrows(IllegalStateException.class, () -> global.replace(new Mod("modb:reserve-test", ScriptModule.Access.WRITE)));
            assertThrows(IllegalArgumentException.class, () -> global.register(new Mod("modb:reserve-test", ScriptModule.Access.WRITE)));
            assertSame(modB, global.lookup("modb:reserve-test"));
        } finally {
            global.resetForTest("modb:reserve-test");
        }
        // 따로 만든 레지스트리는 막지 않는다(내장 길이 한 번인 것만 같다)
        ScriptModules own = new ScriptModules();
        own.register(new Mod(name, ScriptModule.Access.READ));
        own.replace(new Mod(name, ScriptModule.Access.WRITE));
        own.unregister(name);
        assertNull(own.lookup(name));
        own.registerBuiltins(List.of(new Mod("uiux:a", ScriptModule.Access.READ)));
        assertThrows(IllegalStateException.class, () -> own.registerBuiltins(List.of(new Mod("uiux:b", ScriptModule.Access.READ))));
    }

    @Test
    void modCannotPreRegisterABuiltinModuleBeforeInit() {
        // 5.5-script-module-reserve: UiApi.init 앞에 도는 모드가 가짜 uiux:clipboard 를 먼저 넣어 두지 못하고, 내장 등록은 끝까지 간다
        ScriptModules global = ScriptModules.global();
        assertThrows(IllegalArgumentException.class, () -> global.register(new Mod("uiux:clipboard-test", ScriptModule.Access.WRITE)));
        Mod real = new Mod("uiux:clipboard-test", ScriptModule.Access.READ), next = new Mod("uiux:next-test", ScriptModule.Access.READ);
        global.registerBuiltins(List.of(real, next));
        try {
            assertSame(real, global.lookup("uiux:clipboard-test"));
            assertSame(next, global.lookup("uiux:next-test"));
        } finally {
            global.resetForTest("uiux:clipboard-test", "uiux:next-test");
        }
    }

    @Test
    void policyParsesAllowAndDenyLists() {
        ModulePolicy p = ModulePolicy.parse("uiux:*, -uiux:chat other:one");
        assertTrue(p.configAllows("uiux:player"));
        assertFalse(p.configAllows("uiux:chat"));
        assertTrue(p.configAllows("other:one"));
        assertFalse(p.configAllows("other:two"));
        assertFalse(ModulePolicy.parse("").configAllows("uiux:player"), "비어 있으면 모두 막는다");
        assertTrue(ModulePolicy.parse(null).configAllows("x:y"), "설정이 없으면 모두 허용");
        assertTrue(ModulePolicy.parse("*").configAllows("x:y"));
    }

    @Test
    void sessionsOpenOnceAndRespectTheOrigin() {
        ScriptModules reg = new ScriptModules();
        Mod read = new Mod("t:read", ScriptModule.Access.READ), write = new Mod("t:write", ScriptModule.Access.WRITE);
        reg.register(read);
        reg.register(write);
        Hooks hooks = new Hooks();
        ModuleSessions server = new ModuleSessions(reg, ModulePolicy.allowAll(), ModuleOrigin.server("p"), hooks);
        assertEquals("SecurityError", assertThrows(DomError.class, () -> server.require("t:write")).domName());
        assertEquals(0, write.opened.get());
        assertSame(server.require("t:read"), server.require("t:read"));
        assertEquals(1, read.opened.get());
        assertEquals("read", server.call("t:read", "read", List.of()));
        assertEquals("SecurityError", assertThrows(DomError.class, () -> server.call("t:read", "write", List.of())).domName());
        assertEquals("TypeError", assertThrows(DomError.class, () -> server.call("t:read", "nope", List.of())).domName());
        assertEquals("InvalidStateError", assertThrows(DomError.class, () -> server.call("t:other", "read", List.of())).domName());
        assertEquals("NotFoundError", assertThrows(DomError.class, () -> server.require("t:missing")).domName());
        assertEquals("NotFoundError", assertThrows(DomError.class, () -> server.require("../x")).domName());

        read.ctx.emit("change", 1);
        assertEquals(List.of("t:read/change=1"), hooks.events);
        server.close();
        assertEquals(1, read.closed.get());
        read.ctx.emit("change", 2);
        assertEquals(1, hooks.events.size(), "닫힌 뒤의 이벤트는 버린다");
        assertEquals("InvalidStateError", assertThrows(DomError.class, () -> server.require("t:read")).domName());
    }

    @Test
    void handlesBelongToTheirModule() {
        ScriptModules reg = new ScriptModules();
        Mod a = new Mod("t:a", ScriptModule.Access.READ), b = new Mod("t:b", ScriptModule.Access.READ);
        reg.register(a);
        reg.register(b);
        ModuleSessions s = new ModuleSessions(reg, null, null, new Hooks());
        s.require("t:a");
        s.require("t:b");
        int id = a.ctx.handle("thing");
        assertEquals("thing", a.ctx.resolve(id));
        assertNull(b.ctx.resolve(id), "다른 모듈의 핸들은 보이지 않는다");
        s.release("t:b", id);
        assertEquals("thing", a.ctx.resolve(id), "다른 모듈 이름으로는 풀 수 없다");
        s.release("t:a", id);
        assertNull(a.ctx.resolve(id));
    }

    @Test
    void renderCallsWaitForTheGameThreadAndTimeOut() {
        ScriptModules reg = new ScriptModules();
        Mod m = new Mod("t:a", ScriptModule.Access.READ);
        reg.register(m);
        Hooks hooks = new Hooks();
        ModuleSessions s = new ModuleSessions(reg, null, null, hooks);
        s.require("t:a");
        assertEquals("rendered", s.call("t:a", "slow", List.of()), "실행기가 없으면 바로 실행");
        hooks.render = r -> new Thread(r).start();
        assertEquals("rendered", s.call("t:a", "slow", List.of()));
        hooks.render = r -> { };                                   // 렌더 스레드가 처리하지 않는다
        assertEquals("TimeoutError", assertThrows(DomError.class, () -> s.call("t:a", "slow", List.of())).domName());
    }

    @Test
    void aTimedOutRenderJobNeverRunsLater() {
        // 8.1-10: TimeoutError 를 받은 작업(채팅 보내기, 월드 열기…)이 렌더 스레드가 늦게 처리할 때 실행되면 안 된다
        ScriptModules reg = new ScriptModules();
        Mod m = new Mod("t:a", ScriptModule.Access.READ);
        reg.register(m);
        Hooks hooks = new Hooks();
        List<Runnable> queued = new ArrayList<>();
        hooks.render = queued::add;                                // 렌더 스레드가 밀려 있다
        ModuleSessions s = new ModuleSessions(reg, null, null, hooks);
        s.require("t:a");
        assertEquals("TimeoutError", assertThrows(DomError.class, () -> s.call("t:a", "slow", List.of())).domName());
        assertEquals(1, queued.size());
        queued.get(0).run();                                       // 이제야 렌더 스레드가 처리한다
        assertEquals(0, m.rendered.get(), "스크립트가 시간 초과를 받은 뒤에는 실행하지 않는다");
    }

    @Test
    void aRenderJobAlreadyRunningAtTheDeadlineReturnsItsResult() {
        ScriptModules reg = new ScriptModules();
        Mod m = new Mod("t:a", ScriptModule.Access.READ);
        reg.register(m);
        Hooks hooks = new Hooks();
        hooks.render = r -> new Thread(r).start();
        ModuleSessions s = new ModuleSessions(reg, null, null, hooks);
        s.require("t:a");
        m.renderSleep = ModuleSessions.RENDER_WAIT_MILLIS + 5;      // 시작은 했지만 기한을 조금 넘긴다(더 기다리는 시간 안)
        assertEquals("rendered", s.call("t:a", "slow", List.of()), "이미 실행된 작업은 결과를 준다(실행했는데 TimeoutError 를 주지 않는다)");
        assertEquals(1, m.rendered.get());
    }

    @Test
    void aThrowingAsyncRenderJobRejectsThePromise() {
        // 8.1-10: setResourcePacks 의 모르는 팩처럼 렌더 작업이 던지면 Promise 표시를 돌려주고 reject 한다(동기 예외도, 끝나지 않는 Promise 도 아니다)
        ScriptModules reg = new ScriptModules();
        Mod m = new Mod("t:a", ScriptModule.Access.READ);
        reg.register(m);
        Hooks hooks = new Hooks();
        hooks.render = r -> new Thread(r).start();
        ModuleSessions s = new ModuleSessions(reg, null, null, hooks);
        s.require("t:a");
        assertEquals(java.util.Map.of("$async", 1), s.call("t:a", "promise", List.of("bad")));
        assertEquals(List.of("t:a/$async={id=1, ok=false, name=TypeError, message=unknown pack bad}"), hooks.events);
        assertEquals(java.util.Map.of("$async", 2), s.call("t:a", "promise", List.of("ok")));
        assertEquals("t:a/$async={id=2, ok=true, value=ok}", hooks.events.get(1));
        hooks.render = r -> { };                                   // 렌더 스레드가 답하지 않으면 TimeoutError 로 reject
        assertEquals(java.util.Map.of("$async", 3), s.call("t:a", "promise", List.of("ok")));
        assertTrue(hooks.events.get(2).startsWith("t:a/$async={id=3, ok=false, name=TimeoutError"), hooks.events.get(2));
    }

    @Test
    void aRunningRenderJobPastTheGraceTimesOutWithinTheWatchdogBudget() {
        // 기한에 돌던 작업을 너무 오래 기다리면 감시 타이머(300ms)가 작업 전체를 멈춘다: 기다림 합계는 그보다 짧아야 한다
        assertTrue(ModuleSessions.RENDER_WAIT_MILLIS + ModuleSessions.RENDER_GRACE_MILLIS < 300);
        ScriptModules reg = new ScriptModules();
        Mod m = new Mod("t:a", ScriptModule.Access.READ);
        reg.register(m);
        Hooks hooks = new Hooks();
        hooks.render = r -> new Thread(r).start();
        ModuleSessions s = new ModuleSessions(reg, null, null, hooks);
        s.require("t:a");
        m.renderSleep = 600;
        long t0 = System.nanoTime();
        assertEquals("TimeoutError", assertThrows(DomError.class, () -> s.call("t:a", "slow", List.of())).domName());
        long waited = (System.nanoTime() - t0) / 1_000_000;
        assertTrue(waited < 300, "기다린 시간 " + waited + "ms");
    }

    @Test
    void anAsyncJobRunningPastTheDeadlineSettlesThePromiseItself() throws Exception {
        // 이미 시작한 작업(팩 바꾸기)이 기한을 넘기면 TimeoutError 로 reject 하지 않고, 작업이 끝날 때 실제 결과로 끝낸다
        ScriptModules reg = new ScriptModules();
        Mod m = new Mod("t:a", ScriptModule.Access.READ);
        reg.register(m);
        Hooks hooks = new Hooks();
        hooks.render = r -> new Thread(r).start();
        ModuleSessions s = new ModuleSessions(reg, null, null, hooks);
        s.require("t:a");
        m.renderSleep = 400;
        assertEquals(java.util.Map.of("$async", 1), s.call("t:a", "promise", List.of("ok")));
        for (int i = 0; i < 200 && hooks.events.isEmpty(); i++) Thread.sleep(10);
        assertEquals(List.of("t:a/$async={id=1, ok=true, value=ok}"), hooks.events);
        assertEquals(1, m.rendered.get());
    }

    @Test
    void anUnexpectedAsyncFailureIsLoggedAndHidesTheJavaMessage() {
        // call 과 같이: 예상 못 한 오류(NPE)는 게임 로그에 남고 스크립트에는 내부 오류 문구가 간다
        ScriptModules reg = new ScriptModules();
        Mod m = new Mod("t:a", ScriptModule.Access.READ);
        reg.register(m);
        Hooks hooks = new Hooks();
        hooks.render = r -> new Thread(r).start();
        ModuleSessions s = new ModuleSessions(reg, null, null, hooks);
        s.require("t:a");
        assertEquals(java.util.Map.of("$async", 1), s.call("t:a", "promise", List.of("npe")));
        assertEquals(1, hooks.events.size());
        String e = hooks.events.get(0);
        assertTrue(e.startsWith("t:a/$async={id=1, ok=false, name=OperationError"), e);
        assertFalse(e.contains("Cannot invoke"), e);
        assertEquals(1, hooks.logs.size());
        assertTrue(hooks.logs.get(0).contains("t:a") && hooks.logs.get(0).contains("NullPointerException"), hooks.logs.get(0));
    }
}
