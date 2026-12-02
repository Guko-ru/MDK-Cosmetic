package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorShipDeck;
import com.mdk.cosmetic.CollectorShipPose;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mdkcosmetic_validation")
@PrefixGameTestTemplate(false)
public final class CollectorShipCollisionTests {
    private static final CollectorShipPose IDENTITY=new CollectorShipPose(Vec3.ZERO,0,0,0,0);
    private CollectorShipCollisionTests() {}

    @GameTest(template="automation_empty")
    public static void physicalVoxelFacesAndMovingReferenceFrames(GameTestHelper helper){runChecks();helper.succeed();}
    public static void main(String[] arguments){runChecks();System.out.println("Ship exact collision checks passed");}

    public static void runChecks(){
        var floor=new AABB(-4,-1,-4,4,0,4);
        var deck=new CollectorShipDeck.Frame(IDENTITY,List.of(floor));
        var standing=body(new Vec3(0,0,0));
        var walking=deck.resolve(standing,new Vec3(.3,-.08,.1),.6);
        near(walking.x,.3,"Walking preserves full forward speed on a floor");
        near(walking.z,.1,"Walking preserves lateral speed on a floor");
        near(walking.y,0,"Gravity stops on the real top face");
        var falling=deck.resolve(body(new Vec3(0,1.5,0)),new Vec3(0,-3,0),0);
        near(falling.y,-1.5,"Fast falls land on a floor without tunnelling");
        var unstuck=deck.resolve(body(new Vec3(0,-.03,0)),Vec3.ZERO,0);
        check(unstuck.y>.029 && unstuck.y<.04,"Small boarding overlap has a bounded upward correction");
        check(!deck.overlaps(standing.move(unstuck).deflate(.0001)),"Depenetration exits the solid union");

        var wall=new AABB(1,-1,-4,1.05,4,4);
        var room=new CollectorShipDeck.Frame(IDENTITY,List.of(floor,wall,new AABB(-4,2,-4,4,3,4)));
        var hitting=room.resolve(standing,new Vec3(20,-.08,.8),0);
        near(hitting.x,.7,"Swept collision catches a very thin wall at high speed");
        near(hitting.z,.8,"Wall collision keeps tangential movement");
        var jumping=room.resolve(standing,new Vec3(0,.8,0),0);
        near(jumping.y,.2,"The underside of a ceiling blocks upward movement");

        var slab=new AABB(.9,0,-1,1.9,.5,1);
        var steps=new CollectorShipDeck.Frame(IDENTITY,List.of(floor,slab));
        var stepped=steps.resolve(standing,new Vec3(1,-.08,0),.6);
        near(stepped.x,1,"A lower slab can be stepped onto");
        near(stepped.y,.5,"A half-block step uses its actual half-block height");
        var blocked=steps.resolve(standing,new Vec3(1,-.08,0),0);
        near(blocked.x,.6,"Disabling step-up keeps the slab's side solid");
        var lowRoom=new CollectorShipDeck.Frame(IDENTITY,List.of(floor,slab,new AABB(-4,2,-4,4,3,4)));
        check(lowRoom.resolve(standing,new Vec3(1,-.08,0),.6).x<.61,"A ceiling prevents stepping into insufficient headroom");

        // The corners of a rotated box's enclosing AABB contain no physical material.
        var yawPose=new CollectorShipPose(Vec3.ZERO,45,0,0,0);
        var rotated=new CollectorShipDeck.Frame(yawPose,List.of(new AABB(-2,-1,-2,2,0,2)));
        var outsideFeet=new Vec3(2.4,0,2.4);
        check(rotated.support(outsideFeet,body(outsideFeet))==null,"Rotated hull broad-phase corners never act as invisible floors");
        check(rotated.collisions(body(outsideFeet).move(0,-.1,0)).isEmpty(),"No-collision queries exclude empty enclosing-box corners");
        check(!rotated.collisions(standing.move(0,-.1,0)).isEmpty(),"Exact downward queries still detect the middle of the deck");

        for(float yaw:new float[]{0,37,120})for(float tilt:new float[]{-8,4,9}){
            var pose=new CollectorShipPose(new Vec3(75,130,-22),yaw,tilt,tilt*.6F,180);
            var tilted=new CollectorShipDeck.Frame(pose,List.of(new AABB(-3,-1,-3,3,0,3)));
            var highFeet=pose.center().add(0,.7,0);
            var contact=tilted.support(highFeet,body(highFeet),1.3);
            check(contact!=null,"A real inclined top face supports an upright player");
            check(Math.abs(contact.surfaceY()-pose.center().y)<.2,"Support uses the local plane under the feet, not a distant enclosing-box corner");
            var feet=new Vec3(highFeet.x,contact.surfaceY()+.0001,highFeet.z);
            var stride=tilted.resolve(body(feet),new Vec3(.2,-.08,.1),0);
            near(stride.x,.2,"Walking on an inclined surface keeps forward speed");
            near(stride.z,.1,"Walking on an inclined surface keeps lateral speed");
            check(!tilted.overlaps(body(feet).move(stride).deflate(.0001)),"Inclined movement ends outside the rotated solid");
            check(tilted.carry(contact,highFeet,pose).equals(highFeet),"An unchanged frame never reprojects a passenger");
            var translated=new CollectorShipPose(pose.center().add(.4,.15,-.2),yaw,tilt,tilt*.6F,180);
            check(tilted.carry(contact,highFeet,translated).subtract(highFeet).distanceToSqr(new Vec3(.4,.15,-.2))<1e-20,
                    "Translation preserves passenger clearance exactly");
        }

        var tiles=new ArrayList<AABB>();
        for(int x=-4;x<=4;x++)tiles.add(new AABB(x,-1,-1,x+1,0,1));
        var tiled=new CollectorShipDeck.Frame(IDENTITY,tiles);
        var acrossTiles=tiled.resolve(body(new Vec3(-2.5,0,0)),new Vec3(5,-.08,0),0);
        near(acrossTiles.x,5,"Interior faces between flush floor tiles do not snag walking");
        near(acrossTiles.y,0,"Crossing many floor tiles does not introduce vertical steps");

        var broadTiles=new ArrayList<AABB>();
        for(int x=-6;x<=6;x++)for(int z=-6;z<=6;z++)broadTiles.add(new AABB(x,-1,z,x+1,0,z+1));
        for(float yaw:new float[]{0,37,85})for(float tilt:new float[]{-8,7}){
            var movingFrame=new CollectorShipDeck.Frame(new CollectorShipPose(Vec3.ZERO,yaw,tilt,tilt*.5F,0),broadTiles);
            Vec3 feet=new Vec3(0,.8,0);
            var support=movingFrame.support(feet,body(feet),1.5);
            check(support!=null,"Repeated walking begins on an inclined tiled floor");
            feet=new Vec3(0,support.surfaceY()+.0001,0);
            for(int tick=0;tick<30;tick++){
                var delta=movingFrame.resolve(body(feet),new Vec3(.1,-.08,.035),.6);
                near(delta.x,.1,"Tilted tile seams preserve forward speed at tick "+tick);
                near(delta.z,.035,"Tilted tile seams preserve lateral speed at tick "+tick);
                feet=feet.add(delta);
                check(!movingFrame.overlaps(body(feet).deflate(.0001)),"Repeated inclined walking never remains embedded");
            }
        }

        var farPose=new CollectorShipPose(new Vec3(20_000_000,180,-20_000_000),37,5,3,0);
        var farDeck=new CollectorShipDeck.Frame(farPose,List.of(new AABB(-3,-1,-3,3,0,3)));
        var farFeet=farPose.center().add(0,.5,0);
        check(farDeck.support(farFeet,body(farFeet),1)!=null,"Collision retains precision near the world border");

        var cubePose=new CollectorShipPose(new Vec3(10,20,30),37,8,-6,0);
        var cube=new CollectorShipDeck.Frame(cubePose,List.of(new AABB(-.5,-.5,-.5,.5,.5,.5)));
        for(var localNormal:List.of(new Vec3(1,0,0),new Vec3(-1,0,0),new Vec3(0,1,0),
                new Vec3(0,-1,0),new Vec3(0,0,1),new Vec3(0,0,-1))){
            var normal=cubePose.toWorld(localNormal).subtract(cubePose.center()).normalize();
            var center=cubePose.center().add(normal.scale(3));
            var start=new AABB(center.x-.3,center.y-.9,center.z-.3,center.x+.3,center.y+.9,center.z+.3);
            var resolved=cube.resolve(start,normal.scale(-5),0);
            check(!cube.overlaps(start.move(resolved).deflate(.0001)),"Each rotated cube face resolves without ending inside the hull");
            check(resolved.distanceToSqr(normal.scale(-5))>.01,"All six rotated cube faces affect an incoming swept body");
        }
    }

    private static AABB body(Vec3 feet){return new AABB(feet.x-.3,feet.y,feet.z-.3,feet.x+.3,feet.y+1.8,feet.z+.3);}
    private static void near(double actual,double expected,String message){check(Math.abs(actual-expected)<.0002,message+" ("+actual+", expected "+expected+")");}
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}
