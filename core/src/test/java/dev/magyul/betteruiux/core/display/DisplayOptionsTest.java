package dev.magyul.betteruiux.core.display;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.script.Json;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DisplayOptionsTest {
    @Test void defaults() {
        DisplayOptions o = read("{'x': 1, 'y': 2.5, 'z': -3}");
        assertEquals(160, o.width());
        assertEquals(90, o.height());
        assertEquals(new DisplayOptions.Place(1.0, 2.5, -3.0, null, null, null), o.place(), "방향을 안 적은 것과 0 은 다르다");
        assertNull(o.entity());
        assertEquals("fixed", o.billboard());
        assertEquals(64, o.viewRange());
        assertFalse(o.fullBright());
        assertEquals(Map.of(), o.params());
        assertNull(o.data(), "data 를 안 주면 문서를 나눠 쓴다");
        assertEquals(Map.of(), read("{'x': 1, 'y': 2, 'z': 3, 'data': {}}").data(), "빈 data 는 자기 문서를 가진다");
    }

    @Test void everything() {
        DisplayOptions o = read("{'entity': ' Steve ', 'offset': {'y': 2.3}, 'yaw': 450, 'pitch': -10, 'width': 80, 'height': 40.0, 'billboard': 'VERTICAL', 'viewRange': 12.5,"
                + "'fullBright': true, 'params': {'n': 3, 's': 'a', 'b': false, 'none': null}, 'data': {'price': 120, 'list': [1, {'k': 2}]}}");
        assertEquals("Steve", o.entity());
        assertArrayEquals(new double[] {0, 2.3, 0}, o.offset());
        assertEquals(90f, o.place().yaw());
        assertEquals(-10f, o.place().pitch());
        assertEquals(80, o.width());
        assertEquals(40, o.height());
        assertEquals("vertical", o.billboard());
        assertEquals(12.5, o.viewRange());
        assertTrue(o.fullBright());
        assertEquals(List.of("n", "s", "b"), List.copyOf(o.params().keySet()), "null 은 안 적은 것이다");
        assertEquals(Map.of("price", 120.0, "list", List.of(1.0, Map.of("k", 2.0))), o.data());
    }

    /** 스크립트의 정수는 Long 으로 온다. 문서 데이터의 숫자는 Double 이어야 {@code {price}} 가 다른 데이터와 똑같이 그려진다. */
    @Test void integersFromScripts() {
        Map<String, Object> m = new LinkedHashMap<>(Map.of("x", 1L, "y", 2L, "z", 3L, "width", 80L, "data", Map.of("price", 120L)));
        assertEquals(80, DisplayOptions.read(m).width());
        assertEquals(120.0, DisplayOptions.read(m).data().get("price"));
    }

    @Test void mistakes() {
        refuses("needs a place", "{}");
        refuses("needs a place", "{'x': 1, 'y': 2}");
        refuses("not both", "{'x': 1, 'y': 2, 'z': 3, 'entity': 'Steve'}");
        refuses("not both", "{'entity': 'Steve', 'dimension': 'minecraft:the_end'}");
        refuses("offset needs entity", "{'x': 1, 'y': 2, 'z': 3, 'offset': {'y': 1}}");
        refuses("offset must be an object", "{'entity': 'Steve', 'offset': 3}");
        refuses("x must be a number", "{'x': '1', 'y': 2, 'z': 3}");
        refuses("outside the world", "{'x': 1e9, 'y': 2, 'z': 3}");
        refuses("entity must be a string", "{'entity': 5}");
        String at = "{'x': 1, 'y': 2, 'z': 3, ";
        for (String size : new String[] {"0", "1025", "10.5", "-1"}) refuses("width must be an integer from 1 to 1024", at + "'width': " + size + "}");
        refuses("billboard must be one of", at + "'billboard': 'round'}");
        refuses("viewRange must be positive", at + "'viewRange': 0}");
        refuses("fullBright must be true or false", at + "'fullBright': 1}");
        refuses("params.list must be", at + "'params': {'list': [1]}}");
        refuses("invalid data name", at + "'data': {'a b': 1}}");
        Map<String, Object> nan = new LinkedHashMap<>(Map.of("x", Double.NaN, "y", 2.0, "z", 3.0));
        assertThrows(IllegalArgumentException.class, () -> DisplayOptions.read(nan));
    }

    @SuppressWarnings("unchecked")
    private static DisplayOptions read(String json) { return DisplayOptions.read((Map<String, Object>) Json.parse(json.replace('\'', '"'))); }

    private static void refuses(String message, String json) {
        String got = assertThrows(IllegalArgumentException.class, () -> read(json), json).getMessage();
        assertTrue(got.contains(message), json + " → " + got);
    }
}
