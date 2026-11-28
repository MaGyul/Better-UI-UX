package dev.magyul.betteruiux.core.i18n;

/** 번역 테이블 하나. 백엔드가 게임의 언어 테이블을 이 모양으로 넣어 준다({@link I18n#setTranslator}). */
@FunctionalInterface
public interface Translator {
    /** @return 키의 번역문(서식 적용 전). 모르는 키면 null */
    String get(String key);
}
