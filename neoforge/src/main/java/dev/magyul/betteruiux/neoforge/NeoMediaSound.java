package dev.magyul.betteruiux.neoforge;

import dev.magyul.betteruiux.mc26.render.MediaSoundInstance;
import java.util.concurrent.CompletableFuture;
import java.util.function.DoubleSupplier;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.sounds.SoundSource;

/** NeoForge: 스트리밍 소리의 내용을 {@code SoundInstance.getStream} 으로 넘긴다(NeoForge 가 더한 메서드). */
final class NeoMediaSound extends MediaSoundInstance {
    NeoMediaSound(SoundSource source, PcmStream stream, DoubleSupplier volume) { super(source, stream, volume); }

    @Override
    public CompletableFuture<AudioStream> getStream(SoundBufferLibrary soundBuffers, Sound sound, boolean looping) {
        return openStream();
    }
}
