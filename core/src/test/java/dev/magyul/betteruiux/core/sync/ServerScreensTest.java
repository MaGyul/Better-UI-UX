package dev.magyul.betteruiux.core.sync;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ServerScreensTest {
    @Test
    void idsAreTheOnesTheClientCanOpen() {
        Map<String, byte[]> files = new LinkedHashMap<>();
        for (String p : new String[] {"flat.uiml", "_part.uiml", "style.uiss", "icons/not_a_pack.uiml", "shop/index.uiml", "shop/pages/buy.uiml", "shop/pages/_row.uiml",
                "shop/menu/index.uiml", "shop/coin.png", "_packs/mymod/board/main.uiml", "_packs/mymod/board/other.uiml"}) files.put(p, new byte[0]);
        files.put("shop/manifest.json", bytes("{\"format\": 1}"));
        files.put("_packs/mymod/board/manifest.json", bytes("{\"format\": 1, \"entry\": \"main.uiml\"}"));
        files.put("broken/manifest.json", bytes("{"));
        files.put("broken/a.uiml", new byte[0]);
        assertEquals(List.of("flat", "mymod:board", "mymod:board/main", "mymod:board/other", "server:broken/a", "server:shop", "server:shop/index",
                "server:shop/menu", "server:shop/menu/index", "server:shop/pages/buy"), List.copyOf(ServerScreens.ids(files)));
    }

    private static byte[] bytes(String s) { return s.getBytes(StandardCharsets.UTF_8); }
}
