package dev.magyul.betteruiux.mc26.sync;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * 채널 {@code better_uiux:consent} 의 패킷(설정 단계, 양방향 공용). 서버 → 클라이언트는 스크립트 동의 요청,
 * 클라이언트 → 서버는 답이다. 내용은 {@code core.sync.ScriptConsent} 가 만든 바이트.
 */
public record ConsentPayload(byte[] data) implements CustomPacketPayload {
    public static final Type<ConsentPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("better_uiux", "consent"));
    public static final StreamCodec<ByteBuf, ConsentPayload> CODEC = ByteBufCodecs.byteArray(2048).map(ConsentPayload::new, ConsentPayload::data);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
