package dev.magyul.betteruiux.neoforge.mixin;

import dev.magyul.betteruiux.mc26.screen.ScreenClosing;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 팩 화면이 게임으로 닫힐 때 닫힘 애니메이션이 있으면 닫기를 미룬다({@link ScreenClosing#deferToGame}, docs/close-anim-plan.md).
 * NeoForge 의 {@code ScreenEvent} 는 null(게임으로) 열기를 알리지 않아 믹스인으로 잡는다. Fabric 의 같은 이름 믹스인과 같다.
 */
@Mixin(Gui.class)
abstract class GuiScreenMixin {
    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void betteruiux$deferClose(Screen screen, CallbackInfo ci) {
        if (ScreenClosing.deferToGame(screen)) ci.cancel();
    }
}
