package dev.magyul.betteruiux.mc26.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.magyul.betteruiux.core.diag.DiagnosticsHub;
import dev.magyul.betteruiux.core.diag.ErrorPanel;
import dev.magyul.betteruiux.core.diag.UiDiagnostic;
import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.xml.UiParseException;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.UiOpener;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 개발 모드 오류 화면의 공통 도우미.
 * {@code [errors] overlay = "auto" | "on" | "off"}: auto 는 핫리로드나 에디터가 켜져 있을 때(= UI 를 만드는 중) 켠다.
 */
public final class DevErrors {
    private static final Logger LOG = LoggerFactory.getLogger("better_uiux");

    private DevErrors() {}

    /** 설정 파일 기준으로 오류 화면을 쓸지. */
    public static boolean enabled() {
        Path base = UiApi.baseDirOrNull();
        return base != null && enabled(UiConfig.load(base.resolve("config.toml")));
    }

    public static boolean enabled(UiConfig config) {
        String mode = config.get("errors.overlay");
        mode = mode == null ? "auto" : mode.trim().toLowerCase(java.util.Locale.ROOT);
        return switch (mode) {
            case "on", "true" -> true;
            case "off", "false" -> false;
            default -> config.bool("hotReload.enabled", true) || config.bool("editor.enabled", false);
        };
    }

    public static ErrorPanel.Key key(KeyEvent e) {
        int k = e.key();
        if (k == InputConstants.KEY_ESCAPE) return ErrorPanel.Key.ESCAPE;
        if (k == InputConstants.KEY_LEFT) return ErrorPanel.Key.LEFT;
        if (k == InputConstants.KEY_RIGHT) return ErrorPanel.Key.RIGHT;
        if (k == InputConstants.KEY_UP) return ErrorPanel.Key.UP;
        if (k == InputConstants.KEY_DOWN) return ErrorPanel.Key.DOWN;
        if (k == InputConstants.KEY_PAGEUP) return ErrorPanel.Key.PAGE_UP;
        if (k == InputConstants.KEY_PAGEDOWN) return ErrorPanel.Key.PAGE_DOWN;
        if (k == InputConstants.KEY_HOME) return ErrorPanel.Key.HOME;
        if (k == InputConstants.KEY_END) return ErrorPanel.Key.END;
        return ErrorPanel.Key.OTHER;
    }

    /** 다시 읽기/열기에 실패한 XML. */
    public static UiDiagnostic parseError(UiParseException e) { return e.diagnostic(); }

    /**
     * 화면을 열지 못했다({@code /uiux open}, 서버 UI): 로그에 남기고, 개발 모드면 오류 화면을, 아니면 채팅 안내를 띄운다.
     *
     * @param source  오류 화면 머리에 보일 출처
     * @param chatMsg 개발 모드가 아닐 때 채팅에 보낼 글(지금까지와 같은 문구)
     */
    public static void openFailed(Minecraft mc, String source, UiDiagnostic d, String chatMsg) {
        DiagnosticsHub.report(source, d, System.currentTimeMillis());
        if (!enabled()) {
            UiOpener.say(mc, chatMsg);
            return;
        }
        LOG.warn("[better-uiux] {}: {}", source, d.describe());
        mc.gui.setScreen(new UiErrorScreen(mc.gui.screen(), java.util.List.of(new ErrorPanel.Item(source, d, 1))));
    }
}
