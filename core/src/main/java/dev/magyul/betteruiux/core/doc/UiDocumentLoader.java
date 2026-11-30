package dev.magyul.betteruiux.core.doc;

import dev.magyul.betteruiux.api.TextMetrics;
import dev.magyul.betteruiux.core.doc.source.PackAssets;
import dev.magyul.betteruiux.core.doc.source.UiLocation;
import dev.magyul.betteruiux.core.doc.source.UiSource;
import dev.magyul.betteruiux.core.diag.Diagnostics;
import dev.magyul.betteruiux.core.diag.SourcePos;
import dev.magyul.betteruiux.core.diag.UiDiagnostic;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.style.MediaQuery;
import dev.magyul.betteruiux.core.style.Stylesheet;
import dev.magyul.betteruiux.core.xml.UiNode;
import dev.magyul.betteruiux.core.xml.UiParseException;
import dev.magyul.betteruiux.core.xml.UiParser;
import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * id → {@link UiDocument}. XML 을 읽고, 문서 안의 {@code <style>} 블록과 {@code <link rel="style" href="x.uicss"/>} 를
 * 문서 순서대로 모아 스타일시트로 만든다. 핫리로드는 이 로더를 다시 호출하는 것으로 구현된다.
 */
public final class UiDocumentLoader {
    private UiDocumentLoader() {}

    /**
     * @throws NoSuchFileException XML 파일이 없을 때
     * @throws UiParseException    XML 문법 오류(줄 번호 포함)
     */
    public static UiDocument load(Path userDir, String id, TextMetrics text) throws IOException, UiParseException {
        if (!UiSources.validId(id)) throw new NoSuchFileException(id + ".uiml");
        return load(UiLocation.legacy(userDir, id + ".uiml"), text);
    }

    /** 위치로 문서를 읽는다(기존 폴더든 UI 팩이든). 다른 파일 참조는 그 파일이 있는 위치를 기준으로 푼다. */
    public static UiDocument load(UiLocation loc, TextMetrics text) throws IOException, UiParseException {
        Optional<String> xml = loc.readText();
        if (xml.isEmpty()) throw new NoSuchFileException(loc.path());
        return loadText(loc, xml.get(), text);
    }

    /**
     * XML 텍스트로 문서를 만든다(id 로 파일을 찾는 {@link #load} 와 같은 과정). 인게임 에디터가 편집 중인 텍스트를
     * 파일 저장 없이 곧바로 문서로 만들 때 쓴다. {@code userDir} 는 include/스타일시트를 찾는 곳.
     */
    public static UiDocument loadText(Path userDir, String xml, TextMetrics text) throws IOException, UiParseException {
        return loadText(UiLocation.legacy(userDir, ""), xml, text);
    }

    /** @param loc 이 텍스트가 있는(있을) 위치: include/스타일시트/이미지의 상대 참조 기준 */
    public static UiDocument loadText(UiLocation loc, String xml, TextMetrics text) throws IOException, UiParseException {
        java.util.Map<String, dev.magyul.betteruiux.core.doc.source.UiSource> prev = UiLocation.beginTracking();
        UiDocument doc = null;
        try {
            doc = loadTracked(loc, xml, text);
            return doc;
        } finally {
            java.util.List<dev.magyul.betteruiux.core.doc.source.UiSource> read = UiLocation.endTracking(prev);
            if (doc != null) doc.setReadSources(read);
        }
    }

    private static UiDocument loadTracked(UiLocation loc, String xml, TextMetrics text) throws IOException, UiParseException {
        UiNode root;
        try {
            root = UiParser.parse(xml);
        } catch (UiParseException e) {
            throw e.located(loc.path(), xml);                      // 오류 화면이 파일 이름과 코드 프레임을 보여 줄 수 있게
        }

        List<Stylesheet> sheets = new ArrayList<>();
        List<UiDiagnostic> diags = new ArrayList<>();
        try {
            UiExpander.expandDiagnostics(root, loc, diags);   // include / template / use / slot. 붙이기 전에 깊이를 보고, 넘치면 tooDeep
            UiParser.checkDepth(root);                     // 파일마다 상한 안이어도 펼쳐 합친 트리는 넘을 수 있다(서버가 보낸 화면도 이 길로 온다)
        } catch (UiParseException e) {
            throw e.located(loc.path(), xml);
        }
        UiValidator.validate(root, loc.path(), xml, diags); // 모르는 태그·속성, 잘못된 값(경고만)
        UiSource source = loc.source();
        for (String global : source.globalStyles()) {                // 팩 manifest 의 styles: 문서의 시트보다 앞(낮은 우선순위)
            UiLocation at = new UiLocation(source, global);
            Optional<String> css = at.readText();
            if (css.isPresent()) addSheet(new SheetText(css.get(), at.path(), 0, css.get()), List.of(), at, sheets, diags, 0, new HashSet<>(Set.of(at.key())));
            else diags.add(UiDiagnostic.warning(UiDiagnostic.Kind.CSS, I18n.tr("better_uiux.doc.global_stylesheet_not_found", global)));
        }
        new Collector(loc, xml, sheets, diags).collect(root);
        UiDocument doc = new UiDocument(root, text, sheets, new Diagnostics(diags));
        doc.setSource(loc.path(), xml);
        doc.setLangSource(source::lang);
        if (source.rewritesAssets()) doc.setInlineAssets((key, value) -> PackAssets.rewriteAttr(key, value, loc));
        return doc;
    }

    private static final int MAX_IMPORT_DEPTH = 8;

    /** 파싱한 시트를 글자째로 기억하는 개수. 화면을 열 때마다(일시정지 대체 등) 같은 시트를 다시 파싱하지 않게 한다. */
    private static final int SHEET_CACHE_SIZE = 64;

