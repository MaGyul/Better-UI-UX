package dev.magyul.betteruiux.core.display;

import dev.magyul.betteruiux.core.doc.UiDocument;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 스크립트가 {@code uiux:display} 의 {@code show(화면, 옵션)} 에 준 옵션을 읽은 것(F13c). 잘못된 값은 {@link IllegalArgumentException}(스크립트에는 TypeError).
 *
 * @param entity 따라갈 엔티티(UUID 또는 플레이어 이름). 정해진 자리에 두면 null 이고 {@code place} 의 x·y·z 가 모두 있다
 * @param offset 엔티티에서 떨어진 만큼 {@code {x, y, z}}
 * @param billboard {@code fixed vertical horizontal center}
 * @param params 여는 값(글자, 숫자, 참·거짓)
 * @param data 이 표시물 문서의 {@code document.data}. 주지 않았으면 null(문서를 다른 표시물과 나눠 쓴다)
 */
public record DisplayOptions(int width, int height, Place place, String entity, double[] offset, String billboard, double viewRange, boolean fullBright,
                             Map<String, Object> params, Map<String, Object> data) {
    public static final int MAX_SIZE = 1024;
    private static final double MAX_COORDINATE = 30_000_000;
    private static final List<String> BILLBOARDS = List.of("fixed", "vertical", "horizontal", "center");

    /** 자리와 방향. 적지 않은 것은 null 이다. */
    public record Place(Double x, Double y, Double z, Float yaw, Float pitch, String dimension) {
        public static Place read(Map<String, Object> m) {
            return new Place(coordinate(m, "x"), coordinate(m, "y"), coordinate(m, "z"), angle(m, "yaw"), angle(m, "pitch"), text(m, "dimension"));
        }
    }

    public static DisplayOptions read(Map<String, Object> m) {
        Place place = Place.read(m);
        String entity = text(m, "entity");
        boolean any = place.x() != null || place.y() != null || place.z() != null, all = place.x() != null && place.y() != null && place.z() != null;
        if (entity == null && !all) throw new IllegalArgumentException("a display needs a place: x, y and z, or entity");
        if (entity != null && (any || place.dimension() != null)) throw new IllegalArgumentException("use either x, y, z or entity, not both (offset moves it away from the entity)");
        Map<String, Object> o = object(m, "offset");
        if (o != null && entity == null) throw new IllegalArgumentException("offset needs entity");
        double[] offset = new double[3];
        if (o != null) for (int i = 0; i < 3; i++) {
            Double v = coordinate(o, "xyz".substring(i, i + 1));
            offset[i] = v == null ? 0 : v;
        }
        String billboard = text(m, "billboard");
        billboard = billboard == null ? "fixed" : billboard.toLowerCase(Locale.ROOT);
        if (!BILLBOARDS.contains(billboard)) throw new IllegalArgumentException("billboard must be one of " + String.join(", ", BILLBOARDS));
        Double range = number(m, "viewRange");
        if (range != null && !(range > 0)) throw new IllegalArgumentException("viewRange must be positive");
        Object bright = m.get("fullBright");
        if (bright != null && !(bright instanceof Boolean)) throw new IllegalArgumentException("fullBright must be true or false");
        Map<String, Object> data = object(m, "data");
        return new DisplayOptions(size(m, "width", 160), size(m, "height", 90), place, entity, offset, billboard, range == null ? 64 : range,
                Boolean.TRUE.equals(bright), params(object(m, "params")), data == null ? null : data(data));
    }

    /** {@code document.data} 에 넣을 값들: 이름을 확인하고 숫자를 {@code Double} 로 맞춘다({@link UiDocument#setScriptData} 의 약속). */
    public static Map<String, Object> data(Map<String, Object> values) {
        Map<String, Object> out = new LinkedHashMap<>();
        values.forEach((k, v) -> {
            if (!UiDocument.DATA_NAME.matcher(k).matches()) throw new IllegalArgumentException("invalid data name: " + k);
            out.put(k, json(v));
        });
        return out;
    }

    private static Object json(Object v) {
        if (v instanceof Number n) return n.doubleValue();
        if (v instanceof List<?> l) {
            List<Object> out = new ArrayList<>(l.size());
            for (Object e : l) out.add(json(e));
            return out;
        }
        if (v instanceof Map<?, ?> m) {
            Map<String, Object> out = new LinkedHashMap<>();
            m.forEach((k, e) -> out.put(String.valueOf(k), json(e)));
            return out;
        }
        return v;
    }

    private static Map<String, Object> params(Map<String, Object> given) {
        if (given == null) return Map.of();
        Map<String, Object> out = new LinkedHashMap<>();
        given.forEach((k, v) -> {
            if (v == null) return;
            if (!(v instanceof String || v instanceof Boolean || v instanceof Number n && Double.isFinite(n.doubleValue()))) {
                throw new IllegalArgumentException("params." + k + " must be a string, a number or a boolean (use data for lists and objects)");
            }
            out.put(k, v);
        });
        return Collections.unmodifiableMap(out);
    }

    // ---- 값 하나 ----

    private static Double number(Map<String, Object> m, String key) {
        Object v = m.get(key);
        if (v == null) return null;
        if (!(v instanceof Number n) || !Double.isFinite(n.doubleValue())) throw new IllegalArgumentException(key + " must be a number");
        return n.doubleValue();
    }

    private static Double coordinate(Map<String, Object> m, String key) {
        Double v = number(m, key);
        if (v != null && Math.abs(v) > MAX_COORDINATE) throw new IllegalArgumentException(key + " is outside the world");
        return v;
    }

    private static Float angle(Map<String, Object> m, String key) {
        Double v = number(m, key);
        return v == null ? null : (float) (v % 360);
    }

    private static int size(Map<String, Object> m, String key, int def) {
        Double v = number(m, key);
        if (v == null) return def;
        if (v != Math.rint(v) || v < 1 || v > MAX_SIZE) throw new IllegalArgumentException(key + " must be an integer from 1 to " + MAX_SIZE);
        return v.intValue();
    }

    private static String text(Map<String, Object> m, String key) {
        Object v = m.get(key);
        if (v == null) return null;
        if (!(v instanceof String s) || s.isBlank()) throw new IllegalArgumentException(key + " must be a string");
        return s.trim();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> object(Map<String, Object> m, String key) {
        Object v = m.get(key);
        if (v == null) return null;
        if (!(v instanceof Map<?, ?>)) throw new IllegalArgumentException(key + " must be an object");
        return (Map<String, Object>) v;
    }
}
