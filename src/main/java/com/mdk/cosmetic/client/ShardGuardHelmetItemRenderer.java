package com.mdk.cosmetic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;


/** Animated 3D inventory, dropped-item, hand and item-frame view of the same Blockbench helmet. */
public final class ShardGuardHelmetItemRenderer extends BlockEntityWithoutLevelRenderer {
    public ShardGuardHelmetItemRenderer(){super(Minecraft.getInstance().getBlockEntityRenderDispatcher(),Minecraft.getInstance().getEntityModels());}
    @Override public void renderByItem(ItemStack stack,ItemDisplayContext context,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
        pose.pushPose();pose.translate(.5,.15,.42);pose.scale(1/16f,1/16f,1/16f);
        var type=RenderType.entityCutoutNoCull(ShardGuardHelmetGeometry.TEXTURE);
        var out=ItemRenderer.getFoilBuffer(buffers,type,true,stack.hasFoil());
        var client=Minecraft.getInstance();float seconds=client.level==null?net.minecraft.Util.getMillis()/1000f:client.level.getGameTime()/20f;
        ShardGuardHelmetGeometry.INSTANCE.render(pose,out,light,overlay,0xFFFFFFFF,0,seconds);
        pose.popPose();
    }
}
