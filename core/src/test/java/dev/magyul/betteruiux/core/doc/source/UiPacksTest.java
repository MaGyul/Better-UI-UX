package dev.magyul.betteruiux.core.doc.source;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiDocumentLoader;
import dev.magyul.betteruiux.core.doc.UiFileWatcher;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** UI 팩: 폴더/zip/모드 세 방식, manifest, id 해석, 상대 경로, 이미지 주소, 경로 탈출 방지. */
class UiPacksTest {
    @TempDir Path dir;

    @AfterEach
    void closePacks() {
        UiPacks.rescan(null, List.of());                             // zip 을 닫아야 임시 폴더를 지울 수 있다
    }

    /** docs/필요 작업.txt 의 예시 구조. */
    private static void writeExample(Path root) throws IOException {
        write(root, "manifest.json", "{\"format\": 1, \"name\": \"Test\", \"styles\": [\"assets/css/base.uicss\"]}");
        write(root, "assets/css/base.uicss", "label { color: gray } panel { width: 1 }");
        write(root, "assets/css/main.uicss", "@import 'more.uicss'; .a { color: red; background-image: url(../img/bg.png) }");
        write(root, "assets/css/more.uicss", ".a { height: 9 } image.logo { src: ../img/logo.png }");
        write(root, "assets/js/main.uijs", "function hello() {}");
        write(root, "assets/img/bg.png", "x");
        write(root, "parts/card.uiml", "<fragment><image id='inc' src='../assets/img/logo.png'/><script src='../assets/js/main.uijs'/></fragment>");
        write(root, "index.uiml", """
            <screen>
              <link href="assets/css/main.uicss"/>
              <label id='x' class='a' text='index'/>
              <image id='i' src="assets/img/logo.png"/>
              <image id='t' src="minecraft:textures/block/dirt.png"/>
              <panel id='p' style="background-image: url('assets/img/bg.png')"/>
            </screen>""");
        write(root, "file_test.uiml", "<screen><label id='x' text='file'/></screen>");
        write(root, "folder_test/index.uiml", """
            <screen>
              <link href="../assets/css/main.uicss"/>
              <link href="/assets/css/more.uicss"/>
              <include src="/parts/card"/>
              <label id='x' class='a' text='folder'/>
            </screen>""");
    }

    private static void write(Path root, String rel, String text) throws IOException {
        Path f = root.resolve(rel);
        Files.createDirectories(f.getParent());
        Files.writeString(f, text);
    }

    private static void zip(Path src, Path zipFile, String prefix) throws IOException {
        try (OutputStream out = Files.newOutputStream(zipFile); ZipOutputStream z = new ZipOutputStream(out); var walk = Files.walk(src)) {
            for (Path p : (Iterable<Path>) walk.filter(Files::isRegularFile)::iterator) {
                z.putNextEntry(new ZipEntry(prefix + src.relativize(p).toString().replace('\\', '/')));
                z.write(Files.readAllBytes(p));
                z.closeEntry();
            }
        }
    }

    private static UiDocument open(String id) throws Exception {
        UiLocation loc = UiPacks.locate(id);
        assertNotNull(loc, id);
        UiDocument d = UiDocumentLoader.load(loc, new FixedMetrics());
        d.layout(200, 200);
        return d;
    }

    private static String text(UiDocument d) { return d.findById("x").node.attr("text"); }

    @Test
    void folderPackOpensEntryFilesAndFolders() throws Exception {
        Path packs = dir.resolve("uiuxpacks");
        writeExample(packs.resolve("test"));
        List<String> problems = UiPacks.rescan(packs, List.of());
        assertTrue(problems.isEmpty(), problems.toString());
        UiPack pack = UiPacks.get("packs:test");
        assertEquals(UiPack.Kind.FOLDER, pack.kind());
        assertTrue(pack.writable());

        UiDocument index = open("packs:test");
        assertEquals("index", text(index));
        assertTrue(index.warnings().isEmpty(), index.warnings().toString());
        assertEquals("file", text(open("packs:test/file_test.uiml")));
        assertEquals("file", text(open("packs:test/file_test")));
        assertEquals("folder", text(open("packs:test/folder_test")));                 // 폴더 → 그 안의 index.uiml
        assertEquals("folder", text(open("packs:test/folder_test/index.uiml")));
        assertEquals("packs:test/folder_test/index", UiPacks.locate("packs:test/folder_test").id());
        assertEquals("packs:test/index", UiPacks.locate("packs:test").id());

        assertNull(UiPacks.locate("packs:nope"));
        assertNull(UiPacks.locate("test"));                                           // 콜론이 없으면 기존 방식 id
        assertThrows(NoSuchFileException.class, () -> open("packs:test/missing"));
        assertEquals(List.of("packs:test/file_test", "packs:test/folder_test/index", "packs:test/index", "packs:test/parts/card"),
                pack.source().screenIds());
    }

