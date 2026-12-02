package com.mdk.cosmetic.client;

import net.minecraft.client.renderer.rendertype.RenderTypes;

import com.mdk.cosmetic.client.eyes.BodyRig;
import com.mojang.blaze3d.vertex.*;
import java.util.*;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.entity.EquipmentSlot;




/** Nine independently bound armor roots follow the original player's six posed skeleton parts. */

public final class ArchonArmorModel extends Model<net.minecraft.client.renderer.entity.state.HumanoidRenderState> implements CustomArmorGeometryModel {

    private final Map<String,ModelPart> bones=new HashMap<>();

    private EquipmentSlot slot;private int clip;private float seconds;private boolean young;

    private HumanoidModel<?> source;

    public ArchonArmorModel(){super(new ModelPart(java.util.List.of(), java.util.Map.of()), RenderTypes::armorCutoutNoCull);for(var n:List.of("head","body","left_arm","right_arm","left_leg","right_leg"))bones.put(n,new ModelPart(List.of(),Map.of()));}

    public void bind(HumanoidModel<?> source,EquipmentSlot slot){

        this.source=source;this.slot=slot;young=ArmorRendering.baby();bones.get("head").loadPose(source.head.storePose());bones.get("body").loadPose(source.body.storePose());

        bones.get("left_arm").loadPose(source.leftArm.storePose());bones.get("right_arm").loadPose(source.rightArm.storePose());bones.get("left_leg").loadPose(source.leftLeg.storePose());bones.get("right_leg").loadPose(source.rightLeg.storePose());

    }

    public void animate(int clip,float seconds){this.clip=clip;this.seconds=seconds;}

    @Override public void renderGeometry(PoseStack pose,VertexConsumer out,int light,int overlay,int color){

        if(slot==null)return;

        for(var root:ArchonArmorGeometry.INSTANCE.roots(slot)){

            if (root.bone().equals("left_arm") && !source.leftArm.visible

                    || root.bone().equals("right_arm") && !source.rightArm.visible

                    || root.bone().equals("body") && !source.body.visible) continue;

            pose.pushPose();if(young){float scale=slot==EquipmentSlot.HEAD?.75f:.5f;pose.scale(scale,scale,scale);pose.translate(0,slot==EquipmentSlot.HEAD?1:1.5,0);}

            bones.get(root.bone()).translateAndRotate(pose);

            if (slot == EquipmentSlot.FEET) {

                BodyRig.attachLowerLimb(root.bone().equals("left_leg") ? source.leftLeg : source.rightLeg, pose);

            }

            float jointAngle = switch (root.bone()) {

                case "left_arm" -> BodyRig.bend(source.leftArm);

                case "right_arm" -> BodyRig.bend(source.rightArm);

                case "left_leg" -> BodyRig.bend(source.leftLeg);

                case "right_leg" -> BodyRig.bend(source.rightLeg);

                default -> 0;

            };

            pose.scale(1/16f,-1/16f,1/16f);

            ArchonArmorGeometry.INSTANCE.renderRoot(root.node(),pose,out,light,overlay,color,clip,seconds,jointAngle);pose.popPose();

        }

    }

}

