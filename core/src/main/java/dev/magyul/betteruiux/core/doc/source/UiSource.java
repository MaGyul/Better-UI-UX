package dev.magyul.betteruiux.core.doc.source;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * UI 파일(.uiml/.uicss/.uijs)을 읽는 곳 하나. 두 종류가 있다:
 * {@link LegacyDirSource}({@code config/better-uiux/ui} 평면 폴더 + 기본 제공)와 {@link PackSource}(manifest.json 이 있는 UI 팩).
 * 경로({@code path})는 이 소스 안에서의 위치이고, 다른 파일을 가리키는 참조({@code ref})는 {@link #resolve} 가 해석한다.
 */
public interface UiSource {
    /** 이 소스를 구분하는 키(캐시/순환 검출/저장 전 문서의 키). */
    String key();

    /** 파일이 없거나 경로가 허용되지 않으면 빈 값. */
    Optional<String> readText(String path) throws IOException;

    /** {@code fromPath} 파일 안에 적힌 참조를 위치로 바꾼다. 허용되지 않는 참조면 null(파일이 실제로 있는지는 확인하지 않는다). */
    UiLocation resolve(String fromPath, String ref);

    /** {@code <script src>} 읽기. 기본은 {@link #resolve} 와 같은 규칙. */
    default Optional<String> readScript(String fromPath, String ref) throws IOException {
        UiLocation l = resolve(fromPath, ref);
        return l == null ? Optional.empty() : l.readText();
    }

    /**
     * 이 소스의 언어 파일({@code lang/<언어>.json}: 키 → 문구). 문서의 {@code {t:키}} 가 모드의 문구보다 먼저 여기서 찾는다.
     * 파일이 없거나 읽을 수 없으면 빈 표.
     */
    default java.util.Map<String, String> lang(String locale) {
        if (!dev.magyul.betteruiux.core.i18n.LangTable.validLocale(locale)) return java.util.Map.of();
        try {
            Optional<String> json = readLang(locale);
            return json.isPresent() ? java.util.Map.copyOf(dev.magyul.betteruiux.core.i18n.LangTable.parse(json.get())) : java.util.Map.of();
        } catch (IOException | RuntimeException e) {
            return java.util.Map.of();
        }
    }

    /** {@code lang/<언어>.json} 의 내용(없으면 빈 값). */
    default Optional<String> readLang(String locale) throws IOException { return readText("lang/" + locale + ".json"); }

    /** 이 경로의 화면을 여는 id({@code UiOpener}/{@code /uiux open} 에 주는 값). */
    String idOf(String path);

    /** 이 소스에 있는 화면(.uiml)들의 id(정렬됨). */
    List<String> screenIds();

    boolean writable();

    /** @throws IOException 읽기 전용이거나 경로가 허용되지 않을 때 */
    void write(String path, String text) throws IOException;

    /** 기본 파일 시스템에 있는 실제 파일 위치(있을 수 있는 자리). zip/jar 안이면 빈 값. */
    Optional<Path> file(String path);

    /** 파일 변경을 감시할 폴더(핫리로드). 감시할 수 없으면 빈 값. */
    Optional<Path> watchRoot();

    /** 하위 폴더까지 감시해야 하는가. */
    default boolean watchRecursive() { return false; }

    /** 이 소스의 모든 문서에 가장 낮은 우선순위로 깔리는 스타일시트 경로(manifest 의 {@code styles}). */
    default List<String> globalStyles() { return List.of(); }

    /** 상대 이미지/영상 주소를 문서 밖에서도 통하는 주소로 바꾸는 소스인가(팩). false 면 아래 두 메서드는 쓰이지 않는다. */
    default boolean rewritesAssets() { return false; }

    /** 상대 이미지/영상 주소 → {@code uipack://...}. 바꿀 필요가 없거나(게임 텍스처, 원격, 바인딩) 바꿀 수 없으면 null. */
    default String assetUrl(String fromPath, String ref) { return null; }

    /** 상대 파일 참조 → 어느 파일에서 읽어도 같은 곳을 가리키는 참조({@code ns:pack/path}). 바꿀 수 없으면 null. */
    default String absoluteRef(String fromPath, String ref) { return null; }
}
