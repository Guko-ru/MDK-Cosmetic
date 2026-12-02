package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorShipCannon;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;




/** Hands turn the real breech handles while the cannon is being manually operated. */

public final class CollectorCannonPlayerAnimation {

    private record Pose(float yaw,float pitch,float turn,long until){}

    private static final Map<UUID,Pose> POSES=new HashMap<>();

    private static Object level;

    private CollectorCannonPlayerAnimation(){}

    public static void receive(CollectorShipCannon.OperatorPose message){

        var game=Minecraft.getInstance();if(game.level==null)return;

        if(level!=game.level){POSES.clear();level=game.level;}

        if(!message.active())POSES.remove(message.actor());

        else POSES.put(message.actor(),new Pose(message.yaw(),message.pitch(),message.turn(),game.level.getGameTime()+40));

    }

    private static Pose get(LivingEntity actor){

        if(level!=actor.level())return null;var pose=POSES.get(actor.getUUID());

        return pose!=null && actor.level().getGameTime()<pose.until?pose:null;

    }

    public static Float yaw(LivingEntity actor){var pose=get(actor);return pose==null?null:pose.yaw;}

    public static void apply(HumanoidModel<?> model,LivingEntity actor){

        var pose=get(actor);if(pose==null)return;

        var seat=actor.getVehicle() instanceof com.mdk.cosmetic.CollectorCannonOperatorSeat anchor?anchor:null;

        boolean sitting = seat!=null && seat.shouldRiderSit();model.body.xRot=.055F;

        if(sitting){model.leftLeg.xRot=model.rightLeg.xRot=-1.25F;model.leftLeg.yRot=.25F;model.rightLeg.yRot=-.25F;}

        else{

            float step=seat==null?0:seat.walkAmount()*.8F*(float)Math.sin(actor.tickCount*.7);

            model.leftLeg.xRot=step;model.rightLeg.xRot=-step;model.leftLeg.yRot=.025F;model.rightLeg.yRot=-.025F;

        }

        model.head.yRot=net.minecraft.util.Mth.clamp(net.minecraft.util.Mth.wrapDegrees(actor.yHeadRot-pose.yaw),-85,85)*net.minecraft.util.Mth.DEG_TO_RAD;

        model.hat.loadPose(model.head.storePose());

        float turn=(float)Math.toRadians(pose.turn)*.18F;

        model.rightArm.xRot=-1.1F-(float)Math.toRadians(pose.pitch)*.25F;

        model.leftArm.xRot=-1.25F-(float)Math.toRadians(pose.pitch)*.25F;

        model.rightArm.yRot=-.36F+turn;model.leftArm.yRot=.36F+turn;

        model.rightArm.zRot=-.08F;model.leftArm.zRot=.08F;

    }

}

