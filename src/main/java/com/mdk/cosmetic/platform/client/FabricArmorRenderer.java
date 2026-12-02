package com.mdk.cosmetic.platform.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.ArmorRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import com.mdk.cosmetic.platform.CosmeticArmorItem;
import com.mdk.cosmetic.client.EquipmentRenderData;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;

/** Preserves custom hat geometry, dye colors, overlays, and ordinary Collector armor. */
public final class FabricArmorRenderer implements ArmorRenderer {
    private final ClientEvents.IClientItemExtensions appearance;
    private net.minecraft.client.renderer.entity.ArmorModelSet<HumanoidModel<HumanoidRenderState>> modelSet;
    public FabricArmorRenderer(ClientEvents.IClientItemExtensions appearance){this.appearance=appearance;}
    @Override @SuppressWarnings({"rawtypes","unchecked"})
    public void render(PoseStack pose,net.minecraft.client.renderer.SubmitNodeCollector queue,ItemStack stack,HumanoidRenderState state,EquipmentSlot slot,int light,HumanoidModel<HumanoidRenderState> context){
        LivingEntity entity = EquipmentRenderData.actor(state);
        if (!(stack.getItem() instanceof CosmeticArmorItem armor) || entity == null) return;
        if (com.mdk.cosmetic.client.eyes.BodyClient.hidesArmor(entity, slot)
                || slot == EquipmentSlot.HEAD && com.mdk.cosmetic.client.eyes.FirstPersonBody.drawing(entity)) return;
        try (var buffers = new com.mdk.cosmetic.client.DeferredGeometry(queue)) {
        var generic = appearance.getGenericArmorModel(entity, stack, slot, context);
        float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        appearance.setupModelAnimations(entity, stack, slot, generic, entity.walkAnimation.position(partial),
                entity.walkAnimation.speed(partial), partial, entity.tickCount + partial, entity.getYHeadRot(), entity.getXRot());
        if (!(generic instanceof HumanoidModel<?> selected)) {
            for (var layer : armor.getMaterial().layers()) {
                var consumer = ItemRenderer.getFoilBuffer(buffers, RenderTypes.armorCutoutNoCull(layer.texture(slot==EquipmentSlot.LEGS)), false, stack.hasFoil());
                generic.renderToBuffer(pose, consumer, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
            }
            return;
        }
        if(selected==context){
            if (modelSet == null) modelSet = net.minecraft.client.renderer.entity.ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, Minecraft.getInstance().getEntityModels(), HumanoidModel::new);
            selected = modelSet.get(slot);
        }
        selected.head.loadPose(context.head.storePose());
        selected.hat.loadPose(context.hat.storePose());
        selected.body.loadPose(context.body.storePose());
        selected.leftArm.loadPose(context.leftArm.storePose());
        selected.rightArm.loadPose(context.rightArm.storePose());
        selected.leftLeg.loadPose(context.leftLeg.storePose());
        selected.rightLeg.loadPose(context.rightLeg.storePose());
        com.mdk.cosmetic.client.eyes.BodyRig.copyBend(context.leftArm, selected.leftArm);
        com.mdk.cosmetic.client.eyes.BodyRig.copyBend(context.rightArm, selected.rightArm);
        com.mdk.cosmetic.client.eyes.BodyRig.copyBend(context.leftLeg, selected.leftLeg);
        com.mdk.cosmetic.client.eyes.BodyRig.copyBend(context.rightLeg, selected.rightLeg);
        com.mdk.cosmetic.client.eyes.BodyRig.copySpine(context.body, selected.body);
        selected.setAllVisible(false);
        switch(slot){
            case HEAD -> {selected.head.visible=true;selected.hat.visible=true;}
            case CHEST -> {selected.body.visible=true;selected.leftArm.visible=true;selected.rightArm.visible=true;}
            case LEGS -> {selected.body.visible=true;selected.leftLeg.visible=true;selected.rightLeg.visible=true;}
            case FEET -> {selected.leftLeg.visible=true;selected.rightLeg.visible=true;}
            default -> {return;}
        }
        var layers=armor.getMaterial().layers();
        for(int i=0;i<layers.size();i++){
            var layer=layers.get(i);
            int fallback=layer.dyeable()?0xFF000000|DyedItemColor.getOrDefault(stack,appearance.getDefaultDyeColor(stack)):0xFFFFFFFF;
            int tint=appearance.getArmorLayerTintColor(stack,entity,layer,i,fallback);
            if((tint>>>24)==0)continue;
            var consumer=ItemRenderer.getFoilBuffer(buffers,RenderTypes.armorCutoutNoCull(layer.texture(slot==EquipmentSlot.LEGS)),false, stack.hasFoil());
            selected.renderToBuffer(pose,consumer,light,OverlayTexture.NO_OVERLAY,tint);
        }
        var trim=stack.get(net.minecraft.core.component.DataComponents.TRIM);
        if(trim!=null && !stack.is(com.mdk.cosmetic.MDKCosmetic.COLLECTOR_HELMET.get())){
            var pattern = trim.pattern().value().assetId();
            var texture = net.minecraft.resources.Identifier.fromNamespaceAndPath(pattern.getNamespace(),
                    "trims/entity/" + (slot == EquipmentSlot.LEGS ? "humanoid_leggings/" : "humanoid/")
                            + pattern.getPath() + "_" + trim.material().value().assets().assetId(armor.getMaterial().nativeMaterial().assetId()).suffix());
            var atlas=Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(net.minecraft.client.renderer.Sheets.ARMOR_TRIMS_SHEET);
            var sprite=atlas.getSprite(texture);
            var consumer=sprite.wrap(buffers.getBuffer(net.minecraft.client.renderer.Sheets.armorTrimsSheet(trim.pattern().value().decal())));
            selected.renderToBuffer(pose,consumer,light,OverlayTexture.NO_OVERLAY,0xFFFFFFFF);
        }
        }
    }
}
