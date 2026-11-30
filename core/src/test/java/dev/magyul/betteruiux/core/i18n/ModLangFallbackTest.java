package dev.magyul.betteruiux.core.i18n;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** F10d(5.5-i18n-fallback): 모드 자신의 키는 그 모드의 {@code assets/<모드id>/lang} 에서 찾고, 영어 대체도 그 모드의 en_us 다. */
class ModLangFallbackTest {
    private final String before = I18n.locale();

    @AfterEach
    void reset() { I18n.setLocale(before); }

    @Test
    void modKeysUseTheModsOwnLangFiles() {
        assertEquals("Hello %s", I18n.englishPattern("f10dmod.hello"));
        assertEquals("Hello Alex", I18n.english("f10dmod.hello", "Alex"));
        assertEquals("Gem", I18n.englishPattern("item.f10dmod.gem"), "second segment as the mod id");
        I18n.setLocale("ko_kr");
        assertEquals("안녕 Alex", I18n.tr("f10dmod.hello", "Alex"));
        assertEquals("Gem", I18n.tr("item.f10dmod.gem"), "missing in ko_kr: the mod's en_us");
        assertEquals("nomod.key", I18n.tr("nomod.key"), "unknown keys stay keys");
        assertEquals("nomod.key", I18n.englishPattern("nomod.key"));
    }
}
