package dev.magyul.betteruiux.neoforge.mixin;

import dev.magyul.betteruiux.mc26.script.ScriptConsentClient;
import net.minecraft.client.multiplayer.ClientConfigurationPacketListenerImpl;
import net.minecraft.network.DisconnectionDetails;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 이번 접속의 스크립트 동의(요청을 받았나, 허용했나)를 설정 단계가 시작될 때와 설정 단계에서 끊길 때 지운다(code-issues 1.2·8.2-2).
 * NeoForge 에는 클라이언트의 설정 단계 시작 이벤트가 없다(Fabric 은 {@code ClientConfigurationConnectionEvents}).
 * play 단계의 끊김은 {@code ClientSync.onDisconnect} 가 지운다.
 */
@Mixin(ClientConfigurationPacketListenerImpl.class)
abstract class ClientConfigurationListenerMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void betteruiux$configurationStart(CallbackInfo ci) {
        ScriptConsentClient.onConfigurationStart();
    }

    @Inject(method = "onDisconnect", at = @At("HEAD"))
    private void betteruiux$configurationDisconnect(DisconnectionDetails details, CallbackInfo ci) {
        ScriptConsentClient.onDisconnect();
    }
}
