package dev.magyul.betteruiux.core.edit;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 문서가 불러오는 코드 파일(스타일시트·스크립트·조각)과 스크립트 함수 위치 찾기. 외부 편집기로 열 때 쓴다. */
final class CodeRefs {
    private CodeRefs() { }

    /** 파일을 가리키는 태그와 속성. */
    private static final String[][] REF_ATTRS = {{"link", "href"}, {"script", "src"}, {"include", "src"}, {"import", "src"}};

    /** 문서에 적힌 파일 참조(적힌 그대로, 나온 순서, 중복 없이). 바인딩({@code {...}})이나 원격 주소는 뺀다. */
    static List<String> files(String xml) {
        Set<String> out = new LinkedHashSet<>();
        XmlSource src;
        try {
            src = XmlSource.parse(xml);
        } catch (IllegalArgumentException e) {
            return List.of();
        }
        for (XmlSource.Element e : src.all()) {
            for (String[] ta : REF_ATTRS) {
                if (!e.tag.equalsIgnoreCase(ta[0])) continue;
                String v = src.attrValue(e, ta[1]);
                if (v == null) continue;
                v = v.trim();
                if (v.isEmpty() || v.contains("{") || v.contains("://")) continue;
                out.add(v);
            }
        }
        // 팩 셰이더(F10f): 문서 안 CSS(<style>, style 속성)의 shader("경로", …)
        Matcher m = SHADER.matcher(xml);
        while (m.find()) {
            String v = (m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3)).trim();
            if (!v.isEmpty() && !v.contains("{") && !v.contains("://")) out.add(v);
        }
        return new ArrayList<>(out);
    }

    private static final Pattern SHADER = Pattern.compile("shader\\(\\s*(?:\"([^\"]+)\"|'([^']+)'|&quot;([^&]+)&quot;)");

    /** 파일 위치: {@code ref} 가 null 이면 문서 자신. {@code line} 은 1부터. */
    record Spot(String ref, int line) {}

    /**
     * 스크립트 함수 {@code name} 이 정의된 곳. {@code <script src>} 파일(내용은 {@code read} 로 읽는다)과 문서 안 {@code <script>} 본문을 차례로 찾는다.
     * 못 찾으면 null.
     */
    static Spot function(String xml, String name, Function<String, String> read) {
        XmlSource src;
        try {
            src = XmlSource.parse(xml);
        } catch (IllegalArgumentException e) {
            return null;
        }
        for (XmlSource.Element e : src.all()) {
            if (!e.tag.toLowerCase(Locale.ROOT).equals("script")) continue;
            String file = src.attrValue(e, "src");
            if (file != null && !file.isBlank()) {
                String text = read.apply(file.trim());
                int line = text == null ? -1 : functionLine(text, name);
                if (line > 0) return new Spot(file.trim(), line);
            } else if (!e.selfClosing() && e.endTagStart > e.startTagEnd) {
                int line = functionLine(xml.substring(e.startTagEnd, e.endTagStart), name);
                if (line > 0) return new Spot(null, lineAt(xml, e.startTagEnd) + line - 1);
            }
        }
        return null;
    }

    /** 스크립트 파일 하나(없으면 null): {@code <script src>} 가 있으면 첫 번째. 함수를 못 찾았을 때 대신 연다. */
    static String firstScript(String xml) {
        try {
            XmlSource src = XmlSource.parse(xml);
            for (XmlSource.Element e : src.all()) {
                String f = e.tag.equalsIgnoreCase("script") ? src.attrValue(e, "src") : null;
                if (f != null && !f.isBlank()) return f.trim();
            }
        } catch (IllegalArgumentException ignored) {
            // 깨진 문서
        }
        return null;
    }

    /**
     * JS 글에서 {@code name} 함수가 정의된 줄(1부터, 없으면 -1). {@code function name(}, {@code async function name(},
     * {@code const/let/var name =}, {@code name = function / (…) =>} 를 찾는다. 주석·문자열은 구분하지 않는다(위치 찾기용).
     */
    static int functionLine(String js, String name) {
        if (name == null || !name.matches("[A-Za-z_$][A-Za-z0-9_$]*")) return -1;
        String n = Pattern.quote(name);
        Pattern p = Pattern.compile("(?<![A-Za-z0-9_$.])(?:(?:async\\s+)?function\\s*\\*?\\s*" + n + "\\s*\\(|(?:const|let|var)\\s+" + n
                + "\\s*=|" + n + "\\s*=\\s*(?:async\\b|function\\b|\\())");
        Matcher m = p.matcher(js);
        return m.find() ? lineAt(js, m.start()) : -1;
    }

    /** 글자 위치의 줄 번호(1부터). */
    static int lineAt(String text, int offset) {
        int line = 1;
        for (int i = 0; i < offset && i < text.length(); i++) if (text.charAt(i) == '\n') line++;
        return line;
    }
}
