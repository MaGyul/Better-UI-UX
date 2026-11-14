package dev.magyul.betteruiux.core.mcv;

/**
 * <b>광산 수레</b>({@code minecart} 로 끝나는 엔티티)가 레일 위를 달리는 동작. 수레가 레일 칸에 있으면 보통의 이동·물리 대신 이것이 움직인다.
 *
 * <ul>
 *   <li>수레는 "지금 칸의 중심 → 다음 칸의 중심"을 따라 간다. 다음 칸은 레일 모양({@code shape})과 가던 방향으로 정한다:
 *       곧은 레일은 그대로, 굽은 레일은 꺾고, 오르막({@code ascending_*})은 한 칸 위/아래로 이어진다.</li>
 *   <li>속도(블록/틱): 평지는 조금씩 줄고(×0.997), 내리막은 빨라지고 오르막은 느려진다. 켜진 동력 레일은 0.04 씩 빨라지고(최대 0.4),
 *       꺼진 동력 레일은 멈춰 세운다. 속도가 0 이 되면 선다.</li>
 *   <li>시작: 스크립트의 {@code cart.setVelocity(dx, 0, dz)} 가 방향과 속도를 준다. 켜진 동력 레일 위에 서 있으면 레일이 뻗은 쪽으로 출발한다.</li>
 *   <li>다음 칸에 이어지는 레일이 없으면 그 칸의 끝에서 멈춘다(탈선해서 굴러가지 않는다).</li>
 * </ul>
 *
 * 레일의 모양은 블록 상태로 줄 수도 있고, {@code shape} 을 생략하면 이웃 레일에 맞춰 정해진다({@link #autoShape}). 화로·상자 수레의 고유 동작은 없다.
 */
final class McvMinecart {
    static final double MAX_SPEED = 0.4, BOOST = 0.04, FRICTION = 0.997, SLOPE = 0.0078;
    // 방향: 0 북(−z), 1 남(+z), 2 서(−x), 3 동(+x). 반대는 번호 ^ 1.
    private static final int[] DX = {0, 0, -1, 1}, DZ = {-1, 1, 0, 0};
    private static final String[] NAMES = {"north", "south", "west", "east"};

    private McvMinecart() { }

    /** 수레의 레일 위 상태. */
    static final class State {
        int cx, cy, cz, nx, ny, nz;                                   // 지금 칸과 다음 칸
        int heading = -1;                                             // 가는 방향(-1 = 아직 레일에 올라타지 않았다)
        double t, speed;                                              // 지금 칸 중심에서 다음 칸 중심까지의 진행도(0~1), 속도
        boolean hasNext;
    }

    static boolean isCart(McvEntity e) { return e.type().endsWith("minecart"); }

    static boolean isRail(McvBlock b) { return !b.isAir() && b.id().endsWith("rail"); }

    private static String shape(McvBlock b) { return b.state().getOrDefault("shape", "north_south"); }

    private static int dir(String name) {
        for (int i = 0; i < 4; i++) if (NAMES[i].equals(name)) return i;
        return -1;
    }

    /** 레일 칸의 두 끝: {방향, 그 끝이 올라가 있는지(0/1)} 둘. */
    private static int[][] ends(McvBlock rail) {
        String s = shape(rail);
        if (s.startsWith("ascending_")) {
            int up = dir(s.substring("ascending_".length()));
            return new int[][] {{up, 1}, {up ^ 1, 0}};
        }
        int sep = s.indexOf('_');
        int a = dir(s.substring(0, sep)), b = dir(s.substring(sep + 1));
        if (a < 0 || b < 0) return new int[][] {{0, 0}, {1, 0}};
        return new int[][] {{a, 0}, {b, 0}};
    }

    /** (x,y,z) 근처의 레일 칸(그 칸, 아래 칸). 없으면 null. */
    private static int[] railAt(McvWorld w, int x, int y, int z) {
        if (isRail(w.getBlock(x, y, z))) return new int[] {x, y, z};
        if (isRail(w.getBlock(x, y - 1, z))) return new int[] {x, y - 1, z};
        return null;
    }

