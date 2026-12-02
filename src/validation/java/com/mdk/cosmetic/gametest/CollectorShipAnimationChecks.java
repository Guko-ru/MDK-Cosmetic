package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorShipSeat;
import com.mdk.cosmetic.client.CollectorShipPlayerAnimation;
import com.mdk.cosmetic.client.CollectorShipRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.phys.Vec3;

/** Small checks called from the native moving-ship client probe. */
final class CollectorShipAnimationChecks {
    private CollectorShipAnimationChecks() {}

    public static void main(String[] args){math();System.out.println("Ship animation geometry and relative-gait checks passed");}

    static void math(){
        check(CollectorShipPlayerAnimation.walkTarget(Vec3.ZERO,false)==0,"Idle deck does not drive a walk cycle");
        check(CollectorShipPlayerAnimation.walkTarget(new Vec3(0,.42,0),false)==0,"Normal jumping keeps vanilla horizontal-cycle semantics");
        check(CollectorShipPlayerAnimation.walkTarget(new Vec3(0,.42,0),true)==1,"Flying animations include vertical movement");
        check(Math.abs(CollectorShipPlayerAnimation.walkTarget(new Vec3(.1,0,0),false)-.4)<1E-6,"Walking uses native distance gain");
        var neutralLeft=CollectorShipPlayerAnimation.grip(0,false);
        var neutralRight=CollectorShipPlayerAnimation.grip(0,true);
        check(Math.abs(neutralLeft.x()-neutralRight.x())<1E-6 && Math.abs(neutralLeft.y()+neutralRight.y())<1E-6,"Neutral hands are symmetric");
        var turnedLeft=CollectorShipPlayerAnimation.grip(-48,false);
        var turnedRight=CollectorShipPlayerAnimation.grip(-48,true);
        check(Math.abs(turnedLeft.x()-turnedRight.x())>.3,"Turning moves hands to different heights on the ring");
        check(Math.abs(turnedLeft.x()-neutralLeft.x())>.15 && Math.abs(turnedRight.x()-neutralRight.x())>.15,"Both hands follow helm travel");
    }

    static void stationaryCruise(LocalPlayer player){
        var relative=CollectorShipRenderer.relativeMovement(player);
        check(relative!=null && relative.horizontalDistance()<.02,"Cruising motion is removed from the rider animation frame");
        check(player.walkAnimation.speed()<.08,"Standing passenger has no running cycle while hull cruises");
    }

    static void walking(LocalPlayer player){
        check(player.walkAnimation.speed()>.12,"Actual deck walking still animates the legs");
    }

    static void pilot(LocalPlayer player){
        check(player.getVehicle() instanceof CollectorShipSeat,"Pilot has authoritative helm anchor");
        var seat=(CollectorShipSeat)player.getVehicle();
        check(!seat.shouldRiderSit(),"Helm is a standing control, not a vanilla sitting pose");
        var renderer=(PlayerRenderer)Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player);
        var model=renderer.getModel();
        model.setupAnim(player,0,0,player.tickCount,0,0);
        check(Math.abs(model.leftLeg.xRot)<.1 && Math.abs(model.rightLeg.xRot)<.1,"Pilot legs stay straight");
        check(model.leftArm.xRot<-.5 && model.rightArm.xRot<-.5,"Pilot reaches both hands toward helm");
        check(!model.riding,"Final player skeleton is not seated");
        check(Math.abs(model.leftSleeve.xRot-model.leftArm.xRot)<1E-6 && Math.abs(model.rightSleeve.xRot-model.rightArm.xRot)<1E-6,"Skin sleeves inherit steering pose");
    }

    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}
