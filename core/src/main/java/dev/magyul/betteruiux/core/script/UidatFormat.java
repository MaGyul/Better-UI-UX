package dev.magyul.betteruiux.core.script;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.CRC32C;

/**
 * 스크립트 저장소 파일({@code .uidat}) 형식. 체크섬이 있는 바이너리이며, JS 원시값을 타입과 값 그대로 담는다.
 *
 * <pre>
 * 헤더 20바이트(big-endian): magic "UIDT" | version(1) | flags(1) | reserved(2) | entryCount(4) | payloadLength(4) | crc32c(4)
 * 본문: 항목 반복 = 키 문자열 | 값 태그(1) | 값 바이트
 *   문자열 = 태그(5: UTF-8, 6: UTF-16 코드 유닛) | varint 길이(5: 바이트 수, 6: 유닛 수) | 바이트
 *   값 태그: 0 undefined, 1 null, 2 false, 3 true, 4 number(IEEE-754 8바이트), 5/6 string, 7 bigint(varint 바이트 수 + 2의 보수)
 * </pre>
 *
 * 짝이 없는 서로게이트가 든 문자열은 UTF-8 로 쓸 수 없으므로 UTF-16 그대로 쓴다(손실 없음).
 * 읽을 때는 모든 길이·개수·태그·체크섬을 확인하고, 하나라도 틀리면 {@link FormatException} 을 던진다(깨진 파일 때문에 메모리가 폭주하지 않는다).
 */
public final class UidatFormat {
    public static final int HEADER = 20, VERSION = 1;
    /** 읽을 때 쓰는 고정 안전 상한(설정값의 한도는 쓸 때만 검사한다). */
    public static final int MAX_KEY_CHARS = 256, MAX_ENTRIES = 1_000_000;
    public static final long MAX_FILE = 256L * 1024 * 1024;
    static final byte T_UNDEFINED = 0, T_NULL = 1, T_FALSE = 2, T_TRUE = 3, T_NUMBER = 4, T_UTF8 = 5, T_UTF16 = 6, T_BIGINT = 7;
    private static final byte[] MAGIC = {'U', 'I', 'D', 'T'};

    private UidatFormat() {}

    /** 파일이 형식에 맞지 않는다. */
    public static final class FormatException extends Exception {
        public FormatException(String message) { super(message); }
    }

    // ---- 크기 ----

