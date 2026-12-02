package com.mdk.cosmetic.client.eyes;

import net.minecraft.client.renderer.rendertype.RenderTypes;

import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.client.CollectorStyleClient;
import com.mdk.cosmetic.combat.DualCombat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import com.mdk.cosmetic.SwordSkillValues;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Translucent, tapered ribbons, drawn only for the duration of an acknowledged finishing swing. */
@EventBusSubscriber(modid="mdkcosmetic",value=Dist.CLIENT)
public final class DualSlashEffects {
    private static final int LIFETIME = 10;
    private static final List<Slash> ACTIVE = new ArrayList<>();
    private static ClientLevel level;
    private record Slash(Vec3 center, Vec3[] points, Vec3 travel, long start, double radius, boolean circle, int edge, int core) {}
    private static final int[] EDGE = {0x78c4ff, 0x27d9f4, 0x9b39ee, 0xeeb12b, 0xde351c};
    private static final int[] CORE = {0xe6faff, 0xc2ffff, 0xf1c3ff, 0xffffd5, 0xffbc68};
    private DualSlashEffects() {}

    static void add(AbstractClientPlayer p, DualCombat.Move move, boolean offhand, int radiusRank,int waves,DualCombat.SlashFlight flight) {
        var world=(ClientLevel)p.level();
        if (level!=world) { clear(); level=world; }
        var forward=flight==null ? Vec3.directionFromRotation(0,p.getYRot()) : flight.forward();
        var right=Vec3.directionFromRotation(0,(flight==null?p.getYRot():flight.yaw())+90);
        var up=right.cross(forward).normalize();
        var center=flight==null ? p.position().add(0,p.getBbHeight()*.55,0) : flight.eye();
        double length=flight==null?0:flight.length();
        var weapon = offhand ? p.getOffhandItem() : p.getMainHandItem();
        int tier = weapon.is(MDKCosmetic.COLLECTOR_SWORD.get()) ? CollectorStyleClient.model(weapon, p) : 0;
        double radius = com.mdk.cosmetic.SwordSkillValues.radius(radiusRank);
        double sign = offhand ? -1 : 1;
        for (int wave=0;wave<Math.clamp(waves,1,3);wave++) {
            var path=new Vec3[move.circular()?49:25];
            double tilt = wave == 0 ? 0 : wave == 1 ? .23 : -.21;
            for(int i=0;i<path.length;i++) {
                double t=i/(double)(path.length-1);
                if (move.circular()) {
                    double a=sign*(2*Math.PI*t-Math.PI*.6+.37*wave);
                    double x=Math.cos(a), z=Math.sin(a);
                    path[i]=forward.scale(x).add(right.scale(z)).add(0,.05*Math.sin(2*a) + tilt*x,0);
                } else {
                    double bow=Math.sin(Math.PI*t);
                    double along=Math.min(length,.12+.68*bow);
                    double lift=sign*(1.24-2.48*t);
                    path[i]=forward.scale(along).add(up.scale(lift)).add(right.scale(sign*.06*bow+tilt*lift*radius/3));
                }
            }
            if (ACTIVE.size()>=128) ACTIVE.removeFirst();
            ACTIVE.add(new Slash(center,path,move.circular()? Vec3.ZERO : forward.scale(Math.max(0,length-.8)),
                    level.getGameTime()+wave,radius,move.circular(),EDGE[tier],CORE[tier]));
        }
    }

    private static double lifetime(Slash slash) {
        return slash.circle ? LIFETIME : Math.ceil(slash.travel.length()/SwordSkillValues.SLASH_SPEED)+3;
    }
    static void clear() { ACTIVE.clear(); level=null; }

