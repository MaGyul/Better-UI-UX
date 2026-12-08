package dev.magyul.betteruiux.mc26.widget;


import dev.magyul.betteruiux.mc26.render.McGfx;
import dev.magyul.betteruiux.mc26.screen.UiHostScreen;
import dev.magyul.betteruiux.api.UiGfx;
import dev.magyul.betteruiux.core.doc.SlotMath;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.core.doc.UiWidget;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.layout.Affine;
import dev.magyul.betteruiux.core.layout.PlayerModelBox;
import dev.magyul.betteruiux.core.layout.SlotCells;
import dev.magyul.betteruiux.core.xml.UiNode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * 칸 위젯. 두 문맥에서 쓴다(screen-replace-plan 8.1·8.4).
 * <ul>
 *   <li>컨테이너 대체 화면({@code UiContainerScreen})에서 그 메뉴에 묶인 칸: 아이템·강조·툴팁·클릭은 바닐라가 옮긴 슬롯 좌표에서 처리하므로
 *       위젯은 자리와 슬롯 틀만 그린다(같은 픽셀에 두 번 그리지 않고, 바닐라 툴팁을 가로채지 않는다, 8.3).</li>
 *   <li>그 밖(팩 화면, 서버 화면, 메뉴 대체 화면, HUD)과 컨테이너 화면에서 메뉴에 없는 {@code numbering="inventory"} 칸: 위젯이 플레이어
 *       자신의 인벤토리({@code player.inventoryMenu})를 읽어 실제 스택(개수·내구도·쿨다운 장식), 빈 갑옷·방패 칸 아이콘, 바닐라 아이템 툴팁을
 *       그린다. 읽어서 그리기만 한다: 누름도 패킷도 없다(8.9). 플레이어가 없으면(타이틀 등) 틀만 그린다.</li>
 * </ul>
 * <ul>
 *   <li>{@code <item-slot slot="12"/>}: 칸 하나(18x18).</li>
 *   <li>{@code <item-grid from="9" count="27" columns="9"/>}: 연속한 칸들을 격자로(칸 18x18).</li>
 *   <li>{@code <player-model scale="30"/>}: 마우스를 따라 보는 플레이어 모델(바닐라 인벤토리의 그리기). 어느 문맥에서나 그린다(플레이어가 있을 때).
 *       마우스가 없으면(편집기, 오류 패널 아래, HUD 마우스 키를 떼어 둔 HUD) 정면을 본다. 조상의 이동·같은 비율 확대는 따르고 회전·기울임은 따르지 못해 그리지 않는다.</li>
 * </ul>
 * 번호는 기본이 메뉴 번호다(컨테이너 대체 화면은 그 메뉴, 그 밖은 늘 {@code player.inventoryMenu}: {@code player.containerMenu} 가 아니다).
 * {@code numbering="inventory"} 면 플레이어 {@code Inventory} 번호 0-40 이고, 같은 메뉴에서 {@code AbstractContainerMenu.findSlot} 으로 진짜 칸을
 * 찾는다(8.2). {@code frame="false"} 면 슬롯 틀을 그리지 않는다(배경 이미지에 틀이 있을 때).
 */
public final class ContainerWidgets {
    private ContainerWidgets() {}

    /** 이 위젯들의 팩토리. UiApi.init 이 다른 백엔드 태그와 함께 {@code UiWidgets.registerBuiltins} 로 한 번에 붙인다. */
    public static void addTo(java.util.Map<String, java.util.function.Function<UiElement, UiWidget>> factories) {
        factories.put("item-slot", SlotWidget::new);
        factories.put("item-grid", GridWidget::new);
        factories.put("player-model", PlayerModelWidget::new);
    }

    /** 바닐라 슬롯 모양의 틀(18x18): 회색 바탕, 왼쪽 위는 어둡게, 오른쪽 아래는 밝게. */
    static void frame(UiGfx g, int x, int y) {
        g.fillRect(x, y, 18, 18, 0xFF8B8B8B);
        g.fillRect(x, y, 17, 1, 0xFF373737);
        g.fillRect(x, y, 1, 17, 0xFF373737);
        g.fillRect(x + 1, y + 17, 17, 1, 0xFFFFFFFF);
        g.fillRect(x + 17, y + 1, 1, 17, 0xFFFFFFFF);
    }

    private static boolean framed(UiElement el) { return !"false".equalsIgnoreCase(String.valueOf(el.attr("frame")).trim()); }

    /**
     * 정수 속성. 값에 {@code {바인딩}}·식·{@code <for>} 별칭이 있으면 문서의 지금 값으로 푼다(screen-replace-plan 5.8, code-issues 8.3-13):
     * 전에는 원문을 그대로 읽어 {@code count="{n}"} 이 0, {@code slot="{i}"} 가 놓이지 않음이 됐다. 정수인 실수({@code 3.0}, 스크립트 숫자)도 받는다.
     * 없거나 숫자가 아니면 {@code def}. 문서 잠금은 재진입이라 레이아웃·그리기·슬롯 배치 안에서 불러도 된다.
     */
    public static int intAttr(UiElement el, String name, int def) {
        Integer v = intAttr(el, name);
        return v == null ? def : v;
    }

    /** {@link #intAttr(UiElement, String, int)} 와 같고, 없거나 숫자가 아니면 null. */
    private static Integer intAttr(UiElement el, String name) {
        String v = el.attr(name);
        if (v == null) return null;
        if (v.indexOf('{') >= 0 && el.document() != null) v = el.document().resolveText(v);
        String t = v.trim();
        try {
            return Integer.parseInt(t);
        } catch (NumberFormatException e) {
            try {
                double d = Double.parseDouble(t);
                return d == Math.rint(d) ? Integer.valueOf((int) d) : null;   // (int) 는 int 범위로 포화한다. NaN 은 null
            } catch (NumberFormatException e2) {
                return null;
            }
        }
    }

    /**
     * {@code <item-slot>} 상자({@code start} 에서 길이 {@code size}) 가운데에 놓는 칸 틀(18)의 시작. 아이템(16)은 늘 이것 + 1 이다.
     * 틀(위젯)과 놓인 슬롯(컨테이너 화면)이 함께 쓴다. 셈은 코어의 {@link dev.magyul.betteruiux.core.layout.SlotBox}(JUnit 으로 확인한다):
     * 바닥 나눗셈이라 상자가 18 보다 작아도 둘이 어긋나지 않는다(screen-replace-plan 5.15, code-issues 8.5-43).
     */
    public static int slotFrameStart(int start, int size) { return dev.magyul.betteruiux.core.layout.SlotBox.frameStart(start, size); }

    // ---- 칸 해석기 ----

    /**
     * 컨테이너 대체 화면의 문서 → 그 화면의 메뉴. {@code UiContainerScreen} 이 문서를 붙일 때(다시 불러온 새 문서도) 적는다. 이 표에 없는 문서
     * (팩 화면, 서버 화면, 메뉴 대체 화면, HUD, 열린 바닐라 상자 위의 자식 화면)는 늘 {@code player.inventoryMenu} 를 읽는다(screen-replace-plan 8.2-6).
     * 문서는 약하게 잡는다.
     */
    private static final java.util.Map<UiDocument, AbstractContainerMenu> CONTAINER_DOCS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** {@code UiContainerScreen} 이 부른다: 이 문서의 칸 번호는 {@code menu} 의 번호다. */
    public static void containerDocument(UiDocument doc, AbstractContainerMenu menu) {
        if (doc != null && menu != null) CONTAINER_DOCS.put(doc, menu);
    }

    /** 칸 하나의 해석: 읽을 메뉴와 그 메뉴 번호(없으면 메뉴 null, 번호 -1), 바닐라가 그리는 칸인가(컨테이너 대체 화면의 메뉴에 묶인 칸). */
    public record Target(AbstractContainerMenu menu, int index, boolean vanilla) {
        static final Target NONE = new Target(null, -1, false);

        public boolean found() { return menu != null && index >= 0 && index < menu.slots.size(); }

        public Slot slot() { return found() ? menu.getSlot(index) : null; }
    }

    /**
     * 요소 하나의 칸 문맥(칸 해석기, screen-replace-plan 5.0·8.2·8.3): 칸 셈({@link SlotCells}), 번호 체계, 컨테이너 대체 화면의 메뉴(그 밖이면 null).
     * 위젯(그리기·툴팁)과 컨테이너 화면(슬롯 배치)이 같은 해석을 써서 틀과 놓인 슬롯이 다른 칸을 가리킬 수 없다. 값은 만들 때 한 번 푼다.
     */
    public static final class Cells {
        private final SlotCells cells;
        private final boolean inventory;
        private final AbstractContainerMenu container;
        private final LocalPlayer player;
        /** {@code items} 로 채우는 칸이면 그 목록(아니면 null). */
        private final java.util.List<?> data;

        private Cells(SlotCells cells, boolean inventory, AbstractContainerMenu container, LocalPlayer player) {
            this(cells, inventory, container, player, null);
        }

        private Cells(SlotCells cells, boolean inventory, AbstractContainerMenu container, LocalPlayer player, java.util.List<?> data) {
            this.cells = cells;
            this.inventory = inventory;
            this.container = container;
            this.player = player;
            this.data = data;
        }

        /** {@code items} 로 채우는 칸인가. */
        public boolean data() { return data != null; }

        /** 데이터 칸 {@code k} 의 목록 원소(범위 밖·빈 칸이면 null). */
        public Object dataItem(int k) {
            if (data == null || !cells.has(k)) return null;
            long n = cells.number(k);
            return n >= 0 && n < data.size() ? data.get((int) n) : null;
        }

        public SlotCells cells() { return cells; }

        /** {@code numbering="inventory"}(플레이어 {@code Inventory} 번호) 인가. */
        public boolean inventory() { return inventory; }

