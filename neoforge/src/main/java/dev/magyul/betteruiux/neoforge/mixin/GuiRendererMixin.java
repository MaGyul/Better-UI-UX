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

    /** UI Display(F13): 표면을 그리는 동안에는 주 화면 대신 표면의 텍스처에 그린다. */
    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method = "draw", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;mainRenderTarget()Lcom/mojang/blaze3d/pipeline/RenderTarget;"))
    private com.mojang.blaze3d.pipeline.RenderTarget betteruiux$surfaceTarget(com.mojang.blaze3d.pipeline.RenderTarget main) {
        return dev.magyul.betteruiux.mc26.render.SurfaceRenderer.target(main);
    }

    /** 팩 GLSL 셰이더(F10f): 그리기 패스를 열기 전에 이번 프레임 값을 올린다. */
    @Inject(method = "draw", at = @At("HEAD"))
    private void betteruiux$uploadPackShaderValues(CallbackInfo ci) {
        dev.magyul.betteruiux.mc26.render.PackShaders.beforeDraw();
    }

    /** 팩 GLSL 셰이더(F10f): 그리는 파이프라인이 팩 셰이더면 그리기 직전에 프레임 값 블록({@code UiuxShader})을 묶는다. */
    @Inject(method = "executeDraw", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/RenderPass;drawIndexed(IIIII)V"))
    private void betteruiux$bindPackShader(@org.spongepowered.asm.mixin.injection.Coerce Object draw, com.mojang.renderpearl.api.commands.RenderPass pass, CallbackInfo ci) {
        dev.magyul.betteruiux.mc26.render.PackShaders.bind(betteruiux$pipeline(draw), pass);
    }

    /** 팩 GLSL 셰이더(F10f): 그리기 바로 뒤의 GPU 시각(셰이더 비용 재기). */
    @Inject(method = "executeDraw", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/RenderPass;drawIndexed(IIIII)V", shift = At.Shift.AFTER))
    private void betteruiux$timePackShader(@org.spongepowered.asm.mixin.injection.Coerce Object draw, com.mojang.renderpearl.api.commands.RenderPass pass, CallbackInfo ci) {
        dev.magyul.betteruiux.mc26.render.PackShaders.afterDraw(betteruiux$pipeline(draw), pass);
    }

    @Unique
    private static java.lang.reflect.Method betteruiux$pipelineOf;

    /** {@code GuiRenderer.Draw} 는 비공개 record 라 이름으로 읽는다(26.x 는 난독화가 없다). */
    @Unique
    private static com.mojang.renderpearl.api.pipeline.RenderPipeline betteruiux$pipeline(Object draw) {
        try {
            if (betteruiux$pipelineOf == null) {
                betteruiux$pipelineOf = draw.getClass().getDeclaredMethod("pipeline");
                betteruiux$pipelineOf.setAccessible(true);
            }
            return (com.mojang.renderpearl.api.pipeline.RenderPipeline) betteruiux$pipelineOf.invoke(draw);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }
}
