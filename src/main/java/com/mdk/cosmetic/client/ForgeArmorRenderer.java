package com.mdk.cosmetic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;

/** Preserves custom hat geometry, dye colors, overlays, and ordinary Collector armor. */
public final class ForgeArmorRenderer {
    private final ForgeArmorExtensions.Appearance appearance;
    private HumanoidModel<LivingEntity> outer,inner;
    public ForgeArmorRenderer(ForgeArmorExtensions.Appearance appearance){this.appearance=appearance;}
    @SuppressWarnings({"rawtypes","unchecked"})
    public void render(PoseStack pose,MultiBufferSource buffers,ItemStack stack,LivingEntity entity,EquipmentSlot slot,int light,HumanoidModel<LivingEntity> context){
        if(!(stack.getItem() instanceof ArmorItem armor))return;
        var selected=appearance.getGenericArmorModel(entity,stack,slot,context);
        if(selected==context){
            if(outer==null){var models=Minecraft.getInstance().getEntityModels();outer=new HumanoidModel<>(models.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR));inner=new HumanoidModel<>(models.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR));}
            selected=slot==EquipmentSlot.LEGS?inner:outer;
        }
        if(selected instanceof HumanoidModel<?> humanoid){
            ((HumanoidModel)context).copyPropertiesTo((HumanoidModel)humanoid);
            humanoid.setAllVisible(false);
            switch(slot){
                case HEAD -> {humanoid.head.visible=true;humanoid.hat.visible=true;}
                case CHEST -> {
                    humanoid.body.visible=true;
                    humanoid.leftArm.visible=true;
                    humanoid.rightArm.visible=true;
                    com.mdk.cosmetic.client.eyes.FirstPersonBody.maskArms(humanoid.leftArm, humanoid.rightArm);
                }
                case LEGS -> {humanoid.body.visible=true;humanoid.leftLeg.visible=true;humanoid.rightLeg.visible=true;}
                case FEET -> {humanoid.leftLeg.visible=true;humanoid.rightLeg.visible=true;}
                default -> {return;}
            }
        }
        float partial=Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        appearance.setupModelAnimations(entity, stack, slot, selected, entity.walkAnimation.position(partial),
                entity.walkAnimation.speed(partial), partial, entity.tickCount+partial,
                net.minecraft.util.Mth.wrapDegrees(entity.getYHeadRot()-entity.yBodyRot), entity.getXRot());
        var layers=armor.getMaterial().value().layers();
        for(int i=0;i<layers.size();i++){
            var layer=layers.get(i);
            int fallback=layer.dyeable()?0xFF000000|DyedItemColor.getOrDefault(stack,appearance.getDefaultDyeColor(stack)):0xFFFFFFFF;
            int tint=appearance.getArmorLayerTintColor(stack,entity,layer,i,fallback);
            if((tint>>>24)==0)continue;
            var consumer=ItemRenderer.getArmorFoilBuffer(buffers,RenderType.armorCutoutNoCull(layer.texture(slot==EquipmentSlot.LEGS)),stack.hasFoil());
            selected.renderToBuffer(pose,consumer,light,OverlayTexture.NO_OVERLAY,tint);
        }
        var trim=stack.get(net.minecraft.core.component.DataComponents.TRIM);
        if(trim!=null && !stack.is(com.mdk.cosmetic.MDKCosmetic.COLLECTOR_HELMET.get())){
            var texture=slot==EquipmentSlot.LEGS?trim.innerTexture(armor.getMaterial()):trim.outerTexture(armor.getMaterial());
            var atlas=Minecraft.getInstance().getModelManager().getAtlas(net.minecraft.client.renderer.Sheets.ARMOR_TRIMS_SHEET);
            var sprite=atlas.getSprite(texture);
            var consumer=sprite.wrap(buffers.getBuffer(net.minecraft.client.renderer.Sheets.armorTrimsSheet(trim.pattern().value().decal())));
            selected.renderToBuffer(pose,consumer,light,OverlayTexture.NO_OVERLAY,0xFFFFFFFF);
        }
    }
}
