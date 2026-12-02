package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorShipLadder;
import com.mdk.cosmetic.CollectorShipLadderBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import com.mdk.cosmetic.platform.FabricLifecycle;
import com.mdk.cosmetic.platform.client.ClientEvents.ModelEvent;

/** A single winch BE; cached rope spans are repeated without spawning physical segment entities. */
final class CollectorShipLadderRenderer implements BlockEntityRenderer<CollectorShipLadderBlockEntity> {
    private static final ModelResourceLocation DRUM = model("_drum"), LIGHTS = model("_lights"),
            SEGMENT = model("_segment"), RAILS = model("_rails"), RUNG = model("_rung");
    private static final RenderType TYPE = RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS);
    private static final double ROPE_Z = -.3;
    private static final double VISIBLE_RADIUS_SQR = 112 * 112;

    CollectorShipLadderRenderer(BlockEntityRendererProvider.Context context) { }

    static void registerModels(FabricLifecycle bus) {
        bus.addListener((ModelEvent.RegisterAdditional event) -> {
            event.register(DRUM); event.register(LIGHTS); event.register(SEGMENT);
            event.register(RAILS); event.register(RUNG);
        });
    }

    private static ModelResourceLocation model(String suffix) {
        return com.mdk.cosmetic.platform.client.ContextualModel.standalone(ResourceLocation.fromNamespaceAndPath(
                "mdkcosmetic", "block/collector_ship_ladder" + suffix));
    }

    // The mount may be high above the camera while its rope is directly next to the player.
    @Override public int getViewDistance() { return 512; }

    public AABB getRenderBoundingBox(CollectorShipLadderBlockEntity winch) {
        return new AABB(winch.getBlockPos()).inflate(.55, .1, .55)
                .expandTowards(0, -Math.max(0, winch.extension(1)), 0);
    }

    @Override public void render(CollectorShipLadderBlockEntity winch, float partial,
            PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (winch.getLevel() == null) return;
        double extension = winch.extension(partial);
        if (!Double.isFinite(extension)) return;
        extension = Math.max(0, extension);
        if(com.mdk.cosmetic.CollectorShipMechanismDamage.disabled(winch))extension=Math.min(extension,.5);
        var state = winch.getBlockState();
        pose.pushPose();
        pose.translate(.5, 0, .5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - state.getValue(CollectorShipLadder.FACING).toYRot()));
        pose.translate(-.5, 0, -.5);
        pose.pushPose();
        pose.translate(.5, 9 / 16.0, 6 / 16.0);
        // Negative X rotation carries the front of the drum downwards, matching rope release.
        pose.mulPose(Axis.XP.rotationDegrees((float) (-(extension * 180) % 360)));
        pose.translate(-.5, -9 / 16.0, -6 / 16.0);
        draw(DRUM, winch, pose, buffers, light, overlay);
        pose.popPose();
        if (!com.mdk.cosmetic.CollectorShipMechanismDamage.disabled(winch) && (extension > .01 || winch.direction() != 0))
            draw(LIGHTS, winch, pose, buffers, LightTexture.FULL_BRIGHT, overlay);

        // Cull individual spans in camera space; this also works inside a banked ship's render transform.
        // There are no per-span objects, arrays, vertex builders or game-world block/entity instances.
        int whole = (int) Math.floor(extension);
        var transform = pose.last().pose();
        double x = transform.m00() * .5 + transform.m20() * ROPE_Z + transform.m30();
        double y = transform.m01() * .5 + transform.m21() * ROPE_Z + transform.m31();
        double z = transform.m02() * .5 + transform.m22() * ROPE_Z + transform.m32();
        for (int i = 0; i < whole; i++) {
            double localY = -i;
            double X = x + transform.m10() * localY, Y = y + transform.m11() * localY,
                    Z = z + transform.m12() * localY;
            if (X * X + Y * Y + Z * Z > VISIBLE_RADIUS_SQR) continue;
            pose.pushPose(); pose.translate(0, .5 - i, 0);
            draw(SEGMENT, winch, pose, buffers, light, overlay);
            pose.popPose();
        }
        double remainder = extension - whole;
        if (remainder > .001) {
            pose.pushPose(); pose.translate(0, .5 - whole, 0);
            pose.pushPose(); pose.scale(1, (float) remainder, 1);
            draw(RAILS, winch, pose, buffers, light, overlay);
            pose.popPose();
            for (int rung = 0; rung < 3; rung++) {
                double down = .125 + rung / 3.0;
                if (down + .047 > remainder) break;
                pose.pushPose(); pose.translate(0, -down, 0);
                draw(RUNG, winch, pose, buffers, light, overlay);
                pose.popPose();
            }
            pose.popPose();
        }
        pose.popPose();
    }

    private static void draw(ModelResourceLocation id, CollectorShipLadderBlockEntity winch,
            PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var minecraft = Minecraft.getInstance();
        var model = com.mdk.cosmetic.platform.client.ContextualModel.lookup(minecraft.getModelManager(), id);
        minecraft.getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(TYPE),
                winch.getBlockState(), model, 1, 1, 1, light, overlay);
    }
}
