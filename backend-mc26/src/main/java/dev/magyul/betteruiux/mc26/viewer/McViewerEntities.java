package dev.magyul.betteruiux.mc26.viewer;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.magyul.betteruiux.core.mcv.McvEntity;
import dev.magyul.betteruiux.core.mcv.McvWorld;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.joml.Quaternionf;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 가상 월드의 엔티티({@link McvEntity}, 데이터 모델)를 실제 마인크래프트 엔티티로 만들어 그린다.
 *
 * <ul>
 *   <li>엔티티 객체는 렌더 스레드에서만 만지고, 매 프레임 데이터 모델과 맞춘다(위치·회전·허용된 필드). 저널을 쓰지 않아 위젯이 여러 개여도 안전하다.</li>
 *   <li>엔티티는 <b>진짜 클라이언트 월드에 넣지 않는다</b>(만들기만 하고 월드에 추가하지 않으므로 게임에 영향이 없다).
 *       만들려면 {@link Level} 이 필요하다: 접속 중이면 진짜 클라이언트 레벨, 타이틀 화면이면 가상 레벨({@link McViewerFakeWorld}, 처음에 1~2초 준비).</li>
 * </ul>
 */
public final class McViewerEntities {
    private static final Logger LOG = LoggerFactory.getLogger("better_uiux");

    private final Map<McvWorld, Map<Integer, Optional<Entity>>> live = new WeakHashMap<>();
    private final Set<String> warned = new HashSet<>();
    private final Map<McvWorld, Map<Integer, Long>> walked = new WeakHashMap<>();   // 걷기 애니메이션을 마지막으로 진행한 월드 틱
    private Level cachedLevel;

    /** 한 점이 태양으로부터 가려져 있는지(블록 그림자 안인지) 알려 주는 쪽. */
    @FunctionalInterface
    interface Shade {
        boolean shaded(double x, double y, double z);
    }

