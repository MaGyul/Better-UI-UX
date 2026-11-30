package dev.magyul.betteruiux.neoforge.mixin;

import dev.magyul.betteruiux.mc26.render.ItemAlpha;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** 반투명 아이템(F10c): 개수 글자·내구도 막대·쿨다운도 아이템과 같은 불투명도로. */
@Mixin(GuiGraphicsExtractor.class)
abstract class GuiGraphicsItemDecorationsMixin {
    @ModifyArg(method = {"itemBar", "itemCooldown"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;IIIII)V"), index = 5)
    private int betteruiux$fadeBar(int argb) { return ItemAlpha.apply(argb); }

    @ModifyArg(method = "itemCount", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)V"), index = 4)
    private int betteruiux$fadeCount(int argb) { return ItemAlpha.apply(argb); }
}
