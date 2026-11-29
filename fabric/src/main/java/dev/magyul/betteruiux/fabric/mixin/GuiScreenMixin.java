package dev.magyul.betteruiux.fabric.mixin;

import dev.magyul.betteruiux.mc26.screen.ScreenClosing;
import dev.magyul.betteruiux.mc26.screen.ScreenReplacer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 화면이 열리기 직전에 UI 팩의 화면으로 바꿔 끼울 기회를 준다({@link ScreenReplacer#intercept}).
 * 직접 연 화면(HEAD)과, 월드 밖에서 null 을 열 때 바닐라가 대신 만드는 타이틀/사망/채팅 화면(지역 변수에 저장되는 곳) 둘 다 잡는다.
 * 팩 화면이 게임으로 닫힐 때 닫힘 애니메이션이 있으면 닫기를 미룬다({@link ScreenClosing#deferToGame}, docs/close-anim-plan.md).
 */
@Mixin(Gui.class)
abstract class GuiScreenMixin {
    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void betteruiux$deferClose(Screen screen, CallbackInfo ci) {
        if (ScreenClosing.deferToGame(screen)) ci.cancel();
    }

    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen betteruiux$replaceOpened(Screen screen) {
        return ScreenReplacer.intercept(screen);
    }

    @ModifyVariable(method = "setScreen", at = @At("STORE"), argsOnly = true)
    private Screen betteruiux$replaceSubstituted(Screen screen) {
        return ScreenReplacer.intercept(screen);
    }
}
