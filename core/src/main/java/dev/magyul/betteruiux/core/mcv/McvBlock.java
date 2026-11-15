package dev.magyul.betteruiux.core.mcv;

import dev.magyul.betteruiux.core.i18n.I18n;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * 가상 월드의 블록 한 칸: 블록 id, 블록 상태(properties), 선택적 블록 엔티티 NBT(SNBT 글자).
 * 문자열 형식은 마인크래프트와 같다: {@code minecraft:oak_stairs[facing=east,half=bottom]}. 네임스페이스를 생략하면 minecraft.
 */
public record McvBlock(String id, Map<String, String> state, String nbt) {
    public static final McvBlock AIR = new McvBlock("minecraft:air", Map.of(), null);
    public static final int MAX_NBT = 4096;

    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final Pattern PROP = Pattern.compile("[a-z0-9_]+");
    private static final Pattern VALUE = Pattern.compile("[a-zA-Z0-9_.-]+");

    public McvBlock {
        state = java.util.Collections.unmodifiableSortedMap(new TreeMap<>(state));   // Map.copyOf 는 순서를 잃는다: 이름순을 유지해야 문자열이 늘 같다
    }

    public boolean isAir() {
        return id.equals("minecraft:air") || id.equals("minecraft:cave_air") || id.equals("minecraft:void_air");
    }

    /** 상태 하나만 바꾼 블록(값이 같으면 자기 자신). */
    public McvBlock with(String key, String value) {
        if (value.equals(state.get(key))) return this;
        Map<String, String> next = new TreeMap<>(state);
        next.put(key, value);
        return new McvBlock(id, next, nbt);
    }

    /** 글자에서 블록을 읽는다. 잘못되면 {@link IllegalArgumentException}. */
    public static McvBlock parse(String text, String nbt) {
        if (text == null || text.isBlank() || text.length() > 256) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.block_id_missing_or_too_long"));
        String s = text.trim();
        String idPart = s;
        Map<String, String> state = new TreeMap<>();
        int br = s.indexOf('[');
        if (br >= 0) {
            if (!s.endsWith("]")) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.block_state_unclosed", text));
            idPart = s.substring(0, br);
            String inner = s.substring(br + 1, s.length() - 1);
            if (!inner.isBlank()) {
                for (String pair : inner.split(",")) {
                    int eq = pair.indexOf('=');
                    if (eq < 0) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.block_state_format", pair));
                    String k = pair.substring(0, eq).trim(), v = pair.substring(eq + 1).trim();
                    if (!PROP.matcher(k).matches() || !VALUE.matcher(v).matches()) {
                        throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.invalid_block_state", pair));
                    }
                    state.put(k, v);
                }
            }
        }
        if (!idPart.contains(":")) idPart = "minecraft:" + idPart;
        if (!ID.matcher(idPart).matches()) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.invalid_block_id", idPart));
        if (nbt != null && nbt.length() > MAX_NBT) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.block_nbt_too_long"));
        return new McvBlock(idPart, state, nbt == null || nbt.isBlank() ? null : nbt);
    }

    /** 블록 id + 상태를 마인크래프트 형식 글자로(NBT 제외). */
    public String stateString() {
        if (state.isEmpty()) return id;
        StringBuilder sb = new StringBuilder(id).append('[');
        boolean first = true;
        for (Map.Entry<String, String> e : state.entrySet()) {
            if (!first) sb.append(',');
            sb.append(e.getKey()).append('=').append(e.getValue());
            first = false;
        }
        return sb.append(']').toString();
    }
}
