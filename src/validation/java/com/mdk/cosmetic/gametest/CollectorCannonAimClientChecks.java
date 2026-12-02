package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorCannonOperatorSeat;
import com.mdk.cosmetic.CollectorShipCannon;
import com.mdk.cosmetic.CollectorShipCannonBlockEntity;
import com.mdk.cosmetic.CollectorShipHarpoon;
import com.mdk.cosmetic.CollectorShip;
import com.mdk.cosmetic.CollectorShipPose;
import com.mdk.cosmetic.client.CollectorCannonScreen;
import com.mdk.cosmetic.client.CollectorShipRenderer;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/** Real server manual leases and native mouse/perspective input, for both registered gun types. */
final class CollectorCannonAimClientChecks {
    private static final BlockPos CANNON=new BlockPos(96,170,96),HARPOON=CANNON.east(12);
    private CollectorCannonAimClientChecks(){}

    static void run(LegacyClientContext context,LegacyClientContext.World world){
        var previous=context.computeOnClient(game->game.options.getCameraType());
        try{
            verifyGun(context,world,CANNON,false);
            verifyGun(context,world,HARPOON,true);
            movingFrame(context);
            org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_CANNON_AIM_CLIENT_OK stressCannon harpoon firstPerson nativeMouse noButtons perspectiveLocked leaseReleased");
        }finally{
            context.runOnClient(game->{if(game.screen instanceof CollectorCannonScreen)game.screen.onClose();game.options.setCameraType(previous);});
            world.getServer().runOnServer(server->{var player=server.getPlayerList().getPlayers().getFirst();CollectorShipCannon.closeAllOnHelm(player);});
        }
    }

    private static void movingFrame(LegacyClientContext context){
        UUID ship=UUID.randomUUID(),gun=UUID.randomUUID(),session=UUID.randomUUID();var relative=new BlockPos(2,1,-1);
        var pose=new CollectorShipPose(new Vec3(120.5,178.5,96.5),37,5,-4,0);
        var state=CollectorShipCannon.BLOCK.get().defaultBlockState().setValue(CollectorShipCannon.FACING,Direction.WEST);
        var tag=new CompoundTag();tag.putUUID("Identity",gun);tag.putFloat("Yaw",33);tag.putFloat("Pitch",12);tag.putBoolean("Connected",true);
        var part=new CollectorShip.ShipPart(relative,state,tag);
        var direction=Vec3.directionFromRotation(-12,Direction.WEST.toYRot()+33).normalize();
        try{
            context.runOnClient(game->{
                CollectorShipRenderer.receiveHull(new CollectorShip.Airframe(ship,List.of(part),pose,0,game.level.getGameTime()));
                CollectorCannonScreen.receive(new CollectorShipCannon.ManualState(session,gun,BlockPos.ZERO,33,12,0,true,2,"cannon",ship,relative,Direction.WEST));
            });
            context.waitTicks(4);
            Vec3[] before={null};
            context.runOnClient(game->{
                var frame=CollectorCannonScreen.cameraFrame(1);var current=CollectorShipRenderer.renderPose(ship);
                check(frame!=null,"The detached ship's gun supplies a sight before its operator entity arrives");
                var expected=current.toWorld(direction).subtract(current.center()).normalize();
                check(expected.dot(Vec3.directionFromRotation(frame.pitch(),frame.yaw()))>.999,"The sight includes the ship's yaw, pitch and roll");
                var local=current.toLocal(frame.position());
                check(local.distanceToSqr(Vec3.atLowerCornerOf(relative))<12,"The moving sight stays close to its actual barrel in ship-local coordinates");
                before[0]=frame.position();
                var next=new CollectorShipPose(pose.center().add(6,1,-4),pose.yaw()+32,-2,4,0);
                CollectorShipRenderer.receiveMotion(new CollectorShip.AirPose(ship,next,1,game.level.getGameTime()));
            });
            context.waitTicks(8);
            context.runOnClient(game->{
                var frame=CollectorCannonScreen.cameraFrame(1);var current=CollectorShipRenderer.renderPose(ship);
                var expected=current.toWorld(direction).subtract(current.center()).normalize();
                check(frame!=null&&frame.position().distanceToSqr(before[0])>2,"Translation and rotation of the ship carry the sight with the gun");
                check(expected.dot(Vec3.directionFromRotation(frame.pitch(),frame.yaw()))>.999,"The carried sight remains aligned after ship movement");
                check(game.options.getCameraType()==CameraType.FIRST_PERSON,"A moving ship does not re-enable third-person manual aim");
            });
        }finally{context.runOnClient(game->{CollectorCannonScreen.end(session);CollectorShipRenderer.remove(ship);});}
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_CANNON_MOVING_SIGHT_OK translation yaw pitch roll delayedSeat");
    }

