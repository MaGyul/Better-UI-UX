package dev.magyul.betteruiux.mc26.viewer;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;

/**
 * 관절 각도를 직접 정할 수 있는 플레이어 모델. 바닐라 {@link PlayerModel} 과 똑같이 애니메이션을 계산한 다음,
 * 그 렌더 상태에 등록된 부위만 각도를 덮어쓴다(등록된 것이 없으면 바닐라와 완전히 같다).
 *
 * <p>바닐라 렌더러는 모델의 {@code setupAnim(state)} 을 두 번 부른다: 제출할 때(손에 든 아이템 같은 레이어가 팔의 위치를 읽는다)와
 * 실제로 그릴 때. 둘 다 이 클래스를 거치므로 손에 든 아이템도 덮어쓴 팔을 따라간다. 갑옷은 자기 모델을 따로 계산해서 따라오지 않는다.
 *
 * <p>{@link McViewerEntities} 가 플레이어 렌더러의 모델을 이 클래스로 바꿔 끼운다(바닐라는 마네킹도 플레이어 렌더러로 그린다).
 * 각도가 등록된 렌더 상태에만 덮어쓰므로 진짜 플레이어는 전과 똑같이 그려진다.
 */
public final class McViewerPosablePlayerModel extends PlayerModel {
    /** 부위 순서: 머리, 몸통, 오른팔, 왼팔, 오른다리, 왼다리. */
    static final String[] PARTS = {"head", "body", "rightArm", "leftArm", "rightLeg", "leftLeg"};

    /** 렌더 상태 → 부위별 각도(라디안 {x, y, z}, 덮어쓰지 않는 부위는 null). 상태 객체는 프레임마다 새로 만들어져 곧 사라진다. */
    private static final Map<AvatarRenderState, float[][]> POSES = Collections.synchronizedMap(new WeakHashMap<>());

    McViewerPosablePlayerModel(ModelPart root, boolean slim) { super(root, slim); }

    static void pose(AvatarRenderState state, float[][] angles) { POSES.put(state, angles); }

    @Override
    public void setupAnim(AvatarRenderState state) {
        super.setupAnim(state);
        float[][] angles = POSES.get(state);
        if (angles == null) return;
        ModelPart[] parts = {head, body, rightArm, leftArm, rightLeg, leftLeg};
        for (int i = 0; i < parts.length; i++) {
            if (angles[i] == null) continue;
            parts[i].xRot = angles[i][0];
            parts[i].yRot = angles[i][1];
            parts[i].zRot = angles[i][2];
        }
    }
}
