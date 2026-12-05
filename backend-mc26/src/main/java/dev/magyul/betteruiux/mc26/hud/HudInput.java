package dev.magyul.betteruiux.mc26.hud;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import dev.magyul.betteruiux.core.doc.UiDocument;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.resources.Identifier;

/**
 * HUD 마우스 키(기본 왼쪽 Alt, 조작 설정 &gt; 키 설정에서 바꿀 수 있다)를 누르고 있는 동안 HUD 문서가 <b>마우스</b> 입력을 받게 한다.
 * 키보드는 키를 누르고 있어도 HUD 문서로 가지 않는다(게임이 그대로 받는다).
 *
 * <p>켜지는 조건: 화면이 없고(오버레이도 없다), 플레이어가 있고, 창이 활성이고, HUD 를 숨기지 않았고(F1), 불러온 HUD 문서가 있고,
 * 키를 누르고 있다. 키 상태는 {@link KeyMapping#isDown()} 과 실제 키 상태를 함께 본다: {@code isDown} 은 화면이 없을 때만
 * 키보드 처리기가 고치고, Alt+Tab 으로 창을 떠나면 눌린 채로 남을 수 있다.
 *
 * <p>켜지면 마우스를 풀어 커서를 보이고, 꺼지면 HUD 에서 누르던 버튼을 아무것도 없는 곳에서 뗀 것으로 끝내고(클릭이 되지 않는다)
 * 열린 드롭다운·popover 를 닫고 포커스를 푼 뒤({@link UiDocument#dismissTransient}) 화면이 없을 때만 마우스를 다시 잡는다.
 * 창이 비활성이라 잡지 못했으면(Alt+Tab) 창이 돌아왔을 때 잡는다. 켜져 있는 동안 마우스 버튼 누르기와 휠은 어느 문서도 소비하지 않아도
 * 게임에 가지 않는다(공격·사용·핫바 휠이 없고, 바닐라의 "화면 없을 때 누르면 마우스를 잡는다" 도 없다). 문서는 위(나중에 그린 것)부터 받고,
 * 처음 소비한 문서에서 멈춘다. 사용자 입력({@link UiDocument#hasRecentUserInput})은 그 누름을 받은 문서만 친다
 * ({@link UiDocument#mousePressedLayered}): 지나간 문서의 스크립트는 활성화되지 않는다. 떼기는 그 누름을 받은 문서들에게 간다.
 *
 * <p>로더는 키를 등록하고({@link #keyMapping(KeyMapping.Category)}), 틱마다 {@link #tick} 을 부르고, 마우스 버튼·휠을 {@link #onButton}
 * ·{@link #onScroll} 로 넘긴다(둘 다 바닐라 처리의 처음에서: 휠은 핫바 휠 값을 모으기 전이어야 한 칸보다 작은 값도 온다). 끌기와 마우스 위치(hover)는 {@link HudManager#render} 가 {@link #frame} 으로 처리한다.
 * 렌더 스레드에서만.
 */
public final class HudInput {
    /** 조작 설정의 분류 id(번역 키 {@code key.category.better_uiux.main}). */
    public static final Identifier CATEGORY_ID = Identifier.fromNamespaceAndPath("better_uiux", "main");
    /** 키 이름(번역 키이자 options.txt 의 {@code key_<이름>}). */
    public static final String KEY_NAME = "key.better_uiux.hud_mouse";
    /** 꺼질 때 누르던 버튼을 떼는 자리: 어떤 요소에도 맞지 않는 곳이라 click 이 생기지 않는다(위젯의 끌기만 끝난다). */
    private static final int NOWHERE = -100_000;

    private static KeyMapping key;
    private static boolean active;
    /** 꺼질 때 창이 비활성이라(Alt+Tab) 마우스를 다시 잡지 못했다: 창이 돌아오면 잡는다. 화면이 열리면 버린다(닫힐 때 게임이 잡는다). */
    private static boolean regrabPending;
    /** 버튼(DOM 번호: 0=좌, 1=가운데, 2=우)마다 그 누름을 받은 문서들(위부터). */
    private static final Map<Integer, List<UiDocument>> PRESSED = new LinkedHashMap<>();
    private static int lastX = Integer.MIN_VALUE, lastY = Integer.MIN_VALUE;

    private HudInput() {}

    /** HUD 마우스 키를 만든다(처음 한 번, 이후에는 같은 것). 로더가 자기 API 로 등록한다. */
    public static KeyMapping keyMapping(KeyMapping.Category category) {
        if (key == null) key = new KeyMapping(KEY_NAME, InputConstants.Type.KEYBOARD, InputConstants.KEY_LALT, category);
        return key;
    }

