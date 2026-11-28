package dev.magyul.betteruiux.core.render;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** {@code use="block:…"} 는 게임 블록 텍스처만: 주소 체계(file:, uipack: …)로 다른 이미지를 읽지 못한다. */
class ScreenBackgroundBlockTest {
    @Test void blockTextureRefusesAddressSchemes() {
        for (String bad : new String[] {"file:secret", "uipack:x", "https:evil", "sprite:x"}) assertNull(ScreenBackground.blockTexture(bad), bad);
        assertNotNull(ScreenBackground.blockTexture("stone"));
        assertNotNull(ScreenBackground.blockTexture("mymod:fancy_planks"));
    }
}
