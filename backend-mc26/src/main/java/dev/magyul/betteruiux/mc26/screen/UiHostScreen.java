package dev.magyul.betteruiux.mc26.screen;

import dev.magyul.betteruiux.core.diag.UiDiagnostic;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.source.UiLocation;

/**
 * uiml 문서를 보여 주는 게임 화면: 일반 화면({@link UiScreen})과 컨테이너 화면({@link UiContainerScreen}).
 * 모듈({@code uiux:screen} 등)이 "이 문서를 보여 주는 화면" 을 찾을 때 이 인터페이스로 본다.
 * {@code UiApi.current()}, 편집기 브리지, {@code /uiux screens} 도 이것으로 본다(screen-replace-plan 6.1).
 */
public interface UiHostScreen {
    UiDocument document();

    String uiId();

    /** 대신하고 있는 원래 화면의 id(대체 화면이 아니면 null). */
    String replacedScreenId();

    ShadowScreen shadow();

    UiLocation location();

    /** 원래 화면이 닫히던 대로 닫는다. */
    void onClose();

    boolean isPauseScreen();

    /** 다시 읽기에 실패해 이전 화면을 유지 중이면 그 오류(아니면 null). */
    default UiDiagnostic loadError() { return null; }

    /**
     * 편집기 브리지가 요청한 다시 불러오기. 렌더 스레드에서. 다시 읽기를 맡았으면 true, 다시 읽지 못하는 화면은 아무것도 하지 않고
     * false 라서 브리지가 다시 읽었다고 답하지 않는다. {@link UiScreen} 과 {@link UiContainerScreen}(screen-replace-plan 6.2)은 다시 읽는다.
     */
    default boolean reloadNow() { return false; }

    /** 편집기 브리지의 eval: 이 화면의 스크립트 샌드박스에서 돌린다. 스크립트가 없으면 false. */
    default boolean evalScript(String code) { return false; }

    /** 편집기 브리지의 요소 강조: 소스 번호가 {@code sourceIndex} 인 요소에 잠시 외곽선을 그린다. */
    default void highlight(int sourceIndex) { }

    /** 인게임 에디터가 열려 있는가. */
    default boolean editorOpen() { return false; }
}
