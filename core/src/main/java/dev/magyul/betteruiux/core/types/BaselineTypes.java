package dev.magyul.betteruiux.core.types;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * 게임 없이 기준 타입을 만든다(VS Code 확장에 넣을 것, docs/editor-code-plan.md D1). 레지스트리는 비어 있고(id 는 string),
 * 모듈은 타입 파일 폴더({@code <이름>.d.ts} → {@code uiux:<이름>}, {@code _} 는 {@code /})에서 읽는다.
 *
 * <p>사용: {@code ./gradlew :core:baselineTypes} → {@code core/build/uiux-types/}.
 */
public final class BaselineTypes {
    private BaselineTypes() { }

    /** @param args [0] 출력 폴더, [1] 모듈 타입 폴더(선택) */
    public static void main(String[] args) throws IOException {
        if (args.length < 1) throw new IllegalArgumentException("usage: BaselineTypes <outDir> [modulesDir]");
        Path out = Path.of(args[0]);
        List<TypesGenerator.ModuleTypes> modules = args.length > 1 ? modules(Path.of(args[1])) : List.of();
        int n = TypesGenerator.write(out, new TypesGenerator.Input(modules, TypesGenerator.Registry.EMPTY,
                dev.magyul.betteruiux.core.style.Stylesheet.KNOWN_PROPS, cssValues()));
        System.out.println("baseline types: " + modules.size() + " module(s), " + n + " file(s) changed in " + out.toAbsolutePath());
    }

    static List<TypesGenerator.ModuleTypes> modules(Path dir) throws IOException {
        List<TypesGenerator.ModuleTypes> out = new ArrayList<>();
        if (!Files.isDirectory(dir)) return out;
        try (Stream<Path> s = Files.list(dir)) {
            for (Path f : s.sorted().toList()) {
                String n = f.getFileName().toString();
                if (!n.endsWith(".d.ts")) continue;
                String name = "uiux:" + n.substring(0, n.length() - ".d.ts".length()).replace('_', '/');
                out.add(new TypesGenerator.ModuleTypes(name, Files.readString(f, StandardCharsets.UTF_8), List.of()));
            }
        }
        return out;
    }

    private static Map<String, List<String>> cssValues() {
        Map<String, List<String>> m = new java.util.LinkedHashMap<>();
        for (String p : dev.magyul.betteruiux.core.style.Stylesheet.KNOWN_PROPS) m.put(p, dev.magyul.betteruiux.core.style.Stylesheet.valueSuggestions(p));
        return m;
    }
}
