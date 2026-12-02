package com.mdk.cosmetic.client;

import com.mdk.cosmetic.progression.*;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.layers.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid="mdkcosmetic",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class ArenaRenderers {
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(VoidIslands.ARENA_HERALD.get(),UnoRenderer::new);
        e.registerEntityRenderer(VoidIslands.ARENA_GLADIATOR.get(),Resident::new);
        e.registerEntityRenderer(VoidIslands.ARENA_RESIDENT.get(),Resident::new);
        e.registerEntityRenderer(VoidIslands.ARENA_MIMIC.get(),Mask::new);
    }
    private static final ResourceLocation SKIN=ResourceLocation.fromNamespaceAndPath("mdkcosmetic","textures/entity/void_trader.png");
    private static final class Resident<T extends net.minecraft.world.entity.PathfinderMob> extends HumanoidMobRenderer<T,HumanoidModel<T>> {
        Resident(EntityRendererProvider.Context ctx) {
            super(ctx,new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER)),.36f);
            addLayer(new HumanoidArmorLayer<>(this,new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                    new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),ctx.getModelManager()));
        }
        @Override public ResourceLocation getTextureLocation(T e){return SKIN;}
    }
    private static final class Mask extends EntityRenderer<ArenaMimic> {
        private final java.util.WeakHashMap<ArenaMimic,Mob> masks=new java.util.WeakHashMap<>();
        Mask(EntityRendererProvider.Context ctx) {super(ctx);shadowRadius=.55f;}
        @Override public ResourceLocation getTextureLocation(ArenaMimic e){return SKIN;}
        @Override public void render(ArenaMimic m,float yaw,float partial,PoseStack pose,MultiBufferSource buf,int light) {
            var type=ArenaMimic.FORMS.get(m.form());
            var mask=masks.get(m);
            if(mask==null || mask.getType()!=type) {
                mask=type.create(m.level());if(mask==null)return;
                masks.put(m,mask);
            }
            mask.tickCount=m.tickCount;mask.hurtTime=m.hurtTime;mask.deathTime=m.deathTime;
            mask.setPos(m.position());mask.setYRot(m.getYRot());mask.yRotO=m.yRotO;
            mask.yBodyRot=m.yBodyRot;mask.yBodyRotO=m.yBodyRotO;
            mask.yHeadRot=m.yHeadRot;mask.yHeadRotO=m.yHeadRotO;
            pose.pushPose();
            pose.translate(0,.08*Math.sin((m.tickCount+partial)*.18),0);
            entityRenderDispatcher.getRenderer(mask).render(mask,yaw,partial,pose,buf,light);
            pose.popPose();
        }
    }
}
