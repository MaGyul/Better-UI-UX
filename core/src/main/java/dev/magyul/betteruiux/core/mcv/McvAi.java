package dev.magyul.betteruiux.core.mcv;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Random;

/**
 * 엔티티의 <b>길찾기와 어슬렁거리기</b>(엔티티 동작 3단계). 바닐라의 Goal/PathNavigation 은 쓰지 않는다: {@code Mob.serverAiStep} 이
 * {@code ServerLevel} 로 강제 형변환하므로 서버 없이(클라이언트의 가상 레벨에서)는 돌릴 수 없다. 대신 같은 모양의 동작을 데이터 모델 위에서 직접 한다.
 *
 * <ul>
 *   <li><b>길찾기</b>({@link #find}): 블록 격자 위의 A*. 설 수 있는 칸(아래가 꽉 찬 블록이거나 반블록 위, 머리 위가 비어 있음)만 지나고,
 *       한 칸 높이는 뛰어오르고(1.2 까지) 세 칸까지 내려간다. 물·용암과 보기 영역 밖은 피한다. 대각선은 평지에서 모서리를 끼지 않을 때만.</li>
 *   <li><b>사다리·덩굴</b>은 위아래로 오르내리는 길이 되고(꼭대기에서는 옆 바닥으로 뛰어 올라선다), <b>물</b>은 땅으로 가는 길이 없을 때만 수면을 헤엄쳐 건넌다.</li>
 *   <li>서 있는 동안 가까운 엔티티를 가끔 바라보고, 양은 가끔 발밑의 풀을 뜯는다({@code aiEat = false} 로 끔).</li>
 *   <li><b>문</b>: 나무 문과 울타리 문은 지나갈 수 있는 칸으로 보고, 앞에 닫힌 문이 있으면 열고 지나간 뒤 닫는다(철문은 못 연다).</li>
 *   <li><b>따라가기</b>: 다음 칸 중심을 향해 가로로 걷고(높이는 물리가 정한다), 다음 칸이 높으면 뛴다. 한참 못 나아가면 길을 버린다.</li>
 *   <li><b>따라가기/피하기</b>({@code entity.follow(other)}, {@code entity.avoid(other)}): 반 초마다 상대의 자리로(또는 반대쪽으로) 길을 다시 찾는다.
 *       따라갈 때는 정한 거리 안에 들어오면 서서 상대를 바라보고, 피할 때는 그 거리 안에 상대가 있을 때만 달아난다.</li>
 *   <li><b>공격</b>({@code entity.attack(other)}): 따라가서 닿으면 1초에 한 번 때린다(상대가 빨갛게 번쩍이고 밀려난다).
 *       <b>먹이 따라가기</b>({@code entity.tempt(mannequin, item)}): 마네킹이 주 손에 그 아이템을 들고 있는 동안만 따라간다.</li>
 *   <li><b>어슬렁거리기</b>({@code entity.ai = true}): 바닐라 동물처럼 가끔(평균 120틱에 한 번) 집 주변의 설 수 있는 칸을 골라 걸어가고,
 *       서 있는 동안 가끔 고개를 돌린다. 집({@code ai} 를 켠 자리)에서 {@code aiRange}(기본 16) 블록 밖으로는 나가지 않는다.</li>
 * </ul>
 *
 * 난수는 엔티티마다 따로이고 {@code aiSeed} 필드를 주면 늘 같은 행동을 한다.
 */
final class McvAi {
    static final int MAX_RANGE = 32, MAX_NODES = 3000, STUCK_TICKS = 40, STROLL_INTERVAL = 120, LOOK_INTERVAL = 50;
    static final int CHASE_INTERVAL = 10, EAT_INTERVAL = 400;
    static final double FLEE_STEP = 6;
    static final double DEFAULT_SPEED = 1.4, DEFAULT_RANGE = 16, MAX_JUMP = 1.2, MAX_DROP = 3;
    private static final double EPS = 1e-6;
    private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    /** 따라갈 길: 칸 중심(발 높이)의 목록. */
    static final class Path {
        final double[] xs, ys, zs;
        int index;
        double speed;                                                 // 블록/틱
        private double best = Double.MAX_VALUE;                       // 지금 칸까지 가장 가까웠던 거리
        private int stuck;

