package dev.magyul.betteruiux.core.script;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

/**
 * 명령 정책: 채팅·명령 글자 검사, 채팅 한도(바닐라 도배 킥보다 낮게), 문서끼리 같이 쓰는 한도({@link CommandPolicy#shared}),
 * 스크립트 명령과 {@code uiux:chat} 같은 모듈이 한 문서의 정책을 같이 쓰는지. 가짜 시계로 돈다({@code shared} 만 진짜 시계).
 * 실제 {@code uiux:chat} 모듈은 Fabric GameTest {@code ChatModuleClientGameTest} 가 확인한다.
 */
class CommandPolicyTest {
    private static final long SECOND = 1_000_000_000L;

    @Test
    void chatRejectsControlCharactersAndSectionSign() {
        CommandPolicy p = new CommandPolicy(Set.of(), 8, 20, () -> 0L);
        assertNull(p.checkChat("hello world"));
        assertNotNull(p.checkChat("a\nb"), "줄바꿈");
        assertNotNull(p.checkChat("a\u0000b"));
        assertNotNull(p.checkChat("a\u007fb"), "DEL");
        assertNotNull(p.checkChat("§cred"), "§ 는 서버가 받지 않는다(킥)");
        assertNotNull(p.checkChat(" "));
        assertNotNull(p.checkChat("x".repeat(CommandPolicy.MAX_LINE + 1)));
    }

    @Test
    void commandsRejectSectionSignAndDel() {
        CommandPolicy p = new CommandPolicy(Set.of("say"), 8, 20, () -> 0L);
        assertNotNull(p.check("say §cHi"), "명령 패킷도 서버가 같은 글자 검사로 킥한다");
        assertNotNull(p.check("/say §cHi"));
        assertNotNull(p.check("say a\u007fb"), "DEL");
        assertNull(p.check("say hi"));
    }

    @Test
    void chatAllowsABurstOfFiveThenOneEveryTwoSeconds() {
        long[] now = {0};
        CommandPolicy p = new CommandPolicy(Set.of(), 8, 20, () -> now[0]);
        int sent = 0;
        for (int i = 0; i < 15; i++) if (p.checkChat("hi") == null) sent++;   // 처리기 하나의 반복문
        assertEquals(CommandPolicy.ChatThrottle.BURST, sent, "바닐라는 한 번에 10개면 킥한다: 그 절반까지만");
        now[0] += 2 * SECOND;
        assertNull(p.checkChat("2초 뒤"), "2초에 하나씩 다시 생긴다(바닐라가 빼는 1초에 하나보다 느리게)");
        assertNotNull(p.checkChat("또"));
        now[0] += SECOND;
        assertNotNull(p.checkChat("1초 뒤"), "2초가 안 됐다");
        now[0] += 10 * SECOND;
        sent = 0;
        for (int i = 0; i < 15; i++) if (p.checkChat("hi") == null) sent++;
        assertEquals(CommandPolicy.ChatThrottle.BURST, sent, "오래 쉬어도 한 번에 쓸 수 있는 것은 5개");
    }

    @Test
    void chatHasItsOwnLimitApartFromCommands() {
        long[] now = {0};
        CommandPolicy p = new CommandPolicy(Set.of("say"), 8, 3, () -> now[0]);
        assertNull(p.check("say 1"));
        assertNull(p.check("say 2"));
        assertNull(p.check("say 3"));
        assertNotNull(p.check("say 4"), "명령은 초당 3개");
        assertNull(p.checkChat("hi"), "채팅은 따로 센다");
        now[0] += SECOND;
        assertNull(p.check("say 5"), "1초가 지나면 다시 허용");
    }

    @Test
    void denyAllStillLimitsChat() {
        CommandPolicy deny = CommandPolicy.denyAll();
        assertNotNull(deny.check("say hi"), "명령은 모두 거절");
        int sent = 0;
        while (deny.checkChat("spam") == null && sent < 1000) sent++;
        assertTrue(sent >= CommandPolicy.ChatThrottle.BURST && sent <= CommandPolicy.ChatThrottle.BURST + 1,
                "허용 목록이 없는 문서도 채팅은 한 번에 5개까지: " + sent);
    }

