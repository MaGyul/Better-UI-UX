package dev.magyul.betteruiux.neoforge.mixin;

import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 프레임 끝({@code RenderFrames.endFrame})은 {@code RenderFrameEvent.Post} 를 쓴다. 여기는 이벤트가 없는 자리만 건다. */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    /** UI Display(F13): 주 GUI 를 다 그린 직후, GUI 용 라이트맵이 아직 켜져 있을 때 표면(텍스처)을 그린다. */
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/GuiRenderer;endFrame()V", shift = At.Shift.AFTER))
    private void betteruiux$drawSurfaces(CallbackInfo ci) {
        dev.magyul.betteruiux.mc26.render.SurfaceRenderer.afterGui();
    }
}
