package dev.magyul.betteruiux.neoforge.mixin;

import dev.magyul.betteruiux.mc26.hud.HudInput;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * HUD 마우스 키를 누르고 있는 동안 휠을 HUD 문서로 보낸다({@link HudInput}). 처음(HEAD)에서 가로채야 모든 휠 값이 온다:
 * NeoForge 의 {@code InputEvent.MouseScrollingEvent} 는 바닐라가 핫바 휠 값을 모아 한 칸이 되었을 때만 불려서, 한 칸보다 작은
 * 값(감도가 1 보다 작거나, 터치패드)을 놓치고 그 한 번의 값만 준다. Fabric 의 같은 믹스인과 똑같이 동작한다.
 * 버튼은 바닐라 처리보다 먼저 오는 {@code InputEvent.MouseButton.Pre} 로 받는다.
 */
@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void betteruiux$hudScroll(long handle, double xOffset, double yOffset, CallbackInfo ci) {
        if (HudInput.onScroll(handle, xOffset, yOffset)) ci.cancel();
    }
}
