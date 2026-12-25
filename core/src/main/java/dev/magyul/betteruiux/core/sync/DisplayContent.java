package dev.magyul.betteruiux.core.sync;

import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.i18n.Msg;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 서버가 월드의 Display 엔티티에 붙이는 UI 하나(F13d): 무슨 화면을 어떤 크기로 배치하고 무슨 값을 넘기는가. 자리와 모양은 엔티티가 정한다.
 * 바뀌지 않는 값이고, 잘못된 값으로는 만들 수 없다. {@code params} 의 숫자는 {@code Long}·{@code Double} 로 맞춰 둔다(보낸 것과 받은 것을 견줄 수 있게).
 *
 * @param ui     화면 id({@code ServerSync.open} 과 같다)
 * @param width  문서를 배치할 폭(GUI px, 40px 가 1블록), {@code height} 높이
 * @param params 문서에서 {@code {params.키}} 로 읽는 값(글자, 숫자, 참·거짓)
 */
public record DisplayContent(String ui, int width, int height, Map<String, Object> params) {
    public static final int DEFAULT_WIDTH = 160, DEFAULT_HEIGHT = 90;

    /** @throws IllegalArgumentException 값이 잘못됐을 때(까닭은 {@link #problem}) */
    public DisplayContent {
        Map<String, Object> copy = new LinkedHashMap<>();
        if (params != null) params.forEach((k, v) -> copy.put(k, normalize(v)));
        params = Collections.unmodifiableMap(copy);
        Msg why = problem(ui, width, height, params);
        if (why != null) throw new IllegalArgumentException(why.text());
    }

    /** 기본 크기(160x90)로. */
    public static DisplayContent of(String ui) { return new DisplayContent(ui, DEFAULT_WIDTH, DEFAULT_HEIGHT, Map.of()); }

    public DisplayContent size(int width, int height) { return new DisplayContent(ui, width, height, params); }

    public DisplayContent params(Map<String, Object> params) { return new DisplayContent(ui, width, height, params); }

    /** 이 값으로 만들 수 없는 까닭. 괜찮으면 null. */
    public static Msg problem(String ui, int width, int height, Map<String, Object> params) {
        if (!UiIds.valid(ui)) return I18n.msg("better_uiux.sync.ui_id_invalid", ui);
        if (width < SyncLimits.MIN_DISPLAY_SIZE || height < SyncLimits.MIN_DISPLAY_SIZE || width > SyncLimits.MAX_DISPLAY_SIZE || height > SyncLimits.MAX_DISPLAY_SIZE) {
            return I18n.msg("better_uiux.sync.display.bad_size", width, height, SyncLimits.MIN_DISPLAY_SIZE, SyncLimits.MAX_DISPLAY_SIZE);
        }
        if (params.size() > SyncLimits.MAX_PARAMS) return I18n.msg("better_uiux.sync.display.too_many_params", params.size(), SyncLimits.MAX_PARAMS);
        int text = 0;
        for (Map.Entry<String, Object> e : params.entrySet()) {
            Object v = normalize(e.getValue());
            boolean ok = e.getKey() != null && !e.getKey().isEmpty() && bytes(e.getKey()) <= SyncLimits.MAX_ID
                    && (v instanceof String s ? bytes(s) <= SyncLimits.MAX_VALUE : v instanceof Double d ? Double.isFinite(d) : v instanceof Long || v instanceof Boolean);
            if (!ok) return I18n.msg("better_uiux.sync.display.bad_param", e.getKey());
            text += bytes(e.getKey()) + (v instanceof String s ? bytes(s) : 8);
        }
        return text > SyncLimits.MAX_DISPLAY_PARAMS ? I18n.msg("better_uiux.sync.display.params_too_large", SyncLimits.MAX_DISPLAY_PARAMS / 1024) : null;
    }

    private static Object normalize(Object v) {
        if (v instanceof Float f) return Float.isFinite(f) ? Double.valueOf(f.toString()) : (Object) f.doubleValue();   // 0.1f 가 0.10000000149 로 보이지 않게
        if (v instanceof Byte || v instanceof Short || v instanceof Integer) return ((Number) v).longValue();
        return v;
    }

    private static int bytes(String s) { return s.getBytes(StandardCharsets.UTF_8).length; }
}
