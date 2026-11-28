package dev.magyul.betteruiux.mc26.viewer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * 유체 렌더러가 내보내는 정점을 받아 <b>포즈를 적용</b>하고 <b>조명을 최대 밝기로 고정</b>해 실제 소비자로 넘긴다.
 *
 * <ul>
 *   <li>포즈: {@code submitCustomGeometry} 의 콜백은 변환되지 않은 정점 버퍼와 현재 {@link PoseStack.Pose} 를 함께 받는다(변환은 호출자 몫).
 *       위치와 법선에 포즈를 안 걸면 정점이 뷰/투영 행렬 밖 좌표로 들어가 화면에 아무것도 안 나온다.</li>
 *   <li>조명: 유체 렌더러는 정점마다 레벨의 조명 엔진에서 밝기를 읽는데, 가상 월드에는 조명 엔진이 없어(항상 0) 그대로 두면 물이 새까맣게 나온다.
 *       뷰어의 블록/엔티티는 모두 최대 밝기로 그리므로 유체도 같게 맞춘다.</li>
 * </ul>
 */
public final class McViewerFullBrightConsumer implements VertexConsumer {
    private static final int FULL = 240;                             // 블록 조명 15, 하늘 조명 15 (uv2 한 칸의 최대값)
    private final VertexConsumer delegate;
    private final PoseStack.Pose pose;
    private final float[] sun, fill;                                 // 태양·보조광 방향(월드 좌표). null 이면 밝기를 바꾸지 않는다
    private float shade = 1f;                                        // 지금 내보내는 면의 밝기
    // 사각형 하나(정점 넷)를 모았다가 면의 방향을 구한 뒤 내보낸다: 유체 렌더러는 모든 면의 법선을 "위"로 주기 때문에 정점 위치로 직접 구한다
    private final float[] qx = new float[4], qy = new float[4], qz = new float[4], qu = new float[4], qv = new float[4];
    private final int[] qc = new int[4], qo = new int[4];
    private int filled;

    McViewerFullBrightConsumer(VertexConsumer delegate, PoseStack.Pose pose, float[] sun, float[] fill) {
        this.delegate = delegate;
        this.pose = pose;
        this.sun = sun;
        this.fill = fill;
    }

    @Override
    public void addVertex(float x, float y, float z, int color, float u, float v, int overlayCoords, int lightCoords, float nx, float ny, float nz) {
        if (sun == null) {
            VertexConsumer.super.addVertex(x, y, z, color, u, v, overlayCoords, lightCoords, nx, ny, nz);
            return;
        }
        qx[filled] = x;
        qy[filled] = y;
        qz[filled] = z;
        qc[filled] = color;
        qu[filled] = u;
        qv[filled] = v;
        qo[filled] = overlayCoords;
        if (++filled < 4) return;
        filled = 0;
        float ax = qx[1] - qx[0], ay = qy[1] - qy[0], az = qz[1] - qz[0], bx = qx[2] - qx[0], by = qy[2] - qy[0], bz = qz[2] - qz[0];
        float fx = ay * bz - az * by, fy = az * bx - ax * bz, fz = ax * by - ay * bx, len = (float) Math.sqrt(fx * fx + fy * fy + fz * fz);
        if (len > 1e-6f) {
            fx /= len;
            fy /= len;
            fz /= len;
            float lit = Math.max(0f, fx * sun[0] + fy * sun[1] + fz * sun[2]) + (fill == null ? 0f : Math.max(0f, fx * fill[0] + fy * fill[1] + fz * fill[2]));
            shade = Math.min(1f, 0.4f + 0.6f * lit);
        } else {
            shade = 1f;
        }
        for (int i = 0; i < 4; i++) VertexConsumer.super.addVertex(qx[i], qy[i], qz[i], qc[i], qu[i], qv[i], qo[i], 0, nx, ny, nz);
        shade = 1f;
    }

    @Override public VertexConsumer addVertex(float x, float y, float z) { delegate.addVertex(pose, x, y, z); return this; }

    @Override
    public VertexConsumer setColor(int r, int g, int b, int a) {
        if (shade >= 1f) delegate.setColor(r, g, b, a);
        else delegate.setColor((int) (r * shade), (int) (g * shade), (int) (b * shade), a);
        return this;
    }

    @Override
    public VertexConsumer setColor(int argb) {
        return setColor(argb >> 16 & 0xFF, argb >> 8 & 0xFF, argb & 0xFF, argb >>> 24);
    }

    @Override public VertexConsumer setUv(float u, float v) { delegate.setUv(u, v); return this; }

    @Override public VertexConsumer setUv1(int u, int v) { delegate.setUv1(u, v); return this; }

    @Override public VertexConsumer setUv2(int u, int v) { delegate.setUv2(FULL, FULL); return this; }

    @Override public VertexConsumer setUv3(float u, float v) { delegate.setUv3(u, v); return this; }

    @Override public VertexConsumer setNormal(float x, float y, float z) { delegate.setNormal(pose, x, y, z); return this; }

    @Override public VertexConsumer setLineWidth(float width) { delegate.setLineWidth(width); return this; }
}
