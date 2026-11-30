package dev.magyul.betteruiux.neoforge.mixin;

import dev.magyul.betteruiux.mc26.render.ItemAlpha;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 반투명 아이템(F10c): 아이템을 그리기 상태로 만들 때의 불투명도({@link ItemAlpha#current})를 적어 둔다. */
@Mixin(GuiItemRenderState.class)
abstract class GuiItemRenderStateMixin implements ItemAlpha.Holder {
    @Unique
    private float betteruiux$alpha = 1f;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void betteruiux$rememberAlpha(CallbackInfo ci) { betteruiux$alpha = ItemAlpha.current(); }

    @Override
    public float betteruiux$alpha() { return betteruiux$alpha; }

    @Override
    public void betteruiux$setAlpha(float alpha) { betteruiux$alpha = alpha; }
}
