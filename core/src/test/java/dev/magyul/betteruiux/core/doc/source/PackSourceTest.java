package dev.magyul.betteruiux.core.doc.source;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 팩 쓰기: 읽기처럼 실제 경로가 팩 밖이면 거절한다(code-issues 8.6-14). */
class PackSourceTest {
    @TempDir Path dir;
    private Path link;

    @AfterEach
    void close() throws IOException {
        UiPacks.rescan(null, List.of());
        if (link != null) Files.deleteIfExists(link);                 // 링크·정션만 지운다(가리키는 곳은 그대로)
    }

    @Test
    void writeRefusesASubfolderLinkThatLeadsOutsideThePack() throws Exception {
        Path packs = dir.resolve("uiuxpacks"), root = packs.resolve("shop"), outside = dir.resolve("outside");
        Files.createDirectories(root);
        Files.createDirectories(outside);
        Files.writeString(root.resolve("manifest.json"), "{\"format\": 1, \"name\": \"Shop\"}");
        Files.writeString(outside.resolve("a.uicss"), "x");
        assumeTrue(link(root.resolve("assets"), outside), "심볼릭 링크·정션을 만들 수 없다");
        link = root.resolve("assets");
        UiPacks.rescan(packs, List.of());
        PackSource src = UiPacks.get("packs:shop").source();
        assertTrue(src.writable());
        assertTrue(src.readText("assets/a.uicss").isEmpty(), "읽기는 팩 밖을 가리키는 링크를 거절한다");

        assertThrows(IOException.class, () -> src.write("assets/b.uicss", "y"), "쓰기도 거절한다");
        assertFalse(Files.exists(outside.resolve("b.uicss")));
        assertThrows(IOException.class, () -> src.write("assets/deep/c.uicss", "z"), "아직 없는 하위 폴더도 링크 아래면 거절");
        assertFalse(Files.exists(outside.resolve("deep")));

        src.write("index.uiml", "<screen/>");
        src.write("parts/new/card.uiml", "<fragment/>");                 // 팩 안의 새 폴더는 그대로 만든다
        assertEquals("<screen/>", Files.readString(root.resolve("index.uiml")));
        assertEquals("<fragment/>", Files.readString(root.resolve("parts/new/card.uiml")));
    }

    /** 폴더 링크를 만든다: 심볼릭 링크, 안 되면(Windows 의 권한) 정션. */
    private static boolean link(Path at, Path target) {
        try {
            Files.createSymbolicLink(at, target);
            return true;
        } catch (IOException | UnsupportedOperationException | SecurityException e) {
            // 정션으로
        }
        if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) return false;
        try {
            Process p = new ProcessBuilder("cmd", "/c", "mklink", "/J", at.toString(), target.toString()).redirectErrorStream(true).start();
            p.getInputStream().readAllBytes();
            return p.waitFor() == 0 && Files.isDirectory(at);
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