    /** 등록한 HUD 마우스 키(아직 없으면 null). */
    public static KeyMapping keyMapping() { return key; }

    /** 지금 HUD 문서가 마우스를 받는가. */
    public static boolean active() { return active; }

    /** 로더의 클라이언트 틱에서 부른다: 조건이 바뀌었으면 켜거나 끈다. */
    public static void tick(Minecraft mc) { update(mc); }

    /**
     * 마우스 버튼(바닐라 {@code MouseHandler.onButton} 의 처음). 화면 처리·키 상태·마우스 잡기보다 먼저 불러야 한다.
     *
     * @return true 면 HUD 가 가져갔으니 게임은 처리하지 않는다.
     */
    public static boolean onButton(long handle, MouseButtonInfo info, int action) {
        Minecraft mc = Minecraft.getInstance();
        if (handle == 0L || handle != mc.getWindow().handle()) return false;
        return onButton(info, action);
    }

    /** {@link #onButton(long, MouseButtonInfo, int)} 의 창 확인 없는 판(창을 알려 주지 않는 로더 이벤트용). */
    public static boolean onButton(MouseButtonInfo info, int action) {
        Minecraft mc = Minecraft.getInstance();
        if (key == null || isBoundMouseButton(info.button())) return false;   // 키 자체가 마우스 버튼이면 그 버튼은 게임이 처리해야 키 상태가 맞다
        boolean justActivated = update(mc);
        int button = info.button() - InputConstants.MOUSE_BUTTON_LEFT;
        if (action != InputConstants.PRESS) {
            List<UiDocument> docs = PRESSED.remove(button);
            if (docs == null) return false;                                    // HUD 가 받지 않은 누름의 떼기는 게임으로(바닐라가 키 상태를 푼다)
            int x = cursorX(mc), y = cursorY(mc);
            for (UiDocument d : docs) d.mouseReleased(x, y, button);
            return true;
        }
        if (justActivated) return true;                                        // 방금 켜졌다: 커서가 가운데로 옮겨졌으니 이 누름은 버린다
        if (!active) return false;
        List<UiDocument> old = PRESSED.remove(button);                         // 떼기를 못 받은 누름(드물다)은 먼저 끝낸다
        if (old != null) for (UiDocument d : old) d.mouseReleased(NOWHERE, NOWHERE, button);
        int x = cursorX(mc), y = cursorY(mc);
        List<UiDocument> docs = HudManager.documents();
        List<UiDocument> got = new ArrayList<>();
        for (int i = docs.size() - 1; i >= 0; i--) {                           // 나중에 그린 문서가 위에 있다
            UiDocument d = docs.get(i);
            got.add(d);
            d.setModifiers(info.hasShiftDown(), info.hasControlDown(), info.hasAltDown(), false);
            boolean target = d.pressTargetAt(x, y, button);              // 뿌리 아래의 상호작용 요소(컨테이너 호스트와 같은 기준, code-issues 8.14-4)
            // 받은 문서만 사용자 입력으로 친다. 뿌리·빈 곳에서 받은 누름(뿌리 리스너)은 아래 문서도 받는다: 화면을 덮는 HUD 가 아래 HUD 의 버튼을 가리지 않게
            if (d.mousePressedLayered(x, y, button) && target) break;
        }
        PRESSED.put(button, got);
        return true;                                                           // 아무 문서도 소비하지 않아도 게임(공격·사용·마우스 잡기)으로 보내지 않는다
    }

    /**
     * 마우스 휠(바닐라 {@code MouseHandler.onScroll} 의 처음, 창 단위 값).
     *
     * @return true 면 HUD 가 가져갔다(핫바가 돌지 않는다).
     */
    public static boolean onScroll(long handle, double xOffset, double yOffset) {
        Minecraft mc = Minecraft.getInstance();
        if (handle == 0L || handle != mc.getWindow().handle()) return false;
        boolean discrete = mc.options.discreteMouseScroll().get();
        double sensitivity = mc.options.mouseWheelSensitivity().get();
        return scrolled((discrete ? Math.signum(yOffset) : yOffset) * sensitivity);
    }

    /** 휠(이미 감도를 곱한 세로 값, 양수=위로). @return true 면 HUD 가 가져갔다. */
    private static boolean scrolled(double amount) {
        Minecraft mc = Minecraft.getInstance();
        if (key == null) return false;
        if (update(mc)) return true;
        if (!active) return false;
        if (amount == 0) return true;
        int x = cursorX(mc), y = cursorY(mc);
        List<UiDocument> docs = HudManager.documents();
        for (int i = docs.size() - 1; i >= 0; i--) if (docs.get(i).mouseScrolledLayered(x, y, amount)) break;   // 바쁜 문서도 가늠해 넘긴다
        return true;
    }

