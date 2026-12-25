package dev.magyul.betteruiux.fabric.mixin;

import dev.magyul.betteruiux.mc26.render.RenderFrames;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 프레임 끝: GUI 를 다 그린 뒤(모아 둔 그리기 명령을 모두 쓴 뒤) 캐시가 쓰지 않은 텍스처·파이프라인을 정리하게 알린다({@link RenderFrames}).
 * NeoForge 는 같은 자리의 {@code RenderFrameEvent.Post} 를 쓴다.
 */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void betteruiux$endFrame(CallbackInfo ci) {
        RenderFrames.endFrame();
    }

    /** UI Display(F13): 주 GUI 를 다 그린 직후, GUI 용 라이트맵이 아직 켜져 있을 때 표면(텍스처)을 그린다. */
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/GuiRenderer;endFrame()V", shift = At.Shift.AFTER))
    private void betteruiux$drawSurfaces(CallbackInfo ci) {
        dev.magyul.betteruiux.mc26.render.SurfaceRenderer.afterGui();
    }
}
