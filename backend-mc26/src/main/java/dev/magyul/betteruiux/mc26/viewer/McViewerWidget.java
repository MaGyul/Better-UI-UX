package dev.magyul.betteruiux.mc26.viewer;


import dev.magyul.betteruiux.mc26.render.McGfx;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.api.UiGfx;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.core.doc.UiWidget;
import dev.magyul.betteruiux.core.mcv.McvCamera;
import dev.magyul.betteruiux.core.mcv.McvHost;
import dev.magyul.betteruiux.core.mcv.McvView;
import dev.magyul.betteruiux.core.mcv.McvViewer;
import dev.magyul.betteruiux.core.mcv.McvWorld;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * {@code <mc-viewer id="view"/>}: 스크립트가 만든 가상 마인크래프트 월드를 보여 준다.
 *
 * <p><b>연결</b>: 스크립트가 {@code world.attach('#view')}(또는 {@code mcv.createWorld(x, y, z, '#view')})로 요소 id 가 같은 뷰어에 월드를 붙인다.
 * 문서에 attach 가 하나도 없으면 가장 먼저 만든 월드를 보여 준다(간단한 문서용). 뷰어마다 <b>자기 카메라</b>를 가져서, 같은 월드를 뷰어 여러 개가
 * 다른 각도로 동시에 볼 수 있다. id 가 없는 뷰어도 쓸 수 있지만 스크립트가 가리킬 수 없다.
 *
 * <p>마우스 드래그로 카메라를 돌리고, 휠로 확대/축소한다. {@code light="3d|flat|entity"} 로 조명 방식을 고른다(기본 3d). 그리기는 {@link McViewerPip}.
 *
 * <p>스크립트로 가는 신호(전역 함수가 있을 때만 불린다):
 * <ul>
 *   <li>{@code onTick(tick, world)} — 월드 틱마다</li>
 *   <li>{@code onBlockHover(e)} — 마우스 아래의 블록이 바뀔 때. 블록이 없으면 {@code e.block == null}</li>
 *   <li>{@code onBlockClick(e)} — 드래그 없이 눌렀다 뗐을 때. {@code e = {world, viewer, kind, x, y, z, face, block, id, button}}</li>
 *   <li>{@code onEntityHover(e)}, {@code onEntityClick(e)} — 엔티티 위에서. {@code e = {world, viewer, kind, entity, type, x, y, z, face, button}}, 없으면 {@code e.entity == null}.
 *       엔티티가 블록보다 가까우면 엔티티 이벤트가 오고 블록 이벤트는 "블록 없음"이다.</li>
 * </ul>
 * 이벤트의 {@code viewer} 는 뷰어 요소의 id(id 가 없으면 null)다.
 *
 * <p><b>포인터 이벤트</b>(브라우저의 PointerEvent 와 같은 이름·필드): {@code onPointerDown/Move/Up/Enter/Leave(e)}, {@code onWheel(e)}.
 * 누른 채 움직이면 뷰어 밖으로 나가도 move/up 이 계속 온다(포인터 캡처). 드래그로 카메라를 돌릴지는 카메라의 {@code setControls} 로 정한다.
 */
public final class McViewerWidget implements UiWidget {
    private static final int MAX_TICKS_PER_FRAME = 5, CLICK_SLOP = 4;
    private static final AtomicInteger ANONYMOUS = new AtomicInteger();

    private final UiElement el;
    private final String anonymousKey = "viewer-" + ANONYMOUS.incrementAndGet();
    private int lastX, lastY, pressX, pressY, pressButton;
    private boolean dragging, moved;
    private String hoverKey = "", hoverEntityKey = "";   // 직전에 알려 준 마우스 아래 블록/엔티티(같으면 다시 알리지 않는다)
    private int buttons;                                 // 눌린 버튼(브라우저와 같은 비트: 왼쪽 1, 오른쪽 2, 가운데 4)
    private boolean pointerInside, pressOnThing;         // 포인터가 뷰어 안에 있는지 / 누르기 시작한 곳에 블록·엔티티가 있었는지
    private int pointerX = Integer.MIN_VALUE, pointerY, dragX, dragY;   // 마지막으로 알린 위치 / 누른 동안의 최신 위치
    private String warned = "";                          // 마지막으로 문서에 알린 "연결 없음" 경고(같은 경고를 되풀이하지 않는다)

    public McViewerWidget(UiElement el) { this.el = el; }

    @Override public int intrinsicWidth() { return 160; }

    @Override public int intrinsicHeight() { return 120; }

