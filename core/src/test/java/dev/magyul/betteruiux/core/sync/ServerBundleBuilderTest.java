package dev.magyul.betteruiux.core.sync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.i18n.Msg;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 서버 번들 만들기: 문제 파일만 빼기(크기·개수·대소문자 중복), 폴더가 zip 을 이김, 깨진 manifest 의 발행 거절. */
class ServerBundleBuilderTest {
    @TempDir Path dir;

    private static void write(Path root, String rel, String text) throws IOException {
        Path f = root.resolve(rel);
        Files.createDirectories(f.getParent());
        Files.writeString(f, text);
    }

    private static void zip(Path file, Map<String, String> entries) throws IOException {
        Files.createDirectories(file.getParent());
        try (OutputStream out = Files.newOutputStream(file); ZipOutputStream z = new ZipOutputStream(out)) {
            for (var e : entries.entrySet()) {
                z.putNextEntry(new ZipEntry(e.getKey()));
                z.write(e.getValue().getBytes(StandardCharsets.UTF_8));
                z.closeEntry();
            }
        }
    }

    private static ServerBundleBuilder.Result build(Path serverUi) {
        return ServerBundleBuilder.build(serverUi, false, null, List.of());
    }

    @Test
    void oversizeFileIsDroppedAndTheRestKept() throws Exception {
        Path ui = dir.resolve("server-ui");
        write(ui, "a.uiml", "<screen/>");
        write(ui, "c.uiml", "<screen/>");
        Path big = ui.resolve("b.png");
        try (RandomAccessFile f = new RandomAccessFile(big.toFile(), "rw")) {
            f.setLength(SyncLimits.MAX_FILE_BYTES + 1L);
        }
        ServerBundleBuilder.Result r = build(ui);
        assertEquals(List.of("a.uiml", "c.uiml"), List.copyOf(r.files().keySet()), r.warnings().toString());
        assertEquals(1, r.warnings().size(), r.warnings().toString());
        assertTrue(r.warnings().get(0).contains("b.png"), r.warnings().toString());
        Bundle.manifestOf(r.files());                                       // 남은 번들은 검사를 통과한다
    }

    @Test
    void fileCountLimitKeepsTheFirstFilesInPathOrder() throws Exception {
        Path ui = dir.resolve("server-ui");
        int n = SyncLimits.MAX_FILES + 5;
        for (int i = 0; i < n; i++) write(ui, String.format("s%03d.uiml", i), "<screen/>");
        ServerBundleBuilder.Result r = build(ui);
        assertEquals(SyncLimits.MAX_FILES, r.files().size());
        assertTrue(r.files().containsKey("s000.uiml"));
        assertFalse(r.files().containsKey(String.format("s%03d.uiml", n - 1)));
        assertEquals(5, r.warnings().size(), r.warnings().toString());
        Bundle.manifestOf(r.files());
    }

    @Test
    void caseOnlyDuplicateKeepsOneAndWarns() throws Exception {
        Path ui = dir.resolve("server-ui");
        // Windows 폴더에는 대소문자만 다른 두 파일을 만들 수 없으므로 zip 안에 넣는다(zip 은 대소문자를 가린다)
        Map<String, String> entries = new LinkedHashMap<>();
        entries.put("manifest.json", "{\"format\": 1}");
        entries.put("index.uiml", "<screen id='lower'/>");
        entries.put("Index.uiml", "<screen id='upper'/>");
        zip(ui.resolve("shop.zip"), entries);
        ServerBundleBuilder.Result r = build(ui);
        assertTrue(r.files().containsKey("shop/manifest.json"), r.files().keySet().toString());
        assertTrue(r.files().containsKey("shop/Index.uiml"), r.files().keySet().toString());   // 경로 순으로 먼저인 것이 남는다
        assertFalse(r.files().containsKey("shop/index.uiml"), r.files().keySet().toString());
        assertEquals(1, r.warnings().size(), r.warnings().toString());
        Bundle.manifestOf(r.files());                                       // 전에는 여기서 중복 경로로 번들 전체가 꺼졌다
    }

    @Test
    void folderBeatsZipOfTheSameName() throws Exception {
        Path ui = dir.resolve("server-ui");
        write(ui, "shop/manifest.json", "{\"format\": 1}");
        write(ui, "shop/index.uiml", "<screen id='folder'/>");
        zip(ui.resolve("shop.zip"), Map.of("manifest.json", "{\"format\": 1}", "index.uiml", "<screen id='zip'/>", "extra.uiml", "<screen/>"));
        ServerBundleBuilder.Result r = build(ui);
        assertEquals("<screen id='folder'/>", new String(r.files().get("shop/index.uiml"), StandardCharsets.UTF_8));
        assertFalse(r.files().containsKey("shop/extra.uiml"), r.files().keySet().toString());
        assertEquals(1, r.warnings().size(), r.warnings().toString());
        assertTrue(r.warnings().get(0).contains("shop.zip"), r.warnings().toString());
    }

