package com.mdk.cosmetic.client;

import com.mdk.cosmetic.MDKCosmetic;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;

import net.minecraft.client.model.EntityModel;

import net.minecraft.client.model.HeadedModel;

import net.minecraft.client.renderer.MultiBufferSource;

import net.minecraft.client.renderer.entity.RenderLayerParent;

import net.minecraft.client.renderer.entity.layers.RenderLayer;

import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

import net.minecraft.client.renderer.texture.OverlayTexture;

import net.minecraft.world.item.ItemDisplayContext;

public final class CollectorHelmetHeadLayer<S extends LivingEntityRenderState,M extends EntityModel<S> & HeadedModel> extends RenderLayer<S,M> {

 public CollectorHelmetHeadLayer(RenderLayerParent<S,M> parent){super(parent);}

 @Override public void submit(PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector queue, int light, S state, float yaw, float pitch){
            

  var data = (EquipmentRenderData) state;

        var helmet = data.mdk$getHelmet();

        if (!helmet.is(MDKCosmetic.COLLECTOR_HELMET.get())) return;

        var level = Minecraft.getInstance().level;

        if (level == null) return;

        if (level.getEntity(data.mdk$getEntityId()) instanceof net.minecraft.world.entity.LivingEntity entity

                && com.mdk.cosmetic.client.eyes.BodyClient.hidesArmor(entity, net.minecraft.world.entity.EquipmentSlot.HEAD)) return;

  pose.pushPose();getParentModel().getHead().translateAndRotate(pose);CustomHeadLayer.translateToHead(pose,CustomHeadLayer.Transforms.DEFAULT);

  ModelSubmission.item(helmet,ItemDisplayContext.HEAD,light,OverlayTexture.NO_OVERLAY,pose,queue,data.mdk$getEntityId(),state.outlineColor);pose.popPose();

 
        }

}