    /**
     * {@link HudManager#render} 가 그리기 전에 부른다: 누르고 끄는 중이면 움직임을 끌기로 넘긴다.
     *
     * @return 문서에 넘길 마우스 위치(GUI 배율 좌표), 켜져 있지 않으면 null(hover 없음).
     */
    static int[] frame(Minecraft mc) {
        if (!active || !wanted(mc)) return null;                               // 끄기(마우스 다시 잡기)는 틱이나 입력에서 한다
        int x = cursorX(mc), y = cursorY(mc);
        if (!PRESSED.isEmpty() && (x != lastX || y != lastY)) {
            Set<UiDocument> seen = Collections.newSetFromMap(new IdentityHashMap<>());
            for (List<UiDocument> docs : PRESSED.values()) for (UiDocument d : docs) if (seen.add(d)) d.mouseDragged(x, y);
        }
        lastX = x;
        lastY = y;
        return new int[] {x, y};
    }

    /** 조건을 다시 보고 켜거나 끈다. @return 이번에 켜졌으면 true. */
    private static boolean update(Minecraft mc) {
        boolean want = wanted(mc);
        if (want == active) {
            if (active && mc.mouseHandler.isMouseGrabbed()) mc.mouseHandler.releaseMouse();   // 켜진 동안 누군가 다시 잡았다
            else if (!active && regrabPending) regrab(mc);                                    // Alt+Tab 에서 돌아왔다
            return false;
        }
        active = want;
        if (want) {
            regrabPending = false;
            mc.mouseHandler.releaseMouse();
            lastX = cursorX(mc);
            lastY = cursorY(mc);
            return true;
        }
        for (Map.Entry<Integer, List<UiDocument>> e : PRESSED.entrySet()) {
            for (UiDocument d : e.getValue()) d.mouseReleased(NOWHERE, NOWHERE, e.getKey());
        }
        PRESSED.clear();
        for (UiDocument d : HudManager.documents()) d.dismissTransient();       // 키 없이는 닫을 수도, 글자를 칠 수도 없다
        regrabPending = true;
        regrab(mc);
        return false;
    }

    /**
     * 꺼진 뒤 마우스를 다시 잡는다. 화면이 열려 있으면(HUD 스크립트가 연 화면 등) 잡지 않고 빚도 버린다: grabMouse 는 화면을 닫고,
     * 화면이 닫힐 때 게임이 잡는다. 창이 비활성이거나 오버레이가 있거나 플레이어가 없으면 다음 틱으로 미룬다.
     */
    private static void regrab(Minecraft mc) {
        if (mc.gui.screen() != null) {
            regrabPending = false;
            return;
        }
        if (!mc.isWindowActive() || mc.gui.overlay() != null || mc.player == null) return;
        regrabPending = false;
        mc.mouseHandler.grabMouse();
    }

    private static boolean wanted(Minecraft mc) {
        if (key == null || mc.gui.screen() != null || mc.gui.overlay() != null || mc.player == null) return false;
        if (!mc.isWindowActive() || mc.gui.hud.isHidden() || !HudManager.hasDocuments()) return false;
        return keyDown();
    }

    /** 키를 누르고 있는가: {@code isDown} 과(키보드 키면) 실제 키 상태가 둘 다 눌림이어야 한다. */
    private static boolean keyDown() {
        if (!key.isDown()) return false;
        InputConstants.Key k = boundKey();
        if (k.getType() != InputConstants.Type.KEYBOARD || k.getValue() < 0) return true;
        try {
            return InputConstants.isKeyDown(k.getValue());
        } catch (IndexOutOfBoundsException e) {
            return true;
        }
    }

    private static InputConstants.Key boundKey() {
        try {
            return InputConstants.getKey(key.saveString());
        } catch (IllegalArgumentException e) {
            return InputConstants.UNKNOWN;
        }
    }

    private static boolean isBoundMouseButton(int button) {
        InputConstants.Key k = boundKey();
        return k.getType() == InputConstants.Type.MOUSE && k.getValue() == button;
    }

    private static int cursorX(Minecraft mc) {
        Window w = mc.getWindow();
        return (int) mc.mouseHandler.getScaledXPos(w);
    }

    private static int cursorY(Minecraft mc) {
        Window w = mc.getWindow();
        return (int) mc.mouseHandler.getScaledYPos(w);
    }
}