    @Test
    void zipBeatsAFolderThatIsNotAPack() throws Exception {
        Path ui = dir.resolve("server-ui");
        write(ui, "shop/logo.png", "png");                                   // manifest 없는 폴더(팩이 아님)
        zip(ui.resolve("shop.zip"), Map.of("manifest.json", "{\"format\": 1}", "index.uiml", "<screen id='zip'/>"));
        ServerBundleBuilder.Result r = build(ui);
        assertEquals(List.of("shop/index.uiml", "shop/manifest.json"), r.files().keySet().stream().sorted().toList(), r.warnings().toString());
        assertTrue(r.warnings().stream().anyMatch(w -> w.contains("shop/")), r.warnings().toString());
        Bundle.manifestOf(r.files());
    }

    @Test
    void zipBeatsAFolderWithABrokenManifest() throws Exception {
        Path ui = dir.resolve("server-ui");
        write(ui, "shop/manifest.json", "not json");
        write(ui, "shop/index.uiml", "<screen id='folder'/>");
        zip(ui.resolve("shop.zip"), Map.of("manifest.json", "{\"format\": 1}", "index.uiml", "<screen id='zip'/>"));
        ServerBundleBuilder.Result r = build(ui);
        assertEquals("<screen id='zip'/>", new String(r.files().get("shop/index.uiml"), StandardCharsets.UTF_8), r.warnings().toString());
        assertEquals("{\"format\": 1}", new String(r.files().get("shop/manifest.json"), StandardCharsets.UTF_8));
    }

    @Test
    void sharedPacksZipIsReserved() throws Exception {
        Path ui = dir.resolve("server-ui");
        zip(ui.resolve("_PACKS.zip"), Map.of("manifest.json", "{\"format\": 1}", "x/y/index.uiml", "<screen/>"));
        ServerBundleBuilder.Result r = build(ui);
        assertTrue(r.files().isEmpty(), r.files().keySet().toString());
        assertEquals(1, r.warnings().size(), r.warnings().toString());
    }

    @Test
    void manifestGetsASlotBeforeTheRestOfThePack() throws Exception {
        Path ui = dir.resolve("server-ui");
        for (int i = 0; i < SyncLimits.MAX_FILES - 1; i++) write(ui, String.format("a%03d.uiml", i), "<screen/>");
        // 경로 순이면 shop/a.uiml 이 shop/manifest.json 보다 먼저라, 마지막 자리를 a.uiml 이 먹고 manifest 만 빠졌다
        write(ui, "shop/a.uiml", "<screen/>");
        write(ui, "shop/manifest.json", "{\"format\": 1}");
        ServerBundleBuilder.Result r = build(ui);
        assertTrue(r.files().containsKey("shop/manifest.json"), r.files().keySet().toString());
        assertEquals(SyncLimits.MAX_FILES, r.files().size());
    }

    @Test
    void packIsDroppedWholeWhenItsManifestCannotBeLoaded() throws Exception {
        Path ui = dir.resolve("server-ui");
        write(ui, "shop/a.uiml", "<screen/>");
        write(ui, "keep.uiml", "<screen/>");
        try (RandomAccessFile f = new RandomAccessFile(ui.resolve("shop/manifest.json").toFile(), "rw")) {
            f.setLength(SyncLimits.MAX_FILE_BYTES + 1L);                    // manifest 만 크기 상한에 걸린다
        }
        ServerBundleBuilder.Result r = build(ui);
        assertEquals(List.of("keep.uiml"), List.copyOf(r.files().keySet()), r.warnings().toString());   // shop/a.uiml 이 평면 하위 폴더로 남지 않는다
    }

    @Test
    void brokenPackDoesNotTakeSlots() throws Exception {
        Path ui = dir.resolve("server-ui");
        write(ui, "bad/manifest.json", "not json");
        for (int i = 0; i < 5; i++) write(ui, "bad/" + i + ".uiml", "<screen/>");
        for (int i = 0; i < SyncLimits.MAX_FILES; i++) write(ui, String.format("s%03d.uiml", i), "<screen/>");
        ServerBundleBuilder.Result r = build(ui);
        assertEquals(SyncLimits.MAX_FILES, r.files().size(), r.warnings().toString());
        assertTrue(r.files().containsKey(String.format("s%03d.uiml", SyncLimits.MAX_FILES - 1)));
    }