    @SubscribeEvent
    public static void render(net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterOpaqueFeatures event) {
        if ((!(event instanceof RenderLevelStageEvent.AfterOpaqueFeatures)) || ACTIVE.isEmpty()) return;
        var mc=Minecraft.getInstance();
        if (mc.level!=level) { clear(); return; }
        long tick=level.getGameTime();
        ACTIVE.removeIf(s->tick-s.start>=lifetime(s));
        if (ACTIVE.isEmpty()) return;
        var pose=com.mdk.cosmetic.client.RenderStagePoses.poses(event);
        var camera=net.minecraft.client.Minecraft.getInstance().gameRenderer.mainCamera().position();
        var type=RenderTypes.lightning();
        var buffers = new com.mdk.cosmetic.client.DeferredGeometry(com.mdk.cosmetic.client.DeferredGeometry.worldQueue());
        var out=buffers.getBuffer(type);
        float partial=net.minecraft.client.Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        for (var slash:ACTIVE) {
            double age=tick-slash.start+partial;
            double phase=age/lifetime(slash);
            if (phase < 0) continue;
            boolean circle=slash.circle;
            double scale=circle?1+(slash.radius-1)*Math.min(1,phase*1.9):1;
            double front=circle?Math.min(1,phase*2.6+.12):1,tail=circle?Math.max(0,(phase-.26)*1.27):0;
            double advance=circle?0:Math.min(1,age*SwordSkillValues.SLASH_SPEED/Math.max(.01,slash.travel.length()));
            double offsetX=slash.center.x+slash.travel.x*advance-camera.x,offsetY=slash.center.y+slash.travel.y*advance-camera.y,offsetZ=slash.center.z+slash.travel.z*advance-camera.z;
            float opacity=(float)Math.max(0,1-phase*phase);
            int n=slash.points.length-1, first=(int)Math.floor(tail*n), end=(int)Math.ceil(front*n);
            for (int i=first;i<end;i++) {
                var a=slash.points[i]; var b=slash.points[i+1];
                double begin=Math.max(0,tail*n-i), finish=Math.min(1,front*n-i);
                double dx=(b.x-a.x)*scale,dy=(b.y-a.y)*scale,dz=(b.z-a.z)*scale;
                double x=a.x*scale+offsetX, y=a.y*scale+offsetY, z=a.z*scale+offsetZ;
                double nx=dz*y-dy*z, ny=dx*z-dz*x, nz=dy*x-dx*y;
                double norm=Math.sqrt(nx*nx+ny*ny+nz*nz);
                if (norm<1e-6) continue;
                double part=((i+(begin+finish)*.5)/n-tail)/(front-tail);
                double width=Math.sin(Math.PI*(part*.97+.015))/norm;
                double x1=x+dx*begin,y1=y+dy*begin,z1=z+dz*begin,x2=x+dx*finish,y2=y+dy*finish,z2=z+dz*finish;
                ribbon(pose.last(),out,x1,y1,z1,x2,y2,z2,nx*width*.105,ny*width*.105,nz*width*.105,slash.edge,opacity*.39f);
                ribbon(pose.last(),out,x1,y1,z1,x2,y2,z2,nx*width*.028,ny*width*.028,nz*width*.028,slash.core,opacity*.93f);
            }
        }
        buffers.flush(type);
    }

    private static void ribbon(PoseStack.Pose pose,VertexConsumer out,double x1,double y1,double z1,double x2,double y2,double z2,
                               double dx,double dy,double dz,int color,float alpha) {
        float r = (color >> 16) / 255f, g = (color >> 8 & 255) / 255f, b = (color & 255) / 255f;
        out.addVertex(pose,(float)(x1+dx),(float)(y1+dy),(float)(z1+dz)).setColor(r,g,b,alpha);
        out.addVertex(pose,(float)(x2+dx),(float)(y2+dy),(float)(z2+dz)).setColor(r,g,b,alpha);
        out.addVertex(pose,(float)(x2-dx),(float)(y2-dy),(float)(z2-dz)).setColor(r,g,b,alpha);
        out.addVertex(pose,(float)(x1-dx),(float)(y1-dy),(float)(z1-dz)).setColor(r,g,b,alpha);
    }
}