        Path(double[] xs, double[] ys, double[] zs) {
            this.xs = xs;
            this.ys = ys;
            this.zs = zs;
        }

        int length() { return xs.length; }
    }

    private final McvEntity e;
    private final Random random;
    private int lookTicks;

    McvAi(McvEntity e) {
        this.e = e;
        Object seed = e.getField("aiSeed");
        this.random = new Random(seed instanceof Number n ? n.longValue() * 31 + e.id() : System.nanoTime() ^ e.id() * 0x9E3779B97F4A7C15L);
    }

    /** 한 틱. 이번 틱에 가로로 가려는 이동량 {dx, dz} 를 돌려준다(실제 이동과 충돌은 물리가 한다). */
    double[] tick(McvWorld w, boolean wander) {
        if (e.followId != 0) chase(w);
        Path p = e.path;
        if (p == null) {
            if (wander && e.followId == 0) idle(w);
            return new double[] {0, 0};
        }
        if (lookTicks > 0) {                                           // 걷기 시작하면 고개는 다시 앞을 본다
            lookTicks = 0;
            e.clearHead();
        }
        useDoors(w, p);
        boolean ladder = climbable(w.getBlock((int) Math.floor(e.x()), (int) Math.floor(e.y() + 0.01), (int) Math.floor(e.z())));
        double tx = p.xs[p.index], tz = p.zs[p.index];
        double dx = tx - e.x(), dz = tz - e.z(), d = Math.hypot(dx, dz);
        // 이 칸에 닿았다: 다음 칸으로(사다리에서는 높이도 맞아야 닿은 것이다)
        while (d <= Math.max(p.speed, 0.05) && p.index < p.length() - 1 && !(ladder && Math.abs(p.ys[p.index] - e.y()) > 0.3)) {
            p.index++;
            p.best = Double.MAX_VALUE;
            p.stuck = 0;
            tx = p.xs[p.index];
            tz = p.zs[p.index];
            dx = tx - e.x();
            dz = tz - e.z();
            d = Math.hypot(dx, dz);
        }
        if (p.index == p.length() - 1 && d <= Math.max(p.speed, 0.05)) {                            // 마지막 칸: 남은 만큼 가고 끝
            e.path = null;
            return new double[] {dx, dz};
        }
        double rise = p.ys[p.index] - e.y();
        e.setClimb(ladder ? rise > 0.05 ? 1 : rise < -0.05 ? -1 : 0 : 0);   // 사다리: 다음 칸의 높이 쪽으로 오르내린다
        double progress = ladder ? Math.hypot(d, rise) : d;
        if (progress < p.best - 0.01) {
            p.best = progress;
            p.stuck = 0;
        } else if (++p.stuck > STUCK_TICKS) {                          // 막혔다(너무 큰 몸, 바뀐 지형 ...): 길을 버린다
            e.path = null;
            return new double[] {0, 0};
        }
        boolean leaving = ladder && d > 0.3;                           // 사다리 꼭대기에서 옆의 바닥으로 넘어갈 때는 뛰어서 올라선다
        if (rise > McvPhysics.STEP_HEIGHT && (e.onGround() || e.inFluid() || leaving)) e.jump();
        if (d < 1e-9) return new double[] {0, 0};
        double step = Math.min(p.speed, d);
        return new double[] {dx / d * step, dz / d * step};
    }

    /** 붙잡고 오르내릴 수 있는 블록(사다리, 덩굴, 비계). */
    static boolean climbable(McvBlock b) {
        if (b.isAir()) return false;
        String id = b.id();
        return id.endsWith(":ladder") || id.endsWith("vine") || id.endsWith("_vines") || id.endsWith("_vines_plant") || id.endsWith(":scaffolding");
    }

    /** 손으로 열 수 있는 문(나무 문, 울타리 문). 철문은 아니다. */
    static boolean opensByHand(McvBlock b) {
        String id = b.id();
        return (id.endsWith("_door") || id.endsWith("_fence_gate")) && !id.contains("iron_");
    }

    private int[] openedDoor;                                          // 지나가려고 연 문(지나가면 닫는다)

