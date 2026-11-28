package dev.magyul.betteruiux.core.doc.source;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 팩 참조 {@code <ns>:<pack>[/<path>]}. {@code ns} 는 {@code packs}({@code uiuxpacks} 폴더의 zip/폴더 팩) 또는 모드 id.
 * 콜론이 없는 id 는 기존 방식({@code config/better-uiux/ui})이라 여기서 다루지 않는다.
 */
public record UiRef(String ns, String pack, String path) {
    /** {@code uiuxpacks} 폴더의 팩이 쓰는 네임스페이스(모드 id 로는 쓸 수 없다). */
    public static final String PACKS_NS = "packs";
    /** 서버가 {@code server-ui/<팩>} 으로 배포한 팩의 네임스페이스(모드 id 로는 쓸 수 없다). */
    public static final String SERVER_NS = "server";

    /** 모드 id 로 쓸 수 없는 네임스페이스인가. */
    public static boolean reservedNs(String ns) { return PACKS_NS.equals(ns) || SERVER_NS.equals(ns); }

    static final String NS = "[a-z0-9_.\\-]{1,64}", NAME = "[A-Za-z0-9_.\\-]{1,64}";
    private static final Pattern REF = Pattern.compile("(" + NS + "):(" + NAME + ")(?:/(.*))?");

    /** 팩 참조가 아니거나 형식이 틀리면 null. */
    public static UiRef parse(String id) {
        if (id == null || id.indexOf(':') < 0) return null;
        Matcher m = REF.matcher(id.trim());
        if (!m.matches() || !validName(m.group(2))) return null;
        return new UiRef(m.group(1), m.group(2), m.group(3) == null ? "" : m.group(3));
    }

    public static boolean validNs(String ns) { return ns != null && ns.matches(NS); }

    /** 팩 이름(폴더 이름, zip 은 확장자를 뗀 이름). */
    public static boolean validName(String name) {
        return name != null && name.matches(NAME) && !name.contains("..") && !name.startsWith(".");
    }

    public String packId() { return ns + ":" + pack; }
}
