package dev.magyul.betteruiux.mc26.render;

import dev.magyul.betteruiux.core.media.MediaDecoder;
import dev.magyul.betteruiux.core.media.MediaDecoders;
import dev.magyul.betteruiux.core.media.MediaFormats;
import dev.magyul.betteruiux.core.media.TimeStretch;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.DoubleSupplier;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.ConstantFloat;

/**
 * {@code <video>}/{@code <audio>} 의 소리: 마인크래프트 소리 엔진에 스트리밍 소리로 넘긴다(마스터/카테고리 볼륨, 장치 변경, 일시정지 규칙을 엔진이 처리).
 * 위치 없이(relative, 감쇠 없음) 듣는 사람에게 바로 들린다. 볼륨은 틱마다 {@code volume} 을 다시 읽는다.
 *
 * <p>스트림을 넘기는 방법이 로더마다 달라서(Fabric: {@code FabricSoundInstance.getAudioStream}, NeoForge: {@code SoundInstance.getStream})
 * 로더 모듈의 하위 클래스가 그 메서드에서 {@link #openStream()} 을 돌려준다. 로더는 시작할 때 {@link #setFactory} 로 하위 클래스를 알려 준다.
 */
public abstract class MediaSoundInstance extends AbstractSoundInstance implements TickableSoundInstance {
    static final Identifier ID = Identifier.fromNamespaceAndPath("better_uiux", "media");
    private static final Executor OPEN = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "better-uiux-media-audio-open");
        t.setDaemon(true);
        return t;
    });

    /** 로더별 하위 클래스를 만든다. */
    public interface Factory {
        MediaSoundInstance create(SoundSource source, PcmStream stream, DoubleSupplier volume);
    }

    private static volatile Factory factory;

    public static void setFactory(Factory f) { factory = f; }

    /** 로더가 소리를 지원하지 않으면(팩토리가 없으면) null. */
    static MediaSoundInstance create(SoundSource source, PcmStream stream, DoubleSupplier volume) {
        Factory f = factory;
        return f == null ? null : f.create(source, stream, volume);
    }

    private final PcmStream stream;
    private final DoubleSupplier volumeSource;
    private volatile boolean stopped;

    protected MediaSoundInstance(SoundSource source, PcmStream stream, DoubleSupplier volume) {
        super(ID, source, RandomSource.create());
        this.stream = stream;
        this.volumeSource = volume;
        this.relative = true;
        this.attenuation = SoundInstance.Attenuation.NONE;
        this.looping = false;                                          // 반복은 스트림이 직접 한다(끊김 없이)
        this.volume = (float) volume.getAsDouble();
        this.pitch = stream.pitch;                                     // preservesPitch=false 의 배속: 엔진이 빠르기와 음높이를 함께 바꾼다(0.5~2)
    }

    /** 소리 이벤트를 찾지 않고 스트리밍 소리 하나로 정한다(등록된 소리 파일이 없어도 재생되게). */
    @Override
    public WeighedSoundEvents getOrResolve(SoundManager soundManager) {
        this.sound = new Sound(ID, ConstantFloat.of(1.0F), ConstantFloat.of(1.0F), 1, Sound.Type.FILE, true, false, 16);
        this.soundEvent = new WeighedSoundEvents(ID, null);
        return this.soundEvent;
    }

    /** 볼륨이 0(음소거 직후, 마스터 0)이어도 시작한다: 나중에 볼륨을 올리면 이어서 들린다. */
    @Override public boolean canStartSilent() { return true; }

    @Override
    public void tick() {
        this.volume = (float) Math.max(0, Math.min(1, volumeSource.getAsDouble()));
        // 스트림이 끝나도 여기서 멈추지 않는다: 엔진이 미리 채워 둔 버퍼(최대 4초)를 다 들려준 뒤 채널이 스스로 끝난다
    }

    @Override public boolean isStopped() { return stopped; }

    /** 엔진이 다음 틱에 멈추고 정리한다. */
    void halt() {
        stopped = true;
        stream.cancel();
    }

    boolean finished() { return stream.finished(); }

    /** 재생 중에 반복 여부를 바꾼다(스트림을 다시 만들지 않아 끊기지 않는다). */
    void setLoop(boolean loop) { stream.setLoop(loop); }

    /** 스트림이 처음으로 돌아간 횟수. */
    int wraps() { return stream.wraps(); }

    /** 로더별 하위 클래스가 스트리밍 훅에서 돌려준다. 해독기는 백그라운드에서 연다(렌더 스레드를 막지 않게). */
    protected final CompletableFuture<AudioStream> openStream() {
        return CompletableFuture.supplyAsync(() -> {
            stream.open();
            return (AudioStream) stream;
        }, OPEN);
    }

    // ---- PCM 스트림 ----

    /**
     * 해독기(소리만)에서 16비트 스테레오 PCM 을 읽어 엔진에 준다. 엔진은 1초짜리 버퍼 4개를 미리 채워 두고 하나씩 다시 채운다(소리 스레드에서 read).
     * 끝에 다다르면 반복(loop)이면 처음으로 돌아가고, 아니면 {@link #finished()}.
     * 배속({@code playbackRate})은 둘 중 하나다: 음높이 유지면 {@code tempo} 로 {@link TimeStretch} 를 거치고, 아니면 {@code pitch} 를 엔진에 준다.
     */
    public static final class PcmStream implements AudioStream {
        private final Path file;
        private final String ext;
        private final double startSec;
        private volatile boolean loop;                                 // 재생 중에 바뀔 수 있다(el.loop): 다음에 끝에 닿을 때 본다
        private volatile int wraps;
        private final int sampleRate;
        private final double tempo;
        final float pitch;
        private final AudioFormat format;
        private TimeStretch stretch;
        private MediaDecoder decoder;
        private short[] leftover;
        private int leftoverPos;
        private volatile boolean finished, cancelled;

        PcmStream(Path file, String src, double startSec, boolean loop, int sampleRate) { this(file, src, startSec, loop, sampleRate, 1, 1); }

        /** @param tempo 음높이를 그대로 두고 바꿀 빠르기(1 = 그대로) @param pitch 엔진에 줄 빠르기·음높이(1 = 그대로) */
        PcmStream(Path file, String src, double startSec, boolean loop, int sampleRate, double tempo, float pitch) {
            this.file = file;
            this.ext = MediaFormats.extension(src);
            this.startSec = startSec;
            this.loop = loop;
            this.sampleRate = sampleRate;
            this.tempo = tempo;
            this.pitch = pitch;
            if (tempo != 1) stretch = new TimeStretch(sampleRate, MediaDecoder.Info.CHANNELS, tempo);
            this.format = new AudioFormat(sampleRate, 16, MediaDecoder.Info.CHANNELS, true, ByteOrder.nativeOrder() == ByteOrder.BIG_ENDIAN);
        }

        synchronized void open() {
            if (decoder != null || cancelled) return;
            try {
                decoder = MediaDecoders.open(file, ext, new MediaDecoder.Options(16, false, true));
                if (decoder.info().sampleRate() != sampleRate) throw new IOException("sample rate changed");
                if (startSec > 0) decoder.seek(startSec);
            } catch (IOException | RuntimeException | LinkageError e) {
                finished = true;
            }
        }

        boolean finished() { return finished; }

        void setLoop(boolean loop) { this.loop = loop; }

        int wraps() { return wraps; }

        void cancel() { cancelled = true; }

        @Override public AudioFormat getFormat() { return format; }

        @Override
        public synchronized ByteBuffer read(int size) throws IOException {
            return stretch == null ? readRaw(size) : readStretched(size);
        }

        /** 배속(음높이 유지): 해독한 소리를 {@link TimeStretch} 에 넣어 가며 꺼낸다. 반복이면 끝에서 이어 넣으므로 이음매도 늘이기를 거친다. */
        private ByteBuffer readStretched(int size) {
            if (decoder == null || finished || cancelled) {
                finished = true;
                return null;
            }
            int samples = Math.max(2, size / 2) & ~1;
            short[] tmp = new short[samples];
            int got = 0;
            boolean rewound = false;
            while (got < samples) {
                int n = stretch.take(tmp, got, samples - got);
                got += n;
                if (got >= samples) break;
                if (stretch.drained()) break;
                MediaDecoder.Packet p;
                try {
                    p = decoder.next();
                } catch (IOException | RuntimeException e) {
                    p = null;
                }
                if (p == null) {
                    if (loop && !rewound) {
                        try {
                            decoder.seek(0);
                        } catch (IOException | RuntimeException e) {
                            stretch.endOfInput();
                            continue;
                        }
                        wraps++;
                        rewound = true;                                // 빈 파일에서 끝없이 돌지 않게 한 번만
                        continue;
                    }
                    stretch.endOfInput();
                    continue;
                }
                if (!(p instanceof MediaDecoder.AudioChunk a)) continue;
                stretch.put(a.pcm(), 0, a.pcm().length);
                rewound = false;
            }
            if (got == 0) {
                finished = true;
                return null;
            }
            ByteBuffer out = org.lwjgl.BufferUtils.createByteBuffer(got * 2);
            for (int i = 0; i < got; i++) out.putShort(tmp[i]);
            out.flip();
            return out;
        }

        private ByteBuffer readRaw(int size) throws IOException {
            if (decoder == null || finished || cancelled) {
                finished = true;
                return null;
            }
            int frames = Math.max(1, size / 4);
            ByteBuffer out = org.lwjgl.BufferUtils.createByteBuffer(frames * 4);   // 직접 버퍼, 기본 바이트 순서(엔진이 OpenAL 에 그대로 넘긴다)
            int written = 0;
            boolean rewound = false;
            while (written < frames * 2) {
                if (leftover == null || leftoverPos >= leftover.length) {
                    MediaDecoder.Packet p = decoder.next();
                    if (p == null) {
                        if (loop && !rewound) {
                            decoder.seek(0);
                            wraps++;
                            rewound = true;                            // 빈 파일에서 끝없이 돌지 않게 한 번만
                            continue;
                        }
                        if (!loop) finished = written == 0;
                        break;
                    }
                    if (!(p instanceof MediaDecoder.AudioChunk a)) continue;
                    leftover = a.pcm();
                    leftoverPos = 0;
                    rewound = false;
                }
                int n = Math.min(leftover.length - leftoverPos, frames * 2 - written);
                for (int i = 0; i < n; i++) out.putShort(leftover[leftoverPos + i]);
                leftoverPos += n;
                written += n;
            }
            if (written == 0) {
                finished = true;
                return null;
            }
            out.flip();
            return out;
        }

        @Override
        public synchronized void close() {
            cancelled = true;
            if (decoder != null) decoder.close();
            decoder = null;
        }
    }
}
