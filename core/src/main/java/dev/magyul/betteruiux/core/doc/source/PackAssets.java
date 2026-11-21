package dev.magyul.betteruiux.core.doc.source;

import dev.magyul.betteruiux.core.xml.UiNode;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 팩 문서의 상대 이미지/영상 주소를 {@code uipack://<ns>/<pack>/<path>} 로 바꾼다. 스타일 값은 문서에 합쳐지고 나면 어느 파일에서 왔는지
 * 알 수 없으므로, 파일을 읽는 시점에 그 파일 위치를 기준으로 미리 풀어 둔다.
 * <ul>
 *   <li>스타일시트(.uicss, {@code <style>}): 텍스트에서 {@code url(...)} 과 {@code src: ...} 를 바꾼다({@code @import url(...)} 은 제외).</li>
 *   <li>메인 문서의 속성({@code src}, {@code style}, {@code url(} 이 든 값): 트리는 건드리지 않고 스타일을 계산할 때 바꾼다
 *       (에디터가 원문 그대로의 속성값을 보여 주고 고칠 수 있게).</li>
 *   <li>include·component 로 들어온 조각: 끼워 넣기 전에 속성을 직접 바꾼다({@code <link href>}/{@code <script src>}/{@code <import src>} 와
 *       {@code <style>} 의 {@code @import} 도 절대 참조로).</li>
 * </ul>
 * 콜론이 든 주소(게임 텍스처 {@code ns:path}, {@code file:}, 원격)와 바인딩({@code {..}}, {@code ${..}})은 그대로 둔다.
 */
public final class PackAssets {
    private static final Pattern URL = Pattern.compile("url\\(\\s*(?:\"([^\"]*)\"|'([^']*)'|([^'\")\\s][^)]*?))\\s*\\)", Pattern.CASE_INSENSITIVE);
    private static final Pattern SRC = Pattern.compile("(?<![\\w-])src(\\s*:\\s*)([^;{}]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern IMPORT_BEFORE = Pattern.compile("@import\\s*$", Pattern.CASE_INSENSITIVE);
    /** {@code @import} 의 주소: {@code url("..")}, {@code url('..')}, {@code url(..)}, {@code ".."}, {@code '..'} 가 각각 1~5 번 묶음. */
    private static final Pattern IMPORT = Pattern.compile(
            "@import\\s*(?:url\\(\\s*(?:\"([^\"]*)\"|'([^']*)'|([^'\")\\s][^)]*?))\\s*\\)|\"([^\"]*)\"|'([^']*)')", Pattern.CASE_INSENSITIVE);

    private PackAssets() {}

    /** 스타일시트 텍스트(또는 인라인 {@code style} 값)의 상대 주소를 바꾼다. 바꿀 것이 없으면 같은 문자열을 돌려준다. */
    public static String rewriteCss(String css, UiLocation at) {
        if (css == null || !at.source().rewritesAssets()) return css;
        String out = css;
        if (containsIgnoreCase(out, "src")) {
            Matcher m = SRC.matcher(out);
            StringBuilder sb = null;
            while (m.find()) {
                String raw = m.group(2), value = raw.trim(), tail = "";
                int bang = value.indexOf('!');                              // !important
                if (bang >= 0) {
                    tail = " " + value.substring(bang);
                    value = value.substring(0, bang).trim();
                }
                String url = at.source().assetUrl(at.path(), unquote(value));
                if (url == null) continue;
                if (sb == null) sb = new StringBuilder();
                m.appendReplacement(sb, Matcher.quoteReplacement("src" + m.group(1) + url + tail));
            }
            if (sb != null) out = m.appendTail(sb).toString();
        }
        if (containsIgnoreCase(out, "url(")) {
            Matcher m = URL.matcher(out);
            StringBuilder sb = null;
            while (m.find()) {
                if (IMPORT_BEFORE.matcher(out).region(Math.max(0, m.start() - 24), m.start()).find()) continue;
                String inner = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3);
                String url = at.source().assetUrl(at.path(), inner);
                if (url == null) continue;
                if (sb == null) sb = new StringBuilder();
                m.appendReplacement(sb, Matcher.quoteReplacement("url(\"" + url + "\")"));
            }
            if (sb != null) out = m.appendTail(sb).toString();
        }
        return out;
    }

    /** 요소 속성 하나의 값. {@code src} 는 주소 그대로, {@code style} 과 {@code url(} 이 든 값은 스타일 텍스트로 본다. */
    public static String rewriteAttr(String key, String value, UiLocation at) {
        if (value == null || value.isEmpty()) return value;
        if (key.equals("src")) {
            String url = at.source().assetUrl(at.path(), value);
            return url == null ? value : url;
        }
        return key.equals("style") || value.contains("url(") ? rewriteCss(value, at) : value;
    }

    /**
     * include·component 로 불러온 조각: 끼워 넣으면 어느 파일에서 왔는지 알 수 없게 되므로, 그 전에 상대 참조를 모두 풀어 둔다.
     * 파일을 가리키는 참조({@code <link href>}, {@code <script src>}, {@code <import src>}, {@code <style>} 의 {@code @import})는
     * 이미지 주소가 아니라 절대 참조({@code ns:pack/path})로 바꾸고, 그 요소에 이 파일의 위치를 {@link UiNode#setRefBase 기준}으로 남긴다:
     * 끼워 넣은 뒤에도 이 조각의 팩에서 푼다(본 문서의 팩이 이 조각의 팩이나 그 {@code dependencies} 를 선언하지 않았어도).
     * 매개변수({@code ${..}})가 든 참조는 include 하는 쪽이 채우므로 바꾸지 않고 기준도 남기지 않는다(전처럼 본 문서 기준).
     */
    public static void absolutize(UiNode n, UiLocation at) {
        if (!at.source().rewritesAssets()) return;
        String tag = n.tag();
        if (tag.equals("style")) {
            n.setText(absoluteImports(rewriteCss(n.text(), at), at));
            if (!importsParam(n.text())) n.setRefBase(at);
        }
        boolean fileRef = tag.equals("link") || tag.equals("script") || tag.equals("import");
        boolean media = tag.equals("video") || tag.equals("audio");
        for (Map.Entry<String, String> e : n.attributes().entrySet()) {
            String k = e.getKey(), v = e.getValue();
            if (v == null || v.contains("${")) continue;                   // 매개변수는 include 하는 쪽이 채운다
            if (fileRef && (k.equals("href") || k.equals("src"))) {
                String abs = at.source().absoluteRef(at.path(), v);
                if (abs != null) e.setValue(abs);
                n.setRefBase(at);                                          // 이미 절대인 참조(packs:dep/..)도 이 조각의 dependencies 로 푼다
            } else if (media && k.equals("poster")) {                      // poster 도 src 처럼 주소 그대로(그리기는 본 문서 기준으로 다시 풀므로 여기서 이 조각 기준으로)
                e.setValue(rewriteAttr("src", v, at));
            } else if (!tag.equals("include")) {                           // 중첩 include 의 src 는 확장기가 그 파일 기준으로 푼다
                e.setValue(rewriteAttr(k, v, at));
            }
        }
        for (UiNode c : n.children()) absolutize(c, at);
    }

    /**
     * 시트 텍스트의 {@code @import "a.uicss"}·{@code @import url(a.uicss)} 주소를 절대 참조로 바꾼다. 조각의 {@code <style>} 은 본 문서의 시트로
     * 모이므로, 그대로 두면 로더가 본 문서 위치를 기준으로 찾는다. 바꿀 수 없는 주소(다른 팩, 매개변수)는 그대로 둔다.
     */
    private static String absoluteImports(String css, UiLocation at) {
        if (css == null || !containsIgnoreCase(css, "@import")) return css;
        Matcher m = IMPORT.matcher(css);
        StringBuilder sb = null;
        while (m.find()) {
            int g = m.group(1) != null ? 1 : m.group(2) != null ? 2 : m.group(3) != null ? 3 : m.group(4) != null ? 4 : 5;
            String abs = at.source().absoluteRef(at.path(), m.group(g).trim());
            if (abs == null) continue;
            if (sb == null) sb = new StringBuilder();
            m.appendReplacement(sb, Matcher.quoteReplacement(m.group(0).substring(0, m.start(g) - m.start()) + abs + m.group(0).substring(m.end(g) - m.start())));
        }
        return sb == null ? css : m.appendTail(sb).toString();
    }

    /** 시트 텍스트에 매개변수({@code ${..}})가 든 {@code @import} 주소가 있는가. */
    private static boolean importsParam(String css) {
        if (css == null || !containsIgnoreCase(css, "@import")) return false;
        Matcher m = IMPORT.matcher(css);
        while (m.find()) {
            int g = m.group(1) != null ? 1 : m.group(2) != null ? 2 : m.group(3) != null ? 3 : m.group(4) != null ? 4 : 5;
            if (m.group(g).contains("${")) return true;
        }
        return false;
    }

    /**
     * 요소에 적힌 파일 참조를 풀 위치: {@link #absolutize} 가 남긴 그 조각 파일의 위치, 없으면 {@code fallback}(본 문서).
     * 조각의 참조는 절대 참조로 바뀌어 있으므로 경로는 같고, 어느 팩의 {@code dependencies} 로 허용하는지만 다르다.
     */
    public static UiLocation refBase(UiNode n, UiLocation fallback) {
        return n != null && n.refBase() instanceof UiLocation l ? l : fallback;
    }

    private static String unquote(String s) {
        return s.length() >= 2 && (s.charAt(0) == '"' || s.charAt(0) == '\'') && s.charAt(s.length() - 1) == s.charAt(0)
                ? s.substring(1, s.length() - 1).trim() : s;
    }

    private static boolean containsIgnoreCase(String s, String needle) {
        for (int i = 0, n = s.length() - needle.length(); i <= n; i++) if (s.regionMatches(true, i, needle, 0, needle.length())) return true;
        return false;
    }
}