    void render(McvWorld w, Quaternionf orientation, PoseStack pose, SubmitNodeCollector collector, boolean shadows, Shade shade) {
        Minecraft mc = Minecraft.getInstance();
        Level level = McViewerFakeWorld.current();                          // 접속 중이면 진짜 클라이언트 레벨, 아니면 가상 레벨(준비되기 전에는 null)
        if (level != cachedLevel) {
            live.clear();                                                    // 진짜 ↔ 가상 레벨이 바뀌면 옛 레벨에 묶인 엔티티는 버린다
            cachedLevel = level;
        }
        if (level == null) return;
        Map<Integer, Optional<Entity>> entities = live.computeIfAbsent(w, k -> new HashMap<>());
        Set<Integer> present = new HashSet<>();
        Map<Integer, Long> walkTicks = walked.computeIfAbsent(w, k -> new HashMap<>());
        float partial = w.entityPartial();                                   // 이동 모션을 보간하는 비율
        EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
        CameraRenderState camera = camera(orientation);
        for (McvEntity me : w.entities()) {
            present.add(me.id());
            double rx = me.renderX(partial), ry = me.renderY(partial), rz = me.renderZ(partial);
            if (!w.inView(rx, ry, rz)) continue;
            Optional<Entity> slot = entities.get(me.id());
            if (slot == null) {
                slot = Optional.ofNullable(create(level, me));
                entities.put(me.id(), slot);
            }
            if (slot.isEmpty()) continue;
            Entity e = slot.get();
            sync(e, me, w, partial, rx, ry, rz);
            if (e instanceof LivingEntity le) animateWalk(le, me, w, walkTicks);
            applyNbt(e, me, level);
            me.setBounds(e.getBbWidth(), e.getBbHeight());               // 이제 화면의 엔티티를 맞힐 수 있다(core 의 raycast 가 이 크기를 쓴다)
            Map<String, Object> mannequin = me.mannequinState();
            if (!mannequin.isEmpty() && e instanceof LivingEntity le) equip(le, mannequin);
            EntityRenderState state;
            try {
                state = dispatcher.extractEntity(e, w.partialTick());   // 틱 사이를 보간해 부드럽게(ageInTicks = tickCount + partial)
            } catch (RuntimeException ex) {                             // 이 엔티티는 뷰어에서 그릴 수 없다: 게임을 멈추지 않고 건너뛴다
                warnOnce("엔티티를 그리지 못했습니다(" + me.type() + "): " + (ex.getCause() != null ? ex.getCause() : ex));
                entities.put(me.id(), Optional.empty());
                continue;
            }
            if (!mannequin.isEmpty() && state instanceof net.minecraft.client.renderer.entity.state.AvatarRenderState avatar && e instanceof LivingEntity le) {
                poseMannequin(avatar, le, mannequin, w);
                poseLimbs(avatar, e, mannequin, dispatcher);
            }
            if (state instanceof net.minecraft.client.renderer.entity.state.LivingEntityRenderState living) {
                long dead = me.deadFor(w.tickCount());
                if (dead >= 0) living.deathTime = dead + w.partialTick();   // 쓰러지는 모습(바닐라의 죽는 애니메이션)
                if (dead >= 0 || me.hurting(w.tickCount())) living.hasRedOverlay = true;   // 맞았다: 잠깐 빨갛게
            }
            if (me.riding() && state instanceof net.minecraft.client.renderer.entity.state.HumanoidRenderState humanoid) humanoid.isPassenger = true;   // 탄 자세
            double swing = me.swingProgress(w.tickCount(), w.partialTick());
            if (swing >= 0) {                                            // 공격 동작: 팔이 있는 몹은 팔을 휘두르고, 철 골렘은 두 팔을 들어 내리친다
                if (state instanceof net.minecraft.client.renderer.entity.state.ArmedEntityRenderState armed) {
                    armed.currentSwing = new LivingEntity.SwingDescription(me.swingOffHand() ? net.minecraft.world.InteractionHand.OFF_HAND
                            : net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, 6);
                    armed.swingAnimation = (float) Math.max(0.001, swing);
                } else if (state instanceof net.minecraft.client.renderer.entity.state.IronGolemRenderState golem) {
                    golem.attackTicksRemaining = (float) ((1 - swing) * 10);
                } else if (state instanceof net.minecraft.client.renderer.entity.state.RavagerRenderState ravager) {
                    ravager.attackTicksRemaining = (float) ((1 - swing) * 10);
                } else if (state instanceof net.minecraft.client.renderer.entity.state.HoglinRenderState hoglin) {
                    hoglin.attackAnimationRemainingTicks = (int) Math.ceil((1 - swing) * 10);
                } else if (state instanceof net.minecraft.client.renderer.entity.state.PolarBearRenderState bear) {
                    bear.standScale = (float) Math.sin(swing * Math.PI);    // 일어섰다 내려온다
                } else if (state instanceof net.minecraft.client.renderer.entity.state.GhastRenderState ghast) {
                    ghast.isCharging = true;
                } else if (state instanceof net.minecraft.client.renderer.entity.state.VexRenderState vex) {
                    vex.isCharging = true;
                }
            }
            long swingAge = me.swingStartTick() < 0 ? -1 : w.tickCount() - me.swingStartTick();
            if (swingAge >= 0 && swingAge < 30) {                        // 긴 공격 동작(키프레임 애니메이션): 시작한 틱부터 재생한다
                if (state instanceof net.minecraft.client.renderer.entity.state.WardenRenderState warden) warden.attackAnimationState.start((int) me.swingStartTick());
                else if (state instanceof net.minecraft.client.renderer.entity.state.CreakingRenderState creaking) creaking.attackAnimationState.start((int) me.swingStartTick());
            }
            if (me.aggressive()) {                                       // 쫓는 동안 팔을 든다
                if (state instanceof net.minecraft.client.renderer.entity.state.ZombieRenderState zombie) zombie.isAggressive = true;
                else if (state instanceof net.minecraft.client.renderer.entity.state.SkeletonRenderState skeleton) skeleton.isAggressive = true;
                else if (state instanceof net.minecraft.client.renderer.entity.state.IllagerRenderState illager) illager.isAggressive = true;
                else if (state instanceof net.minecraft.client.renderer.entity.state.ZombifiedPiglinRenderState piglin) piglin.isAggressive = true;
            }
            // 블록 그림자 안에 선 엔티티는 어둡게(조명 값을 낮춘다). 몸 가운데 높이에서 본다
            state.lightCoords = shade != null && shade.shaded(rx, ry + e.getBbHeight() * 0.5, rz) ? SHADED_LIGHT : LightCoordsUtil.FULL_BRIGHT;
            showNameTag(e, state);
            pose.pushPose();
            pose.translate(rx, ry, rz);
            dispatcher.submit(state, camera, 0, 0, 0, pose, collector);
            pose.popPose();
            if (shadows) blobShadow(w, e, rx, ry, rz, pose, collector);
        }
        entities.keySet().removeIf(id -> !present.contains(id));            // 스크립트가 지운 엔티티
    }