    @Test
    void relativeReferencesResolveAgainstTheReferringFile() throws Exception {
        Path packs = dir.resolve("uiuxpacks");
        writeExample(packs.resolve("test"));
        UiPacks.rescan(packs, List.of());

        UiDocument index = open("packs:test");
        assertEquals("red", index.findById("x").style.get("color"));                 // manifest styles(gray) 는 가장 낮은 우선순위
        assertEquals("9", index.findById("x").style.get("height"));                   // main.uicss 의 @import 는 main.uicss 기준
        assertEquals("1", index.findById("p").style.get("width"));                    // manifest 의 styles
        // 이미지: 시트의 url() 은 시트 기준, 속성은 문서 기준. 게임 텍스처(ns:path)는 그대로
        assertEquals("url(\"uipack://packs/test/assets/img/bg.png\")", index.findById("x").style.get("background-image"));
        assertEquals("uipack://packs/test/assets/img/logo.png", index.findById("i").style.get("src"));
        assertEquals("minecraft:textures/block/dirt.png", index.findById("t").style.get("src"));
        assertEquals("url(\"uipack://packs/test/assets/img/bg.png\")", index.findById("p").style.get("background-image"));
        assertEquals("assets/img/logo.png", index.findById("i").node.attr("src"));     // 메인 문서의 속성은 원문 그대로(에디터용)

        UiDocument folder = open("packs:test/folder_test");
        assertTrue(folder.warnings().isEmpty(), folder.warnings().toString());
        assertEquals("red", folder.findById("x").style.get("color"));                // ../assets/css/main.uicss
        assertEquals("uipack://packs/test/assets/img/logo.png", folder.findById("inc").style.get("src"));   // include 된 조각은 그 파일 기준
        assertEquals("packs:test/assets/js/main.uijs", folder.query("script").attr("src"));
        // 문서 위치 기준으로 스크립트를 읽는다
        UiLocation loc = UiPacks.locate("packs:test/folder_test");
        assertTrue(loc.source().readScript(loc.path(), "../assets/js/main.uijs").orElse("").contains("hello"));
        assertTrue(loc.source().readScript(loc.path(), "packs:test/assets/js/main.uijs").isPresent());
        assertEquals("uipack://packs/test/assets/img/bg.png".length(), UiPacks.SCHEME.length() + "packs/test/assets/img/bg.png".length());
        assertEquals("x", new String(UiPacks.readAsset("uipack://packs/test/assets/img/bg.png", 100), StandardCharsets.UTF_8));
        assertTrue(UiPacks.assetStamp("uipack://packs/test/assets/img/bg.png") > 0);
        assertThrows(IOException.class, () -> UiPacks.readAsset("uipack://packs/test/assets/img/none.png", 100));
        assertThrows(IOException.class, () -> UiPacks.readAsset("uipack://packs/test/assets/css/main.uicss", 3));   // 크기 상한
    }

