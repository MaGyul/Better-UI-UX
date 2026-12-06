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
    private static long lastEnd;
    private static int slowLogged;
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("better-uiux");
    /** 이보다 긴 프레임이 새 셰이더 조합을 만들었으면 로그에 남긴다(Vulkan 첫 그리기 렉 측정, F12d). */
    private static final long SLOW_MILLIS = 250;
    private static final int MAX_SLOW_LOGS = 8;

    /** 지금 모으는 프레임의 번호. */
    static long current() { return frame; }

    /** 이번 프레임의 GUI 를 다 그렸다: 쓰지 않은 캐시 항목을 정리하고 다음 프레임으로 넘어간다. */
    public static void endFrame() {
        long ended = frame++;
        noteSlowFrame(RoundPipelines.createdThisFrame() + FilterPipelines.createdThisFrame());
        GradientTextures.endFrame(ended);
        RoundPipelines.endFrame(ended);
        FilterPipelines.endFrame(ended);
        ExternalImages.endFrame(ended);
        ExternalVideos.endFrame(ended);
    }

    /**
     * 새 둥근 모양·필터 셰이더 조합을 만든 프레임이 {@value #SLOW_MILLIS}ms 를 넘으면 한 줄 남긴다(처음 {@value #MAX_SLOW_LOGS}번만).
     * 게임은 조합을 처음 그릴 때 컴파일하므로, 이 프레임 시간이 렉의 대부분이 셰이더 만들기인지 가늠하게 한다.
     */
    private static void noteSlowFrame(int created) {
        long now = System.nanoTime();
        long took = lastEnd == 0 ? 0 : (now - lastEnd) / 1_000_000;
        lastEnd = now;
        if (created == 0 || took < SLOW_MILLIS || slowLogged >= MAX_SLOW_LOGS) return;
        slowLogged++;
        String backend;
        try {
            backend = com.mojang.blaze3d.systems.RenderSystem.getDevice().getDeviceInfo().backendName();
        } catch (RuntimeException e) {
            backend = "?";
        }
        LOG.info("[better-uiux] slow frame: {} ms while building {} new shader variant(s) for rounded shapes and filters ({})", took, created, backend);
    }
}