        /**
         * 커서에 아이템을 들고 있는가. 바닐라 {@code AbstractContainerScreen} 은 그동안 슬롯 툴팁을 감춘다. 컨테이너 대체 화면은 그 메뉴,
         * 그 밖(팩 화면의 interactive 칸으로 집은 아이템)은 열린 메뉴가 인벤토리 메뉴일 때 그 커서.
         */
        boolean carrying() {
            if (container != null) return !container.getCarried().isEmpty();
            return player != null && player.containerMenu == player.inventoryMenu && !player.inventoryMenu.getCarried().isEmpty();
        }

        /**
         * 칸 {@code k} 의 해석.
         * <ul>
         *   <li>메뉴 번호: 컨테이너 화면이면 그 메뉴의 칸(바닐라가 그린다), 그 밖이면 {@code player.inventoryMenu} 의 칸(위젯이 그린다). 메뉴 밖이면 없음.</li>
         *   <li>{@code numbering="inventory"}: 0-40 만 받는다. 컨테이너 화면의 메뉴에서 {@code findSlot} 으로 찾으면 그 칸(바닐라), 못 찾으면
         *       (상자·화로의 갑옷·왼손, 플레이어 칸이 {@code Inventory} 가 아닌 모드 메뉴) {@code player.inventoryMenu} 의 그 칸을 위젯이 표시만 한다.</li>
         * </ul>
         * 스택은 그릴 때마다 읽는다: {@code LocalPlayer} 는 리스폰·차원 이동 때 새 객체라 붙잡아 두지 않는다(만든 프레임에만 쓴다).
         */
        public Target target(int k) {
            if (data != null || !cells.has(k)) return Target.NONE;
            long n = cells.number(k);
            if (!inventory) {
                AbstractContainerMenu m = container != null ? container : player == null ? null : player.inventoryMenu;
                return m != null && n >= 0 && n < m.slots.size() ? new Target(m, (int) n, container != null) : Target.NONE;
            }
            if (player == null || n < 0 || n >= SlotCells.INVENTORY_SLOTS) return Target.NONE;
            Inventory inv = player.getInventory();
            if (container != null) {
                java.util.OptionalInt in = container.findSlot(inv, (int) n);
                if (in.isPresent()) return new Target(container, in.getAsInt(), true);
            }
            java.util.OptionalInt own = player.inventoryMenu.findSlot(inv, (int) n);
            return own.isPresent() ? new Target(player.inventoryMenu, own.getAsInt(), false) : Target.NONE;
        }

        /**
         * 번호 진단(요소·종류마다 한 번, screen-replace-plan 8.2 빠진 경우 1-3): 번호 없는 {@code <item-slot>}(아직 풀리지 않은 바인딩은 빼고),
         * 0-40 밖의 플레이어 인벤토리 번호, 컨테이너 대체 밖의 메뉴 밖 번호, 플레이어 칸이 하나도 없는 메뉴의 {@code numbering="inventory"}.
         * 컨테이너 화면의 메뉴 번호 칸은 슬롯 배치가 알린다(5.16). 격자는 번호 체계의 끝을 넘는 번호만 알린다: 음수 {@code from} 은 칸을 미는
         * 문서화된 쓰임이다(5.7).
         */
        void diagnose(UiElement el) {
            if (data != null) return;                                       // 데이터 칸은 번호 체계가 없다
            boolean slot = "item-slot".equals(el.tag());
            if (!cells.numbered()) {
                String raw = el.attr("slot");
                if (raw == null || raw.indexOf('{') < 0) warnOnce(el, "missing", () -> I18n.tr("better_uiux.doc.slot_missing", raw == null ? "" : raw));
                return;
            }
            if (cells.count() <= 0) return;
            int size = inventory ? SlotCells.INVENTORY_SLOTS : container != null ? -1 : inventoryMenuSize(player);
            if (size >= 0) {
                long first = cells.number(0), last = cells.number(cells.count() - 1);
                boolean outside = slot ? first < 0 || first >= size : last >= size;
                long n = slot ? first : Math.max(first, size);              // 알릴 번호: 칸 번호, 격자는 체계 끝을 넘는 첫 번호
                if (outside && inventory) warnOnce(el, "inventory", () -> I18n.tr("better_uiux.doc.slot_not_in_inventory", el.tag(), n));
                else if (outside) warnOnce(el, "menu", () -> I18n.tr("better_uiux.doc.slot_not_in_menu", el.tag(), n, size));
            }
            if (inventory && container != null && player != null && !hasInventorySlots(container, player.getInventory())) {
                warnOnce(el, "unmatched", () -> I18n.tr("better_uiux.doc.inventory_numbering_unmatched", el.tag()));
            }
        }
    }

    /** 컨테이너 대체 밖의 메뉴({@code player.inventoryMenu})의 칸 수. 플레이어가 없으면(타이틀) 바닐라 {@code InventoryMenu} 의 46. */
    private static int inventoryMenuSize(LocalPlayer player) { return player != null ? player.inventoryMenu.slots.size() : InventoryMenu.SHIELD_SLOT + 1; }

    /** 메뉴에 플레이어 {@code Inventory} 위의 칸이 하나라도 있는가. 없으면 {@code findSlot} 이 아무것도 찾지 못한다(NeoForge {@code InvWrapper} 위 칸 등). */
    private static boolean hasInventorySlots(AbstractContainerMenu menu, Inventory inv) {
        for (Slot s : menu.slots) if (s.container == inv) return true;
        return false;
    }

    /** 요소의 칸 문맥. 컨테이너 대체 화면의 문서면 그 메뉴, 아니면 플레이어 인벤토리 메뉴를 쓴다. */
    public static Cells cells(UiElement el) {
        UiDocument d = el.document();
        return cells(el, d == null ? null : CONTAINER_DOCS.get(d));
    }

    /**
     * 요소의 칸 문맥. {@code container} 는 컨테이너 대체 화면의 메뉴(그 밖이면 null). {@code <item-grid>} 의 {@code count} 는 번호 체계의 칸 수로
     * 자른다(code-issues 8.14-7): 메뉴 번호면 대상 메뉴의 크기(컨테이너 화면은 그 메뉴, 그 밖은 {@code inventoryMenu} 의 46), {@code numbering="inventory"}
     * 면 41. 자르면 요소마다 한 번 경고한다.
     */
    public static Cells cells(UiElement el, AbstractContainerMenu container) {
        if (dataBacked(el)) return dataCells(el);
        String numbering = el.attr("numbering");
        if (numbering != null && numbering.indexOf('{') >= 0 && el.document() != null) numbering = el.document().resolveText(numbering);
        boolean inventory = numbering != null && "inventory".equalsIgnoreCase(numbering.trim());
        LocalPlayer player = Minecraft.getInstance().player;
        SlotCells c;
        if ("item-slot".equals(el.tag())) {
            c = SlotCells.slot(intAttr(el, "slot"));
        } else {
            int limit = SlotCells.limit(inventory, container != null ? container.slots.size() : inventoryMenuSize(player));
            int from = intAttr(el, "from", 0), rawCount = intAttr(el, "count", 0), rawCols = intAttr(el, "columns", 9);
            c = SlotCells.grid(from, rawCount, rawCols, limit);
            if (SlotCells.clamped(rawCount, rawCols, limit)) {
                warnOnce(el, "clamped", () -> I18n.tr("better_uiux.widget.grid_clamped", rawCount, rawCols, limit, SlotCells.MAX_COLUMNS));
            }
        }
        return new Cells(c, inventory, container, player);
    }

    /** 요소(노드)·종류마다 한 번만 낸 경고. DOM 이 바뀌어 새 노드가 생기거나 다시 불러오면 다시 낸다. */
    private static final java.util.Map<UiNode, java.util.Set<String>> WARNED = new java.util.WeakHashMap<>();

    private static void warnOnce(UiElement el, String kind, java.util.function.Supplier<String> message) {
        if (el == null || el.document() == null) return;
        boolean first;
        synchronized (WARNED) { first = WARNED.computeIfAbsent(el.node(), n -> new java.util.HashSet<>()).add(kind); }
        if (first) el.document().warn(message.get());
    }

    // ---- 그리기(컨테이너 대체 밖, screen-replace-plan 8.3) ----

    /** 위젯이 칸 하나에 그린 것: 스택(빈 칸이면 빈 스택)과 빈 칸 아이콘(없으면 null). GameTest 가 읽는다. */
    public record Painted(ItemStack stack, Identifier icon) {}

    /** 요소마다 이번 프레임에 위젯이 칸마다 그린 것(바닐라가 그리는 칸·그리지 않은 칸은 null). GameTest 용({@link #painted}). */
    private static final java.util.Map<UiNode, Painted[]> PAINTED = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final java.util.concurrent.atomic.AtomicInteger TOOLTIPS = new java.util.concurrent.atomic.AtomicInteger();

    /** GameTest 용: 요소의 칸마다 마지막으로 위젯이 그린 것(바닐라가 그리는 칸·그리지 않은 칸은 null). 그린 적이 없으면 빈 배열. */
    public static Painted[] painted(UiElement el) {
        Painted[] p = el == null ? null : PAINTED.get(el.node());
        return p == null ? new Painted[0] : p.clone();
    }

    /** GameTest 용: 요소의 첫 칸에 마지막으로 그린 스택(그리지 않았으면 null). */
    public static ItemStack paintedStack(UiElement el) {
        Painted[] p = painted(el);
        return p.length == 0 || p[0] == null ? null : p[0].stack();
    }

    /** GameTest 용: 위젯이 바닐라 아이템 툴팁을 건 횟수. */
    public static int tooltipRequests() { return TOOLTIPS.get(); }

    /** 빈 칸에 그릴 바닐라 아이콘(갑옷·방패 자리). 바닐라와 같은 조건이다: 칸이 활성이고 아이콘이 있을 때만. */
    static Identifier emptyIcon(Slot s) { return s != null && s.isActive() ? s.getNoItemIcon() : null; }

