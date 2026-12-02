package com.mdk.cosmetic.client;

import net.minecraft.client.renderer.rendertype.RenderTypes;
import com.mdk.cosmetic.*;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
public final class CollectorAssemblyRenderer {
    private static final Identifier METAL=Identifier.fromNamespaceAndPath("mdkcosmetic","textures/block/collector_machine_brushed.png");
    private static void orient(PoseStack p,Direction side){p.mulPose(Axis.YP.rotationDegrees(180-side.toYRot()));}
    public static void render(CollectorMemoryCoreBlockEntity core,double time,PoseStack p,MultiBufferSource buffers,int light){
        var a=core.assembly();if(a.isEmpty()||Minecraft.getInstance().gameRenderer.getMainCamera().position().distanceToSqr(CollectorShipRenderer.worldPosition(core.getBlockPos()))>32*32)return;
        var metal=buffers.getBuffer(RenderTypes.entitySolid(METAL));
        for(int i=0;i<27;i++)if(!a.item(i).isEmpty()&&CollectorShipRenderer.blockState(a.position(i),core.getLevel()).is(MDKCosmetic.COLLECTOR_METEOR_BLOCK.get())){
            var pos=a.position(i).subtract(core.getBlockPos());var d=a.side(i/9);p.pushPose();p.translate(pos.getX()+.5+d.getStepX()*.514,pos.getY()+.5,pos.getZ()+.5+d.getStepZ()*.514);orient(p,d);
            CollectorMachineMesh.box(p,metal,-.35,-.35,-.012,.35,.35,.015,0x121016,light);
            for(int s:new int[]{-1,1}){CollectorMachineMesh.box(p,metal,s*.32-.025,-.35,-.04,s*.32+.025,.35,-.01,0x68606D,light);CollectorMachineMesh.box(p,metal,-.35,s*.32-.025,-.04,.35,s*.32+.025,-.01,0x68606D,light);}p.popPose();
        }
        float progress=a.progress(time);double pull=Math.clamp(progress/.68,0,1);pull=pull*pull*(3-2*pull);
        for(int i=0;i<27;i++)if(!a.item(i).isEmpty()&&CollectorShipRenderer.blockState(a.position(i),core.getLevel()).is(MDKCosmetic.COLLECTOR_METEOR_BLOCK.get())){
            if(progress>.75&&i%9!=4)continue;var from=Vec3.atCenterOf(a.position(i));var center=Vec3.atCenterOf(a.position(i/9*9+4));var at=from.lerp(center,pull);var d=a.side(i/9);
            p.pushPose();p.translate(at.x-core.getBlockPos().getX()+d.getStepX()*.565,at.y-core.getBlockPos().getY(),at.z-core.getBlockPos().getZ()+d.getStepZ()*.565);orient(p,d);p.mulPose(Axis.YP.rotationDegrees(180));
            if(a.working())p.mulPose(Axis.ZP.rotationDegrees((float)(time*2+i*13)*progress));float scale=(float)(.48*(1-pull*.65));p.scale(scale,scale,scale);
            ModelSubmission.render(a.item(i),ItemDisplayContext.FIXED,net.minecraft.util.LightCoordsUtil.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,p,buffers,core.getLevel(),i);p.popPose();
        }
        if(a.working()){var glow=buffers.getBuffer(CollectorMachineRenderTypes.ENERGY);for(int face=0;face<3;face++){var d=a.side(face);var at=a.position(face*9+4).subtract(core.getBlockPos());double x=at.getX()+.5+d.getStepX()*.62,y=at.getY()+.5,z=at.getZ()+.5+d.getStepZ()*.62;for(int j=0;j<12;j++){double angle=time*.065+j*Math.PI/6,r=.75*(1-pull)+.18;CollectorMachineMesh.spark(p,glow,x+(d.getStepZ()!=0?Math.cos(angle)*r:0),y+Math.sin(angle)*r,z+(d.getStepX()!=0?Math.cos(angle)*r:0),.04,0xFFB070,.8F);}}}
    }
}
