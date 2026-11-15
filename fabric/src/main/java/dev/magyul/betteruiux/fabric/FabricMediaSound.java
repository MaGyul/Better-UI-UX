package dev.magyul.betteruiux.fabric;

import dev.magyul.betteruiux.mc26.render.MediaSoundInstance;
import java.util.concurrent.CompletableFuture;
import java.util.function.DoubleSupplier;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;

/** Fabric: 스트리밍 소리의 내용을 {@code FabricSoundInstance.getAudioStream} 으로 넘긴다(Fabric Sound API). */
final class FabricMediaSound extends MediaSoundInstance {
    FabricMediaSound(SoundSource source, PcmStream stream, DoubleSupplier volume) { super(source, stream, volume); }

    @Override
    public CompletableFuture<AudioStream> getAudioStream(SoundBufferLibrary loader, Identifier id, boolean repeatInstantly) {
        return openStream();
    }
}