    @Test
    void policiesWithTheSameLimitersCountTogether() {
        long[] now = {0};
        CommandPolicy.RateWindow window = new CommandPolicy.RateWindow(3, () -> now[0]);
        CommandPolicy.ChatThrottle chat = new CommandPolicy.ChatThrottle(() -> now[0]);
        CommandPolicy first = new CommandPolicy(Set.of("say"), 8, window, chat);
        CommandPolicy reopened = new CommandPolicy(Set.of("say"), 8, window, chat);     // 같은 화면을 다시 연 새 문서
        assertNull(first.check("say 1"));
        assertNull(first.check("say 2"));
        assertNull(reopened.check("say 3"));
        assertNotNull(reopened.check("say 4"), "새 문서도 창을 새로 받지 않는다");
        for (int i = 0; i < CommandPolicy.ChatThrottle.BURST; i++) assertNull(first.checkChat("hi " + i));
        assertNotNull(reopened.checkChat("hi"), "채팅 한도도 같이 쓴다");
    }

    @Test
    void sharedPoliciesShareTheLimitsAcrossDocuments() {
        // 진짜 시계: 한 쪽을 다 쓴 사이에 창이 바뀌면(드물다) 다시 해 본다. 같이 쓰지 않으면 몇 번을 해도 새 정책은 늘 허용한다.
        assertTrue(exhaustedForTheOther(p -> p.check("say x") == null, p -> p.check("give x") == null),
                "다른 문서의 shared 정책도 같은 명령 창을 쓴다");
        assertTrue(exhaustedForTheOther(p -> p.checkChat("hi") == null, p -> p.checkChat("hi") == null),
                "다른 문서의 shared 정책도 같은 채팅 한도를 쓴다");
    }

    private static boolean exhaustedForTheOther(Predicate<CommandPolicy> useFirst, Predicate<CommandPolicy> trySecond) {
        for (int attempt = 0; attempt < 3; attempt++) {
            CommandPolicy first = CommandPolicy.shared(Set.of("say"));
            int n = 0;
            while (useFirst.test(first) && n < 1000) n++;
            if (n >= 1000) return false;
            if (!trySecond.test(CommandPolicy.shared(Set.of("give")))) return true;
        }
        return false;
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
        assertEquals("NotAllowedError", send(h, "/say §cHi"), "§ 는 명령에서도 거절");
        h.dom().command("say 1");
        assertNull(send(h, "/say 2"));
        assertNull(send(h, "hello"), "채팅은 명령 창을 쓰지 않는다");
        assertNull(send(h, "/say 3"));
        assertEquals("NotAllowedError", send(h, "/say 4"), "스크립트 명령·모듈 명령이 한 창: 초당 3개");
        assertNull(send(h, "more chat"));
        assertThrows(DomError.class, () -> h.dom().command("say 5"));
        now[0] += SECOND;
        assertNull(send(h, "/say 6"));
        assertEquals(List.of("say 1"), commands, "모듈 쪽은 세기만 하고 실행은 모듈이 한다");
    }

    @Test
    void moduleChatUsesTheDocumentChatLimit() throws Exception {
        ScriptHost h = host(new CommandPolicy(Set.of(), 8, 20, () -> 0L), new ArrayList<>(), new ChatLike());
        h.dom().beginTask();
        assertEquals("NotAllowedError", send(h, "§cred"));
        int sent = 0;
        for (int i = 0; i < 15; i++) if (send(h, "hi") == null) sent++;
        assertEquals(CommandPolicy.ChatThrottle.BURST, sent);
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

    /** 게임 안 정책(shared)의 명령은 바닐라 킥(한 번에 10개) 아래로 묶인다: 한 번에 8개, 그 뒤 2초에 하나. */
    @Test
    void sharedCommandsStayBelowTheVanillaKick() {
        CommandPolicy p = CommandPolicy.shared(Set.of("say"));
        int sent = 0;
        for (int i = 0; i < 40; i++) if (p.check("say " + i) == null) sent++;
        assertTrue(sent <= CommandPolicy.ChatThrottle.COMMAND_BURST, "바닐라는 명령 10개에 내보낸다: " + sent);
    }
}
