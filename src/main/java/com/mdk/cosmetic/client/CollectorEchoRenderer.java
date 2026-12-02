package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorEchoEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;

final class CollectorEchoRenderer extends MobRenderer<CollectorEchoEntity, PlayerModel<CollectorEchoEntity>> {
    private final PlayerModel<CollectorEchoEntity> wide;
    private final PlayerModel<CollectorEchoEntity> slim;

    CollectorEchoRenderer(EntityRendererProvider.Context context) {
        super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), .35F);
        wide = model;
        slim = new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        addLayer(new HumanoidArmorLayer<>(this, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)), context.getModelManager()));
        addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
        addLayer(new CollectorHelmetHeadLayer<>(this));
    }

    private PlayerSkin skin(CollectorEchoEntity echo) {
        var connection = Minecraft.getInstance().getConnection();
        return echo.owner().map(owner -> {
            var info = connection == null ? null : connection.getPlayerInfo(owner);
            return info == null ? DefaultPlayerSkin.get(owner) : info.getSkin();
        }).orElseGet(() -> DefaultPlayerSkin.get(echo.getUUID()));
    }

    @Override public void render(CollectorEchoEntity echo, float yaw, float partialTick,
            PoseStack pose, MultiBufferSource buffers, int light) {
        model = skin(echo).model() == PlayerSkin.Model.SLIM ? slim : wide;
        super.render(echo, yaw, partialTick, pose, buffers, light);
    }

    @Override public ResourceLocation getTextureLocation(CollectorEchoEntity echo) { return skin(echo).texture(); }
}
