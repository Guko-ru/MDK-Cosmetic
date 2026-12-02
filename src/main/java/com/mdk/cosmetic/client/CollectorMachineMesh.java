package com.mdk.cosmetic.client;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
/** Small, bounded primitives shared by the machine's moving hardware and emissive circuits. */
final class CollectorMachineMesh {
    private CollectorMachineMesh(){}
    static void box(PoseStack p, VertexConsumer sink, double x, double y, double z,
                    double X, double Y, double Z, int rgb, int light) {
        var pose = p.last();
        int color = 0xFF000000 | rgb;
        face(pose, sink, color, light, 0, 0, -1, x,y,z, x,Y,z, X,Y,z, X,y,z);
        face(pose, sink, color, light, 0, 0, 1, X,y,Z, X,Y,Z, x,Y,Z, x,y,Z);
        face(pose, sink, color, light, -1, 0, 0, x,y,Z, x,Y,Z, x,Y,z, x,y,z);
        face(pose, sink, color, light, 1, 0, 0, X,y,z, X,Y,z, X,Y,Z, X,y,Z);
        face(pose, sink, color, light, 0, 1, 0, x,Y,z, x,Y,Z, X,Y,Z, X,Y,z);
        face(pose, sink, color, light, 0, -1, 0, x,y,Z, x,y,z, X,y,z, X,y,Z);
    }

    private static void face(PoseStack.Pose pose, VertexConsumer sink, int color, int light, int nx, int ny, int nz,
                             double ax, double ay, double az, double bx, double by, double bz,
                             double cx, double cy, double cz, double dx, double dy, double dz) {
        texturedVertex(pose, sink, color, light, nx, ny, nz, ax, ay, az, 0, 1);
        texturedVertex(pose, sink, color, light, nx, ny, nz, bx, by, bz, 0, 0);
        texturedVertex(pose, sink, color, light, nx, ny, nz, cx, cy, cz, 1, 0);
        texturedVertex(pose, sink, color, light, nx, ny, nz, dx, dy, dz, 1, 1);
    }

    private static void texturedVertex(PoseStack.Pose pose, VertexConsumer sink, int color, int light,
                                       int nx, int ny, int nz, double x, double y, double z, int u, int v) {
        sink.addVertex(pose, (float)x, (float)y, (float)z).setColor(color).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
    }

    static void quad(PoseStack p, VertexConsumer v, double[][] xyz, int[] colors, float alpha) {
        int opacity = (int)(Math.clamp(alpha, 0, 1) * 255);
        var pose = p.last();
        for (int i = 0; i < 4; i++) coloredVertex(pose, v, opacity << 24 | (colors[i] & 0xFFFFFF),
                xyz[i][0], xyz[i][1], xyz[i][2]);
    }

    static void quad(PoseStack p, VertexConsumer sink, int rgb, float alpha,
                     double ax, double ay, double az, double bx, double by, double bz,
                     double cx, double cy, double cz, double dx, double dy, double dz) {
        int color = (int)(Math.clamp(alpha, 0, 1) * 255) << 24 | (rgb & 0xFFFFFF);
        var pose = p.last();
        coloredVertex(pose, sink, color, ax, ay, az);
        coloredVertex(pose, sink, color, bx, by, bz);
        coloredVertex(pose, sink, color, cx, cy, cz);
        coloredVertex(pose, sink, color, dx, dy, dz);
    }

    private static void coloredVertex(PoseStack.Pose pose, VertexConsumer sink, int color,
                                      double x, double y, double z) {
        sink.addVertex(pose, (float)x, (float)y, (float)z).setColor(color);
    }
    static void spark(PoseStack p,VertexConsumer v,double x,double y,double z,double size,int color,float alpha){
        p.pushPose();p.translate(x,y,z);p.mulPose(new org.joml.Matrix4f().rotation(Minecraft.getInstance().gameRenderer.mainCamera().rotation()));
        int[] c={color,color,color,color};quad(p,v,new double[][]{{-size,0,0},{0,size,0},{size,0,0},{0,-size,0}},c,alpha*.24F);
        double s=size*.36;quad(p,v,new double[][]{{-s,0,.001},{0,s,.001},{s,0,.001},{0,-s,.001}},c,alpha);p.popPose();
    }
    static void ring(PoseStack p,VertexConsumer v,double radius,int color,int light){
        for(int i=0;i<28;i++){p.pushPose();p.mulPose(new org.joml.Matrix4f().rotation(com.mojang.math.Axis.YP.rotationDegrees(i*360F/28)));box(p,v,radius-.012,-.012,-radius*.116,radius+.012,.012,radius*.116,color,light);p.popPose();}
    }
    static void conduit(PoseStack p,VertexConsumer v,double x,double y,double z,double X,double Y,double Z,int rgb,float alpha){
        var direction=new net.minecraft.world.phys.Vec3(X-x,Y-y,Z-z).normalize();var right=direction.cross(new net.minecraft.world.phys.Vec3(0,1,0));if(right.lengthSqr()<.01)right=new net.minecraft.world.phys.Vec3(1,0,0);right=right.normalize().scale(.012);var up=direction.cross(right).normalize().scale(.012);
        for(var side:new net.minecraft.world.phys.Vec3[]{right,up})quad(p,v,new double[][]{{x+side.x,y+side.y,z+side.z},{X+side.x,Y+side.y,Z+side.z},{X-side.x,Y-side.y,Z-side.z},{x-side.x,y-side.y,z-side.z}},new int[]{rgb,rgb,rgb,rgb},alpha);
    }
}
