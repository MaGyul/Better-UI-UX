package dev.magyul.betteruiux.core.mcv;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.doc.source.UiLocation;
import dev.magyul.betteruiux.core.doc.source.UiPacks;
import dev.magyul.betteruiux.core.script.Json;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** UI 팩 안의 구조물 파일 찾기: 문서 기준 상대 경로, 팩 루트, 다른 팩(dependencies), 팩 밖으로 나가기 방지. */
class McvStructureFilesTest {
    @TempDir Path dir;

    @AfterEach
    void closePacks() {
        UiPacks.rescan(null, List.of());
    }

    private static void write(Path root, String rel, byte[] data) throws IOException {
        Path f = root.resolve(rel);
        Files.createDirectories(f.getParent());
        Files.write(f, data);
    }

    private static void write(Path root, String rel, String text) throws IOException {
        write(root, rel, text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private Path packs() throws IOException {
        Path packs = dir.resolve("uiuxpacks");
        write(packs.resolve("app"), "manifest.json", "{\"format\": 1, \"dependencies\": [\"packs:common\"]}");
        write(packs.resolve("app"), "index.uiml", "<screen></screen>");
        write(packs.resolve("app"), "village/index.uiml", "<screen></screen>");
        write(packs.resolve("app"), "village/hut.nbt", new byte[] {1});
        write(packs.resolve("app"), "structures/house.nbt", new byte[] {2});
        write(packs.resolve("common"), "manifest.json", "{\"format\": 1}");
        write(packs.resolve("common"), "structures/tower.nbt", new byte[] {3});
        write(packs.resolve("private"), "manifest.json", "{\"format\": 1}");
        write(packs.resolve("private"), "structures/vault.nbt", new byte[] {4});
        write(dir, "outside.nbt", new byte[] {9});
        write(packs, "loose.nbt", new byte[] {9});
        assertTrue(UiPacks.rescan(packs, List.of()).isEmpty());
        return packs;
    }

    @Test
    void resolvesLikeOtherPackReferences() throws IOException {
        packs();
        UiLocation doc = UiPacks.locate("packs:app/village");
        assertNotNull(doc);
        assertArrayEquals(new byte[] {1}, McvStructureFiles.fromPack(doc, "hut", 1024), "문서가 있는 폴더 기준");
        assertArrayEquals(new byte[] {1}, McvStructureFiles.fromPack(doc, "hut.nbt", 1024), ".nbt 를 적어도 된다");
        assertArrayEquals(new byte[] {2}, McvStructureFiles.fromPack(doc, "../structures/house", 1024), "상위 폴더");
        assertArrayEquals(new byte[] {2}, McvStructureFiles.fromPack(doc, "/structures/house", 1024), "팩 루트 기준");
        assertArrayEquals(new byte[] {2}, McvStructureFiles.fromPack(doc, "packs:app/structures/house", 1024), "자기 팩을 id 로");
        assertArrayEquals(new byte[] {3}, McvStructureFiles.fromPack(doc, "packs:common/structures/tower", 1024), "dependencies 에 적은 팩");
        assertArrayEquals(new byte[] {2}, McvStructureFiles.fromPack(UiPacks.locate("packs:app"), "structures/house", 1024));
    }

    @Test
    void refusesToLeaveThePackOrReachUndeclaredPacks() throws IOException {
        packs();
        UiLocation doc = UiPacks.locate("packs:app/village");
        assertNull(McvStructureFiles.fromPack(doc, "missing", 1024), "없는 파일");
        assertNull(McvStructureFiles.fromPack(doc, "../../loose", 1024), "팩 폴더 밖");
        assertNull(McvStructureFiles.fromPack(doc, "../../../outside", 1024));
        assertNull(McvStructureFiles.fromPack(doc, "/../loose", 1024));
        assertNull(McvStructureFiles.fromPack(doc, "packs:private/structures/vault", 1024), "dependencies 에 없는 팩");
        assertNull(McvStructureFiles.fromPack(doc, "packs:common/../private/structures/vault", 1024));
        assertNull(McvStructureFiles.fromPack(doc, "packs:nope/x", 1024));
        assertThrows(IOException.class, () -> McvStructureFiles.fromPack(doc, "hut", 0), "크기 상한");

        assertNull(McvStructureFiles.fromPack(null, "hut", 1024));
        assertNull(McvStructureFiles.fromPack(UiLocation.legacy(dir, "x.uiml"), "outside", 1024), "팩이 아닌 문서는 기존 자리만 본다");
    }

    @Test
    void onlyPlainNamesFallBackToTheConfigFolder() {
        assertTrue(McvStructureFiles.plainName("house"));
        assertTrue(McvStructureFiles.plainName("village/house"));
        for (String bad : new String[] {"../secret", "a/../../b", "/abs", "\\abs", "packs:app/x", "", " ", null}) {
            assertFalse(McvStructureFiles.plainName(bad), String.valueOf(bad));
        }
    }

    @Test
    void hostPassesPackStyleNamesToTheLoader() throws IOException {
        packs();
        UiLocation doc = UiPacks.locate("packs:app/village");
        McvHost h = new McvHost();
        h.setStructureLoader(name -> McvStructureFiles.fromPack(doc, name, McvNbt.MAX_COMPRESSED));
        int w = ((Double) ((Map<?, ?>) Json.parse(h.invoke("{\"cmd\":\"createWorld\",\"x\":4,\"y\":4,\"z\":4}"))).get("value")).intValue();
        // 파일은 찾지만 내용이 NBT 가 아니다 → "찾을 수 없습니다" 가 아니라 형식 오류. 이름 검사를 통과해 로더까지 갔다는 뜻이다.
        for (String name : new String[] {"/structures/house", "../structures/house", "packs:common/structures/tower"}) {
            Map<?, ?> r = (Map<?, ?>) Json.parse(h.invoke("{\"cmd\":\"loadStructure\",\"world\":" + w + ",\"name\":\"" + name + "\"}"));
            assertEquals(Boolean.FALSE, r.get("ok"), name);
            assertFalse(String.valueOf(r.get("error")).contains("잘못된 구조물 이름"), r.toString());
            assertFalse(String.valueOf(r.get("error")).contains("찾을 수 없"), r.toString());
        }
        Map<?, ?> gone = (Map<?, ?>) Json.parse(h.invoke("{\"cmd\":\"loadStructure\",\"world\":" + w + ",\"name\":\"../../loose\"}"));
        assertTrue(String.valueOf(gone.get("error")).contains("찾을 수 없"), gone.toString());
        Map<?, ?> chars = (Map<?, ?>) Json.parse(h.invoke("{\"cmd\":\"loadStructure\",\"world\":" + w + ",\"name\":\"a b\"}"));
        assertTrue(String.valueOf(chars.get("error")).contains("잘못된 구조물 이름"), chars.toString());
    }
}
