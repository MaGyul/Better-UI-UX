package dev.magyul.betteruiux.core.script;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** 스크립트 전용 스레드: 실행 완료 보장(입력 미루기), 틱 버리기, 최신 이벤트만, 타이머 깨우기, 렌더 스레드와 동시 접근. */
@Timeout(value = 30, unit = TimeUnit.SECONDS)
class ScriptHostThreadingTest {
    private final ScheduledExecutorService scriptThread = Executors.newSingleThreadScheduledExecutor(r -> new Thread(r, "test-script"));
    private final Queue<Runnable> mainQueue = new ConcurrentLinkedQueue<>();

    @AfterEach
    void stop() { scriptThread.shutdownNow(); }

    private void drainMain() {
        for (Runnable r; (r = mainQueue.poll()) != null; ) r.run();
    }

    private void awaitScript() throws Exception { scriptThread.submit(() -> { }).get(5, TimeUnit.SECONDS); }

    private UiDocument doc() throws Exception {
        UiDocument d = UiDocument.parse("<screen><button id=\"b\" x=\"10\" y=\"10\" text=\"go\" onClick=\"script:go\"/><label id=\"t\" text=\"-\"/></screen>",
                new FixedMetrics());
        d.layout(400, 300);
        return d;
    }

    /** 진입점마다 주어진 일을 하는 가짜 런타임(스크립트 스레드에서 불린다). */
    private abstract static class Fake implements ScriptRuntime {
        ScriptDom dom;

        @Override public void load(String name, String source) { }

        @Override public void setDom(ScriptDom d) { this.dom = d; }

        @Override public void close() { }
    }

    @Test
    void inputWaitsUntilTheScriptTaskFinishes() throws Exception {
        UiDocument d = doc();
        CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
        List<String> threads = new ArrayList<>();
        Fake rt = new Fake() {
            @Override public Object invoke(String entry, Object... args) throws ScriptException {
                threads.add(Thread.currentThread().getName());
                entered.countDown();
                try {
                    release.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    throw new ScriptException("interrupted");
                }
                dom.setText(dom.byId("t"), "done");
                return -1.0;
            }
        };
        ScriptHost host = new ScriptHost(d, rt, CommandPolicy.denyAll(), null);
        host.setThreading(scriptThread, mainQueue::add);
        host.init();
        assertTrue(entered.await(5, TimeUnit.SECONDS));
        assertTrue(d.scriptBusy());
        var b = d.query("#b");
        assertTrue(d.mousePressed(b.x() + 1, b.y() + 1, 0), "작업 중의 입력은 큐에 들어간다(소비됨으로 답한다)");
        release.countDown();
        awaitScript();
        assertFalse(d.scriptBusy());
        assertEquals("done", d.query("#t").text());
        assertEquals(List.of("test-script"), threads);
        d.mouseReleased(b.x() + 1, b.y() + 1, 0);                    // 쌓인 누름이 먼저 처리되고 이어서 뗌 → onClick
        awaitScript();
        assertEquals(2, threads.size(), "미뤄 둔 누름과 이번 뗌으로 클릭이 완성된다");
    }

    @Test
    void ticksAreDroppedWhileTheScriptIsStillBusy() throws Exception {
        UiDocument d = doc();
        CountDownLatch release = new CountDownLatch(1);
        List<Object> ticks = new ArrayList<>();
        Fake rt = new Fake() {
            @Override public Object invoke(String entry, Object... args) {
                if (entry.equals("tick")) {
                    synchronized (ticks) { ticks.add(args[0]); }
                    try {
                        release.await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException ignored) {
                        // 테스트 끝
                    }
                }
                return -1.0;
            }
        };
        ScriptHost host = new ScriptHost(d, rt, CommandPolicy.denyAll(), null);
        host.setThreading(scriptThread, mainQueue::add);
        host.tick(1);
        Thread.sleep(50);
        host.tick(2);
        host.tick(3);
        release.countDown();
        awaitScript();
        host.tick(4);
        awaitScript();
        synchronized (ticks) {
            assertEquals(List.of(1.0, 4.0), ticks, "처리 중에 온 틱은 버린다");
        }
    }

