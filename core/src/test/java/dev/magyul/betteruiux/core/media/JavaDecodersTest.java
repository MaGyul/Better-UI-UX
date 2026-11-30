package dev.magyul.betteruiux.core.media;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

/** 순수 Java 해독기. 픽스처는 0.5초, 440Hz 사인파(진폭 1/8), 영상 64×36 12fps(core/src/test/resources/media). */
class JavaDecodersTest {
    static Path fixture(String name) {
        try {
            return Path.of(JavaDecodersTest.class.getResource("/media/" + name).toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    record Decoded(MediaDecoder.Info info, List<MediaDecoder.VideoFrame> video, short[] pcm, List<Long> pts) {
        int samples() { return pcm.length / 2; }
    }

    static Decoded decodeAll(MediaDecoder d) throws IOException {
        List<MediaDecoder.VideoFrame> v = new ArrayList<>();
        List<Long> pts = new ArrayList<>();
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        List<short[]> chunks = new ArrayList<>();
        for (MediaDecoder.Packet p; (p = d.next()) != null; ) {
            pts.add(p.ptsMs());
            if (p instanceof MediaDecoder.VideoFrame f) v.add(f);
            else if (p instanceof MediaDecoder.AudioChunk a) chunks.add(a.pcm());
        }
        int n = chunks.stream().mapToInt(c -> c.length).sum();
        short[] all = new short[n];
        int at = 0;
        for (short[] c : chunks) {
            System.arraycopy(c, 0, all, at, c.length);
            at += c.length;
        }
        return new Decoded(d.info(), v, all, pts);
    }

    /** 왼쪽 채널의 영점 교차로 잰 주파수. */
    static double frequency(short[] pcm, int rate) {
        int crossings = 0, frames = pcm.length / 2;
        int from = frames / 10, to = frames - frames / 10;                 // 앞뒤(코덱 지연/꼬리)는 뺀다
        for (int i = from + 1; i < to; i++) if ((pcm[2 * (i - 1)] < 0) != (pcm[2 * i] < 0)) crossings++;
        return crossings / 2.0 / ((to - from) / (double) rate);
    }

    static double rms(short[] pcm) {
        double s = 0;
        for (short x : pcm) s += x * (double) x;
        return Math.sqrt(s / Math.max(1, pcm.length));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"a.wav,wav,44100", "a.mp3,mp3,44100", "a.m4a,m4a,44100", "a.ogg,ogg,44100", "a.opus,opus,48000", "a.flac,flac,44100"})
    void decodesAudio(String file, String ext, int rate) throws Exception {
        try (MediaDecoder d = JavaDecoders.open(fixture(file), ext, MediaDecoder.Options.DEFAULT)) {
            Decoded r = decodeAll(d);
            assertFalse(r.info().hasVideo());
            assertTrue(r.info().hasAudio());
            assertEquals(rate, r.info().sampleRate());
            assertEquals(0.5, r.info().durationSec(), 0.08, "길이");
            assertEquals(0.5, r.samples() / (double) rate, 0.08, "해독한 샘플 수");
            assertEquals(440, frequency(r.pcm(), rate), 15, "440Hz 사인파");
            assertEquals(2896, rms(r.pcm()), 1000, "진폭 1/8 사인파의 RMS(ogg 픽스처는 인코더가 약 -3dB 로 만든다)");
            for (int i = 1; i < r.pts().size(); i++) assertTrue(r.pts().get(i) >= r.pts().get(i - 1), "pts 는 줄어들지 않는다");
        }
    }

    @Test void decodesH264VideoWithAacAudio() throws Exception {
        try (MediaDecoder d = JavaDecoders.open(fixture("h264_aac.mp4"), "mp4", MediaDecoder.Options.DEFAULT)) {
            Decoded r = decodeAll(d);
            assertTrue(r.info().hasVideo());
            assertTrue(r.info().hasAudio());
            assertEquals(64, r.info().width());
            assertEquals(36, r.info().height());
            assertEquals(12, r.info().fps(), 0.5);
            assertEquals(6, r.video().size());
            assertEquals(64 * 36, r.video().getFirst().argb().length);
            assertEquals(0xFF, r.video().getFirst().argb()[0] >>> 24, "불투명");
            assertEquals(440, frequency(r.pcm(), 44100), 15);
            for (int i = 1; i < r.pts().size(); i++) assertTrue(r.pts().get(i) >= r.pts().get(i - 1), "영상/소리가 시각 순으로 섞인다");
        }
    }

    @Test void optionsSkipTracks() throws Exception {
        try (MediaDecoder d = JavaDecoders.open(fixture("h264_aac.mp4"), "mp4", new MediaDecoder.Options(960, true, false))) {
            Decoded r = decodeAll(d);
            assertFalse(r.info().hasAudio());
            assertEquals(0, r.pcm().length);
            assertEquals(6, r.video().size());
        }
        try (MediaDecoder d = JavaDecoders.open(fixture("h264_aac.mp4"), "mp4", new MediaDecoder.Options(960, false, true))) {
            Decoded r = decodeAll(d);
            assertFalse(r.info().hasVideo());
            assertTrue(r.video().isEmpty());
            assertTrue(r.pcm().length > 0);
        }
    }

    @Test void seekSkipsAhead() throws Exception {
        try (MediaDecoder d = JavaDecoders.open(fixture("h264_aac.mp4"), "mp4", MediaDecoder.Options.DEFAULT)) {
            decodeAll(d);                                              // 끝까지 간 뒤에도
            d.seek(0.25);
            Decoded r = decodeAll(d);
            long firstVideo = r.video().getFirst().ptsMs();
            assertTrue(firstVideo <= 250 && firstVideo > 250 - 84, "목표 직전 프레임부터: " + firstVideo);
            assertEquals(0.25, r.samples() / 44100.0, 0.05, "남은 소리 ≈ 0.25초");
            d.seek(0);
            assertEquals(6, decodeAll(d).video().size(), "처음으로");
        }
        try (MediaDecoder d = JavaDecoders.open(fixture("a.ogg"), "ogg", MediaDecoder.Options.DEFAULT)) {
            d.seek(0.4);
            MediaDecoder.Packet p = d.next();
            assertEquals(400, p.ptsMs(), 2);
        }
    }

    /** 같은 파일을 여러 해독기가 열어도 파일 바이트는 한 벌만 올린다(영상을 많이 복제하면 OutOfMemoryError 가 났다). */
    @Test void decodersOfTheSameFileShareOneCopy() throws Exception {
        Path f = fixture("h264_aac.mp4");
        java.util.List<MediaDecoder> open = new java.util.ArrayList<>();
        try {
            for (int i = 0; i < 6; i++) open.add(JavaDecoders.open(f, "mp4", MediaDecoder.Options.DEFAULT));
            byte[] a = JavaDecoders.bytes(f, java.nio.file.Files.size(f)), b = JavaDecoders.bytes(f, java.nio.file.Files.size(f));
            org.junit.jupiter.api.Assertions.assertSame(a, b, "열린 해독기가 있는 동안 같은 배열을 나눠 쓴다");
            for (MediaDecoder d : open) org.junit.jupiter.api.Assertions.assertNotNull(d.next(), "나눠 쓴 바이트로도 각자 해독한다");
        } finally {
            for (MediaDecoder d : open) d.close();
        }
    }

    @Test void webmNeedsFfmpeg() {
        assertThrows(JavaDecoders.NeedsFfmpegException.class, () -> JavaDecoders.open(fixture("vp8_opus.webm"), "webm", MediaDecoder.Options.DEFAULT));
        assertFalse(JavaDecoders.supports("mkv"));
        assertFalse(JavaDecoders.supports("avi"));
    }

    @Test void garbageIsRejected() {
        for (String ext : List.of("wav", "mp3", "ogg", "flac", "m4a")) {
            assertThrows(IOException.class, () -> JavaDecoders.open(new byte[] {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16}, ext, MediaDecoder.Options.DEFAULT), ext);
        }
    }

    @Test void extensions() {
        assertEquals("webm", MediaFormats.extension("https://cdn.example.com/a/intro.WebM?x=1#sha256=ab"));
        assertEquals("", MediaFormats.extension("file:noext"));
        assertEquals("", MediaFormats.extension("dir.v2/file"));
        assertTrue(MediaFormats.isAudio("assets/snd/click.ogg"));
        assertTrue(MediaFormats.isVideo("file:demo.mkv"));
        assertFalse(MediaFormats.isMedia("file:demo.png"));
    }
}
