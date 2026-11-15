package dev.magyul.betteruiux.mc26.screen;

import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.source.UiLocation;

/**
 * uiml 문서를 보여 주는 게임 화면: 일반 화면({@link UiScreen})과 컨테이너 화면({@link UiContainerScreen}).
 * 모듈({@code uiux:screen} 등)이 "이 문서를 보여 주는 화면" 을 찾을 때 이 인터페이스로 본다.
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
}
