package dev.magyul.betteruiux.fabric.test;

import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.script.CommandPolicy;
import dev.magyul.betteruiux.core.script.ScriptDom.DomError;
import dev.magyul.betteruiux.core.script.ScriptHost;
import dev.magyul.betteruiux.core.script.ScriptRuntime;
import dev.magyul.betteruiux.core.script.api.ModuleContext;
import dev.magyul.betteruiux.core.script.api.ModuleOrigin;
import dev.magyul.betteruiux.core.script.api.ModulePolicy;
import dev.magyul.betteruiux.core.script.api.ScriptModule;
import dev.magyul.betteruiux.core.script.api.ScriptModules;
import dev.magyul.betteruiux.mc26.render.McTextMetrics;
import dev.magyul.betteruiux.mc26.script.module.ChatModule;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * 진짜 {@code uiux:chat} 모듈(code-issues 8.1-4, 8.1-13). 월드 없이(타이틀 화면) 돈다: 정책을 통과한 줄은 보내려다 "접속 안 됨"
 * ({@code InvalidStateError}), 막힌 줄은 {@code NotAllowedError}/{@code QuotaExceededError} 라 둘을 이름으로 가른다.
 * <ul>
 *   <li>{@code send} 가 문서의 정책(허용 목록, 호출당 한도, 채팅 한도, 글자 검사)을 쓴다.</li>
 *   <li>렌더 스레드가 세션을 넣기 전에 문서가 닫히면 그 세션은 새 메시지를 받지 않는다(남지 않는다).</li>
 * </ul>
 */
@SuppressWarnings("UnstableApiUsage")
public class ChatModuleClientGameTest implements FabricClientGameTest {
    /** 전역 {@code [scripting] commands} 에 있을 리 없는 이름: 문서의 허용 목록을 쓸 때만 통과한다. */
    private static final String ROOT = "gtchatroot";

    @Override
    public void runTest(ClientGameTestContext ctx) {
        ctx.runOnClient(ChatModuleClientGameTest::sendUsesTheDocumentPolicy);
        closedBeforeTheRenderThreadAddsStaysOut(ctx);
    }

    private static void sendUsesTheDocumentPolicy(Minecraft mc) {
        check(mc.getConnection() == null, "월드 없이 돌아야 통과한 줄을 InvalidStateError 로 가를 수 있다");
        ScriptHost h = host(mc, new CommandPolicy(Set.of(ROOT), 8, 20, System::nanoTime));
        try {
            h.dom().beginTask();
            check("InvalidStateError".equals(send(h, "/" + ROOT + " hi")), "문서의 허용 목록에 있는 명령은 통과한다(전역 설정이 아니라)");
            check("NotAllowedError".equals(send(h, "/give @s diamond")), "허용 목록 밖");
            check("NotAllowedError".equals(send(h, "/" + ROOT + " §cHi")), "명령의 § 는 서버가 킥한다");
            for (int i = 2; i <= 8; i++) check("InvalidStateError".equals(send(h, "/" + ROOT + " " + i)), "호출당 8개까지: " + i);
            check("QuotaExceededError".equals(send(h, "/" + ROOT + " 9")), "9번째 명령은 호출당 한도에 걸린다");

            h.dom().beginTask();
            check("NotAllowedError".equals(send(h, "§cred")), "채팅의 § 는 서버가 킥한다");
            check("NotAllowedError".equals(send(h, "a\u007fb")), "DEL");
            List<String> results = new ArrayList<>();
            for (int i = 0; i < 15; i++) results.add(send(h, "hi " + i));                  // 처리기 하나의 반복문
            long passed = results.stream().filter("InvalidStateError"::equals).count();
            check(passed == CommandPolicy.ChatThrottle.BURST, "채팅은 한 번에 5개까지(바닐라는 10개면 킥): " + results);
        } finally {
            h.close();
        }
    }

    private static void closedBeforeTheRenderThreadAddsStaysOut(ClientGameTestContext ctx) {
        FakeContext closedCtx = new FakeContext(), liveCtx = new FakeContext();
        ScriptModule.Session closed = new ChatModule().open(closedCtx);
        closed.close();                                                                    // 렌더 스레드가 넣기 전에 문서가 닫혔다
        ScriptModule.Session live = new ChatModule().open(liveCtx);
        try {
            check(closedCtx.later.size() == 1 && liveCtx.later.size() == 1, "세션은 렌더 스레드에서 넣는다");
            ctx.runOnClient(mc -> {
                closedCtx.later.forEach(Runnable::run);                                    // 이제야 렌더 스레드가 돈다
                liveCtx.later.forEach(Runnable::run);
            });
            ctx.waitTicks(2);
            ctx.runOnClient(mc -> mc.gui.hud.getChat().addClientSystemMessage(Component.literal("gt chat session")));
            for (int t = 0; t < 40 && liveCtx.events.isEmpty(); t++) ctx.waitTick();
            check(!liveCtx.events.isEmpty(), "열린 세션은 새 메시지를 받는다(시험이 제대로 도는지)");
            check(closedCtx.events.isEmpty(), "닫힌 세션은 남지 않아 메시지를 받지 않는다: " + closedCtx.events);
        } finally {
            live.close();
        }
    }

    private static ScriptHost host(Minecraft mc, CommandPolicy policy) {
        try {
            UiDocument d = UiDocument.parse("<screen><label/></screen>", new McTextMetrics(mc.font));
            ScriptHost h = new ScriptHost(d, new NoRuntime(), policy, line -> { });
            ScriptModules reg = new ScriptModules();
            reg.register(new ChatModule());
            h.setModules(reg, ModulePolicy.allowAll(), ModuleOrigin.local("gt"));
            h.modules().require("uiux:chat");
            return h;
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    /** @return 스크립트가 받을 오류 이름(오류가 없으면 null). */
    private static String send(ScriptHost h, String text) {
        try {
            h.modules().call("uiux:chat", "send", List.of(text));
            return null;
        } catch (DomError e) {
            return e.domName();
        }
    }

    private static final class NoRuntime implements ScriptRuntime {
        @Override public void load(String name, String source) { }

        @Override public Object invoke(String entry, Object... args) { return null; }

        @Override public void close() { }
    }

    /** onRenderLater 를 모아 두고(테스트가 나중에 돌린다) emit 을 적는 문맥. */
    private static final class FakeContext implements ModuleContext {
        final List<Runnable> later = new CopyOnWriteArrayList<>();
        final List<String> events = new CopyOnWriteArrayList<>();

        @Override public ModuleOrigin origin() { return ModuleOrigin.local("gt"); }

        @Override public UiDocument document() { return null; }

        @Override public void admitCommand(String line) { throw new DomError("NotAllowedError", "test"); }

        @Override public void admitChat(String text) { throw new DomError("NotAllowedError", "test"); }

        @Override public void emit(String event, Object payload) { events.add(event + ":" + payload); }

        @Override public <T> T onRender(Callable<T> job) {
            try {
                return job.call();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }

        @Override public Async async() { throw new UnsupportedOperationException(); }

        @Override public void onRenderLater(Runnable job) { later.add(job); }

        @Override public int handle(Object value) { return 0; }

        @Override public Object resolve(int id) { return null; }

        @Override public void release(int id) { }
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
