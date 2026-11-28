package dev.magyul.betteruiux.core.script.api;

/**
 * 스크립트를 실행하는 문서의 출처.
 *
 * @param serverPack 서버가 보내서 연 화면이면 true(이때는 READ 모듈과 함수만 쓸 수 있다)
 * @param packId     문서가 속한 팩 id(모르면 빈 문자열)
 */
public record ModuleOrigin(boolean serverPack, String packId) {
    public static final ModuleOrigin LOCAL = new ModuleOrigin(false, "");

    public ModuleOrigin {
        packId = packId == null ? "" : packId;
    }

    public static ModuleOrigin server(String packId) { return new ModuleOrigin(true, packId); }

    public static ModuleOrigin local(String packId) { return new ModuleOrigin(false, packId); }
}
