package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorSacrificialFrameBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.AABB;

final class CollectorSacrificialFieldRenderer implements BlockEntityRenderer<CollectorSacrificialFrameBlockEntity> {
    CollectorSacrificialFieldRenderer(BlockEntityRendererProvider.Context context) {}

    public AABB getRenderBoundingBox(CollectorSacrificialFrameBlockEntity frame) {
        var ring = frame.ring();
        return ring == null ? new AABB(frame.getBlockPos()) : ring.interior();
    }

    @Override public void render(CollectorSacrificialFrameBlockEntity frame, float partial, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay, net.minecraft.world.phys.Vec3 camera) {
        var ring = frame.ring();
        if (ring == null) return;
        var at = frame.getBlockPos();
        var area = ring.interior().move(-at.getX(), -at.getY(), -at.getZ());
        double time = (frame.getLevel() == null ? 0 : frame.getLevel().getGameTime()) + partial;
        double y = .73 + .006 * Math.sin(time * .075);
        double x = area.minX, z = area.minZ, endX = area.maxX, endZ = area.maxZ;
        double rim = Math.min(.2, area.getXsize() * .12);
        var surface = buffers.getBuffer(CollectorMachineRenderTypes.SURFACE);
        int dark = 0x05030A, edge = 0x37204C;
        double[][] inside = {{x+rim,y,z+rim},{x+rim,y,endZ-rim},{endX-rim,y,endZ-rim},{endX-rim,y,z+rim}};
        double[][] outside = {{x,y,z},{x,y,endZ},{endX,y,endZ},{endX,y,z}};
        CollectorMachineMesh.quad(pose, surface, inside, new int[]{dark,dark,dark,dark}, .98F);
        for (int side = 0; side < 4; side++) {
            int next = (side + 1) % 4;
            CollectorMachineMesh.quad(pose, surface,
                    new double[][]{outside[side], outside[next], inside[next], inside[side]},
                    new int[]{edge, edge, dark, dark}, .98F);
        }
        var glints = buffers.getBuffer(CollectorMachineRenderTypes.ENERGY);
        int particles = Math.min(32, 4 + (ring.size() - 2) * 4);
        for (int i = 0; i < particles; i++) {
            double px = x + .12 + (endX-x-.24) * ((i*47+17)%101)/101.0;
            double pz = z + .12 + (endZ-z-.24) * ((i*67+11)%103)/103.0;
            double wave = .5 + .5*Math.sin(time*.105+i*2.41);
            CollectorMachineMesh.spark(pose, glints, px, y+.016+wave*.05, pz, .028+wave*.037, 0xBD76FF, (float)(wave*.6));
        }
    }
}
