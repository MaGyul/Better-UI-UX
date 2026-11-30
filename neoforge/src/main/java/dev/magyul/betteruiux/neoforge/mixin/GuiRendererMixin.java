package dev.magyul.betteruiux.neoforge.mixin;

import dev.magyul.betteruiux.mc26.render.ItemAlpha;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 반투명 아이템(F10c): 아이템 아틀라스 조각을 붙일 때 고정 색({@code -1}) 대신 그 아이템의 불투명도를 미리 곱한 색으로 붙인다.
 */
@Mixin(GuiRenderer.class)
abstract class GuiRendererMixin {
    @Unique
    private float betteruiux$blitAlpha = 1f;

    @Inject(method = "submitBlitFromItemAtlas", at = @At("HEAD"))
    private void betteruiux$readAlpha(GuiItemRenderState state, @org.spongepowered.asm.mixin.injection.Coerce Object slot, CallbackInfo ci) {
        betteruiux$blitAlpha = (Object) state instanceof ItemAlpha.Holder h ? h.betteruiux$alpha() : 1f;
    }

    @ModifyArg(method = "submitBlitFromItemAtlas", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/state/gui/GuiRenderState;addBlitToCurrentLayer(Lnet/minecraft/client/renderer/state/gui/BlitRenderState;)V"))
    private BlitRenderState betteruiux$translucent(BlitRenderState b) {
        float a = betteruiux$blitAlpha;
        if (a >= 1f) return b;
        return new BlitRenderState(b.pipeline(), b.textureSetup(), b.pose(), b.x0(), b.y0(), b.x1(), b.y1(), b.u0(), b.u1(), b.v0(), b.v1(),
                ItemAlpha.premultiplied(a), b.scissorArea(), b.bounds());
    }
}
