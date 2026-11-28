package dev.magyul.betteruiux.core.media;

import dev.magyul.betteruiux.core.i18n.I18n;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * 순수 Java 소리 트랙들. 모두 16비트 스테레오 인터리브 PCM 을 원본 샘플레이트로 내놓고, 표시 시각은 지금까지 내보낸 샘플 수로 센다.
 * 처음으로 돌아갈 때는 새로 연다({@link Track#reopen()}).
 */
final class JavaAudioTracks {
    private JavaAudioTracks() {}

    /** 소리 트랙 하나. */
    abstract static class Track {
        private long emitted;                       // 지금까지 내보낸 샘플(채널당) 수

        abstract int sampleRate();

        /** 길이(초). 모르면 0. */
        abstract double durationSec();

        /** 다음 PCM(스테레오 인터리브). 끝이면 null. 빈 배열을 돌려주지 않는다. */
        protected abstract short[] read() throws IOException;

        /** 같은 데이터로 처음부터 다시 연 트랙. */
        abstract Track reopen() throws IOException;

        final MediaDecoder.AudioChunk next() throws IOException {
            short[] pcm = read();
            if (pcm == null) return null;
            long pts = emitted * 1000 / Math.max(1, sampleRate());
            emitted += pcm.length / 2;
            return new MediaDecoder.AudioChunk(pcm, pts);
        }
    }

    // ---- 공통 변환 ----

    /** 채널 {@code ch} 개 인터리브 → 스테레오(모노는 양쪽에, 3채널 이상은 앞의 두 채널). */
    static short[] toStereo(short[] in, int frames, int ch) {
        short[] out = new short[frames * 2];
        if (ch == 1) {
            for (int i = 0; i < frames; i++) out[2 * i] = out[2 * i + 1] = in[i];
        } else if (ch == 2) {
            System.arraycopy(in, 0, out, 0, frames * 2);
        } else {
            for (int i = 0; i < frames; i++) {
                out[2 * i] = in[i * ch];
                out[2 * i + 1] = in[i * ch + 1];
            }
        }
        return out;
    }

    static short clamp(float v) {
        int s = Math.round(v * 32767f);
        return (short) (s > 32767 ? 32767 : s < -32768 ? -32768 : s);
    }

    /** 리틀 엔디언 정수 PCM(8비트는 부호 없음) 표본 하나를 16비트로. */
    static short sampleLE(byte[] d, int off, int bytes) {
        return switch (bytes) {
            case 1 -> (short) (((d[off] & 0xFF) - 128) << 8);
            case 2 -> (short) ((d[off] & 0xFF) | d[off + 1] << 8);
            case 3 -> (short) ((d[off + 1] & 0xFF) | d[off + 2] << 8);
            default -> (short) ((d[off + 2] & 0xFF) | d[off + 3] << 8);
        };
    }

    // ---- WAV ----

    static final class Wav extends Track {
        static final int CHUNK = 4096;
        private final byte[] data;
        private final int start, end, channels, rate, bytes;
        private final boolean floatPcm;
        private int pos;

        Wav(byte[] data) throws IOException {
            this.data = data;
            ByteBuffer b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
            if (data.length < 12 || !tag(data, 0, "RIFF") || !tag(data, 8, "WAVE")) throw bad("RIFF/WAVE");
            int p = 12, ch = 0, sr = 0, bits = 0, fmt = 0, dStart = -1, dLen = 0;
            while (p + 8 <= data.length) {
                int len = b.getInt(p + 4);
                if (len < 0) break;
                if (tag(data, p, "fmt ") && len >= 16) {
                    fmt = b.getShort(p + 8) & 0xFFFF;
                    ch = b.getShort(p + 10) & 0xFFFF;
                    sr = b.getInt(p + 12);
                    bits = b.getShort(p + 22) & 0xFFFF;
                    if (fmt == 0xFFFE && len >= 26) fmt = b.getShort(p + 32) & 0xFFFF;   // WAVE_FORMAT_EXTENSIBLE: 하위 형식 GUID 의 앞 2바이트
                } else if (tag(data, p, "data")) {
                    dStart = p + 8;
                    dLen = (int) Math.min(len, (long) data.length - dStart);
                    break;
                }
                p += 8 + len + (len & 1);
            }
            boolean f = fmt == 3 && bits == 32;
            if (dStart < 0 || ch < 1 || ch > 8 || sr < 1000 || sr > 384000 || !(fmt == 1 && bits % 8 == 0 && bits >= 8 && bits <= 32 || f))
                throw bad("fmt=" + fmt + " bits=" + bits);
            this.start = dStart;
            this.channels = ch;
            this.rate = sr;
            this.bytes = bits / 8;
            this.floatPcm = f;
            int frame = ch * bytes;
            this.end = dStart + dLen / frame * frame;
            this.pos = dStart;
        }

        @Override int sampleRate() { return rate; }

        @Override double durationSec() { return (end - start) / (double) (channels * bytes) / rate; }

        @Override protected short[] read() {
            int frame = channels * bytes;
            int frames = Math.min(CHUNK, (end - pos) / frame);
            if (frames <= 0) return null;
            short[] in = new short[frames * channels];
            ByteBuffer b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
            for (int i = 0; i < frames * channels; i++) {
                int off = pos + i * bytes;
                in[i] = floatPcm ? clamp(b.getFloat(off)) : sampleLE(data, off, bytes);
            }
            pos += frames * frame;
            return toStereo(in, frames, channels);
        }

        @Override Track reopen() throws IOException { return new Wav(data); }
    }

    // ---- MP3 (JCodec Mp3Decoder, 프레임 나누기는 직접) ----

    static final class Mp3 extends Track {
        private static final int[] BR_V1 = {0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320};
        private static final int[] BR_V2 = {0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160};
        private final byte[] data;
        private final org.jcodec.codecs.mpa.Mp3Decoder dec = new org.jcodec.codecs.mpa.Mp3Decoder();
        private final ByteBuffer out = ByteBuffer.allocate(1152 * 2 * 2 * 2);
        private final int rate, first;
        private final double duration;
        private int pos;
        private org.jcodec.common.AudioCodecMeta meta;

        Mp3(byte[] data) throws IOException {
            this.data = data;
            int p = skipId3(data);
            int[] h = header(data, p = sync(data, p));
            if (h == null) throw bad("mp3 sync");
            rate = h[1];
            if (isInfoFrame(data, p, h[0])) p += h[0];                // LAME/Xing 정보 프레임(소리 없음)은 건너뛴다
            first = p;
            pos = p;
            long frames = 0;
            int spf = 0;
            for (int q = p; ; ) {                                      // 길이: 프레임 수 × 프레임당 샘플
                q = sync(data, q);
                int[] hh = header(data, q);
                if (hh == null) break;
                frames++;
                spf = hh[2];
                q += hh[0];
            }
            duration = frames * (double) spf / rate;
        }

        /** {@code {프레임 길이, 샘플레이트, 프레임당 샘플}} 또는 null. Layer III 만. */
        static int[] header(byte[] d, int p) {
            if (p < 0 || p + 4 > d.length || (d[p] & 0xFF) != 0xFF || (d[p + 1] & 0xE0) != 0xE0) return null;
            int ver = (d[p + 1] >> 3) & 3, layer = (d[p + 1] >> 1) & 3, bri = (d[p + 2] >> 4) & 15, sri = (d[p + 2] >> 2) & 3, pad = (d[p + 2] >> 1) & 1;
            if (ver == 1 || layer != 1 || bri == 0 || bri == 15 || sri == 3) return null;
            int[][] srs = {{11025, 12000, 8000}, null, {22050, 24000, 16000}, {44100, 48000, 32000}};
            int sr = srs[ver][sri];
            int br = (ver == 3 ? BR_V1 : BR_V2)[bri] * 1000;
            int len = (ver == 3 ? 144 : 72) * br / sr + pad;
            if (len < 4 || p + len > d.length) return null;
            return new int[] {len, sr, ver == 3 ? 1152 : 576};
        }

        private static int sync(byte[] d, int p) {
            for (int i = Math.max(0, p); i + 4 <= d.length; i++) if (header(d, i) != null) return i;
            return -1;
        }

        private static int skipId3(byte[] d) {
            if (d.length >= 10 && tag(d, 0, "ID3")) {
                int size = (d[6] & 0x7F) << 21 | (d[7] & 0x7F) << 14 | (d[8] & 0x7F) << 7 | (d[9] & 0x7F);
                return 10 + size + ((d[5] & 0x10) != 0 ? 10 : 0);
            }
            return 0;
        }

        private static boolean isInfoFrame(byte[] d, int p, int len) {
            for (int i = p + 4; i + 4 <= p + Math.min(len, 64); i++) if (tag(d, i, "Xing") || tag(d, i, "Info")) return true;
            return false;
        }

        @Override int sampleRate() { return rate; }

        @Override double durationSec() { return duration; }

        @Override protected short[] read() throws IOException {
            for (;;) {
                pos = sync(data, pos);
                int[] h = header(data, pos);
                if (h == null) return null;
                ByteBuffer frame = ByteBuffer.wrap(data, pos, h[0]).slice();
                pos += h[0];
                out.clear();
                org.jcodec.common.model.AudioBuffer ab;
                try {
                    if (meta == null) meta = dec.getCodecMeta(frame.duplicate());   // 해독 결과에는 형식이 없어서 처음 한 번 묻는다
                    ab = dec.decodeFrame(frame, out);
                } catch (RuntimeException e) {
                    continue;                                          // 깨진 프레임은 건너뛴다
                }
                if (ab == null || ab.getData() == null || meta == null) continue;
                int ch = Math.max(1, meta.getChannelCount());
                ByteBuffer d = ab.getData().duplicate().order(meta.getEndian() == null ? ByteOrder.BIG_ENDIAN : meta.getEndian());
                int frames = d.remaining() / (2 * ch);
                if (frames == 0) continue;
                short[] in = new short[frames * ch];
                d.asShortBuffer().get(in);
                return toStereo(in, frames, ch);
            }
        }

        @Override Track reopen() throws IOException { return new Mp3(data); }
    }

    // ---- AAC in MP4/M4A/MOV (JCodec MP4Demuxer 로 패킷을 꺼내고, 해독은 옮겨 담은 JAAD 포크) ----
    // JCodec 안의 옛 JAAD(org.jcodec.codecs.aac.AACDecoder)는 PNS 를 쓰는 AAC 를 거의 무음으로 풀어서 쓰지 않는다.

    static final class Mp4Aac extends Track {
        private final byte[] data;
        private final org.jcodec.common.DemuxerTrack track;
        private final dev.magyul.betteruiux.shaded.jaad.aac.Decoder dec;
        private final dev.magyul.betteruiux.shaded.jaad.SampleBuffer buf = new dev.magyul.betteruiux.shaded.jaad.SampleBuffer();
        private final int rate;
        private final double duration;

        /** 소리 트랙이 없으면 IOException. */
        Mp4Aac(byte[] data) throws IOException {
            this.data = data;
            try {
                var demux = org.jcodec.containers.mp4.demuxer.MP4Demuxer.createMP4Demuxer(
                        org.jcodec.common.io.ByteBufferSeekableByteChannel.readFromByteBuffer(ByteBuffer.wrap(data)));
                var tracks = demux.getAudioTracks();
                if (tracks.isEmpty()) throw new IOException(I18n.tr("better_uiux.media.no_tracks"));
                track = tracks.get(0);
                var meta = track.getMeta();
                if (meta.getCodec() != org.jcodec.common.Codec.AAC || meta.getCodecPrivate() == null) throw bad(String.valueOf(meta.getCodec()));
                ByteBuffer cp = meta.getCodecPrivate().duplicate();
                byte[] asc = new byte[cp.remaining()];
                cp.get(asc);
                dec = dev.magyul.betteruiux.shaded.jaad.aac.Decoder.create(asc);
                var acm = meta.getAudioCodecMeta();
                rate = acm != null && acm.getSampleRate() > 0 ? acm.getSampleRate() : 44100;
                duration = meta.getTotalDuration();
            } catch (IOException e) {
                throw e;
            } catch (Exception e) {
                throw new IOException(I18n.tr("better_uiux.media.cannot_open", e.getMessage()), e);
            }
        }

        static boolean hasAudio(byte[] data) {
            try {
                return !org.jcodec.containers.mp4.demuxer.MP4Demuxer.createMP4Demuxer(
                        org.jcodec.common.io.ByteBufferSeekableByteChannel.readFromByteBuffer(ByteBuffer.wrap(data))).getAudioTracks().isEmpty();
            } catch (Exception e) {
                return false;
            }
        }

        @Override int sampleRate() { return rate; }

        @Override double durationSec() { return duration; }

        @Override protected short[] read() throws IOException {
            for (;;) {
                org.jcodec.common.model.Packet p = track.nextFrame();
                if (p == null) return null;
                ByteBuffer pd = p.getData().duplicate();
                // JCodec 의 MP4 디먹서는 AAC 패킷 앞에 ADTS 머리(7바이트, CRC 가 있으면 9바이트)를 붙여 준다: 떼고 넘긴다
                if (pd.remaining() > 9 && (pd.get(pd.position()) & 0xFF) == 0xFF && (pd.get(pd.position() + 1) & 0xF6) == 0xF0)
                    pd.position(pd.position() + ((pd.get(pd.position() + 1) & 1) == 1 ? 7 : 9));
                byte[] frame = new byte[pd.remaining()];
                pd.get(frame);
                try {
                    dec.decodeFrame(frame, buf);
                } catch (RuntimeException e) {
                    continue;                                          // 깨진 패킷은 건너뛴다
                } catch (Exception e) {
                    continue;
                }
                if (buf.getBitsPerSample() != 16) continue;
                byte[] d = buf.getData();
                int ch = Math.max(1, buf.getChannels()), frames = d.length / (2 * ch);
                if (frames == 0) continue;
                short[] in = new short[frames * ch];
                ByteBuffer.wrap(d).order(buf.isBigEndian() ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(in);
                return toStereo(in, frames, ch);
            }
        }

        @Override Track reopen() throws IOException { return new Mp4Aac(data); }
    }

    // ---- Ogg (Vorbis: JOrbis, Opus: Concentus) ----

    static final class Ogg extends Track {
        private final byte[] data;
        private final com.jcraft.jogg.SyncState sync = new com.jcraft.jogg.SyncState();
        private final com.jcraft.jogg.StreamState stream = new com.jcraft.jogg.StreamState();
        private final com.jcraft.jogg.Page page = new com.jcraft.jogg.Page();
        private final com.jcraft.jogg.Packet packet = new com.jcraft.jogg.Packet();
        private int fed;
        private boolean streamInit;
        private int serial;
        private final int rate, channels;
        private final double duration;
        // Vorbis
        private com.jcraft.jorbis.Info vi;
        private com.jcraft.jorbis.DspState vd;
        private com.jcraft.jorbis.Block vb;
        private final float[][][] pcmf = new float[1][][];
        private final int[] index;
        // Opus
        private io.github.jaredmdobson.concentus.OpusDecoder opus;
        private short[] opusOut;
        private int preSkip;

        Ogg(byte[] data) throws IOException {
            this.data = data;
            sync.init();
            if (!nextPacket()) throw bad("ogg");
            byte[] head = java.util.Arrays.copyOfRange(packet.packet_base, packet.packet, packet.packet + packet.bytes);
            if (head.length >= 19 && tag(head, 0, "OpusHead")) {
                channels = Math.max(1, Math.min(2, head[9] & 0xFF));
                preSkip = (head[10] & 0xFF) | (head[11] & 0xFF) << 8;
                rate = 48000;
                try {
                    opus = new io.github.jaredmdobson.concentus.OpusDecoder(48000, channels);
                } catch (Exception e) {
                    throw new IOException(I18n.tr("better_uiux.media.cannot_open", e.getMessage()), e);
                }
                opusOut = new short[5760 * channels];
                if (!nextPacket()) throw bad("OpusTags");                   // 두 번째 패킷 = 태그
                index = null;
                duration = Math.max(0, lastGranule(data) - preSkip) / 48000.0;
            } else if (head.length >= 7 && head[0] == 1 && tag(head, 1, "vorbis")) {
                vi = new com.jcraft.jorbis.Info();
                com.jcraft.jorbis.Comment vc = new com.jcraft.jorbis.Comment();
                vi.init();
                vc.init();
                if (vi.synthesis_headerin(vc, packet) < 0) throw bad("vorbis id");
                for (int i = 0; i < 2; i++) {                               // 주석, 코드북 헤더
                    if (!nextPacket() || vi.synthesis_headerin(vc, packet) < 0) throw bad("vorbis header");
                }
                rate = vi.rate;
                channels = vi.channels;
                vd = new com.jcraft.jorbis.DspState();
                vd.synthesis_init(vi);
                vb = new com.jcraft.jorbis.Block(vd);
                index = new int[vi.channels];
                duration = Math.max(0, lastGranule(data)) / (double) Math.max(1, rate);
            } else {
                throw bad("ogg codec");
            }
            if (rate < 1000 || channels < 1) throw bad("rate=" + rate);
        }

        /** 다음 패킷(첫 논리 스트림만). 끝이면 false. */
        private boolean nextPacket() {
            for (;;) {
                if (streamInit && stream.packetout(packet) == 1) return true;
                if (!nextPage()) return false;
                if (!streamInit) {
                    serial = page.serialno();
                    stream.init(serial);
                    streamInit = true;
                }
                if (page.serialno() == serial) stream.pagein(page);
            }
        }

        private boolean nextPage() {
            for (;;) {
                int r = sync.pageout(page);
                if (r == 1) return true;
                if (fed >= data.length) return false;
                int n = Math.min(8192, data.length - fed);
                int at = sync.buffer(n);
                System.arraycopy(data, fed, sync.data, at, n);
                sync.wrote(n);
                fed += n;
            }
        }

        /** 마지막 Ogg 페이지의 granule 위치(=끝 샘플 번호). 못 찾으면 0. */
        static long lastGranule(byte[] d) {
            for (int i = d.length - 27; i >= Math.max(0, d.length - 65536); i--) {
                if (d[i] == 'O' && d[i + 1] == 'g' && d[i + 2] == 'g' && d[i + 3] == 'S') {
                    long g = ByteBuffer.wrap(d, i + 6, 8).order(ByteOrder.LITTLE_ENDIAN).getLong();
                    if (g > 0) return g;
                }
            }
            return 0;
        }

        @Override int sampleRate() { return rate; }

        @Override double durationSec() { return duration; }

        @Override protected short[] read() throws IOException {
            return opus != null ? readOpus() : readVorbis();
        }

        private short[] readVorbis() {
            for (;;) {
                int n = vd.synthesis_pcmout(pcmf, index);
                if (n > 0) {
                    float[][] p = pcmf[0];
                    short[] out = new short[n * 2];
                    int r = channels > 1 ? 1 : 0;
                    for (int i = 0; i < n; i++) {
                        out[2 * i] = clamp(p[0][index[0] + i]);
                        out[2 * i + 1] = clamp(p[r][index[r] + i]);
                    }
                    vd.synthesis_read(n);
                    return out;
                }
                if (!nextPacket()) return null;
                if (vb.synthesis(packet) == 0) vd.synthesis_blockin(vb);
            }
        }

        private short[] readOpus() {
            for (;;) {
                if (!nextPacket()) return null;
                int n;
                try {
                    n = opus.decode(packet.packet_base, packet.packet, packet.bytes, opusOut, 0, 5760, false);
                } catch (Exception e) {
                    continue;                                              // 깨진 패킷
                }
                int skip = Math.min(preSkip, n);
                preSkip -= skip;
                int frames = n - skip;
                if (frames <= 0) continue;
                short[] in = new short[frames * channels];
                System.arraycopy(opusOut, skip * channels, in, 0, frames * channels);
                return toStereo(in, frames, channels);
            }
        }

        @Override Track reopen() throws IOException { return new Ogg(data); }
    }

    // ---- FLAC (jFLAC) ----

    static final class Flac extends Track {
        private final byte[] data;
        private final org.jflac.FLACDecoder dec;
        private final int rate, channels, bytes;
        private final double duration;

        Flac(byte[] data) throws IOException {
            this.data = data;
            dec = new org.jflac.FLACDecoder(new ByteArrayInputStream(data));
            dec.readMetadata();
            org.jflac.metadata.StreamInfo si = dec.getStreamInfo();
            if (si == null) throw bad("flac streaminfo");
            rate = si.getSampleRate();
            channels = si.getChannels();
            bytes = (si.getBitsPerSample() + 7) / 8;
            if (rate < 1000 || channels < 1 || bytes < 1 || bytes > 4) throw bad("flac fmt");
            duration = si.getTotalSamples() / (double) rate;
        }

        @Override int sampleRate() { return rate; }

        @Override double durationSec() { return duration; }

        @Override protected short[] read() throws IOException {
            for (;;) {
                org.jflac.frame.Frame f = dec.readNextFrame();
                if (f == null) return null;
                org.jflac.util.ByteData bd = dec.decodeFrame(f, null);
                int frames = bd.getLen() / (bytes * channels);
                if (frames <= 0) continue;
                byte[] d = bd.getData();
                short[] in = new short[frames * channels];
                for (int i = 0; i < in.length; i++) in[i] = sampleLE(d, i * bytes, bytes);
                if (bytes == 1) for (int i = 0; i < in.length; i++) in[i] = (short) (d[i] << 8);   // FLAC 8비트는 부호 있음
                return toStereo(in, frames, channels);
            }
        }

        @Override Track reopen() throws IOException { return new Flac(data); }
    }

    // ---- 도우미 ----

    static boolean tag(byte[] d, int off, String s) {
        byte[] t = s.getBytes(StandardCharsets.US_ASCII);
        if (off < 0 || off + t.length > d.length) return false;
        for (int i = 0; i < t.length; i++) if (d[off + i] != t[i]) return false;
        return true;
    }

    static IOException bad(String what) { return new IOException(I18n.tr("better_uiux.media.bad_format", what)); }
}