    /** 다음에 갈 칸에 닫힌 문이 있으면 열고, 열어 둔 문에서 멀어지면 닫는다(바닐라 주민처럼). */
    private void useDoors(McvWorld w, Path p) {
        if (openedDoor != null && Math.hypot(e.x() - (openedDoor[0] + 0.5), e.z() - (openedDoor[2] + 0.5)) > 1.6) {
            McvBlock b = w.getBlock(openedDoor[0], openedDoor[1], openedDoor[2]);
            if (opensByHand(b) && "true".equals(b.state().get("open"))) w.interact(openedDoor[0], openedDoor[1], openedDoor[2]);
            openedDoor = null;
        }
        int x = (int) Math.floor(p.xs[p.index]), y = (int) Math.floor(p.ys[p.index] + 1e-6), z = (int) Math.floor(p.zs[p.index]);
        McvBlock door = w.getBlock(x, y, z);
        if (opensByHand(door) && !"true".equals(door.state().get("open")) && Math.hypot(e.x() - (x + 0.5), e.z() - (z + 0.5)) < 1.6) {
            w.interact(x, y, z);
            openedDoor = new int[] {x, y, z};
        }
    }

    private int chaseTicks, attackCooldown;

    /** 따라가기/피하기: {@value #CHASE_INTERVAL}틱마다 상대의 지금 위치로 길을 다시 잡는다. */
    private void chase(McvWorld w) {
        McvEntity target = w.entityOrNull(e.followId);
        if (target == null) {                                          // 상대가 없어졌다
            e.followId = 0;
            e.path = null;
            return;
        }
        double dx = target.x() - e.x(), dz = target.z() - e.z(), dist = Math.hypot(dx, dz);
        boolean near = dist <= e.followDistance;
        if (e.temptItem != null && !e.temptItem.equals(target.mannequinState().get("equip.mainhand"))) {   // 먹이를 들고 있지 않다: 관심 없음
            e.path = null;
            return;
        }
        if (!e.flee && near) {                                         // 충분히 가까우면 서서 바라본다
            e.path = null;
            e.lookAt(target.x(), target.y() + target.bodyHeight() * 0.85, target.z(), e.bodyHeight() * 0.85);
            lookTicks = 0;
            if (e.attack && attackCooldown-- <= 0) {                   // 닿았다: 1초에 한 번 때린다
                attackCooldown = 20;
                w.hurtEntity(target.id(), e.id(), e.getField("attackDamage") instanceof Number n ? n.doubleValue() : 1);
                if (target.deadFor(w.tickCount()) >= 0) {              // 쓰러뜨렸다: 그만 쫓는다
                    e.followId = 0;
                    return;
                }
                e.swing(false, w.tickCount());                         // 팔이 있는 몹과 철 골렘은 휘두르는 동작을 한다
                if (McvMannequin.TYPE.equals(e.type())) {              // 마네킹은 팔을 휘두른다
                    e.mannequinState().put("swingHand", "main");
                    e.mannequinState().put("swingStart", (double) w.tickCount());
                    e.mannequinState().remove("swingFixed");
                }
            }
            return;
        }
        if (e.flee && !near) return;                                   // 멀리 있으면 신경 쓰지 않는다(가던 길은 마저 간다)
        if (chaseTicks-- > 0 && e.path != null) return;
        if (!w.claimAiSearch()) return;
        chaseTicks = CHASE_INTERVAL;
        double tx = target.x(), ty = target.y(), tz = target.z();
        if (e.flee) {                                                  // 상대의 반대쪽으로 몇 칸(막혀 있으면 조금 비튼 방향도 본다)
            double ux = dist < 1e-6 ? 1 : -dx / dist, uz = dist < 1e-6 ? 0 : -dz / dist;
            Path away = null;
            for (double turn : new double[] {0, 0.8, -0.8, 1.6, -1.6}) {
                double c = Math.cos(turn), s = Math.sin(turn);
                away = find(w, e.x(), e.y(), e.z(), e.x() + (ux * c - uz * s) * FLEE_STEP, e.y(), e.z() + (ux * s + uz * c) * FLEE_STEP,
                        e.bodyWidth(), e.bodyHeight(), MAX_RANGE);
                if (away != null) break;
            }
            if (away != null) setPath(w, away);
            return;
        }
        Path to = find(w, e.x(), e.y(), e.z(), tx, ty, tz, e.bodyWidth(), e.bodyHeight(), MAX_RANGE);
        if (to != null) setPath(w, to);
    }

