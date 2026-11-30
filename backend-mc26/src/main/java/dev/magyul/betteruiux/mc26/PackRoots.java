package dev.magyul.betteruiux.mc26;

import dev.magyul.betteruiux.core.doc.source.UiPacks;
import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 모드의 {@code uiux} 리소스 폴더 찾기(클라이언트와 전용 서버 공통: 클라이언트 클래스를 쓰지 않는다).
 * 클라이언트는 이 팩들을 직접 열고, 서버는 이 팩을 가지지 않은 클라이언트에 배포한다.
 */
public final class PackRoots {
    private static final Logger LOG = LoggerFactory.getLogger("better_uiux");
    private static final List<FileSystem> MOD_JARS = new CopyOnWriteArrayList<>();

    private PackRoots() {}

    /**
     * 모드 하나의 내용 루트(개발 환경의 리소스 폴더 또는 모드 jar)에서 {@code uiux} 폴더를 찾는다.
     * jar 는 zip 파일 시스템으로 열어 두므로(게임이 끝날 때까지), {@code uiux/} 가 들어 있는 모드에만 부를 것.
     */
    public static List<UiPacks.ModRoot> fromContentRoots(String modId, Collection<Path> contentRoots) {
        List<UiPacks.ModRoot> out = new ArrayList<>();
        for (Path root : contentRoots) {
            try {
                if (Files.isDirectory(root)) {
                    Path dir = root.resolve("uiux");
                    if (Files.isDirectory(dir)) out.add(new UiPacks.ModRoot(modId, dir));
                } else if (Files.isRegularFile(root)) {
                    FileSystem fs = FileSystems.newFileSystem(root, (ClassLoader) null);
                    Path dir = fs.getPath("/uiux");
                    if (Files.isDirectory(dir)) {
                        MOD_JARS.add(fs);
                        out.add(new UiPacks.ModRoot(modId, dir));
                    } else {
                        fs.close();
                    }
                }
            } catch (IOException | RuntimeException e) {
                LOG.warn("[better-uiux] ui pack: cannot read the uiux folder of mod '{}': {}", modId, e.toString());
            }
        }
        return out;
    }
}