    @Test
    void callLatestKeepsOnlyTheNewestEventWhileBusyAndSumsMovement() throws Exception {
        UiDocument d = doc();
        CountDownLatch block = new CountDownLatch(1);
        List<Object> seen = new ArrayList<>();
        Fake rt = new Fake() {
            @Override public Object invoke(String entry, Object... args) {
                if (args.length > 0 && "block".equals(args[0])) {
                    try {
                        block.await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException ignored) {
                        // 끝
                    }
                } else if (entry.equals("mcvCall")) {
                    synchronized (seen) { seen.add(((Map<?, ?>) args[1]).get("movementX")); }
                }
                return -1.0;
            }
        };
        ScriptHost host = new ScriptHost(d, rt, CommandPolicy.denyAll(), null);
        host.setThreading(scriptThread, mainQueue::add);
        host.callFunction("block", Map.of());
        for (int i = 1; i <= 5; i++) host.callLatest("onPointerMove", Map.of("movementX", (double) i), "movementX");
        block.countDown();
        awaitScript();
        synchronized (seen) {
            assertEquals(List.of(15.0), seen, "밀린 이동은 하나로 합쳐지고 이동량은 더해진다");
        }
    }

    @Test
    void timersWakeTheScriptThreadAtTheRequestedDelay() throws Exception {
        UiDocument d = doc();
        CountDownLatch woke = new CountDownLatch(1);
        Fake rt = new Fake() {
            @Override public Object invoke(String entry, Object... args) {
                if (entry.equals("timers")) {
                    woke.countDown();
                    return -1.0;
                }
                return 30.0;                                              // 30ms 뒤 타이머
            }
        };
        ScriptHost host = new ScriptHost(d, rt, CommandPolicy.denyAll(), null);
        host.setThreading(scriptThread, mainQueue::add);
        host.init();
        assertTrue(woke.await(5, TimeUnit.SECONDS), "타이머 진입점이 불렸다");
    }

    @Test
    void timerWakeUpsKeepChainingFromInsideTheTimerEntry() throws Exception {
        UiDocument d = doc();
        CountDownLatch five = new CountDownLatch(5);
        Fake rt = new Fake() {
            @Override public Object invoke(String entry, Object... args) {
                if (entry.equals("timers")) five.countDown();
                return 10.0;                                              // setInterval(…, 10) 처럼 늘 다음 타이머가 있다
            }
        };
        ScriptHost host = new ScriptHost(d, rt, CommandPolicy.denyAll(), null);
        host.setThreading(scriptThread, mainQueue::add);
        host.init();
        assertTrue(five.await(5, TimeUnit.SECONDS), "타이머 진입점 안에서 다음 깨우기가 다시 걸린다");
        host.close();
    }

    @Test
    void closeStopsFurtherCallsWithoutBlocking() throws Exception {
        UiDocument d = doc();
        List<String> calls = new ArrayList<>();
        Fake rt = new Fake() {
            @Override public Object invoke(String entry, Object... args) {
                synchronized (calls) { calls.add(entry); }
                return -1.0;
            }
        };
        ScriptHost host = new ScriptHost(d, rt, CommandPolicy.denyAll(), null);
        host.setThreading(scriptThread, mainQueue::add);
        host.close();
        host.init();
        host.tick(1);
        awaitScript();
        synchronized (calls) {
            assertEquals(List.of(), calls);
        }
    }

    @Test
    void documentChangesAfterCloseDoNotReachTheClosedScriptThread() throws Exception {
        // 8.1-11: 닫힌 뒤 위젯·서버 동기화가 문서를 바꾸면 닫힌 실행기에 execute 해서 RejectedExecutionException 을 던졌다
        UiDocument d = doc();
        AtomicReference<java.util.function.Consumer<Boolean>> observe = new AtomicReference<>();
        List<String> calls = new ArrayList<>();
        Fake rt = new Fake() {
            @Override public void setMutations(java.util.function.Supplier<List<Object[]>> source, java.util.function.Consumer<Boolean> onOff) {
                observe.set(onOff);
            }

            @Override public Object invoke(String entry, Object... args) {
                synchronized (calls) { calls.add(entry); }
                return -1.0;
            }
        };
        ScriptHost host = new ScriptHost(d, rt, CommandPolicy.denyAll(), null);
        host.setThreading(scriptThread, mainQueue::add);
        observe.get().accept(true);                                   // 스크립트가 MutationObserver 를 켰다
        d.query("#t").setAttr("text", "before");
        awaitScript();
        synchronized (calls) {
            assertEquals(List.of("mutations"), calls, "열려 있을 때의 바깥 변경은 스크립트로 간다");
        }
        host.close();
        scriptThread.shutdown();                                      // ScriptBridge.Attached.close 와 같은 순서
        d.query("#t").setAttr("text", "after");                       // 예전에는 여기서 RejectedExecutionException
        assertEquals("after", d.query("#t").attr("text"));
        synchronized (calls) {
            assertEquals(List.of("mutations"), calls);
        }
        java.lang.reflect.Field f = UiDocument.class.getDeclaredField("mutationListener");
        f.setAccessible(true);
        org.junit.jupiter.api.Assertions.assertNull(f.get(d), "닫으면 문서의 변경 리스너를 떼어 낸다(닫힌 호스트가 문서에 남지 않는다)");
    }