    private static boolean wellFormed(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isHighSurrogate(c)) {
                if (i + 1 >= s.length() || !Character.isLowSurrogate(s.charAt(i + 1))) return false;
                i++;
            } else if (Character.isLowSurrogate(c)) {
                return false;
            }
        }
        return true;
    }

    private static int utf8Length(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < 0x80) n += 1;
            else if (c < 0x800) n += 2;
            else if (Character.isHighSurrogate(c)) {
                n += 4;
                i++;
            } else n += 3;
        }
        return n;
    }

    static int varintSize(int v) {
        int n = 1;
        while ((v >>>= 7) != 0) n++;
        return n;
    }

    /** 문자열 하나(태그 포함)의 인코딩 바이트 수. */
    static long stringSize(String s) {
        if (wellFormed(s)) {
            int len = utf8Length(s);
            return 1L + varintSize(len) + len;
        }
        return 1L + varintSize(s.length()) + 2L * s.length();
    }

    /** 값 하나(태그 포함)의 인코딩 바이트 수. */
    static long valueSize(Object v) {
        if (v instanceof String s) return stringSize(s);
        if (v instanceof Double) return 1 + 8;
        if (v instanceof BigInteger b) {
            int len = b.toByteArray().length;
            return 1L + varintSize(len) + len;
        }
        return 1;                                            // undefined / null / boolean
    }

    /** 항목 하나(키 + 값)의 인코딩 바이트 수. */
    public static long entrySize(String key, Object value) { return stringSize(key) + valueSize(value); }

    // ---- 쓰기 ----

    public static byte[] encode(Map<String, Object> entries) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        for (Map.Entry<String, Object> e : entries.entrySet()) {
            writeString(body, e.getKey());
            writeValue(body, e.getValue());
        }
        byte[] payload = body.toByteArray();
        CRC32C crc = new CRC32C();
        crc.update(payload);
        ByteBuffer out = ByteBuffer.allocate(HEADER + payload.length);
        out.put(MAGIC).put((byte) VERSION).put((byte) 0).putShort((short) 0)
                .putInt(entries.size()).putInt(payload.length).putInt((int) crc.getValue()).put(payload);
        return out.array();
    }

    private static void writeVarint(ByteArrayOutputStream o, int v) {
        while ((v & ~0x7F) != 0) {
            o.write((v & 0x7F) | 0x80);
            v >>>= 7;
        }
        o.write(v);
    }

    private static void writeString(ByteArrayOutputStream o, String s) {
        if (wellFormed(s)) {
            byte[] b = s.getBytes(StandardCharsets.UTF_8);
            o.write(T_UTF8);
            writeVarint(o, b.length);
            o.writeBytes(b);
        } else {
            o.write(T_UTF16);
            writeVarint(o, s.length());
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                o.write(c >>> 8);
                o.write(c & 0xFF);
            }
        }
    }

    private static void writeValue(ByteArrayOutputStream o, Object v) {
        if (v == ScriptStorage.UNDEFINED) o.write(T_UNDEFINED);
        else if (v == ScriptStorage.NULL) o.write(T_NULL);
        else if (v instanceof Boolean b) o.write(b ? T_TRUE : T_FALSE);
        else if (v instanceof Double d) {
            o.write(T_NUMBER);
            long bits = Double.doubleToRawLongBits(d);
            for (int i = 7; i >= 0; i--) o.write((int) (bits >>> (i * 8)) & 0xFF);
        } else if (v instanceof String s) writeString(o, s);
        else if (v instanceof BigInteger b) {
            byte[] bytes = b.toByteArray();
            o.write(T_BIGINT);
            writeVarint(o, bytes.length);
            o.writeBytes(bytes);
        } else throw new IllegalArgumentException("not a storable value: " + v);
    }

    // ---- 읽기 ----

    public static Map<String, Object> decode(byte[] data) throws FormatException {
        try {
            return decodeChecked(data);
        } catch (RuntimeException e) {                                // 놓친 경계 검사가 있어도 형식 오류로 끝낸다
            throw new FormatException("malformed: " + e);
        }
    }

    private static Map<String, Object> decodeChecked(byte[] data) throws FormatException {
        if (data.length < HEADER) throw new FormatException("too short");
        if (data.length > MAX_FILE) throw new FormatException("too large");
        ByteBuffer in = ByteBuffer.wrap(data);
        for (byte m : MAGIC) if (in.get() != m) throw new FormatException("bad magic");
        int version = in.get() & 0xFF;
        if (version != VERSION) throw new FormatException("unsupported version " + version);
        if (in.get() != 0 || in.getShort() != 0) throw new FormatException("bad flags");
        int count = in.getInt(), length = in.getInt(), crcValue = in.getInt();
        if (count < 0 || count > MAX_ENTRIES) throw new FormatException("bad entry count");
        if (length != data.length - HEADER) throw new FormatException("bad payload length");
        CRC32C crc = new CRC32C();
        crc.update(data, HEADER, length);
        if ((int) crc.getValue() != crcValue) throw new FormatException("checksum mismatch");
        Map<String, Object> out = new LinkedHashMap<>(Math.min(count, 4096) * 2);
        for (int i = 0; i < count; i++) {
            if (!in.hasRemaining()) throw new FormatException("truncated");
            String key = readString(in, in.get(), MAX_KEY_CHARS);
            if (out.containsKey(key)) throw new FormatException("duplicate key");
            out.put(key, readValue(in));
        }
        if (in.hasRemaining()) throw new FormatException("trailing bytes");
        return out;
    }

    private static int readVarint(ByteBuffer in) throws FormatException {
        int v = 0;
        for (int shift = 0; shift < 35; shift += 7) {
            if (!in.hasRemaining()) throw new FormatException("truncated");
            int b = in.get() & 0xFF;
            if (shift == 28 && (b & 0xF0) != 0) throw new FormatException("varint overflow");
            v |= (b & 0x7F) << shift;
            if ((b & 0x80) == 0) {
                if (b == 0 && shift > 0) throw new FormatException("overlong varint");
                return v;
            }
        }
        throw new FormatException("varint overflow");
    }

    private static byte[] take(ByteBuffer in, long n) throws FormatException {
        if (n < 0 || n > in.remaining()) throw new FormatException("truncated");
        byte[] b = new byte[(int) n];
        in.get(b);
        return b;
    }

    private static String readString(ByteBuffer in, byte tag, int maxChars) throws FormatException {
        int len = readVarint(in);
        if (tag == T_UTF8) {
            if (len > in.remaining() || (long) len > 4L * maxChars) throw new FormatException("bad string length");
            CharsetDecoder dec = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT);
            try {
                CharBuffer cb = dec.decode(ByteBuffer.wrap(take(in, len)));
                if (cb.length() > maxChars) throw new FormatException("string too long");
                return cb.toString();
            } catch (CharacterCodingException e) {
                throw new FormatException("bad utf-8");
            }
        }
        if (tag == T_UTF16) {
            if (len > maxChars || 2L * len > in.remaining()) throw new FormatException("bad string length");
            char[] c = new char[len];
            for (int i = 0; i < len; i++) c[i] = in.getChar();
            return new String(c);
        }
        throw new FormatException("bad string tag " + tag);
    }

    private static Object readValue(ByteBuffer in) throws FormatException {
        if (!in.hasRemaining()) throw new FormatException("truncated");
        byte tag = in.get();
        return switch (tag) {
            case T_UNDEFINED -> ScriptStorage.UNDEFINED;
            case T_NULL -> ScriptStorage.NULL;
            case T_FALSE -> Boolean.FALSE;
            case T_TRUE -> Boolean.TRUE;
            case T_NUMBER -> {
                if (in.remaining() < 8) throw new FormatException("truncated");
                yield Double.longBitsToDouble(in.getLong());
            }
            case T_UTF8, T_UTF16 -> readString(in, tag, Integer.MAX_VALUE / 4);
            case T_BIGINT -> {
                int len = readVarint(in);
                if (len == 0) throw new FormatException("empty bigint");
                yield new BigInteger(take(in, len));
            }
            default -> throw new FormatException("unknown tag " + tag);
        };
    }
}
