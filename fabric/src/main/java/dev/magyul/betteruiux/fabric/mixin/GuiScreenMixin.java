package dev.magyul.betteruiux.fabric.mixin;

import dev.magyul.betteruiux.mc26.screen.ScreenReplacer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * 화면이 열리기 직전에 UI 팩의 화면으로 바꿔 끼울 기회를 준다({@link ScreenReplacer#intercept}).
 * 직접 연 화면(HEAD)과, 월드 밖에서 null 을 열 때 바닐라가 대신 만드는 타이틀/사망/채팅 화면(지역 변수에 저장되는 곳) 둘 다 잡는다.
 */
@Mixin(Gui.class)
abstract class GuiScreenMixin {
    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen betteruiux$replaceOpened(Screen screen) {
        return ScreenReplacer.intercept(screen);
    }

    @ModifyVariable(method = "setScreen", at = @At("STORE"), argsOnly = true)
    private Screen betteruiux$replaceSubstituted(Screen screen) {
        return ScreenReplacer.intercept(screen);
    }
}