    @Test
    void readIsBoundedEvenWhenTheSizeLies() {
        Map<String, byte[]> files = new LinkedHashMap<>();
        java.util.ArrayList<String> warnings = new java.util.ArrayList<>();
        ServerBundleBuilder.Acc acc = new ServerBundleBuilder.Acc(files, warnings);
        long[] read = {0};
        // 머리(또는 확인 뒤 커진 파일)는 0 바이트라고 하지만 끝없이 나오는 스트림
        acc.add("big.png", "big.png", 0, () -> new java.io.InputStream() {
            @Override public int read() { read[0]++; return 0; }
            @Override public int read(byte[] b, int off, int len) { read[0] += len; return len; }
        });
        assertTrue(files.isEmpty());
        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(read[0] <= SyncLimits.MAX_FILE_BYTES + 1L + 65536, "read " + read[0]);
    }

    @Test
    void publishRejectsCaseDuplicatesAndZipFolders() throws Exception {
        Map<String, byte[]> current = Map.of("shop/index.uiml", "<screen/>".getBytes(StandardCharsets.UTF_8));
        Msg dup = ServerBundleBuilder.checkPublishedPacks(current, Map.of("Shop/index.uiml", "<screen/>".getBytes(StandardCharsets.UTF_8)));
        assertNotNull(dup);
        assertEquals("better_uiux.sync.publish.case_duplicate", dup.key());
        Msg dup2 = ServerBundleBuilder.checkPublish(current, new SyncMessage.BundleManifest("", List.of(new SyncMessage.FileEntry("SHOP/index.uiml", new byte[32], 9))));
        assertNotNull(dup2);
        assertEquals("better_uiux.sync.publish.case_duplicate", dup2.key());
        assertNull(ServerBundleBuilder.checkPublishedPacks(current, Map.of("shop/index.uiml", "<screen/>".getBytes(StandardCharsets.UTF_8))));

        Path ui = dir.resolve("server-ui");
        zip(ui.resolve("Shop.zip"), Map.of("manifest.json", "{\"format\": 1}"));
        Msg zip = ServerBundleBuilder.checkPublishZips(ui, build(ui).files(), List.of("shop/manifest.json"));
        assertNotNull(zip);
        assertEquals("better_uiux.sync.publish.zip_exists", zip.key());
        assertNull(ServerBundleBuilder.checkPublishZips(ui, build(ui).files(), List.of("other/a.uiml", "shop.uiml")));
    }

    @Test
    void publishIntoAFolderThatAlreadyBeatsTheZipIsAccepted() throws Exception {
        Path ui = dir.resolve("server-ui");
        write(ui, "shop/manifest.json", "{\"format\": 1}");
        write(ui, "shop/index.uiml", "<screen id='folder'/>");
        zip(ui.resolve("shop.zip"), Map.of("manifest.json", "{\"format\": 1, \"name\": \"old\"}", "index.uiml", "<screen id='zip'/>"));
        Map<String, byte[]> current = build(ui).files();
        // 시작할 때 zip 은 빠졌고 지금 번들도 재시작한 뒤도 폴더다: 폴더 갱신은 받는다
        assertNull(ServerBundleBuilder.checkPublishZips(ui, current, List.of("shop/index.uiml")));
        // 폴더가 팩이 아니어서 zip 이 이기고 있으면 거절한다
        Path ui2 = dir.resolve("server-ui2");
        write(ui2, "shop/logo.png", "png");
        zip(ui2.resolve("shop.zip"), Map.of("manifest.json", "{\"format\": 1}", "index.uiml", "<screen id='zip'/>"));
        Msg why = ServerBundleBuilder.checkPublishZips(ui2, build(ui2).files(), List.of("shop/index.uiml"));
        assertNotNull(why);
        assertEquals("better_uiux.sync.publish.zip_exists", why.key());
    }

