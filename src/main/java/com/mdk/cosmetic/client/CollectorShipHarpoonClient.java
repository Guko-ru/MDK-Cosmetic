package com.mdk.cosmetic.client;

import com.mdk.cosmetic.*;
import com.mdk.cosmetic.platform.FabricLifecycle;
import com.mdk.cosmetic.platform.client.ClientEvents.*;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.*;
import com.mdk.cosmetic.platform.client.ContextualModel;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.*;




/** Shared baked hardware; the chain is one bounded vertex batch rather than hundreds of entities. */

public final class CollectorShipHarpoonClient {

    private static final ContextualModel.Key TURRET=model("_turret"),BARREL=model("_barrel"),

            BODY_LIGHTS=model("_body_lights"),TURRET_LIGHTS=model("_turret_lights"),

            BARREL_LIGHTS=model("_barrel_lights"),FLASH=model("_flash"),SHOT=model("_shot");

    private static final ContextualModel.Key LOADED=model("_loaded"),LOADED_LIGHTS=model("_loaded_lights"),SHOT_LIGHTS=model("_shot_lights");

    private static final net.minecraft.client.renderer.rendertype.RenderType TYPE=net.minecraft.client.renderer.rendertype.RenderTypes.entityCutout(TextureAtlas.LOCATION_BLOCKS);

    private CollectorShipHarpoonClient(){}

    public static void register(FabricLifecycle bus){

        bus.addListener((ModelEvent.RegisterAdditional event)->{

            for(var model:new ContextualModel.Key[]{TURRET,BARREL,BODY_LIGHTS,TURRET_LIGHTS,BARREL_LIGHTS,FLASH,SHOT,SHOT_LIGHTS,LOADED,LOADED_LIGHTS})event.register(model);

        });

        bus.addListener((EntityRenderersEvent.RegisterRenderers event)->{

            event.registerBlockEntityRenderer(CollectorShipHarpoon.ENTITY.get(),Installation::new);

            event.registerEntityRenderer(CollectorShipHarpoon.PROJECTILE.get(),Projectile::new);

        });

    }

    private static ContextualModel.Key model(String suffix){return com.mdk.cosmetic.platform.client.ContextualModel.standalone(Identifier.fromNamespaceAndPath("mdkcosmetic","block/collector_ship_harpoon"+suffix));}

    private static void draw(ContextualModel.Key model,CollectorShipHarpoonBlockEntity gun,PoseStack pose,DeferredGeometry buffers,int light,int overlay,int color,float alpha){

        var game=Minecraft.getInstance();

        NativeBlockQuads.renderModel(pose.last(),buffers.getBuffer(TYPE),com.mdk.cosmetic.platform.client.ContextualModel.lookup(game.getModelManager(), model),

                (color>>16&255)/255F*alpha,(color>>8&255)/255F*alpha,(color&255)/255F*alpha,light,overlay);

    }

    private static final class Installation implements ProceduralBlockRenderer<CollectorShipHarpoonBlockEntity> {

        Installation(BlockEntityRendererProvider.Context context){}

        @Override public int getViewDistance(){return 96;}

        public AABB getRenderBoundingBox(CollectorShipHarpoonBlockEntity gun){return new AABB(gun.getBlockPos()).inflate(2);}

        @Override public void render(CollectorShipHarpoonBlockEntity gun,float partial,PoseStack pose,DeferredGeometry buffers,int light,int overlay, net.minecraft.world.phys.Vec3 camera){

            if(gun.getLevel()==null)return;

            double time=gun.getLevel().getGameTime()+partial;

            boolean active=gun.connected() && !CollectorShipMechanismDamage.disabled(gun);

            int color=CollectorResonanceData.mix(gun.primary(),gun.secondary(),.5+.5*Math.sin(time*.035));

            int pale=CollectorResonanceData.mix(color,0xFFFFFF,.25);float pulse=(float)(.94+.05*Math.sin(time*.11));

            float recoil=Math.clamp(gun.recoil(partial),0,1);

            pose.pushPose();pose.translate(.5,0,.5);pose.rotate(Axis.YP.rotationDegrees(180-gun.facing().toYRot()));pose.translate(-.5,0,-.5);

            if(active)draw(BODY_LIGHTS,gun,pose,buffers,net.minecraft.util.LightCoordsUtil.FULL_BRIGHT,overlay,color,pulse);

            pose.translate(.5,.75,.5);pose.rotate(Axis.YP.rotationDegrees(-gun.yaw(partial)));pose.translate(-.5,-.75,-.5);

            draw(TURRET,gun,pose,buffers,light,overlay,0xFFFFFF,1);

            if(active)draw(TURRET_LIGHTS,gun,pose,buffers,net.minecraft.util.LightCoordsUtil.FULL_BRIGHT,overlay,pale,pulse);

            pose.translate(.5,.75,.5);pose.rotate(Axis.XP.rotationDegrees(CollectorShipMechanismDamage.disabled(gun)?-22:gun.pitch(partial)));

            pose.translate(0,0,recoil*1.25/16D);pose.translate(-.5,-.75,-.5);

            draw(BARREL,gun,pose,buffers,light,overlay,0xFFFFFF,1);

            if(!gun.inFlight() && !gun.attached()){

                draw(LOADED,gun,pose,buffers,light,overlay,0xFFFFFF,1);

                if(active)draw(LOADED_LIGHTS,gun,pose,buffers,net.minecraft.util.LightCoordsUtil.FULL_BRIGHT,overlay,pale,pulse);

            }

            if(active)draw(BARREL_LIGHTS,gun,pose,buffers,net.minecraft.util.LightCoordsUtil.FULL_BRIGHT,overlay,pale,pulse);

            if(recoil>.72F)draw(FLASH,gun,pose,buffers,net.minecraft.util.LightCoordsUtil.FULL_BRIGHT,overlay,pale,Math.clamp((recoil-.72F)/.2F,0,1));

            pose.popPose();

        }

    }