    private static final int SHADED_LIGHT = LightCoordsUtil.pack(7, 7);

    // ---- 마네킹의 관절 각도: 마네킹 렌더러의 모델을 각도를 덮어쓸 수 있는 것으로 바꿔 끼운다 ----

    private static java.lang.reflect.Field modelField;
    private static boolean modelSwapFailed;

    private void poseLimbs(net.minecraft.client.renderer.entity.state.AvatarRenderState s, Entity e, Map<String, Object> m, EntityRenderDispatcher dispatcher) {
        float[][] angles = null;
        for (int i = 0; i < McViewerPosablePlayerModel.PARTS.length; i++) {
            if (!(m.get("limb." + McViewerPosablePlayerModel.PARTS[i]) instanceof java.util.List<?> v) || v.size() < 3) continue;
            if (angles == null) angles = new float[McViewerPosablePlayerModel.PARTS.length][];
            angles[i] = new float[] {rad(v.get(0)), rad(v.get(1)), rad(v.get(2))};
        }
        if (angles == null || modelSwapFailed) return;
        try {
            // 그릴 때 쓰이는 렌더러는 엔티티가 아니라 렌더 상태로 찾는다(바닐라는 마네킹도 플레이어 렌더러로 그린다). 그 렌더러의 모델을 바꾼다:
            // 등록된 각도가 없는 상태(진짜 플레이어)에는 바닐라와 똑같이 동작한다.
            var renderer = dispatcher.getRenderer(s);
            if (!(renderer instanceof net.minecraft.client.renderer.entity.player.AvatarRenderer<?> avatar)) return;
            if (!(avatar.getModel() instanceof McViewerPosablePlayerModel)) {     // 처음이거나 리소스를 다시 불러와 렌더러가 새로 만들어졌다
                boolean slim = s.skin.model() == net.minecraft.world.entity.player.PlayerModelType.SLIM;
                var layer = slim ? net.minecraft.client.model.geom.ModelLayers.PLAYER_SLIM : net.minecraft.client.model.geom.ModelLayers.PLAYER;
                var model = new McViewerPosablePlayerModel(Minecraft.getInstance().getEntityModels().bakeLayer(layer), slim);
                if (modelField == null) {
                    modelField = net.minecraft.client.renderer.entity.LivingEntityRenderer.class.getDeclaredField("model");
                    modelField.setAccessible(true);
                }
                modelField.set(avatar, model);
                swapArmorModels(avatar, slim);
            }
            McViewerPosablePlayerModel.pose(s, angles);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            modelSwapFailed = true;                                     // 다시 시도하지 않는다(관절 각도만 무시되고 나머지는 그대로 그려진다)
            warnOnce("마네킹의 관절 각도를 적용하지 못했습니다: " + ex);
        }
    }

    private static java.lang.reflect.Field layersField, armorModelsField, babyArmorModelsField;

    /**
     * 갑옷 레이어의 모델도 각도를 덮어쓸 수 있는 것으로 바꾼다(갑옷은 자기 모델을 같은 렌더 상태로 따로 계산하므로, 안 바꾸면 갑옷만 제자리에 남는다).
     * 실패해도 몸의 관절 각도는 그대로 동작하므로 경고만 남긴다.
     */
    private void swapArmorModels(net.minecraft.client.renderer.entity.player.AvatarRenderer<?> avatar, boolean slim) {
        try {
            if (layersField == null) {
                layersField = net.minecraft.client.renderer.entity.LivingEntityRenderer.class.getDeclaredField("layers");
                layersField.setAccessible(true);
                armorModelsField = net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer.class.getDeclaredField("modelSet");
                armorModelsField.setAccessible(true);
                babyArmorModelsField = net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer.class.getDeclaredField("babyModelSet");
                babyArmorModelsField.setAccessible(true);
            }
            var layer = slim ? net.minecraft.client.model.geom.ModelLayers.PLAYER_SLIM_ARMOR : net.minecraft.client.model.geom.ModelLayers.PLAYER_ARMOR;
            for (Object l : (java.util.List<?>) layersField.get(avatar)) {
                if (!(l instanceof net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer<?, ?, ?>)) continue;
                var models = net.minecraft.client.renderer.entity.ArmorModelSet.bake(layer, Minecraft.getInstance().getEntityModels(),
                        part -> new McViewerPosablePlayerModel(part, slim));
                armorModelsField.set(l, models);
                babyArmorModelsField.set(l, models);
            }
        } catch (ReflectiveOperationException | RuntimeException ex) {
            warnOnce("마네킹의 갑옷이 관절 각도를 따라가게 하지 못했습니다(몸만 움직인다): " + ex);
        }
    }

