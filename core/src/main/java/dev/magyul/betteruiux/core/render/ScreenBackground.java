package dev.magyul.betteruiux.core.render;

import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.api.UiGfx;
import java.util.ArrayList;
import java.util.List;

/**
 * {@code <screen use="...">} 의 배경 레이어. 쉼표/공백으로 구분한 토큰을 <b>적은 순서대로</b> 쌓는다.
 * <ul>
 *   <li>{@code blur} — 지금까지 그려진 것(월드, 앞선 레이어)을 블러</li>
 *   <li>{@code dim} — 어둡게(게임 기본 인게임 메뉴 배경과 같은 그라데이션)</li>
 *   <li>{@code block:<id>} — 블록 텍스처를 타일로 깐다. {@code block:minecraft:dirt}, {@code block:dirt}(= minecraft)</li>
 *   <li>{@code panorama} — 레이어 없이 백엔드 기본 배경만(월드가 없으면 파노라마를 블러 없이: 바닐라 타이틀 화면과 같다)</li>
 *   <li>{@code vanilla} — 바닐라 화면을 대체할 때, 원래 화면이 그리던 배경을 그 순서 자리에 그린다(메뉴 배경 텍스처 등). 대체가 아니면 아무것도 없음.
 *       원래 화면이 "맨 위 화면일 때만" 하는 블러(일시정지 화면)는 빠지므로 {@code use="blur, vanilla"} 처럼 앞에 적는다</li>
 *   <li>{@code none} — 아무것도 그리지 않음(단독으로만 사용)</li>
 * </ul>
 * 예: {@code use="block:minecraft:dirt,blur"} 는 흙 타일을 그린 뒤 그 위에 블러를 적용한다.
 * {@code use} 가 없으면 {@code blur}. 블록 타일 크기/색조는 {@code block-size}(기본 32), {@code block-tint}(기본 #808080FF).
 */
public final class ScreenBackground {
    public sealed interface Layer {
        record Blur() implements Layer {}

        record Dim() implements Layer {}

        /** @param texture 타일로 깔 텍스처 식별자(예: {@code minecraft:textures/block/dirt.png}) */
        record Block(String texture) implements Layer {}
    }

    /** vanilla 인게임 메뉴 배경과 같은 그라데이션 색(0xC0101010 → 0xD0101010). */
    public static final int DIM_TOP = 0xC0101010;
    public static final int DIM_BOTTOM = 0xD0101010;
    public static final int DEFAULT_BLOCK_SIZE = 32;
    public static final int DEFAULT_BLOCK_TINT = 0xFF808080;

    private final List<Layer> layers;
    private final boolean none;
    /** {@code vanilla} 토큰 앞에 적힌 레이어 수(없으면 -1). */
    private final int vanillaAt;
    private final List<String> warnings;

    private ScreenBackground(List<Layer> layers, boolean none, List<String> warnings) { this(layers, none, -1, warnings); }

    private ScreenBackground(List<Layer> layers, boolean none, int vanillaAt, List<String> warnings) {
        this.layers = List.copyOf(layers);
        this.none = none;
        this.vanillaAt = vanillaAt;
        this.warnings = List.copyOf(warnings);
    }

    /** {@code vanilla} 토큰이 있는가: 대체한 원래 화면의 배경을 그 자리에 그린다(백엔드가 처리). */
    public boolean vanilla() { return vanillaAt >= 0; }

    /** {@code vanilla} 토큰 앞에 적힌 레이어 수(없으면 -1). */
    public int vanillaAt() { return vanillaAt; }

    public List<Layer> layers() { return layers; }

    /** {@code use="none"} 으로 명시했는지. 이때는 백엔드가 파노라마 같은 기본 배경도 깔지 않는다. */
    public boolean isNone() { return none; }

    public List<String> warnings() { return warnings; }

    public static ScreenBackground defaults() { return parse(null); }

