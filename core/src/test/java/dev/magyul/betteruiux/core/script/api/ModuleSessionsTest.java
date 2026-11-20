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
        final AtomicInteger opened = new AtomicInteger(), closed = new AtomicInteger();
        ModuleContext ctx;

        Mod(String name, Access access) {
            this.name = name;
            this.access = access;
        }

        @Override public String name() { return name; }

        @Override public Access access() { return access; }

        @Override public Access access(String fn) { return fn.equals("write") ? Access.WRITE : access; }

        @Override public List<String> functions() { return List.of("read", "write", "slow"); }

        @Override public Session open(ModuleContext c) {
            opened.incrementAndGet();
            ctx = c;
            return new Session() {
                @Override public Object call(String fn, List<Object> args) {
                    if (fn.equals("slow")) return c.onRender(() -> "rendered");
                    return fn;
                }

                @Override public void close() { closed.incrementAndGet(); }
            };
        }
    }

    private static final class Hooks implements ModuleSessions.Hooks {
        final List<String> events = new ArrayList<>();
        Executor render;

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
        assertThrows(IllegalArgumentException.class, () -> global.replace(new Mod(name, ScriptModule.Access.READ)));
        assertNull(global.lookup(name));
        Mod builtin = new Mod(name, ScriptModule.Access.READ);
        global.registerBuiltin(builtin);
        try {
            assertThrows(IllegalArgumentException.class, () -> global.replace(new Mod(name, ScriptModule.Access.WRITE)));
            assertThrows(IllegalArgumentException.class, () -> global.unregister(name));
            assertThrows(IllegalArgumentException.class, () -> global.registerBuiltin(new Mod(name, ScriptModule.Access.WRITE)), "중복");
            assertSame(builtin, global.lookup(name));
        } finally {
            global.removeForTest(name);
        }
        assertThrows(IllegalArgumentException.class, () -> global.registerBuiltin(new Mod("mymod:x", ScriptModule.Access.READ)), "내장은 uiux: 만");
        // 다른 이름공간은 그대로, 따로 만든 레지스트리는 막지 않는다
        global.register(new Mod("mymod:reserve-test", ScriptModule.Access.READ));
        global.unregister("mymod:reserve-test");
        ScriptModules own = new ScriptModules();
        own.register(new Mod(name, ScriptModule.Access.READ));
        own.replace(new Mod(name, ScriptModule.Access.WRITE));
        own.unregister(name);
        assertNull(own.lookup(name));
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
}