    /**
     * 같은 글자(주소를 바꾼 뒤)와 같은 미디어 조건의 시트는 파싱 결과를 다시 쓴다. 시트는 파싱이 끝나면 바뀌지 않아 여러 문서가 나눠 써도 된다
     * (규칙·키프레임·경고는 파싱 중에만 채운다). 글자가 바뀌면(핫리로드·편집) 키가 달라 새로 파싱한다. 화면을 열 때 문서 읽기의 큰 몫이었다.
     */
    private static final Map<String, Stylesheet> SHEET_CACHE = java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<>(16, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Stylesheet> e) { return size() > SHEET_CACHE_SIZE; }
    });

    static Stylesheet parseCached(String css, List<MediaQuery> media) {
        String key = media.isEmpty() ? css : media + "\n@media-end\n" + css;
        Stylesheet hit = SHEET_CACHE.get(key);
        if (hit != null) return hit;
        Stylesheet sheet = Stylesheet.parse(css, media);
        SHEET_CACHE.put(key, sheet);
        return sheet;
    }

    /**
     * 시트 글자와 그 위치.
     *
     * @param lineOffset  시트 첫 줄 앞의 파일 줄 수(문서 안 {@code <style>})
     * @param frameSource 코드 프레임을 뽑을 파일 전체 텍스트
     */
    private record SheetText(String css, String file, int lineOffset, String frameSource) {}

    /**
     * 시트를 파싱해 추가한다. {@code @import} 한 시트는 가져오는 시트보다 앞(= 낮은 우선순위)에 끼워 넣는다.
     *
     * @param at 이 시트가 있는 위치({@code @import} 와 {@code url()} 의 기준)
     */
    private static void addSheet(SheetText t, List<MediaQuery> media, UiLocation at, List<Stylesheet> sheets,
                                 List<UiDiagnostic> diags, int depth, Set<String> chain) throws IOException {
        addSheet(t, media, at, null, sheets, diags, depth, chain);
    }

    /**
     * @param from 이 시트를 적은 요소(팩 조각의 {@code <style>} 이면 그 {@code @import} 는 {@link PackAssets#resolveRef} 로 조각의 팩에서도 찾는다).
     *             {@code url()} 은 언제나 {@code at} 기준: 조각에 적힌 것은 이미 바뀌었고 남은 것은 include 하는 쪽이 준 매개변수 값이다.
     */
    private static void addSheet(SheetText t, List<MediaQuery> media, UiLocation at, UiNode from, List<Stylesheet> sheets,
                                 List<UiDiagnostic> diags, int depth, Set<String> chain) throws IOException {
        Stylesheet sheet = parseCached(PackAssets.rewriteCss(t.css(), at), media);
        diags.addAll(sheet.diagnostics(t.file(), t.lineOffset(), t.frameSource()));
        for (Stylesheet.Import imp : sheet.imports()) {
            UiLocation target = PackAssets.resolveRef(from, at, imp.href());
            String key = target == null ? imp.href() : target.key();
            if (depth >= MAX_IMPORT_DEPTH || !chain.add(key)) {
                diags.add(UiDiagnostic.warning(UiDiagnostic.Kind.CSS, I18n.tr("better_uiux.doc.import_cycle", imp.href())).at(SourcePos.of(t.file(), 0)));
                continue;
            }
            Optional<String> text = target == null ? Optional.empty() : target.readText();
            if (text.isPresent()) addSheet(new SheetText(text.get(), target.path(), 0, text.get()), imp.media(), target, sheets, diags, depth + 1, chain);
            else diags.add(UiDiagnostic.warning(UiDiagnostic.Kind.CSS, I18n.tr("better_uiux.doc.import_not_found", imp.href())).at(SourcePos.of(t.file(), 0)));
            chain.remove(key);
        }
        sheets.add(sheet);
    }

    /** 문서 순서대로 {@code <style>}/{@code <link>} 를 모은다. */
    private record Collector(UiLocation loc, String xml, List<Stylesheet> sheets, List<UiDiagnostic> diags) {
        void collect(UiNode n) throws IOException {
            String file = n.sourceFile() != null ? n.sourceFile() : loc.path();
            switch (n.tag()) {
                case "style" -> {
                    boolean here = n.sourceFile() == null;                            // include 로 온 블록은 그 파일의 텍스트가 없다
                    addSheet(new SheetText(n.text(), file, Math.max(0, n.sourceLine() - 1), here ? xml : null), List.of(), loc, n, sheets, diags, 0, new HashSet<>());
                }
                case "link" -> {
                    String rel = n.attr("rel");
                    String href = n.attr("href");
                    if ((rel == null || rel.equals("style") || rel.equals("stylesheet")) && href != null) {
                        UiLocation target = PackAssets.resolveRef(n, loc, href);         // 팩 조각의 <link> 는 그 조각의 팩에서도 찾는다
                        Optional<String> css = target == null ? Optional.empty() : target.readText();
                        if (css.isPresent()) addSheet(new SheetText(css.get(), target.path(), 0, css.get()), List.of(), target, sheets, diags, 0, new HashSet<>());
                        else {
                            UiDiagnostic d = UiDiagnostic.warning(UiDiagnostic.Kind.CSS, I18n.tr("better_uiux.doc.stylesheet_not_found", href))
                                    .at(SourcePos.of(file, n.sourceLine()));
                            diags.add(n.sourceFile() == null ? d.withFrameFrom(xml) : d);
                        }
                    }
                }
                default -> { }
            }
            for (UiNode c : n.children()) collect(c);
        }
    }
}
