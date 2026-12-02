package com.mdk.cosmetic.client;

import net.minecraft.world.entity.player.PlayerModelType;

import com.mdk.cosmetic.CollectorEchoEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.resources.Identifier;




final class CollectorEchoRenderer extends HumanoidMobRenderer<CollectorEchoEntity, AvatarRenderState, PlayerModel> {

    private final PlayerModel wide;

    private final PlayerModel slim;



    CollectorEchoRenderer(EntityRendererProvider.Context context) {

        super(context, new PlayerModel(context.bakeLayer(ModelLayers.PLAYER), false), .35F);

        wide = model;

        slim = new PlayerModel(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);

        addLayer(new HumanoidArmorLayer<>(this, net.minecraft.client.renderer.entity.ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, context.getModelSet(), HumanoidModel::new), context.getEquipmentRenderer()));

        addLayer(new ItemInHandLayer<>(this));

        addLayer(new CollectorHelmetHeadLayer<>(this));

    }



    private PlayerSkin skin(CollectorEchoEntity echo) {

        var connection = Minecraft.getInstance().getConnection();

        return echo.owner().map(owner -> {

            var info = connection == null ? null : connection.getPlayerInfo(owner);

            return info == null ? DefaultPlayerSkin.get(owner) : info.getSkin();

        }).orElseGet(() -> DefaultPlayerSkin.get(echo.getUUID()));

    }



    @Override public AvatarRenderState createRenderState() { return new AvatarRenderState(); }



    @Override public void extractRenderState(CollectorEchoEntity echo, AvatarRenderState state, float partialTick) {

        super.extractRenderState(echo, state, partialTick);

        state.id = echo.getId();

        state.skin = skin(echo);

        state.showHat = state.showJacket = state.showLeftSleeve = state.showRightSleeve =

                state.showLeftPants = state.showRightPants = true;

    }



    @Override public void submit(AvatarRenderState state, PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector queue, net.minecraft.client.renderer.state.level.CameraRenderState camera) {

        model = state.skin.model() == PlayerModelType.SLIM ? slim : wide;

        super.submit(state, pose, queue, camera);

    }



    @Override public Identifier getTextureLocation(AvatarRenderState state) { return state.skin.body().texturePath(); }

}