    private void setPath(McvWorld w, Path p) {
        p.speed = e.followSpeed / Math.max(1f, w.tickRate());
        e.path = p;
    }

    /** 서 있는 동안: 가끔 새 목적지를 골라 걸어가고, 가끔 고개를 돌린다. */
    private void idle(McvWorld w) {
        if (lookTicks > 0 && --lookTicks == 0) e.clearHead();
        double[] home = e.home();
        if (random.nextInt(STROLL_INTERVAL) == 0 && w.claimAiSearch()) {
            double range = Math.min(MAX_RANGE, number("aiRange", DEFAULT_RANGE));
            for (int tries = 0; tries < 10; tries++) {
                double tx = e.x() + random.nextInt(21) - 10, ty = e.y() + random.nextInt(7) - 3, tz = e.z() + random.nextInt(21) - 10;
                if (Math.abs(tx - home[0]) > range || Math.abs(tz - home[2]) > range) continue;
                Path found = find(w, e.x(), e.y(), e.z(), tx, ty, tz, e.bodyWidth(), e.bodyHeight(), MAX_RANGE);
                if (found == null) continue;
                found.speed = number("aiSpeed", DEFAULT_SPEED) / Math.max(1f, w.tickRate());
                e.path = found;
                return;
            }
        } else if (lookTicks == 0 && random.nextInt(LOOK_INTERVAL) == 0) {
            McvEntity near = random.nextBoolean() ? nearest(w, 6) : null;   // 절반은 가까운 엔티티를 바라본다(바닐라 LookAtPlayerGoal 처럼)
            if (near != null) e.lookAt(near.x(), near.y() + near.bodyHeight() * 0.85, near.z(), e.bodyHeight() * 0.85);
            else e.setHead(e.yaw() + random.nextInt(121) - 60, 0);
            lookTicks = 20 + random.nextInt(20);
        } else if (e.type().equals("minecraft:sheep") && random.nextInt(EAT_INTERVAL) == 0 && !Boolean.FALSE.equals(e.getField("aiEat"))) {
            eatGrass(w);
        }
    }

    private McvEntity nearest(McvWorld w, double range) {
        McvEntity best = null;
        double bestDist = range;
        for (McvEntity o : w.entityValues()) {
            if (o == e) continue;
            double dist = Math.sqrt(Math.pow(o.x() - e.x(), 2) + Math.pow(o.y() - e.y(), 2) + Math.pow(o.z() - e.z(), 2));
            if (dist < bestDist) {
                best = o;
                bestDist = dist;
            }
        }
        return best;
    }

    /** 양: 발밑의 풀을 뜯는다(키 작은 풀은 없어지고 잔디 블록은 흙이 된다). */
    private void eatGrass(McvWorld w) {
        int x = (int) Math.floor(e.x()), y = (int) Math.floor(e.y() + 0.01), z = (int) Math.floor(e.z());
        McvBlock at = w.getBlock(x, y, z), below = w.getBlock(x, y - 1, z);
        try {
            if (at.id().equals("minecraft:short_grass")) w.setBlock(x, y, z, McvBlock.AIR);
            else if (below.id().equals("minecraft:grass_block")) w.setBlock(x, y - 1, z, McvBlock.parse("dirt", null));
            else return;
        } catch (IllegalArgumentException ignored) {
            return;
        }
        e.setHead(e.yaw(), 60);                                         // 고개를 숙인다
        lookTicks = 30;
    }

    private double number(String field, double fallback) {
        return e.getField(field) instanceof Number n && n.doubleValue() > 0 ? n.doubleValue() : fallback;
    }

    // ---- 길찾기 ----

    /** 한 번의 탐색에서 쓰는 지형 읽기(설 수 있는 높이를 칸마다 한 번만 계산한다). */
    private static final class Terrain {
        final McvWorld w;
        final McvCollisionShapes shapes;
        final double height;
        final int margin;                                             // 몸이 칸 하나보다 넓으면 옆으로 더 비어 있어야 하는 칸 수
        final Map<Long, Double> stand = new HashMap<>();
        boolean water;                                                // 물 위(수면)도 지나갈 수 있는 칸으로 본다(땅으로 길이 없을 때만 켠다)

