package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import com.mdk.cosmetic.client.*;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.util.ArrayList;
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

/** Focused real-client perspective test, independent of the long ship movement regression. */
final class CollectorShipViewClientChecks {
    private static final BlockPos A=new BlockPos(-3,0,0),B=new BlockPos(3,0,0);
    private CollectorShipViewClientChecks(){}
    static void run(LegacyClientContext context,LegacyClientContext.World world){
        boolean hud=Boolean.getBoolean("mdkcosmetic.hudCapture");
        UUID id=UUID.randomUUID();var pose=new CollectorShipPose(new Vec3(96.5,170.5,96.5),0,0,0,0);
        int[] seatId=new int[1];var tagA=new CompoundTag();var tagB=new CompoundTag();
        var previous=context.computeOnClient(game->game.options.getCameraType());
        world.getServer().runOnServer(server->{
            var player=server.getPlayerList().getPlayers().getFirst();var level=player.serverLevel();
            if(hud){
                player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CHAINMAIL_CHESTPLATE));
                player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CHAINMAIL_HELMET));
                player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(60);
                player.setHealth(54);
            }
            for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)level.setBlockAndUpdate(BlockPos.containing(pose.center()).offset(x,-1,z),Blocks.STONE.defaultBlockState());
            var seat=CollectorShipSeat.TYPE.get().create(level);check(seat!=null,"Pilot seat is registered");
            invoke(seat,"attach",new Class<?>[]{UUID.class,Vec3.class},id,new Vec3(0,.5,0));
            var feet=pose.toWorld(new Vec3(0,.5,0));seat.setPos(feet);level.addFreshEntity(seat);seatId[0]=seat.getId();
            player.connection.teleport(feet.x,feet.y,feet.z,0,0);check(player.startRiding(seat,true),"Real server pilot mounts the presentation fixture");
            var a=new CollectorShipViewBlockEntity(A,CollectorShipView.BLOCK.get().defaultBlockState().setValue(CollectorShipView.FACING,Direction.WEST));a.setVisual(true,0x45DDFF,0x99FFFF);
            var b=new CollectorShipViewBlockEntity(B,CollectorShipView.BLOCK.get().defaultBlockState().setValue(CollectorShipView.FACING,Direction.EAST));b.setVisual(true,0x45DDFF,0x99FFFF);
            tagA.merge(a.getUpdateTag(level.registryAccess()));tagA.putLong("CreatedOrder",1);
            tagB.merge(b.getUpdateTag(level.registryAccess()));tagB.putLong("CreatedOrder",2);
        });
        context.waitFor(game->game.player.getVehicle() instanceof CollectorShipSeat
                && (!hud || game.gameMode.canHurtPlayer() && game.player.getMaxHealth()==60 && game.player.getArmorValue()>0));
        try{
            context.runOnClient(game->{
                var parts=new ArrayList<CollectorShip.ShipPart>();
                parts.add(new CollectorShip.ShipPart(A,CollectorShipView.BLOCK.get().defaultBlockState().setValue(CollectorShipView.FACING,Direction.WEST),tagA));
                parts.add(new CollectorShip.ShipPart(B,CollectorShipView.BLOCK.get().defaultBlockState().setValue(CollectorShipView.FACING,Direction.EAST),tagB));
                for(int x=-8;x<=8;x++)for(int z=-6;z<=6;z++)parts.add(new CollectorShip.ShipPart(new BlockPos(x,-1,z),Blocks.STONE.defaultBlockState(),null));
                // The eye is on a deck, immediately behind another solid block and beside a tall rail.
                for(int z=-3;z<=3;z++)for(int y=0;y<=3;y++)parts.add(new CollectorShip.ShipPart(new BlockPos(-5,y,z),Blocks.OAK_PLANKS.defaultBlockState(),null));
                parts.add(new CollectorShip.ShipPart(A.west(),Blocks.STONE.defaultBlockState(),null));
                CollectorShipRenderer.receiveHull(new CollectorShip.Airframe(id,List.copyOf(parts),pose,0,game.level.getGameTime()));
                CollectorShipScreen.open(new CollectorShip.Panel(BlockPos.ZERO,3,64,"",true,false,true,0,id,3));
                if(hud){
                    game.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
                    game.getToasts().clear();
                    orientations(id,tagA,tagB,"observing");
                }
                game.options.setCameraType(CameraType.FIRST_PERSON);
            });
            context.waitTicks(3);
            context.runOnClient(game->{
                check(CollectorShipRenderer.viewPoints(id).size()==2,"Both renderer-owned observer BEs are exposed to F5");
                press(game);check(game.options.getCameraType()==CameraType.THIRD_PERSON_BACK&&!CollectorShipViewClient.custom(),"First F5 retains native rear perspective");
                press(game);check(game.options.getCameraType()==CameraType.THIRD_PERSON_FRONT&&!CollectorShipViewClient.custom(),"Second F5 retains native front perspective");
                press(game);check(CollectorShipViewClient.custom(),"Third F5 selects observer A");
                var point=CollectorShipRenderer.viewPoints(id).getFirst();var frame=CollectorShipViewClient.frame(1);
                check(frame!=null&&frame.position().distanceTo(point.position())>=7.99,"Observer A retains at least eight blocks of overview despite its neighbouring deck and rail");
                var hull=CollectorShipRenderer.localBounds(id).inflate(.4);
                for(int turn:new int[]{0,45,90,135,180,225,270,315,360}){
                    game.player.setYRot(turn);game.player.yRotO=turn;
                    frame=CollectorShipViewClient.frame(1);
                    check(frame!=null&&frame.position().distanceTo(point.position())>=7.99,"Own-ship geometry never collapses the orbit at yaw "+turn);
                    check(!hull.contains(pose.toLocal(frame.position())),"Camera stays outside the carrier's hull at yaw "+turn);
                }
                game.player.setYRot(0);game.player.yRotO=0;
            });
            context.waitTicks(3);context.takeScreenshot("ship-view-camera-a");
            if(hud){
                context.runOnClient(game->press(game));
                context.waitTicks(3);context.takeScreenshot("ship-view-camera-b");
                context.runOnClient(game->{
                    press(game);press(game);press(game);press(game);
                    var broken=tagA.copy();var damage=new CompoundTag();damage.putBoolean("Disabled",true);damage.putInt("Repair",0);broken.put("ShipMechanismDamage",damage);
                    CollectorShipRenderer.receiveParts(new CollectorShip.AirParts(id,List.of(new CollectorShip.ShipPart(A,CollectorShipView.BLOCK.get().defaultBlockState().setValue(CollectorShipView.FACING,Direction.WEST),broken))));
                    orientations(id,tagA,tagB,"disabled");
                    check(CollectorShipViewClient.frame(1)==null && game.options.getCameraType()==CameraType.FIRST_PERSON,"Damaged primary view returns to first person");
                });
                context.waitTicks(3);context.takeScreenshot("ship-view-camera-disabled");
                context.runOnClient(game->{
                    press(game);press(game);press(game);
                    check(CollectorShipViewClient.custom() && CollectorShipRenderer.viewPoints(id).stream().filter(CollectorShipView.CameraPoint::active).count()==1,"Remaining camera is the only active view");
                });
                context.waitTicks(3);context.takeScreenshot("ship-view-camera-single");
                org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_HUD_NATIVE_OK twoCameras damaged soleRemainingCamera armor threeHealthRows");
                return;
            }
            var obstruction=context.computeOnClient(game->BlockPos.containing(CollectorShipViewClient.frame(1).position()));
            world.getServer().runOnServer(server->{var level=server.getPlayerList().getPlayers().getFirst().serverLevel();
                for(var at:BlockPos.betweenClosed(obstruction.offset(-1,-1,-1),obstruction.offset(1,1,1)))level.setBlockAndUpdate(at,Blocks.STONE.defaultBlockState());});
            context.waitFor(game->game.level.getBlockState(obstruction).is(Blocks.STONE));
            context.runOnClient(game->{
                var frame=CollectorShipViewClient.frame(1);
                check(frame!=null,"Real terrain beside the camera leaves a usable exterior view");
                check(!game.level.getBlockCollisions(null,new net.minecraft.world.phys.AABB(frame.position(),frame.position()).inflate(.18)).iterator().hasNext(),"The overview camera never occupies a real terrain block");
                check(!CollectorShipRenderer.localBounds(id).inflate(.4).contains(pose.toLocal(frame.position())),"Terrain clipping cannot pull the camera back into its own ship");
            });
            world.getServer().runOnServer(server->{var level=server.getPlayerList().getPlayers().getFirst().serverLevel();
                for(var at:BlockPos.betweenClosed(obstruction.offset(-1,-1,-1),obstruction.offset(1,1,1)))level.removeBlock(at,false);});
            context.waitFor(game->game.level.getBlockState(obstruction).isAir());
            movingObserver(context,id,pose);
            context.runOnClient(game->{
                press(game);var frame=CollectorShipViewClient.frame(1);var point=CollectorShipRenderer.viewPoints(id).get(1);
                check(frame!=null&&frame.position().distanceTo(point.position())>=7.99,"Next F5 selects observer B without moving the pilot");
                press(game);check(game.options.getCameraType()==CameraType.FIRST_PERSON&&!CollectorShipViewClient.custom(),"F5 wraps from the final observer to first person");
                press(game);press(game);press(game);check(CollectorShipViewClient.custom(),"A second cycle can select the first observer again");
                var broken=tagA.copy();var damage=new CompoundTag();damage.putBoolean("Disabled",true);damage.putInt("Repair",0);broken.put("ShipMechanismDamage",damage);
                CollectorShipRenderer.receiveParts(new CollectorShip.AirParts(id,List.of(new CollectorShip.ShipPart(A,CollectorShipView.BLOCK.get().defaultBlockState().setValue(CollectorShipView.FACING,Direction.WEST),broken))));
                check(CollectorShipViewClient.frame(1)==null&&game.options.getCameraType()==CameraType.FIRST_PERSON&&!CollectorShipViewClient.custom(),"Damage immediately closes the active observer and returns to first person");
                CollectorShipScreen.exitFlight();game.player.stopRiding();
                check(!CollectorShipViewClient.cycle(),"Outside helm use F5 is left to the native handler");
            });
            world.getServer().runOnServer(server->{var player=server.getPlayerList().getPlayers().getFirst();
                check(player.position().distanceToSqr(pose.toWorld(new Vec3(0,.5,0)))<.01,"Cycling cameras never teleports the real server player");});
            org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_VIEW_CLIENT_OK nativePerspectives cameraA cameraB wrap damageReset stationaryPilot");
        }finally{
            context.runOnClient(game->{CollectorShipScreen.exitFlight();if(game.player!=null)game.player.stopRiding();CollectorShipRenderer.remove(id);game.options.setCameraType(previous);});
            world.getServer().runOnServer(server->{var player=server.getPlayerList().getPlayers().getFirst();player.stopRiding();var seat=player.serverLevel().getEntity(seatId[0]);if(seat!=null)seat.discard();});
        }
        settings(context,world);
    }

    private static void orientations(UUID id,CompoundTag a,CompoundTag b,String first){
        CollectorShipScreen.mechanisms(new CollectorShip.MechanismState(id,List.of(
                new CollectorShip.Installation(1,a.getUUID("Identity"),A,"view",first,0),
                new CollectorShip.Installation(2,b.getUUID("Identity"),B,"view","observing",0))));
    }
    private static void movingObserver(LegacyClientContext context,UUID id,CollectorShipPose initial){
        var localCamera=context.computeOnClient(game->initial.toLocal(CollectorShipViewClient.frame(1).position()));
        context.runOnClient(game->{
            long tick=game.level.getGameTime();
            for(int step=1;step<=18;step++){
                var next=new CollectorShipPose(initial.center().add(step*.75,step*.1,step*.25),step*3,step*.35F,-step*.45F,0);
                CollectorShipRenderer.receiveMotion(new CollectorShip.AirPose(id,next,step,tick+step));
            }
        });
        double[] previous={initial.center().x};
        context.waitFor(game->{
            var frame=CollectorShipViewClient.frame(1);
            var render=CollectorShipRenderer.renderPose(id);
            check(render.center().x+1E-6>=previous[0],"Buffered camera playback never steps backwards");
            check(frame!=null && render.toLocal(frame.position()).distanceToSqr(localCamera)<1E-5,
                    "Observer remains fixed in deck space during translation, yaw, pitch and roll");
            previous[0]=render.center().x;
            return render.center().x>=initial.center().x+13.4;
        });
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_MOVING_OBSERVER_OK monotonicPlayback stableDeckOrbit");
    }
    private static void settings(LegacyClientContext context,LegacyClientContext.World world){
        world.getServer().runOnServer(server->{var player=server.getPlayerList().getPlayers().getFirst();
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            player.openMenu(new net.minecraft.world.SimpleMenuProvider((menu,inventory,p)->new CollectorEquipmentMenu(menu,inventory),net.minecraft.network.chat.Component.literal("Equipment")));});
        context.waitFor(game->game.screen instanceof CollectorEquipmentScreen screen&&screen.getMenu().isAdmin());
        context.runOnClient(game->{clickEquipment(game,424,299);clickEquipment(game,365,34);game.getToasts().clear();});
        context.waitTicks(5);
        for(int category=0;category<3;category++){
            final int selected=category;
            context.runOnClient(game->clickEquipment(game,80+selected*151,64));
            context.waitTicks(2);context.takeScreenshot("ship-admin-settings-"+category);
        }
        world.getServer().runOnServer(server->server.getPlayerList().getPlayers().getFirst().closeContainer());
        context.waitForScreen(null);
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_ADMIN_SETTINGS_CLIENT_OK threeCategoriesRendered");
    }
    private static void clickEquipment(Minecraft game,int x,int y){
        var screen=(CollectorEquipmentScreen)game.screen;int w=CollectorEquipmentMenu.WIDTH,h=CollectorEquipmentMenu.HEIGHT;
        float scale=Math.max(.25F,Math.min(1F,Math.min((screen.width-12F)/w,(screen.height-12F)/h)));
        double mx=(Math.round((screen.width/scale-w)/2)+x)*scale,my=(Math.round((screen.height/scale-h)/2)+y)*scale;
        check(screen.mouseClicked(mx,my,GLFW.GLFW_MOUSE_BUTTON_LEFT),"Admin settings category accepts the native scaled click");screen.mouseReleased(mx,my,GLFW.GLFW_MOUSE_BUTTON_LEFT);
    }
    private static void press(Minecraft game){
        boolean before=LegacyClientContext.DISPATCHING_INPUT;LegacyClientContext.DISPATCHING_INPUT=true;
        try{game.keyboardHandler.keyPress(game.getWindow().getWindow(),GLFW.GLFW_KEY_F5,0,GLFW.GLFW_PRESS,0);game.keyboardHandler.keyPress(game.getWindow().getWindow(),GLFW.GLFW_KEY_F5,0,GLFW.GLFW_RELEASE,0);}
        finally{LegacyClientContext.DISPATCHING_INPUT=before;}
    }
    private static Object invoke(Object target,String name,Class<?>[] types,Object...args){try{var method=target.getClass().getDeclaredMethod(name,types);method.setAccessible(true);return method.invoke(target,args);}catch(ReflectiveOperationException error){throw new AssertionError(error);}}
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}
