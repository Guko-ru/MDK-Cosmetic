package com.mdk.cosmetic.client;

import net.minecraft.world.entity.player.PlayerModelType;



import com.mdk.cosmetic.UnoEntity;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;

import net.minecraft.client.model.HumanoidModel;

import net.minecraft.client.model.geom.ModelLayers;

import net.minecraft.client.multiplayer.ClientPacketListener;

import net.minecraft.client.multiplayer.PlayerInfo;

import net.minecraft.client.renderer.MultiBufferSource;

import net.minecraft.client.renderer.entity.EntityRendererProvider;

import net.minecraft.client.renderer.entity.HumanoidMobRenderer;

import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;

import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;

import net.minecraft.world.entity.player.PlayerSkin;

import net.minecraft.resources.ResourceLocation;



/** Vanilla Minecraft player model + actual online player's skin and visible armor in phase II. */

public final class UnoRenderer extends HumanoidMobRenderer<UnoEntity, HumanoidActorState<UnoEntity>, UnoModel> {

    private static final ResourceLocation ORIGINAL =

            ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "textures/entity/uno.png");

    private static final ResourceLocation HERALD=ResourceLocation.fromNamespaceAndPath("mdkcosmetic","textures/entity/void_trader.png");

    private final UnoModel wideModel;

    private final UnoModel slimModel;



    public UnoRenderer(EntityRendererProvider.Context context) {

        super(context, new UnoModel(context.bakeLayer(ModelLayers.PLAYER), false), 0.5F);

        this.wideModel = this.model;

        this.slimModel = new UnoModel(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);

        this.addLayer(new HumanoidArmorLayer<>(this,

                net.minecraft.client.renderer.entity.ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, context.getModelSet(), HumanoidModel::new),

                context.getEquipmentRenderer()));

        this.addLayer(new ItemInHandLayer<>(this));

        this.addLayer(new CollectorHelmetHeadLayer<>(this));

    }



    private PlayerSkin copiedSkin(UnoEntity uno) {

        if (!uno.isSecondPhase()) return null;

        ClientPacketListener connection = Minecraft.getInstance().getConnection();

        if (connection == null) return null;

        return uno.getMimicTarget().map(connection::getPlayerInfo)

                .map(PlayerInfo::getSkin).orElse(null);

    }



    @Override public HumanoidActorState<UnoEntity> createRenderState() { return new HumanoidActorState<>(); }



    @Override public void extractRenderState(UnoEntity entity, HumanoidActorState<UnoEntity> state, float partialTick) {

        super.extractRenderState(entity, state, partialTick);

        state.capture(entity, partialTick);

    }



    @Override

    public void submit(HumanoidActorState<UnoEntity> state, PoseStack stack, net.minecraft.client.renderer.SubmitNodeCollector queue, net.minecraft.client.renderer.state.CameraRenderState camera) {

        PlayerSkin skin = copiedSkin(state.entity());

        model = skin != null && skin.model() == PlayerModelType.SLIM ? slimModel : wideModel;

        super.submit(state, stack, queue, camera);

    }



    @Override

    public ResourceLocation getTextureLocation(HumanoidActorState<UnoEntity> state) {

        PlayerSkin skin = copiedSkin(state.entity());

        if (skin != null) return skin.body().texturePath();

        return state.entity() instanceof com.mdk.cosmetic.progression.ArenaHerald ? HERALD : ORIGINAL;

    }

}

