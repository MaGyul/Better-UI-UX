package dev.magyul.betteruiux.fabric.mixin;

import dev.magyul.betteruiux.mc26.hud.HudInput;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * HUD 마우스 키를 누르고 있는 동안 마우스 버튼과 휠을 HUD 문서로 보낸다({@link HudInput}). 처음(HEAD)에서 가로채야
 * 화면이 없을 때의 마우스 잡기·공격/사용 키·핫바 휠이 일어나지 않는다.
 */
@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
    private void betteruiux$hudButton(long handle, MouseButtonInfo info, int action, CallbackInfo ci) {
        if (HudInput.onButton(handle, info, action)) ci.cancel();
    }

    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void betteruiux$hudScroll(long handle, double xOffset, double yOffset, CallbackInfo ci) {
        if (HudInput.onScroll(handle, xOffset, yOffset)) ci.cancel();
    }
}
