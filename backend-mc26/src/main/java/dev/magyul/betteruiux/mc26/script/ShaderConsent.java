package dev.magyul.betteruiux.mc26.script;

import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiDocumentLoader;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.core.doc.source.UiLocation;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.sync.ScriptConsent;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.render.McTextMetrics;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import dev.magyul.betteruiux.mc26.sync.ClientSync;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;

/**
 * 서버 셰이더 동의(docs/shader-plan.md S4): 서버가 보낸 셰이더 중 끝남을 증명하지 못한 반복(상한으로만 멈춤)이 있는 것은 사용자가 그 서버를
 * 허용해야 그린다. 그런 셰이더를 처음 그리려 할 때 한 번 묻고(접속 직후, 셰이더를 쓰기 전), 답이 오기 전에는 그리지 않는다. 기본은 거절,
 * 선택은 서버마다 {@code server-shader-consent.toml} 에 기억한다. 스크립트 동의와 달리 서버에 답하지 않는다: 셰이더는 클라이언트에서만 돈다.
 * 프로토콜을 바꾸지 않으므로 이전 판 클라이언트·서버와도 그대로 접속된다.
 */
public final class ShaderConsent {
    private ShaderConsent() {}

    private static final Logger LOG = LoggerFactory.getLogger("better_uiux");
    public static final String SCREEN_ID = "better_uiux:consent/shaders";

    private static Path baseDir;
    /** 이번 접속의 결정(null = 아직). */
    private static Boolean session;
    private static boolean asking;
    private static Screen previous;
    private static UiDocument doc;
    private static String key;

    public static void init(Path configBaseDir) { baseDir = configBaseDir; }

    static ScriptConsent.Store store() { return new ScriptConsent.Store(baseDir.resolve("server-shader-consent.toml")); }

    /** 접속이 끝났다: 이번 접속의 결정을 잊는다. */
    public static void reset() {
        session = null;
        asking = false;
    }

    /** {@link #allowed(boolean)}, 필요하면 물어 본다. */
    public static boolean allowed() { return allowed(true); }

    /**
     * 이 서버의 증명 못 한 반복이 있는 셰이더를 그려도 되는가. 정하지 않았으면 (한 번) 물어 보고 지금은 false.
     *
     * @param ask 물어 봐도 되는가. 월드에 놓인 UI(F13d) 때문에는 묻지 않는다: 걷다가 갑자기 창이 열리면 안 된다
     */
    public static boolean allowed(boolean ask) {
        if (session != null) return session;
        Minecraft mc = Minecraft.getInstance();
        if (mc.isLocalServer() || baseDir == null) return true;               // 서버 셰이더는 원격 서버에서만 온다
        var server = mc.getCurrentServer();
        key = server == null || server.ip == null || server.ip.isBlank() ? null : ClientSync.sanitize(server.ip);
        Boolean remembered = key == null ? null : store().get(key);
        if (remembered != null) {
            session = remembered;
            return remembered;
        }
        if (ask && !asking) {
            asking = true;
            mc.execute(() -> open(mc, server == null ? null : server.name, server == null ? null : server.ip));   // 그리는 중에는 화면을 바꾸지 않는다
        }
        return false;
    }

    private static void open(Minecraft mc, String serverName, String serverAddress) {
        McTextMetrics metrics = new McTextMetrics(mc.font);
        UiLocation loc;
        try {
            loc = dev.magyul.betteruiux.core.doc.source.UiPacks.locate(SCREEN_ID);
            if (loc == null) throw new IOException("UI " + SCREEN_ID + " not found");
            doc = UiDocumentLoader.load(loc, metrics);
        } catch (IOException | dev.magyul.betteruiux.core.xml.UiParseException e) {
            LOG.warn("[better-uiux] cannot open the server shader consent prompt; not drawing those shaders: {}", e.toString());
            session = false;
            return;
        }
        String server = serverAddress == null ? "" : serverName == null || serverName.isBlank() || serverName.equals(serverAddress)
                ? serverAddress : serverName + " (" + serverAddress + ")";
        UiElement label = doc.query("#server");
        if (label != null) {
            label.setText(server);
            label.setVisible(!server.isEmpty());
        }
        UiApi.fireOpened(SCREEN_ID, doc);
        UiScreen screen = new UiScreen(Component.literal(I18n.tr("better_uiux.shader.consent.title")), SCREEN_ID, loc, baseDir, metrics, doc, null,
                UiScreen.Options.fixed());
        screen.setCloseOverride(() -> answer(false));                      // Esc: 거절과 같다
        previous = mc.gui.screen();
        mc.gui.setScreen(screen);
    }

    /** 창의 허용/거절. */
    public static void answer(boolean allow) {
        Minecraft mc = Minecraft.getInstance();
        session = allow;
        UiElement remember = doc == null ? null : doc.query("#remember");
        boolean keep = remember != null && dev.magyul.betteruiux.core.xml.UiNode.flagValue(remember.attr("checked"));
        if (keep && key != null) {
            try {
                store().put(key, allow);
            } catch (IOException e) {
                LOG.warn("[better-uiux] could not save the server shader consent: {}", e.toString());
            }
        }
        if (mc.gui.screen() instanceof UiScreen s && s.uiId().equals(SCREEN_ID)) mc.gui.setScreen(previous);
        previous = null;
        doc = null;
        LOG.info("[better-uiux] server shader consent: {}{}", allow ? "allowed" : "refused", keep && key != null ? " (remembered: " + key + ")" : "");
    }

    /** {@code /uiux consent reset}: 셰이더 동의도 지운다. @return 지웠으면 true */
    static boolean clear(String server) throws IOException {
        if (baseDir == null) return false;
        if (server == null) {
            store().clear();
            return true;
        }
        return store().remove(server);
    }
}