        Terrain(McvWorld w, double width, double height) {
            this.w = w;
            this.shapes = w.collisionShapes();
            this.height = height;
            this.margin = width <= 1.0 ? 0 : (int) Math.ceil((width - 1.0) / 2 - EPS);
        }

        /** 넓은 몸(폭 1 초과)이 이 칸 중심에 설 때 옆 칸의 벽에 끼지 않는지: 발 위 0.6(오를 수 있는 높이)부터 머리까지 비어 있어야 한다. */
        private boolean roomAround(int x, int z, double feet) {
            int from = (int) Math.floor(feet + McvPhysics.STEP_HEIGHT + EPS), to = (int) Math.floor(feet + height - EPS);
            for (int dx = -margin; dx <= margin; dx++) {
                for (int dz = -margin; dz <= margin; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    for (int c = from; c <= to; c++) if (!open(x + dx, c, z + dz)) return false;
                }
            }
            return true;
        }

        /** 블록의 충돌 상자 중 가장 높은 윗면(0~1.5). 막지 않으면 0. */
        double top(McvBlock b) {
            if (b.isAir() || McvFluids.isFluid(b) || opensByHand(b) || climbable(b)) return 0;   // 나무 문·울타리 문은 열고 지나간다, 사다리는 막지 않는다
            if (shapes == null) return 1;
            double top = 0;
            for (double[] s : shapes.boxes(b)) top = Math.max(top, s[4]);
            return top;
        }

        boolean open(int x, int y, int z) { return top(w.getBlock(x, y, z)) == 0; }

        /** 이 칸에 섰을 때 발의 높이. 설 수 없으면 NaN. */
        double stand(int x, int y, int z) {
            if (x < 0 || z < 0 || y < 0 || x >= w.sizeX() || z >= w.sizeZ() || y > w.sizeY()) return Double.NaN;
            long k = McvWorld.key(x, y, z);
            Double cached = stand.get(k);
            if (cached == null) {
                cached = compute(x, y, z);
                stand.put(k, cached);
            }
            return cached;
        }

        private double compute(int x, int y, int z) {
            McvBlock b = w.getBlock(x, y, z);
            if (McvFluids.isFluid(b)) {                                // 헤엄: 수면 칸(위가 물이 아닌 물)에 0.4 쯤 잠겨 뜬다
                if (!water || !b.id().equals("minecraft:water") || McvFluids.isFluid(w.getBlock(x, y + 1, z))) return Double.NaN;
                double float0 = y + McvFluids.surface(w, x, y, z) - McvPhysics.SWIM_DEPTH;
                if (!w.inView(x + 0.5, float0, z + 0.5)) return Double.NaN;
                for (int c = y + 1; c <= (int) Math.floor(float0 + height - EPS); c++) if (!open(x, c, z)) return Double.NaN;
                return float0;
            }
            double top = top(b), feet;
            if (climbable(b)) {
                feet = y;                                              // 사다리 칸: 바닥이 없어도 매달려 있을 수 있다
            } else if (top == 0) {
                if (y == 0) return Double.NaN;                         // 월드 아래는 바닥이 없다
                McvBlock below = w.getBlock(x, y - 1, z);
                double bt = top(below);
                if (bt < 1 - EPS) return Double.NaN;                   // 받쳐 주는 블록이 없다(반블록 위는 그 칸에서 선다)
                feet = y + bt - 1;
            } else if (top <= 0.5 + EPS) {
                feet = y + top;                                        // 반블록·카펫 위
            } else {
                return Double.NaN;
            }
            if (!w.inView(x + 0.5, feet, z + 0.5)) return Double.NaN;
            for (int c = y + 1; c <= (int) Math.floor(feet + height - EPS); c++) if (!open(x, c, z)) return Double.NaN;
            if (margin > 0 && !roomAround(x, z, feet)) return Double.NaN;
            return feet;
        }

