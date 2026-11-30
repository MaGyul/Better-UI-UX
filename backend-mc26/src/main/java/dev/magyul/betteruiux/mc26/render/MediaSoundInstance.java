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
    /**
     * 해독기 열기·닫기. 스레드 두 개로 상한을 둔다(code-issues 8.7-6): 전에는 상한 없는 풀이라 ←/→ 를 누르고 있으면 수십 개가 동시에 열리고,
     * 순수 Java 해독기는 각각 파일 전체를 읽어 메모리가 치솟았다. 줄 선 열기는 취소됐으면 열지 않는다.
     */
    private static final java.util.concurrent.ExecutorService OPEN = new java.util.concurrent.ThreadPoolExecutor(2, 2, 30, java.util.concurrent.TimeUnit.SECONDS,
            new java.util.concurrent.LinkedBlockingQueue<>(), r -> {
                Thread t = new Thread(r, "better-uiux-media-audio-open");
                t.setDaemon(true);
                return t;
            });

    /** 지금 열려 있는 소리 해독기 수(GameTest·누수 확인용). */
    private static final java.util.concurrent.atomic.AtomicInteger OPEN_DECODERS = new java.util.concurrent.atomic.AtomicInteger();

    public static int openDecoders() { return OPEN_DECODERS.get(); }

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

    /**
     * 볼륨을 바로 엔진 채널에 넣는다. 엔진은 틱마다 {@link #tick()} 으로 볼륨을 읽는데, 게임이 일시 정지한 동안에는 틱을 돌리지 않아
     * 볼륨·음소거 슬라이더를 바꿔도 들리던 대로였다(code-issues 8.7-8). {@code refreshCategoryVolume} 은 그 범주 채널의 볼륨을 다시 계산한다.
     */
    void pushVolume() {
        this.volume = (float) Math.max(0, Math.min(1, volumeSource.getAsDouble()));
        net.minecraft.client.Minecraft.getInstance().getSoundManager().refreshCategoryVolume(getSource());
    }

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
        /** 열 때의 재생 위치(초). 소리 객체를 만든 때가 아니라 해독기를 연 순간의 시계 위치로 탐색한다(code-issues 8.7-5). null 이면 startSec. */
        private final DoubleSupplier position;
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

        PcmStream(Path file, String src, double startSec, boolean loop, int sampleRate) { this(file, src, startSec, loop, sampleRate, 1, 1, null); }

        /** @param tempo 음높이를 그대로 두고 바꿀 빠르기(1 = 그대로) @param pitch 엔진에 줄 빠르기·음높이(1 = 그대로) */
        PcmStream(Path file, String src, double startSec, boolean loop, int sampleRate, double tempo, float pitch, DoubleSupplier position) {
            this.file = file;
            this.position = position;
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
                OPEN_DECODERS.incrementAndGet();
                if (cancelled) {                                       // 여는 동안 멈췄다: 엔진이 붙이지 않을 수 있으니 여기서 닫는다(8.7-6)
                    closeDecoder();
                    return;
                }
                if (decoder.info().sampleRate() != sampleRate) throw new IOException("sample rate changed");
                // 시계는 여는 동안에도 갔다: 지금 위치로 탐색하고, 탐색(순수 Java 는 처음부터 해독)에 걸린 만큼 더 버린다(8.7-5)
                double target = position == null ? startSec : position.getAsDouble();
                if (target > 0) decoder.seek(target);
                if (position != null) skip(position.getAsDouble() - target);
            } catch (IOException | RuntimeException | LinkageError e) {
                finished = true;
                closeDecoder();
            }
        }

        /** 앞으로 {@code sec} 초만큼 해독해 버린다(0.03 초 아래는 무시). 남은 조각은 {@code leftover} 로 이어진다. */
        private void skip(double sec) throws IOException {
            if (!(sec > 0.03) || decoder == null) return;
            long samples = Math.round(Math.min(sec, 10) * sampleRate) * MediaDecoder.Info.CHANNELS;
            while (samples > 0 && !cancelled) {
                MediaDecoder.Packet p = decoder.next();
                if (p == null) return;                                 // 끝: 반복이면 read 가 처음으로 돌아간다
                if (!(p instanceof MediaDecoder.AudioChunk a)) continue;
                short[] pcm = a.pcm();
                if (pcm.length <= samples) {
                    samples -= pcm.length;
                } else {
                    leftover = pcm;
                    leftoverPos = (int) samples;
                    samples = 0;
                }
            }
        }

        private void closeDecoder() {
            if (decoder == null) return;
            decoder.close();
            decoder = null;
            OPEN_DECODERS.decrementAndGet();
        }

        boolean finished() { return finished; }

        void setLoop(boolean loop) { this.loop = loop; }

        int wraps() { return wraps; }

        /**
         * 멈춘다. 해독기는 열기 실행기에서 닫는다: 엔진이 채널을 놓아 {@link #close()} 가 불리지 않는 경우에도 새지 않게(8.7-6).
         * 렌더 스레드는 열기가 끝나기를 기다리지 않는다(이 객체의 잠금은 실행기 스레드가 잡는다).
         */
        void cancel() {
            cancelled = true;
            OPEN.execute(this::close);
        }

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
            if (leftover != null && leftoverPos < leftover.length) {         // 열 때 버리고 남은 조각(skip)
                stretch.put(leftover, leftoverPos, (leftover.length - leftoverPos) & ~1);
                leftover = null;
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
            closeDecoder();
        }
    }
}
