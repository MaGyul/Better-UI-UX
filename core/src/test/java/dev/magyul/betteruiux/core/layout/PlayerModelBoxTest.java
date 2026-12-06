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
    void backendSlotTagAttributesDoNotBecomeStyle() throws Exception {
        // code-issues 8.15-8: item-grid 의 columns·count, item-slot 의 frame 은 백엔드가 속성으로 읽는다. 공통 속성(width)과 다른 태그는 그대로
        UiDocument d = UiDocument.parse("<screen><item-grid id=\"g\" columns=\"3\" count=\"6\" frame=\"false\" width=\"40\"/>"
                + "<item-slot id=\"s\" slot=\"2\" frame=\"false\"/><grid id=\"lay\" columns=\"3\"/></screen>", new FixedMetrics());
        d.layout(300, 200);
        assertNull(d.query("#g").box().style.get("columns"));
        assertNull(d.query("#g").box().style.get("count"));
        assertNull(d.query("#g").box().style.get("frame"));
        assertEquals("40", d.query("#g").box().style.get("width"));
        assertNull(d.query("#s").box().style.get("frame"));
        assertEquals("3", d.query("#lay").box().style.get("columns"), "<grid columns> 는 레이아웃 스타일이다");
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
    void boxLargerThanTheScreenIsNotDrawn() {
        // style="scale: 100" 은 같은 비율 확대라 place 를 지나지만, 바닐라 PiP 는 상자 x GUI 배율 크기의 텍스처를 만든다(5000x7000 x 3).
        // 화면(427x240)보다 큰 상자는 그리지 않는다. 화면 크기까지는 그린다
        Affine huge = Affine.translate(35, 55).mul(Affine.scale(100, 100)).mul(Affine.translate(-35, -55));
        PlayerModelBox.Placed p = PlayerModelBox.place(huge, 10, 20, 50, 70, 30);
        assertNotNull(p);
        assertFalse(PlayerModelBox.fits(p, 427, 240));
        assertFalse(PlayerModelBox.fits(PlayerModelBox.place(null, 0, 0, 50, 20000, 30), 427, 240), "아주 큰 height 도 같다");
        assertFalse(PlayerModelBox.fits(PlayerModelBox.place(null, 0, 0, 428, 70, 30), 427, 240));
        assertTrue(PlayerModelBox.fits(PlayerModelBox.place(null, 10, 20, 50, 70, 30), 427, 240));
        assertTrue(PlayerModelBox.fits(PlayerModelBox.place(null, 0, 0, 427, 240, 30), 427, 240));
        assertTrue(PlayerModelBox.fits(PlayerModelBox.place(Affine.scale(2, 2), 0, 0, 50, 70, 30), 427, 240));
    }

    @Test
    void rotationSkewFlipAndUnevenScaleAreNotDrawn() {
        assertNull(PlayerModelBox.place(Affine.rotate(15), 0, 0, 50, 70, 30));
        assertNull(PlayerModelBox.place(Affine.skew(10, 0), 0, 0, 50, 70, 30));
        assertNull(PlayerModelBox.place(Affine.scale(-1, 1), 0, 0, 50, 70, 30));
        assertNull(PlayerModelBox.place(Affine.scale(2, 1), 0, 0, 50, 70, 30));
        assertNull(PlayerModelBox.place(Affine.scale(0, 0), 0, 0, 50, 70, 30));
        assertNull(PlayerModelBox.place(Affine.rotate(180), 0, 0, 50, 70, 30));
    }

    @Test
    void onlyAnEmptyBoxSkipsTheWarning() {
        // scale 0 에서 커지는 등장 애니메이션·반올림하면 빈 상자·한 축이 0 인 변환은 그릴 것이 없을 뿐이라 경고하지 않는다
        assertTrue(PlayerModelBox.collapsed(Affine.scale(0, 0), 10, 20, 50, 70));
        assertTrue(PlayerModelBox.collapsed(Affine.scale(1, 0), 10, 20, 50, 70));
        assertTrue(PlayerModelBox.collapsed(Affine.scale(0.001, 0.001), 10, 20, 50, 70));
        assertTrue(PlayerModelBox.collapsed(null, 10, 20, 0, 70));
        // 회전·뒤집기·기울임·한쪽만 확대는 넓이가 남아 경고한다(lang: "rotated, flipped, skewed or scaled unevenly")
        for (Affine a : new Affine[] {Affine.rotate(15), Affine.rotate(180), Affine.scale(-1, 1), Affine.scale(1, -1), Affine.skew(10, 0), Affine.scale(2, 1)}) {
            assertNull(PlayerModelBox.place(a, 10, 20, 50, 70, 30), a.toString());
            assertFalse(PlayerModelBox.collapsed(a, 10, 20, 50, 70), a.toString());
        }
        assertFalse(PlayerModelBox.collapsed(null, 10, 20, 50, 70));
    }
}