    /**
     * code-issues 8.7-1: 팩 본 문서의 {@code <audio>}/{@code <video>} 상대 {@code src}·{@code poster}. 재생기(백엔드의 요소 찾기)는 속성을 읽고
     * 그리기는 계산된 스타일의 src 를 넘기는데, 둘 다 {@link UiDocument#assetUrl} 로 같은 {@code uipack://} 주소를 본다(전에는 찾기가 날것의 경로를 넘겨
     * {@code <audio>} 는 재생되지 않고 {@code <video>} 는 250ms 마다 재생기를 다시 만들었다). poster 는 속성을 바로 읽어 아예 바뀌지 않았다.
     */
    @Test
    void mainDocumentMediaAddressesResolveOnceForPaintingAndPlayers() throws Exception {
        Path packs = dir.resolve("uiuxpacks");
        writeExample(packs.resolve("test"));
        write(packs.resolve("test"), "screens/media.uiml", """
            <screen>
              <video id='v' src='../media/clip.mp4' poster='../media/poster.png' width='32' height='18' autoplay='false'/>
              <audio id='a' src='/media/bgm.ogg'/>
              <video id='f' src='file:x.mp4' poster='minecraft:textures/block/dirt.png' width='32' height='18' autoplay='false'/>
            </screen>""");
        UiPacks.rescan(packs, List.of());
        UiDocument d = open("packs:test/screens/media");
        java.util.Map<String, String> painted = new java.util.HashMap<>();
        d.setMediaHost(new UiDocument.MediaHost() {
            @Override public void frame(UiDocument doc) { }

            @Override public String texture(dev.magyul.betteruiux.core.xml.UiNode node, String src) {
                painted.put(node.attr("id"), src);
                return src;
            }
        });
        dev.magyul.betteruiux.api.DrawList l = new dev.magyul.betteruiux.api.DrawList();
        d.paint(l, 0, 0);
        List<String> textures = l.commands().stream().filter(c -> c instanceof dev.magyul.betteruiux.api.DrawCommand.DrawTexture)
                .map(c -> ((dev.magyul.betteruiux.api.DrawCommand.DrawTexture) c).texture()).toList();

        assertEquals("uipack://packs/test/media/clip.mp4", d.assetUrl(d.query("#v").attr("src")), "문서 위치(screens/) 기준");
        assertEquals("uipack://packs/test/media/bgm.ogg", d.assetUrl(d.query("#a").attr("src")), "/ 는 팩 루트");
        assertEquals(d.assetUrl(d.query("#v").attr("src")), painted.get("v"), "그리기가 넘긴 src 와 재생기가 찾는 src 가 같다");
        assertTrue(textures.contains("uipack://packs/test/media/poster.png"), "상대 poster 도 팩 파일로: " + textures);
        assertEquals("file:x.mp4", d.assetUrl("file:x.mp4"));
        assertEquals("file:x.mp4", painted.get("f"));
        assertTrue(textures.contains("minecraft:textures/block/dirt.png"), textures.toString());
        assertEquals("../media/clip.mp4", d.query("#v").attr("src"), "속성은 원문 그대로(에디터용)");
        assertEquals("https://example.com/a.mp4", d.assetUrl("https://example.com/a.mp4"));
        assertEquals("{x}", d.assetUrl("{x}"));
        assertNull(d.assetUrl(null));

        UiDocument plain = UiDocument.parse("<screen><video src='clip.mp4'/></screen>", new FixedMetrics());
        assertEquals("clip.mp4", plain.assetUrl("clip.mp4"), "팩이 아닌 문서는 그대로");
    }

    /**
     * include 로 들어온 조각의 {@code <video poster>} 는 그 조각 파일 기준이다. 전에는 {@link PackAssets#absolutize} 가 poster 를 바꾸지 않아
     * 그리기가 날것의 값을 본 문서({@code screens/}) 기준으로 풀었다(다른 파일이나 없는 텍스처).
     */
    @Test
    void includedFragmentPosterResolvesAgainstTheFragment() throws Exception {
        Path packs = dir.resolve("uiuxpacks");
        writeExample(packs.resolve("test"));
        write(packs.resolve("test"), "parts/clip.uiml", """
            <fragment><video id='v' src='clip.mp4' poster='thumb.png' width='32' height='18' autoplay='false'/></fragment>""");
        write(packs.resolve("test"), "screens/inc.uiml", "<screen><include src='../parts/clip'/></screen>");
        UiPacks.rescan(packs, List.of());
        UiDocument d = open("packs:test/screens/inc");
        d.setMediaHost(new UiDocument.MediaHost() {
            @Override public void frame(UiDocument doc) { }

            @Override public String texture(dev.magyul.betteruiux.core.xml.UiNode node, String src) { return src; }
        });
        dev.magyul.betteruiux.api.DrawList l = new dev.magyul.betteruiux.api.DrawList();
        d.paint(l, 0, 0);
        List<String> textures = l.commands().stream().filter(c -> c instanceof dev.magyul.betteruiux.api.DrawCommand.DrawTexture)
                .map(c -> ((dev.magyul.betteruiux.api.DrawCommand.DrawTexture) c).texture()).toList();

        assertEquals("uipack://packs/test/parts/clip.mp4", d.assetUrl(d.query("#v").attr("src")));
        assertEquals("uipack://packs/test/parts/thumb.png", d.query("#v").attr("poster"), "조각 기준으로 미리 바뀐다");
        assertTrue(textures.contains("uipack://packs/test/parts/thumb.png"), "조각 기준 poster: " + textures);
        assertFalse(textures.contains("uipack://packs/test/screens/thumb.png"), textures.toString());
    }

