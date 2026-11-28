package dev.magyul.betteruiux.mc26.render;

/**
 * 프레임 경계. 로더가 매 프레임 GUI 를 실제로 그린 뒤({@code GameRenderer.render()} 가 끝난 뒤, Fabric 은 믹스인, NeoForge 는 {@code RenderFrameEvent.Post})
 * {@link #endFrame()} 을 부른다(렌더 스레드).
 * <p>
 * {@code GuiGraphicsExtractor} 의 그리기는 상태만 모아 두고 프레임 끝에 한꺼번에 그리므로, 그 사이에 텍스처나 파이프라인을 닫으면 아직 그리지 않은 명령이
 * 닫힌 것을 쓴다. 그래서 캐시는 프레임 중간에 지우지 않고 여기서 지난 프레임에 쓰지 않은 것만 지운다.
 */
public final class RenderFrames {
    private RenderFrames() {}

    private static long frame;

    /** 지금 모으는 프레임의 번호. */
    static long current() { return frame; }

    /** 이번 프레임의 GUI 를 다 그렸다: 쓰지 않은 캐시 항목을 정리하고 다음 프레임으로 넘어간다. */
    public static void endFrame() {
        long ended = frame++;
        GradientTextures.endFrame(ended);
        RoundPipelines.endFrame(ended);
        FilterPipelines.endFrame(ended);
        ExternalImages.endFrame(ended);
        ExternalVideos.endFrame(ended);
    }
}
