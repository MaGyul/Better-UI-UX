package dev.magyul.betteruiux.core.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.doc.UiDocument;
import org.junit.jupiter.api.Test;

/** {@code <player-model>} 의 크기 자르기, 변환 따르기, 마우스 없을 때의 시선(screen-replace-plan 5.15·8.3, code-issues 8.5-44). */
class PlayerModelBoxTest {
    @Test
    void scaleIsClampedToItsRange() {
        // 전에는 아래쪽만 잘랐다(max(1, …)): 30000 이 그대로 갔다
        assertEquals(200, PlayerModelBox.scale(30000));
        assertEquals(200, PlayerModelBox.scale(Integer.MAX_VALUE));
        assertEquals(1, PlayerModelBox.scale(0));
        assertEquals(1, PlayerModelBox.scale(-5));
        assertEquals(30, PlayerModelBox.scale(30));
        assertTrue(PlayerModelBox.scaleClamped(201));
        assertFalse(PlayerModelBox.scaleClamped(200));
        assertEquals(200, PlayerModelBox.place(null, 0, 0, 50, 70, 30000).scale());
    }

    @Test
    void scaleAttributeIsTheModelSizeNotACssScale() throws Exception {
        // 모든 XML 속성은 같은 이름의 CSS 속성으로도 들어간다. 전에는 <player-model scale="30"> 이 CSS scale: 30 도 걸어, 모델이 변환을
        // 따르게 되자 내장 인벤토리의 모델이 30배가 됐다. CSS scale(style·시트)은 그대로 변환이다
        UiDocument d = UiDocument.parse("<screen><player-model id=\"pm\" scale=\"30\"/><player-model id=\"css\" style=\"scale: 2\"/>"
                + "<label id=\"l\" scale=\"2\"/></screen>", new FixedMetrics());
        d.layout(300, 200);
        assertNull(d.query("#pm").box().style.get("scale"));
        assertNull(Affine.ofBox(d.query("#pm").box().style, 0, 0, 50, 70));
        assertEquals("2", d.query("#css").box().style.get("scale"));
        assertEquals("2", d.query("#l").box().style.get("scale"), "다른 태그의 scale 속성은 그대로 CSS 다");
    }

    @Test
    void noMouseLooksAtTheBoxCenter() {
        PlayerModelBox.Placed p = PlayerModelBox.place(null, 10, 20, 50, 70, 30);
        assertEquals(35f, p.lookX(-1));
        assertEquals(55f, p.lookY(-1));
        assertEquals(7f, p.lookX(7));                                      // 실제 마우스는 그대로
        assertEquals(0f, p.lookY(0));
    }

    @Test
    void translationAndUniformScaleMoveTheBox() {
        PlayerModelBox.Placed t = PlayerModelBox.place(Affine.translate(5, -3), 10, 20, 50, 70, 30);
        assertEquals(new PlayerModelBox.Placed(15, 17, 65, 87, 30), t);
        // 상자 가운데(35, 55) 기준 2배: 모서리와 모델 크기가 함께 커진다
        Affine zoom = Affine.translate(35, 55).mul(Affine.scale(2, 2)).mul(Affine.translate(-35, -55));
        assertEquals(new PlayerModelBox.Placed(-15, -15, 85, 125, 60), PlayerModelBox.place(zoom, 10, 20, 50, 70, 30));
        assertNotNull(PlayerModelBox.place(Affine.rotate(360), 10, 20, 50, 70, 30), "한 바퀴 돌린 것은 회전이 없는 것과 같다");
    }

    @Test
    void rotationSkewFlipAndUnevenScaleAreNotDrawn() {
        assertNull(PlayerModelBox.place(Affine.rotate(15), 0, 0, 50, 70, 30));
        assertNull(PlayerModelBox.place(Affine.skew(10, 0), 0, 0, 50, 70, 30));
        assertNull(PlayerModelBox.place(Affine.scale(-1, 1), 0, 0, 50, 70, 30));
        assertNull(PlayerModelBox.place(Affine.scale(2, 1), 0, 0, 50, 70, 30));
        assertNull(PlayerModelBox.place(Affine.scale(0, 0), 0, 0, 50, 70, 30));
    }
}