    /** 레일 위에 있으면 한 틱 움직이고 true. 레일이 아니면 false(보통의 이동·물리가 처리한다). */
    static boolean tick(McvEntity e, McvWorld w, State s, double wantX, double wantZ) {
        if (s.heading < 0) {                                           // 레일에 올라탄다
            int[] at = railAt(w, (int) Math.floor(e.x()), (int) Math.floor(e.y() + 0.01), (int) Math.floor(e.z()));
            if (at == null) return false;
            s.cx = at[0];
            s.cy = at[1];
            s.cz = at[2];
            s.t = 0;
            s.speed = 0;
            s.hasNext = false;
            s.heading = ends(w.getBlock(s.cx, s.cy, s.cz))[0][0];
        }
        McvBlock rail = w.getBlock(s.cx, s.cy, s.cz);
        if (!isRail(rail)) {                                           // 밑의 레일이 없어졌다
            s.heading = -1;
            return false;
        }
        if (wantX != 0 || wantZ != 0) {                                // 스크립트가 민다: 레일이 뻗은 두 방향 중 가까운 쪽으로
            int[][] ends = ends(rail);
            double a = DX[ends[0][0]] * wantX + DZ[ends[0][0]] * wantZ, b = DX[ends[1][0]] * wantX + DZ[ends[1][0]] * wantZ;
            if (!s.hasNext || s.t == 0) {
                s.heading = a >= b ? ends[0][0] : ends[1][0];
                s.hasNext = false;
            } else if (DX[s.heading] * wantX + DZ[s.heading] * wantZ < 0) {   // 칸 사이를 달리는 중에 반대로 밀었다: 온 칸 쪽으로 되돌아간다
                int tx = s.cx, ty = s.cy, tz = s.cz;
                s.cx = s.nx;
                s.cy = s.ny;
                s.cz = s.nz;
                s.nx = tx;
                s.ny = ty;
                s.nz = tz;
                s.t = 1 - s.t;
                s.heading ^= 1;
            }
            s.speed = Math.min(MAX_SPEED, Math.hypot(wantX, wantZ));
        }
        boolean powered = rail.id().endsWith("powered_rail");
        if (powered) {
            if ("true".equals(rail.state().get("powered"))) s.speed = Math.min(MAX_SPEED, s.speed + BOOST);
            else s.speed = s.speed < 0.03 ? 0 : s.speed * 0.5;
        } else {
            s.speed *= FRICTION;
        }
        if (s.hasNext) s.speed += (s.cy - s.ny) * SLOPE;               // 내리막은 빨라지고 오르막은 느려진다
        if (s.speed < 0 && s.hasNext) {                                // 오르막에서 힘이 다했다: 되돌아 내려간다
            int tx = s.cx, ty = s.cy, tz = s.cz;
            s.cx = s.nx;
            s.cy = s.ny;
            s.cz = s.nz;
            s.nx = tx;
            s.ny = ty;
            s.nz = tz;
            s.t = 1 - s.t;
            s.heading ^= 1;
            s.speed = -s.speed;
        }
        if (s.speed < 1e-4) s.speed = 0;
        double left = s.speed;
        for (int guard = 0; left > 0 && guard < 8; guard++) {
            if (!s.hasNext && !findNext(w, s)) {                       // 이어지는 레일이 없다: 여기서 선다
                s.speed = 0;
                break;
            }
            double room = 1 - s.t;
            if (left < room) {
                s.t += left;
                left = 0;
            } else {
                left -= room;
                s.cx = s.nx;
                s.cy = s.ny;
                s.cz = s.nz;
                s.t = 0;
                s.hasNext = false;
            }
        }
        double fx = s.cx + 0.5, fy = height(w, s.cx, s.cy, s.cz), fz = s.cz + 0.5, rise = 0;
        if (s.hasNext) {
            rise = height(w, s.nx, s.ny, s.nz) - fy;
            fx += (s.nx - s.cx) * s.t;
            fz += (s.nz - s.cz) * s.t;
            fy += rise * s.t;
        } else if (shape(rail).startsWith("ascending_")) {
            rise = ends(rail)[0][0] == s.heading ? 1 : -1;              // 오르막 칸에 서 있을 때도 경사(45도)만큼 기울어 있다
        }
        // 수레 모델은 길이 방향이 x 축이다: 바닐라는 수레의 yaw 를 atan2(dz, dx) 로 둔다(동 0, 남 90, 서 180, 북 −90).
        // 보통 엔티티의 yaw(남 0, 서 90 ...)를 그대로 쓰면 수레가 레일에 가로로 놓인다.
        float yaw = switch (s.heading) {
            case 0 -> -90f;
            case 1 -> 90f;
            case 2 -> 180f;
            default -> 0f;
        };
        e.rideTo(fx, fy, fz, yaw, (float) Math.toDegrees(Math.atan(rise)));
        return true;
    }