    /** 이 위젯의 뷰어 id: 요소 id(올바른 것만), 아니면 위젯마다 따로 붙인 이름. */
    private String key() {
        String id = el.id();
        if (id != null) {
            try {
                return McvHost.viewerId(id);
            } catch (IllegalArgumentException ignored) {
                // id 에 쓸 수 없는 글자가 있으면 id 없는 뷰어로 취급한다
            }
        }
        return anonymousKey;
    }

    private boolean anonymous() { return key().equals(anonymousKey); }

    private McvHost host() { return McViewerRegistry.get(el.document()); }

    /** 지금 이 뷰어가 보여 줄 월드(연결이 없으면 null). */
    private McvWorld world() {
        McvHost host = host();
        return host == null ? null : host.resolveWorld(key());
    }

    private McvViewer viewer() {
        McvHost host = host();
        if (host == null) return null;
        try {
            return host.viewer(key());
        } catch (IllegalArgumentException e) {
            return null;                                 // 뷰어가 너무 많다
        }
    }

    @Override
    public void paint(UiGfx gfx, int x, int y, int w, int h, Frame frame) {
        McvWorld world = world();
        McvViewer viewer = world == null ? null : viewer();
        if (world == null || viewer == null || w <= 0 || h <= 0) {
            gfx.fillRect(x, y, w, h, 0x55000000);                       // 아직 월드가 없다(스크립트가 만들기 전)
            warnIfUnbound();
            return;
        }
        warned = "";
        viewer.show(world);                                             // 월드가 처음 보일 때 월드의 기본 카메라를 이어받는다
        McvCamera cam = viewer.camera();
        int[] va = world.viewArea();
        double dx = va == null ? world.sizeX() : va[3] - va[0] + 1;
        double dy = va == null ? world.sizeY() : va[4] - va[1] + 1;
        double dz = va == null ? world.sizeZ() : va[5] - va[2] + 1;
        double diag = Math.sqrt(dx * dx + dy * dy + dz * dz);          // 월드가 어느 각도에서도 들어오도록 대각선에 맞춘다
        float scale = (float) (Math.min(w, h) / diag) * cam.zoom();
        viewer.setViewport(new McvViewer.Viewport(x, y, w, h, scale));  // project/raycast 가 이 사각형을 기준으로 계산한다
        advanceTicks(world);
        updateHover(world, viewer, frame);
        updatePointer(world, viewer, frame);
        if (!(gfx.unwrapped() instanceof McGfx mc)) return;        // filter 가 걸린 가지에서는 색을 바꾸는 프록시가 온다
        McViewerRenderState.Perspective persp = null;
        if (cam.projection() == McvCamera.Projection.PERSPECTIVE) {
            double[] eye = McvView.eye(world, viewer);                  // 뷰포트(가로세로 비)를 정한 뒤에 계산한다
            persp = new McViewerRenderState.Perspective(cam.fov(), eye[0], eye[1], eye[2]);
        }
        double[] sun = cam.sun() != null ? cam.sun() : world.sun();    // 뷰어만의 태양이 있으면 그것, 없으면 월드의 태양
        double[] fill = cam.sun() != null ? cam.fillLight() : world.fillLight();
        mc.addPictureInPicture(new McViewerRenderState(world, cam.yaw(), cam.pitch(), el.attr("light"), persp, sun, fill, x, y, x + w, y + h, scale, null));
    }

    /** 문서에 attach 가 있는데 이 뷰어에는 연결된 월드가 없으면 한 번 알려 준다(id 를 잘못 썼을 때 빈 상자만 보이는 것을 막는다). */
    private void warnIfUnbound() {
        McvHost host = host();
        if (host == null || !host.hasBindings()) return;
        String msg = anonymous() ? I18n.tr("better_uiux.mcv.widget.no_id") : I18n.tr("better_uiux.mcv.widget.no_world", key());
        if (msg.equals(warned)) return;
        warned = msg;
        el.document().warn(msg);
    }

    /**
     * 이 위젯이 그려질 때마다 월드 시계를 돌린다(안 보이는 월드는 멈춘다). 진행된 틱마다 스크립트의 onTick 을 부른다.
     * 한 월드를 위젯 여러 개가 그려도 {@link McvWorld#advance} 가 시간 기준이라 두 번 진행되지 않는다.
     */
    private void advanceTicks(McvWorld world) {
        world.setCollisionShapes(McViewerCollision.INSTANCE);
        int n = world.advance(System.nanoTime(), MAX_TICKS_PER_FRAME);
        if (n == 0) return;
        McViewerRegistry.ScriptEvents events = McViewerRegistry.events(el.document());
        McvHost host = host();
        if (events == null || host == null) return;
        int handle = host.handleOf(world);
        long last = world.tickCount();
        for (int i = n - 1; i >= 0; i--) events.tick(handle, last - i);
    }

