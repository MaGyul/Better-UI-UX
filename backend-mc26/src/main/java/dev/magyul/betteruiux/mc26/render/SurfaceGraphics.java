package dev.magyul.betteruiux.mc26.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;

/**
 * 화면 밖 표면(UI Display, F13)에 그리는 {@link GuiGraphicsExtractor}: 창 대신 표면의 크기를 돌려준다.
 * 게임은 생성자에서 {@link #guiWidth()}·{@link #guiHeight()} 로 자르기의 바탕을 정하므로, 그대로 두면 창보다 큰 표면이 창 크기로 잘린다.
 */
public final class SurfaceGraphics extends GuiGraphicsExtractor {
    private final int width, height;

    SurfaceGraphics(Minecraft mc, GuiRenderState state, int width, int height) {
        this.width = width;                                                // 상위 생성자가 guiWidth() 를 부르기 전에 채운다
        this.height = height;
        super(mc, state, -1, -1);                                          // 마우스 없음
    }

    @Override
    public int guiWidth() { return width; }

    @Override
    public int guiHeight() { return height; }
}