    /**
     * 위젯이 바닐라 아이템 툴팁을 걸어도 되는가(screen-replace-plan 8.5). 모두 참이어야 한다.
     * <ul>
     *   <li>실제 마우스가 요소 위에 있다: 편집기는 선택한 요소에 호버를 강제하지만 마우스를 -1 로 넘긴다. 오류 패널 아래와
     *       HUD 마우스 키를 떼어 둔 HUD 도 -1 이다(키를 누른 HUD 는 실제 커서를 넘기지만 다음 조건이 막는다).</li>
     *   <li>요소가 맨 위 화면의 문서에 있다: HUD 문서는 화면과 같은 그리기 객체를 먼저 쓰므로, 걸면 화면의 툴팁을 빼앗거나 버려진다.</li>
     *   <li>열린 드롭다운이나 그 밖의 모달이 막지 않는다({@link UiDocument#overlayBlocks}).</li>
     *   <li>요소와 조상에 {@code tooltip} 속성이 없다: 작성자 글이 이기고 {@code tooltip=""} 는 바닐라 툴팁을 끈다(컨테이너 화면의 5.10 과 같다).</li>
     *   <li>컨테이너 대체 화면에서 커서에 든 아이템이 없다: 바닐라도 드는 동안 슬롯 툴팁을 감춘다. 메뉴에 없는 갑옷·왼손 칸만 위젯이 툴팁을 건다.</li>
     * </ul>
     */
    static boolean tooltipAllowed(UiElement el, UiWidget.Frame frame, Cells c) {
        if (frame.mouseX() < 0 || frame.mouseY() < 0 || !frame.hovered() || c.carrying()) return false;
        UiDocument d = el.document();
        if (d != null && d.slotCursor() != null) return false;               // 가상 커서에 든 동안(F11e): 바닐라처럼 칸 툴팁을 감춘다
        if (d == null || !(Minecraft.getInstance().gui.screen() instanceof UiHostScreen h) || h.document() != d) return false;
        if (d.overlayBlocks(el)) return false;
        for (UiNode n = el.node(); n != null; n = n.parent()) if (n.attr("tooltip") != null) return false;
        return true;
    }

    /**
     * 칸 하나를 그린다: 틀, 그리고 위젯이 그리는 칸이면 실제 스택과 장식(개수·내구도·쿨다운, NeoForge 의 아이템 장식도 그 안에서 돈다)이나
     * 빈 칸 아이콘. {@code McGfx.drawItem} 은 쓰지 않는다: id 로 새 스택을 만들어 컴포넌트를 잃고 개수 1 이면 장식을 그리지 않는다.
     * 바닐라가 그리는 칸(컨테이너 화면의 메뉴에 묶인 칸)은 틀만 그리고 null 이다.
     */
    private static Painted paintCell(UiGfx gfx, Target t, int fx, int fy, boolean framed, boolean tooltip, UiWidget.Frame frame) {
        return paintCell(gfx, t, fx, fy, framed, tooltip, false, frame);
    }

    private static final Identifier HIGHLIGHT_BACK = Identifier.withDefaultNamespace("container/slot_highlight_back");
    private static final Identifier HIGHLIGHT_FRONT = Identifier.withDefaultNamespace("container/slot_highlight_front");

    /** {@code highlight}: 누를 수 있는 칸 위의 마우스(바닐라 슬롯 강조 스프라이트, 뒤는 아이템 아래·앞은 위). */
    private static Painted paintCell(UiGfx gfx, Target t, int fx, int fy, boolean framed, boolean tooltip, boolean highlight, UiWidget.Frame frame) {
        return paintCell(gfx, t, fx, fy, framed, tooltip, highlight, false, frame);
    }

    /** {@code live}: 지금 누를 수 있는 칸(끄는 중이면 바닐라처럼 놓일 개수를 미리 보인다). */
    private static Painted paintCell(UiGfx gfx, Target t, int fx, int fy, boolean framed, boolean tooltip, boolean highlight, boolean live, UiWidget.Frame frame) {
        if (framed) frame(gfx, fx, fy);
        if (t.vanilla() || !(gfx.unwrapped() instanceof McGfx mc)) return null;
        Slot s = t.slot();
        if (s == null || !s.isActive()) return null;
        var g = mc.graphics();
        int ix = fx + 1, iy = fy + 1;
        LocalPlayer pl = Minecraft.getInstance().player;
        ItemStack preview = live && pl != null && t.menu() == pl.inventoryMenu ? INPUT.preview(INPUT.doc, t.index(), s) : null;
        if (highlight || preview != null) g.blitSprite(RenderPipelines.GUI_TEXTURED, HIGHLIGHT_BACK, ix - 4, iy - 4, 24, 24);
        ItemStack stack = preview != null ? preview : s.getItem();
        if (stack.isEmpty()) {
            Identifier icon = emptyIcon(s);
            if (icon != null) g.blitSprite(RenderPipelines.GUI_TEXTURED, icon, ix, iy, 16, 16);
            if (highlight) g.blitSprite(RenderPipelines.GUI_TEXTURED, HIGHLIGHT_FRONT, ix - 4, iy - 4, 24, 24);
            return new Painted(ItemStack.EMPTY, icon);
        }
        var font = Minecraft.getInstance().font;
        dev.magyul.betteruiux.mc26.render.ItemAlpha.run(gfx.opacity(), () -> {   // 페이드 중인 칸의 아이템도 같은 불투명도로(F10c)
            g.item(stack, ix, iy, t.index());
            g.itemDecorations(font, stack, ix, iy);
        });
        if (highlight) g.blitSprite(RenderPipelines.GUI_TEXTURED, HIGHLIGHT_FRONT, ix - 4, iy - 4, 24, 24);
        if (tooltip) {
            g.setTooltipForNextFrame(font, stack, frame.mouseX(), frame.mouseY());   // 툴팁 위치는 화면의 원래 마우스(툴팁은 화면 그리기 뒤에 그려진다)
            TOOLTIPS.incrementAndGet();
        }
        return new Painted(stack, null);
    }

    // ---- 스크립트·Java 가 채우는 칸(F10g-3, D32) ----

    /** {@code items} 속성이 있는가: 게임 메뉴가 아니라 문서의 목록으로 칸을 채운다. 컨테이너 화면의 슬롯 배치는 이 요소를 건너뛴다. */
    public static boolean dataBacked(UiElement el) {
        String v = el.attr("items");
        return v != null && !v.isBlank();
    }

    /** 데이터 칸 목록의 최대 길이(서버·스크립트가 큰 값으로 그리기를 멈추게 하지 못한다). */
    static final int MAX_DATA_CELLS = 1024;

    /**
     * {@code items} 의 값: {@code {shop.items}} 를 문서 값(스크립트 {@code document.data}, Java {@code doc.set}/바인딩)으로 푼다.
     * 목록이면 그대로, 하나(아이템 id 글자·맵·ItemStack)면 원소 하나짜리 목록, 없으면 빈 목록.
     */
    static java.util.List<?> dataList(UiElement el) {
        String raw = el.attr("items").trim();
        String expr = raw.startsWith("{") && raw.endsWith("}") ? raw.substring(1, raw.length() - 1) : raw;
        // 바인딩 식이 아니면(스크립트 지역 변수를 가리키려는 {script:x} 등) 빈 칸이 된다: 고치는 법과 함께 알린다. 실행 중 경고는 6초 뒤 사라지므로
        // 잘못된 값이 남아 있는 동안 계속 보고한다(같은 경고는 횟수만 는다)
        if (expr.contains(":") || dev.magyul.betteruiux.core.doc.BindExpr.tryParse(expr.trim()) == null) {
            UiDocument doc = el.document();
            if (doc != null) doc.warn(I18n.tr("better_uiux.widget.items_not_binding", raw));
        }
        UiDocument d = el.document();
        Object v = d == null ? null : d.evaluate(expr);
        if (v instanceof java.util.List<?> l) return l.size() > MAX_DATA_CELLS ? l.subList(0, MAX_DATA_CELLS) : l;
        if (v instanceof Object[] a) return java.util.Arrays.asList(a).subList(0, Math.min(a.length, MAX_DATA_CELLS));
        return v == null || "".equals(v) ? java.util.List.of() : java.util.List.of(v);
    }

    /** 데이터 칸: 격자는 {@code from}(목록의 시작 번호, 기본 0)부터 {@code count}(없으면 목록 끝까지) 칸, {@code item-slot} 은 {@code slot}(기본 0) 한 칸. */
    private static Cells dataCells(UiElement el) {
        java.util.List<?> list = dataList(el);
        SlotCells c;
        if ("item-slot".equals(el.tag())) {
            c = SlotCells.slot(intAttr(el, "slot", 0));
        } else {
            int from = Math.max(0, intAttr(el, "from", 0));
            int count = intAttr(el, "count", Math.max(0, list.size() - from));
            c = SlotCells.grid(from, count, intAttr(el, "columns", 9), MAX_DATA_CELLS);
        }
        return new Cells(c, false, null, Minecraft.getInstance().player, list);
    }

