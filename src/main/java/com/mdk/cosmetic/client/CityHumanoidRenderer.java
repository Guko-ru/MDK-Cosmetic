package com.mdk.cosmetic.client;



import com.mdk.cosmetic.city.CityHumanoid;

import com.mdk.cosmetic.city.CityRegistry;

import com.mojang.blaze3d.vertex.PoseStack;

import com.mojang.math.Axis;

import net.minecraft.client.model.HumanoidModel;

import net.minecraft.client.model.geom.ModelLayers;

import net.minecraft.client.model.geom.ModelPart;

import net.minecraft.client.renderer.entity.EntityRendererProvider;

import net.minecraft.client.renderer.entity.HumanoidMobRenderer;

import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;

import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;

import net.minecraft.resources.ResourceLocation;

import net.minecraft.util.Mth;

import com.mdk.cosmetic.platform.client.ClientEvents.EntityRenderersEvent;



final class CityHumanoidRenderer extends HumanoidMobRenderer<CityHumanoid, HumanoidActorState<CityHumanoid>, CityHumanoidRenderer.Body> {

    private static final ResourceLocation SKIN = ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "textures/entity/uno.png");



    static void register(EntityRenderersEvent.RegisterRenderers event) {

        event.registerEntityRenderer(CityRegistry.GUARD.get(), CityHumanoidRenderer::new);

        event.registerEntityRenderer(CityRegistry.BOSS.get(), CityHumanoidRenderer::new);

    }



    private CityHumanoidRenderer(EntityRendererProvider.Context context) {

        super(context, new Body(context.bakeLayer(ModelLayers.PLAYER)), .55f);

        addLayer(new HumanoidArmorLayer<>(this,

                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),

                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)), context.getEquipmentRenderer()));

        addLayer(new ItemInHandLayer<>(this));

    }



    @Override public HumanoidActorState<CityHumanoid> createRenderState() { return new HumanoidActorState<>(); }



    @Override public void extractRenderState(CityHumanoid entity, HumanoidActorState<CityHumanoid> state, float partialTick) {

        super.extractRenderState(entity, state, partialTick);

        state.capture(entity, partialTick);

    }



    @Override protected void scale(HumanoidActorState<CityHumanoid> state, PoseStack pose) {

        if (state.entity().isCityBoss()) pose.scale(2.35f, 2.0f, 2.12f);

    }



    @Override protected void setupRotations(HumanoidActorState<CityHumanoid> state, PoseStack pose, float yaw, float scale) {

        super.setupRotations(state, pose, yaw, scale);

        CityHumanoid entity = state.entity();

        float partial = state.partialTick;

        if (entity.action() == CityHumanoid.SPIN) {

            float progress = Mth.clamp((entity.actionAge() + partial) / CityHumanoid.SPIN_TICKS, 0, 1);

            pose.mulPose(Axis.YP.rotationDegrees(-720 * progress));

        }

    }



    @Override public ResourceLocation getTextureLocation(HumanoidActorState<CityHumanoid> state) { return SKIN; }



    static final class Body extends HumanoidCombatModel<CityHumanoid> {

        Body(ModelPart root) { super(root, false); }



        @Override public void setupAnim(HumanoidActorState<CityHumanoid> state) {

            super.setupAnim(state);

            CityHumanoid entity = state.entity();

            float limb = state.walkAnimationPos;

            float amount = state.walkAnimationSpeed;

            float age = state.ageInTicks;

            if (entity.isCityBoss()) {

                head.xScale = head.yScale = head.zScale = .86f;

                hat.copyFrom(head);

                body.xScale = 1.14f;

                rightArm.xScale = leftArm.xScale = 1.20f;

                rightArm.zScale = leftArm.zScale = 1.15f;

                body.xRot += .06f;

                rightArm.zRot = .16f;

                leftArm.zRot = -.16f;

            }

            int action = entity.action();

            if (action == CityHumanoid.IDLE) {

                syncOuterLayers();

                return;

            }



            float tick = Math.max(0, entity.actionAge() + age - entity.tickCount);

            resetCombatPose();

            switch (action) {

                case CityHumanoid.LEFT -> applySlashLeft(tick * .075f);

                case CityHumanoid.RIGHT -> applySlashRight(tick * .075f);

                case CityHumanoid.HEAVY -> applyHeavySlash(tick * .070f);

                case CityHumanoid.DODGE -> applyDodge(tick * .074f);

                case CityHumanoid.PARRY -> {

                    float block = Mth.sin(Mth.clamp(tick / 8, 0, 1) * Mth.PI);

                    rightArm.setRotation(-1.2f * block, -.57f * block, -.39f * block);

                    leftArm.setRotation(-.8f * block, .35f * block, .17f * block);

                    body.yRot = -.18f * block;

                }

                case CityHumanoid.SPIN -> {

                    float extend = Mth.clamp(Math.min(tick, CityHumanoid.SPIN_TICKS - tick) / 4, 0, 1);

                    body.xRot = .25f * extend;

                    head.xRot -= .18f * extend;

                    rightArm.setRotation(-.68f * extend, -.40f * extend, 1.15f * extend);

                    leftArm.setRotation(-.68f * extend, .40f * extend, -1.15f * extend);

                    rightLeg.setRotation(-.25f * extend, 0, .15f * extend);

                    leftLeg.setRotation(.38f * extend, 0, -.15f * extend);

                }

                case CityHumanoid.CHARGE -> {

                    float end = entity.isCityBoss() ? CityHumanoid.CHARGE_TICKS : 14;

                    float lean = Mth.clamp(tick / 6, 0, 1) * Mth.clamp((end - tick) / 6, 0, 1);

                    float stride = Mth.cos(limb * .90f) * Math.max(.2f, amount) * lean;

                    body.xRot = .52f * lean;

                    head.xRot -= .17f * lean;

                    rightArm.setRotation(-1.42f * lean, -.13f * lean, .20f * lean);

                    leftArm.setRotation(.49f * lean + stride * .60f, 0, -.20f * lean);

                    rightLeg.xRot = stride;

                    leftLeg.xRot = -stride;

                }

                default -> {}

            }

            syncOuterLayers();

        }



    }

}

