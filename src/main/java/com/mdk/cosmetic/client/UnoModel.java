package com.mdk.cosmetic.client;



import com.mdk.cosmetic.UnoEntity;

import net.minecraft.client.model.geom.ModelPart;

import net.minecraft.util.Mth;



/** Vanilla wide/slim 64x64 player mesh plus Uno's existing combat keyframes.

 * No custom clothing, weapon or other geometry is part of the body model.

 */

public final class UnoModel extends HumanoidCombatModel<UnoEntity> {



    public UnoModel(ModelPart root, boolean slim) {

        super(root, slim);

    }



    @Override public void setupAnim(HumanoidActorState<UnoEntity> state) {

        super.setupAnim(state);

        UnoEntity entity = state.entity();

        float ageInTicks = state.ageInTicks;

        int action=entity.getAction();

        if (action == UnoEntity.IDLE) return;

        float t = entity.actionSeconds();

        resetCombatPose();

        switch (action) {

            case UnoEntity.SLASH_LEFT -> applySlashLeft(t);

            case UnoEntity.SLASH_RIGHT -> applySlashRight(t);

            case UnoEntity.HEAVY_SLASH -> applyHeavySlash(t);

            case UnoEntity.UPPERCUT -> applyUppercut(t);

            case UnoEntity.DODGE -> applyDodge(t);

            case UnoEntity.DASH -> applyDash(t);

            case UnoEntity.SWEEP_BURST -> applySweepBurst(t);

            case UnoEntity.FINISHER -> applyFinisher(t);

            case UnoEntity.EAT_APPLE -> {

                rightArm.xRot = -1.5F + Mth.sin(ageInTicks * 2.7F)*0.18F;

                rightArm.yRot = -0.17F;

                leftArm.xRot = -1.3F + Mth.sin(ageInTicks * 2.7F)*0.15F;

                leftArm.yRot = 0.15F;

            }

            default -> { }

        }

        syncOuterLayers();

    }

}

