package dev.magyul.betteruiux.mc26.screen;

import dev.magyul.betteruiux.core.doc.UiDocument;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * 스크립트가 사용자 동작을 대신하는 일(인벤토리 바꾸기 등)을 해도 되는지 가른다(code-issues 8.1-14).
 * 받는 문서: 방금(5초 안) 실제 사용자 입력을 받은 문서({@link UiDocument#hasRecentUserInput()}), 또는 지금 화면의 문서.
 * 단 지금 화면이라도 <b>사용자 동작 없이 스크립트가 연 화면</b>(HUD 의 {@code game.openScreen} 등)이면 실제 입력이 있어야 한다.
 * 그러지 않으면 HUD 가 화면 하나를 열고 그 화면의 스크립트로 입력 없이 아이템을 버릴 수 있다. 렌더 스레드에서만.
 */
public final class UserActivation {
    /** 사용자 동작 없이 스크립트가 연 화면. 화면이 닫혀 버려지면 저절로 빠진다. */
    private static final Set<Screen> UNTRUSTED = Collections.newSetFromMap(new WeakHashMap<>());
    /** 0 보다 크면 지금 만들어지는 UI 화면은 사용자 동작 없이 열린 것이다({@link #open}). */
    private static int untrustedOpens;

    private UserActivation() {}

    /**
     * {@code d} 의 스크립트가 사용자 동작으로 인정되는 일을 해도 되는가. 문서 없는 세션은 늘 false 고, HUD 는 HUD 마우스 키를 누른 채
     * 실제로 누른 뒤에만 true 다({@link dev.magyul.betteruiux.mc26.hud.HudInput}).
     */
    public static boolean allowed(UiDocument d) {
        if (d == null) return false;
        if (d.hasRecentUserInput()) return true;
        Screen s = Minecraft.getInstance().gui.screen();
        return s instanceof UiHostScreen h && h.document() == d && !UNTRUSTED.contains(s);
    }

    /**
     * 스크립트가 화면을 연다: {@code trusted} 가 false(연 문서가 {@link #allowed} 를 지나지 못함)면 {@code open} 안에서 만들어진 UI 화면
     * (팩 화면, 바닐라 화면을 대신한 대체 화면)을 사용자 동작 없이 열린 화면으로 적는다. {@code open} 은 화면을 곧바로 만들어야 한다.
     */
    public static void open(boolean trusted, Runnable open) {
        if (trusted) {
            open.run();
            return;
        }
        untrustedOpens++;
        try {
            open.run();
        } finally {
            untrustedOpens--;
        }
    }

    /** UI 화면({@link UiScreen}, {@link UiContainerScreen})이 만들어질 때 부른다. */
    static void created(Screen s) {
        if (untrustedOpens > 0) UNTRUSTED.add(s);
    }

    /** {@code s} 가 사용자 동작 없이 스크립트가 연 화면인가(GameTest 용). */
    public static boolean openedWithoutUserInput(Screen s) { return s != null && UNTRUSTED.contains(s); }
}
