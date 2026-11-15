package dev.magyul.betteruiux.core.mcv;

import dev.magyul.betteruiux.core.i18n.I18n;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/** 가상 월드에 소환된 엔티티의 데이터 모델(렌더 스레드의 실제 엔티티 객체와는 저널로 동기화된다). */
public final class McvEntity {
    public static final int MAX_FIELDS = 32, MAX_STRING = 256, MAX_NBT = 4096, MAX_PENDING_NBT = 16;
    private static final Pattern TYPE = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final Pattern FIELD = Pattern.compile("[A-Za-z][A-Za-z0-9_]{0,31}");

    private final int id;
    private final String type;
    private volatile double x, y, z;
    private volatile float yaw, pitch;
    private final Map<String, Object> fields = new ConcurrentHashMap<>();
    private volatile double bbWidth, bbHeight;                       // 0 = 아직 렌더러가 크기를 알려 주지 않았다(맞힐 수 없다)
    private final java.util.concurrent.ConcurrentLinkedQueue<String> pendingNbt = new java.util.concurrent.ConcurrentLinkedQueue<>();
    private volatile String nbtSnapshot;

    McvEntity(int id, String type, double x, double y, double z) {
        this.id = id;
        this.type = type;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    static String normalizeType(String raw) {
        if (raw == null || raw.isBlank() || raw.length() > 128) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.entity_type_missing_or_too_long"));
        String t = raw.trim();
        if (!t.contains(":")) t = "minecraft:" + t;
        if (!TYPE.matcher(t).matches()) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.invalid_entity_type", raw));
        return t;
    }

    public int id() { return id; }

    public String type() { return type; }

    public double x() { return x; }

    public double y() { return y; }

    public double z() { return z; }

    public float yaw() { return yaw; }

    public float pitch() { return pitch; }

    public Map<String, Object> fields() { return Map.copyOf(fields); }

    private final Map<String, Object> mannequin = new ConcurrentHashMap<>();

    /** 마네킹 전용 설정({@link McvMannequin}): 백엔드가 그릴 때 플레이어 모델에 적용한다. 다른 엔티티에서는 비어 있다. */
    public Map<String, Object> mannequinState() { return mannequin; }

    /** 충돌 상자 크기(가로=세로 폭, 높이). 백엔드가 진짜 엔티티를 만든 뒤 알려 준다. 알려지기 전에는 {@link McvView#raycast} 가 맞히지 않는다. */
    public void setBounds(double width, double height) {
        this.bbWidth = width;
        this.bbHeight = height;
    }

    public double bbWidth() { return bbWidth; }

    public double bbHeight() { return bbHeight; }

    /** 스크립트가 요청한 NBT 병합(SNBT 글자)을 하나 꺼낸다(백엔드가 렌더 스레드에서 적용). 없으면 null. */
    public String pollPendingNbt() { return pendingNbt.poll(); }

    /** 밀려 있는 요청이 많으면 버린다(시뮬레이션이 넣는 요청: 스크립트 오류로 만들지 않는다). */
    void queueNbtQuietly(String snbt) {
        if (pendingNbt.size() < MAX_PENDING_NBT) pendingNbt.add(snbt);
    }

    void queueNbt(String snbt) {
        if (pendingNbt.size() >= MAX_PENDING_NBT) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.nbt_requests_backlog", MAX_PENDING_NBT));
        pendingNbt.add(snbt);
    }

    /** 백엔드가 마지막으로 본 진짜 엔티티의 NBT(SNBT). 만들어지기 전에는 null. */
    public String nbtSnapshot() { return nbtSnapshot; }

    public void setNbtSnapshot(String snbt) { this.nbtSnapshot = snbt; }

    void setPosition(double x, double y, double z) {
        synchronized (this) {
            this.x = this.prevX = x;
            this.y = this.prevY = y;
            this.z = this.prevZ = z;
            if (cart != null) cart.heading = -1;                     // 옮겨 놓은 자리의 레일에 다시 올라탄다
        }
    }

    private McvMinecart.State cart;                                  // 광산 수레의 레일 위 상태(수레가 아니면 null)

    /** 레일을 따라 옮긴다(직전 틱 값은 그대로 두어 그리기가 보간한다). */
    synchronized void rideTo(double nx, double ny, double nz, float nyaw, float npitch) {
        x = nx;
        y = ny;
        z = nz;
        yaw = nyaw;
        pitch = npitch;
        if (cart == null || cart.heading >= 0) offRail = false;        // 방금 탈선한 틱에는 그대로 둔다
        onGround = true;
        fallSpeed = 0;
    }

    /** 수레가 레일 위에서 달리는 속도(블록/틱). 수레가 아니거나 레일 밖이면 0. */
    public synchronized double railSpeed() { return cart == null || cart.heading < 0 ? 0 : cart.speed; }

    private double coastX, coastZ;                                   // 탈선한 수레가 미끄러지는 속도
    private boolean offRail;

    /** 레일 밖으로 튀어나간다: 그 속도로 미끄러지다 선다. */
    synchronized void derail(double dx, double dz) {
        coastX = dx;
        coastZ = dz;
        offRail = true;                                              // 다시 레일에 올라탈 때까지 중력을 받는다(높은 선로에서 떨어진다)
        if (cart != null) cart.heading = -1;
    }

    synchronized McvMinecart.State cartState() { return cart; }

    // 휘두르기(공격 동작): 팔이 있는 몹과 철 골렘이 한다
    private volatile long swingStart = -1;
    private volatile boolean swingOff;

    void swing(boolean offHand, long tick) {
        swingOff = offHand;
        swingStart = tick;
    }

    /** 휘두르기의 진행도(0~1). 휘두르는 중이 아니면 -1. 6틱 동안 한다. */
    public double swingProgress(long tick, float partial) {
        if (swingStart < 0) return -1;
        double p = (tick - swingStart + partial) / 6.0;
        return p < 0 || p >= 1 ? -1 : p;
    }

    public boolean swingOffHand() { return swingOff; }

    /** 휘두르기를 시작한 틱(한 적이 없으면 -1). 긴 공격 동작(워든·크리킹)은 이 틱부터 재생한다. */
    public long swingStartTick() { return swingStart; }

    /** 누군가를 공격하러 쫓는 중인지(좀비·스켈레톤·일리저가 팔을 든다). */
    public boolean aggressive() { return attack && followId != 0; }

    long lastSpawnTick;                                              // 스포너 수레가 마지막으로 소환한 틱

    // 짐칸(상자 수레 27칸, 호퍼 수레 5칸)
    private volatile List<McvContainers.Stack> cargo = List.of();

    /** 이 엔티티의 짐칸 수(짐을 실을 수 없으면 0). */
    public int cargoSlots() { return type.equals("minecraft:chest_minecart") ? 27 : type.equals("minecraft:hopper_minecart") ? 5 : 0; }

    public List<McvContainers.Stack> cargo() { return cargo; }

    synchronized int addCargo(String id, int count) {
        if (cargoSlots() == 0) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.no_cargo", type));
        List<McvContainers.Stack> next = new java.util.ArrayList<>(cargo);
        int added = McvContainers.addTo(next, cargoSlots(), McvContainers.normalizeItem(id), count);
        if (added > 0) cargo = List.copyOf(next);
        return added;
    }

    synchronized String takeCargo() {
        if (cargo.isEmpty()) return null;
        List<McvContainers.Stack> next = new java.util.ArrayList<>(cargo);
        McvContainers.Stack s = next.get(0);
        if (s.count() > 1) next.set(0, new McvContainers.Stack(s.id(), s.count() - 1));
        else next.remove(0);
        cargo = List.copyOf(next);
        return s.id();
    }

    // 탈것
    private volatile int vehicleId;                                  // 타고 있는 엔티티(0 = 안 탔다)

    void setVehicle(int id) { this.vehicleId = id; }

    /** 탈것에 타고 있는지(백엔드가 플레이어 모양을 앉은 자세로 그린다). */
    public boolean riding() { return vehicleId != 0; }

    // 죽음
    private volatile long deathTick = -1;

    void die(long tick) {
        if (deathTick < 0) deathTick = tick;
        path = null;
        followId = 0;
    }

    /** 죽은 뒤 지난 틱 수(살아 있으면 -1). 백엔드가 쓰러지는 모습으로 그린다. */
    public long deadFor(long tick) { return deathTick < 0 ? -1 : tick - deathTick; }

    // 투사체(화살): 날아가다 무언가에 닿으면 멈춘다
    int shooterId;
    long bornTick;

    // 피격(빨갛게 번쩍임)
    private volatile long hurtUntil = -1;

    /** 이 틱까지 빨갛게 그린다. */
    void hurtUntil(long tick) { this.hurtUntil = tick; }

    /** 지금 피격 표시 중인지(백엔드가 빨간 덧칠로 그린다). */
    public boolean hurting(long tick) { return tick < hurtUntil; }

    void setRotation(float yaw, float pitch) {
        synchronized (this) {
            this.yaw = this.prevYaw = yaw;
            this.pitch = this.prevPitch = pitch;
            this.headYaw = this.prevHeadYaw = Float.NaN;             // 몸을 돌리면 머리도 따라간다
        }
    }

    // ---- 이동 모션(틱마다 월드가 진행한다) ----

    public static final int MAX_MOVE_TICKS = 1_000_000;
    public static final double MAX_VELOCITY = 8.0;                   // 틱당 블록 수
    private static final float TURN_PER_TICK = 40f;                  // 이동 방향으로 몸을 돌리는 최대 속도(도/틱)

    private double prevX, prevY, prevZ;
    private float prevYaw, prevPitch, prevHeadYaw = Float.NaN, headYaw = Float.NaN;   // 머리 방향이 NaN 이면 몸을 따른다
    private double targetX, targetY, targetZ;
    private int remaining;                                           // moveTo 로 남은 틱(0 이면 계획 없음)
    private double vx, vy, vz;                                       // setVelocity 의 틱당 이동량
    private volatile float stepSpeed;                                // 지난 틱에 가로로 움직인 거리(걷기 애니메이션 속도)

    /** {@code ticks} 틱 동안 일정한 속도로 목표까지 이동한다(이전 이동 계획·속도는 대체). 0 이하면 그 자리로 순간이동. */
    synchronized void moveTo(double tx, double ty, double tz, int ticks) {
        if (ticks > MAX_MOVE_TICKS) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.move_ticks_too_large", MAX_MOVE_TICKS));
        vx = vy = vz = 0;
        if (ticks <= 0) {
            remaining = 0;
            setPosition(tx, ty, tz);
            return;
        }
        targetX = tx;
        targetY = ty;
        targetZ = tz;
        remaining = ticks;
    }

    /** 이동 계획을 취소하고 속도를 0 으로 한다(그 자리에 멈춘다). */
    synchronized void stopMoving() {
        path = null;
        followId = 0;
        remaining = 0;
        vx = vy = vz = 0;
    }

    /** 틱당 이동량(블록/틱). 이동 계획은 대체되고, 멈추려면 stop. 물리를 켜면 세로 성분은 무시된다(점프는 jump). */
    synchronized void setVelocity(double dx, double dy, double dz) {
        if (!(Math.abs(dx) <= MAX_VELOCITY && Math.abs(dy) <= MAX_VELOCITY && Math.abs(dz) <= MAX_VELOCITY)) {
            throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.velocity_out_of_range", MAX_VELOCITY, MAX_VELOCITY));
        }
        remaining = 0;
        vx = dx;
        vy = dy;
        vz = dz;
    }

    /** 머리만 그 지점을 바라보게 한다(몸은 그대로). pitch 도 함께 맞춘다. 몸을 돌리면(setRotation) 머리는 다시 몸을 따른다. */
    synchronized void lookAt(double px, double py, double pz, double eyeHeight) {
        double dx = px - x, dy = py - (y + eyeHeight), dz = pz - z;
        double flat = Math.sqrt(dx * dx + dz * dz);
        if (flat < 1e-6 && Math.abs(dy) < 1e-6) return;
        headYaw = flat < 1e-6 ? yaw : (float) Math.toDegrees(Math.atan2(-dx, dz));
        pitch = (float) -Math.toDegrees(Math.atan2(dy, flat));
    }

    public synchronized boolean moving() { return path != null || followId != 0 || remaining > 0 || vx != 0 || vy != 0 || vz != 0; }

    // ---- AI(길찾기·어슬렁거리기) ----

    private McvAi ai;                                                // ai 를 켜거나 pathTo 를 쓴 엔티티만 가진다
    McvAi.Path path;                                                 // 따라가는 중인 길(없으면 null)
    private double homeX = Double.NaN, homeY, homeZ;                 // 어슬렁거리는 중심(ai 를 켠 자리)

    synchronized boolean pathTo(McvWorld world, double tx, double ty, double tz, double blocksPerTick) {
        McvAi.Path found = McvAi.find(world, x, y, z, tx, ty, tz, bodyWidth(), bodyHeight(), McvAi.MAX_RANGE);
        if (found == null) return false;
        remaining = 0;
        vx = vy = vz = 0;
        found.speed = blocksPerTick;
        path = found;
        return true;
    }

    /** 충돌 상자 폭(렌더러가 알려 주기 전에는 0.6 으로 어림). */
    double bodyWidth() { return bbWidth > 0 ? bbWidth : 0.6; }

    double bodyHeight() { return bbHeight > 0 ? bbHeight : 1.8; }

    // 따라가기/피하기
    int followId;                                                    // 0 = 없음
    double followSpeed, followDistance;
    boolean flee;
    boolean attack;                                                  // 따라가서 닿으면 때린다
    String temptItem;                                                // 상대(마네킹)가 주 손에 이 아이템을 들었을 때만 따라간다

    synchronized void setFollow(int target, double blocksPerSecond, double distance, boolean flee) {
        this.followId = target;
        this.followSpeed = blocksPerSecond;
        this.followDistance = distance;
        this.flee = flee;
        this.attack = false;
        this.temptItem = null;
        if (target == 0) path = null;
    }

    // 밀림(유체의 흐름, 다른 엔티티와 겹침): 틱마다 가로 이동에 더해지고 마찰로 줄어든다
    private double driftX, driftZ;

    synchronized void addDrift(double dx, double dz) {
        driftX += dx;
        driftZ += dz;
    }

    /** 이번 틱의 밀림을 꺼내고 마찰을 건다(바닐라: 물속 0.8, 땅 0.91 × 0.6, 공중 0.91). */
    synchronized double[] takeDrift() {
        double[] d = {driftX, driftZ};
        double friction = inFluid ? 0.8 : onGround ? 0.546 : 0.91;
        driftX *= friction;
        driftZ *= friction;
        if (Math.abs(driftX) < 1e-4) driftX = 0;
        if (Math.abs(driftZ) < 1e-4) driftZ = 0;
        return d;
    }

    /** 다른 엔티티와 서로 밀리는 몸인지(물리가 켜져 있고 {@code pushable} 을 끄지 않았다). */
    boolean solidBody() {
        return deathTick < 0 && vehicleId == 0 && physicsActive() && !Boolean.FALSE.equals(fields.get("pushable"));
    }

    private boolean physicsActive() {
        return offRail || path != null || followId != 0 || Boolean.TRUE.equals(fields.get("ai")) || Boolean.TRUE.equals(fields.get("physics"));
    }

    /** 길을 따라가는 중인지. */
    public synchronized boolean navigating() { return path != null; }

    synchronized double[] home() {
        if (Double.isNaN(homeX)) {
            homeX = x;
            homeY = y;
            homeZ = z;
        }
        return new double[] {homeX, homeY, homeZ};
    }

    synchronized void setHead(float yawDeg, float pitchDeg) {
        headYaw = yawDeg;
        pitch = pitchDeg;
    }

    synchronized void clearHead() {
        headYaw = Float.NaN;
        pitch = 0;
    }

    /** 지난 틱에 가로로 움직인 거리(블록/틱). */
    public float stepSpeed() { return stepSpeed; }

    private double fallSpeed;                                        // 물리 켠 엔티티의 세로 속도(블록/틱)
    private boolean onGround;

    public synchronized boolean onGround() { return onGround; }

    synchronized double fallSpeed() { return fallSpeed; }

    /** 물리를 켠 엔티티가 땅에 서 있으면 위로 뛴다. */
    private int climbDir;                                            // 사다리에서 오르내리는 방향(+1 위, -1 아래, 0 매달림): 길을 따라갈 때 AI 가 정한다
    private boolean onLadder;

    synchronized void setClimb(int dir) { this.climbDir = dir; }

    synchronized int climbDir() { return climbDir; }

    synchronized void setOnLadder(boolean on) {
        this.onLadder = on;
        if (on && fallSpeed < 0.2) fallSpeed = 0;                    // 매달려 있는 동안은 떨어지지 않는다
    }

    /** 사다리·덩굴에 매달려 있는지. */
    public synchronized boolean onLadder() { return onLadder; }

    synchronized void jump() {
        if (onGround || inFluid || onLadder) {
            fallSpeed = McvPhysics.JUMP;
            onGround = false;
        }
    }

    /** 위로 튕겨 올린다(폭발). 물리를 켠 엔티티에만 의미가 있다. */
    synchronized void launch(double vy) {
        fallSpeed = Math.max(fallSpeed, vy);
        onGround = false;
    }

    /** 물리 한 틱의 결과를 반영하고 중력을 더한다(바닐라: 이동 후 (속도 - 0.08) * 0.98). */
    synchronized void applyPhysics(double nx, double ny, double nz, boolean ground, boolean hitY, double fluidDepth, boolean lava) {
        x = nx;
        y = ny;
        z = nz;
        if (y < McvPhysics.FLOOR) {                                   // 월드 아래로 끝없이 떨어지지 않게 바닥을 둔다
            y = McvPhysics.FLOOR;
            ground = true;
            hitY = true;
        }
        onGround = ground;
        if (hitY) fallSpeed = 0;
        inFluid = fluidDepth > 0;
        if (inFluid) {
            // 바닐라 LivingEntity.travelInWater/Lava: 속도를 감쇠하고 약한 중력을 건다. 헤엄(FloatGoal 처럼)은 충분히 잠겼을 때 위로 민다.
            fallSpeed = fallSpeed * (lava ? McvPhysics.LAVA_DRAG : McvPhysics.WATER_DRAG) - McvPhysics.GRAVITY / (lava ? 4 : 16);
            if (fluidDepth > McvPhysics.SWIM_DEPTH && !Boolean.FALSE.equals(fields.get("swim"))) fallSpeed += McvPhysics.SWIM_UP;
        } else {
            fallSpeed = (fallSpeed - McvPhysics.GRAVITY) * McvPhysics.DRAG;
        }
    }

    private boolean inFluid;

    /** 물리를 켠 엔티티가 지금 물·용암 안에 있는지. */
    public synchronized boolean inFluid() { return inFluid; }

    /** 한 틱 진행한다(월드의 시계가 부른다). 이전 틱 값을 남겨 렌더가 그 사이를 보간한다. */
    synchronized void tick(McvWorld world) {
        prevX = x;
        prevY = y;
        prevZ = z;
        prevYaw = yaw;
        prevPitch = pitch;
        prevHeadYaw = headYaw;
        if (deathTick >= 0) {                                          // 죽었다: 쓰러지는 동안 움직이지 않는다
            stepSpeed = 0;
            return;
        }
        if (vehicleId != 0) {                                          // 탈것에 탔다: 탈것을 따라간다
            McvEntity vehicle = world.entityOrNull(vehicleId);
            if (vehicle == null || vehicle.deathTick >= 0) {
                vehicleId = 0;
            } else {
                x = vehicle.x();
                y = vehicle.y() + (McvMinecart.isCart(vehicle) ? 0.1 : vehicle.bodyHeight() * 0.75);
                z = vehicle.z();
                yaw = McvMinecart.isCart(vehicle) ? vehicle.yaw() - 90f : vehicle.yaw();   // 수레의 yaw 는 기준이 90도 다르다
                stepSpeed = 0;
                onGround = true;
                fallSpeed = 0;
                return;
            }
        }
        if (McvMinecart.isCart(this) && coastX == 0 && coastZ == 0) {  // 광산 수레: 레일 위에 있으면 레일을 따라간다(탈선해 미끄러지는 중이 아니면)
            if (cart == null) cart = new McvMinecart.State();
            double wantX = vx, wantZ = vz;
            if (McvMinecart.tick(this, world, cart, wantX, wantZ)) {
                vx = vy = vz = 0;
                remaining = 0;
                stepSpeed = (float) Math.hypot(x - prevX, z - prevZ);
                return;
            }
        }
        boolean aiOn = Boolean.TRUE.equals(fields.get("ai"));
        boolean physics = physicsActive();
        double dx = 0, dy = 0, dz = 0;
        if (aiOn || path != null || followId != 0) {
            if (ai == null) ai = new McvAi(this);
            climbDir = 0;
            double[] step = ai.tick(world, aiOn);                       // 길을 따라가거나(없으면) 가끔 새 목적지를 고른다
            dx = step[0];
            dz = step[1];
        } else if (remaining > 0) {
            dx = (targetX - x) / remaining;
            dy = physics ? 0 : (targetY - y) / remaining;               // 물리를 켜면 높이는 중력과 충돌이 정한다
            dz = (targetZ - z) / remaining;
            if (--remaining == 0 && !physics) {
                dx = targetX - x;
                dy = targetY - y;
                dz = targetZ - z;
            }
        } else if (vx != 0 || vy != 0 || vz != 0) {
            dx = vx;
            dy = physics ? 0 : vy;
            dz = vz;
        }
        if (coastX != 0 || coastZ != 0) {                               // 레일 끝에서 튀어나온 수레: 남은 속도로 미끄러지다 선다
            dx += coastX;
            dz += coastZ;
            coastX *= 0.6;
            coastZ *= 0.6;
            if (Math.hypot(coastX, coastZ) < 0.01) coastX = coastZ = 0;
        }
        if (physics) {
            McvPhysics.step(this, world, dx, dz);
        } else {
            x += dx;
            y += dy;
            z += dz;
            onGround = false;
            inFluid = false;
            onLadder = false;
            fallSpeed = 0;
            driftX = driftZ = 0;
        }
        if (fields.get("projectile") != null) world.projectileStep(this, Math.hypot(x - prevX, z - prevZ));
        double ax = x - prevX, az = z - prevZ;                          // 실제로 움직인 만큼(막히면 줄어든다)
        double flat = Math.sqrt(ax * ax + az * az);
        stepSpeed = (float) flat;
        if (flat > 1e-4 && !Boolean.FALSE.equals(fields.get("faceMovement")) && !McvMinecart.isCart(this)) {   // 수레는 레일이 정한 방향을 유지한다
            float want = (float) Math.toDegrees(Math.atan2(-ax, az));
            float diff = ((want - yaw + 540f) % 360f) - 180f;
            yaw += Math.max(-TURN_PER_TICK, Math.min(TURN_PER_TICK, diff));
        }
    }

    // ---- 그릴 때 쓰는 보간 값(partial = 지금 틱이 얼마나 진행됐는지, 0~1) ----

    public synchronized double renderX(float partial) { return prevX + (x - prevX) * partial; }

    public synchronized double renderY(float partial) { return prevY + (y - prevY) * partial; }

    public synchronized double renderZ(float partial) { return prevZ + (z - prevZ) * partial; }

    public synchronized float renderYaw(float partial) { return lerpAngle(prevYaw, yaw, partial); }

    public synchronized float renderPitch(float partial) { return prevPitch + (pitch - prevPitch) * partial; }

    /** 머리 방향. lookAt 을 안 했으면 몸 방향과 같다. */
    public synchronized float renderHeadYaw(float partial) {
        float prev = Float.isNaN(prevHeadYaw) ? prevYaw : prevHeadYaw, cur = Float.isNaN(headYaw) ? yaw : headYaw;
        return lerpAngle(prev, cur, partial);
    }

    private static float lerpAngle(float a, float b, float t) {
        float d = ((b - a + 540f) % 360f) - 180f;
        return a + d * t;
    }

    /** 이름이 올바르고 값이 숫자/불리언/짧은 글자일 때만 저장한다. 위치·회전은 필드가 아니라 전용 메서드로 바꾼다. */
    void setField(String name, Object value) {
        if (name == null || !FIELD.matcher(name).matches()) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.invalid_field_name"));
        if (name.equals("ai")) {
            synchronized (this) {
                path = null;                                           // 켜든 끄든 가던 길은 버리고, 켠 자리가 새 집이 된다
                homeX = Double.NaN;
                if (!Boolean.TRUE.equals(value)) clearHead();
            }
        }
        if (value == null) {
            fields.remove(name);
            return;
        }
        if (!(value instanceof Number || value instanceof Boolean
                || value instanceof String s && s.length() <= MAX_STRING)) {
            throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.invalid_field_value"));
        }
        if (!fields.containsKey(name) && fields.size() >= MAX_FIELDS) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.too_many_fields"));
        fields.put(name, value);
    }

    Object getField(String name) {
        return switch (name) {
            case "x" -> x;
            case "y" -> y;
            case "z" -> z;
            case "yaw" -> (double) yaw;
            case "pitch" -> (double) pitch;
            case "type" -> type;
            case "moving" -> moving();
            case "onGround" -> onGround();
            case "inFluid" -> inFluid();
            case "riding" -> riding();
            case "dead" -> deathTick >= 0;
            case "railSpeed" -> railSpeed();
            case "onLadder" -> onLadder();
            case "navigating" -> navigating();
            default -> fields.get(name);
        };
    }
}
