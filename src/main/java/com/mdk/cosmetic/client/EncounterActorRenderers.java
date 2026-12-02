package com.mdk.cosmetic.client;



import com.google.gson.Gson;

import com.mdk.cosmetic.MDKCosmetic;

import com.mdk.cosmetic.progression.AshSoldier;

import com.mdk.cosmetic.progression.EncounterActors;

import com.mdk.cosmetic.progression.EncounterAttack;

import com.mdk.cosmetic.progression.EncounterBoss;

import com.mojang.blaze3d.vertex.PoseStack;

import java.io.InputStreamReader;

import java.nio.charset.StandardCharsets;

import java.util.HashMap;

import java.util.List;

import java.util.Map;

import net.minecraft.client.model.object.equipment.ElytraModel;

import net.minecraft.client.model.EntityModel;

import net.minecraft.client.renderer.entity.HumanoidMobRenderer;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

import net.minecraft.client.model.HumanoidModel;

import net.minecraft.client.model.geom.ModelLayerLocation;

import net.minecraft.client.model.geom.ModelLayers;

import net.minecraft.client.model.geom.ModelPart;

import net.minecraft.client.model.geom.PartPose;

import net.minecraft.client.model.geom.builders.CubeListBuilder;

import net.minecraft.client.model.geom.builders.LayerDefinition;

import net.minecraft.client.model.geom.builders.MeshDefinition;

import net.minecraft.client.model.geom.builders.PartDefinition;

import net.minecraft.client.renderer.MultiBufferSource;

import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;

import net.minecraft.client.renderer.entity.EntityRendererProvider;

import net.minecraft.client.renderer.entity.MobRenderer;

import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;

import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;

import net.minecraft.client.renderer.entity.layers.RenderLayer;

import net.minecraft.client.renderer.texture.OverlayTexture;

import net.minecraft.resources.Identifier;

import net.minecraft.util.Mth;

import com.mdk.cosmetic.platform.Dist;

import com.mdk.cosmetic.platform.EventBusSubscriber;

import com.mdk.cosmetic.platform.SubscribeEvent;

import com.mdk.cosmetic.platform.client.ClientEvents.EntityRenderersEvent;

import org.joml.Matrix4f;



@EventBusSubscriber(modid = MDKCosmetic.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)

public final class EncounterActorRenderers {

    private static final ModelLayerLocation COLOSSUS = layer("ash_colossus");

    private static final ModelLayerLocation ARCHON = layer("rift_archon");

    private static final Rig ASH_RIG = Rig.read("ash_colossus");

    private static final Rig ARCHON_RIG = Rig.read("rift_archon");

    private static final Identifier HUMANOID_SKIN = id("textures/entity/uno.png");

    private static final Identifier PATROL_WINGS = Identifier.fromNamespaceAndPath("minecraft", "textures/entity/elytra.png");



    private EncounterActorRenderers() {}



