package com.mdk.cosmetic.platform.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.ArmorRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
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
    private HumanoidModel<HumanoidRenderState> outer,inner;
    public FabricArmorRenderer(ClientEvents.IClientItemExtensions appearance){this.appearance=appearance;}
    @Override @SuppressWarnings({"rawtypes","unchecked"})
    public void render(PoseStack pose,MultiBufferSource buffers,ItemStack stack,HumanoidRenderState state,EquipmentSlot slot,int light,HumanoidModel<HumanoidRenderState> context){
        LivingEntity entity = EquipmentRenderData.actor(state);
        if (!(stack.getItem() instanceof CosmeticArmorItem armor) || entity == null) return;
        var generic = appearance.getGenericArmorModel(entity, stack, slot, context);
        float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        appearance.setupModelAnimations(entity, stack, slot, generic, entity.walkAnimation.position(partial),
                entity.walkAnimation.speed(partial), partial, entity.tickCount + partial, entity.getYHeadRot(), entity.getXRot());
        if (!(generic instanceof HumanoidModel<?> selected)) {
            for (var layer : armor.getMaterial().layers()) {
                var consumer = ItemRenderer.getArmorFoilBuffer(buffers, RenderType.armorCutoutNoCull(layer.texture(slot==EquipmentSlot.LEGS)), stack.hasFoil());
                generic.renderToBuffer(pose, consumer, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
            }
            return;
        }
        if(selected==context){
            if(outer==null){var models=Minecraft.getInstance().getEntityModels();outer=new HumanoidModel<>(models.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR));inner=new HumanoidModel<>(models.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR));}
            selected=slot==EquipmentSlot.LEGS?inner:outer;
        }
        ((HumanoidModel)context).copyPropertiesTo((HumanoidModel)selected);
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
            var consumer=ItemRenderer.getArmorFoilBuffer(buffers,RenderType.armorCutoutNoCull(layer.texture(slot==EquipmentSlot.LEGS)),stack.hasFoil());
            selected.renderToBuffer(pose,consumer,light,OverlayTexture.NO_OVERLAY,tint);
        }
        var trim=stack.get(net.minecraft.core.component.DataComponents.TRIM);
        if(trim!=null && !stack.is(com.mdk.cosmetic.MDKCosmetic.COLLECTOR_HELMET.get())){
            var pattern = trim.pattern().value().assetId();
            var texture = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(pattern.getNamespace(),
                    "trims/entity/" + (slot == EquipmentSlot.LEGS ? "humanoid_leggings/" : "humanoid/")
                            + pattern.getPath() + "_" + trim.material().value().assets().assetId(armor.getMaterial().nativeMaterial().assetId()).suffix());
            var atlas=Minecraft.getInstance().getModelManager().getAtlas(net.minecraft.client.renderer.Sheets.ARMOR_TRIMS_SHEET);
            var sprite=atlas.getSprite(texture);
            var consumer=sprite.wrap(buffers.getBuffer(net.minecraft.client.renderer.Sheets.armorTrimsSheet(trim.pattern().value().decal())));
            selected.renderToBuffer(pose,consumer,light,OverlayTexture.NO_OVERLAY,0xFFFFFFFF);
        }
    }
}
