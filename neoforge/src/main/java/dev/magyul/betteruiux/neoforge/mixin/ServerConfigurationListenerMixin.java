package dev.magyul.betteruiux.neoforge.mixin;

import dev.magyul.betteruiux.mc26.sync.ServerConsent;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 설정 단계에서 끊긴 접속(다른 설정 작업 실패, 시간 초과, 킥)의 스크립트 동의 작업과 답을 잊는다(code-issues 8.2-7). 같은 계정의 다른 접속은 건드리지 않는다.
 * NeoForge 의 {@code PlayerLoggedOutEvent} 는 play 단계에서만 온다(Fabric 은 {@code ServerConfigurationConnectionEvents.DISCONNECT}).
 */
@Mixin(ServerConfigurationPacketListenerImpl.class)
abstract class ServerConfigurationListenerMixin {
    @Inject(method = "onDisconnect", at = @At("HEAD"))
    private void betteruiux$configurationDisconnect(DisconnectionDetails details, CallbackInfo ci) {
        ServerConsent.forget(((ServerConfigurationPacketListenerImpl) (Object) this).getOwner());
    }
}
