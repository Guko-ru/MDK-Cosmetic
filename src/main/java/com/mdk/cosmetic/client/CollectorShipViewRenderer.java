package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorResonanceData;
import com.mdk.cosmetic.CollectorShipView;
import com.mdk.cosmetic.CollectorShipViewBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import com.mdk.cosmetic.platform.client.ContextualModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import com.mdk.cosmetic.platform.FabricLifecycle;
import com.mdk.cosmetic.platform.client.ClientEvents.ModelEvent;

/** The casing is chunk-baked; only the iris, pupil and two folding shutters move. */
final class CollectorShipViewRenderer implements BlockEntityRenderer<CollectorShipViewBlockEntity> {
    private static final ContextualModel.Key LIGHTS=model("lights"),IRIS=model("iris"),PUPIL=model("pupil"),UPPER=model("upper"),LOWER=model("lower");
    private static final RenderType TYPE=RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS);
    CollectorShipViewRenderer(BlockEntityRendererProvider.Context context){}
    static void registerModels(FabricLifecycle bus){bus.addListener((ModelEvent.RegisterAdditional event)->{
        event.register(LIGHTS);event.register(IRIS);event.register(PUPIL);event.register(UPPER);event.register(LOWER);
    });}
    private static ContextualModel.Key model(String suffix){return com.mdk.cosmetic.platform.client.ContextualModel.standalone(ResourceLocation.fromNamespaceAndPath("mdkcosmetic","block/collector_ship_view_"+suffix));}
    @Override public int getViewDistance(){return 96;}
    public AABB getRenderBoundingBox(CollectorShipViewBlockEntity view){return new AABB(view.getBlockPos()).inflate(.08);}
    @Override public void render(CollectorShipViewBlockEntity view,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay, net.minecraft.world.phys.Vec3 camera){
        if(view.getLevel()==null)return;
        double time=view.getLevel().getGameTime()+partial;
        double seed=(view.identity().getLeastSignificantBits()&255)*.59;
        double blinkPhase=(time+seed)%107;
        float blink=blinkPhase<3?(float)(1-blinkPhase/3):blinkPhase<8?(float)((blinkPhase-3)/5):1;
        float opened=view.openness(partial)*blink;
        int color=CollectorResonanceData.mix(view.primary(),view.secondary(),.5+.5*Math.sin(time*.035));
        pose.pushPose();pose.translate(.5,0,.5);pose.mulPose(Axis.YP.rotationDegrees(180-view.facing().toYRot()));pose.translate(-.5,0,-.5);
        if(view.active()){
            draw(LIGHTS,view,pose,buffers,LightTexture.FULL_BRIGHT,overlay,color);
            pose.pushPose();pose.translate(Math.sin((time+seed)*.035)*.65/16,Math.sin((time+seed)*.021)*.28/16,0);
            draw(IRIS,view,pose,buffers,LightTexture.FULL_BRIGHT,overlay,color);
            draw(PUPIL,view,pose,buffers,LightTexture.FULL_BRIGHT,overlay,0xFFFFFF);pose.popPose();
        }
        float closed=Math.max(.001F,1-opened);
        pose.pushPose();pose.translate(.5,13/16D,0);pose.scale(1,closed,1);pose.translate(-.5,-13/16D,0);
        draw(UPPER,view,pose,buffers,light,overlay,0xFFFFFF);pose.popPose();
        pose.pushPose();pose.translate(.5,3/16D,0);pose.scale(1,closed,1);pose.translate(-.5,-3/16D,0);
        draw(LOWER,view,pose,buffers,light,overlay,0xFFFFFF);pose.popPose();pose.popPose();
    }
    private static void draw(ContextualModel.Key id,CollectorShipViewBlockEntity view,PoseStack pose,MultiBufferSource buffers,int light,int overlay,int color){
        var game=Minecraft.getInstance();game.getBlockRenderer().getModelRenderer().renderModel(pose.last(),buffers.getBuffer(TYPE),com.mdk.cosmetic.platform.client.ContextualModel.lookup(game.getModelManager(), id),
                ((color>>16)&255)/255F,((color>>8)&255)/255F,(color&255)/255F,light,overlay);
    }
}
