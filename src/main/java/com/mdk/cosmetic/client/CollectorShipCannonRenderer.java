package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorCannonball;
import com.mdk.cosmetic.CollectorResonanceData;
import com.mdk.cosmetic.CollectorShipCannon;
import com.mdk.cosmetic.CollectorShipCannonBlockEntity;
import com.mdk.cosmetic.platform.FabricLifecycle;
import com.mdk.cosmetic.platform.client.ClientEvents.ModelEvent;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import com.mdk.cosmetic.platform.client.ContextualModel;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;




/** One chunk-baked plinth, reusable moving carriage/barrel meshes, and tinted emissive jewels. */

final class CollectorShipCannonRenderer implements ProceduralBlockRenderer<CollectorShipCannonBlockEntity> {

    private static final ContextualModel.Key TURRET=model("_turret"),BARREL=model("_barrel"),

            BODY_LIGHTS=model("_body_lights"),TURRET_LIGHTS=model("_turret_lights"),

            BARREL_LIGHTS=model("_barrel_lights"),FLASH=model("_flash"),SHOT=model("_shot");

    private static final RenderType TYPE=RenderTypes.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS);



    CollectorShipCannonRenderer(BlockEntityRendererProvider.Context context) { }



    static void registerModels(FabricLifecycle bus){

        bus.addListener((ModelEvent.RegisterAdditional event)->{

            event.register(TURRET);event.register(BARREL);event.register(BODY_LIGHTS);

            event.register(TURRET_LIGHTS);event.register(BARREL_LIGHTS);event.register(FLASH);event.register(SHOT);

        });

    }



    private static ContextualModel.Key model(String suffix){

        return com.mdk.cosmetic.platform.client.ContextualModel.standalone(Identifier.fromNamespaceAndPath("mdkcosmetic","block/collector_ship_cannon"+suffix));

    }



    @Override public int getViewDistance(){return 96;}

    public AABB getRenderBoundingBox(CollectorShipCannonBlockEntity cannon){

        return new AABB(cannon.getBlockPos()).inflate(1.15);

    }



    @Override public void render(CollectorShipCannonBlockEntity cannon,float partial,PoseStack pose,

            MultiBufferSource buffers,int light,int overlay, net.minecraft.world.phys.Vec3 camera){

        if(cannon.getLevel()==null)return;

        double time=cannon.getLevel().getGameTime()+partial;

        int color=CollectorResonanceData.mix(cannon.primary(),cannon.secondary(),.5+.5*Math.sin(time*.035));

        int pale=CollectorResonanceData.mix(color,0xFFFFFF,.22);

        float pulse=(float)(.94+.05*Math.sin(time*.11));

        float recoil=Math.clamp(cannon.recoil(partial),0,1);

        pose.pushPose();

        pose.translate(.5,0,.5);

        pose.mulPose(Axis.YP.rotationDegrees(180-cannon.facing().toYRot()));

        pose.translate(-.5,0,-.5);

        if(cannon.connected())draw(BODY_LIGHTS,cannon,pose,buffers,LightTexture.FULL_BRIGHT,overlay,color,pulse);

        pose.translate(.5,.75,.5);

        pose.mulPose(Axis.YP.rotationDegrees(-cannon.yaw(partial)));

        pose.translate(-.5,-.75,-.5);

        draw(TURRET,cannon,pose,buffers,light,overlay,0xFFFFFF,1);

        if(cannon.connected())draw(TURRET_LIGHTS,cannon,pose,buffers,LightTexture.FULL_BRIGHT,overlay,pale,pulse);

        pose.translate(.5,.75,.5);

        pose.mulPose(Axis.XP.rotationDegrees(cannon.pitch(partial)));

        pose.translate(0,0,recoil*4.5/16D);

        pose.translate(-.5,-.75,-.5);

        draw(BARREL,cannon,pose,buffers,light,overlay,0xFFFFFF,1);

        if(cannon.connected())draw(BARREL_LIGHTS,cannon,pose,buffers,LightTexture.FULL_BRIGHT,overlay,pale,pulse);

        if(recoil>.72F)draw(FLASH,cannon,pose,buffers,LightTexture.FULL_BRIGHT,overlay,

                CollectorResonanceData.mix(pale,0xFFFFFF,.42),Math.clamp((recoil-.72F)/.2F,0,1));

        pose.popPose();

    }



    private static void draw(ContextualModel.Key id,CollectorShipCannonBlockEntity cannon,PoseStack pose,

            MultiBufferSource buffers,int light,int overlay,int color,float strength){

        var game=Minecraft.getInstance();

        game.getBlockRenderer().getModelRenderer().renderModel(pose.last(),buffers.getBuffer(TYPE),com.mdk.cosmetic.platform.client.ContextualModel.lookup(game.getModelManager(), id),

                ((color>>16)&255)/255F*strength,((color>>8)&255)/255F*strength,(color&255)/255F*strength,light,overlay);

    }



    static final class Projectile extends EntityRenderer<CollectorCannonball, EntityActorState<CollectorCannonball>> {

        Projectile(EntityRendererProvider.Context context){super(context);shadowRadius=.06F;}



        @Override public EntityActorState<CollectorCannonball> createRenderState() { return new EntityActorState<>(); }



        @Override public void extractRenderState(CollectorCannonball entity, EntityActorState<CollectorCannonball> state, float partialTick) {

            super.extractRenderState(entity, state, partialTick);

            state.entity = entity;

            state.yaw = entity.getYRot(partialTick);
            state.partialTick = partialTick;

        }



        @Override public void submit(EntityActorState<CollectorCannonball> state, PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector queue, net.minecraft.client.renderer.state.CameraRenderState camera) {
            int light = state.lightCoords;
            try (var buffers = new DeferredGeometry(queue)) {

            var entity = state.entity;

            float partial = state.partialTick;

            var game=Minecraft.getInstance();

            float time=entity.tickCount+partial;

            pose.pushPose();

            pose.mulPose(Axis.YP.rotationDegrees(time*11));

            pose.mulPose(Axis.ZP.rotationDegrees(time*7));

            pose.scale(.38F,.38F,.38F);pose.translate(-.5,-.5,-.5);

            game.getBlockRenderer().getModelRenderer().renderModel(pose.last(),buffers.getBuffer(TYPE),com.mdk.cosmetic.platform.client.ContextualModel.lookup(game.getModelManager(), SHOT),.74F,.34F,1F,LightTexture.FULL_BRIGHT,

                    net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);

            pose.popPose();

            super.submit(state, pose, queue, camera);

        
            }
        }

    }

}

