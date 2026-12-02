package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mdk.cosmetic.client.eyes.ExternalSkinPose;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "dev.tr7zw.skinlayers.render.CustomizableModelPart", remap = false)
abstract class SkinLayersMeshMixin {
    @Unique private Vector4f[] mdk$quad;

    @Inject(method = "compile", at = @At("HEAD"), require = 0)
    private void mdk$readPart(ModelPart part, PoseStack.Pose pose, VertexConsumer vertices, int light,
                             int overlay, int color, CallbackInfo callback) {
        mdk$quad = null;
        ExternalSkinPose.begin(part, pose);
    }

    @ModifyExpressionValue(method = "compile", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, ordinal = 1,
            target = "Ldev/tr7zw/skinlayers/render/CustomizableModelPart;vector4f:[Lorg/joml/Vector4f;"), require = 0)
    private Vector4f[] mdk$trackVertices(Vector4f[] vertices) {
        mdk$quad = vertices;
        return vertices;
    }

    @ModifyArg(method = "compile", at = @At(value = "INVOKE",
            target = "Lorg/joml/Matrix3f;transform(Lorg/joml/Vector3f;)Lorg/joml/Vector3f;"), require = 0)
    private Vector3f mdk$bendLayer(Vector3f normal) {
        return mdk$quad == null ? normal : ExternalSkinPose.deform(normal, mdk$quad);
    }

    @WrapOperation(method = "compile", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/model/geom/ModelPart$Cube;compile(Lcom/mojang/blaze3d/vertex/PoseStack$Pose;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"),
            remap = false, require = 0)
    private void mdk$bendCube(ModelPart.Cube cube, PoseStack.Pose pose, VertexConsumer out, int light, int overlay,
                              int color, Operation<Void> draw) {
        if (!ExternalSkinPose.drawCube(cube, pose, out, light, overlay, color))
            draw.call(cube, pose, out, light, overlay, color);
    }
}

