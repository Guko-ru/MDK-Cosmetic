package com.mdk.cosmetic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import com.mdk.cosmetic.client.DeferredGeometry;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;

import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;




/** Animated 3D inventory, dropped-item, hand and item-frame view of the same Blockbench helmet. */

public final class ShardGuardHelmetItemRenderer implements com.mdk.cosmetic.platform.client.CollectorItemModels.EquipmentRenderer {

    @Override public void render(ItemStack stack,ItemDisplayContext context,PoseStack pose,DeferredGeometry buffers,int light,int overlay){

        pose.pushPose();pose.translate(.5,.15,.42);pose.scale(1/16f,1/16f,1/16f);

        var type=RenderTypes.entityCutout(ShardGuardHelmetGeometry.TEXTURE);

        var out=buffers.getBuffer(stack.hasFoil() ? net.minecraft.client.renderer.rendertype.RenderTypes.entitySolidGlint(ShardGuardHelmetGeometry.TEXTURE) : type);

        var client=Minecraft.getInstance();float seconds=client.level==null?net.minecraft.util.Util.getMillis()/1000f:client.level.getGameTime()/20f;

        ShardGuardHelmetGeometry.INSTANCE.render(pose,out,light,overlay,0xFFFFFFFF,0,seconds);

        pose.popPose();

    }

}

