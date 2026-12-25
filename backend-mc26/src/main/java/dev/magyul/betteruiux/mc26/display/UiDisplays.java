package dev.magyul.betteruiux.mc26.display;

import java.util.List;

/** 이 클라이언트의 월드에 놓인 UI 들({@code UiApi.displays()}). 렌더 스레드에서만 쓴다. */
public final class UiDisplays {
    public static final UiDisplays INSTANCE = new UiDisplays();

    private UiDisplays() {}

    /**
     * 월드에 놓는다. 화면을 읽지 못해도 예외를 던지지 않고 같은 크기의 오류 판을 보인다(파일을 고치면 바뀐다).
     *
     * @throws IllegalStateException 월드 밖이거나 렌더 스레드가 아닐 때
     * @throws IllegalArgumentException 자리({@code at}/{@code follow})가 없을 때
     */
    public UiDisplay show(UiDisplaySpec spec) { return DisplayManager.show(spec); }

    /** 지금 있는 것들. 서버가 Display 엔티티에 붙인 것은 서버가 정하므로 들어가지 않는다. */
    public List<UiDisplay> all() { return DisplayManager.displays(); }

    /** 모두 없앤다(다른 모드가 놓은 것도). 서버가 놓은 것은 남는다. */
    public void closeAll() { for (UiDisplay d : all()) d.close(); }
}
