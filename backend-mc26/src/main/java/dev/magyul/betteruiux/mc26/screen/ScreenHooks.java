package dev.magyul.betteruiux.mc26.screen;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/**
 * 로더(Fabric/NeoForge)마다 다른 화면 이벤트를 부르는 창구. 대체한 화면이 그림자 화면(원래 바닐라 화면)의 모드 이벤트를 대신 일으킬 때 쓴다:
 * 다른 모드가 그 화면 위에 그리는 오버레이와 tick 훅이 계속 돌게 한다. 로더 진입점이 {@link #install} 로 구현을 넣는다.
 */
public final class ScreenHooks {
    private ScreenHooks() {}

    public interface Impl {
        /** 화면을 다 그린 뒤의 모드 이벤트(Fabric {@code ScreenEvents.afterExtract}, NeoForge {@code ScreenEvent.Render.Post}). */
        default void afterExtract(Screen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) { }

        /**
         * 화면의 내용 뒤, 든 아이템·툴팁 앞의 모드 이벤트(NeoForge {@code ScreenEvent.Render.Foreground}, Fabric 에는 없다). 바닐라 순서를 다시 짠
         * 레시피 책 분기({@code UiContainerScreen.extractRenderState})가 부른다.
         */
        default void foreground(Screen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) { }

        default void beforeTick(Screen screen) { }

        default void afterTick(Screen screen) { }

        /** 화면이 닫힐 때의 모드 이벤트(Fabric {@code ScreenEvents.remove}, NeoForge {@code ScreenEvent.Closing}). */
        default void removed(Screen screen) { }

        /** 클래스를 가진 모드의 id(모르면 빈 문자열). 외래 위젯의 출처를 알려 줄 때 쓴다. */
        default String modOf(Class<?> type) { return ""; }
    }

    private static volatile Impl impl = new Impl() { };

    public static void install(Impl i) { impl = i == null ? new Impl() { } : i; }

    static Impl get() { return impl; }
}
