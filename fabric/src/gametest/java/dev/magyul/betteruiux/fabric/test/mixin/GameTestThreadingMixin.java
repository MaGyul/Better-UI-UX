package dev.magyul.betteruiux.fabric.test.mixin;

import net.fabricmc.fabric.impl.client.gametest.threading.ThreadingImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fabric client GameTest 시작 교착을 막는다(fabric-client-gametest-api-v1 6.0.x 의 경쟁).
 * <p>
 * {@code ThreadingImpl.runTestThread} 는 클라이언트 틱 안에서 테스트 스레드를 띄우고, 테스트 스레드는 <em>뜬 뒤에야</em>
 * {@code PHASER.register()} 한다. 그 등록이 클라이언트의 다음 {@code postRunTasks} 보다 늦으면 클라이언트는 혼자 TEST 단계를 지나
 * ({@code testThread != null} 이므로) {@code CLIENT_SEMAPHORE} 에서 일을 기다리고, 늦게 등록한 테스트 스레드는 한 단계 뒤에서
 * 페이저로 클라이언트를 기다린다. 둘 다 서로를 기다려 게임이 "응답 없음" 이 되고 로그는 시작 줄(FFmpeg 준비됨)에서 멈췄다.
 * 스레드 덤프: Render thread 는 {@code Minecraft.postRunTasks → Semaphore.acquire}, Test thread 는
 * {@code ThreadingImpl.enterPhase ← runTestThread 람다}(CPU 0ms).
 * <p>
 * 고침: {@code runTestThread} 가 돌아오기 전에(아직 클라이언트 틱 안이라 클라이언트는 페이저에 도착하지 않는다) 테스트 스레드가 등록할 때까지
 * 기다린다. 그러면 테스트 스레드는 늘 다음 TEST 단계 앞에서 등록하고, 클라이언트와 함께 그 단계로 들어간다. GameTest 소스 세트에만 있다(배포 jar 에는 없다).
 */
@Mixin(value = ThreadingImpl.class, remap = false)
public abstract class GameTestThreadingMixin {
    @Unique
    private static int betteruiux$partiesBefore;

    @Inject(method = "runTestThread", at = @At("HEAD"), remap = false)
    private static void betteruiux$countParties(Runnable testRunner, CallbackInfo ci) {
        betteruiux$partiesBefore = ThreadingImpl.PHASER.getRegisteredParties();
    }

    @Inject(method = "runTestThread", at = @At("RETURN"), remap = false)
    private static void betteruiux$awaitTestThreadRegistered(Runnable testRunner, CallbackInfo ci) {
        long start = System.nanoTime(), deadline = start + 30_000_000_000L;               // 30초: 스레드가 끝내 뜨지 않으면 원래 동작으로 둔다
        while (ThreadingImpl.PHASER.getRegisteredParties() <= betteruiux$partiesBefore && ThreadingImpl.testThread != null
                && System.nanoTime() < deadline) {
            try {
                Thread.sleep(1);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
        org.slf4j.LoggerFactory.getLogger("better_uiux").info("[better-uiux-test] GameTest thread registered after {} ms (parties {} -> {})",
                (System.nanoTime() - start) / 1_000_000, betteruiux$partiesBefore, ThreadingImpl.PHASER.getRegisteredParties());
    }
}
