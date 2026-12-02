package com.mdk.cosmetic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;

/** Inventory and dropped pieces show the same actual 3D meshes, including chest/leg/boot volumes. */
public final class CinderArmorItemRenderer extends BlockEntityWithoutLevelRenderer {
    public CinderArmorItemRenderer(){super(Minecraft.getInstance().getBlockEntityRenderDispatcher(),Minecraft.getInstance().getEntityModels());}
    @Override public void renderByItem(ItemStack stack,ItemDisplayContext context,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
        var equipment = stack.get(net.minecraft.core.component.DataComponents.EQUIPPABLE);
        if (equipment == null) return;
        var slot = equipment.slot();
        float size=slot==EquipmentSlot.CHEST?.038f:slot==EquipmentSlot.HEAD?.040f:slot==EquipmentSlot.LEGS?.065f:.075f;
        float center=slot==EquipmentSlot.HEAD?8.5f:slot==EquipmentSlot.CHEST?-5f:slot==EquipmentSlot.LEGS?-15.7f:-21.7f;
        pose.pushPose();pose.translate(.5,.5,.5);pose.scale(size,size,size);pose.translate(0,-center,slot==EquipmentSlot.FEET?1:0);
        var out=ItemRenderer.getFoilBuffer(buffers,RenderType.entityCutoutNoCull(CinderArmorGeometry.TEXTURE),true,stack.hasFoil());
        var mc=Minecraft.getInstance();float time=mc.level==null?net.minecraft.Util.getMillis()/1000f:mc.level.getGameTime()/20f;
        for(var root:CinderArmorGeometry.INSTANCE.roots(slot)){
            pose.pushPose();pose.translate(root.world()[0],root.world()[1],root.world()[2]);CinderArmorGeometry.INSTANCE.renderRoot(root.node(),pose,out,light,overlay,0xFFFFFFFF,0,time);pose.popPose();
        }pose.popPose();
    }
}