        /** 이 칸 높이에서 몸이 지나갈 수 있는지(내려갈 때 가장자리 밖으로 걸어 나갈 수 있어야 한다). */
        boolean bodyClear(int x, int y, int z) {
            if (x < 0 || z < 0 || x >= w.sizeX() || z >= w.sizeZ()) return false;
            for (int c = y; c <= (int) Math.floor(y + height - EPS); c++) {
                McvBlock b = w.getBlock(x, c, z);
                if (McvFluids.isFluid(b) && !water || top(b) != 0) return false;
            }
            return true;
        }
    }

    private static final class Node implements Comparable<Node> {
        final int x, y, z;
        final double feet;
        double g, f;
        Node parent;
        boolean closed;

        Node(int x, int y, int z, double feet) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.feet = feet;
        }

        @Override
        public int compareTo(Node o) { return Double.compare(f, o.f); }
    }

    /**
     * (sx,sy,sz) 에서 (tx,ty,tz) 가 있는 칸까지의 길. 시작·목표가 설 수 없는 칸이면 바로 아래(목표는 위 2칸까지도)에서 설 수 있는 칸을 찾는다.
     * 길이 없거나 {@value #MAX_NODES}칸을 넘게 뒤져야 하면 null.
     */
    static Path find(McvWorld w, double sx, double sy, double sz, double tx, double ty, double tz, double height, int range) {
        return find(w, sx, sy, sz, tx, ty, tz, 0.6, height, range);
    }

    /** 몸 폭까지 본 길찾기: 폭이 한 칸을 넘는 몸은 양옆 칸도 비어 있는 곳으로만 다닌다. */
    static Path find(McvWorld w, double sx, double sy, double sz, double tx, double ty, double tz, double width, double height, int range) {
        Path land = search(w, sx, sy, sz, tx, ty, tz, width, height, range, false);
        return land != null ? land : search(w, sx, sy, sz, tx, ty, tz, width, height, range, true);   // 땅으로 못 가면 헤엄쳐 가는 길을 찾는다
    }

    private static Path search(McvWorld w, double sx, double sy, double sz, double tx, double ty, double tz, double width, double height, int range,
                               boolean water) {
        Terrain t = new Terrain(w, width, height);
        t.water = water;
        int[] start = standable(t, (int) Math.floor(sx), (int) Math.floor(sy + 0.01), (int) Math.floor(sz), 3, 0);
        int[] goal = standable(t, (int) Math.floor(tx), (int) Math.floor(ty + 0.01), (int) Math.floor(tz), 4, 2);
        if (start == null || goal == null) return null;
        if (Math.abs(goal[0] - start[0]) > range || Math.abs(goal[2] - start[2]) > range) return null;
        Map<Long, Node> nodes = new HashMap<>();
        PriorityQueue<Node> open = new PriorityQueue<>();
        Node first = new Node(start[0], start[1], start[2], t.stand(start[0], start[1], start[2]));
        first.f = dist(first, goal);
        nodes.put(McvWorld.key(first.x, first.y, first.z), first);
        open.add(first);
        int expanded = 0;
        while (!open.isEmpty()) {
            Node n = open.poll();
            if (n.closed) continue;
            n.closed = true;
            if (n.x == goal[0] && n.y == goal[1] && n.z == goal[2]) return build(n);
            if (++expanded > MAX_NODES) return null;
            for (int[] d : DIRS) {
                int nx = n.x + d[0], nz = n.z + d[1];
                if (Math.abs(nx - start[0]) > range || Math.abs(nz - start[2]) > range) continue;
                boolean diagonal = d[0] != 0 && d[1] != 0;
                int ny = neighbor(t, n, nx, nz, diagonal);
                if (ny < 0) continue;
                double feet = t.stand(nx, ny, nz), dy = feet - n.feet;
                double cost = (diagonal ? 1.41421356 : 1.0) + (Math.abs(dy) > McvPhysics.STEP_HEIGHT ? 0.5 + Math.abs(dy) * 0.25 : 0)
                        + (McvFluids.isFluid(w.getBlock(nx, ny, nz)) ? 3 : 0);          // 헤엄은 느리다
                visit(nodes, open, n, nx, ny, nz, feet, cost, goal);
            }
            for (int up = -1; up <= 1; up += 2) {                      // 사다리: 위아래 칸
                int ny = n.y + up;
                if (ny < 0 || ny >= w.sizeY() || !climbable(w.getBlock(n.x, ny, n.z))) continue;
                if (up > 0 && !climbable(w.getBlock(n.x, n.y, n.z)) && Math.abs(n.feet - n.y) > 0.01) continue;
                double feet = t.stand(n.x, ny, n.z);
                if (!Double.isNaN(feet)) visit(nodes, open, n, n.x, ny, n.z, feet, 1.5, goal);
            }
        }
        return null;
    }

    private static void visit(Map<Long, Node> nodes, PriorityQueue<Node> open, Node from, int x, int y, int z, double feet, double cost, int[] goal) {
        long k = McvWorld.key(x, y, z);
        Node m = nodes.get(k);
        if (m == null) {
            m = new Node(x, y, z, feet);
            m.g = Double.MAX_VALUE;
            nodes.put(k, m);
        }
        if (m.closed || from.g + cost >= m.g) return;
        m.g = from.g + cost;
        m.f = m.g + dist(m, goal);
        m.parent = from;
        open.add(m);                                                   // 낡은 항목은 꺼낼 때 closed 로 걸러진다
    }

    /** 이웃 기둥 (nx,nz) 에서 갈 수 있는 칸의 y. 없으면 -1. */
    private static int neighbor(Terrain t, Node n, int nx, int nz, boolean diagonal) {
        if (diagonal) {                                                // 모서리를 끼고 돌지 않는다: 양옆과 목표가 모두 같은 높이의 평지
            double a = t.stand(nx, n.y, n.z), b = t.stand(n.x, n.y, nz), c = t.stand(nx, n.y, nz);
            return Math.abs(a - n.feet) < 0.01 && Math.abs(b - n.feet) < 0.01 && Math.abs(c - n.feet) < 0.01 ? n.y : -1;
        }
        double up = t.stand(nx, n.y + 1, nz);                          // 한 칸 위로(뛰어오른다): 지금 자리의 머리 위가 비어 있어야 한다
        if (!Double.isNaN(up) && up - n.feet <= MAX_JUMP && t.open(n.x, (int) Math.floor(n.feet + t.height + 1 - EPS), n.z)) return n.y + 1;
        double same = t.stand(nx, n.y, nz);
        if (!Double.isNaN(same)) return same - n.feet <= MAX_JUMP ? n.y : -1;
        if (!t.bodyClear(nx, n.y, nz)) return -1;                      // 막혀 있다(벽)
        for (int y = n.y - 1; y >= 0 && n.feet - y <= MAX_DROP + 1; y--) {
            double feet = t.stand(nx, y, nz);
            if (!Double.isNaN(feet)) return n.feet - feet <= MAX_DROP ? y : -1;
            if (!t.open(nx, y, nz) || McvFluids.isFluid(t.w.getBlock(nx, y, nz))) return -1;   // 설 수 없는 것 위로(또는 유체로)는 내려가지 않는다
        }
        return -1;
    }

    private static int[] standable(Terrain t, int x, int y, int z, int down, int up) {
        for (int dy = 0; dy <= down; dy++) if (!Double.isNaN(t.stand(x, y - dy, z))) return new int[] {x, y - dy, z};
        for (int dy = 1; dy <= up; dy++) if (!Double.isNaN(t.stand(x, y + dy, z))) return new int[] {x, y + dy, z};
        return null;
    }

    private static double dist(Node n, int[] goal) {
        double dx = n.x - goal[0], dy = n.y - goal[1], dz = n.z - goal[2];
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static Path build(Node end) {
        List<Node> list = new ArrayList<>();
        for (Node n = end; n != null; n = n.parent) list.add(n);
        int len = list.size();
        double[] xs = new double[len], ys = new double[len], zs = new double[len];
        for (int i = 0; i < len; i++) {
            Node n = list.get(len - 1 - i);
            xs[i] = n.x + 0.5;
            ys[i] = n.feet;
            zs[i] = n.z + 0.5;
        }
        Path p = new Path(xs, ys, zs);
        if (len > 1) p.index = 1;                                      // 첫 칸은 지금 서 있는 칸이다
        return p;
    }
}
