package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.progression.AshSoldier;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import java.lang.reflect.Field;
import java.util.List;
import org.slf4j.LoggerFactory;

final class PatrolArmorProbe {
    private static boolean checked;
    @SuppressWarnings({"rawtypes","unchecked"})
    static boolean verify(Minecraft mc, AshSoldier soldier) {
        if (checked) return true;
        try {
            var renderer=(LivingEntityRenderer)mc.getEntityRenderDispatcher().getRenderer(soldier);
            var parent=(PlayerModel)renderer.getModel();
            Field layers=LivingEntityRenderer.class.getDeclaredField("layers");
            layers.setAccessible(true);
            var armor=(HumanoidArmorLayer)((List<?>)layers.get(renderer)).stream().filter(HumanoidArmorLayer.class::isInstance).findFirst().orElseThrow();
            Field inner=HumanoidArmorLayer.class.getDeclaredField("innerModel");
            Field outer=HumanoidArmorLayer.class.getDeclaredField("outerModel");
            inner.setAccessible(true);
            outer.setAccessible(true);
            for(int tick:new int[]{0,10,26}) {
                parent.setupAnim(soldier, 1f,.65f,tick,.4f, .2f);
                var buffers=mc.renderBuffers().bufferSource();
                armor.render(new PoseStack(),buffers,0xf000f0,soldier,1,.65f,0,tick,.4f,.2f);
                for (HumanoidModel rig:List.of((HumanoidModel)inner.get(armor),(HumanoidModel)outer.get(armor))) {
                    same(rig.leftArm,parent.leftArm); same(rig.rightArm,parent.rightArm);
                    same(rig.leftLeg,parent.leftLeg); same(rig.rightLeg,parent.rightLeg);
                }
                same(parent.leftPants,parent.leftLeg); same(parent.rightPants,parent.rightLeg);
                same(parent.leftSleeve,parent.leftArm); same(parent.rightSleeve,parent.rightArm);
            }
            checked=true;
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_PATROL_ARMOR_OK three airborne frames, sleeves, pants and both equipped armor rigs");
            return true;
        } catch(ReflectiveOperationException ex) {throw new AssertionError(ex);}
    }
    private static void same(ModelPart actual,ModelPart expected) {
        if(Math.abs(actual.xRot-expected.xRot)+Math.abs(actual.yRot-expected.yRot)+Math.abs(actual.zRot-expected.zRot)>.0001f)
            throw new AssertionError("Air patrol armor or outer skin desynchronized");
    }
}
