package dev.magyul.betteruiux.neoforge.mixin;

import dev.magyul.betteruiux.mc26.script.ScriptConsentClient;
import net.minecraft.client.multiplayer.ClientHandshakePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 새 접속(로그인 단계)이 시작되면 지난 접속의 스크립트 동의를 지운다(code-issues 1.2·8.2-2). NeoForge 에는 클라이언트의 로그인 시작 이벤트가 없다
 * (Fabric 은 {@code ClientLoginConnectionEvents.INIT}). 설정 단계 시작에서 지우지 않는 것은 접속 중에 서버가 설정 단계로 되돌릴 때
 * 다시 묻지 않기 때문이다.
 */
@Mixin(ClientHandshakePacketListenerImpl.class)
abstract class ClientLoginListenerMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void betteruiux$connectionStart(CallbackInfo ci) {
        ScriptConsentClient.onConnectionStart();
    }
}