    private static void verifyGun(LegacyClientContext context,LegacyClientContext.World world,BlockPos at,boolean harpoon){
        world.getServer().runOnServer(server->{
            var player=server.getPlayerList().getPlayers().getFirst();var level=player.serverLevel();
            CollectorShipCannon.closeAllOnHelm(player);player.closeContainer();
            for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++){
                level.setBlockAndUpdate(at.offset(x,-1,z),Blocks.STONE.defaultBlockState());
                for(int y=0;y<=3;y++)level.removeBlock(at.offset(x,y,z),false);
            }
            level.setBlockAndUpdate(at,(harpoon?CollectorShipHarpoon.BLOCK.get():CollectorShipCannon.BLOCK.get()).defaultBlockState()
                    .setValue(CollectorShipCannon.FACING,Direction.EAST));
            var gun=(CollectorShipCannonBlockEntity)level.getBlockEntity(at);gun.setOwner(player.getUUID());gun.aim(-27,16);
            if(harpoon){
                var shape=gun.getBlockState().getCollisionShape(level,at).bounds();
                check(shape.minX>=0 && shape.minZ>=0 && shape.maxX<=1 && shape.maxZ<=1 && shape.maxY<=1,"Harpoon leaves all neighbouring walking cells clear");
                check(gun.operatorFeet(BlockPos.ZERO).horizontalDistance()<.5,"The swivelling seat stays over its mounting block");
            }
            player.connection.teleport(at.getX()-2.5,at.getY(),at.getZ()+.5,95,35);
        });
        context.waitTicks(12);
        context.runOnClient(game->game.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        world.getServer().runOnServer(server->{var player=server.getPlayerList().getPlayers().getFirst();var gun=(CollectorShipCannonBlockEntity)player.serverLevel().getBlockEntity(at);
            CollectorShipCannon.open(player,gun);check(CollectorShipCannon.isBusy(gun)&&player.getVehicle() instanceof CollectorCannonOperatorSeat,"The native manual interaction acquires a real operator lease");});
        context.waitFor(game->game.screen instanceof CollectorCannonScreen&&CollectorCannonScreen.aiming()&&CollectorCannonScreen.cameraFrame(1)!=null
                &&game.level.getBlockEntity(at) instanceof CollectorShipCannonBlockEntity);
        context.waitTicks(3);
        float[] initial={0,0};
        context.runOnClient(game->{
            check(game.options.getCameraType()==CameraType.FIRST_PERSON,"Manual operation immediately replaces a previously selected third-person view");
            var frame=CollectorCannonScreen.cameraFrame(1);var gun=(CollectorShipCannonBlockEntity)game.level.getBlockEntity(at);
            check(frame!=null&&gun!=null,"Both real gun state and barrel camera are available to the client");
            var direction=gun.localDirection();var view=Vec3.directionFromRotation(frame.pitch(),frame.yaw());
            check(direction.dot(view)>.999,"The opening camera faces the existing barrel direction, independent of the player's old look");
            check(frame.position().y>at.getY()+.7,"The sight is raised above the cannon body");
            check(frame.position().distanceToSqr(Vec3.atCenterOf(at))<12,"The sight belongs to the cannon, rather than the operator's remote position");
            var camera=game.gameRenderer.getMainCamera();
            check(camera.getPosition().distanceToSqr(frame.position())<.15,"Native Camera.setup uses the barrel camera's actual position");
            initial[0]=frame.yaw();initial[1]=frame.pitch();
            press(game,GLFW.GLFW_KEY_F5);check(game.options.getCameraType()==CameraType.FIRST_PERSON,"F5 cannot switch perspective while operating the gun");
        });
        context.waitTicks(2);
        context.runOnClient(game->check(game.options.getCameraType()==CameraType.FIRST_PERSON,"No queued F5 click switches perspective on the following tick"));

        // Exercise the real native MouseHandler without pressing or dragging any mouse button.
        context.getInput().setCursorPos(450,300);context.waitTick();
        // Native MouseHandler ignores the first movement after screen capture; Screen also needs its initial sample.
        context.getInput().setCursorPos(490,280);context.waitTick();
        context.runOnClient(game->game.mouseHandler.handleAccumulatedMovement());
        context.waitTicks(4);
        context.runOnClient(game->{var frame=CollectorCannonScreen.cameraFrame(1);initial[0]=frame.yaw();initial[1]=frame.pitch();});
        context.getInput().setCursorPos(570,240);
        context.waitTicks(12);
        context.runOnClient(game->{
            var frame=CollectorCannonScreen.cameraFrame(1);
            check(frame!=null&&Math.abs(net.minecraft.util.Mth.wrapDegrees(frame.yaw()-initial[0]))>4,"Unbuttoned mouse movement turns the barrel sight");
            check(Math.abs(frame.pitch()-initial[1])>2,"Unbuttoned vertical mouse movement raises or lowers the sight");
            var gun=(CollectorShipCannonBlockEntity)game.level.getBlockEntity(at);
            check(gun.localDirection().dot(Vec3.directionFromRotation(frame.pitch(),frame.yaw()))>.985,"Authoritative barrel rotation catches up to the aiming view");
            check(game.options.getCameraType()==CameraType.FIRST_PERSON,"Aiming preserves first-person mode");
        });
        context.takeScreenshot(harpoon?"harpoon-manual-barrel-sight":"cannon-manual-barrel-sight");
        context.runOnClient(game->press(game,GLFW.GLFW_KEY_ESCAPE));
        context.waitForScreen(null);context.waitTicks(3);
        CameraType[] perspective={null};
        context.runOnClient(game->{
            check(!CollectorCannonScreen.aiming()&&CollectorCannonScreen.cameraFrame(1)==null,"Closing manual control releases the custom camera");
            perspective[0]=game.options.getCameraType();press(game,GLFW.GLFW_KEY_F5);
        });
        context.waitTicks(2);
        context.runOnClient(game->{check(game.options.getCameraType()!=perspective[0],"F5 works normally again outside manual control");game.options.setCameraType(CameraType.FIRST_PERSON);});
        world.getServer().runOnServer(server->{var player=server.getPlayerList().getPlayers().getFirst();var gun=(CollectorShipCannonBlockEntity)player.serverLevel().getBlockEntity(at);
            check(!player.isPassenger()&&!CollectorShipCannon.isBusy(gun),"Leaving the sight releases the actual server operator and remote-fire lock");});
    }

    private static void press(Minecraft game,int key){
        boolean before=LegacyClientContext.DISPATCHING_INPUT;LegacyClientContext.DISPATCHING_INPUT=true;
        try{game.keyboardHandler.keyPress(game.getWindow().getWindow(),key,0,GLFW.GLFW_PRESS,0);game.keyboardHandler.keyPress(game.getWindow().getWindow(),key,0,GLFW.GLFW_RELEASE,0);}
        finally{LegacyClientContext.DISPATCHING_INPUT=before;}
    }
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}