    private static float rad(Object v) { return v instanceof Number n ? (float) Math.toRadians(n.doubleValue()) : 0f; }

    // ---- 엔티티의 발밑 그림자(바닐라의 둥근 그림자와 같은 텍스처) ----

    private static final net.minecraft.client.renderer.rendertype.RenderType SHADOW =
            net.minecraft.client.renderer.rendertype.RenderTypes.entityShadow(Identifier.withDefaultNamespace("textures/misc/shadow.png"));

    /** 엔티티 아래 가장 가까운 블록 윗면에 둥근 그림자를 그린다(4칸 아래까지, 높이 뜰수록 옅다). */
    private static void blobShadow(McvWorld w, Entity e, double x, double y, double z, PoseStack pose, SubmitNodeCollector collector) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z), top = -1;
        for (int by = (int) Math.floor(y + 0.01) - 1; by >= Math.max(0, (int) Math.floor(y) - 5); by--) {
            dev.magyul.betteruiux.core.mcv.McvBlock b = w.getBlock(bx, by, bz);
            if (b.isAir() || b.id().equals("minecraft:water") || b.id().equals("minecraft:lava")) continue;
            top = by + 1;
            break;
        }
        if (top < 0) return;
        float gap = (float) (y - top), radius = Math.max(0.3f, e.getBbWidth() * 0.75f), alpha = Math.max(0f, 0.5f * (1f - gap / 4f));
        if (alpha <= 0.02f) return;
        int color = (int) (alpha * 255) << 24 | 0xFFFFFF;
        float fx = (float) x, fy = top + 0.015f, fz = (float) z;
        collector.submitCustomGeometry(pose, SHADOW, (p, buffer) -> {
            buffer.addVertex(p, fx - radius, fy, fz - radius).setColor(color).setUv(0, 0).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
                    .setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(p, 0, 1, 0);
            buffer.addVertex(p, fx - radius, fy, fz + radius).setColor(color).setUv(0, 1).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
                    .setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(p, 0, 1, 0);
            buffer.addVertex(p, fx + radius, fy, fz + radius).setColor(color).setUv(1, 1).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
                    .setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(p, 0, 1, 0);
            buffer.addVertex(p, fx + radius, fy, fz - radius).setColor(color).setUv(1, 0).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
                    .setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(p, 0, 1, 0);
        });
    }

    // ---- 마네킹(플레이어 모양): 스크립트가 정한 장비와 모델 상태를 적용한다 ----

    private static final String[][] SLOTS = {{"head", "HEAD"}, {"chest", "CHEST"}, {"legs", "LEGS"}, {"feet", "FEET"}, {"mainhand", "MAINHAND"}, {"offhand", "OFFHAND"}};

    /** 장비 칸을 스크립트가 정한 아이템으로 맞춘다(바뀐 칸만). 모르는 아이템은 한 번 경고하고 비운다. */
    private void equip(LivingEntity le, Map<String, Object> m) {
        for (String[] slot : SLOTS) {
            if (!(m.get("equip." + slot[0]) instanceof String want)) continue;
            net.minecraft.world.entity.EquipmentSlot es = net.minecraft.world.entity.EquipmentSlot.valueOf(slot[1]);
            net.minecraft.world.item.ItemStack cur = le.getItemBySlot(es);
            boolean glint = Boolean.TRUE.equals(m.get("equipGlint." + slot[0]));
            Integer color = m.get("equipColor." + slot[0]) instanceof Number n ? n.intValue() : null;
            String have = cur.isEmpty() ? "" : BuiltInRegistries.ITEM.getKey(cur.getItem()).toString();
            var dyed = cur.get(net.minecraft.core.component.DataComponents.DYED_COLOR);
            boolean sameLook = cur.isEmpty() || Boolean.TRUE.equals(cur.get(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE)) == glint
                    && java.util.Objects.equals(dyed == null ? null : dyed.rgb() & 0xFFFFFF, color);
            if (have.equals(want) && sameLook) continue;
            net.minecraft.world.item.ItemStack next = net.minecraft.world.item.ItemStack.EMPTY;
            if (!want.isEmpty()) {
                try {
                    Optional<net.minecraft.world.item.Item> item = BuiltInRegistries.ITEM.getOptional(Identifier.parse(want));
                    if (item.isPresent()) {
                        next = new net.minecraft.world.item.ItemStack(item.get());
                        if (glint) next.set(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);   // 인챈트된 것처럼 반짝임
                        if (color != null) next.set(net.minecraft.core.component.DataComponents.DYED_COLOR, new net.minecraft.world.item.component.DyedItemColor(color));
                    } else {
                        warnOnce("알 수 없는 아이템: " + want);
                    }
                } catch (RuntimeException ex) {
                    warnOnce("알 수 없는 아이템: " + want);
                }
                if (next.isEmpty()) m.put("equip." + slot[0], "");          // 다시 시도하지 않는다
            }
            try {
                le.setItemSlot(es, next);
            } catch (RuntimeException ex) {
                warnOnce("장비를 바꾸지 못했습니다(" + want + "): " + ex);
                m.remove("equip." + slot[0]);
            }
        }
    }

    private static double num(Map<String, Object> m, String key, double fallback) {
        return m.get(key) instanceof Number n ? n.doubleValue() : fallback;
    }

    /**
     * 플레이어 모델의 렌더 상태를 덮어쓴다. 바닐라 모델은 이 상태에서 팔다리 각도를 계산하므로(걷기 주기 → 다리·팔 흔들림, 팔 자세 → 활 겨누기 등),
     * 스크립트가 정한 값만 바꾸고 나머지는 바닐라가 뽑은 그대로 둔다.
     */
    private static final Map<String, java.util.concurrent.CompletableFuture<Optional<net.minecraft.client.renderer.PlayerSkinRenderCache.RenderInfo>>> SKINS =
            new java.util.concurrent.ConcurrentHashMap<>();

    /** 플레이어 이름의 스킨(게임이 내려받아 캐시한다). 아직 받는 중이거나 받지 못했으면 null(기본 스킨으로 그린다). */
    private static net.minecraft.world.entity.player.PlayerSkin skin(String name) {
        try {
            var future = SKINS.computeIfAbsent(name, n -> Minecraft.getInstance().playerSkinRenderCache()
                    .lookup(net.minecraft.world.item.component.ResolvableProfile.createUnresolved(n)));
            if (!future.isDone() || future.isCompletedExceptionally()) return null;
            return future.getNow(Optional.empty()).map(net.minecraft.client.renderer.PlayerSkinRenderCache.RenderInfo::playerSkin).orElse(null);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static void poseMannequin(net.minecraft.client.renderer.entity.state.AvatarRenderState s, LivingEntity le, Map<String, Object> m, McvWorld w) {
        if (m.get("skin") instanceof String name) {
            net.minecraft.world.entity.player.PlayerSkin found = skin(name);
            if (found != null) s.skin = found;
        }
        if (m.get("arm.right") instanceof String pose) s.rightArmPose = armPose(pose, s.rightArmPose);
        if (m.get("arm.left") instanceof String pose) s.leftArmPose = armPose(pose, s.leftArmPose);
        if (m.get("sitting") instanceof Boolean b) s.isPassenger = b;
        if (m.get("crouching") instanceof Boolean b) s.isCrouching = b;
        if (m.containsKey("swim")) s.swimAmount = (float) num(m, "swim", 0);
        if (m.containsKey("walkPhase")) {
            s.walkAnimationPos = (float) num(m, "walkPhase", 0);
            s.walkAnimationSpeed = (float) num(m, "walkAmount", 1);
        }
        if (m.containsKey("headYaw")) {
            s.yRot = (float) num(m, "headYaw", 0);
            s.xRot = (float) num(m, "headPitch", 0);
        }
        if (m.containsKey("useTicks")) {
            s.isUsingItem = true;
            s.ticksUsingItem = (float) num(m, "useTicks", 0);
        }
        double progress = -1;
        if (m.containsKey("swingFixed")) {
            progress = num(m, "swingFixed", 0);
        } else if (m.containsKey("swingStart")) {
            progress = (w.tickCount() + w.partialTick() - num(m, "swingStart", 0)) / 6.0;
            if (progress >= 1 || progress < 0) {
                m.remove("swingStart");
                progress = -1;
            }
        }
        if (progress >= 0) {
            net.minecraft.world.InteractionHand hand = "off".equals(m.get("swingHand")) ? net.minecraft.world.InteractionHand.OFF_HAND : net.minecraft.world.InteractionHand.MAIN_HAND;
            if (s.currentSwing == null || s.currentSwing.hand() != hand) {
                s.currentSwing = new LivingEntity.SwingDescription(hand, net.minecraft.world.item.component.SwingAnimation.DEFAULT, 6);   // 바닐라 기본 휘두르기, 진행도는 우리가 정한다
            }
            s.swingAnimation = (float) Math.max(0.001, progress);
        }
    }

    private static net.minecraft.client.model.HumanoidModel.ArmPose armPose(String name, net.minecraft.client.model.HumanoidModel.ArmPose fallback) {
        try {
            return net.minecraft.client.model.HumanoidModel.ArmPose.valueOf(name.toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    /**
     * 이름표. 바닐라는 "실제 플레이어 카메라와의 거리"로 표시 여부를 정하는데 뷰어의 엔티티는 월드 밖(가상 좌표)에 있어서 이 값이 의미가 없다
     * (멀리 있다고 판단해 숨긴다). 그래서 이름이 있고 보이게 설정된 엔티티는 렌더 상태의 이름표를 직접 채운다.
     */
    private static void showNameTag(Entity e, EntityRenderState state) {
        if (state.nameTag != null || !e.hasCustomName() || !e.isCustomNameVisible()) return;
        state.nameTag = e.getCustomName();
        Vec3 attach = e.getAttachments().getNullable(EntityAttachment.NAME_TAG, 0, e.getYRot());
        state.nameTagAttachment = attach != null ? attach : new Vec3(0, e.getBbHeight() + 0.5, 0);
        state.distanceToCameraSq = 0;
    }

    /**
     * 이름표처럼 카메라를 바라보는 것들이 쓰는 방향. 이름표는 "위치로 이동 → 이 방향으로 회전 → (0.025, -0.025, 0.025) 배율" 로 그려지는데,
     * 뷰어의 변환은 [화면 y 가 아래로 자라도록 Z 로 180° 뒤집고 → 카메라 회전] 이다(그 바깥에 z 를 뒤집는 배율이 있다).
     * 글자가 똑바로(좌우 반전 없이) 서려면 회전의 곱이 X 축 180° 가 되어야 하고, 그것은 뷰 회전의 역에 Y 축 180° 를 더한 것과 같다
     * (바닐라가 GUI 엔티티에서 쓰는 rotateY(π) 와 같은 보정).
     */
    static CameraRenderState camera(float yaw, float pitch) {
        return camera(new Quaternionf().rotateY((float) Math.toRadians(-yaw)).rotateX((float) Math.toRadians(pitch)).rotateY((float) Math.PI));
    }

    /** 이미 계산한 방향(정사영/원근마다 다르다)으로 만든 카메라 상태. */
    static CameraRenderState camera(Quaternionf orientation) {
        CameraRenderState camera = new CameraRenderState();
        camera.orientation = orientation;
        return camera;
    }

    private Entity create(Level level, McvEntity me) {
        try {
            Optional<EntityType<?>> type = BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.parse(me.type()));
            if (type.isEmpty()) {
                warnOnce("알 수 없는 엔티티 타입: " + me.type());
                return null;
            }
            // 마네킹은 클라이언트 전용 클래스여야 렌더러가 있다(바닐라는 ClientLevel 일 때만 그 클래스로 만든다: 우리 가상 레벨은 아니므로 직접 만든다).
            Entity e = me.type().equals("minecraft:mannequin")
                    ? new net.minecraft.client.entity.ClientMannequin(level, Minecraft.getInstance().playerSkinRenderCache())
                    : type.get().create(level, EntitySpawnReason.MOB_SUMMONED);
            if (e == null) warnOnce("이 엔티티는 뷰어에서 만들 수 없습니다: " + me.type());
            else e.setId(0x40000000 + me.id());                              // 렌더러가 id 를 읽는다(진짜 월드에는 없으니 겹쳐도 상관없다)
            return e;
        } catch (RuntimeException ex) {
            warnOnce("엔티티를 만들지 못했습니다(" + me.type() + "): " + ex);
            return null;
        }
    }

    /** 데이터 모델 → 엔티티. 이전/현재 값을 같게 해서 보간 없이 지금 값 그대로 그려진다. */
    private static void sync(Entity e, McvEntity me, McvWorld w, float partial, double rx, double ry, double rz) {
        float yaw = me.renderYaw(partial), pitch = me.renderPitch(partial), head = me.renderHeadYaw(partial);
        e.setPos(rx, ry, rz);
        e.xo = e.xOld = rx;
        e.yo = e.yOld = ry;
        e.zo = e.zOld = rz;
        e.setYRot(yaw);
        e.setXRot(pitch);
        e.yRotO = yaw;
        e.xRotO = pitch;
        if (e instanceof LivingEntity le) {
            le.setYBodyRot(yaw);
            le.setYHeadRot(head);
            le.yBodyRotO = yaw;
            le.yHeadRotO = head;
        }
        e.tickCount = (int) w.tickCount();
        // 필드는 스크립트가 값을 준 것만 적용한다(안 준 것은 NBT 병합 등으로 바뀐 값을 그대로 둔다).
        Map<String, Object> f = me.fields();
        if (f.containsKey("customName")) {
            Object name = f.get("customName");
            boolean has = name instanceof String s && !s.isEmpty();
            e.setCustomName(has ? Component.literal((String) name) : null);
            if (!f.containsKey("customNameVisible")) e.setCustomNameVisible(has);
        }
        if (f.containsKey("customNameVisible")) e.setCustomNameVisible(Boolean.TRUE.equals(f.get("customNameVisible")));
        if (f.containsKey("invisible")) e.setInvisible(Boolean.TRUE.equals(f.get("invisible")));
    }

    /** 월드 틱이 진행된 만큼 걷기 애니메이션을 진행한다(바닐라는 엔티티 틱에서 한다). 한 번에 너무 많이 밀렸으면 몇 번만 따라간다. */
    private static void animateWalk(LivingEntity le, McvEntity me, McvWorld w, Map<Integer, Long> walkTicks) {
        long now = w.tickCount(), last = walkTicks.getOrDefault(me.id(), now);
        walkTicks.put(me.id(), now);
        float target = Math.min(me.stepSpeed() * 4f, 1f);                  // LivingEntity.updateWalkAnimation 과 같은 식
        for (long t = Math.min(now - last, 4); t > 0; t--) le.walkAnimation.update(target, 0.4f, 1.0f);
    }

    /**
     * 스크립트가 요청한 NBT 병합을 진짜 엔티티에 적용한다(/data merge 처럼: 현재 NBT 를 저장해 요청 값을 덮어씌우고 다시 불러온다).
     * 처음 한 번과 병합할 때마다 지금 NBT 를 스냅샷으로 남겨 스크립트의 getNbt() 가 읽는다. 위치/회전은 매 프레임 데이터 모델이 다시 이긴다.
     */
    private void applyNbt(Entity e, McvEntity me, Level level) {
        String pending = me.pollPendingNbt();
        if (pending == null && me.nbtSnapshot() != null) return;
        try {
            CompoundTag current = save(e, level);
            while (pending != null) {
                try {
                    current.merge(TagParser.parseCompoundFully(pending));
                    e.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), current));
                    current = save(e, level);                              // 불러온 뒤의 실제 값(검증/보정된 것)
                } catch (Exception ex) {
                    warnOnce("엔티티 NBT 를 적용하지 못했습니다(" + me.type() + "): " + ex.getMessage());
                }
                pending = me.pollPendingNbt();
            }
            String snbt = current.toString();
            me.setNbtSnapshot(snbt.length() <= 65536 ? snbt : "{}");
        } catch (RuntimeException ex) {
            warnOnce("엔티티 NBT 를 읽지 못했습니다(" + me.type() + "): " + ex);
            me.setNbtSnapshot("{}");                                        // 다시 시도하지 않는다
        }
    }

    private static CompoundTag save(Entity e, Level level) {
        TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        e.saveWithoutId(out);
        return out.buildResult();
    }

    private void warnOnce(String msg) {
        if (warned.add(msg)) LOG.warn("[better-uiux] <mc-viewer> {}", msg);
    }
}
