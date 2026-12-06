package dev.magyul.betteruiux.core.doc;

/** 요소에 발생한 입력 이벤트. 대상(target)에서 부모 방향으로 버블링한다. */
public final class UiEvent {
    /** {@code SLOT_CLICK}: {@code items} 로 채운 {@code <item-grid>}/{@code <item-slot>} 의 칸을 눌렀다({@link #slot()} 이 목록의 번호, F10g-3). */
    public enum Type { CLICK, PRESS, RELEASE, HOVER_ENTER, HOVER_LEAVE, CHANGE, SLOT_CLICK, SLOT_DRAG }

    /** 이벤트 핸들러. */
    @FunctionalInterface
    public interface Handler {
        void handle(UiEvent event);
    }

    private final Type type;
    private final UiElement target;
    private final int x, y, button;
    private UiElement current;
    private boolean stopped;
    private int slot = -1;
    private boolean shift, defaultPrevented;
    private Object item;
    private int detail = 1;
    private int[] slots = new int[0];

    UiEvent(Type type, UiElement target, int x, int y, int button) {
        this.type = type;
        this.target = target;
        this.current = target;
        this.x = x;
        this.y = y;
        this.button = button;
    }

    public Type type() { return type; }

    /** 이벤트가 처음 발생한 가장 깊은 요소. */
    public UiElement target() { return target; }

    /** 지금 핸들러가 등록된 요소(버블링 중 대상 또는 조상). 선택자 위임 핸들러에서는 일치한 요소. */
    public UiElement currentTarget() { return current; }

    /** GUI 픽셀 좌표. */
    public int x() { return x; }

    public int y() { return y; }

    /** 마우스 버튼(0=좌, 1=가운데, 2=우). 마우스 이벤트가 아니면 0. */
    public int button() { return button; }

    /** {@link Type#SLOT_CLICK} 의 칸: {@code items} 목록의 번호. 그 밖의 이벤트는 -1. */
    public int slot() { return slot; }

    /** Shift 를 누른 채였는가({@link Type#SLOT_CLICK}). */
    public boolean shift() { return shift; }

    void setSlot(int slot, boolean shift) {
        this.slot = slot;
        this.shift = shift;
    }

    void setSlotItem(Object item) { this.item = item; }

    void setDetail(int detail) { this.detail = detail; }

    void setSlots(int[] slots) { this.slots = slots.clone(); }

    /** {@link Type#SLOT_CLICK}: 누른 횟수(1, 같은 칸을 250ms 안에 다시 누르면 2: {@code pickup="true"} 는 같은 아이템을 모은다, F12b). */
    public int detail() { return detail; }

    /** {@link Type#SLOT_DRAG}: 아이템을 든 채 끈 칸들({@code items} 목록의 번호, 끈 순서, F12b). 그 밖의 이벤트는 빈 배열. */
    public int[] slots() { return slots.clone(); }

    /** {@link Type#SLOT_CLICK}: 누른 칸의 값(목록의 원소 그대로, 빈 칸이면 null). {@link #setItem} 뒤에는 새 값. */
    public Object item() { return item; }

    /**
     * {@link Type#SLOT_CLICK}: 문서의 가상 커서에 든 아이템({@link UiDocument#slotCursor()}, 없으면 null). 게임 인벤토리의 커서와는 상관없다(F11e, D36).
     */
    public Object carried() {
        UiDocument d = target == null ? null : target.document();
        return d == null ? null : d.slotCursor();
    }

    /** {@link Type#SLOT_CLICK}: 문서의 가상 커서에 든 아이템을 바꾼다(null 이면 비운다). */
    public void setCarried(Object item) {
        UiDocument d = target == null ? null : target.document();
        if (d != null) d.setSlotCursor(item);
    }

    /**
     * {@link Type#SLOT_CLICK}: 누른 칸의 값을 바꾼다. {@code items} 바인딩이 가리키는 목록의 그 번호를 고친다(스크립트 데이터면 새 목록으로 바꾸고,
     * Java 바인딩이면 바꿀 수 있는 {@code List} 일 때 제자리에서). 썼으면 true.
     */
    public boolean setItem(Object item) {
        UiDocument d = target == null ? null : target.document();
        if (d == null || slot < 0 || !d.setSlotItem(target.node(), slot, item)) return false;
        this.item = item;
        return true;
    }

    /** {@link Type#SLOT_CLICK}·{@link Type#SLOT_DRAG}: {@code pickup="true"} 의 기본 동작(집기·놓기·모으기, 나누기)을 막는다. */
    public void preventDefault() { defaultPrevented = true; }

    public boolean isDefaultPrevented() { return defaultPrevented; }

    /** 이후 조상 요소로의 전달을 막는다. */
    public void stopPropagation() { stopped = true; }

    public boolean isPropagationStopped() { return stopped; }

    void setCurrent(UiElement e) { this.current = e; }
}
