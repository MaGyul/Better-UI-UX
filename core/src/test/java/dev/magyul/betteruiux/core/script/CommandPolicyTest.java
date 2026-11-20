package dev.magyul.betteruiux.core.script;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.script.ScriptDom.DomError;
import dev.magyul.betteruiux.core.script.api.ModuleContext;
import dev.magyul.betteruiux.core.script.api.ModuleOrigin;
import dev.magyul.betteruiux.core.script.api.ModulePolicy;
import dev.magyul.betteruiux.core.script.api.ScriptModule;
import dev.magyul.betteruiux.core.script.api.ScriptModules;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 명령 정책: 채팅 검사, 문서 하나에 창 하나(스크립트 명령과 {@code uiux:chat} 같은 모듈이 같이 센다). 가짜 시계로 돈다. */
class CommandPolicyTest {
    private static final long SECOND = 1_000_000_000L;

    @Test
    void chatRejectsControlCharactersAndSectionSign() {
        CommandPolicy p = new CommandPolicy(Set.of(), 8, 20, () -> 0L);
        assertNull(p.checkChat("hello world"));
        assertNotNull(p.checkChat("a\nb"), "줄바꿈");
        assertNotNull(p.checkChat("a\u0000b"));
        assertNotNull(p.checkChat("§cred"), "§ 는 서버가 받지 않는다(킥)");
        assertNotNull(p.checkChat(" "));
        assertNotNull(p.checkChat("x".repeat(CommandPolicy.MAX_LINE + 1)));
    }

    @Test
    void chatAndCommandsShareOnePerSecondWindow() {
        long[] now = {0};
        CommandPolicy p = new CommandPolicy(Set.of("say"), 8, 3, () -> now[0]);
        assertNull(p.check("say 1"));
        assertNull(p.checkChat("hi"));
        assertNull(p.check("say 2"));
        assertNotNull(p.checkChat("again"), "명령 둘 + 채팅 하나로 초당 3개가 찼다");
        assertNotNull(p.check("say 3"));
        now[0] += SECOND;
        assertNull(p.checkChat("later"), "1초가 지나면 다시 허용");
    }

    @Test
    void denyAllStillLimitsChat() {
        CommandPolicy deny = CommandPolicy.denyAll();
        assertNotNull(deny.check("say hi"), "명령은 모두 거절");
        int sent = 0;
        while (deny.checkChat("spam") == null && sent < 1000) sent++;
        assertEquals(20, sent, "허용 목록이 없는 문서도 채팅은 초당 20개까지");
    }

    // ---- 모듈이 문서의 정책을 쓴다 ----

    /** 받은 문맥을 들고 있는 모듈. */
    private static final class ChatLike implements ScriptModule {
        ModuleContext ctx;

        @Override public String name() { return "t:chat"; }

        @Override public Access access() { return Access.WRITE; }

        @Override public List<String> functions() { return List.of("send"); }

        @Override public Session open(ModuleContext c) {
            ctx = c;
            return (fn, args) -> {
                String text = String.valueOf(args.get(0));
                if (text.startsWith("/")) c.admitCommand(text.substring(1));
                else c.admitChat(text);
                return null;
            };
        }
    }

    private static final class NoRuntime implements ScriptRuntime {
        @Override public void load(String name, String source) { }

        @Override public Object invoke(String entry, Object... args) { return null; }

        @Override public void close() { }
    }

    private static ScriptHost host(CommandPolicy policy, List<String> commands, ChatLike module) throws Exception {
        UiDocument d = UiDocument.parse("<screen><label/></screen>", new FixedMetrics());
        ScriptHost h = new ScriptHost(d, new NoRuntime(), policy, commands::add);
        ScriptModules reg = new ScriptModules();
        reg.register(module);
        h.setModules(reg, ModulePolicy.allowAll(), ModuleOrigin.local("t"));
        h.modules().require("t:chat");
        return h;
    }

    private static String send(ScriptHost h, String text) {
        try {
            h.modules().call("t:chat", "send", List.of(text));
            return null;
        } catch (DomError e) {
            return e.domName();
        }
    }

    @Test
    void moduleCommandsUseTheDocumentAllowListAndWindow() throws Exception {
        long[] now = {0};
        List<String> commands = new ArrayList<>();
        ScriptHost h = host(new CommandPolicy(Set.of("say"), 8, 3, () -> now[0]), commands, new ChatLike());
        h.dom().beginTask();
        assertEquals("NotAllowedError", send(h, "/give @s diamond"), "문서의 허용 목록 밖");
        h.dom().command("say 1");
        assertNull(send(h, "/say 2"));
        assertNull(send(h, "hello"));
        assertEquals("NotAllowedError", send(h, "/say 3"), "스크립트 명령·모듈 명령·채팅이 한 창: 초당 3개");
        assertEquals("NotAllowedError", send(h, "more chat"));
        assertThrows(DomError.class, () -> h.dom().command("say 4"));
        now[0] += SECOND;
        assertNull(send(h, "/say 5"));
        assertEquals(List.of("say 1"), commands, "모듈 쪽은 세기만 하고 실행은 모듈이 한다");
    }

    @Test
    void moduleCommandsCountTowardThePerCallLimit() throws Exception {
        ScriptHost h = host(new CommandPolicy(Set.of("say"), 2, 100, () -> 0L), new ArrayList<>(), new ChatLike());
        h.dom().beginTask();
        h.dom().command("say 1");
        assertNull(send(h, "/say 2"));
        assertEquals("QuotaExceededError", send(h, "/say 3"), "호출당 2개");
        h.dom().beginTask();
        assertNull(send(h, "/say 4"), "새 작업이면 다시 센다");
    }
}
