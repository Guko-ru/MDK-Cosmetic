package com.mdk.cosmetic.client.eyes;

import net.minecraft.world.entity.player.PlayerModelType;



import com.mojang.blaze3d.vertex.PoseStack;

import com.mojang.blaze3d.vertex.VertexConsumer;

import java.util.LinkedHashMap;

import net.minecraft.client.Minecraft;

import net.minecraft.client.model.player.PlayerModel;

import net.minecraft.client.model.geom.ModelPart;

import net.minecraft.client.player.AbstractClientPlayer;

import net.minecraft.world.entity.player.PlayerSkin;

import net.fabricmc.loader.api.FabricLoader;



/** The skin pass supplies the same texture, visibility, light and tint as Minecraft's flat layer. */

public final class SkinOverlays {

    private static final double DETAIL_DISTANCE_SQUARED = 12 * 12;

    private static final int MAX_SKINS = 32;

    private static final LinkedHashMap<Key, VoxelSkinMesh[]> CACHE = new LinkedHashMap<>(16, .75f, true);

    private static final VoxelSkinMesh.Drawing DRAWING = new VoxelSkinMesh.Drawing();

    private static Frame current;

    private static Boolean external;



    private record Key(String skinHash, boolean slim) {}

    public record Frame(PlayerModel model, VoxelSkinMesh[] parts) {}



    private SkinOverlays() {}



    public static boolean thirdPartyPresent() {

        if (external == null) external = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("skinlayers3d");

        return external;

    }



    static void clear() { CACHE.clear(); }



    public static Frame begin(AbstractClientPlayer actor, PlayerModel model, boolean hand) {

        Frame previous = current;

        current = null;

        if (!BodyClient.skin3d(actor) || thirdPartyPresent() || actor.isSpectator() || !hand && Minecraft.getInstance().gameRenderer.getMainCamera()

                .isInitialized() && actor.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().position()) > DETAIL_DISTANCE_SQUARED) {

            return previous;

        }

        var skin = actor.getSkin();

        var source = EyeClient.source(skin.body().texturePath());

        if (source != null) {

            boolean slim = skin.model() == PlayerModelType.SLIM;

            var key = new Key(source.hash(), slim);

            var meshes = CACHE.get(key);

            if (meshes == null) {

                meshes = build(source.pixels(), slim);

                CACHE.put(key, meshes);

                if (CACHE.size() > MAX_SKINS) CACHE.pollFirstEntry();

            }

            current = new Frame(model, meshes);

        }

        return previous;

    }



    public static void restore(Frame previous) { current = previous; }



    public static boolean draw(ModelPart part, PoseStack pose, VertexConsumer vertices, int light, int overlay, int color) {

        if (current == null || part.skipDraw) return false;

        var model = current.model;

        int index;

        if (part == model.hat) index = 0;

        else if (part == model.jacket) index = 1;

        else if (part == model.leftSleeve) index = 2;

        else if (part == model.rightSleeve) index = 3;

        else if (part == model.leftPants) index = 4;

        else if (part == model.rightPants) index = 5;

        else return false;

        current.parts[index].draw(part, pose, vertices, light, overlay, color, DRAWING);

        return true;

    }



    private static VoxelSkinMesh[] build(EyeTexturePainter skin, boolean slim) {

        int arm = slim ? 3 : 4;

        return new VoxelSkinMesh[]{

                VoxelSkinMesh.build(skin, 32, 0, -4, -8, -4, 8, 8, 8, .58f),

                VoxelSkinMesh.build(skin, 16, 32, -4, 0, -2, 8, 12, 4, .43f),

                VoxelSkinMesh.build(skin, 48, 48, -1, -2, -2, arm, 12, 4, .43f),

                VoxelSkinMesh.build(skin, 40, 32, slim ? -2 : -3, -2, -2, arm, 12, 4, .43f),

                VoxelSkinMesh.build(skin, 0, 48, -2, 0, -2, 4, 12, 4, .43f),

                VoxelSkinMesh.build(skin, 0, 32, -2, 0, -2, 4, 12, 4, .43f)

        };

    }

}



