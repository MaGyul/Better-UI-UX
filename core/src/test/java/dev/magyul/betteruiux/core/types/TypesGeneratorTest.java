package dev.magyul.betteruiux.core.types;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 타입 정의 생성: 모듈 선언, 게임 id 유니온, CSS 목록, jsconfig.json(사용자 파일 보호), 바뀐 파일만 쓰기. */
class TypesGeneratorTest {
    private static TypesGenerator.Input input(List<TypesGenerator.ModuleTypes> modules, TypesGenerator.Registry r) {
        return new TypesGenerator.Input(modules, r, List.of("color", "padding"), Map.of("color", List.of("red", "#FFFFFFFF")));
    }

    @Test
    void moduleWithTypingsIsWrappedAndIndented() {
        String out = TypesGenerator.modules(List.of(new TypesGenerator.ModuleTypes("uiux:player", "export function health(): number;\n\nexport const x: 1;", List.of("health"))));
        assertEquals("declare module \"uiux:player\" {\n    export function health(): number;\n\n    export const x: 1;\n}\n\n", out);
    }

    @Test
    void moduleWithoutTypingsGetsAnyFunctionsAndEventMethods() {
        String out = TypesGenerator.modules(List.of(new TypesGenerator.ModuleTypes("othermod:stuff/thing", null, List.of("doIt", "doIt", "on", "bad-name"))));
        assertTrue(out.startsWith("declare module \"othermod:stuff/thing\" {\n"), out);
        assertEquals(1, out.split("export function doIt\\(", -1).length - 1, "중복 함수는 한 번만");
        assertFalse(out.contains("bad-name"), "식별자가 아닌 이름은 뺀다");
        assertTrue(out.contains("export function on(type: string, listener: (event: any) => void): void;"));
        assertTrue(out.contains("export function removeAllListeners(type?: string): void;"));
    }

    @Test
    void reservedWordFunctionsAreExportedThroughAnAlias() {
        String out = TypesGenerator.modules(List.of(new TypesGenerator.ModuleTypes("othermod:worlds", null, List.of("list", "delete"))));
        assertTrue(out.contains("    function _delete(...args: any[]): any;\n    export { _delete as delete };\n"), out);
        assertFalse(out.contains("export function delete"), out);
        assertTrue(out.contains("export function list(...args: any[]): any;"));
    }

    @Test
    void invalidModuleNamesAreSkippedSoTheyCannotBreakOutOfTheString() {
        String out = TypesGenerator.modules(List.of(new TypesGenerator.ModuleTypes("x\" { evil", null, List.of("a"))));
        assertEquals("", out);
    }

    @Test
    void modulesAreSortedByName() {
        String out = TypesGenerator.modules(List.of(new TypesGenerator.ModuleTypes("uiux:b", "", List.of()), new TypesGenerator.ModuleTypes("uiux:a", "", List.of())));
        assertTrue(out.indexOf("uiux:a") < out.indexOf("uiux:b"));
    }

    @Test
    void registryUnionsAllowAnyStringAndEscape() {
        String out = TypesGenerator.registry(new TypesGenerator.Registry(List.of("minecraft:stone", "minecraft:dirt", "minecraft:stone"), List.of(),
                List.of("mod:we\"ird"), List.of(), List.of()));
        assertTrue(out.contains("    type ItemId =\n        | \"minecraft:dirt\"\n        | \"minecraft:stone\"\n        | (string & {});\n"), out);
        assertTrue(out.contains("    type BlockId = string;"), "비어 있으면 string");
        assertTrue(out.contains("| \"mod:we\\\"ird\""), out);
        assertTrue(out.startsWith("/**") && out.contains("declare namespace Uiux {"));
    }

    @Test
    void hugeUnionsFallBackToString() {
        List<String> many = new java.util.ArrayList<>();
        for (int i = 0; i <= TypesGenerator.MAX_UNION; i++) many.add("m:i" + i);
        String out = TypesGenerator.registry(new TypesGenerator.Registry(many, List.of(), List.of(), List.of(), List.of()));
        assertTrue(out.contains("type ItemId = string;"));
    }