    private static Identifier id(String path) { return Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID, path); }

    private static ModelLayerLocation layer(String name) { return new ModelLayerLocation(id(name), "main"); }



    @SubscribeEvent

    public static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {

        event.registerLayerDefinition(COLOSSUS, ASH_RIG::mesh);

        event.registerLayerDefinition(ARCHON, ARCHON_RIG::mesh);

    }



    @SubscribeEvent

    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {

        event.registerEntityRenderer(EncounterActors.ASH_COLOSSUS.get(), context -> new BossRenderer(context, false));

        event.registerEntityRenderer(EncounterActors.RIFT_ARCHON.get(), context -> new BossRenderer(context, true));

        event.registerEntityRenderer(EncounterActors.ASH_PATROL.get(), SoldierRenderer::new);

        event.registerEntityRenderer(EncounterActors.ASH_SENTRY.get(), SoldierRenderer::new);

    }



    private static final class BossState extends LivingEntityRenderState {

        EncounterBoss boss;

    }



    private static final class BossRenderer extends MobRenderer<EncounterBoss, BossState, BossModel> {

        private final Identifier skin;



        BossRenderer(EntityRendererProvider.Context context, boolean archon) {

            super(context, new BossModel(context.bakeLayer(archon ? ARCHON : COLOSSUS), archon ? ARCHON_RIG : ASH_RIG),

                    archon ? .85f : 1.15f);

            var name = archon ? "rift_archon" : "ash_colossus";

            skin = id("textures/entity/" + name + ".png");

            var glows = id("textures/entity/" + name + "_glow.png");

            addLayer(new RenderLayer<>(this) {

                @Override public void submit(PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector queue, int light, BossState state, float yaw, float pitch) {
            try (var layers = new DeferredGeometry(queue)) {

                    if (!state.isInvisible) getParentModel().renderToBuffer(pose, layers.getBuffer(RenderTypes.eyes(glows)), light,

                            OverlayTexture.NO_OVERLAY, -1);

                
            }
        }

            });

        }



        @Override public BossState createRenderState() { return new BossState(); }



        @Override public void extractRenderState(EncounterBoss boss, BossState state, float partialTick) {

            super.extractRenderState(boss, state, partialTick);

            state.boss = boss;

        }



        @Override public Identifier getTextureLocation(BossState state) { return skin; }

    }



    private record Box(float[] xyz, float[] dimensions, int[] uv) {}

    private record Bone(String name, String parent, float[] pivot, float[] angles, List<Box> boxes) {}

    private record Clip(int duration, Map<String, float[][]> tracks) {}

    private record Rig(int[] size, List<Bone> bones, Map<String, Clip> clips) {

        static Rig read(String name) {

            var stream = Rig.class.getResourceAsStream("/assets/mdkcosmetic/encounters/" + name + ".json");

            if (stream == null) throw new IllegalStateException("Cannot find encounter rig " + name);

            try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {

                return new Gson().fromJson(reader, Rig.class);

            } catch (java.io.IOException error) {

                throw new java.io.UncheckedIOException(error);

            }

        }



        LayerDefinition mesh() {

            MeshDefinition model = new MeshDefinition();

            Map<String, PartDefinition> parts = new HashMap<>();

            for (Bone bone : bones) {

                var container = bone.parent() == null ? model.getRoot() : parts.get(bone.parent());

                var cubes = CubeListBuilder.create();

                for (Box box : bone.boxes()) {

                    float[] p = box.xyz(), d = box.dimensions();

                    cubes.texOffs(box.uv()[0], box.uv()[1]).addBox(p[0], p[1], p[2], d[0], d[1], d[2]);

                }

                float[] p = bone.pivot(), r = bone.angles();

                parts.put(bone.name(), container.addOrReplaceChild(bone.name(), cubes, PartPose.offsetAndRotation(

                        p[0], p[1], p[2], radians(r[0]), radians(r[1]), radians(r[2]))));

            }

            return LayerDefinition.create(model, size[0], size[1]);

        }

    }



    private static float radians(float degrees) { return degrees * Mth.DEG_TO_RAD; }



    private static final class BossModel extends EntityModel<BossState> {

        private final ModelPart root;

        private final Map<String, ModelPart> parts = new HashMap<>();

        private final Rig rig;

        private final List<ModelPart> reset;

        private final Matrix4f sole = new Matrix4f();

        private final ModelPart[] leftFeathers = new ModelPart[3], rightFeathers = new ModelPart[3];



        BossModel(ModelPart root, Rig rig) {

            super(root);

            this.root = root;

            this.rig = rig;

            for (Bone bone : rig.bones()) {

                var parent = bone.parent() == null ? root : parts.get(bone.parent());

                parts.put(bone.name(), parent.getChild(bone.name()));

            }

            reset = root.getAllParts();

            if (parts.containsKey("halo")) {

                for (int feather = 0; feather < 3; feather++) {

                    leftFeathers[feather] = parts.get("tip_left_" + feather);

                    rightFeathers[feather] = parts.get("tip_right_" + feather);

                }

            }

        }



        @Override public void setupAnim(BossState state) {

            EncounterBoss mob = state.boss;

            float limb = state.walkAnimationPos;

            float amount = state.walkAnimationSpeed;

            float tick = state.ageInTicks;

            float yaw = state.yRot;

            float pitch = state.xRot;

            reset.forEach(ModelPart::resetPose);

            int action = mob.actionId();

            Clip clip = null;

            float age = 0;

            if (action != 0) {

                var attack = EncounterAttack.byId(action);

                clip = rig.clips().get(attack == null ? "rally" : attack.clip());

                age = mob.actionAge() + Mth.clamp(tick - mob.tickCount, 0, 1);

                age = attack == null ? age * clip.duration() / mob.rallyTicks() : attack.clipTime(age);

            }

            float idle = clip == null ? 1

                    : 1 - Math.min(ease(age / 5), ease((clip.duration() - age) / 6));

            applyIdle(mob, limb, amount, tick, yaw, pitch, idle);

            if (clip != null) apply(clip, age);

            if (mob.onGround()) {

                float planted = Math.max(soleY(parts.get("leg_left"), parts.get("shin_left")),

                        soleY(parts.get("leg_right"), parts.get("shin_right")));

                parts.get("rig").y += Mth.clamp(24 - planted, -3, 3);

            }

        }



        private float soleY(ModelPart leg, ModelPart shin) {

            sole.identity().translate(leg.x, leg.y, leg.z).rotateZYX(leg.zRot, leg.yRot, leg.xRot)

                    .translate(shin.x, shin.y, shin.z).rotateZYX(shin.zRot, shin.yRot, shin.xRot);

            // Local boot extent (-5, 12, -8) through (5, 18, 4) on the hinged shin.

            return sole.m31() + 5 * Math.abs(sole.m01()) + sole.m11() * (sole.m11() >= 0 ? 18 : 12)

                    + sole.m21() * (sole.m21() >= 0 ? 4 : -8);

        }



        private void applyIdle(EncounterBoss mob, float limb, float amount, float tick, float yaw, float pitch,

                               float weight) {

            float breath = Mth.sin(tick * .076f) * .032f * weight;

            float stride = Mth.cos(limb * .51f) * Math.min(1, amount) * .56f * weight;

            parts.get("body").y += breath * 6;

            parts.get("body").xRot += breath * .61f;

            parts.get("head").yRot += radians(Mth.clamp(yaw, -30, 30)) * weight;

            parts.get("head").xRot += radians(Mth.clamp(pitch, -24, 28)) * .54f * weight;

            parts.get("arm_left").xRot += -stride * .47f - .11f * weight;

            parts.get("arm_right").xRot += stride * .57f - .18f * weight;

            parts.get("hand_left").xRot -= .18f * weight;

            parts.get("hand_right").xRot -= .26f * weight;

            parts.get("leg_left").xRot += stride;

            parts.get("leg_right").xRot -= stride;

            parts.get("shin_left").xRot += Math.max(-stride, 0) * .51f;

            parts.get("shin_right").xRot += Math.max(stride, 0) * .51f;

            if (mob.isArchon()) {

                float spread = Mth.sin(tick * .085f) * (.065f + mob.phase() * .019f) * weight;

                parts.get("wing_left").zRot -= spread;

                parts.get("wing_right").zRot += spread;

                parts.get("halo").yRot += tick * .022f;

                for (int feather = 0; feather < 3; feather++) {

                    float motion = spread * (.36f + .14f * feather);

                    leftFeathers[feather].yRot += motion;

                    rightFeathers[feather].yRot -= motion;

                }

            } else {

                parts.get("head_left").yRot += Mth.sin(tick * .054f) * .075f * weight;

                parts.get("head_right").yRot -= Mth.sin(tick * .052f + .73f) * .075f * weight;

                parts.get("jaw_left").xRot += (.03f + Mth.sin(tick * .054f) * .03f) * weight;

                parts.get("jaw_right").xRot += (.03f + Mth.sin(tick * .058f + .5f) * .03f) * weight;

            }

        }



        private static float ease(float blend) {

            float t = Mth.clamp(blend, 0, 1);

            return t * t * (3 - 2 * t);

        }



        private void apply(Clip clip, float tick) {

            for (var channel : clip.tracks().entrySet()) {

                var keys = channel.getValue();

                float[] before = keys[0], after = before;

                for (int i = 1; i < keys.length; i++) {

                    after = keys[i];

                    if (tick <= after[0]) break;

                    before = after;

                }

                float alpha = before == after ? 0 : ease((tick - before[0]) / (after[0] - before[0]));

                var p = parts.get(channel.getKey());

                p.xRot += radians(Mth.lerp(alpha, before[1], after[1]));

                p.yRot += radians(Mth.lerp(alpha, before[2], after[2]));

                p.zRot += radians(Mth.lerp(alpha, before[3], after[3]));

            }

        }

    }



    private static final class SoldierRenderer extends HumanoidMobRenderer<AshSoldier, HumanoidActorState<AshSoldier>, SoldierModel> {

        SoldierRenderer(EntityRendererProvider.Context context) {

            super(context, new SoldierModel(context.bakeLayer(ModelLayers.PLAYER)), .47f);

            addLayer(new HumanoidArmorLayer<>(this, net.minecraft.client.renderer.entity.ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, context.getModelSet(), HumanoidModel::new), context.getEquipmentRenderer()));

            addLayer(new CollectorHelmetHeadLayer<>(this));

            addLayer(new ItemInHandLayer<>(this));

            var root = context.bakeLayer(ModelLayers.ELYTRA);

            var model = new ElytraModel(root);

            var left = root.getChild("left_wing");

            var right = root.getChild("right_wing");

            addLayer(new RenderLayer<>(this) {

                @Override public void submit(PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector queue, int light, HumanoidActorState<AshSoldier> state, float yaw, float pitch) {
            try (var layers = new DeferredGeometry(queue)) {

                    if (!state.entity().isPatrol() || state.isInvisible) return;

                    var angle = Mth.sin(state.ageInTicks * .23f) * .27f;

                    left.resetPose();

                    right.resetPose();

                    left.xRot = right.xRot = .15f;

                    left.yRot = -.48f - angle;

                    right.yRot = -left.yRot;

                    left.zRot = .9f + angle;

                    right.zRot = -left.zRot;

                    pose.pushPose();

                    pose.translate(0, 0, .17);

                    model.renderToBuffer(pose, layers.getBuffer(RenderTypes.entityCutoutNoCull(PATROL_WINGS)), light,

                            OverlayTexture.NO_OVERLAY, 0xFFEAC0C1);

                    pose.popPose();

                
            }
        }

            });

        }



        @Override public HumanoidActorState<AshSoldier> createRenderState() { return new HumanoidActorState<>(); }



        @Override public void extractRenderState(AshSoldier entity, HumanoidActorState<AshSoldier> state, float partialTick) {

            super.extractRenderState(entity, state, partialTick);

            state.capture(entity, partialTick);

        }



        @Override public Identifier getTextureLocation(HumanoidActorState<AshSoldier> state) { return HUMANOID_SKIN; }

    }



    private static final class SoldierModel extends HumanoidCombatModel<AshSoldier> {

        SoldierModel(ModelPart root) { super(root, false); }



        @Override public void setupAnim(HumanoidActorState<AshSoldier> state) {

            super.setupAnim(state);

            AshSoldier mob = state.entity();

            float tick = state.ageInTicks;

            if (!mob.isPatrol()) {

                syncOuterLayers();

                return;

            }

            float hover = Mth.sin(tick * .15f) * .08f;

            rightLeg.xRot = .16f + hover;

            leftLeg.xRot = -.32f - hover;

            if (mob.shotAge() >= 0) {

                float open = Mth.clamp(mob.shotAge() / 12f, 0, 1);

                rightArm.xRot = -1.35f * open + hover;

                rightArm.yRot = -.26f;

                leftArm.xRot = -1.27f * open;

                leftArm.yRot = .63f;

            } else {

                rightArm.xRot = -.24f;

                leftArm.xRot = -.16f;

            }

            syncOuterLayers();

        }

    }

}



