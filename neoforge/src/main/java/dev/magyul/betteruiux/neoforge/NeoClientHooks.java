package dev.magyul.betteruiux.neoforge;

import dev.magyul.betteruiux.mc26.sync.ClientSync;
import dev.magyul.betteruiux.mc26.sync.SyncPayload;

/** 클라이언트에서만 불린다(전용 서버에서는 이 클래스가 로드되지 않는다). */
final class NeoClientHooks {
    private NeoClientHooks() {}

    static void onPayload(SyncPayload payload) { ClientSync.onPayload(payload); }

    /** 서버의 스크립트 동의 요청(설정 단계): 확인 창을 띄우거나 기억한 선택으로 답한다. */
    static void onConsent(dev.magyul.betteruiux.mc26.sync.ConsentPayload payload, net.neoforged.neoforge.network.handling.IPayloadContext ctx) {
        java.net.SocketAddress remote = ctx.connection().getRemoteAddress();
        dev.magyul.betteruiux.mc26.script.ScriptConsentClient.onRequest(payload.data(), ctx.listener(), remote == null ? null : remote.toString(), reply -> ctx.reply(new dev.magyul.betteruiux.mc26.sync.ConsentPayload(reply)));
    }
}