    private static final class Projectile extends EntityRenderer<CollectorHarpoonProjectile, EntityActorState<CollectorHarpoonProjectile>> {

        Projectile(EntityRendererProvider.Context context){super(context);shadowRadius=.1F;}



        private static CollectorShipPose pose(CollectorHarpoonProjectile entity,java.util.UUID id){

            if(id==null)return null;var rendered=CollectorShipRenderer.renderPose(id);return rendered==null?CollectorShip.shipPose(entity.level(),id):rendered;

        }

        @Override public boolean shouldRender(CollectorHarpoonProjectile entity,Frustum frustum,double x,double y,double z,float partialTick){

            var source=pose(entity,entity.sourceShip());

            return source!=null && frustum.isVisible(new AABB(source.toWorld(entity.muzzleLocal()),entity.position()).inflate(1)) || super.shouldRender(entity,frustum,x,y,z,partialTick);

        }

        @Override public EntityActorState<CollectorHarpoonProjectile> createRenderState() { return new EntityActorState<>(); }



        @Override public void extractRenderState(CollectorHarpoonProjectile entity, EntityActorState<CollectorHarpoonProjectile> state, float partialTick) {

            super.extractRenderState(entity, state, partialTick);

            state.entity = entity;

            state.yaw = entity.getYRot(partialTick);
            state.partialTick = partialTick;

        }



        @Override public void submit(EntityActorState<CollectorHarpoonProjectile> state, PoseStack stack, net.minecraft.client.renderer.SubmitNodeCollector queue, net.minecraft.client.renderer.state.level.CameraRenderState camera) {
            int light = state.lightCoords;
            try (var buffers = new DeferredGeometry(queue)) {

            var entity = state.entity;

            float partial = state.partialTick;

            Vec3 interpolated=entity.getPosition(partial),head=interpolated;

            var target=pose(entity,entity.targetShip());if(target!=null)head=target.toWorld(entity.anchorLocal());

            var offset=head.subtract(interpolated);

            stack.pushPose();stack.translate(offset.x,offset.y,offset.z);

            var source=pose(entity,entity.sourceShip());

            Vec3 direction=source!=null && entity.attached()?head.subtract(source.toWorld(entity.muzzleLocal())):entity.getDeltaMovement();

            float heading=direction.lengthSqr()>.0001?(float)Math.toDegrees(Math.atan2(-direction.x,direction.z)):entity.getYRot();

            float pitch=direction.lengthSqr()>.0001?(float)-Math.toDegrees(Math.atan2(direction.y,direction.horizontalDistance())):entity.getXRot();

            stack.pushPose();stack.rotate(Axis.YP.rotationDegrees(180-heading));stack.rotate(Axis.XP.rotationDegrees(-pitch));stack.translate(-.5,-.5,-.5);

            draw(SHOT,null,stack,buffers,light,OverlayTexture.NO_OVERLAY,0xFFFFFF,1);

            draw(SHOT_LIGHTS,null,stack,buffers,net.minecraft.util.LightCoordsUtil.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,entity.color(),1);

            stack.popPose();

            if(source!=null)chain(stack,buffers.getBuffer(net.minecraft.client.renderer.rendertype.RenderTypes.lines()),source.toWorld(entity.muzzleLocal()).subtract(head),entity.tickCount+partial);

            stack.popPose();super.submit(state, stack, queue, camera);

        
            }
        }

        private static void chain(PoseStack pose,VertexConsumer out,Vec3 source,double time){

            double length=source.length();if(length<.1 || length>CollectorShipHarpoon.MAX_CHAIN+2)return;

            var direction=source.normalize();var side=direction.cross(new Vec3(0,1,0));if(side.lengthSqr()<.01)side=new Vec3(1,0,0);

            side=side.normalize();var up=direction.cross(side).normalize();int links=(int)Math.ceil(length/.3);

            // Alternating open links keep the silhouette readable and cost at most 2,600 vertices per chain.

            for(int i=0;i<links;i++){

                double t=(i+.5)/links;var center=source.scale(t).add(0,-Math.sin(t*Math.PI)*Math.min(.65,length*.007),0);

                var across=(i%2==0?side:up).scale(.065);var along=direction.scale(length/links*.58);

                Vec3[] corners={center.add(along).add(across),center.subtract(along).add(across),center.subtract(along).subtract(across),center.add(along).subtract(across)};

                int color=i%7==0?0xFFC29A52:0xFF9690A1;

                for(int k=0;k<4;k++)line(pose,out,corners[k],corners[(k+1)%4],color);

            }

        }

        private static void line(PoseStack pose,VertexConsumer out,Vec3 a,Vec3 b,int color){

            var normal=b.subtract(a).normalize();

            for(var p:new Vec3[]{a,b})out.addVertex(pose.last(),(float)p.x,(float)p.y,(float)p.z).setColor(color).setNormal(pose.last(),(float)normal.x,(float)normal.y,(float)normal.z);

        }

    }

}