    @Test
    void folderIsKeptWhenTheZipIsNotAPack() throws Exception {
        Path ui = dir.resolve("server-ui");
        write(ui, "index.uiml", "<screen/>");
        write(ui, "icons/coin.png", "png");                                  // 평면 화면이 쓰는 그림 폴더(팩이 아님)
        zip(ui.resolve("icons.zip"), Map.of("coin.png", "png"));             // manifest.json 없는 그냥 압축 파일
        write(ui, "bad name/a.png", "png");
        zip(ui.resolve("bad name.zip"), Map.of("manifest.json", "{\"format\": 1}"));   // 팩 이름이 틀린 zip
        write(ui, "broken/b.png", "png");
        Files.writeString(ui.resolve("broken.zip"), "not a zip");           // 깨진 zip
        write(ui, "dead/c.png", "png");
        zip(ui.resolve("dead.zip"), Map.of("manifest.json", "not json", "index.uiml", "<screen/>"));   // manifest 가 깨진 zip
        ServerBundleBuilder.Result r = build(ui);
        assertTrue(r.files().containsKey("icons/coin.png"), r.warnings().toString());
        assertTrue(r.files().containsKey("broken/b.png"), r.warnings().toString());
        assertTrue(r.files().containsKey("dead/c.png"), r.warnings().toString());
        assertTrue(r.files().containsKey("bad name/a.png"), r.warnings().toString());
        assertFalse(r.files().containsKey("dead/index.uiml"), r.files().keySet().toString());
        assertFalse(r.warnings().stream().anyMatch(w -> w.contains("files are not served")), r.warnings().toString());
        // zip 이 팩이 아니어서 폴더가 남았으면 그 폴더로 발행하는 것도 받는다(지금도 재시작한 뒤에도 폴더의 파일만 간다)
        for (String name : List.of("icons", "broken", "dead")) {
            assertNull(ServerBundleBuilder.checkPublishZips(ui, r.files(), List.of(name + "/new.png")), name);
        }
    }

    @Test
    void caseOnlyFolderAndZipPairs() throws Exception {
        // 올바른 팩 폴더 Shop/ 와 shop.zip: zip 을 뺀다
        Path ui = dir.resolve("server-ui");
        write(ui, "Shop/manifest.json", "{\"format\": 1}");
        write(ui, "Shop/index.uiml", "<screen id='folder'/>");
        zip(ui.resolve("shop.zip"), Map.of("manifest.json", "{\"format\": 1}", "index.uiml", "<screen id='zip'/>"));
        ServerBundleBuilder.Result r = build(ui);
        assertEquals(List.of("Shop/index.uiml", "Shop/manifest.json"), r.files().keySet().stream().sorted().toList(), r.warnings().toString());
        Bundle.manifestOf(r.files());
        // 팩이 아닌 Shop/ 와 올바른 shop.zip: Shop/* 를 빼고 대소문자 중복이 남지 않는다
        Path ui2 = dir.resolve("server-ui2");
        write(ui2, "Shop/index.uiml", "<screen id='folder'/>");
        zip(ui2.resolve("shop.zip"), Map.of("manifest.json", "{\"format\": 1}", "index.uiml", "<screen id='zip'/>"));
        ServerBundleBuilder.Result r2 = build(ui2);
        assertEquals(List.of("shop/index.uiml", "shop/manifest.json"), r2.files().keySet().stream().sorted().toList(), r2.warnings().toString());
        assertEquals("<screen id='zip'/>", new String(r2.files().get("shop/index.uiml"), StandardCharsets.UTF_8));
        Bundle.manifestOf(r2.files());
    }

    @Test
    void zipEntryWithABadPathIsWarned() throws Exception {
        Path ui = dir.resolve("server-ui");
        zip(ui.resolve("p.zip"), Map.of("manifest.json", "{\"format\": 1}", "index.uiml", "<screen/>", "notes.txt", "x"));
        ServerBundleBuilder.Result r = build(ui);
        assertTrue(r.files().containsKey("p/index.uiml"));
        assertFalse(r.files().containsKey("p/notes.txt"));
        assertEquals(1, r.warnings().size(), r.warnings().toString());
    }

    @Test
    void publishedPackWithABrokenManifestIsRejected() {
        Map<String, byte[]> current = Map.of("shop/manifest.json", "{\"format\": 1}".getBytes(StandardCharsets.UTF_8),
                "shop/index.uiml", "<screen/>".getBytes(StandardCharsets.UTF_8));
        Msg broken = ServerBundleBuilder.checkPublishedPacks(current, Map.of("shop/manifest.json", "{\"format\": 9}".getBytes(StandardCharsets.UTF_8)));
        assertNotNull(broken);
        assertEquals("better_uiux.sync.publish.broken_pack", broken.key());
        assertNotNull(ServerBundleBuilder.checkPublishedPacks(Map.of(), Map.of("new/manifest.json", "not json".getBytes(StandardCharsets.UTF_8),
                "new/index.uiml", "<screen/>".getBytes(StandardCharsets.UTF_8))));
        // 올바른 팩, 지금 manifest 를 그대로 쓰는 파일 하나 발행, 팩이 아닌 하위 폴더, 평면 화면은 받는다
        assertNull(ServerBundleBuilder.checkPublishedPacks(current, Map.of("shop/index.uiml", "<screen/>".getBytes(StandardCharsets.UTF_8))));
        assertNull(ServerBundleBuilder.checkPublishedPacks(Map.of(), Map.of("sub/a.uiml", "<screen/>".getBytes(StandardCharsets.UTF_8),
                "flat.uiml", "<screen/>".getBytes(StandardCharsets.UTF_8))));
    }
}
