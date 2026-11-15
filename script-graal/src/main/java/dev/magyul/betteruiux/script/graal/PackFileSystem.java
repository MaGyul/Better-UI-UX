package dev.magyul.betteruiux.script.graal;

import dev.magyul.betteruiux.core.script.StorageRegistry;
import java.io.IOException;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.channels.NonWritableChannelException;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.AccessMode;
import java.nio.file.DirectoryStream;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.FileTime;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * {@code require()} 전용 읽기 전용 파일 시스템. 팩 하나만 보인다: 가상 루트 {@link #root()} 아래 경로를 팩 루트 기준 상대 경로로 바꿔
 * 문서의 {@code UiSource} 에서 읽는다(기존 폴더, jar, 서버에서 받은 팩 모두 같다). 실제 디스크에는 닿지 않는다.
 *
 * <p>막는 것: 쓰기/만들기/지우기, 루트 밖 경로(절대 경로, {@code ..}), 허용되지 않은 확장자, 저장소 파일, 1MB 넘는 파일, 256개 넘는 모듈.
 * 가상 루트는 운영체제에 맞는 절대 경로(임시 폴더 아래의 없는 폴더)라서 경로 계산(resolve/normalize)은 기본 Path 로 한다.
 */
final class PackFileSystem implements org.graalvm.polyglot.io.FileSystem {
    static final int MAX_FILE = 1024 * 1024, MAX_MODULES = 256;
    private static final Set<String> EXTENSIONS = Set.of(".js", ".cjs", ".uijs", ".json");
    private static final Path ROOT = Path.of(System.getProperty("java.io.tmpdir"), "better-uiux-pack").toAbsolutePath().normalize();

    private volatile Function<String, String> reader = p -> null;
    private final Map<String, byte[]> cache = new ConcurrentHashMap<>();

    /** 가상 팩 루트. */
    static Path root() { return ROOT; }

    void setReader(Function<String, String> r) {
        this.reader = r == null ? p -> null : r;
        cache.clear();
    }

    /** 가상 경로 → 팩 상대 경로("lib/x.js"). 루트 밖이면 null. */
    static String relative(Path p) {
        Path n = p.toAbsolutePath().normalize();
        if (!n.startsWith(ROOT)) return null;
        String rel = ROOT.relativize(n).toString().replace('\\', '/');
        if (rel.startsWith("..")) return null;
        return rel;
    }

    private static boolean allowedFile(String rel) {
        if (rel == null || rel.isEmpty()) return false;
        if (StorageRegistry.isStorageFile(rel)) return false;
        int dot = rel.lastIndexOf('.');
        if (dot < rel.lastIndexOf('/')) return false;
        return dot >= 0 && EXTENSIONS.contains(rel.substring(dot).toLowerCase(Locale.ROOT));
    }

    /** 파일 내용(없거나 막힌 파일이면 null). */
    private byte[] read(String rel) throws IOException {
        if (!allowedFile(rel)) return null;
        byte[] cached = cache.get(rel);
        if (cached != null) return cached;
        String text;
        try {
            text = reader.apply(rel);
        } catch (RuntimeException e) {
            return null;
        }
        if (text == null) return null;
        byte[] b = text.getBytes(StandardCharsets.UTF_8);
        if (b.length > MAX_FILE) throw new IOException("module too large: " + rel);
        if (cache.size() >= MAX_MODULES) throw new IOException("too many modules");
        cache.put(rel, b);
        return b;
    }

    /**
     * 직접 만든 require 로더용: 팩 상대 경로("lib/x.js")의 내용(없거나 막힌 파일이면 null). 규칙은 파일 시스템 경로와 같다
     * (허용 확장자, 저장소 파일 금지, 크기와 개수 한도). 경로는 이미 정규화돼 있어야 한다({@code ..}, 절대 경로, 역슬래시, {@code :} 금지).
     */
    String source(String rel) throws IOException {
        if (rel == null || rel.isEmpty() || rel.startsWith("/") || rel.indexOf('\\') >= 0 || rel.indexOf(':') >= 0) return null;
        for (String seg : rel.split("/", -1)) {
            if (seg.isEmpty() || seg.equals(".") || seg.equals("..")) return null;
        }
        byte[] b = read(rel);
        return b == null ? null : new String(b, StandardCharsets.UTF_8);
    }

    private boolean isFile(Path p) {
        try {
            return read(relative(p)) != null;
        } catch (IOException e) {
            return false;
        }
    }

    /** 디렉터리로 본다: 루트이거나, 확장자가 허용 목록에 없고 파일도 아닌 루트 안의 경로. */
    private boolean isDirectory(Path p) {
        String rel = relative(p);
        if (rel == null) return false;
        if (rel.isEmpty()) return true;
        return !allowedFile(rel) && !StorageRegistry.isStorageFile(rel);
    }

    private Path checked(Path p) throws IOException {
        if (relative(p) == null) throw new AccessDeniedException(p.toString(), null, "outside of the UI pack");
        return p;
    }

    @Override
    public Path parsePath(URI uri) {
        if (!"file".equalsIgnoreCase(uri.getScheme())) throw new UnsupportedOperationException("only file paths");
        return Path.of(uri);
    }

    @Override
    public Path parsePath(String path) { return ROOT.getFileSystem().getPath(path); }

    @Override
    public void checkAccess(Path path, Set<? extends AccessMode> modes, LinkOption... linkOptions) throws IOException {
        checked(path);
        if (modes.contains(AccessMode.WRITE) || modes.contains(AccessMode.EXECUTE)) throw new AccessDeniedException(path.toString());
        if (!isDirectory(path) && !isFile(path)) throw new NoSuchFileException(path.toString());
    }

    @Override
    public void createDirectory(Path dir, FileAttribute<?>... attrs) throws IOException { throw new AccessDeniedException(dir.toString()); }

    @Override
    public void delete(Path path) throws IOException { throw new AccessDeniedException(path.toString()); }

    @Override
    public SeekableByteChannel newByteChannel(Path path, Set<? extends OpenOption> options, FileAttribute<?>... attrs) throws IOException {
        checked(path);
        for (OpenOption o : options) {
            if (o == StandardOpenOption.WRITE || o == StandardOpenOption.APPEND || o == StandardOpenOption.CREATE
                    || o == StandardOpenOption.CREATE_NEW || o == StandardOpenOption.DELETE_ON_CLOSE || o == StandardOpenOption.TRUNCATE_EXISTING) {
                throw new AccessDeniedException(path.toString());
            }
        }
        byte[] data = read(relative(path));
        if (data == null) throw new NoSuchFileException(path.toString());
        return new ReadOnlyChannel(data);
    }

    @Override
    public DirectoryStream<Path> newDirectoryStream(Path dir, DirectoryStream.Filter<? super Path> filter) throws IOException {
        throw new AccessDeniedException(dir.toString(), null, "listing is not allowed");
    }

    @Override
    public Path toAbsolutePath(Path path) { return path.isAbsolute() ? path : ROOT.resolve(path); }

    @Override
    public Path toRealPath(Path path, LinkOption... linkOptions) throws IOException {
        Path abs = toAbsolutePath(path).normalize();
        checked(abs);
        return abs;
    }

    @Override
    public Map<String, Object> readAttributes(Path path, String attributes, LinkOption... options) throws IOException {
        checked(path);
        boolean file = isFile(path), dir = !file && isDirectory(path);
        if (!file && !dir) throw new NoSuchFileException(path.toString());
        Map<String, Object> m = new HashMap<>();
        FileTime zero = FileTime.fromMillis(0);
        m.put("isRegularFile", file);
        m.put("isDirectory", dir);
        m.put("isSymbolicLink", false);
        m.put("isOther", false);
        m.put("size", file ? (long) read(relative(path)).length : 0L);
        m.put("lastModifiedTime", zero);
        m.put("lastAccessTime", zero);
        m.put("creationTime", zero);
        m.put("fileKey", null);
        return m;
    }

    /** 바이트 배열 위의 읽기 전용 채널. */
    private static final class ReadOnlyChannel implements SeekableByteChannel {
        private final byte[] data;
        private int pos;
        private boolean open = true;

        ReadOnlyChannel(byte[] data) { this.data = data; }

        @Override public int read(ByteBuffer dst) {
            if (pos >= data.length) return -1;
            int n = Math.min(dst.remaining(), data.length - pos);
            dst.put(data, pos, n);
            pos += n;
            return n;
        }

        @Override public int write(ByteBuffer src) { throw new NonWritableChannelException(); }

        @Override public long position() { return pos; }

        @Override public SeekableByteChannel position(long p) {
            pos = (int) Math.max(0, Math.min(p, data.length));
            return this;
        }

        @Override public long size() { return data.length; }

        @Override public SeekableByteChannel truncate(long size) { throw new NonWritableChannelException(); }

        @Override public boolean isOpen() { return open; }

        @Override public void close() { open = false; }
    }
}
