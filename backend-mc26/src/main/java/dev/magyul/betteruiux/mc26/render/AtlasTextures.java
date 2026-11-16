package dev.magyul.betteruiux.mc26.render;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;

/**
 * 아틀라스에 든 스프라이트를 낱장 텍스처처럼 그린다.
 * <ul>
 *   <li>애니메이션 블록/아이템 텍스처({@code minecraft:textures/block/water_still.png} 같은 세로 띠): 낱장 파일로 그리면 띠 전체가 한 장으로 보이므로,
 *       게임이 매 틱 현재 프레임을 써 넣는 블록·아이템 아틀라스의 그 칸에서 그린다(바닐라와 같은 속도로 움직인다).</li>
 *   <li>GUI 스프라이트({@code sprite:minecraft:widget/button}): 원래 크기를 알려 주고, 일부 영역만 그릴 때(border-image 조각 등) 아틀라스 좌표로 그린다.</li>
 * </ul>
 * 스프라이트는 리소스를 다시 불러오면 바뀌므로 들고 있지 않고 그릴 때마다 아틀라스에서 찾는다(이름 해석만 캐시한다).
 */
public final class AtlasTextures {
    private AtlasTextures() {}

    private static final Identifier[] TEXTURE_ATLASES = {AtlasIds.BLOCKS, AtlasIds.ITEMS};
    /** 텍스처 id → 아틀라스 스프라이트 이름({@code ns:textures/a/b.png} → {@code ns:a/b}). 그런 꼴이 아니면 빈 값. */
    private static final Map<String, Optional<Identifier>> NAMES = new ConcurrentHashMap<>();

    private static Optional<Identifier> spriteName(String texture) {
        return NAMES.computeIfAbsent(texture, t -> {
            Identifier id = Identifier.tryParse(t);
            if (id == null) return Optional.empty();
            String p = id.getPath();
            if (!p.startsWith("textures/") || !p.endsWith(".png")) return Optional.empty();
            return Optional.ofNullable(Identifier.tryBuild(id.getNamespace(), p.substring("textures/".length(), p.length() - ".png".length())));
        });
    }

    private static TextureAtlasSprite find(Identifier atlasId, Identifier name) {
        TextureAtlas atlas;
        try {
            atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(atlasId);
        } catch (RuntimeException e) {
            return null;                                               // 아직 아틀라스가 없다(시작 중)
        }
        TextureAtlasSprite s = atlas.getSprite(name);
        return s == null || s == atlas.missingSprite() ? null : s;
    }

    /** 블록/아이템 아틀라스에 든 <b>애니메이션</b> 텍스처면 그 스프라이트, 아니면 null(낱장 텍스처로 그리면 된다). */
    public static TextureAtlasSprite animated(String texture) {
        if (texture == null) return null;
        Optional<Identifier> name = spriteName(texture);
        if (name.isEmpty()) return null;
        for (Identifier atlas : TEXTURE_ATLASES) {
            TextureAtlasSprite s = find(atlas, name.get());
            if (s != null) return s.contents().isAnimated() ? s : null;
        }
        return null;
    }

    /** {@code sprite:<id>} 의 GUI 아틀라스 스프라이트(없으면 null). */
    public static TextureAtlasSprite gui(String src) {
        if (src == null || !src.startsWith("sprite:")) return null;
        Identifier id = Identifier.tryParse(src.substring("sprite:".length()));
        return id == null ? null : find(AtlasIds.GUI, id);
    }

    /** 스프라이트 한 프레임의 크기 {w, h}. */
    public static int[] size(TextureAtlasSprite s) { return new int[] {s.contents().width(), s.contents().height()}; }

    /**
     * 스프라이트를 낱장 텍스처처럼 그린다: {@code u, v, regionW, regionH} 는 {@code texW x texH} 크기의 텍스처 안 좌표로 받고,
     * 아틀라스 안의 그 스프라이트 칸 좌표로 바꿔 그린다.
     */
    public static void blit(GuiGraphicsExtractor g, RenderPipeline pipeline, TextureAtlasSprite s, int x, int y, int w, int h,
                            float u, float v, int regionW, int regionH, int texW, int texH, int argb) {
        int cw = s.contents().width(), ch = s.contents().height();
        float du = s.getU1() - s.getU0(), dv = s.getV1() - s.getV0();
        if (cw <= 0 || ch <= 0 || du <= 0 || dv <= 0) return;
        float sx = texW > 0 ? cw / (float) texW : 1, sy = texH > 0 ? ch / (float) texH : 1;
        int atlasW = Math.round(cw / du), atlasH = Math.round(ch / dv);
        // 칸의 시작은 getX/getY 가 아니라 U0/V0 다(26.x 아틀라스는 스프라이트 둘레에 여백을 둔다: getX 는 여백을 포함한 칸의 시작)
        g.blit(pipeline, s.atlasLocation(), x, y, s.getU0() * atlasW + u * sx, s.getV0() * atlasH + v * sy, w, h,
                Math.max(1, Math.round(regionW * sx)), Math.max(1, Math.round(regionH * sy)), atlasW, atlasH, argb);
    }
}