    @Test
    void zipPackBehavesLikeFolderButIsReadOnly() throws Exception {
        Path src = dir.resolve("src");
        writeExample(src);
        Path packs = Files.createDirectories(dir.resolve("uiuxpacks"));
        zip(src, packs.resolve("zipped.zip"), "");
        zip(src, packs.resolve("wrapped.zip"), "wrapped-1.0/");           // 폴더째 압축한 zip
        List<String> problems = UiPacks.rescan(packs, List.of());
        assertTrue(problems.isEmpty(), problems.toString());

        for (String id : List.of("packs:zipped", "packs:wrapped")) {
            UiPack pack = UiPacks.get(id);
            assertEquals(UiPack.Kind.ZIP, pack.kind());
            assertFalse(pack.writable());
            assertTrue(pack.source().watchRoot().isEmpty());
            assertThrows(IOException.class, () -> pack.source().write("index.uiml", "<screen/>"));
            UiDocument d = open(id);
            assertEquals("index", text(d));
            assertEquals("red", d.findById("x").style.get("color"));
            assertEquals("folder", text(open(id + "/folder_test")));
            assertTrue(open(id + "/folder_test").warnings().isEmpty());
        }
        UiPack before = UiPacks.get("packs:zipped");
        UiPacks.rescan();
        assertSame(before, UiPacks.get("packs:zipped"));                 // 바뀌지 않은 zip 은 다시 열지 않는다
        assertEquals("index", text(open("packs:zipped")));
    }

    @Test
    void modPackUsesModIdAsNamespace() throws Exception {
        Path uiux = dir.resolve("mod/uiux");
        writeExample(uiux.resolve("shop"));
        List<String> problems = UiPacks.rescan(null, List.of(new UiPacks.ModRoot("my-mod", uiux), new UiPacks.ModRoot("packs", uiux),
                new UiPacks.ModRoot("absent", dir.resolve("none"))));
        assertEquals(1, problems.size(), problems.toString());            // 'packs' 는 모드 id 로 쓸 수 없다
        assertEquals(UiPack.Kind.MOD, UiPacks.get("my-mod:shop").kind());
        assertNull(UiPacks.get("packs:shop"));
        assertEquals("folder", text(open("my-mod:shop/folder_test/index.uiml")));
        assertEquals("uipack://my-mod/shop/assets/img/logo.png", open("my-mod:shop").findById("i").style.get("src"));
    }

    @Test
    void pathsCannotEscapeThePack() throws Exception {
        Path packs = dir.resolve("uiuxpacks");
        writeExample(packs.resolve("test"));
        write(packs.resolve("other"), "manifest.json", "{\"format\": 1}");
        write(packs.resolve("other"), "secret.uicss", ".a { color: blue }");
        Files.writeString(dir.resolve("outside.uicss"), ".a { color: green }");
        write(packs.resolve("test"), "escape.uiml", """
            <screen>
              <link href="../../outside.uicss"/>
              <link href="../other/secret.uicss"/>
              <link href="packs:other/secret.uicss"/>
              <include src="../../outside"/>
              <label id='x' class='a' text='e'/>
            </screen>""");
        UiPacks.rescan(packs, List.of());
        UiDocument d = open("packs:test/escape");
        assertEquals(4, d.warnings().size(), d.warnings().toString());   // 팩 밖 경로, 선언하지 않은 다른 팩: 모두 못 찾음
        assertNull(d.findById("x").style.get("background"));
        assertEquals("gray", d.findById("x").style.get("color"));

        assertNull(UiPacks.locate("packs:test/../other/secret"));
        assertNull(UiPacks.locate("packs:../test"));
        assertNull(PackSource.normalize("", "../a"));
        assertNull(PackSource.normalize("a", "../../b"));
        assertNull(PackSource.normalize("", "C:/x"));
        assertNull(PackSource.normalize("", "a\\b"));
        assertEquals("b", PackSource.normalize("a", "../b"));
        assertEquals("a/b/c.uiml", PackSource.normalize("a", "./b//c.uiml"));
        assertEquals("c", PackSource.normalize("a/b", "/c"));
        assertThrows(IOException.class, () -> UiPacks.get("packs:test").source().write("../x.uiml", ""));
        assertThrows(IOException.class, () -> UiPacks.readAsset("uipack://packs/test/../other/secret.uicss", 100));
    }