    /**
     * 목록 원소 → 스택. {@code null}·빈 글자는 빈 칸, 글자는 아이템 id(1개), {@code ItemStack} 은 그대로(복사), 맵은
     * {@code {id, count, name, enchanted, damage}}. 모르는 id 는 빈 칸(요소마다 한 번 경고).
     */
    public static ItemStack stackOf(UiElement el, Object v) {
        if (v == null) return ItemStack.EMPTY;
        if (v instanceof ItemStack s) return s.copy();
        String id;
        int count = 1;
        java.util.Map<?, ?> m = v instanceof java.util.Map<?, ?> mm ? mm : null;
        if (m != null) {
            id = m.get("id") == null ? "" : String.valueOf(m.get("id"));
            if (m.get("count") instanceof Number n) count = n.intValue();
        } else {
            id = String.valueOf(v);
        }
        if (id.isBlank()) return ItemStack.EMPTY;
        Identifier key = Identifier.tryParse(id.trim());
        var item = key == null ? java.util.Optional.<net.minecraft.world.item.Item>empty() : net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(key);
        if (item.isEmpty()) {
            warnOnce(el, "item:" + id, () -> I18n.tr("better_uiux.widget.unknown_item", id));
            return ItemStack.EMPTY;
        }
        ItemStack s = new ItemStack(item.get(), Math.clamp(count, 1, 99));
        if (m != null) {
            if (m.get("name") instanceof String name && !name.isEmpty()) s.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal(name));
            if (m.get("enchanted") instanceof Boolean b) s.set(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE, b);
            if (m.get("damage") instanceof Number dmg && s.isDamageableItem()) s.setDamageValue(Math.clamp(dmg.intValue(), 0, s.getMaxDamage()));
        }
        return s;
    }

    /** 데이터 칸 하나: 틀, 스택과 장식(개수·내구도), 마우스가 위면 바닐라 아이템 툴팁. 반투명은 F10c 처럼 칸의 불투명도. */
    private static Painted paintDataCell(UiGfx gfx, UiElement el, Object entry, int n, int fx, int fy, boolean framed, boolean tooltip, UiWidget.Frame frame) {
        if (framed) frame(gfx, fx, fy);
        if (!(gfx.unwrapped() instanceof McGfx mc)) return null;
        noteDataDrawn(el);
        ItemStack real = stackOf(el, entry);
        ItemStack pre = DATA.preview(el, n);   // 끄는 중(F12b): 나눈 뒤 개수를 미리 보인다
        ItemStack stack = pre != null ? pre : real;
        if (stack.isEmpty()) return new Painted(ItemStack.EMPTY, null);
        var g = mc.graphics();
        var font = Minecraft.getInstance().font;
        int ix = fx + 1, iy = fy + 1;
        dev.magyul.betteruiux.mc26.render.ItemAlpha.run(gfx.opacity(), () -> {
            g.item(stack, ix, iy);
            g.itemDecorations(font, stack, ix, iy);
        });
        if (tooltip) {
            g.setTooltipForNextFrame(font, stack, frame.mouseX(), frame.mouseY());
            TOOLTIPS.incrementAndGet();
        }
        return new Painted(stack, null);
    }

    /** 요소 좌표(변환을 거꾸로 적용한 값)의 칸(없으면 -1). {@code item-slot} 은 가운데 놓인 18x18 틀, 격자는 칸 사이·둘레를 받지 않는다. */
    private static int dataCellAt(UiElement el, int x, int y) {
        Cells c = cells(el);
        SlotCells sc = c.cells();
        if ("item-slot".equals(el.tag())) {
            int fx = slotFrameStart(el.x(), el.width()), fy = slotFrameStart(el.y(), el.height());
            return x >= fx && x < fx + 18 && y >= fy && y < fy + 18 ? 0 : -1;
        }
        return sc.cellAt(x - el.x(), y - el.y());
    }

    private static boolean dataPress(UiElement el, int x, int y, int button) {
        int k = dataCellAt(el, x, y);
        if (k < 0) return false;
        Cells c = cells(el);
        int n = (int) c.cells().number(k);
        UiDocument d = el.document();
        if (pickupAttr(el) && !d.modShift() && (button == 0 || button == 2)) {   // 끌어서 나누기·더블 클릭 모으기는 뗄 때 정한다(F12b)
            DATA.press(el, n, button, c.dataItem(k));
            return true;
        }
        d.fireSlotClick(el.node(), n, button, c.dataItem(k), null);
        return true;
    }

    // ---- 데이터 칸끼리 집고 놓기(F11e, D37: pickup="true") ----

    /** {@code pickup} 속성이 참인가(바인딩이면 푼다). */
    static boolean pickupAttr(UiElement el) {
        String v = el.attr("pickup");
        if (v == null || !dataBacked(el)) return false;
        if (v.indexOf('{') >= 0 && el.document() != null) v = el.document().resolveText(v);
        return "true".equalsIgnoreCase(v.trim());
    }

    /**
     * {@code pickup="true"} 의 기본 동작: 문서의 가상 커서와 칸 {@code n} 사이에서 바닐라처럼 집고 놓는다. 스크립트가 바꾼 뒤일 수 있어 지금 값을 다시 읽는다.
     * 왼쪽: 집기 / 놓기 / 같은 아이템이면 합치기(최대 묶음까지) / 다르면 바꾸기. 오른쪽: 빈 커서면 절반(올림) 집기, 든 것이 있으면 하나 놓기(다르면 바꾸기).
     * 게임 인벤토리는 건드리지 않는다.
     */
    static void pickup(UiElement el, int n, int button) {
        UiDocument d = el.document();
        if (d == null) return;
        java.util.List<?> list = dataList(el);
        Object cell = n >= 0 && n < list.size() ? list.get(n) : null;
        Object cur = d.slotCursor();
        ItemStack cs = stackOf(el, cell), hs = stackOf(el, cur);
        if (cs.isEmpty() && hs.isEmpty()) return;
        boolean same = !cs.isEmpty() && !hs.isEmpty() && ItemStack.isSameItemSameComponents(cs, hs);
        int max = cs.isEmpty() ? hs.getMaxStackSize() : cs.getMaxStackSize();
        Object newCell = cell, newCur = cur;
        if (hs.isEmpty()) {                                                  // 집기: 전부(왼쪽) 또는 절반 올림(오른쪽)
            int take = button == 2 ? (cs.getCount() + 1) / 2 : cs.getCount();
            newCur = withCount(cell, take);
            newCell = cs.getCount() - take <= 0 ? null : withCount(cell, cs.getCount() - take);
        } else if (cs.isEmpty() || same) {                                  // 놓기·합치기: 전부(왼쪽) 또는 하나(오른쪽), 묶음 최대까지
            int room = max - (cs.isEmpty() ? 0 : cs.getCount());
            int put = Math.min(button == 2 ? 1 : hs.getCount(), room);
            if (put <= 0) return;
            newCell = withCount(cs.isEmpty() ? cur : cell, (cs.isEmpty() ? 0 : cs.getCount()) + put);
            newCur = hs.getCount() - put <= 0 ? null : withCount(cur, hs.getCount() - put);
        } else {                                                            // 다른 아이템: 바꾸기
            newCell = cur;
            newCur = cell;
        }
        if (!d.setSlotItem(el.node(), n, newCell)) {
            warnOnce(el, "pickup-readonly", () -> I18n.tr("better_uiux.widget.pickup_readonly", el.attr("items")));
            return;
        }
        d.setSlotCursor(newCur);
    }

    /** 값의 개수만 바꾼 복사본: 맵은 {@code count} 를, 글자(id)는 1 이 아니면 {@code {id, count}} 맵으로, {@code ItemStack} 은 그 개수로. */
    static Object withCount(Object v, int count) {
        if (v instanceof ItemStack s) return s.copyWithCount(count);
        if (v instanceof java.util.Map<?, ?> m) {
            java.util.Map<String, Object> copy = new java.util.LinkedHashMap<>();
            m.forEach((k, x) -> copy.put(String.valueOf(k), x));
            copy.put("count", count);
            return copy;
        }
        if (count == 1) return v;
        java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("id", String.valueOf(v));
        m.put("count", count);
        return m;
    }

    // ---- pickup="true" 의 끌어서 나누기·더블 클릭 모으기(F12b, D43/D44) ----

    /** 이번 프레임에 그린 {@code pickup="true"} 데이터 칸 요소(더블 클릭 모으기와 끌기가 찾는 목록). {@link #DRAWING} 처럼 {@link #paintCarried} 에서 넘긴다. */
    private static final java.util.Map<UiDocument, java.util.LinkedHashSet<UiElement>> DATA_DRAWING = new java.util.WeakHashMap<>();
    private static final java.util.Map<UiDocument, java.util.LinkedHashSet<UiElement>> DATA_DRAWN = new java.util.WeakHashMap<>();

    private static void noteDataDrawn(UiElement el) {
        if (el.document() != null && pickupAttr(el)) DATA_DRAWING.computeIfAbsent(el.document(), d -> new java.util.LinkedHashSet<>()).add(el);
    }

    /** 마우스 아래의 데이터 칸 번호({@code items} 목록 번호, 없으면 -1). */
    private static int dataNumberAtMouse(UiElement el) {
        UiDocument d = el.document();
        if (d == null || d.overlayBlocks(el)) return -1;
        Minecraft mc = Minecraft.getInstance();
        var window = mc.getWindow();
        int[] p = d.localPoint(el, (int) mc.mouseHandler.getScaledXPos(window), (int) mc.mouseHandler.getScaledYPos(window));
        int k = dataCellAt(el, p[0], p[1]);
        return k < 0 ? -1 : (int) cells(el).cells().number(k);
    }

    private static Object dataEntry(UiElement el, int n) {
        java.util.List<?> list = dataList(el);
        return n >= 0 && n < list.size() ? list.get(n) : null;
    }

    /**
     * 데이터 칸의 바닐라식 끌기(AbstractContainerScreen 의 QUICK_CRAFT·PICKUP_ALL 을 문서의 가상 커서로 옮겼다). 빈 커서로 누르면 바로 {@code slotclick}
     * (기본 동작 = 집기). 든 채 누르면 끌기를 시작하고 뗄 때 정한다: 끈 칸이 둘 이상이면 {@code slotdrag}(기본 동작 = 나누기), 같은 칸을 250ms 안에
     * 다시 눌렀으면 {@code slotclick} {@code detail} 2(기본 동작 = 모으기), 아니면 뗀 칸에 {@code slotclick}(기본 동작 = 놓기). 끌기는 누른 요소 안의 칸만 모은다.
     * 맨 위 화면 하나만 입력을 받으므로 상태도 하나다.
     */
    static final class DataInput {
        UiDocument doc;
        UiElement el;
        boolean dragging, doubleclick, skipRelease;
        int dragButton = -1;
        final java.util.LinkedHashSet<Integer> cells = new java.util.LinkedHashSet<>();
        dev.magyul.betteruiux.core.xml.UiNode lastNode;
        int lastN = -1, lastButton = -1;
        long lastTime;

        void press(UiElement e, int n, int button, Object item) {
            UiDocument d = e.document();
            if (d != doc) {
                doc = d;
                dragging = false;
                cells.clear();
                lastNode = null;
            }
            if (dragging && button != dragButton) return;                   // 끄는 동안 다른 단추: 바닐라처럼 무시
            long now = System.currentTimeMillis();
            doubleclick = e.node() == lastNode && n == lastN && button == lastButton && button == 0 && now - lastTime < 250;
            lastNode = e.node();
            lastN = n;
            lastButton = button;
            lastTime = doubleclick ? 0 : now;                               // 세 번째 누름은 다시 한 번 누름
            el = e;
            cells.clear();
            if (d.slotCursor() == null) {
                dragging = false;
                skipRelease = true;
                d.fireSlotClick(e.node(), n, button, item, () -> pickup(e, n, button));
                return;
            }
            dragging = true;
            skipRelease = false;
            dragButton = button;
            add(e, n);                                                      // 누른 칸부터(바닐라처럼 그 칸에 머물다 떼면 보통 클릭)
        }

        void dragged(UiElement e) {
            if (dragging && e == el) add(e, dataNumberAtMouse(e));
        }

        /** 든 아이템을 받을 수 있는 칸이면 끈 칸에 넣는다: 비었거나 같은 아이템이고 덜 찼으며, 든 개수가 끈 칸 수보다 많을 때. */
        private void add(UiElement e, int n) {
            if (n < 0 || cells.contains(n)) return;
            ItemStack hs = stackOf(e, doc.slotCursor());
            if (hs.isEmpty() || hs.getCount() <= cells.size()) return;
            ItemStack cs = stackOf(e, dataEntry(e, n));
            if (!cs.isEmpty() && (!ItemStack.isSameItemSameComponents(cs, hs) || cs.getCount() >= cs.getMaxStackSize())) return;
            cells.add(n);
        }

        void released(UiElement e, int button) {
            if (e != el) return;
            if (skipRelease) {
                skipRelease = false;
                return;
            }
            if (!dragging) return;
            dragging = false;
            UiDocument d = doc;
            if (button != dragButton || d == null) {
                cells.clear();
                return;
            }
            if (doubleclick && button == 0) {
                doubleclick = false;
                int n = lastN;
                cells.clear();
                d.fireSlotClick(e.node(), n, 0, dataEntry(e, n), 2, () -> gather(d));
                return;
            }
            if (cells.size() >= 2) {
                int[] ns = cells.stream().mapToInt(Integer::intValue).toArray();
                cells.clear();
                d.fireSlotDrag(e.node(), ns, button, () -> split(e, ns, button));
                return;
            }
            cells.clear();
            int n = dataNumberAtMouse(e);
            if (n >= 0) d.fireSlotClick(e.node(), n, button, dataEntry(e, n), () -> pickup(e, n, button));
        }

        /** 끄는 중 칸 {@code n} 에 보일 예측 스택(끈 칸이 둘 이상일 때만, 아니면 null). */
        ItemStack preview(UiElement e, int n) {
            if (!dragging || e != el || cells.size() < 2 || !cells.contains(n)) return null;
            int[] ns = cells.stream().mapToInt(Integer::intValue).toArray();
            ItemStack hs = stackOf(e, doc.slotCursor());
            if (hs.isEmpty()) return null;
            int[] have = haves(e, ns, hs);
            int[] add = SlotMath.split(hs.getCount(), have, hs.getMaxStackSize(), dragButton == 0);
            for (int i = 0; i < ns.length; i++) if (ns[i] == n) return hs.copyWithCount(Math.max(1, have[i] + add[i]));
            return null;
        }

        /** 끄는 중 커서에 남을 개수(끌지 않으면 -1). */
        int remainder(UiDocument d) {
            if (!dragging || d != doc || el == null || cells.size() < 2) return -1;
            int[] ns = cells.stream().mapToInt(Integer::intValue).toArray();
            ItemStack hs = stackOf(el, doc.slotCursor());
            if (hs.isEmpty()) return -1;
            int left = hs.getCount();
            for (int a : SlotMath.split(hs.getCount(), haves(el, ns, hs), hs.getMaxStackSize(), dragButton == 0)) left -= a;
            return Math.max(0, left);
        }
    }

    private static final DataInput DATA = new DataInput();

    /** 칸마다 이미 든 개수. 다른 아이템이 든 칸은 묶음 최대로 셈해(받지 않는다) 나누기에서 빠진다. */
    private static int[] haves(UiElement el, int[] ns, ItemStack held) {
        int[] have = new int[ns.length];
        for (int i = 0; i < ns.length; i++) {
            ItemStack cs = stackOf(el, dataEntry(el, ns[i]));
            have[i] = cs.isEmpty() ? 0 : ItemStack.isSameItemSameComponents(cs, held) ? cs.getCount() : held.getMaxStackSize();
        }
        return have;
    }

    /** 끌어서 나누기의 기본 동작: 가상 커서의 아이템을 끈 칸들에 나눈다(왼쪽 고르게, 오른쪽 하나씩). 스크립트가 바꾼 뒤일 수 있어 지금 값을 다시 읽는다. */
    static void split(UiElement el, int[] ns, int button) {
        UiDocument d = el.document();
        if (d == null) return;
        Object cur = d.slotCursor();
        ItemStack hs = stackOf(el, cur);
        if (hs.isEmpty()) return;
        int[] have = haves(el, ns, hs);
        int[] add = SlotMath.split(hs.getCount(), have, hs.getMaxStackSize(), button == 0);
        int used = 0;
        for (int i = 0; i < ns.length; i++) {
            if (add[i] <= 0) continue;
            Object cell = dataEntry(el, ns[i]);
            Object next = withCount(have[i] == 0 ? cur : cell, have[i] + add[i]);
            if (!d.setSlotItem(el.node(), ns[i], next)) {
                warnOnce(el, "pickup-readonly", () -> I18n.tr("better_uiux.widget.pickup_readonly", el.attr("items")));
                break;
            }
            used += add[i];
        }
        int left = hs.getCount() - used;
        d.setSlotCursor(left <= 0 ? null : withCount(cur, left));
    }

    /**
     * 더블 클릭 모으기의 기본 동작(D43): 같은 문서의 {@code pickup="true"} 칸 전부에서 가상 커서와 같은 아이템을 묶음 최대까지 가져온다
     * (바닐라처럼 덜 찬 칸 먼저, 그린 순서대로).
     */
    static void gather(UiDocument d) {
        Object cur = d.slotCursor();
        ItemStack hs = stackOf(null, cur);
        if (hs.isEmpty()) return;
        java.util.List<UiElement> els = new java.util.ArrayList<>();
        java.util.List<Integer> ns = new java.util.ArrayList<>();
        java.util.List<Integer> counts = new java.util.ArrayList<>();
        for (UiElement e : DATA_DRAWN.getOrDefault(d, new java.util.LinkedHashSet<>())) {
            if (e.document() != d || !pickupAttr(e)) continue;
            java.util.List<?> list = dataList(e);
            for (int n = 0; n < list.size(); n++) {
                ItemStack cs = stackOf(e, list.get(n));
                if (cs.isEmpty() || !ItemStack.isSameItemSameComponents(cs, hs)) continue;
                els.add(e);
                ns.add(n);
                counts.add(cs.getCount());
            }
        }
        int[] take = SlotMath.gather(hs.getCount(), counts.stream().mapToInt(Integer::intValue).toArray(), hs.getMaxStackSize());
        int got = 0;
        for (int i = 0; i < take.length; i++) {
            if (take[i] <= 0) continue;
            UiElement e = els.get(i);
            int n = ns.get(i), left = counts.get(i) - take[i];
            if (!d.setSlotItem(e.node(), n, left <= 0 ? null : withCount(dataEntry(e, n), left))) continue;
            got += take[i];
        }
        if (got > 0) d.setSlotCursor(withCount(cur, hs.getCount() + got));
    }

    // ---- 누를 수 있는 칸(F10e-6, screen-replace-plan 8.6 2단계) ----

    /**
     * {@code interactive} 가 효과 없는 곳을 알린다(요소마다 한 번): {@code items} 칸(누름은 {@code slotclick} 으로 간다)과 대체된 컨테이너 화면
     * (메뉴 칸은 이미 바닐라가 누름을 받는다).
     */
    static void diagnoseInteractive(UiElement el) {
        String v = el.attr("interactive");
        if (v == null || el.document() == null) return;
        if (dataBacked(el)) warnOnce(el, "interactive-items", () -> I18n.tr("better_uiux.widget.interactive_with_items", el.tag()));
        else if (CONTAINER_DOCS.containsKey(el.document())) warnOnce(el, "interactive-container", () -> I18n.tr("better_uiux.widget.interactive_on_container", el.tag()));
    }

    /** {@code interactive} 속성이 참인가(바인딩이면 푼다). 데이터 칸은 {@code slotclick} 을 쓰므로 해당하지 않는다. */
    static boolean interactiveAttr(UiElement el) {
        if (dataBacked(el)) return false;
        String v = el.attr("interactive");
        if (v == null) return false;
        if (v.indexOf('{') >= 0 && el.document() != null) v = el.document().resolveText(v);
        return "true".equalsIgnoreCase(v.trim());
    }

    /**
     * {@code interactive="true"} 칸이 지금 인벤토리 클릭을 보낼 수 있는가(8.6 의 2). 모두 참이어야 한다: 맨 위 화면이 이 문서의 팩 화면({@code UiScreen},
     * 컨테이너 대체 아님)이고 클릭을 허락한다(편집기 닫힘, 메뉴 대체는 규칙 C 신뢰), 플레이어·게임 모드·연결이 있다, 열린 메뉴가 인벤토리 메뉴다,
     * 관전자가 아니고 살아 있다, 크리에이티브가 아니다, 싱글플레이 일시정지가 아니다. 거짓이면 칸은 표시만 한다.
     */
    public static boolean interactiveNow(UiElement el) { return interactiveAttr(el) && inactiveReason(el) == null; }

    /**
     * {@code interactive="true"} 칸이 지금 표시만 하는 이유(누를 수 있으면 null). {@code "-"} 는 알리지 않는 이유(맨 위 화면이 아니다, 컨테이너 대체,
     * 월드 없음)이고, 그 밖은 언어 키 {@code better_uiux.widget.interactive_off.<이유>} 의 꼬리다.
     */
    static String inactiveReason(UiElement el) {
        UiDocument d = el.document();
        Minecraft mc = Minecraft.getInstance();
        if (d == null || CONTAINER_DOCS.containsKey(d)) return "-";
        if (!(mc.gui.screen() instanceof dev.magyul.betteruiux.mc26.screen.UiScreen s) || s.document() != d) return "-";
        LocalPlayer p = mc.player;
        if (p == null || mc.gameMode == null || mc.getConnection() == null) return "-";
        if (!s.allowsInventoryClicks()) return "screen";
        if (p.containerMenu != p.inventoryMenu) return "menu";
        if (p.isSpectator() || !p.isAlive()) return "spectator";
        if (p.hasInfiniteMaterials()) return "creative";
        if (mc.isPaused()) return "paused";
        return null;
    }

    /**
     * 누를 수 있는 칸의 누름: 좌(코어 0)→버튼 0, 우(코어 2)→버튼 1, 가운데는 받지 않는다. 누른 순간 Shift 면 QUICK_MOVE, 아니면 PICKUP.
     * 메뉴 번호는 그대로, {@code numbering="inventory"} 는 {@code findSlot} 으로 바꾼 인벤토리 메뉴 번호다. 제작 결과·2x2 칸(0-4)은 거절한다.
     * 클라이언트가 결과를 예측하고 패킷을 보낸다({@code MultiPlayerGameMode.handleContainerInput}). {@code pointerdown} 을 취소하면 오지 않는다.
     */
    private static boolean slotPress(UiElement el, int x, int y, int button) {
        if (!interactiveNow(el)) return false;
        int k = dataCellAt(el, x, y);
        if (k < 0 || containerButton(button) < 0) return false;
        int idx = menuIndex(el, k);
        if (idx < 0) return false;
        INPUT.press(el.document(), idx, button);
        return true;
    }

    /** 코어 버튼(0 좌, 2 우) → 컨테이너 버튼(0, 1). 가운데는 -1. */
    private static int containerButton(int button) { return button == 0 ? 0 : button == 2 ? 1 : -1; }

    /** 칸 {@code k} 의 인벤토리 메뉴 번호. 칸이 없거나 바닐라가 그리는 칸이거나 제작 결과·2x2 칸(0-4)이면 -1. */
    private static int menuIndex(UiElement el, int k) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return -1;
        Target t = cells(el, null).target(k);
        return t.found() && !t.vanilla() && t.menu() == p.inventoryMenu && t.index() >= InventoryMenu.CRAFT_SLOT_END ? t.index() : -1;
    }

    /** 이번 프레임에 그린, 지금 누를 수 있는 칸 요소(문서마다). 끌기·떼기가 커서 아래 칸을 찾는다(누른 요소 밖, 다른 격자로 끌어도). */
    private static final java.util.Map<UiDocument, java.util.List<UiElement>> DRAWING = new java.util.WeakHashMap<>();
    private static final java.util.Map<UiDocument, java.util.List<UiElement>> DRAWN = new java.util.WeakHashMap<>();

    /** 커서(화면 좌표) 아래 누를 수 있는 칸의 인벤토리 메뉴 번호(없으면 -1). 위에 그린 요소가 이긴다. */
    private static int slotAtMouse(UiDocument doc) {
        Minecraft mc = Minecraft.getInstance();
        var window = mc.getWindow();
        int mx = (int) mc.mouseHandler.getScaledXPos(window), my = (int) mc.mouseHandler.getScaledYPos(window);
        java.util.List<UiElement> els = DRAWN.getOrDefault(doc, java.util.List.of());
        for (int i = els.size() - 1; i >= 0; i--) {
            UiElement el = els.get(i);
            if (el.document() != doc || doc.overlayBlocks(el) || !interactiveNow(el)) continue;
            int[] p = doc.localPoint(el, mx, my);
            int k = dataCellAt(el, p[0], p[1]);
            if (k >= 0) return menuIndex(el, k);
        }
        return -1;
    }

    /** 이 문서에 지금 누를 수 있는 칸이 그려져 있는가. */
    private static boolean anyLive(UiDocument doc) {
        for (UiElement el : DRAWN.getOrDefault(doc, java.util.List.of())) if (el.document() == doc && interactiveNow(el)) return true;
        return false;
    }

    /**
     * 팩 화면의 키(F10e-7, {@code AbstractContainerScreen.keyPressed}·{@code checkHotbarKeyPressed} 를 옮겼다). 마우스 아래 누를 수 있는 칸에:
     * 빈손이면 왼손 키 → SWAP(40), 단축바 키 i → SWAP(i). 칸에 아이템이 있으면 버리기 키 → THROW(Ctrl 이면 스택 전부). 썼으면 true.
     */
    public static boolean inventoryKey(UiDocument doc, net.minecraft.client.input.KeyEvent e) {
        if (doc == null || !anyLive(doc)) return false;
        int idx = slotAtMouse(doc);
        if (idx < 0) return false;
        var o = Minecraft.getInstance().options;
        var menu = Minecraft.getInstance().player.inventoryMenu;
        if (menu.getCarried().isEmpty()) {
            if (o.keySwapOffhand.matches(e)) {
                InventoryInput.send(idx, 40, net.minecraft.world.inventory.ContainerInput.SWAP);
                return true;
            }
            for (int i = 0; i < 9; i++) {
                if (o.keyHotbarSlots[i].matches(e)) {
                    InventoryInput.send(idx, i, net.minecraft.world.inventory.ContainerInput.SWAP);
                    return true;
                }
            }
        }
        if (menu.getSlot(idx).hasItem() && o.keyDrop.matches(e)) {
            InventoryInput.send(idx, e.hasControlDown() ? 1 : 0, net.minecraft.world.inventory.ContainerInput.THROW);
            return true;
        }
        return false;
    }

    /** 마우스 단추에 묶인 단축바·왼손 키({@code checkHotbarMouseClicked}): 왼쪽·오른쪽 단추는 칸 누르기라 보지 않는다. */
    public static boolean inventoryMouseKey(UiDocument doc, net.minecraft.client.input.MouseButtonEvent e) {
        if (doc == null || e.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT
                || e.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT || !anyLive(doc)) return false;
        int idx = slotAtMouse(doc);
        var mc = Minecraft.getInstance();
        if (idx < 0 || !mc.player.inventoryMenu.getCarried().isEmpty()) return false;
        if (mc.options.keySwapOffhand.matchesMouse(e)) {
            InventoryInput.send(idx, 40, net.minecraft.world.inventory.ContainerInput.SWAP);
            return true;
        }
        for (int i = 0; i < 9; i++) {
            if (mc.options.keyHotbarSlots[i].matchesMouse(e)) {
                InventoryInput.send(idx, i, net.minecraft.world.inventory.ContainerInput.SWAP);
                return true;
            }
        }
        return false;
    }

    /**
     * 바깥에 버리기(F10e-7, D34): 누를 수 있는 칸이 있는 문서에서 아이템을 들고 문서가 쓰지 않은 곳을 누르면 slot -999 PICKUP(왼쪽 = 스택, 오른쪽 = 하나).
     * 바깥은 보이는 {@code container-area="true"} 요소가 있으면 그 합 사각형 밖, 없으면 뿌리 말고 맞는 요소가 없는 빈 곳(패널·격자 칸 사이는 바깥이 아니다).
     * {@code button} 은 코어 버튼.
     */
    public static boolean dropOutside(UiDocument doc, int x, int y, int button) {
        int btn = containerButton(button);
        if (doc == null || btn < 0 || !anyLive(doc)) return false;
        var menu = Minecraft.getInstance().player.inventoryMenu;
        if (menu.getCarried().isEmpty()) return false;
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE;
        for (UiElement a : doc.containerAreas()) {
            if (!doc.shown(a)) continue;
            minX = Math.min(minX, a.x());
            minY = Math.min(minY, a.y());
            maxX = Math.max(maxX, a.x() + a.width());
            maxY = Math.max(maxY, a.y() + a.height());
        }
        boolean outside = minX == Integer.MAX_VALUE ? doc.emptyAt(x, y) : x < minX || y < minY || x >= maxX || y >= maxY;
        if (!outside) return false;
        InventoryInput.send(-999, btn, net.minecraft.world.inventory.ContainerInput.PICKUP);
        return true;
    }

    /**
     * 팩 화면의 바닐라식 인벤토리 입력({@code AbstractContainerScreen} 의 mouseClicked·mouseDragged·mouseReleased 를 옮겼다, F10e-6 2차).
     * 빈 손으로 누르면 바로 PICKUP(Shift 면 QUICK_MOVE). 들고 누르면 끌기를 시작하고, 끈 칸을 모아 떼면 QUICK_CRAFT 로 나눈다(좌 = 고르게, 우 = 하나씩).
     * 끈 칸이 없으면 뗀 칸에 PICKUP. 같은 칸·같은 단추를 250ms 안에 다시 누르고 떼면 PICKUP_ALL(같은 아이템 모으기), Shift 면 같은 아이템을 모두 빠른 이동.
     * 맨 위 화면 하나만 입력을 받으므로 상태도 하나다.
     */
    private static final class InventoryInput {
        UiDocument doc;
        boolean quickCrafting, skipNextRelease, doubleclick;
        int qcButton, qcType;
        final java.util.LinkedHashSet<Integer> qcSlots = new java.util.LinkedHashSet<>();
        int lastSlot = -1, lastButton = -1;
        long lastTime;
        ItemStack lastQuickMoved = ItemStack.EMPTY;

        private void reset(UiDocument d) {
            doc = d;
            quickCrafting = skipNextRelease = doubleclick = false;
            qcSlots.clear();
            lastSlot = lastButton = -1;
            lastQuickMoved = ItemStack.EMPTY;
        }

        private static void send(int slot, int button, net.minecraft.world.inventory.ContainerInput input) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.gameMode == null || mc.player == null) return;
            mc.gameMode.handleContainerInput(InventoryMenu.CONTAINER_ID, slot, button, input, mc.player);
        }

        void press(UiDocument d, int idx, int button) {
            if (d != doc) reset(d);
            if (quickCrafting && button != qcButton) return;                // 끄는 동안 다른 단추: 바닐라처럼 무시(그 단추를 떼면 끌기가 취소된다)
            if (quickCrafting) quickCrafting = false;                       // 뗌을 받지 못한 낡은 끌기(스크립트가 click 을 취소했다)
            var menu = Minecraft.getInstance().player.inventoryMenu;
            long now = System.currentTimeMillis();
            doubleclick = idx == lastSlot && button == lastButton && now - lastTime < 250;
            skipNextRelease = false;
            if (menu.getCarried().isEmpty()) {
                if (d.pressShift()) {
                    lastQuickMoved = menu.getSlot(idx).hasItem() ? menu.getSlot(idx).getItem().copy() : ItemStack.EMPTY;
                    send(idx, 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE);
                } else {
                    send(idx, containerButton(button), net.minecraft.world.inventory.ContainerInput.PICKUP);
                }
                skipNextRelease = true;
            } else {
                quickCrafting = true;
                qcButton = button;
                qcType = button == 0 ? AbstractContainerMenu.QUICKCRAFT_TYPE_CHARITABLE : AbstractContainerMenu.QUICKCRAFT_TYPE_GREEDY;
                qcSlots.clear();
            }
            lastSlot = idx;
            lastButton = button;
            lastTime = doubleclick ? 0 : now;                               // 세 번째 누름은 다시 한 번 누름
        }

        void dragged(UiDocument d) {
            if (d != doc || !quickCrafting) return;
            var menu = Minecraft.getInstance().player.inventoryMenu;
            int idx = slotAtMouse(d);
            if (idx < 0) return;
            Slot s = menu.getSlot(idx);
            ItemStack carried = menu.getCarried();
            if (!carried.isEmpty() && carried.getCount() > qcSlots.size() && AbstractContainerMenu.canItemQuickReplace(s, carried, true)
                    && s.mayPlace(carried) && menu.canDragTo(s)) {
                qcSlots.add(idx);
            }
        }

        void released(UiDocument d, int button) {
            if (d != doc) return;
            var player = Minecraft.getInstance().player;
            var menu = player.inventoryMenu;
            int idx = slotAtMouse(d);
            boolean shift = d.pressShift();
            if (doubleclick && idx >= 0 && button == 0 && menu.canTakeItemForPickAll(ItemStack.EMPTY, menu.getSlot(idx))) {
                if (shift) {
                    if (!lastQuickMoved.isEmpty()) {
                        Slot at = menu.getSlot(idx);
                        for (Slot s : menu.slots) {
                            if (s.mayPickup(player) && s.hasItem() && s.container == at.container && AbstractContainerMenu.canItemQuickReplace(s, lastQuickMoved, true)) {
                                send(s.index, 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE);
                            }
                        }
                    }
                } else {
                    send(idx, 0, net.minecraft.world.inventory.ContainerInput.PICKUP_ALL);
                }
                doubleclick = false;
            } else if (quickCrafting && qcButton != button) {
                quickCrafting = false;
                qcSlots.clear();
                skipNextRelease = true;
                return;
            } else if (skipNextRelease) {
                skipNextRelease = false;
                return;
            } else if (quickCrafting && !qcSlots.isEmpty()) {
                send(-999, AbstractContainerMenu.getQuickcraftMask(AbstractContainerMenu.QUICKCRAFT_HEADER_START, qcType), net.minecraft.world.inventory.ContainerInput.QUICK_CRAFT);
                for (int s : qcSlots) send(s, AbstractContainerMenu.getQuickcraftMask(AbstractContainerMenu.QUICKCRAFT_HEADER_CONTINUE, qcType), net.minecraft.world.inventory.ContainerInput.QUICK_CRAFT);
                send(-999, AbstractContainerMenu.getQuickcraftMask(AbstractContainerMenu.QUICKCRAFT_HEADER_END, qcType), net.minecraft.world.inventory.ContainerInput.QUICK_CRAFT);
            } else if (!menu.getCarried().isEmpty() && idx >= 0) {
                if (shift) lastQuickMoved = menu.getSlot(idx).hasItem() ? menu.getSlot(idx).getItem().copy() : ItemStack.EMPTY;
                send(idx, shift ? 0 : containerButton(button), shift ? net.minecraft.world.inventory.ContainerInput.QUICK_MOVE : net.minecraft.world.inventory.ContainerInput.PICKUP);
            }
            quickCrafting = false;
            qcSlots.clear();
        }

        /** 끄는 중 이 칸에 보일 예측 스택(바닐라처럼 끈 칸이 둘 이상일 때만, 아니면 null). */
        ItemStack preview(UiDocument d, int idx, Slot s) {
            if (d != doc || !quickCrafting || qcSlots.size() < 2 || !qcSlots.contains(idx)) return null;
            ItemStack carried = Minecraft.getInstance().player.inventoryMenu.getCarried();
            if (carried.isEmpty()) return null;
            int have = s.getItem().isEmpty() ? 0 : s.getItem().getCount();
            int max = Math.min(carried.getMaxStackSize(), s.getMaxStackSize(carried));
            return carried.copyWithCount(Math.min(AbstractContainerMenu.getQuickCraftPlaceCount(qcSlots.size(), qcType, carried) + have, max));
        }

        /** 끄는 중 커서에 남을 개수(끌지 않으면 -1). */
        int remainder(UiDocument d) {
            if (d != doc || !quickCrafting || qcSlots.size() < 2) return -1;
            var menu = Minecraft.getInstance().player.inventoryMenu;
            ItemStack carried = menu.getCarried();
            int left = carried.getCount();
            for (int idx : qcSlots) {
                Slot s = menu.getSlot(idx);
                int have = s.getItem().isEmpty() ? 0 : s.getItem().getCount();
                int max = Math.min(carried.getMaxStackSize(), s.getMaxStackSize(carried));
                left -= Math.min(AbstractContainerMenu.getQuickCraftPlaceCount(qcSlots.size(), qcType, carried) + have, max) - have;
            }
            return Math.max(0, left);
        }
    }

    private static final InventoryInput INPUT = new InventoryInput();

    /** 누를 수 있는 칸이 이번 프레임에 그려진 문서(든 아이템을 커서에 그릴지 정한다). */
    private static volatile UiDocument interactiveFrame;

    /** 마우스가 누를 수 있는 칸 위면 그 칸(없으면 -1). 그리면서 이 문서를 든 아이템을 그릴 문서로 적는다. */
    private static int interactiveHover(UiElement el, UiWidget.Frame frame, int x, int y, boolean grid) {
        if (!interactiveAttr(el)) return -1;
        String why = inactiveReason(el);
        if (why != null) {                                                 // 표시만 한다: 왜인지 요소·이유마다 한 번 알린다(편집기 안은 마우스 -1 이라 알리지 않는다)
            if (!"-".equals(why) && frame.mouseX() >= 0) warnOnce(el, "interactive-off:" + why, () -> I18n.tr("better_uiux.widget.interactive_off." + why, el.tag()));
            return -1;
        }
        interactiveFrame = el.document();
        DRAWING.computeIfAbsent(el.document(), d -> new java.util.ArrayList<>()).add(el);
        if (frame.mouseX() < 0 || frame.mouseY() < 0 || !frame.hovered() || el.document().overlayBlocks(el)) return -1;
        int[] p = el.document().localPoint(el, frame.mouseX(), frame.mouseY());
        if (grid) return cells(el).cells().cellAt(p[0] - x, p[1] - y);
        return dataCellAt(el, p[0] - x + el.x(), p[1] - y + el.y());
    }

    /**
     * 팩 화면이 문서를 그린 뒤 부른다: 이번 프레임에 이 문서의 누를 수 있는 칸을 그렸고 인벤토리 메뉴 커서에 아이템이 있으면 바닐라처럼 마우스에
     * (가운데 맞춤, 맨 위 층) 그린다.
     */
    public static void paintCarried(net.minecraft.client.gui.GuiGraphicsExtractor g, UiDocument doc, int mouseX, int mouseY) {
        if (doc != null) {                                                  // 이번 프레임에 그린 누를 수 있는 칸 → 끌기·떼기가 찾는 목록
            java.util.List<UiElement> drawn = DRAWING.remove(doc);
            if (drawn == null) DRAWN.remove(doc);
            else DRAWN.put(doc, drawn);
        }
        if (doc != null) {
            java.util.LinkedHashSet<UiElement> data = DATA_DRAWING.remove(doc);
            if (data == null) DATA_DRAWN.remove(doc);
            else DATA_DRAWN.put(doc, data);
        }
        Object virtual = doc == null ? null : doc.slotCursor();
        if (virtual != null && mouseX >= 0) {                               // 데이터 칸의 가상 커서(F11e): 게임 커서 대신 이것을 그린다
            ItemStack shown = stackOf(null, virtual);
            if (!shown.isEmpty()) {
                if (interactiveFrame == doc) interactiveFrame = null;
                int left = DATA.remainder(doc);                             // 끄는 중(F12b): 바닐라처럼 남을 개수(0 이면 노란 0)
                ItemStack drawn = left < 0 ? shown : shown.copyWithCount(Math.max(1, left));
                g.nextStratum();
                g.item(drawn, mouseX - 8, mouseY - 8);
                g.itemDecorations(Minecraft.getInstance().font, drawn, mouseX - 8, mouseY - 8, left == 0 ? net.minecraft.ChatFormatting.YELLOW + "0" : null);
                return;
            }
        }
        if (interactiveFrame != doc || doc == null) return;
        interactiveFrame = null;
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || p.containerMenu != p.inventoryMenu || mouseX < 0) return;
        ItemStack carried = p.inventoryMenu.getCarried();
        if (carried.isEmpty()) return;
        int left = INPUT.remainder(doc);                                    // 끄는 중: 바닐라처럼 남을 개수(0 이면 노란 0)
        ItemStack shown = left < 0 ? carried : carried.copyWithCount(Math.max(1, left));
        String text = left == 0 ? net.minecraft.ChatFormatting.YELLOW + "0" : null;
        g.nextStratum();
        g.item(shown, mouseX - 8, mouseY - 8);
        g.itemDecorations(Minecraft.getInstance().font, shown, mouseX - 8, mouseY - 8, text);
    }

    static final class SlotWidget implements UiWidget {
        private final UiElement el;

        SlotWidget(UiElement el) { this.el = el; }

        @Override public boolean takesPress(UiElement e, int x, int y, int button) {   // 데이터 칸과 지금 누를 수 있는 칸만 누름을 받는다
            return (dataBacked(el) || interactiveNow(el)) && dataCellAt(el, x, y) >= 0;
        }

        @Override public boolean mousePressed(UiElement e, int x, int y, int button) {
            return dataBacked(el) ? dataPress(el, x, y, button) : slotPress(el, x, y, button);
        }

        @Override public void mouseDragged(UiElement e, int x, int y) {
            if (dataBacked(el)) DATA.dragged(el);
            else INPUT.dragged(el.document());
        }

        @Override public void mouseReleased(UiElement e, int x, int y, int button) {
            if (dataBacked(el)) DATA.released(el, button);
            else INPUT.released(el.document(), button);
        }

        @Override public int intrinsicWidth() { return 18; }

        @Override public int intrinsicHeight() { return 18; }

        @Override public void paint(UiGfx gfx, int x, int y, int w, int h, Frame frame) {
            Cells c = cells(el);
            c.diagnose(el);
            diagnoseInteractive(el);
            int fx = slotFrameStart(x, w), fy = slotFrameStart(y, h);
            boolean tooltip = false;
            if (tooltipAllowed(el, frame, c)) {                              // 요소 상자가 아니라 가운데 놓인 18x18 틀 위에서만(격자의 cellAt 과 같다)
                int[] m = el.document().localPoint(el, frame.mouseX(), frame.mouseY());
                tooltip = m[0] >= fx && m[0] < fx + 18 && m[1] >= fy && m[1] < fy + 18;
            }
            boolean lit = !c.data() && interactiveHover(el, frame, x, y, false) == 0;
            boolean live = !c.data() && interactiveNow(el);
            Painted p = c.data() ? paintDataCell(gfx, el, c.dataItem(0), (int) c.cells().number(0), fx, fy, framed(el), tooltip, frame)
                    : paintCell(gfx, c.target(0), fx, fy, framed(el), tooltip, lit, live, frame);
            PAINTED.put(el.node(), new Painted[] {p});
        }
    }

    static final class GridWidget implements UiWidget {
        private final UiElement el;

        GridWidget(UiElement el) { this.el = el; }

        @Override public boolean takesPress(UiElement e, int x, int y, int button) {   // 데이터 칸과 지금 누를 수 있는 칸만. 칸 사이·둘레의 누름은 조상·바닐라의 것
            return (dataBacked(el) || interactiveNow(el)) && dataCellAt(el, x, y) >= 0;
        }

        @Override public boolean mousePressed(UiElement e, int x, int y, int button) {
            return dataBacked(el) ? dataPress(el, x, y, button) : slotPress(el, x, y, button);
        }

        @Override public void mouseDragged(UiElement e, int x, int y) {
            if (dataBacked(el)) DATA.dragged(el);
            else INPUT.dragged(el.document());
        }

        @Override public void mouseReleased(UiElement e, int x, int y, int button) {
            if (dataBacked(el)) DATA.released(el, button);
            else INPUT.released(el.document(), button);
        }

        @Override public int intrinsicWidth() { return cells(el).cells().width(); }

        @Override public int intrinsicHeight() { return cells(el).cells().height(); }

        @Override public void paint(UiGfx gfx, int x, int y, int w, int h, Frame frame) {
            Cells c = cells(el);
            c.diagnose(el);
            diagnoseInteractive(el);
            SlotCells sc = c.cells();
            int hover = -1;
            if (tooltipAllowed(el, frame, c)) {                              // 마우스를 요소의 (변환 전) 좌표로 옮겨 칸을 고른다
                int[] p = el.document().localPoint(el, frame.mouseX(), frame.mouseY());
                hover = sc.cellAt(p[0] - x, p[1] - y);
            }
            boolean framed = framed(el);
            int lit = c.data() ? -1 : interactiveHover(el, frame, x, y, true);
            boolean live = !c.data() && interactiveNow(el);
            Painted[] out = new Painted[sc.count()];
            for (int k = 0; k < sc.count(); k++) {
                out[k] = c.data() ? paintDataCell(gfx, el, c.dataItem(k), (int) sc.number(k), x + sc.cellX(k), y + sc.cellY(k), framed, k == hover, frame)
                        : paintCell(gfx, c.target(k), x + sc.cellX(k), y + sc.cellY(k), framed, k == hover, k == lit, live, frame);
            }
            PAINTED.put(el.node(), out);
        }
    }

    static final class PlayerModelWidget implements UiWidget {
        private final UiElement el;

        PlayerModelWidget(UiElement el) { this.el = el; }

        @Override public boolean takesPress(UiElement e, int x, int y, int button) { return false; }   // 표시만 한다

        @Override public int intrinsicWidth() { return 50; }

        @Override public int intrinsicHeight() { return 70; }

        /**
         * 바닐라 인벤토리의 모델 그리기를 그대로 쓴다. 다만 그것은 그림 속 그림(PiP)이라 pose 변환을 따르지 않고 받은 화면 좌표 상자에 그리므로,
         * 지금 변환을 상자에 직접 적용한다({@link PlayerModelBox}): 이동·같은 비율 확대는 따르고, 회전·뒤집기·기울임·한쪽만 확대는 그리지 않고
         * 한 번 경고한다(0 으로 줄어든 상자는 경고 없이 건너뛴다). 옮긴 상자가 화면보다 크면(큰 CSS {@code scale}·{@code width}) 바닐라가 그만한 텍스처를 만들다 멈추므로 그리지 않고 한 번 경고한다.
         * {@code scale} 은 1..200 으로 자른다. 마우스가 없으면(편집기, 오류 패널 아래, HUD 마우스 키를 떼어 둔 HUD 의 -1) 상자 가운데를 넘겨 정면을 본다.
         * HUD 는 그 키를 누른 동안 실제 커서를 넘기므로 커서를 본다
         * (screen-replace-plan 5.15·8.3, code-issues 8.5-44).
         */
        @Override public void paint(UiGfx gfx, int x, int y, int w, int h, Frame frame) {
            var player = Minecraft.getInstance().player;
            if (player == null || !(gfx.unwrapped() instanceof McGfx mc)) return;
            if (w <= 0 || h <= 0) {                                         // 빈 상자: 바닐라 PiP 는 0 크기 텍스처를 만들다 튕긴다
                MODELS.remove(el.node());
                return;
            }
            int raw = intAttr(el, "scale", PlayerModelBox.DEFAULT_SCALE);
            if (PlayerModelBox.scaleClamped(raw)) {
                warnOnce(el, "scale", () -> I18n.tr("better_uiux.widget.player_model_scale", raw, PlayerModelBox.MIN_SCALE, PlayerModelBox.MAX_SCALE));
            }
            var m = mc.graphics().pose();
            Affine pose = new Affine(m.m00(), m.m01(), m.m10(), m.m11(), m.m20(), m.m21());
            PlayerModelBox.Placed p = PlayerModelBox.place(pose, x, y, w, h, raw);
            if (p == null) {                                                // 0 으로 줄어든 상자(scale 0 에서 커지는 애니메이션 등)는 조용히 건너뛴다
                if (!PlayerModelBox.collapsed(pose, x, y, w, h)) warnOnce(el, "transform", () -> I18n.tr("better_uiux.widget.player_model_transform"));
                MODELS.remove(el.node());
                return;
            }
            if (!PlayerModelBox.fits(p, mc.graphics().guiWidth(), mc.graphics().guiHeight())) {   // 바닐라 PiP 는 상자 크기 그대로 텍스처를 만든다
                warnOnce(el, "size", () -> I18n.tr("better_uiux.widget.player_model_too_large"));
                MODELS.remove(el.node());
                return;
            }
            float lx = p.lookX(frame.mouseX()), ly = p.lookY(frame.mouseY());
            net.minecraft.client.gui.screens.inventory.InventoryScreen.extractEntityInInventoryFollowsMouse(
                    mc.graphics(), p.x0(), p.y0(), p.x1(), p.y1(), p.scale(), 0.0625f, lx, ly, player);
            MODELS.put(el.node(), new Model(p, lx, ly));
        }
    }

    /** 위젯이 모델을 그린 자리(화면 좌표 상자와 크기)와 넘긴 시선. GameTest 가 읽는다. */
    public record Model(PlayerModelBox.Placed box, float lookX, float lookY) {}

    /** 요소마다 마지막으로 모델을 그린 것. 변환 때문에 그리지 않으면 빠진다. GameTest 용({@link #paintedModel}). */
    private static final java.util.Map<UiNode, Model> MODELS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** GameTest 용: {@code <player-model>} 을 마지막으로 그린 자리와 시선(그린 적이 없거나 이번 변환으로 그리지 않았으면 null). */
    public static Model paintedModel(UiElement el) { return el == null ? null : MODELS.get(el.node()); }
}
