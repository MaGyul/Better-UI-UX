package dev.magyul.betteruiux.core.layout;

import java.util.HashMap;
import java.util.Map;

/** 노드 하나의 해석된(computed) 스타일 값 모음. 값은 문자열로 보관하고 타입별 조회 헬퍼를 제공한다. */
public final class StyleMap {
    private final Map<String, String> values = new HashMap<>();

    /**
     * {@code @property} 로 등록한 변수를 {@code var()} 로 쓰는 속성의 원래 글(키 → {@code var()} 가 남은 값). 그 변수가 움직이는 동안
     * 애니메이션 엔진이 프레임마다 다시 푼다. 등록한 변수가 없으면 비어 있다(F10c).
     */
    private Map<String, String> templates = Map.of();
    /** 스타일을 해석할 때의 등록 변수 값(이것과 다르면 "움직이는 중"). */
    private Map<String, String> templateVars = Map.of();

    public Map<String, String> templates() { return templates; }

    public Map<String, String> templateVars() { return templateVars; }

    public void setTemplates(Map<String, String> templates, Map<String, String> vars) {
        this.templates = templates == null ? Map.of() : templates;
        this.templateVars = vars == null ? Map.of() : vars;
    }

    public StyleMap copy() {
        StyleMap m = new StyleMap();
        m.values.putAll(values);
        m.templates = templates;
        m.templateVars = templateVars;
        return m;
    }

    public void put(String key, String value) { values.put(key, value); }

    public void putAll(StyleMap other) { values.putAll(other.values); }

    public Map<String, String> entries() { return values; }

    public String get(String key) { return values.get(key); }

    public String get(String key, String def) { return values.getOrDefault(key, def); }

    public boolean has(String key) { return values.containsKey(key); }

    public Size size(String key, Size def) { return Size.parse(values.get(key), def); }

    public Insets insets(String key, Insets def) { return Insets.parse(values.get(key), def); }

    public int color(String key, int def) { return Colors.parse(values.get(key), def); }

    public int integer(String key, int def) {
        String v = values.get(key);
        if (v == null) return def;
        try {
            return Math.round(Float.parseFloat(v.trim().replace("px", "")));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /**
     * 변별 테두리 두께 {top,right,bottom,left}: {@code border}(전체) → {@code border-top-width} 등으로 덮어쓰기.
     * {@code border-style: none|hidden} 이면 0. {@code def} 는 {@code border} 가 없을 때의 기본 두께.
     */
    public Insets borderInsets(int def) {
        String style = get("border-style", "");
        if (style.equalsIgnoreCase("none") || style.equalsIgnoreCase("hidden")) return Insets.ZERO;
        int u = Math.max(0, integer("border", def));
        return new Insets(side("border-top-width", u), side("border-right-width", u),
                side("border-bottom-width", u), side("border-left-width", u));
    }

    private int side(String key, int u) { return has(key) ? Math.max(0, integer(key, u)) : u; }

    public boolean bool(String key, boolean def) { return boolValue(values.get(key), def); }

    /**
     * {@code enabled}·{@code visible}·{@code shadow} 같은 불리언 값 읽기(code-issues 8.3-5, 결정 D9): 작성 검사·XSD 가 받는 꼴과 같게 앞뒤 공백과
     * 대소문자를 가리지 않고({@code " True "}), 빈 값({@code enabled=""})은 HTML·위젯·폼처럼 참이다. 전에는 둘 다 거짓으로 읽어 검사를 통과한
     * {@code <button enabled=" true "/>} 가 꺼졌다. {@code "1"} 도 참, 그 밖의 값은 거짓, 없으면 {@code def}.
     */
    public static boolean boolValue(String v, boolean def) {
        if (v == null) return def;
        String t = v.trim();
        return t.isEmpty() || t.equalsIgnoreCase("true") || t.equals("1");
    }
}