    // ---- 블록/엔티티 호버·클릭 ----

    /** 스크립트에 줄 이벤트. 블록 이벤트에서 엔티티를 맞힌 경우는 "블록 없음", 엔티티 이벤트에서 블록을 맞힌 경우는 "엔티티 없음"이다. */
    private Map<String, Object> event(McvWorld world, McvView.Hit hit, int button, boolean entityEvent) {
        McvHost host = host();
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("world", host == null ? -1 : host.handleOf(world));
        e.put("viewer", anonymous() ? null : key());
        boolean match = hit != null && hit.isEntity() == entityEvent;
        Map<String, Object> m = match ? McvHost.hitToMap(hit) : null;
        if (m != null) e.putAll(m);
        else e.put(entityEvent ? "entity" : "block", null);
        e.put("button", button);
        return e;
    }

    private static String key(McvView.Hit hit, boolean entityEvent) {
        if (hit == null || hit.isEntity() != entityEvent) return "";
        return entityEvent ? "e" + hit.entity().id() : hit.x() + "," + hit.y() + "," + hit.z() + "," + hit.face();
    }

    private void updateHover(McvWorld world, McvViewer viewer, Frame frame) {
        McViewerRegistry.ScriptEvents events = McViewerRegistry.events(el.document());
        if (events == null) return;
        McvView.Hit hit = frame.hovered() && !dragging ? McvView.raycast(world, viewer, frame.mouseX(), frame.mouseY()) : null;
        String blockKey = key(hit, false), entityKey = key(hit, true);
        if (!Objects.equals(blockKey, hoverKey)) {
            hoverKey = blockKey;
            events.call("onBlockHover", event(world, hit, -1, false));
        }
        if (!Objects.equals(entityKey, hoverEntityKey)) {
            hoverEntityKey = entityKey;
            events.call("onEntityHover", event(world, hit, -1, true));
        }
    }

    // ---- 포인터 이벤트 ----

    /** 위젯이 받는 버튼 번호는 이미 브라우저와 같다(0 왼쪽, 1 가운데, 2 오른쪽: {@code UiScreen} 이 게임 번호를 바꿔 준다). */
    private static int jsButton(int button) { return button; }

    /** {@code buttons} 비트(브라우저와 같다: 왼쪽 1, 오른쪽 2, 가운데 4). */
    private static int buttonBit(int button) { return button == 0 ? 1 : button == 1 ? 4 : button == 2 ? 2 : 0; }

    /**
     * 브라우저의 PointerEvent 와 같은 모양의 이벤트. 좌표는 GUI 좌표(uiml 요소와 같은 좌표계)이고 {@code offsetX/Y} 는 뷰어의 왼쪽 위 기준이다.
     * {@code hit} 은 그 점에 보이는 블록/엔티티({@code world.raycast} 결과와 같고 맞은 지점 {@code point} 가 더 있다), 없으면 null.
     */
    private Map<String, Object> pointer(String type, McvWorld world, McvViewer viewer, int x, int y, int button, double moveX, double moveY, boolean withHit) {
        McvHost host = host();
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        McvViewer.Viewport vp = viewer.viewport();
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("type", type);
        e.put("world", host == null ? -1 : host.handleOf(world));
        e.put("viewer", anonymous() ? null : key());
        e.put("pointerId", 1);
        e.put("pointerType", "mouse");
        e.put("isPrimary", true);
        e.put("button", button);
        e.put("buttons", buttons);
        e.put("clientX", x);
        e.put("clientY", y);
        e.put("offsetX", vp == null ? x : x - vp.x());
        e.put("offsetY", vp == null ? y : y - vp.y());
        e.put("movementX", moveX);
        e.put("movementY", moveY);
        e.put("shiftKey", mc.hasShiftDown());
        e.put("ctrlKey", mc.hasControlDown());
        e.put("altKey", mc.hasAltDown());
        Map<String, Object> hit = null;
        if (withHit) {
            McvView.Hit h = McvView.raycast(world, viewer, x, y);
            hit = McvHost.hitToMap(h);
            double[] r = h == null ? null : McvView.ray(world, viewer, x, y);
            if (hit != null && r != null) hit.put("point", java.util.List.of(r[0] + r[3] * h.t(), r[1] + r[4] * h.t(), r[2] + r[5] * h.t()));
        }
        e.put("hit", hit);
        return e;
    }