    @Test
    void cssJsonIsValidAndSorted() {
        String out = TypesGenerator.css(List.of("padding", "color"), Map.of("color", List.of("red", "a\"b")));
        assertEquals("{\n  \"format\": 1,\n  \"properties\": {\n    \"color\": [\"red\", \"a\\\"b\"],\n    \"padding\": []\n  }\n}\n", out);
        assertEquals("{\n  \"format\": 1,\n  \"properties\": {}\n}\n", TypesGenerator.css(List.of(), Map.of()));
    }

    @Test
    void writesOnlyChangedFilesWithHeader(@TempDir Path dir) throws Exception {
        var in = input(List.of(new TypesGenerator.ModuleTypes("uiux:a", null, List.of("f"))), TypesGenerator.Registry.EMPTY);
        assertEquals(5, TypesGenerator.write(dir, in));
        assertEquals(0, TypesGenerator.write(dir, in), "같은 내용이면 다시 쓰지 않는다");
        String modules = Files.readString(dir.resolve(TypesGenerator.MODULES));
        assertTrue(modules.startsWith("// @uiux-types " + TypesGenerator.FORMAT), modules);
        assertTrue(Files.readString(dir.resolve(TypesGenerator.DOM)).startsWith("// @uiux-types"));
        var changed = input(List.of(new TypesGenerator.ModuleTypes("uiux:a", null, List.of("f", "g"))), TypesGenerator.Registry.EMPTY);
        assertEquals(1, TypesGenerator.write(dir, changed));
        try (var s = Files.list(dir)) {
            assertTrue(s.noneMatch(p -> p.toString().endsWith(".tmp")), "임시 파일이 남지 않는다");
        }
    }

    @Test
    void jsconfigIsGeneratedButUserFilesAreKept(@TempDir Path dir) throws Exception {
        Path ui = dir.resolve("config/better-uiux/ui"), types = dir.resolve("config/better-uiux/types");
        assertTrue(TypesGenerator.writeJsconfig(ui, types));
        String text = Files.readString(ui.resolve("jsconfig.json"));
        assertTrue(text.contains(TypesGenerator.GENERATED_MARK) && text.contains("\"../types/*.d.ts\"") && text.contains("\"checkJs\": true"), text);
        assertFalse(TypesGenerator.writeJsconfig(ui, types), "같으면 쓰지 않는다");

        Path pack = dir.resolve("uiuxpacks/mine");
        Files.createDirectories(pack);
        Files.writeString(pack.resolve("jsconfig.json"), "{ \"compilerOptions\": { \"strict\": true } }\n");
        assertFalse(TypesGenerator.writeJsconfig(pack, types), "표시 없는 jsconfig.json 은 사용자 것");
        assertEquals("{ \"compilerOptions\": { \"strict\": true } }\n", Files.readString(pack.resolve("jsconfig.json")));
    }

    @Test
    void langSnapshotKeepsEnglishBesideCurrentLocale() {
        String ko = TypesGenerator.lang("ko_kr", Map.of("b.key", "나중", "a.key", "\"따옴표\""), Map.of("a.key", "Quote", "b.key", "Later"));
        assertEquals("{\n  \"format\": 1,\n  \"locale\": \"ko_kr\",\n  \"values\": {\n    \"a.key\": \"\\\"따옴표\\\"\",\n    \"b.key\": \"나중\"\n  },\n"
                + "  \"en_us\": {\n    \"a.key\": \"Quote\",\n    \"b.key\": \"Later\"\n  }\n}\n", ko);
        String en = TypesGenerator.lang("en_us", Map.of(), Map.of());
        assertEquals("{\n  \"format\": 1,\n  \"locale\": \"en_us\",\n  \"values\": {}\n}\n", en, "영어면 en_us 를 따로 쓰지 않는다");
    }

    @Test
    void typesPathIsRelativeWithForwardSlashes(@TempDir Path dir) {
        assertEquals("../../config/better-uiux/types", TypesGenerator.typesPath(dir.resolve("uiuxpacks/mine"), dir.resolve("config/better-uiux/types")));
        assertEquals(".", TypesGenerator.typesPath(dir, dir));
    }
}
