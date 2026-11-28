package dev.magyul.betteruiux.core.mcv;

import dev.magyul.betteruiux.core.doc.source.PackSource;
import dev.magyul.betteruiux.core.doc.source.UiLocation;
import java.io.IOException;

/**
 * {@code world.loadStructure(이름)} 이 구조물 파일(.nbt)을 어디서 찾는지. 문서가 <b>UI 팩</b> 안에 있으면 그 팩의 파일을 먼저 본다:
 * 이름은 팩의 다른 참조({@code <link>}, {@code <script src>}, 이미지)와 같은 규칙으로 푼다 — 그 문서가 있는 폴더 기준,
 * {@code /} 로 시작하면 팩 루트 기준, {@code ns:pack/경로} 면 다른 팩(자기 팩이거나 {@code dependencies} 에 적은 팩만).
 * 팩 밖으로 나가는 경로와 허용되지 않은 팩은 팩 소스가 거부한다. 팩에 없으면 백엔드가 기존 자리(설정 폴더, 기본 제공)를 본다.
 */
public final class McvStructureFiles {
    private McvStructureFiles() { }

    /**
     * 문서 위치 {@code doc} 기준으로 팩 안의 구조물 파일을 읽는다. {@code .nbt} 는 생략할 수 있다.
     *
     * @return 파일 내용. 문서가 팩에 있지 않거나, 이름이 허용되지 않거나, 파일이 없으면 null
     * @throws IOException 파일이 {@code maxBytes} 보다 크거나 읽지 못할 때
     */
    public static byte[] fromPack(UiLocation doc, String name, long maxBytes) throws IOException {
        if (doc == null || name == null || !(doc.source() instanceof PackSource)) return null;
        UiLocation at = doc.resolve(name.endsWith(".nbt") ? name : name + ".nbt");
        if (at == null || !(at.source() instanceof PackSource pack)) return null;
        return pack.read(at.path(), maxBytes);
    }

    /** 기존 자리(설정 폴더의 structures, 기본 제공 리소스)에서 찾을 수 있는 이름인지: 폴더를 벗어나거나 팩을 가리키는 이름은 아니다. */
    public static boolean plainName(String name) {
        return name != null && !name.isBlank() && !name.contains("..") && !name.startsWith("/") && !name.startsWith("\\") && name.indexOf(':') < 0;
    }
}
