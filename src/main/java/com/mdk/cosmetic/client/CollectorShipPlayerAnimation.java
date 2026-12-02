package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorShipSeat;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;




/** Visual player motion in the deck frame; it never changes player movement or camera input. */

public final class CollectorShipPlayerAnimation {

    public record Arm(float x,float y,float z) {}



    private CollectorShipPlayerAnimation() {}



    public static Vec3 movement(Entity actor){

        return actor.getVehicle() instanceof CollectorShipSeat ? Vec3.ZERO : CollectorShipRenderer.relativeMovement(actor);

    }



    public static Float bodyYaw(LivingEntity actor){

        if(!(actor.getVehicle() instanceof CollectorShipSeat seat))return null;

        var frame=CollectorShipRenderer.renderPose(seat.ship());

        return frame==null ? null : frame.yaw()+seat.localYaw();

    }



    /** Matches vanilla's walk-cycle gain and leaves its smoothing and jump semantics intact. */

    public static float walkTarget(Vec3 movement,boolean includeVertical){

        double length=Math.sqrt(movement.x*movement.x+movement.z*movement.z+(includeVertical ? movement.y*movement.y : 0));

        return length<1.0E-4 ? 0 : (float)Math.min(length*4,1);

    }



    /** Shoulder-to-ring grip geometry in model space, using the helm's actual rotation. */

    public static Arm grip(float wheelDegrees,boolean right){

        double angle=Math.toRadians(wheelDegrees),side=right ? -1 : 1;

        double gripX=side*.30*Math.cos(angle)-.18*Math.sin(angle);

        double gripY=side*.30*Math.sin(angle)+.18*Math.cos(angle);

        double across=gripX-side*.3125,forward=.625,down=.4375-gripY;

        return new Arm((float)-Math.atan2(Math.hypot(forward,across),down),

                (float)-Math.atan2(across,forward),0);

    }



    /** Applied before PlayerModel copies its arms to sleeves and armor layers copy the skeleton. */

    public static void pose(HumanoidModel<?> model,LivingEntity actor,float age){

        if(!(actor.getVehicle() instanceof CollectorShipSeat seat))return;

        float partial=Math.clamp(age-actor.tickCount,0F,1F);

        

        model.body.xRot=model.body.yRot=model.body.zRot=0;

        model.body.y=0;model.head.y=model.hat.y=0;

        var bodyYaw=bodyYaw(actor);

        if(bodyYaw!=null){

            float look=net.minecraft.util.Mth.rotLerp(partial,actor.yHeadRotO,actor.yHeadRot);

            model.head.yRot=net.minecraft.util.Mth.clamp(net.minecraft.util.Mth.wrapDegrees(look-bodyYaw),-85,85)*net.minecraft.util.Mth.DEG_TO_RAD;

            model.hat.loadPose(model.head.storePose());

        }

        model.leftLeg.xRot=model.rightLeg.xRot=.025F;

        model.leftLeg.yRot=.035F;model.rightLeg.yRot=-.035F;

        model.leftLeg.zRot=model.rightLeg.zRot=0;

        model.leftLeg.y=model.rightLeg.y=12;

        model.leftLeg.z=model.rightLeg.z=0;

        model.leftArm.y=model.rightArm.y=2;

        model.leftArm.z=model.rightArm.z=0;

        model.leftArm.x=5;model.rightArm.x=-5;

        var left=grip(seat.wheelAngle(partial),false);

        var right=grip(seat.wheelAngle(partial),true);

        model.leftArm.xRot=left.x;model.leftArm.yRot=left.y;model.leftArm.zRot=left.z;

        model.rightArm.xRot=right.x;model.rightArm.yRot=right.y;model.rightArm.zRot=right.z;

    }

}

