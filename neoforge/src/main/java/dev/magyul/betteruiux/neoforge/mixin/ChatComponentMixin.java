package dev.magyul.betteruiux.neoforge.mixin;

import dev.magyul.betteruiux.mc26.screen.VanillaBinding;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 채팅 화면을 UI 팩 화면으로 대체해도 채팅 기록이 "채팅 중" 모양(모든 줄, 스크롤, 높이)이 되게 한다.
 * 바닐라는 {@code 지금 화면 instanceof ChatScreen} 으로 판단한다.
 */
@Mixin(ChatComponent.class)
abstract class ChatComponentMixin {
    @Inject(method = "isChatFocused", at = @At("HEAD"), cancellable = true)
    private void betteruiux$replacedChatIsFocused(CallbackInfoReturnable<Boolean> cir) {
        if (VanillaBinding.replacedChatOpen()) cir.setReturnValue(true);
    }
}
