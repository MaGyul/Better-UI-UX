package dev.magyul.betteruiux.core.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.diag.ErrorPanel;
import dev.magyul.betteruiux.core.diag.ErrorView;
import dev.magyul.betteruiux.core.diag.SourcePos;
import dev.magyul.betteruiux.core.diag.UiDiagnostic;
import dev.magyul.betteruiux.core.doc.source.UiPack;
import dev.magyul.betteruiux.core.doc.source.UiPacks;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** C3c: 게임 밖 폴더 연결(UiPacks.setLinked), 오류 화면의 위치 줄 누르기(편집기로 열기), 찾기 파일의 권한. */
class BridgeFeaturesTest {
    private static final String MANIFEST = "{\"format\": 1, \"name\": \"Shop\"}";

    @AfterEach
    void reset() {
        UiPacks.setLinked(List.of());
        UiPacks.rescan(null, List.of());
    }

    @Test
    void linkedFolderComesFirstAndUsesASafeName(@TempDir Path tmp) throws Exception {
        Path packs = tmp.resolve("uiuxpacks"), inGame = packs.resolve("shop"), outside = tmp.resolve("repo/Shop");
        Files.createDirectories(inGame);
        Files.createDirectories(outside);
        Files.writeString(inGame.resolve("manifest.json"), MANIFEST);
        Files.writeString(outside.resolve("manifest.json"), MANIFEST);
        UiPacks.rescan(packs, List.of());
        assertEquals(inGame, UiPacks.get("packs:shop").root());

        List<String> problems = UiPacks.setLinked(List.of(outside));
        UiPack p = UiPacks.get("packs:shop");
        assertNotNull(p);
        assertEquals(outside, p.root(), "연결한 폴더가 같은 id 의 uiuxpacks 팩보다 먼저");
        assertTrue(p.writable());
        assertTrue(problems.stream().anyMatch(s -> s.contains("packs:shop")), "uiuxpacks 쪽은 중복으로 알린다: " + problems);
        assertEquals("my_pack__1_", UiPacks.linkedName(Path.of("My Pack (1)")));
        assertEquals(List.of(outside), UiPacks.linked());

        List<String> missing = UiPacks.setLinked(List.of(tmp.resolve("gone")));
        assertTrue(missing.stream().anyMatch(s -> s.contains("gone")), missing.toString());
        assertEquals(inGame, UiPacks.get("packs:shop").root(), "연결이 풀리면 게임 안 팩으로 돌아간다");
    }

    @Test
    void discoveryTempFileIsOwnerOnlyBeforeTheTokenIsWritten(@TempDir Path dir) throws Exception {
        assumeTrue(dir.getFileSystem().supportedFileAttributeViews().contains("posix"), "POSIX 권한이 없는 파일 시스템(Windows 는 홈 폴더 ACL)");
        Path f = dir.resolve("1.json.tmp");
        Files.writeString(f, "old");                                 // 지난번 비정상 종료로 남은 것
        Files.setPosixFilePermissions(f, PosixFilePermissions.fromString("rw-r--r--"));
        BridgeDiscovery.createPrivate(f);
        assertEquals(PosixFilePermissions.fromString("rw-------"), Files.getPosixFilePermissions(f), "8.6-11: 만들 때부터 600");
        assertEquals(0, Files.size(f));
    }

    @Test
    void clickingTheLocationRowAsksToOpenIt() {
        UiDiagnostic d = UiDiagnostic.error(UiDiagnostic.Kind.SCRIPT, "TypeError: nope").at(new SourcePos("assets/js/shop.uijs", 12, 3));
        ErrorView view = new ErrorView();
        AtomicReference<SourcePos> opened = new AtomicReference<>();
        view.setOnOpen(opened::set);
        view.update(List.of(new ErrorPanel.Item(null, d, 1)));
        view.openAll();
        DrawList g = new DrawList();
        view.paint(g, new FixedMetrics(), 400, 300, -1, -1);
        DrawCommand.DrawText link = g.commands().stream().filter(c -> c instanceof DrawCommand.DrawText t && t.text().equals("assets/js/shop.uijs:12:3"))
                .map(c -> (DrawCommand.DrawText) c).findFirst().orElseThrow();
        assertTrue(view.mouseClicked(link.x() + 2, link.y() + 2));
        assertEquals(new SourcePos("assets/js/shop.uijs", 12, 3), opened.get());
        assertTrue(view.isOpen(), "열기는 오류 화면을 닫지 않는다");
    }
}
