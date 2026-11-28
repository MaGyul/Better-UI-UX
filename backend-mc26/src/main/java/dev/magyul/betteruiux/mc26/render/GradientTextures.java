package dev.magyul.betteruiux.mc26.render;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * 그라디언트 색 띠(가로 {@value #WIDTH}칸, 세로 1칸 동적 텍스처). 같은 정지점은 하나를 공유하고, 오래 안 쓴 것부터 지워 {@value #MAX} 개 안팎만 둔다.
 * 둥근 그라디언트 셰이더가 이 띠를 0..1 위치로 읽는다. 요소의 불투명도는 띠에 굽지 않고 정점 색으로 곱한다({@link McGfx#fillRoundGradient}).
 * <p>
 * GUI 그리기는 텍스처를 프레임 끝에 한꺼번에 쓰므로, 띠는 프레임 끝({@link RenderFrames#endFrame()})에 지난 프레임에 쓰지 않은 것만 해제한다.
 * 한 프레임이 {@value #MAX} 개보다 많이 쓰면 그 프레임 동안은 다 둔다.
 */
public final class GradientTextures {
    private GradientTextures() {}

    private static final int WIDTH = 256, MAX = 64;

    private static final class Entry {
        final Identifier id;
        long lastFrame;

        Entry(Identifier id, long frame) {
            this.id = id;
            this.lastFrame = frame;
        }
    }

    private static final Map<String, Entry> CACHE = new LinkedHashMap<>(16, 0.75f, true);
    private static int serial;

    /** 정지점에 해당하는 색 띠의 텍스처 id(렌더 스레드에서 호출). 만들 수 없으면 null. */
    static Identifier get(int[] colors, float[] stops) {
        if (colors == null || stops == null || colors.length == 0 || colors.length != stops.length) return null;
        String key = Arrays.toString(colors) + Arrays.toString(stops);
        Entry e = CACHE.get(key);
        if (e != null) {
            e.lastFrame = RenderFrames.current();
            return e.id;
        }
        try {
            Identifier id = Identifier.fromNamespaceAndPath("better_uiux", "gradient/" + (serial++));
            DynamicTexture tex = new DynamicTexture(() -> "better_uiux:" + id.getPath(), WIDTH, 1, false);
            int[] px = new int[WIDTH];
            for (int i = 0; i < WIDTH; i++) px[i] = at(colors, stops, (i + 0.5f) / WIDTH);
            Minecraft.getInstance().getTextureManager().register(id, tex);
            ExternalImages.upload(tex, WIDTH, 1, px);
            CACHE.put(key, new Entry(id, RenderFrames.current()));
            return id;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /** 프레임 {@code ended} 를 다 그렸다: 그 프레임에 쓰지 않은 띠를 오래된 것부터 {@value #MAX} 개가 될 때까지 해제한다. */
    static void endFrame(long ended) {
        if (CACHE.size() <= MAX) return;
        var it = CACHE.values().iterator();
        while (CACHE.size() > MAX && it.hasNext()) {
            Entry e = it.next();
            if (e.lastFrame >= ended) break;                // 접근 순서라 뒤의 것은 모두 더 최근에 썼다
            it.remove();
            try {
                Minecraft.getInstance().getTextureManager().release(e.id);
            } catch (RuntimeException ex) {
                // 이미 닫혔으면 무시한다
            }
        }
    }

    /** 지금 들고 있는 띠 수(GameTest 용). */
    public static int cachedCount() { return CACHE.size(); }

    /** 지금까지 만든 띠 수(GameTest 용: 페이드가 띠를 새로 만들지 않는지). */
    public static int createdCount() { return serial; }

    /** 위치 t(0..1)의 색: 정지점 사이를 argb 채널별로 선형 보간(코어의 BoxPainter 와 같은 규칙). */
    static int at(int[] colors, float[] stops, float t) {
        if (t <= stops[0]) return colors[0];
        for (int i = 1; i < stops.length; i++) {
            if (t <= stops[i]) {
                float span = stops[i] - stops[i - 1];
                return span <= 0 ? colors[i] : lerp(colors[i - 1], colors[i], (t - stops[i - 1]) / span);
            }
        }
        return colors[colors.length - 1];
    }

    private static int lerp(int a, int b, float t) {
        int out = 0;
        for (int shift = 24; shift >= 0; shift -= 8) {
            int ca = (a >>> shift) & 0xFF, cb = (b >>> shift) & 0xFF;
            out |= Math.round(ca + (cb - ca) * t) << shift;
        }
        return out;
    }
}
