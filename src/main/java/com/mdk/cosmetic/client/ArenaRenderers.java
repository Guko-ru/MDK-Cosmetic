package com.mdk.cosmetic.client;



import com.mdk.cosmetic.progression.*;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.HumanoidModel;

import net.minecraft.client.model.geom.ModelLayers;

import net.minecraft.client.renderer.MultiBufferSource;

import net.minecraft.client.renderer.entity.*;

import net.minecraft.client.renderer.entity.state.*;

import net.minecraft.client.renderer.entity.layers.*;

import net.minecraft.resources.ResourceLocation;

import net.minecraft.world.entity.Mob;

import com.mdk.cosmetic.platform.Dist;

import com.mdk.cosmetic.platform.SubscribeEvent;

import com.mdk.cosmetic.platform.EventBusSubscriber;

import com.mdk.cosmetic.platform.client.ClientEvents.EntityRenderersEvent;



@EventBusSubscriber(modid="mdkcosmetic",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)

public final class ArenaRenderers {

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers e) {

        e.registerEntityRenderer(VoidIslands.ARENA_HERALD.get(),UnoRenderer::new);

        e.registerEntityRenderer(VoidIslands.ARENA_GLADIATOR.get(),Resident::new);

        e.registerEntityRenderer(VoidIslands.ARENA_RESIDENT.get(),Resident::new);

        e.registerEntityRenderer(VoidIslands.ARENA_MIMIC.get(),Mask::new);

    }

    private static final ResourceLocation SKIN=ResourceLocation.fromNamespaceAndPath("mdkcosmetic","textures/entity/void_trader.png");

    private static final class Resident<T extends net.minecraft.world.entity.PathfinderMob> extends HumanoidMobRenderer<T,HumanoidRenderState,HumanoidModel<HumanoidRenderState>> {

        Resident(EntityRendererProvider.Context ctx) {

            super(ctx,new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER)),.36f);

            addLayer(new HumanoidArmorLayer<>(this,net.minecraft.client.renderer.entity.ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, ctx.getModelSet(), HumanoidModel::new),ctx.getEquipmentRenderer()));

        }

        @Override public HumanoidRenderState createRenderState() { return new HumanoidRenderState(); }

        @Override public ResourceLocation getTextureLocation(HumanoidRenderState state){return SKIN;}

    }

    private static final class MaskState extends EntityRenderState {

        ArenaMimic mimic;

        float partialTick;

    }



    private static final class Mask extends EntityRenderer<ArenaMimic, MaskState> {

        private final java.util.WeakHashMap<ArenaMimic,Mob> masks=new java.util.WeakHashMap<>();

        Mask(EntityRendererProvider.Context ctx) {super(ctx);shadowRadius=.55f;}

        @Override public MaskState createRenderState() { return new MaskState(); }

        @Override public void extractRenderState(ArenaMimic entity, MaskState state, float partialTick) {

            super.extractRenderState(entity, state, partialTick);

            state.mimic = entity;

            state.partialTick = partialTick;

        }

        @Override public void submit(MaskState state, PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector queue, net.minecraft.client.renderer.state.CameraRenderState camera) {

            ArenaMimic m = state.mimic;

            float partial = state.partialTick;

            var type=ArenaMimic.FORMS.get(m.form());

            var mask=masks.get(m);

            if(mask==null || mask.getType()!=type) {

                mask=type.create(m.level(), net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);if(mask==null)return;

                masks.put(m,mask);

            }

            mask.tickCount=m.tickCount;mask.hurtTime=m.hurtTime;mask.deathTime=m.deathTime;

            mask.setPos(m.position());mask.setYRot(m.getYRot());mask.yRotO=m.yRotO;

            mask.yBodyRot=m.yBodyRot;mask.yBodyRotO=m.yBodyRotO;

            mask.yHeadRot=m.yHeadRot;mask.yHeadRotO=m.yHeadRotO;

            pose.pushPose();

            pose.translate(0,.08*Math.sin((m.tickCount+partial)*.18),0);

            renderMask(entityRenderDispatcher.getRenderer(mask), mask, partial, pose, queue, camera, state.lightCoords);

            pose.popPose();

        }



        private static <T extends net.minecraft.world.entity.Entity, S extends EntityRenderState> void renderMask(

                EntityRenderer<T,S> renderer, T mask, float partialTick, PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector queue, net.minecraft.client.renderer.state.CameraRenderState camera, int light) {

            var state = renderer.createRenderState(mask, partialTick);
            state.lightCoords = light;
            renderer.submit(state, pose, queue, camera);

        }

    }

}

