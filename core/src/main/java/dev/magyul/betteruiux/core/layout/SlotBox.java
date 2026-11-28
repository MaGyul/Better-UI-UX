package dev.magyul.betteruiux.core.layout;

/**
 * {@code <item-slot>} 상자 안의 칸 맞춤(screen-replace-plan 5.15, code-issues 8.5-43). 상자({@code start} 에서 길이 {@code size}) 가운데에
 * 칸 틀({@value #FRAME})을 두고, 아이템({@value #ITEM})은 늘 틀 시작 + 1 이다. 백엔드의 틀(위젯)과 놓인 슬롯(컨테이너 화면)이 함께 쓴다.
 * <p>바닥 나눗셈이라 남는(모자라는) 1px 은 상자 크기와 상관없이 늘 같은 쪽(오른쪽·아래)으로 간다. 전에는 틀은 {@code (w-18)/2}, 아이템은
 * {@code (w-16)/2} 로 따로 0 쪽으로 버려, 18 보다 작은 홀수 상자(17px)에서 아이템이 틀의 어두운 테두리에 1px 걸쳤다.
 */
public final class SlotBox {
    /** 칸 틀(바닐라 슬롯 모양)과 아이템의 크기. */
    public static final int FRAME = 18, ITEM = 16;

    private SlotBox() {}

    /** 상자 가운데에 놓는 칸 틀의 시작. */
    public static int frameStart(int start, int size) { return start + Math.floorDiv(size - FRAME, 2); }

    /** 아이템(바닐라 슬롯 좌표)의 시작: 틀 시작 + 1. 아이템을 따로 가운데 맞춤한 것({@code start + floorDiv(size - 16, 2)})과 같다. */
    public static int itemStart(int start, int size) { return frameStart(start, size) + 1; }
}
