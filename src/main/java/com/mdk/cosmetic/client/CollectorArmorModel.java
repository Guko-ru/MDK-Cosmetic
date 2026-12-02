package com.mdk.cosmetic.client;

import net.minecraft.client.renderer.rendertype.RenderTypes;

import com.mdk.cosmetic.client.eyes.BodyRig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.SpriteCoordinateExpander;
import net.minecraft.world.entity.EquipmentSlot;




/** Sculpted plates attached to the posed vanilla armor model. */

final class CollectorArmorModel extends Model<net.minecraft.client.renderer.entity.state.HumanoidRenderState> implements CustomArmorGeometryModel {

    private final ModelPart plates = buildPlates();

    private HumanoidModel<?> original;

    private EquipmentSlot slot;



    CollectorArmorModel() {

        super(new ModelPart(java.util.List.of(), java.util.Map.of()), RenderTypes::armorCutoutNoCull);

    }



    Model bind(HumanoidModel<?> model, EquipmentSlot equipmentSlot) {

        original = model;

        slot = equipmentSlot;

        return this;

    }



    @Override

    public void renderGeometry(PoseStack pose, VertexConsumer vertices, int light, int overlay, int color) {

        original.renderToBuffer(pose, vertices, light, overlay, color);

        if (vertices instanceof SpriteCoordinateExpander) return;

        pose.pushPose();

        if (ArmorRendering.baby()) {

            pose.scale(.5F, .5F, .5F);

            pose.translate(0, 1.5, 0);

        }

        switch (slot) {

            case CHEST -> {

                renderPlate("torso", original.body, pose, vertices, light, overlay, color);

                renderPlate("shoulder_left", original.leftArm, pose, vertices, light, overlay, color);

                renderPlate("shoulder_right", original.rightArm, pose, vertices, light, overlay, color);

                renderPlate("vambrace_left", original.leftArm, pose, vertices, light, overlay, color, true);

                renderPlate("vambrace_right", original.rightArm, pose, vertices, light, overlay, color, true);

            }

            case LEGS -> {

                renderPlate("hip", original.body, pose, vertices, light, overlay, color);

                renderPlate("leg", original.leftLeg, pose, vertices, light, overlay, color);

                renderPlate("leg", original.rightLeg, pose, vertices, light, overlay, color);

                renderPlate("shin", original.leftLeg, pose, vertices, light, overlay, color, true);

                renderPlate("shin", original.rightLeg, pose, vertices, light, overlay, color, true);

            }

            case FEET -> {

                renderPlate("boot", original.leftLeg, pose, vertices, light, overlay, color, true);

                renderPlate("boot", original.rightLeg, pose, vertices, light, overlay, color, true);

            }

            default -> { }

        }

        pose.popPose();

    }



    private void renderPlate(String part, ModelPart bone, PoseStack pose, VertexConsumer vertices, int light, int overlay, int color) {

        renderPlate(part, bone, pose, vertices, light, overlay, color, false);

    }



    private void renderPlate(String part, ModelPart bone, PoseStack pose, VertexConsumer vertices, int light, int overlay,

                             int color, boolean lower) {

        if (!bone.visible) return;

        pose.pushPose();

        bone.translateAndRotate(pose);

        if (lower) BodyRig.attachLowerLimb(bone, pose);

        plates.getChild(part).render(pose, vertices, light, overlay, color);

        pose.popPose();

    }



    private static ModelPart buildPlates() {

        var mesh = new MeshDefinition();

        var root = mesh.getRoot();

        root.addOrReplaceChild("torso", CubeListBuilder.create()

                .texOffs(32, 0).addBox(-3, 1, -3.65F, 6, 3, 1)

                .texOffs(16, 0).addBox(-2, 4, -3.55F, 4, 3, 1)

                .texOffs(16, 0).addBox(-1.5F, 7, -3.4F, 3, 3, 1)

                .texOffs(0, 0).addBox(-2, 0, 2.65F, 4, 10, 1)

                .texOffs(48, 0).addBox(-.5F, 2, 3.6F, 1, 6, 1), PartPose.ZERO)

                .addOrReplaceChild("gem", CubeListBuilder.create().texOffs(48, 0).addBox(-1, -1, -.45F, 2, 2, 1),

                        PartPose.offsetAndRotation(0, 2.65F, -3.8F, 0, 0, (float) (Math.PI / 4)));

        for (int side : List.of(-1, 1)) {

            float start = side < 0 ? -5.7F : -.3F;

            var shoulder = root.addOrReplaceChild(side < 0 ? "shoulder_right" : "shoulder_left",

                    CubeListBuilder.create()

                            .texOffs(0, 0).addBox(start, -2.65F, -3.15F, 6, 2, 6)

                            .texOffs(32, 0).addBox(start + .35F, -2.92F, -2.75F, 5, 1, 5)

                            .texOffs(16, 0).addBox(side < 0 ? -6 : 3, -.65F, -2.8F, 3, 3, 5), PartPose.ZERO);

            float vambraceX = side < 0 ? -4.5F : 1.5F;

            root.addOrReplaceChild(side < 0 ? "vambrace_right" : "vambrace_left", CubeListBuilder.create()

                    .texOffs(32, 0).addBox(vambraceX, 6, -2.95F, 3, 4, 1)

                    .texOffs(48, 0).addBox(vambraceX, 7, -3.1F, 3, 1, 1), PartPose.ZERO);

            shoulder.addOrReplaceChild("flared_rim", CubeListBuilder.create()

                    .texOffs(32, 0).addBox(side < 0 ? -2.45F : -.55F, -.55F, -2.6F, 3, 1, 5)

                    .texOffs(48, 0).addBox(side < 0 ? -2.3F : -.3F, -.7F, -2.5F, 2, 1, 1),

                    PartPose.offsetAndRotation(side * 4.05F, -1.3F, 0, 0, 0, side * .28F));

        }

        root.addOrReplaceChild("hip", CubeListBuilder.create()

                .texOffs(32, 0).addBox(-3, 9.2F, -2.95F, 6, 2, 1)

                .texOffs(48, 0).addBox(-1, 9.65F, -3.15F, 2, 1, 1), PartPose.ZERO);

        root.addOrReplaceChild("leg", CubeListBuilder.create()

                .texOffs(16, 0).addBox(-2, .3F, -2.85F, 4, 4, 1)

                .texOffs(32, 0).addBox(-1.65F, 4.35F, -2.95F, 3, 2, 1)

                .texOffs(48, 0).addBox(-.45F, 4.55F, -3.1F, 1, 1, 1), PartPose.ZERO);

        root.addOrReplaceChild("shin", CubeListBuilder.create()

                .texOffs(16, 0).addBox(-1.5F, 6.1F, -2.8F, 3, 3, 1), PartPose.ZERO);

        root.addOrReplaceChild("boot", CubeListBuilder.create()

                .texOffs(0, 0).addBox(-2.5F, 10.1F, -3.8F, 5, 2, 6)

                .texOffs(32, 0).addBox(-2.1F, 9.3F, -3.6F, 4, 1, 3)

                .texOffs(16, 0).addBox(-2, 6.5F, -3.1F, 4, 3, 1)

                .texOffs(48, 0).addBox(-1.25F, 7.05F, -3.25F, 2, 1, 1), PartPose.ZERO);

        return LayerDefinition.create(mesh, 64, 32).bakeRoot();

    }

}

