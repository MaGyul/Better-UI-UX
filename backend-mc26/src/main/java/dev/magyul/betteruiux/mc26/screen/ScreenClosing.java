package dev.magyul.betteruiux.mc26.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * 화면 닫힘 애니메이션(docs/close-anim-plan.md). 일반 팩 화면({@link UiScreen})이 게임으로 닫히려는 {@code Gui.setScreen(null)} 을
 * 로더 믹스인이 이리 보내면, 문서가 닫힘 애니메이션을 쓸 때 닫기를 미루고 루트에 {@code closing} 을 붙인다. 애니메이션이 끝나면
 * {@link #finish} 가 다음 프레임 처음에 우회 표시와 함께 {@code setScreen(null)} 을 다시 부른다.
 *
 * <p>Esc, 문서의 close 동작, {@code screen.close()/back()}, {@code game.resume()}, 바닐라 버튼에 묶인 "게임으로 돌아가기" 가 모두
 * 결국 {@code setScreen(null)} 로 오므로 길목 하나에서 잡는다. 다른 화면으로 가기, 월드 밖, 사망은 건드리지 않는다. 컨테이너 화면은 서버에 닫기가 이미 간 뒤에만 미룬다(계획 2단계).
 */
public final class ScreenClosing {
    private ScreenClosing() {}

    /** {@link #finish} 가 다시 부르는 {@code setScreen(null)} 은 미루지 않는다. */
    private static boolean bypass;

    /**
     * {@code Gui.setScreen} 의 맨 앞(로더 믹스인). 이 열기를 미뤘으면 true(호출을 취소한다). 렌더 스레드에서.
     */
    public static boolean deferToGame(Screen next) {
        boolean deferred = deferToGame0(next);
        if (next == null && !deferred) ScreenClose.wentToGame = true;   // 미루지 않은 "게임으로" 닫기(closeLikeOriginal 이 본다, code-issues 8.11-2)
        return deferred;
    }

    private static boolean deferToGame0(Screen next) {
        if (next != null || bypass) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.player.isDeadOrDying()) return false;   // 월드 밖이면 타이틀, 죽었으면 사망 화면으로 간다
        if (mc.gui.screen() instanceof UiScreen s) return s.beginClosing();
        if (mc.gui.screen() instanceof UiContainerScreen c) return c.beginClosing();             // 서버에 닫기가 이미 갔을 때만(계획 2단계)
        return false;
    }

    /** 다음 프레임 처음에(그리기 중에 화면을 바꾸지 않게) {@code screen} 을 닫는다. 그사이 다른 화면이 됐으면 아무것도 하지 않는다. */
    static void finishLater(Screen screen) {
        Minecraft mc = Minecraft.getInstance();
        mc.schedule(() -> {
            if (mc.gui.screen() == screen) finishNow(mc);
        });
    }

    /** 지금 게임으로 닫는다(Esc 를 한 번 더 눌렀다). 미뤘던 닫기의 나머지(커서·제작 칸 돌려놓기)도 한다. */
    static void finishNow(Minecraft mc) {
        ScreenClose.returnCursor(mc);   // 미루는 동안 원래 닫기 경로는 화면이 남아 있어 돌려놓기를 건너뛰었을 수 있다(커서가 비면 아무것도 안 보낸다)
        bypass = true;
        try {
            mc.gui.setScreen(null);
        } finally {
            bypass = false;
        }
    }
}
