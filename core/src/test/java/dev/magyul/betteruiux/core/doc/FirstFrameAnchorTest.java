package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 열림 애니메이션은 화면을 연 시각이 아니라 처음 그린 프레임부터 돈다(여는 비용이 애니메이션 시간을 먹지 않게). 시트 파싱 캐시. */
class FirstFrameAnchorTest {
    private final long[] now = {1000};

    private static int bgAlpha(DrawList l) {
        int a = -1;
        for (DrawCommand c : l.commands()) {
            int argb = switch (c) {
                case DrawCommand.FillRect f -> f.argb();
                case DrawCommand.FillRoundRect f -> f.argb();
                default -> 0;
            };
            if ((argb & 0xFFFFFF) == 0x3366CC) a = argb >>> 24;
        }
        return a;
    }

    private int paintAlpha(UiDocument d) {
        DrawList l = new DrawList();
        d.paint(l, -1, -1);
        return bgAlpha(l);
    }

    @Test
    void animationStartsAtFirstPaintNotAtLayout() throws Exception {
        UiDocument d = UiDocument.parse("<screen><style>@keyframes in { from { opacity: 0 } to { opacity: 1 } } "
                + ".p { background: #3366CCFF; animation: in 200ms linear; }</style><panel class=\"p\" width=\"50\" height=\"50\"/></screen>", new FixedMetrics());
        d.setClock(() -> now[0]);
        d.layout(200, 100);                          // 화면 init 의 레이아웃
        now[0] += 150;                               // 여는 비용(문서 읽기, 첫 그리기 준비)
        int first = paintAlpha(d);
        assertTrue(first < 0x20, "첫 프레임은 애니메이션의 처음이어야 한다(여는 데 걸린 150ms 를 건너뛰지 않는다): " + first);
        now[0] += 100;
        int half = paintAlpha(d);
        assertTrue(half > 0x60 && half < 0xA0, "첫 프레임 뒤 100ms 면 절반쯤: " + half);
    }

    @Test
    void frameStallDoesNotSkipAnimation() throws Exception {
        UiDocument d = UiDocument.parse("<screen><style>@keyframes in { from { opacity: 0 } to { opacity: 1 } } "
                + ".p { background: #3366CCFF; animation: in 340ms linear; }</style><panel class=\"p\" width=\"50\" height=\"50\"/></screen>", new FixedMetrics());
        d.setClock(() -> now[0]);
        d.setMaxFrameStep(34);
        d.layout(200, 100);
        paintAlpha(d);                               // 첫 프레임: 0
        now[0] += 150;                               // 게임이 150ms 동안 프레임을 못 그렸다(일시정지 멈춤)
        int afterStall = paintAlpha(d);
        assertTrue(afterStall > 0 && afterStall < 0x30, "멈춤 뒤에도 한 프레임(34ms)만큼만 나아가야 한다(약 10%): " + afterStall);
        for (int i = 0; i < 5; i++) {                // 그 뒤 보통 프레임(약 30ms)
            now[0] += 30;
            paintAlpha(d);
        }
        int later = paintAlpha(d);
        assertTrue(later > 0x60 && later < 0xA0, "34 + 150ms 쯤이면 절반쯤: " + later);
    }

    @Test
    void sameStylesheetTextIsParsedOnce() {
        String css = ".a { color: #FF0000FF; }";
        assertSame(UiDocumentLoader.parseCached(css, List.of()), UiDocumentLoader.parseCached(css, List.of()));
    }
}
