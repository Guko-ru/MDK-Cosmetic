package com.mdk.cosmetic.platform.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.ArmorRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import com.mdk.cosmetic.client.DeferredGeometry;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;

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
        try (var buffers = new com.mdk.cosmetic.client.DeferredGeometry(queue)) {
        var generic = appearance.getGenericArmorModel(entity, stack, slot, context);
        float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        appearance.setupModelAnimations(entity, stack, slot, generic, entity.walkAnimation.position(partial),
                entity.walkAnimation.speed(partial), partial, entity.tickCount + partial, entity.getYHeadRot(), entity.getXRot());
        if (!(generic instanceof HumanoidModel<?> selected)) {
            for (var layer : armor.getMaterial().layers()) {
                var texture = layer.texture(slot == EquipmentSlot.LEGS);
                var consumer = buffers.getBuffer(stack.hasFoil() ? RenderTypes.armorCutoutNoCullGlint(texture) : RenderTypes.armorCutoutNoCull(texture));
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
        com.mdk.cosmetic.client.ModelVisibility.set(selected,false);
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
            var texture = layer.texture(slot == EquipmentSlot.LEGS);
            var consumer = buffers.getBuffer(stack.hasFoil() && i == 0 ? RenderTypes.armorCutoutNoCullGlint(texture) : RenderTypes.armorCutoutNoCull(texture));
            selected.renderToBuffer(pose,consumer,light,OverlayTexture.NO_OVERLAY,tint);
        }
        var trim=stack.get(net.minecraft.core.component.DataComponents.TRIM);
        if(trim!=null && !stack.is(com.mdk.cosmetic.MDKCosmetic.COLLECTOR_HELMET.get())){
            var client = Minecraft.getInstance();
            var layerType = slot == EquipmentSlot.LEGS
                    ? net.minecraft.client.resources.model.EquipmentClientInfo.LayerType.HUMANOID_LEGGINGS
                    : net.minecraft.client.resources.model.EquipmentClientInfo.LayerType.HUMANOID;
            var asset = client.getEntityRenderDispatcher().equipmentAssets.get(armor.getMaterial().nativeMaterial().assetId());
            var texture = new net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer.TrimTextureKey(
                    trim, layerType, asset).getOrPrepareTexture(client.getPalettedTextureManager());
            var consumer = texture.wrap(buffers.getBuffer(RenderTypes.armorTrim(texture.textureLocation(), trim.pattern().value().decal())));
            selected.renderToBuffer(pose,consumer,light,OverlayTexture.NO_OVERLAY,0xFFFFFFFF);
        }
        }
    }
}