    @Test
    void aChangeRacingTheExecutorShutdownIsDropped() throws Exception {
        // 8.1-11: 닫힘 검사와 실행기 종료 사이(다른 스레드가 막 닫음)에 온 변경도 바꾼 스레드에서 던지지 않는다
        UiDocument d = doc();
        AtomicReference<java.util.function.Consumer<Boolean>> observe = new AtomicReference<>();
        Fake rt = new Fake() {
            @Override public void setMutations(java.util.function.Supplier<List<Object[]>> source, java.util.function.Consumer<Boolean> onOff) {
                observe.set(onOff);
            }

            @Override public Object invoke(String entry, Object... args) { return -1.0; }
        };
        ScriptHost host = new ScriptHost(d, rt, CommandPolicy.denyAll(), null);
        java.util.concurrent.atomic.AtomicInteger rejected = new java.util.concurrent.atomic.AtomicInteger();
        host.setThreading(r -> {                                      // 호스트는 아직 열려 있지만 실행기는 이미 닫혔다
            rejected.incrementAndGet();
            throw new java.util.concurrent.RejectedExecutionException("shut down");
        }, mainQueue::add);
        observe.get().accept(true);
        d.query("#t").setAttr("text", "racing");
        assertEquals("racing", d.query("#t").attr("text"));
        assertEquals(1, rejected.get(), "깨우기를 시도했고 거절은 삼켰다");
        host.close();
    }

    @Test
    void renderThreadPaintsWhileTheScriptWritesWithoutErrors() throws Exception {
        UiDocument d = UiDocument.parse("<screen><panel id=\"p\"/></screen>", new FixedMetrics());
        d.layout(400, 300);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Fake rt = new Fake() {
            @Override public Object invoke(String entry, Object... args) {
                try {
                    int p = dom.byId("p");
                    for (int i = 0; i < 300; i++) {
                        int c = dom.create("label");
                        dom.setText(c, "x" + i);
                        dom.insertBefore(p, c, 0);
                        dom.rect(c);
                        if (i % 3 == 0) dom.remove(c);
                    }
                } catch (Throwable t) {
                    failure.set(t);
                }
                return -1.0;
            }
        };
        ScriptHost host = new ScriptHost(d, rt, CommandPolicy.denyAll(), null);
        host.setThreading(scriptThread, mainQueue::add);
        for (int round = 0; round < 5; round++) host.init();
        dev.magyul.betteruiux.api.UiGfx gfx = (dev.magyul.betteruiux.api.UiGfx) java.lang.reflect.Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[] {dev.magyul.betteruiux.api.UiGfx.class}, (px, m, a) -> {
                    if (m.isDefault()) return java.lang.reflect.InvocationHandler.invokeDefault(px, m, a);
                    Class<?> r = m.getReturnType();
                    if (r == boolean.class) return false;
                    if (r == int.class) return 0;
                    if (r == long.class) return 0L;
                    if (r == float.class) return 0f;
                    if (r == double.class) return 0.0;
                    return null;
                });
        var finished = scriptThread.submit(() -> { });                // 위의 init 다섯 개가 끝나면 끝난다(단일 스레드, 순서대로)
        long end = System.currentTimeMillis() + 20_000;
        while (!finished.isDone() && System.currentTimeMillis() < end) {
            drainMain();                                              // 스크립트가 맡긴 강제 레이아웃을 렌더 스레드로서 처리한다
            d.paint(gfx, 5, 5);
            d.mouseScrolled(5, 5, 1);
            // 프레임 사이: 게임의 렌더 스레드는 문서 락을 놓고 다음 프레임을 기다린다. 쉬지 않고 락을 다시 잡으면 공정하지 않은 락이
            // 스크립트 스레드를 굶겨(Windows 스케줄러에 따라) 1500번의 강제 레이아웃 왕복이 20초를 넘는다.
            java.util.concurrent.locks.LockSupport.parkNanos(200_000);
        }
        awaitScript();
        drainMain();
        d.paint(gfx, 5, 5);
        assertEquals(null, failure.get());
        assertEquals(1000, d.query("#p").children().size(), "300 x 5 중 1/3 은 지웠다");
    }
}