    @Test
    void declaredDependencyCanBeReferenced() throws Exception {
        Path packs = dir.resolve("uiuxpacks");
        write(packs.resolve("common"), "manifest.json", "{\"format\": 1}");
        write(packs.resolve("common"), "theme.uicss", ".a { color: blue; background-image: url(bg.png) }");
        write(packs.resolve("common"), "parts/title.uiml", "<label id='t' class='a' text='${text}'/>");
        write(packs.resolve("app"), "manifest.json", "{\"format\": 1, \"entry\": \"main\", \"dependencies\": [\"packs:common\", \"packs:gone\"]}");
        write(packs.resolve("app"), "main.uiml", """
            <screen>
              <link href="packs:common/theme.uicss"/>
              <include src="packs:common/parts/title" text="hi"/>
            </screen>""");
        List<String> problems = UiPacks.rescan(packs, List.of());
        assertEquals(1, problems.size(), problems.toString());            // 없는 의존 팩은 경고만
        assertTrue(problems.get(0).contains("packs:gone"));
        UiDocument d = open("packs:app");
        assertTrue(d.warnings().isEmpty(), d.warnings().toString());
        assertEquals("hi", d.findById("t").node.attr("text"));
        assertEquals("blue", d.findById("t").style.get("color"));
        assertEquals("url(\"uipack://packs/common/bg.png\")", d.findById("t").style.get("background-image"));   // 그 시트가 있는 팩 기준
    }

    @Test
    void badPacksAreSkippedWithAProblem() throws Exception {
        Path packs = dir.resolve("uiuxpacks");
        write(packs.resolve("nomanifest"), "index.uiml", "<screen/>");
        write(packs.resolve("badformat"), "manifest.json", "{\"format\": 2}");
        write(packs.resolve("notjson"), "manifest.json", "nope");
        write(packs.resolve("bad name"), "manifest.json", "{\"format\": 1}");
        write(packs.resolve("loose"), "manifest.json",
                "{\"format\": 1, \"entry\": \"../x\", \"styles\": \"a\", \"hud\": [\"hud/main\", 3], \"unknown\": true}");
        write(packs.resolve("loose"), "hud/main.uiml", "<screen/>");
        Files.writeString(packs.resolve("broken.zip"), "not a zip");
        Files.writeString(packs.resolve("readme.txt"), "ignored");
        List<String> problems = UiPacks.rescan(packs, List.of());
        assertEquals(List.of("packs:loose"), UiPacks.all().stream().map(UiPack::id).toList());
        assertEquals(8, problems.size(), problems.toString());            // 건너뛴 팩 5 + loose 의 경고 3
        PackManifest m = UiPacks.get("packs:loose").manifest();
        assertEquals("index.uiml", m.entry());
        assertTrue(m.styles().isEmpty());
        assertEquals(List.of("hud/main.uiml"), m.hud());
        assertEquals(List.of("packs:loose/hud/main"), UiPacks.hudIds());
    }

    @Test
    void refParsing() {
        assertEquals(new UiRef("packs", "a", ""), UiRef.parse("packs:a"));
        assertEquals(new UiRef("my-mod", "a.b", "x/y.uiml"), UiRef.parse("my-mod:a.b/x/y.uiml"));
        assertNull(UiRef.parse("shop"));
        assertNull(UiRef.parse("Packs:a"));
        assertNull(UiRef.parse("packs:"));
        assertNull(UiRef.parse("packs:a b"));
        assertNull(UiRef.parse(":a"));
    }

    @Test
    void recursiveWatcherSeesChangesInSubfolders() throws Exception {
        Path root = dir.resolve("watched");
        write(root, "assets/css/main.uicss", "a{}");
        try (UiFileWatcher w = UiFileWatcher.start(root, true)) {
            Thread.sleep(100);
            Files.writeString(root.resolve("assets/css/main.uicss"), "b{}");
            assertTrue(waitChanged(w), "하위 폴더의 변경");
            write(root, "newdir/a.uiml", "<screen/>");                    // 새 폴더도 감시한다
            assertTrue(waitChanged(w), "새 폴더");
            Thread.sleep(200);
            w.pollChanged(0);
            Files.writeString(root.resolve("newdir/a.uiml"), "<screen></screen>");
            assertTrue(waitChanged(w), "새 폴더 안의 변경");
        }
    }

    private static boolean waitChanged(UiFileWatcher w) throws InterruptedException {
        for (int i = 0; i < 100; i++) {
            if (w.pollChanged(0)) return true;
            Thread.sleep(50);
        }
        return false;
    }
}