    // ---- 레일의 자동 모양 ----

    /**
     * 모양({@code shape})을 주지 않은 레일이 가져야 할 모양: 이웃 레일(같은 높이, 한 칸 위, 한 칸 아래)이 있는 방향으로 이어지게 한다.
     * 맞은편 둘이면 곧게, 직각 둘이면 굽게(동력·감지 레일은 굽지 않는다), 한 칸 위의 레일로 이어지면 오르막. 이웃이 없으면 남북.
     */
    static String autoShape(McvWorld w, int x, int y, int z, McvBlock rail) {
        boolean[] at = new boolean[4], up = new boolean[4];
        for (int d = 0; d < 4; d++) {
            int nx = x + DX[d], nz = z + DZ[d];
            up[d] = isRail(w.getBlock(nx, y + 1, nz));
            at[d] = up[d] || isRail(w.getBlock(nx, y, nz)) || isRail(w.getBlock(nx, y - 1, nz));
        }
        boolean curves = rail.id().equals("minecraft:rail");
        boolean ns = at[0] || at[1], ew = at[2] || at[3];
        if (curves && ns && ew && !(at[0] && at[1]) && !(at[2] && at[3])) {      // 직각으로 두 방향: 굽은 레일
            return NAMES[at[0] ? 0 : 1] + "_" + NAMES[at[3] ? 3 : 2];
        }
        int countX = (at[2] ? 1 : 0) + (at[3] ? 1 : 0), countZ = (at[0] ? 1 : 0) + (at[1] ? 1 : 0);
        boolean alongX = countX > 0 && countX >= countZ;               // 양쪽 축에 다 이웃이 있으면 이웃이 많은 축으로(같으면 동서)
        if (alongX) return up[3] ? "ascending_east" : up[2] ? "ascending_west" : "east_west";
        return up[0] ? "ascending_north" : up[1] ? "ascending_south" : "north_south";
    }

    /** 수레가 그 레일 칸의 중심에 있을 때의 높이(오르막 레일은 칸의 가운데가 반 칸 높다). */
    private static double height(McvWorld w, int x, int y, int z) {
        McvBlock b = w.getBlock(x, y, z);
        return y + (isRail(b) && shape(b).startsWith("ascending_") ? 0.5 : 0) + 0.0625;
    }

    /** 지금 칸에서 가던 방향으로 이어지는 다음 레일 칸을 찾는다. */
    private static boolean findNext(McvWorld w, State s) {
        int[][] ends = ends(w.getBlock(s.cx, s.cy, s.cz));
        int out = -1, rise = 0;
        if (ends[0][0] == s.heading) {
            out = ends[0][0];
            rise = ends[0][1];
        } else if (ends[1][0] == s.heading) {
            out = ends[1][0];
            rise = ends[1][1];
        } else if (ends[0][0] == (s.heading ^ 1)) {                    // 굽은 레일: 들어온 쪽의 반대 끝으로 나간다
            out = ends[1][0];
            rise = ends[1][1];
        } else if (ends[1][0] == (s.heading ^ 1)) {
            out = ends[0][0];
            rise = ends[0][1];
        }
        if (out < 0) return false;
        int x = s.cx + DX[out], z = s.cz + DZ[out];
        int[] candidates = rise == 1 ? new int[] {s.cy + 1} : new int[] {s.cy, s.cy - 1};
        for (int y : candidates) {
            McvBlock next = w.getBlock(x, y, z);
            if (!isRail(next)) continue;
            boolean joins = false;                                     // 다음 레일이 이쪽으로 끝을 내밀고 있어야 한다
            for (int[] end : ends(next)) if (end[0] == (out ^ 1)) joins = true;
            if (!joins) continue;
            s.nx = x;
            s.ny = y;
            s.nz = z;
            s.heading = out;
            s.hasNext = true;
            return true;
        }
        return false;
    }
}
