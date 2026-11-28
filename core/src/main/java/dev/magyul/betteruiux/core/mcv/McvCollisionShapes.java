package dev.magyul.betteruiux.core.mcv;

/**
 * 블록의 충돌 모양을 알려 주는 공급자. 코어는 마인크래프트를 모르므로 백엔드가 바닐라의 충돌 모양을 채워 준다.
 * 공급자가 없으면 공기가 아닌 블록은 모두 꽉 찬 큐브로 취급한다.
 */
@FunctionalInterface
public interface McvCollisionShapes {
    /** 블록 안 좌표(0~1)의 상자들 {minX,minY,minZ,maxX,maxY,maxZ}. 통과할 수 있는 블록(물·꽃 등)은 빈 배열. */
    double[][] boxes(McvBlock block);

    /**
     * 레드스톤 신호를 전달하는 단단한 블록인지(바닐라의 redstone conductor). 기본은 "충돌 상자가 꽉 찬 큐브 하나"로 어림하고,
     * 백엔드는 진짜 값을 준다(유리·잎처럼 꽉 찼지만 전달하지 않는 블록이 있다).
     */
    default boolean conductor(McvBlock block) {
        double[][] b = boxes(block);
        return b.length == 1 && b[0][0] <= 0 && b[0][1] <= 0 && b[0][2] <= 0 && b[0][3] >= 1 && b[0][4] >= 1 && b[0][5] >= 1;
    }
}
