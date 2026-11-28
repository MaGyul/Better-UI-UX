package dev.magyul.betteruiux.core.sync;

/**
 * UI/액션 id 규칙: 영문, 숫자, {@code _ . : - /} 만, 1~128자. {@code /} 는 UI 팩 화면({@code packs:shop/pages/buy})에 쓴다.
 * 파일 경로로 쓰였을 때 폴더 밖으로 나갈 수 있는 모양({@code ..}, 맨 앞·맨 뒤·연속된 {@code /})은 막는다.
 */
public final class UiIds {
    private UiIds() {}

    public static boolean valid(String id) {
        return id != null && !id.isEmpty() && id.length() <= SyncLimits.MAX_ID && id.matches("[A-Za-z0-9_.:\\-/]+")
                && !id.contains("..") && !id.contains("//") && !id.startsWith("/") && !id.endsWith("/");
    }
}
