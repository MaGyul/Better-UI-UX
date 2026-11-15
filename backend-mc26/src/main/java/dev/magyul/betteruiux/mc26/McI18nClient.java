package dev.magyul.betteruiux.mc26;

import dev.magyul.betteruiux.core.i18n.I18n;
import net.minecraft.client.Minecraft;
import net.minecraft.locale.Language;

/**
 * 클라이언트: core 의 번역({@link I18n})을 게임의 언어 설정과 언어 테이블에 잇는다.
 * 게임 테이블에 있는 키는 그 값을 쓰고(리소스팩이 덮어쓴 문구 포함), 없으면 core 가 자기 언어 파일에서 찾는다.
 * <p>{@code -Dbetteruiux.lang=ko_kr} 를 주면 게임 설정과 상관없이 그 언어로 고정한다(개발/테스트용).
 */
public final class McI18nClient {
    private McI18nClient() {}

    private static boolean forced;
    private static String lastCode;
    private static Language lastTable;

    static void install() {
        String override = System.getProperty("betteruiux.lang");
        forced = override != null && !override.isBlank();
        if (forced) {
            I18n.setLocale(override);
            return;
        }
        I18n.setTranslator(key -> {
            Language table = Language.getInstance();
            return table.has(key) ? table.getOrDefault(key) : null;
        });
        poll();
    }

    /** 틱마다: 언어를 바꿨거나 리소스를 다시 읽었으면 core 에 알린다(열린 화면이 새 언어로 다시 그려진다). */
    public static void poll() {
        if (forced) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getLanguageManager() == null) return;
        String code = mc.getLanguageManager().getSelected();
        Language table = Language.getInstance();
        if (!code.equals(lastCode)) {
            lastCode = code;
            I18n.setLocale(code);
        }
        if (table != lastTable) {
            lastTable = table;
            I18n.invalidate();
        }
    }
}
