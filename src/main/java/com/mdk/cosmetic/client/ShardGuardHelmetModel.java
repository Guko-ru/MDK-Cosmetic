package com.mdk.cosmetic.client;

import net.minecraft.client.renderer.rendertype.RenderTypes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.rendertype.RenderType;




/** Runs through the native armor layer, so players, armor stands and the mimic boss share one model. */

public final class ShardGuardHelmetModel extends Model<net.minecraft.client.renderer.entity.state.HumanoidRenderState> implements CustomArmorGeometryModel {

    private final ModelPart head=new ModelPart(List.of(),Map.of());

    private int clip;private float time;private boolean young;

    public ShardGuardHelmetModel(){super(new ModelPart(java.util.List.of(), java.util.Map.of()), RenderTypes::armorCutoutNoCull);}

    public void copyHead(HumanoidModel<?> original){head.loadPose(original.head.storePose());young=ArmorRendering.baby();}

    public void animate(int clip,float seconds){this.clip=clip;this.time=seconds;}

    @Override public void renderGeometry(PoseStack pose,VertexConsumer out,int light,int overlay,int color){

        pose.pushPose();

        if(young){pose.scale(.75f,.75f,.75f);pose.translate(0,1,0);}

        head.translateAndRotate(pose);

        // Blockbench's wearable head is Y-up, with its lower edge at zero. Vanilla heads are Y-down.

        pose.scale(1/16f,-1/16f,1/16f);

        ShardGuardHelmetGeometry.INSTANCE.render(pose,out,light,overlay,color,clip,time);

        pose.popPose();

    }

}

