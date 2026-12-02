package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorEchoEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;




final class CollectorEchoRenderer extends HumanoidMobRenderer<CollectorEchoEntity, PlayerRenderState, PlayerModel> {

    private final PlayerModel wide;

    private final PlayerModel slim;



    CollectorEchoRenderer(EntityRendererProvider.Context context) {

        super(context, new PlayerModel(context.bakeLayer(ModelLayers.PLAYER), false), .35F);

        wide = model;

        slim = new PlayerModel(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);

        addLayer(new HumanoidArmorLayer<>(this, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),

                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)), context.getEquipmentRenderer()));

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



    @Override public PlayerRenderState createRenderState() { return new PlayerRenderState(); }



    @Override public void extractRenderState(CollectorEchoEntity echo, PlayerRenderState state, float partialTick) {

        super.extractRenderState(echo, state, partialTick);

        state.id = echo.getId();

        state.skin = skin(echo);

        state.showHat = state.showJacket = state.showLeftSleeve = state.showRightSleeve =

                state.showLeftPants = state.showRightPants = true;

    }



    @Override public void render(PlayerRenderState state, PoseStack pose, MultiBufferSource buffers, int light) {

        model = state.skin.model() == PlayerSkin.Model.SLIM ? slim : wide;

        super.render(state, pose, buffers, light);

    }



    @Override public ResourceLocation getTextureLocation(PlayerRenderState state) { return state.skin.texture(); }

}