    public static ScreenBackground parse(String use) {
        List<Layer> layers = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        if (use == null || use.isBlank()) {
            layers.add(new Layer.Blur());
            return new ScreenBackground(layers, false, warnings);
        }
        boolean sawNone = false;
        int vanillaAt = -1;
        for (String raw : use.trim().split("[,\\s]+")) {
            if (raw.isEmpty()) continue;
            String token = raw.toLowerCase();
            switch (token) {
                case "blur" -> layers.add(new Layer.Blur());
                case "dim" -> layers.add(new Layer.Dim());
                case "none" -> sawNone = true;
                case "panorama" -> { }
                case "vanilla" -> {
                    if (vanillaAt < 0) vanillaAt = layers.size();
                }                                     // 레이어 없음: 백엔드가 까는 파노라마만
                default -> {
                    if (token.startsWith("block:")) {
                        String tex = blockTexture(raw.substring("block:".length()));
                        if (tex != null) layers.add(new Layer.Block(tex));
                        else warnings.add(I18n.tr("better_uiux.render.use.bad_block", raw));
                    } else {
                        warnings.add(I18n.tr("better_uiux.render.use.unknown", raw));
                    }
                }
            }
        }
        if (sawNone && (!layers.isEmpty() || vanillaAt >= 0)) {
            warnings.add(I18n.tr("better_uiux.render.use.none_mixed"));
            sawNone = false;
        }
        return new ScreenBackground(layers, sawNone, vanillaAt, warnings);
    }

    /** {@code minecraft:dirt} / {@code dirt} → {@code minecraft:textures/block/dirt.png}. 잘못된 id 면 null. */
    static String blockTexture(String id) {
        String ns = "minecraft", path = id.toLowerCase();
        int colon = path.indexOf(':');
        if (colon >= 0) {
            ns = path.substring(0, colon);
            path = path.substring(colon + 1);
            // 주소 체계(file:, uipack: …)는 게임 텍스처 이름공간이 아니다: block:file:x 가 설정 폴더의 이미지를 읽지 못하게 한다
            if (ns.equals("file") || ns.equals("uipack") || ns.equals("packs") || ns.equals("http") || ns.equals("https") || ns.equals("sprite")) return null;
        }
        if (!ns.matches("[a-z0-9_.-]+") || !path.matches("[a-z0-9_./-]+") || path.contains("..")) return null;
        return ns + ":textures/block/" + path + ".png";
    }

    /** blur 를 뺀 레이어(HUD: 한 프레임에 블러는 한 번뿐이라 위에 열린 화면의 블러와 부딪친다). */
    public ScreenBackground withoutBlur() {
        if (layers.stream().noneMatch(l -> l instanceof Layer.Blur)) return this;
        return new ScreenBackground(layers.stream().filter(l -> !(l instanceof Layer.Blur)).toList(), none, -1, warnings);
    }

    /** 레이어를 순서대로 그린다. */
    public void paint(UiGfx g, int viewW, int viewH, int blockSize, int blockTint) { paint(g, viewW, viewH, blockSize, blockTint, 0, layers.size()); }

    /** 레이어 [from, to) 만 순서대로 그린다({@code vanilla} 앞뒤를 나눠 그릴 때). */
    public void paint(UiGfx g, int viewW, int viewH, int blockSize, int blockTint, int from, int to) {
        int tile = Math.max(1, blockSize);
        for (Layer layer : layers.subList(Math.max(0, from), Math.min(layers.size(), to))) {
            switch (layer) {
                case Layer.Blur b -> g.blurBackground();
                case Layer.Dim d -> g.fillGradient(0, 0, viewW, viewH, DIM_TOP, DIM_BOTTOM);
                // 텍스처 한 장을 화면 전체 크기의 영역으로 요청해 반복(타일) 샘플링한다(vanilla 메뉴 배경과 같은 방식).
                case Layer.Block b -> g.drawTexture(b.texture(), 0, 0, viewW, viewH, 0, 0, viewW, viewH, tile, tile, blockTint);
            }
        }
    }
}
