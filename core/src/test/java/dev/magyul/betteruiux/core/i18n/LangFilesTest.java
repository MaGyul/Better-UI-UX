package dev.magyul.betteruiux.core.i18n;

import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 언어 파일끼리 키와 인자가 맞는지, 서식이 약속대로 동작하는지. */
class LangFilesTest {
    private static Map<String, String> load(String locale) throws Exception {
        try (InputStream in = LangFilesTest.class.getResourceAsStream("/assets/better_uiux/lang/" + locale + ".json")) {
            return LangTable.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    /** 문구가 쓰는 인자 자리 수(%s 는 차례대로, %n$s 는 가장 큰 n). */
    private static int argCount(String p) {
        Matcher m = Pattern.compile("%(?:(\\d+)\\$)?s|%%").matcher(p);
        int seq = 0, max = 0;
        while (m.find()) {
            if (m.group().equals("%%")) continue;
            if (m.group(1) != null) max = Math.max(max, Integer.parseInt(m.group(1)));
            else max = Math.max(max, ++seq);
        }
        return max;
    }

    @Test void bothLanguagesHaveTheSameKeys() throws Exception {
        Map<String, String> en = load("en_us"), ko = load("ko_kr");
        TreeSet<String> onlyEn = new TreeSet<>(en.keySet()), onlyKo = new TreeSet<>(ko.keySet());
        onlyEn.removeAll(ko.keySet());
        onlyKo.removeAll(en.keySet());
        assertTrue(onlyEn.isEmpty(), "ko_kr 에 없는 키: " + onlyEn);
        assertTrue(onlyKo.isEmpty(), "en_us 에 없는 키: " + onlyKo);
    }

    @Test void argumentCountsMatch() throws Exception {
        Map<String, String> en = load("en_us"), ko = load("ko_kr");
        List<String> bad = new ArrayList<>();
        for (Map.Entry<String, String> e : en.entrySet()) {
            String k = ko.get(e.getKey());
            if (k != null && argCount(k) != argCount(e.getValue())) bad.add(e.getKey());
        }
        assertTrue(bad.isEmpty(), "인자 수가 다른 키: " + bad);
    }

    @Test void keysFollowTheNamingRule() throws Exception {
        // key.(category.)better_uiux.* 는 게임이 정한 꼴이다(조작 설정의 키 이름과 분류: KeyMapping, KeyMapping.Category.label)
        for (String k : load("en_us").keySet()) assertTrue(k.matches("(key\\.(category\\.)?)?better_uiux\\.[a-z0-9_.]+"), k);
    }

    @Test void englishHasNoKoreanLeftIn() throws Exception {
        List<String> bad = new ArrayList<>();
        for (Map.Entry<String, String> e : load("en_us").entrySet()) if (e.getValue().matches(".*[\uAC00-\uD7A3].*")) bad.add(e.getKey());
        assertTrue(bad.isEmpty(), "en_us 에 한글이 남은 키: " + bad);
    }

    @Test void format() {
        assertEquals("a b", I18n.format("%s %s", "a", "b"));
        assertEquals("b a 100%", I18n.format("%2$s %1$s 100%%", "a", "b"));
        assertEquals("a %s", I18n.format("%s %s", "a"));
        assertEquals("50% x", I18n.format("50% %s", "x"));
        assertEquals("plain", I18n.format("plain", "unused"));
    }

    @Test void unknownKeyIsShownAsIs() {
        assertEquals("better_uiux.no.such.key", I18n.tr("better_uiux.no.such.key", 1));
        assertEquals("x", I18n.tr(I18n.LITERAL, "x"));
        assertEquals("x", Msg.literal("x").text());
    }
}
