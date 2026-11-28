package dev.magyul.betteruiux.core.anim;

import dev.magyul.betteruiux.core.layout.StyleMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * {@code transition-property/-duration/-timing-function/-delay} 와
 * {@code animation-name/-duration/-timing-function/-delay/-iteration-count/-direction/-fill-mode} 롱핸드를
 * 엔진이 읽는 숏핸드({@code transition}, {@code animation}) 한 줄로 합친다.
 *
 * <p>롱핸드는 숏핸드의 해당 부분만 덮어쓴다: 숏핸드가 정한 항목(쉼표 목록)에 롱핸드 목록을 순서대로(모자라면 되풀이해서) 입힌다.
 * 항목 수는 {@code transition-property}/{@code animation-name} 이 있으면 그 개수, 없으면 숏핸드의 항목 수다.
 */
public final class TimingLonghands {
    private TimingLonghands() {}

    private static final String[] TRANSITION = {"transition-property", "transition-duration", "transition-timing-function", "transition-delay"};
    private static final String[] ANIMATION = {"animation-name", "animation-duration", "animation-timing-function", "animation-delay",
        "animation-iteration-count", "animation-direction", "animation-fill-mode"};
    private static final Set<String> DIRECTIONS = Set.of("normal", "reverse", "alternate", "alternate-reverse");
    private static final Set<String> FILLS = Set.of("forwards", "backwards", "both");
    private static final Set<String> STATES = Set.of("running", "paused");

    /** 이 이름이 여기서 다루는 롱핸드인가. */
    public static boolean isLonghand(String key) {
        for (String k : TRANSITION) if (k.equals(key)) return true;
        for (String k : ANIMATION) if (k.equals(key)) return true;
        return false;
    }

    /**
     * {@code m} 에 롱핸드가 있으면 숏핸드에 합쳐 넣는다.
     *
     * @param base {@code m} 이 상태 규칙(:hover 등)의 덧입힘일 때 기준 스타일(숏핸드를 여기서 찾는다), 아니면 null
     */
    public static void merge(StyleMap m, StyleMap base) {
        merge(m, base, "transition", TRANSITION, false);
        merge(m, base, "animation", ANIMATION, true);
    }

    private static void merge(StyleMap m, StyleMap base, String shorthand, String[] longs, boolean animation) {
        boolean any = false;
        for (String k : longs) any |= m.has(k);
        if (!any) return;
        String sh = m.get(shorthand);
        if (sh == null && base != null) sh = base.get(shorthand);
        List<String[]> items = new ArrayList<>();
        if (sh != null && !sh.isBlank() && !sh.trim().equalsIgnoreCase("none")) {
            for (String item : Timing.splitTopLevel(sh)) items.add(slots(item, animation));
        }
        List<List<String>> lists = new ArrayList<>();
        for (String k : longs) {
            String v = m.get(k);
            if (v == null && base != null) v = base.get(k);
            lists.add(v == null ? null : trimAll(Timing.splitTopLevel(v)));
        }
        int n = lists.get(0) != null ? lists.get(0).size() : items.size();
        if (n == 0) {
            if (animation) return;                        // 이름 없는 애니메이션은 없다
            n = 1;
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < n; i++) {
            String[] slot = i < items.size() ? items.get(i).clone() : new String[8];
            // 롱핸드 순서: 이름/속성, 지속, 이징, 지연, (반복, 방향, 채움)
            for (int k = 0; k < longs.length; k++) {
                List<String> l = lists.get(k);
                if (l != null && !l.isEmpty()) slot[k] = l.get(i % l.size());
            }
            if (slot[0] == null) slot[0] = animation ? null : "all";
            if (slot[0] == null || slot[0].equalsIgnoreCase("none")) continue;
            if (slot[1] == null) slot[1] = "0s";
            if (out.length() > 0) out.append(", ");
            out.append(slot[0]).append(' ').append(slot[1]);
            if (slot[2] != null) out.append(' ').append(slot[2]);
            if (slot[3] != null) out.append(' ').append(slot[3]);
            for (int k = 4; k < 8; k++) {
                if (slot[k] != null && !(k == 6 && slot[k].equalsIgnoreCase("none"))) out.append(' ').append(slot[k]);
            }
        }
        if (out.length() == 0) m.put(shorthand, "none");
        else m.put(shorthand, out.toString());
    }

    private static List<String> trimAll(List<String> in) {
        List<String> out = new ArrayList<>();
        for (String s : in) if (!s.isBlank()) out.add(s.trim());
        return out;
    }

    /** 숏핸드 항목 하나를 {이름, 지속, 이징, 지연, 반복, 방향, 채움, 상태} 로 나눈다(없는 것은 null). */
    private static String[] slots(String item, boolean animation) {
        String[] s = new String[8];
        for (String tok : Timing.tokens(item)) {
            String t = tok.toLowerCase(Locale.ROOT);
            if (Timing.isTime(t)) {
                if (s[1] == null) s[1] = tok;
                else s[3] = tok;
            } else if (Easing.isEasingToken(t)) {
                s[2] = tok;
            } else if (animation && (t.equals("infinite") || Timing.isNumber(t))) {
                s[4] = tok;
            } else if (animation && DIRECTIONS.contains(t)) {
                s[5] = tok;
            } else if (animation && FILLS.contains(t)) {
                s[6] = tok;
            } else if (animation && STATES.contains(t)) {
                s[7] = tok;
            } else if (s[0] == null) {
                s[0] = tok;
            }
        }
        return s;
    }
}
