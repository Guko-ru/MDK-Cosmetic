package com.mdk.cosmetic.client;

import net.minecraft.client.renderer.rendertype.RenderTypes;

import com.mdk.cosmetic.ArchonRayPayload;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import java.util.*;

/** White/gold lightning from the sky to each server-selected target, with branching impact flares. */
public final class ArchonRayRenderer {
    private record Ray(Vec3 a,Vec3 b,long time,int seed){}
    private static final List<Ray> RAYS=new ArrayList<>();private static Object level;
    public static void receive(ArchonRayPayload p){
        var mc=Minecraft.getInstance();if(mc.level==null)return;
        if(level!=mc.level){RAYS.clear();level=mc.level;}
        Vec3 a=new Vec3(p.x(),p.y(),p.z()),b=new Vec3(p.tx(),p.ty(),p.tz());
        if(!Double.isFinite(a.lengthSqr())||!Double.isFinite(b.lengthSqr())||a.distanceToSqr(b)>384*384)return;
        if(RAYS.size()>=512)RAYS.removeFirst();RAYS.add(new Ray(a,b,net.minecraft.util.Util.getMillis(),Objects.hash(a,b)));
    }
    public static int activeRays(){return RAYS.size();}
    public static void render(net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterOpaqueFeatures e){
        if((!(e instanceof RenderLevelStageEvent.AfterOpaqueFeatures)))return;
        var mc=Minecraft.getInstance();if(level!=mc.level){RAYS.clear();level=mc.level;}long now=net.minecraft.util.Util.getMillis();RAYS.removeIf(r->now-r.time>330);
        if(RAYS.isEmpty())return;
        var pose=com.mdk.cosmetic.client.RenderStagePoses.poses(e);var camera=net.minecraft.client.Minecraft.getInstance().gameRenderer.mainCamera().position();pose.pushPose();pose.translate(-camera.x,-camera.y,-camera.z);
        var type=RenderTypes.lightning();var buffers = new com.mdk.cosmetic.client.DeferredGeometry(com.mdk.cosmetic.client.DeferredGeometry.worldQueue());var out=buffers.getBuffer(type);
        for(var ray:RAYS){
            var random=new Random(ray.seed+(now-ray.time)/60);Vec3 delta=ray.b.subtract(ray.a),last=ray.a;
            float alpha=1-(now-ray.time)/360F;
            int segments=Math.clamp((int)(delta.length()/2),16,96);
            for(int i=1;i<=segments;i++){
                double f=i/(double)segments;Vec3 end=ray.a.add(delta.scale(f));if(i<segments)end=end.add((random.nextDouble()-.5)*1.4,(random.nextDouble()-.5)*.8,(random.nextDouble()-.5)*1.4);
                ribbon(pose.last(),out,last,end,camera,.12F,1F,.66F,.18F,alpha*.40F);
                ribbon(pose.last(),out,last,end,camera,.035F,1F,.98F,.82F,alpha);
                if(i%7==0){Vec3 branch=end.add((random.nextDouble()-.5)*4,-1-random.nextDouble()*2,(random.nextDouble()-.5)*4);ribbon(pose.last(),out,end,branch,camera,.02F,1F,.82F,.45F,alpha*.8F);}
                last=end;
            }
            for(int spoke=0;spoke<8;spoke++){double angle=spoke*Math.PI/4;Vec3 spark=ray.b.add(Math.cos(angle)*.8,.12+random.nextDouble()*.7,Math.sin(angle)*.8);ribbon(pose.last(),out,ray.b,spark,camera,.025F,1F,.94F,.7F,alpha);}
        }
        buffers.flush(type);pose.popPose();
    }
    private static void ribbon(com.mojang.blaze3d.vertex.PoseStack.Pose pose,VertexConsumer out,Vec3 a,Vec3 b,Vec3 camera,float width,float r,float g,float blue,float alpha){
        Vec3 side=b.subtract(a).cross(camera.subtract(a)).normalize().scale(width);
        for(var v:new Vec3[]{a.add(side),b.add(side),b.subtract(side),a.subtract(side)})out.addVertex(pose,(float)v.x,(float)v.y,(float)v.z).setColor(r,g,blue,alpha);
    }
}