    /** 프레임마다: 들어옴/나감, 그리고 위치가 바뀌었으면 이동을 알린다(한 프레임에 한 번, 누른 동안은 뷰어 밖에서도). */
    private void updatePointer(McvWorld world, McvViewer viewer, Frame frame) {
        McViewerRegistry.ScriptEvents events = McViewerRegistry.events(el.document());
        if (events == null) return;
        boolean inside = frame.hovered();
        int x = buttons != 0 ? dragX : frame.mouseX(), y = buttons != 0 ? dragY : frame.mouseY();
        if (inside != pointerInside) {
            pointerInside = inside;
            if (inside) {
                pointerX = x;
                pointerY = y;
            }
            events.call(inside ? "onPointerEnter" : "onPointerLeave", pointer(inside ? "pointerenter" : "pointerleave", world, viewer, x, y, -1, 0, 0, inside));
        }
        if (!inside && buttons == 0) return;
        if (pointerX == Integer.MIN_VALUE) {
            pointerX = x;
            pointerY = y;
        }
        if (x == pointerX && y == pointerY) return;
        Map<String, Object> e = pointer("pointermove", world, viewer, x, y, -1, x - pointerX, y - pointerY, true);
        pointerX = x;
        pointerY = y;
        events.callLatest("onPointerMove", e, "movementX", "movementY");
    }

    // ---- 입력: 드래그로 돌리고 휠로 확대, 제자리에서 뗴면 클릭 ----

    @Override public boolean takesPress(UiElement element, int x, int y, int button) { return world() != null; }   // 월드가 있으면 어느 단추든 받는다

    @Override
    public boolean mousePressed(UiElement element, int x, int y, int button) {
        McvWorld w = world();
        if (w == null) return false;
        dragging = button == 0;
        moved = false;
        pressX = lastX = dragX = x;
        pressY = lastY = dragY = y;
        pressButton = button;
        buttons |= buttonBit(button);
        McvViewer v = viewer();
        McViewerRegistry.ScriptEvents events = McViewerRegistry.events(el.document());
        pressOnThing = v != null && McvView.raycast(w, v, x, y) != null;
        if (v != null && events != null) events.call("onPointerDown", pointer("pointerdown", w, v, x, y, jsButton(button), 0, 0, true));
        return true;
    }

    @Override
    public void mouseDragged(UiElement element, int x, int y) {
        McvViewer v = viewer();
        if (v == null || world() == null) return;
        dragX = x;                                           // 이동 이벤트는 다음 프레임에 모아서 보낸다(updatePointer)
        dragY = y;
        if (Math.abs(x - pressX) > CLICK_SLOP || Math.abs(y - pressY) > CLICK_SLOP) moved = true;
        if (!dragging || !moved) return;
        McvCamera c = v.camera();
        McvCamera.Controls controls = c.controls();
        if (controls == McvCamera.Controls.NONE || controls == McvCamera.Controls.BACKGROUND && pressOnThing) {
            lastX = x;                                       // 스크립트가 쓰는 드래그: 카메라는 돌리지 않는다
            lastY = y;
            return;
        }
        c.setYaw(c.yaw() + (x - lastX) * 0.6f);
        c.setPitch(c.pitch() + (y - lastY) * 0.6f);
        lastX = x;
        lastY = y;
    }

    @Override
    public void mouseReleased(UiElement element, int x, int y, int button) {
        dragging = false;
        buttons &= ~buttonBit(button);
        McvWorld w = world();
        McvViewer v = viewer();
        McViewerRegistry.ScriptEvents events = McViewerRegistry.events(el.document());
        if (w != null && v != null && events != null) events.call("onPointerUp", pointer("pointerup", w, v, x, y, jsButton(button), 0, 0, true));
        if (w == null || v == null || events == null || moved || button != pressButton) return;
        McvView.Hit hit = McvView.raycast(w, v, x, y);
        if (hit != null && hit.isEntity()) events.call("onEntityClick", event(w, hit, button, true));
        else events.call("onBlockClick", event(w, hit, button, false));
    }

    @Override
    public boolean mouseScrolled(UiElement element, int x, int y, double amount) {
        McvViewer v = viewer();
        McvWorld w = world();
        if (v == null || w == null) return false;
        McViewerRegistry.ScriptEvents events = McViewerRegistry.events(el.document());
        if (events != null) {                                // 브라우저와 같게: 아래로 굴리면 deltaY 가 양수(한 칸 = 100)
            Map<String, Object> e = pointer("wheel", w, v, x, y, -1, 0, 0, true);
            e.put("deltaX", 0.0);
            e.put("deltaY", -amount * 100.0);
            e.put("deltaMode", 0);
            events.callLatest("onWheel", e, "deltaY");
        }
        McvCamera c = v.camera();
        if (c.wheelZoom()) c.setZoom((float) (c.zoom() * Math.pow(1.1, amount)));
        return true;
    }
}
