package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import com.mdk.cosmetic.client.CollectorShipScreen;
import com.mdk.cosmetic.client.CollectorShipRenderer;
import com.mdk.cosmetic.client.MysterySkinScreen;
import com.mdk.cosmetic.client.CollectorLinkScreen;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

final class CollectorShipClientChecks {
    private static final BlockPos BASE=new BlockPos(112,187,57);
    private static final BlockPos CONTROL=BASE.relative(Direction.EAST,3);
    private static final BlockPos HELM=BASE.relative(Direction.EAST,4);
    private static final BlockPos FURNITURE=BASE.relative(Direction.NORTH,4);
    private static final BlockPos CHEST=BASE.relative(Direction.NORTH,5);
    private static final BlockPos FURNACE=BASE.offset(-2,0,4);
    private CollectorShipClientChecks(){}

    static void run(LegacyClientContext context,LegacyClientContext.World world) {
        boolean camerasOnly=Boolean.getBoolean("mdkcosmetic.mountedCameraOnly");
        timelineJitterProbe();
        CollectorShipAnimationChecks.math();
        world.getServer().runOnServer(server->{
            var player=server.getPlayerList().getPlayers().getFirst();
            player.getInventory().selected=0;
            player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(MysteryBlocks.whiteBlockItem(),64));
            player.getInventory().setItem(1,new ItemStack(MysteryBlocks.whiteBlockItem(),32));
            player.gameMode.useItem(player,player.serverLevel(),player.getMainHandItem(),InteractionHand.MAIN_HAND);
        });
        context.waitForScreen(MysterySkinScreen.class);
        context.runOnClient(game->{
            var screen=game.screen;
            float scale=Math.min(1F,Math.min((screen.width-8F)/284,(screen.height-8F)/254));
            int l=Math.round((screen.width/scale-284)/2),t=Math.round((screen.height/scale-254)/2);
            screen.mouseClicked((l+24)*scale,(t+40)*scale,0);
            screen.mouseReleased((l+24)*scale,(t+40)*scale,0);
            for(char c:"minecraft:oak_planks".toCharArray())check(screen.charTyped(c,0),"Skin search input");
            check(screen.mouseClicked((l+22)*scale,(t+62)*scale,0),"Select the searched skin");
            screen.mouseClicked((l+220)*scale,(t+217)*scale,0);
            screen.mouseClicked((l+64)*scale,(t+237)*scale,0);
        });
        context.waitTicks(8);
        context.takeScreenshot("mystery-skin-catalogue");
        context.runOnClient(game->game.setScreen(null));
        UUID[] coreId=new UUID[1];
        world.getServer().runOnServer(server->{
            var player=server.getPlayerList().getPlayers().getFirst();
            var level=player.serverLevel();
            check(player.getMainHandItem().getCount()==64 && MysteryBlocks.skin(player.getMainHandItem())==Blocks.OAK_PLANKS
                    && MysteryBlocks.skin(player.getInventory().getItem(1))==null,"Skin is applied to exactly the held stack");
            check(MysteryBlocks.attachment(player.getMainHandItem()).equals(new MysteryBlocks.Attachment(4,true))
                    && MysteryBlocks.attachment(player.getInventory().getItem(1)).equals(MysteryBlocks.Attachment.DEFAULT),
                    "Attachment controls change only the chosen stack");
            for(int x:new int[]{-10,0,10})for(int z:new int[]{-10,0,10})level.getChunkAt(BASE.offset(x,0,z));
            try {
                var method=CollectorAdmin.class.getDeclaredMethod("build",ServerLevel.class,BlockPos.class,Direction.class,int.class);
                method.setAccessible(true);
                check(method.invoke(null,level,BASE.above(2),Direction.NORTH,4)==null,"Create full ship test memory");
            } catch(ReflectiveOperationException error){throw new AssertionError(error);}
            var mystery=((net.minecraft.world.item.BlockItem)MysteryBlocks.whiteBlockItem()).getBlock().defaultBlockState();
            for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++)if(Math.abs(x)==2 || Math.abs(z)==2)
                level.setBlockAndUpdate(BASE.offset(x,-1,z),mystery);
            for(var dir:Direction.Plane.HORIZONTAL)for(int i=3;i<=5;i++)level.setBlockAndUpdate(BASE.relative(dir,i).below(),mystery);
            for(int x=-5;x<=5;x++)for(int z=-5;z<=5;z++)if(Math.abs(x)>=2 || Math.abs(z)>=2)
                level.setBlockAndUpdate(BASE.offset(x,-1,z),mystery);
            // Dedicated clear deck for continuous-motion probes, beyond the helm and eastern spire.
            for(int x=6;x<=7;x++)for(int z=-5;z<=5;z++)
                level.setBlockAndUpdate(BASE.offset(x,-1,z),mystery);
            level.setBlockAndUpdate(HELM.south().below(),mystery);
            level.setBlockAndUpdate(CONTROL,CollectorShip.CONTROL_ITEM.get().getBlock().defaultBlockState());
            level.setBlockAndUpdate(HELM,CollectorShip.HELM_ITEM.get().getBlock().defaultBlockState());
            level.setBlockAndUpdate(FURNITURE,Blocks.ENCHANTING_TABLE.defaultBlockState());
            level.setBlockAndUpdate(CHEST,Blocks.CHEST.defaultBlockState());
            level.setBlockAndUpdate(FURNACE,Blocks.FURNACE.defaultBlockState());
            // Small native collision course: full walls, a ceiling, a lower slab and a stair's two surfaces.
            for(int y=0;y<=2;y++)level.setBlockAndUpdate(BASE.offset(-5,y,4),mystery);
            level.setBlockAndUpdate(BASE.offset(-4,2,4),mystery);
            level.setBlockAndUpdate(BASE.offset(-4,0,2),Blocks.STONE_BRICK_SLAB.defaultBlockState());
            level.setBlockAndUpdate(BASE.offset(-4,0,-3),Blocks.STONE_BRICK_STAIRS.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.StairBlock.FACING,Direction.NORTH));
            var furnace=(net.minecraft.world.level.block.entity.FurnaceBlockEntity)level.getBlockEntity(FURNACE);
            furnace.setItem(0,new ItemStack(Items.IRON_ORE));
            furnace.setItem(1,new ItemStack(Items.COAL));
            ((ChestBlockEntity)level.getBlockEntity(CHEST)).setItem(0,new ItemStack(Items.EMERALD,19));
            var core=(CollectorMemoryCoreBlockEntity)level.getBlockEntity(BASE);
            coreId[0]=core.identity();
            // One piece provides the native resonance palette without enabling a set's movement or health abilities.
            player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD,
                    new ItemStack(CollectorArmorTiers.piece(1,net.minecraft.world.entity.EquipmentSlot.HEAD)));
            check(core.resonance().bind(player),"The ship memory is visually bound to its owner before launch");
            var backpack=new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_BASIC.get());
            CollectorBackpackData.link(backpack,core,level);
            player.getInventory().setItem(2,backpack);
            core.deposit(new ItemStack(MDKCosmetic.POWER_ESSENCE.get(),64));
            core.deposit(new ItemStack(Items.DIAMOND,33));
            core.deposit(new ItemStack(Items.GOLDEN_APPLE,18));
            core.deposit(new ItemStack(Items.ENCHANTED_GOLDEN_APPLE));
            core.deposit(new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(),32));
            core.deposit(new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(),64));
            core.deposit(new ItemStack(Items.OAK_PLANKS,4));
            core.deposit(new ItemStack(Items.RAW_GOLD,2));
            CollectorShipMechanismClientChecks.setup(level,BASE,player);
            if(camerasOnly){
                CollectorShipStationClientChecks.placeObservers(level,BASE);
                player.setInvulnerable(true);
            }
            player.setGameMode(GameType.CREATIVE);
            player.getAbilities().flying=true;
            player.onUpdateAbilities();
            player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        });
        // The existing soul structure emits a wave when it first assembles.
        context.waitTicks(50);
        world.getServer().runOnServer(server->{
            var player=server.getPlayerList().getPlayers().getFirst();
            player.setDeltaMovement(Vec3.ZERO);
            var seat=Vec3.atBottomCenterOf(HELM.south());
            player.connection.teleport(seat.x,seat.y,seat.z,180,10);
        });
        context.waitTicks(4);
        world.getServer().runOnServer(server->use(server.getPlayerList().getPlayers().getFirst(),CONTROL));
        context.waitForScreen(CollectorShipScreen.class);
        context.runOnClient(game->check(panel(game).error().isEmpty(),
                "The native ship fixture is valid before binding: "+panel(game).error()));
        var id=coreId[0];
        context.runOnClient(game->pressConsole(game,192));
        context.waitFor(game->game.screen instanceof CollectorShipScreen && panel(game).bound());
        world.getServer().runOnServer(server->{
            var player=server.getPlayerList().getPlayers().getFirst();
            player.setGameMode(GameType.SURVIVAL);
            player.getAbilities().flying=false;
            player.onUpdateAbilities();
            player.setDeltaMovement(Vec3.ZERO);
        });
        context.runOnClient(game->pressConsole(game,166));
        context.waitFor(game->game.screen instanceof CollectorShipScreen && id.equals(panel(game).ship()) && panel(game).active());
        context.runOnClient(game->check(panel(game).fuel()==64-CollectorShip.cost(panel(game).cargo()),
                "Launching consumes exactly the hull's declared shard cost"));
        context.takeScreenshot("collector-ship-console");
        context.runOnClient(game->game.setScreen(null));
        world.getServer().runOnServer(server->{
            var level=server.overworld();
            check(level.getBlockState(BASE).isAir() && level.getBlockState(HELM).isAir()
                    && level.getBlockState(CHEST).isAir(),"Launch detaches the core, helm and cargo from the world");
        });
        context.waitTicks(3);
        if(Boolean.getBoolean("mdkcosmetic.shipCatchUpOnly")){
            context.waitFor(game->clientPhysicsPose(id)!=null);
            walkingDuringServerCatchUp(context,world,id);
            return;
        }
        if(camerasOnly)placeAt(context,world,id,new Vec3(4,-.5,1));
        else freeHover(context,world,id);
        context.runOnClient(game->{
            var rendered=clientPhysicsPose(id);
            check(rendered!=null,"Moving hull is present in the client");
            var part=HELM.subtract(BASE);
            var eye=game.player.getEyePosition();
            var target=rendered.toWorld(Vec3.atLowerCornerOf(part));
            var direction=target.subtract(eye);
            game.player.setYRot((float)(Mth.atan2(-direction.x,direction.z)*Mth.RAD_TO_DEG));
            game.player.setXRot((float)(-Mth.atan2(direction.y,direction.horizontalDistance())*Mth.RAD_TO_DEG));
            double range=game.player.blockInteractionRange();
            var hit=CollectorShipRenderer.pick(eye,eye.add(game.player.getLookAngle().scale(range)));
            check(hit!=null && hit.id().equals(id) && hit.relative().equals(part),"Client ray hits the detached helm");
            check(!game.player.isHandsBusy() && !game.gameMode.isDestroying() && game.screen==null,"Client can use items normally");
            try {
                var use=Minecraft.class.getDeclaredMethod("startUseItem");
                use.setAccessible(true);
                use.invoke(game);
            } catch(ReflectiveOperationException error){throw new AssertionError(error);}
        });
        boolean steering=false;
        for(int tick=0;tick<50 && !steering;tick++){
            context.waitTick();
            steering=context.computeOnClient(game->CollectorShipScreen.steering() && game.screen==null
                    && game.player.getVehicle() instanceof CollectorShipSeat);
        }
        check(steering,"Normal use-item action boards the detached helm");
        context.waitTicks(10);
        context.runOnClient(game->CollectorShipAnimationChecks.pilot(game.player));
        CollectorShipStationClientChecks.pilot(context,world,id,BASE);
        if (camerasOnly) {
            CollectorShipStationClientChecks.camerasAndSteering(context, world, id);
            return;
        }
        verifyWheelGears(context,world,id);
        var launch=onServer(world,server->pose(server,id));
        LegacyClientContext.HELD.add(GLFW.GLFW_KEY_W);
        LegacyClientContext.HELD.add(GLFW.GLFW_KEY_D);
        try {
            context.runOnClient(game->CollectorShipScreen.changeGear(1));
            boolean fractionalMotion=false;
            boolean banked=false;
            for(int tick=0;tick<26 && !(fractionalMotion && banked);tick++) {
                context.waitTick();
                var step=onServer(world,server->pose(server,id));
                double advance=step.center().distanceTo(launch.center());
                fractionalMotion|=advance>.002 && advance<.999
                        && Vec3.atCenterOf(BlockPos.containing(step.center())).distanceToSqr(step.center())>1E-5;
                banked|=Math.abs(Mth.wrapDegrees(step.yaw()-launch.yaw()))>1
                        && Math.abs(step.pitch())>.06 && Math.abs(step.roll())>.2;
            }
            check(fractionalMotion,"Acceleration produces a sub-block position before moving a full block");
            check(banked,"W+D moves forward while changing yaw, pitch and roll");
            float turn=0;
            for(int tick=0;tick<28 && turn<55;tick++) {
                context.waitTick();
                turn=onServer(world,server->Mth.wrapDegrees(pose(server,id).yaw()-launch.yaw()));
            }
            check(turn>=55,"Continue turning far enough to exercise rotated docking");
            context.takeScreenshot("collector-ship-helm");
        } finally {
            LegacyClientContext.HELD.remove(GLFW.GLFW_KEY_W);
            LegacyClientContext.HELD.remove(GLFW.GLFW_KEY_D);
        }

        double beforeLift=onServer(world,server->pose(server,id).center().y);
        LegacyClientContext.HELD.add(GLFW.GLFW_KEY_SPACE);
        try {context.waitTicks(20);}
        finally {LegacyClientContext.HELD.remove(GLFW.GLFW_KEY_SPACE);}
        world.getServer().runOnServer(server->{
            var at=pose(server,id);
            var player=server.getPlayerList().getPlayers().getFirst();
            check(at.center().y>beforeLift+.5 && player.getVehicle() instanceof CollectorShipSeat && player.getY()>beforeLift,
                    "Lift raises the hull and its seated pilot");
        });
        double beforeDescent=onServer(world,server->pose(server,id).center().y);
        context.getInput().holdShift();
        try {
            for(int tick=0;tick<35;tick++){
                context.waitTick();
                if(onServer(world,server->pose(server,id).center().y)<beforeDescent-.2)break;
            }
        }
        finally {context.getInput().releaseShift();}
        check(onServer(world,server->pose(server,id).center().y)<beforeDescent-.15
                        && onServer(world,server->server.getPlayerList().getPlayers().getFirst().getVehicle() instanceof CollectorShipSeat),
                "Shift descends the hull without releasing the steering seat");
        context.runOnClient(game->{
            LegacyClientContext.DISPATCHING_INPUT=true;
            try{game.keyboardHandler.keyPress(game.getWindow().getWindow(),GLFW.GLFW_KEY_ESCAPE,0,GLFW.GLFW_PRESS,0);}
            finally{LegacyClientContext.DISPATCHING_INPUT=false;}
            check(game.screen==null,"Esc leaves the helm without pausing the world");
        });
        context.waitFor(game->!CollectorShipScreen.steering() && !(game.player.getVehicle() instanceof CollectorShipSeat));
        waitDismount(context,world,id,0,18);
        var cruiseStart=onServer(world,server->pose(server,id));
        waitDismount(context,world,id,18,22);
        var cruiseEnd=onServer(world,server->pose(server,id));
        var delta=cruiseEnd.center().subtract(cruiseStart.center());
        var forward=Vec3.directionFromRotation(0,cruiseStart.heading()+cruiseStart.yaw());
        check(delta.dot(forward)>.55 && Math.abs(delta.y)<.07
                && Math.abs(Mth.wrapDegrees(cruiseEnd.yaw()-cruiseStart.yaw()))<.6,
                "First gear continues forward after leaving the helm without continuing the turn or climb");
        CollectorShipMechanismClientChecks.run(context,world,id,BASE);
        living(context,world,id);
        var saved=new AtomicReference<CollectorShipPose>();
        var activeServer=onServer(world,Function.identity());
        java.util.function.Consumer<net.neoforged.neoforge.event.server.ServerStoppingEvent> saveObserver=event->{
            if(event.getServer()==activeServer)saved.set(pose(activeServer,id));
        };
        var worldName=onServer(world,server->server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                .toAbsolutePath().normalize().getFileName().toString());
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(saveObserver);
        try{world.close();}
        finally{net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(saveObserver);}
        context.worldBuilder().openExisting(worldName);
        world.getServer().runOnServer(server->{
            var restored=pose(server,id);
            check(restored.equals(saved.get()) && !powered(server,id),
                    "Ship reloads hovering at its saved position");
            var core=memory(server,id);
            check(amount(core,Items.EMERALD)==19 && amount(core,MDKCosmetic.GREED_ORB.get())==1 && amount(core,Items.DIAMOND)==33,
                    "Live storage contents survive closing and reopening the normal world");
        });
        world.getServer().runOnServer(server->{
            var memory=memory(server,id);
            var backpack=server.getPlayerList().getPlayers().getFirst().getInventory().getItem(2);
            check(CollectorBackpackData.remoteCore(backpack,server)==memory,
                    "Previously linked backpack still resolves the moving storage after a world reload");
            for(int slot=memory.types()-1;slot>=0;slot--)if(memory.view(slot).is(MDKCosmetic.POWER_ESSENCE.get()))
                memory.withdraw(slot,64);
        });

        boolean powered=true;
        for(int i=0;i<250 && powered;i++) {
            context.waitTick();
            powered=onServer(world,server->powered(server,id));
        }
        check(!powered,"The engine stops when its next upkeep charge has no fuel");
        var stopped=onServer(world,server->pose(server,id));
        context.waitTicks(20);
        check(stopped.equals(onServer(world,server->pose(server,id))),"An empty engine hovers at its exact last pose");
        world.getServer().runOnServer(server->{
            server.getPlayerList().getPlayers().getFirst().kill();
        });
        context.waitFor(game->game.player!=null && game.player.isDeadOrDying());
        context.runOnClient(game->game.getConnection().send(new net.minecraft.network.protocol.game.ServerboundClientCommandPacket(
                net.minecraft.network.protocol.game.ServerboundClientCommandPacket.Action.PERFORM_RESPAWN)));
        context.waitFor(game->game.player!=null && game.player.isAlive());
        world.getServer().runOnServer(server->{
            var replacement=server.getPlayerList().getPlayers().getFirst();
            var local=stopped.toLocal(replacement.position());
            check(replacement.serverLevel()==server.overworld() && local.z<-1.5 && local.z>-5.5
                    && Math.abs(local.x)<3.5 && local.y>-.6 && local.y<2,
                    "Bound respawn uses the detached hull in front of the Liaison: "+local);
        });
        context.waitTicks(8);
        world.getServer().runOnServer(server->{
            var player=server.getPlayerList().getPlayers().getFirst();
            var station=stopped.toWorld(Vec3.atLowerCornerOf(CONTROL.subtract(BASE)));
            check(station.distanceToSqr(player.getEyePosition())<36,"The control panel can be reached from the ship respawn");
        });
        openAirStation(context,id,CONTROL);
        boolean opened=false;
        for(int tick=0;tick<50 && !opened;tick++){
            context.waitTick();
            opened=context.computeOnClient(game->game.screen instanceof CollectorShipScreen && id.equals(panel(game).ship()) && !panel(game).active());
        }
        check(opened,"The living player opens the stopped ship console after respawning");
        context.runOnClient(game->pressConsole(game,244));
        context.waitForScreen(null);
        world.getServer().runOnServer(server->{
            var level=server.overworld();
            var corePos=BlockPos.containing(stopped.center());
            var rotation=Rotation.values()[Math.floorMod(Math.round(stopped.yaw()/90),4)];
            check(rotation!=Rotation.NONE,"Docking snaps the changed heading to a quarter turn");
            check(assembly(server,id)==null,"Docking clears the detached assembly");
            check(level.getBlockEntity(corePos) instanceof CollectorMemoryCoreBlockEntity memory
                    && memory.identity().equals(id) && amount(memory,Items.DIAMOND)==33 && amount(memory,MDKCosmetic.GREED_ORB.get())==1
                    && amount(memory,Items.EMERALD)==19,
                    "Docking preserves the original core and its remaining contents");
            var front=rotation.rotate(Direction.NORTH);
            var furniture=corePos.offset(FURNITURE.subtract(BASE).rotate(rotation));
            var chest=corePos.offset(CHEST.subtract(BASE).rotate(rotation));
            check(level.getBlockState(corePos.above(2).relative(front)).is(MDKCosmetic.COLLECTOR_LINK.get())
                    && level.getBlockState(furniture).is(Blocks.ENCHANTING_TABLE)
                    && level.getBlockEntity(chest) instanceof ChestBlockEntity container
                    && container.isEmpty(),
                    "Docking restores the turned shell, furniture and chest inventory");
        });
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_CLIENT_OK");
    }

    private static long amount(CollectorMemoryCoreBlockEntity memory,net.minecraft.world.item.Item item){
        return CollectorMemoryAutomation.count(memory,new ItemStack(item));
    }
    private static CollectorMemoryCoreBlockEntity memory(MinecraftServer server,UUID id){
        try {
            var runtime=Class.forName("com.mdk.cosmetic.CollectorAirships");
            var method=runtime.getDeclaredMethod("flights",MinecraftServer.class);method.setAccessible(true);
            var flight=((Map<?,?>)method.invoke(null,server)).get(id);
            var field=flight.getClass().getDeclaredField("workshop");field.setAccessible(true);
            var workshop=field.get(flight);
            var core=workshop.getClass().getDeclaredMethod("memory");core.setAccessible(true);
            return (CollectorMemoryCoreBlockEntity)core.invoke(workshop);
        }catch(ReflectiveOperationException error){throw new AssertionError(error);}
    }
    private static void freeHover(LegacyClientContext context,LegacyClientContext.World world,UUID id){
        context.waitTicks(8);
        var start=onServer(world,server->pose(server,id).toLocal(server.getPlayerList().getPlayers().getFirst().position()));
        int beforeCorrections=onServer(world,server->passengerCorrections(server,id));
        float[] camera=new float[2];
        context.runOnClient(game->{
            check(!game.player.isPassenger(),"Launching while standing never mounts an invisible seat");
            var ship=clientPhysicsPose(id);
            var along=ship.toWorld(new Vec3(0,0,1)).subtract(ship.center());
            game.player.setYRot((float)(Mth.atan2(-along.x,along.z)*Mth.RAD_TO_DEG));
            game.player.setXRot(9);
            camera[0]=game.player.getYRot();camera[1]=game.player.getXRot();
            game.options.keyUp.setDown(true);
        });
        try{
            for(int tick=0;tick<8;tick++){
                context.waitTick();
                context.runOnClient(game->{
                    check(Math.abs(Mth.wrapDegrees(game.player.getYRot()-camera[0]))<1
                                    && Math.abs(game.player.getXRot()-camera[1])<1,
                            "Standing passenger mouse-look is never snapped back by the server");
                    // Entity.turn is the same input operation used by the native mouse handler.
                    game.player.turn(12,-5);
                    camera[0]=game.player.getYRot();camera[1]=game.player.getXRot();
                });
            }
        }finally{context.runOnClient(game->game.options.keyUp.setDown(false));}
        context.waitTicks(8);
        var walked=onServer(world,server->pose(server,id).toLocal(server.getPlayerList().getPlayers().getFirst().position()));
        check(walked.z>start.z+.6 && walked.y>start.y-.3,
                "A survival passenger can immediately walk on a newly launched gear-zero deck: "+start+" -> "+walked);
        context.runOnClient(game->check(Math.abs(Mth.wrapDegrees(game.player.getYRot()-camera[0]))<1
                        && Math.abs(game.player.getXRot()-camera[1])<1,
                "Mouse yaw and pitch survive several server updates without a seat"));
        placeAt(context,world,id,new Vec3(7.1,-.5,3.5));
        context.runOnClient(game->{
            var ship=clientPhysicsPose(id);
            var outward=ship.toWorld(new Vec3(1,0,0)).subtract(ship.center());
            game.player.setYRot((float)(Mth.atan2(-outward.x,outward.z)*Mth.RAD_TO_DEG));
            game.options.keyShift.setDown(true);
            game.options.keyUp.setDown(true);
        });
        Vec3 edge;
        try{
            context.waitTicks(24);
            edge=onServer(world,server->pose(server,id).toLocal(server.getPlayerList().getPlayers().getFirst().position()));
        }
        finally{context.runOnClient(game->{game.options.keyUp.setDown(false);game.options.keyShift.setDown(false);});}
        check(edge.x>7.5 && edge.x<7.81 && edge.y>-.7,
                "Sneaking walks toward the deck edge and stops before falling, without lateral launch: "+edge);
        check(onServer(world,server->passengerCorrections(server,id))==beforeCorrections,
                "Ordinary gear-zero walking and sneaking require no passenger correction packets");
        placeAt(context,world,id,new Vec3(4,-.5,1));
        context.waitFor(game->clientPhysicsPose(id)!=null);
        lookAt(context,id,new Vec3(0,1,0));
        sampleRendering(context,id,"hover");
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_FREE_HOVER_OK");
    }

    private static int passengerCorrections(MinecraftServer server,UUID id){
        return passengerMetric(server,id,"corrections");
    }
    private static int passengerTeleports(MinecraftServer server,UUID id){
        return passengerMetric(server,id,"teleports");
    }
    private static int passengerMetric(MinecraftServer server,UUID id,String name){
        try{
            var type=Class.forName("com.mdk.cosmetic.CollectorAirships");
            var lookup=type.getDeclaredMethod("flights",MinecraftServer.class);lookup.setAccessible(true);
            var flight=((Map<?,?>)lookup.invoke(null,server)).get(id);
            var passengers=flight.getClass().getDeclaredField("passengers");passengers.setAccessible(true);
            var budget=((Map<?,?>)passengers.get(flight)).get(server.getPlayerList().getPlayers().getFirst().getUUID());
            if(budget==null)return 0;
            var corrections=budget.getClass().getDeclaredField(name);corrections.setAccessible(true);
            return corrections.getInt(budget);
        }catch(ReflectiveOperationException error){throw new AssertionError(error);}
    }

    private static void sampleRendering(LegacyClientContext context,UUID id,String phase){
        context.waitTicks(8);
        var before=context.computeOnClient(game->CollectorShipRenderer.visualStats().stream()
                .filter(stats->stats.id().equals(id)).findFirst().orElseThrow());
        var frameTimes=new java.util.ArrayList<Long>();
        long[] last={0};
        java.util.function.Consumer<net.neoforged.neoforge.client.event.RenderLevelStageEvent> sample=event->{
            if(event.getStage()!=net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS)return;
            long now=System.nanoTime();
            if(last[0]!=0)frameTimes.add(now-last[0]);
            last[0]=now;
        };
        context.runOnClient(game->{
            CollectorShipRenderer.resetVisualStats();
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(sample);
        });
        try{context.waitTicks(40);}
        finally{context.runOnClient(game->net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(sample));}
        var after=context.computeOnClient(game->CollectorShipRenderer.visualStats().stream()
                .filter(stats->stats.id().equals(id)).findFirst().orElseThrow());
        check(after.frames()>0 && after.vertices()>0,"The native renderer submits the visible ship mesh during "+phase);
        check(after.meshBuilds()==before.meshBuilds(),"Static ship geometry is not rebuilt for pose and animation updates during "+phase);
        check(!frameTimes.isEmpty(),"Native world frame samples were collected during "+phase);
        var sorted=frameTimes.stream().mapToLong(Long::longValue).sorted().toArray();
        double mean=frameTimes.stream().mapToLong(Long::longValue).average().orElseThrow()/1_000_000D;
        double p95=sorted[Math.max(0,(int)Math.ceil(sorted.length*.95)-1)]/1_000_000D;
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info(
                "MDK_SHIP_RENDER phase={} parts={} vertices={} layers={} meshBuilds={} frames={} cpuMeanMs={} cpuMaxMs={} frameMeanMs={} frameP95Ms={}",
                phase,after.parts(),after.vertices(),after.layers(),after.meshBuilds(),after.frames(),
                after.meanDrawMs(),after.maxDrawMs(),mean,p95);
        checkAppearance(context,id,phase);
        screenshotAppearance(context,id,phase);
    }

    private static void screenshotAppearance(LegacyClientContext context,UUID id,String phase){
        var previous=new AtomicReference<Entity>();
        context.runOnClient(game->{
            previous.set(game.getCameraEntity());
            var ship=clientPhysicsPose(id);
            var at=ship.toWorld(new Vec3(10,6,-12));
            var camera=new net.minecraft.world.entity.decoration.ArmorStand(game.level,at.x,at.y,at.z);
            var direction=ship.toWorld(new Vec3(0,1.5,0)).subtract(camera.getEyePosition());
            camera.setYRot((float)(Mth.atan2(-direction.x,direction.z)*Mth.RAD_TO_DEG));
            camera.setXRot((float)(-Mth.atan2(direction.y,direction.horizontalDistance())*Mth.RAD_TO_DEG));
            camera.yRotO=camera.getYRot();camera.xRotO=camera.getXRot();
            camera.setYHeadRot(camera.getYRot());camera.yHeadRotO=camera.getYRot();
            camera.xOld=camera.xo=at.x;camera.yOld=camera.yo=at.y;camera.zOld=camera.zo=at.z;
            game.setCameraEntity(camera);
        });
        try{
            context.waitTicks(3);
            context.takeScreenshot("collector-ship-appearance-"+phase);
        }finally{context.runOnClient(game->game.setCameraEntity(previous.get()));}
    }

    private static void checkAppearance(LegacyClientContext context,UUID id,String phase){
        context.runOnClient(game->{
            var ships=(Map<?,?>)renderField(CollectorShipRenderer.class,"SHIPS");
            var ship=ships.get(id);
            check(ship!=null,"The appearance fixture exists during "+phase);
            var parts=(Map<?,?>)renderField(ship,"parts");
            int cores=0,souls=0,links=0,spires=0;
            for(var part:parts.values()){
                var entity=(net.minecraft.world.level.block.entity.BlockEntity)renderField(part,"entity");
                if(!(entity instanceof CollectorMemoryCoreBlockEntity)
                        && !(entity instanceof CollectorSoulStorageBlockEntity)
                        && !(entity instanceof CollectorLinkBlockEntity)
                        && !(entity instanceof CollectorAutocraftSpireBlockEntity))continue;
                check(game.getBlockEntityRenderDispatcher().getRenderer(entity)!=null,
                        "A native renderer is registered for "+entity.getType());
                check(!((Boolean)renderField(part,"skipEntity")),
                        "The moving block entity renderer completes without being disabled: "+entity.getType());
                if(entity instanceof CollectorMemoryCoreBlockEntity core){
                    cores++;
                    check(core.resonance().linked() && core.resonance().powered()
                                    && game.player.getUUID().equals(core.resonance().owner())
                                    && core.resonance().dominant()==CollectorResonanceData.nameColor(
                                            game.player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD)),
                            "The moving facade retains the owner's same active armor palette");
                }else if(entity instanceof CollectorSoulStorageBlockEntity soul){
                    souls++;check(soul.isAssembled(),"The moving soul retains its assembled holograms");
                }else if(entity instanceof CollectorLinkBlockEntity)links++;
                else if(entity instanceof CollectorAutocraftSpireBlockEntity spire){
                    spires++;
                    check(BlockPos.ZERO.equals(spire.core()),"The moving spire resolves the local memory core for its emissive animation");
                }
            }
            check(cores==1 && souls==1 && links==1 && spires==3,
                    "All machine render roots survive launch: core="+cores+" soul="+souls+" link="+links+" spires="+spires);
        });
    }

    private static Object renderField(Object target,String name){
        try{
            Class<?> type=target instanceof Class<?> c?c:target.getClass();
            var field=type.getDeclaredField(name);field.setAccessible(true);
            return field.get(target instanceof Class<?>?null:target);
        }catch(ReflectiveOperationException error){throw new AssertionError(error);}
    }

    private static void waitDismount(LegacyClientContext context,LegacyClientContext.World world,UUID id,int offset,int ticks){
        if(offset==0)logDismount(context,world,id,0);
        for(int tick=1;tick<=ticks;tick++){
            context.waitTick();
            if((tick+offset)%2==0)logDismount(context,world,id,tick+offset);
        }
    }

    private static void logDismount(LegacyClientContext context,LegacyClientContext.World world,UUID id,int tick){
        var serverState=onServer(world,server->{
            var player=server.getPlayerList().getPlayers().getFirst();
            var pose=pose(server,id);
            try{
                var type=Class.forName("com.mdk.cosmetic.CollectorAirships");
                var lookup=type.getDeclaredMethod("flights",MinecraftServer.class);lookup.setAccessible(true);
                var flight=((Map<?,?>)lookup.invoke(null,server)).get(id);
                var passengers=(Map<?,?>)renderField(flight,"passengers");
                var budget=passengers.get(player.getUUID());
                var deck=(CollectorShipDeck.Frame)renderField(flight,"deck");
                var local=pose.toLocal(player.position());
                return "local="+local+" velocity="+pose.toLocal(player.position().add(player.getDeltaMovement())).subtract(local)
                        +" ground="+player.onGround()+" support="+deck.support(player.position(),player.getBoundingBox())
                        +" accepted="+(budget==null?0:renderField(budget,"accepted"))
                        +" corrections="+(budget==null?0:renderField(budget,"corrections"));
            }catch(ReflectiveOperationException error){throw new AssertionError(error);}
        });
        var clientState=context.computeOnClient(game->{
            var player=game.player;
            var pose=clientPhysicsPose(id);
            var ship=((Map<?,?>)renderField(CollectorShipRenderer.class,"SHIPS")).get(id);
            var local=pose.toLocal(player.position());
            return "local="+local+" velocity="+pose.toLocal(player.position().add(player.getDeltaMovement())).subtract(local)
                    +" ground="+player.onGround()+" carrying="+renderField(ship,"carrying")
                    +" stamp="+CollectorShipRenderer.stamp(player);
        });
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_DISMOUNT tick={} server={} client={}",tick,serverState,clientState);
    }

    private static void living(LegacyClientContext context,LegacyClientContext.World world,UUID id){
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_LIVING_BEGIN");
        // The standing pilot now dismounts in front of the full wheel; begin the walking course in the clear aisle.
        placeAt(context,world,id,new Vec3(4,-.5,1.2));
        world.getServer().runOnServer(server->{
            var player=server.getPlayerList().getPlayers().getFirst();
            player.setGameMode(GameType.SURVIVAL);
            player.getAbilities().flying=false;player.onUpdateAbilities();
            player.setDeltaMovement(Vec3.ZERO);
        });
        context.waitTicks(8);
        int naturalCorrections=onServer(world,server->passengerCorrections(server,id));
        var start=onServer(world,server->pose(server,id).toLocal(server.getPlayerList().getPlayers().getFirst().position()));
        context.runOnClient(game->{
            var ship=clientPhysicsPose(id);
            var along=ship.toWorld(new Vec3(0,0,1)).subtract(ship.center());
            game.player.setYRot((float)(Mth.atan2(-along.x,along.z)*Mth.RAD_TO_DEG));
            game.options.keyUp.setDown(true);
        });
        try{
            for(int tick=0;tick<30;tick++){
                context.waitTick();
                boolean walked=context.computeOnClient(game->clientPhysicsPose(id)
                        .toLocal(game.player.position()).z>start.z+1.25);
                if(walked)break;
            }
        }
        finally{context.runOnClient(game->game.options.keyUp.setDown(false));}
        for(int tick=0;tick<30;tick++){
            context.waitTick();
            if(context.computeOnClient(game->game.player.getDeltaMovement().horizontalDistanceSqr()<.000025))break;
        }
        var after=onServer(world,server->pose(server,id).toLocal(server.getPlayerList().getPlayers().getFirst().position()));
        check(after.z>start.z+.8 && after.y>start.y-.4 && Math.abs(after.x-start.x)<.8,
                "Survival player walks across a moving deck without falling or getting pulled back: "+start+" -> "+after);
        lookAt(context,id,new Vec3(0,1,0));
        context.waitTicks(2);
        context.takeScreenshot("collector-ship-walking");
        var resting=after;
        context.waitTicks(35);
        var idle=onServer(world,server->pose(server,id).toLocal(server.getPlayerList().getPlayers().getFirst().position()));
        check(idle.distanceTo(resting)<.3,"Standing player remains fixed to the cruising deck: "+resting+" -> "+idle);
        context.runOnClient(game->CollectorShipAnimationChecks.stationaryCruise(game.player));
        var beforeTurn=cruiseSneak(context,world,id);
        world.getServer().runOnServer(server->turn(server,id,8));
        try{context.waitTicks(12);}
        finally{world.getServer().runOnServer(server->turn(server,id,0));}
        var afterTurn=onServer(world,server->pose(server,id).toLocal(server.getPlayerList().getPlayers().getFirst().position()));
        check(Math.hypot(afterTurn.x-beforeTurn.x,afterTurn.z-beforeTurn.z)<.65 && afterTurn.y>beforeTurn.y-.4,
                "Unseated passenger remains supported while the cruising hull banks and turns");
        context.waitTicks(20);
        var beforeJump=onServer(world,server->pose(server,id).toLocal(server.getPlayerList().getPlayers().getFirst().position()));
        var jumpHeights=new java.util.ArrayList<Double>();
        var leftGround=new java.util.concurrent.atomic.AtomicBoolean();
        java.util.function.Consumer<net.neoforged.neoforge.client.event.ClientTickEvent.Post> jumpProbe=event->{
            var game=Minecraft.getInstance();
            jumpHeights.add(clientPhysicsPose(id).toLocal(game.player.position()).y);
            if(!game.player.onGround())leftGround.set(true);
        };
        context.runOnClient(game->{
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(jumpProbe);
            game.options.keyJump.setDown(true);
        });
        try{
            context.waitTicks(3);
            context.runOnClient(game->game.options.keyJump.setDown(false));
            context.waitTicks(23);
        }finally{context.runOnClient(game->{
            game.options.keyJump.setDown(false);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(jumpProbe);
        });}
        var landed=onServer(world,server->pose(server,id).toLocal(server.getPlayerList().getPlayers().getFirst().position()));
        check(Math.hypot(landed.x-beforeJump.x,landed.z-beforeJump.z)<.7 && Math.abs(landed.y-beforeJump.y)<.35,
                "Player jumps and lands back on the moving deck");
        double jumpPeak=jumpHeights.stream().mapToDouble(Double::doubleValue).max().orElseThrow()-beforeJump.y;
        check(leftGround.get() && jumpPeak>.8,"The survival passenger actually leaves the moving deck and jumps: height="+jumpPeak);
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_REAL_JUMP_OK height={} landed={}",jumpPeak,landed);
        check(onServer(world,server->passengerCorrections(server,id))==naturalCorrections,
                "Natural cruising walk, mouse-look, sneak, banking and jump require no correction packets");
        regularCruisingWalk(context,world,id,3,false,"gear3-walk");
        walkingDuringServerCatchUp(context,world,id);
        regularCruisingWalk(context,world,id,5,false,"gear5-walk");
        regularCruisingWalk(context,world,id,3,true,"gear3-turning-walk");
        int previousLimit=context.computeOnClient(game->game.options.framerateLimit().get());
        try{
            context.runOnClient(game->game.options.framerateLimit().set(15));
            regularCruisingWalk(context,world,id,5,false,"gear5-15fps-walk");
        }finally{context.runOnClient(game->game.options.framerateLimit().set(previousLimit));}
        movingCollisionCourse(context,world,id);
        leaveAndReboard(context,world,id);
        // Stand beside the chest, then interact through the same client use-item entry point as a real player.
        placeAt(context,world,id,new Vec3(1,-.5,-4.3));
        useAir(context,id,CHEST);
        context.waitFor(game->game.player.containerMenu instanceof ChestMenu);
        context.runOnClient(game->{
            var menu=game.player.containerMenu;
            check(menu.getSlot(0).getItem().is(Items.EMERALD),"Moving chest exposes the real inventory");
            game.gameMode.handleInventoryMouseClick(menu.containerId,0,0,ClickType.QUICK_MOVE,game.player);
        });
        context.waitTicks(6);
        world.getServer().runOnServer(server->check(server.getPlayerList().getPlayers().getFirst().getInventory().countItem(Items.EMERALD)==19,
                "Chest contents transfer to the player while cruising"));
        context.runOnClient(game->game.player.closeContainer());
        placeAt(context,world,id,new Vec3(0,.5,-3.5));
        useAir(context,id,BASE.above(2).north());
        context.waitForScreen(CollectorLinkScreen.class);
        context.runOnClient(game->{
            var menu=(CollectorLinkMenu)game.player.containerMenu;
            check(menu.isMemoryReady(),"Full memory interface is active in flight");
            for(int slot=CollectorLinkMenu.PLAYER_START;slot<CollectorLinkMenu.PLAYER_END;slot++)
                if(menu.getSlot(slot).getItem().is(Items.EMERALD)){
                    game.gameMode.handleInventoryMouseClick(menu.containerId,slot,0,ClickType.QUICK_MOVE,game.player);
                    return;
                }
            throw new AssertionError("Loot is present in the real inventory");
        });
        context.waitTicks(8);
        world.getServer().runOnServer(server->check(amount(memory(server,id),Items.EMERALD)==19,
                "Depositing through the moving memory UI updates its live storage"));
        context.runOnClient(game->{
            var menu=game.player.containerMenu;
            PacketDistributor.sendToServer(new CollectorAutocraft.Request(menu.containerId,1,-1,"Крафт в полёте",true,
                    java.util.List.of(new CollectorAutocraft.StepInput(ResourceLocation.parse("mdkcosmetic:meteor_autocraft/greed_orb"),1)),
                    -1));
        });
        context.waitTicks(8);
        context.runOnClient(game->{
            var menu=game.player.containerMenu;
            PacketDistributor.sendToServer(new CollectorAutocraft.Request(menu.containerId,2,1,"",true,java.util.List.of(),-1));
            PacketDistributor.sendToServer(new CollectorAutocraft.Request(menu.containerId,1,-1,"Верстак в полёте",false,
                    java.util.List.of(new CollectorAutocraft.StepInput(ResourceLocation.withDefaultNamespace("stick"),8)),-1));
            PacketDistributor.sendToServer(new CollectorAutocraft.Request(menu.containerId,2,2,"",false,java.util.List.of(),-1));
            PacketDistributor.sendToServer(new CollectorAutocraft.Request(menu.containerId,1,-1,"Плавильня в полёте",false,
                    java.util.List.of(new CollectorAutocraft.StepInput(ResourceLocation.withDefaultNamespace("gold_ingot_from_smelting_raw_gold"),2,
                            ResourceLocation.withDefaultNamespace("raw_gold"))),-1,true,0,-1));
            PacketDistributor.sendToServer(new CollectorAutocraft.Request(menu.containerId,2,3,"",false,java.util.List.of(),-1,true,0,-1));
        });
        context.waitTicks(25);
        world.getServer().runOnServer(server->{
            var core=memory(server,id);
            check(core.automationReady() && CollectorAutocraftSpire.ready(core),"Moving memory and all spires remain connected");
            var tower=(CollectorAutocraftSpireBlockEntity)core.getLevel().getBlockEntity(core.getBlockPos().west(5));
            check(tower.start()>=0,"Spire beam animation is driven by the live auto-crafting task");
            check(core.smelter().autoLocked(0),"Internal automatic smelting runs concurrently with the meteor craft in flight");
        });
        var before=onServer(world,server->pose(server,id));
        context.takeScreenshot("collector-ship-memory");
        context.waitTicks(125);
        world.getServer().runOnServer(server->{
            var core=memory(server,id);
            check(amount(core,MDKCosmetic.GREED_ORB.get())==1 && amount(core,Items.GOLDEN_APPLE)==0,
                    "Meteor auto-craft completes on a cruising ship and consumes real storage ingredients");
            check(amount(core,Items.STICK)==8 && amount(core,Items.OAK_PLANKS)==0,
                    "Normal autocraft completes while cruising and consumes four actual planks");
            check(amount(core,Items.GOLD_INGOT)==2 && amount(core,Items.RAW_GOLD)==0 && !core.smelter().autoLocked(0),
                    "Internal automatic smelting yields exact output and releases its furnace while cruising");
            check(pose(server,id).center().distanceTo(before.center())>3,"Ship cruises while the memory screen stays open");
            check(server.getPlayerList().getPlayers().getFirst().containerMenu instanceof CollectorLinkMenu,
                    "Moving storage menu remains valid while crafting");
        });
        context.takeScreenshot("collector-ship-memory-crafted");
        context.runOnClient(game->game.player.closeContainer());
        lookAt(context,id,new Vec3(0,1,0));
        sampleRendering(context,id,"cruise");
        placeAt(context,world,id,new Vec3(-3,-.5,4));
        useAir(context,id,FURNACE);
        context.waitFor(game->game.player.containerMenu instanceof net.minecraft.world.inventory.FurnaceMenu);
        context.waitTicks(8);
        context.runOnClient(game->{
            var menu=game.player.containerMenu;
            check(menu.getSlot(2).getItem().is(Items.IRON_INGOT),"Native furnace continues smelting aboard and opens its live output");
            game.gameMode.handleInventoryMouseClick(menu.containerId,2,0,ClickType.QUICK_MOVE,game.player);
        });
        context.waitTicks(5);
        world.getServer().runOnServer(server->check(server.getPlayerList().getPlayers().getFirst().getInventory().countItem(Items.IRON_INGOT)==1,
                "Native furnace menu remains usable at the ship's moving position"));
        context.runOnClient(game->game.player.closeContainer());
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_LIVING_OK");
    }
    private static CollectorShipPose clientPhysicsPose(UUID id){
        return CollectorShipRenderer.physicsPose(id);
    }

    private static void timelineJitterProbe(){
        record Delivery(long at,long tick,CollectorShipPose pose){}
        var timeline=new CollectorShipTimeline();
        long origin=50_000;
        var first=new CollectorShipPose(new Vec3(80,190,-20),0,0,0,180);
        check(timeline.push(first,0,500,origin),"The first timeline snapshot initializes its clock");
        var initial=timeline.sample(origin);
        check(initial!=null && Double.isFinite(initial.center().x) && initial.equals(first),
                "The initial buffered pose is finite and exact");
        var deliveries=new java.util.ArrayList<Delivery>();
        int[] latency={75,5,125,15,95,30,65,0};
        for(int tick=1;tick<=80;tick++){
            double travel=Math.min(tick,40)*.335; // An unseen server stop must never be extrapolated past and rewound.
            var pose=new CollectorShipPose(first.center().add(travel,0,0),0,0,0,180);
            deliveries.add(new Delivery(origin+tick*50L+latency[tick%latency.length],500+tick,pose));
        }
        deliveries.sort(java.util.Comparator.comparingLong(Delivery::at));
        int delivered=0,rejected=0;double previous=first.center().x,largestStep=0;
        for(long now=origin+8;now<=origin+4_500;now+=8){
            while(delivered<deliveries.size() && deliveries.get(delivered).at<=now){
                var packet=deliveries.get(delivered++);
                if(!timeline.push(packet.pose,packet.tick,packet.tick,packet.at))rejected++;
            }
            var sample=timeline.sample(now);
            check(sample!=null && Double.isFinite(sample.center().x),"Jitter never produces a non-finite rendered pose");
            double step=sample.center().x-previous;
            check(step>=-1E-7,"Buffered motion never steps backwards on late/out-of-order packets or an unseen stop: "+step);
            check(step<.335*8/50*1.101+1E-6,"Late packets never restart a blend with a catch-up teleport: "+step);
            check(sample.equals(timeline.sample(now)),"One render timestamp always resolves to one consistent pose");
            previous=sample.center().x;largestStep=Math.max(largestStep,step);
        }
        check(delivered==80 && rejected>0 && Math.abs(previous-(first.center().x+40*.335))<1E-5,
                "The jitter fixture actually includes reordered packets and settles at the exact server stop");
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_TIMELINE_JITTER_OK delivered={} stale={} max8msStep={}",delivered,rejected,largestStep);
    }

    private static void setUnseatedGear(MinecraftServer server,UUID id,int gear){
        try{
            var type=Class.forName("com.mdk.cosmetic.CollectorAirships");
            var lookup=type.getDeclaredMethod("flights",MinecraftServer.class);lookup.setAccessible(true);
            var flight=((Map<?,?>)lookup.invoke(null,server)).get(id);
            var field=flight.getClass().getDeclaredField("gear");field.setAccessible(true);field.setInt(flight,gear);
        }catch(ReflectiveOperationException error){throw new AssertionError(error);}
    }

    private static void faceLocalForward(Minecraft game,UUID id){
        var pose=clientPhysicsPose(id);
        var along=pose.toWorld(new Vec3(0,0,1)).subtract(pose.center());
        game.player.setYRot((float)(Mth.atan2(-along.x,along.z)*Mth.RAD_TO_DEG));
        game.player.setXRot(6);
    }

    /** Endpoints cannot reveal alternating pulls; sample the actual native player tick and every rendered frame. */
    private static final class MotionTrace implements AutoCloseable {
        private record Tick(long tick,Vec3 world,Vec3 local,Vec3 direction,float yaw,float pitch,boolean grounded,boolean walking,
                            CollectorShipRenderer.Stamp carrier){}
        private record Frame(long time,long tick,float partial,Vec3 hull,Vec3 forward,Vec3 cameraLocal,Vec3 walkDirection,float yaw,float pitch){}
        private final LegacyClientContext context;
        private final UUID id;
        private final boolean followDeck;
        private final java.util.List<Tick> ticks=new java.util.ArrayList<>();
        private final java.util.List<Frame> frames=new java.util.ArrayList<>();
        private final java.util.List<String> viewErrors=new java.util.ArrayList<>();
        private final java.util.function.Consumer<net.neoforged.neoforge.client.event.ClientTickEvent.Post> tickListener;
        private final java.util.function.Consumer<net.neoforged.neoforge.client.event.RenderLevelStageEvent> frameListener;
        private boolean oldBob;
        private float expectedYaw,expectedPitch;

        MotionTrace(LegacyClientContext context,UUID id,boolean followDeck){
            this.context=context;this.id=id;this.followDeck=followDeck;
            tickListener=event->sampleTick();
            frameListener=event->{
                if(event.getStage()!=net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS)return;
                var game=Minecraft.getInstance();
                var pose=CollectorShipRenderer.renderPose(id);
                if(pose==null||game.player==null||game.getCameraEntity()!=game.player)return;
                var direction=Vec3.directionFromRotation(0,game.player.getYRot());
                var localDirection=pose.toLocal(pose.center().add(direction));
                frames.add(new Frame(System.nanoTime(),game.player.tickCount,event.getCamera().getPartialTickTime(),pose.center(),Vec3.directionFromRotation(0,pose.heading()+pose.yaw()),
                        pose.toLocal(event.getCamera().getPosition()),localDirection,event.getCamera().getYRot(),event.getCamera().getXRot()));
            };
            context.runOnClient(game->{
                oldBob=game.options.bobView().get();game.options.bobView().set(false);
                expectedYaw=game.player.getYRot();expectedPitch=game.player.getXRot();
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(tickListener);
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(frameListener);
            });
        }

        private void sampleTick(){
            var game=Minecraft.getInstance();
            var pose=clientPhysicsPose(id);
            if(pose==null||game.player==null)return;
            var player=game.player;
            if(Math.abs(Mth.wrapDegrees(player.getYRot()-expectedYaw))>.1 || Math.abs(player.getXRot()-expectedPitch)>.1)
                viewErrors.add("tick="+player.tickCount+" expected="+expectedYaw+","+expectedPitch
                        +" actual="+player.getYRot()+","+player.getXRot());
            var direction=pose.toLocal(pose.center().add(Vec3.directionFromRotation(0,player.getYRot())));
            ticks.add(new Tick(player.tickCount,player.position(),pose.toLocal(player.position()),direction,player.getYRot(),player.getXRot(),
                    player.onGround(),player.input.up,CollectorShipRenderer.stamp(player)));
            if(followDeck){
                // Deliberate mouse input tracks the walkway while the hull turns. The previous expectation is checked first.
                var along=pose.toWorld(new Vec3(0,0,1)).subtract(pose.center());
                float wanted=(float)(Mth.atan2(-along.x,along.z)*Mth.RAD_TO_DEG);
                player.turn(Mth.wrapDegrees(wanted-player.getYRot())/.15,0);
                expectedYaw=player.getYRot();expectedPitch=player.getXRot();
            }
        }

        @Override public void close(){
            context.runOnClient(game->{
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(tickListener);
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(frameListener);
                game.options.bobView().set(oldBob);
            });
        }

        void verify(String phase,boolean walking){
            check(ticks.size()>=18 && frames.size()>=12,"Native tick and render samples exist during "+phase
                    +": ticks="+ticks.size()+" frames="+frames.size());
            check(viewErrors.isEmpty(),"Free camera orientation is never overwritten during "+phase+": "+viewErrors);
            double minProgress=Double.POSITIVE_INFINITY,maxAcceleration=0,maxVertical=0,minHullStep=0,maxCameraSpeed=0,minCameraStep=0,maxViewError=0,maxIdleCameraStep=0;
            int idleWhileWalking=0,unsupported=0;
            Vec3 previousStep=null;
            for(int i=5;i<ticks.size();i++){
                var now=ticks.get(i);var before=ticks.get(i-1);
                var step=now.local.subtract(before.local);
                double progress=step.dot(now.direction.normalize());
                minProgress=Math.min(minProgress,progress);
                if(walking && (!now.walking || progress<.025))idleWhileWalking++;
                if(previousStep!=null)maxAcceleration=Math.max(maxAcceleration,step.subtract(previousStep).horizontalDistance());
                maxVertical=Math.max(maxVertical,Math.abs(step.y));
                if(now.local.y<-.95)unsupported++;
                previousStep=step;
            }
            for(int i=1;i<frames.size();i++){
                var now=frames.get(i);var before=frames.get(i-1);
                minHullStep=Math.min(minHullStep,now.hull.subtract(before.hull).dot(now.forward));
                var delta=now.cameraLocal.subtract(before.cameraLocal);
                // Camera positions are sampled from native tick interpolation. CPU draw-time jitter is not a motion clock.
                double seconds=((now.tick+now.partial)-(before.tick+before.partial))/20D;
                if(seconds>0 && seconds<.25)maxCameraSpeed=Math.max(maxCameraSpeed,delta.length()/seconds);
                if(walking)minCameraStep=Math.min(minCameraStep,delta.dot(now.walkDirection.normalize()));
                else maxIdleCameraStep=Math.max(maxIdleCameraStep,delta.length());
                if(!followDeck && now.tick>ticks.get(4).tick){
                    maxViewError=Math.max(maxViewError,Math.abs(Mth.wrapDegrees(now.yaw-expectedYaw)));
                    maxViewError=Math.max(maxViewError,Math.abs(now.pitch-expectedPitch));
                }
            }
            var log=org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test");
            log.info("MDK_SHIP_REGULARITY phase={} ticks={} frames={} minWalkStep={} maxStepChange={} maxVerticalStep={} idleWalkTicks={} unsupportedTicks={} minHullFrameStep={} maxCameraLocalSpeed={} minCameraWalkFrameStep={} maxIdleCameraFrameStep={} maxRenderedViewError={}",
                    phase,ticks.size(),frames.size(),minProgress,maxAcceleration,maxVertical,idleWhileWalking,unsupported,
                    minHullStep,maxCameraSpeed,minCameraStep,maxIdleCameraStep,maxViewError);
            boolean regular=(!walking || minProgress>-.035 && idleWhileWalking<=2)
                    && maxAcceleration<.18 && maxVertical<.24 && unsupported==0
                    && minHullStep>-.001 && maxCameraSpeed<11 && maxViewError<.2
                    && (walking?minCameraStep>-.025:maxIdleCameraStep<.035);
            if(!regular){
                log.error("MDK_SHIP_REGULARITY_TICKS phase={} samples={}",phase,ticks);
                log.error("MDK_SHIP_REGULARITY_FRAMES phase={} samples={}",phase,frames);
            }
            check(regular,"Native per-tick walking and rendered camera/hull movement stay regular during "+phase);
        }
    }

    private static void regularCruisingWalk(LegacyClientContext context,LegacyClientContext.World world,UUID id,
            int gear,boolean turning,String phase){
        world.getServer().runOnServer(server->{setUnseatedGear(server,id,gear);turn(server,id,0);});
        context.waitTicks(35);
        placeAt(context,world,id,new Vec3(7,-.5,-3.7));
        context.runOnClient(game->faceLocalForward(game,id));
        var start=onServer(world,server->walkAuthority(server,id));
        MotionTrace trace=new MotionTrace(context,id,turning);
        context.runOnClient(game->game.options.keyUp.setDown(true));
        try{
            if(turning){
                world.getServer().runOnServer(server->turn(server,id,8));context.waitTicks(8);
                world.getServer().runOnServer(server->turn(server,id,4));context.waitTicks(8);
                world.getServer().runOnServer(server->turn(server,id,0));context.waitTicks(14);
            }else {context.waitTicks(15);context.runOnClient(game->CollectorShipAnimationChecks.walking(game.player));context.waitTicks(15);}
        }finally{
            trace.close();
            context.runOnClient(game->game.options.keyUp.setDown(false));
            world.getServer().runOnServer(server->turn(server,id,0));
        }
        var end=onServer(world,server->walkAuthority(server,id));
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_WALK_AUTHORITY phase={} start={} end={}",phase,start,end);
        trace.verify(phase,true);
        context.waitTicks(12);
        var idle=new MotionTrace(context,id,false);
        try{context.waitTicks(phase.contains("15fps")?40:24);}finally{idle.close();}
        idle.verify(phase+"-idle",false);
        check(onServer(world,server->passengerCorrections(server,id))==start.corrections(),
                "Continuous walking and standing need no server correction during "+phase);
        world.getServer().runOnServer(server->setUnseatedGear(server,id,1));
    }

    private record WalkAuthority(long serverTick,int accepted,int corrections,int teleports){}
    private static WalkAuthority walkAuthority(MinecraftServer server,UUID id){
        return new WalkAuthority(server.overworld().getGameTime(),passengerMetric(server,id,"accepted"),
                passengerCorrections(server,id),passengerTeleports(server,id));
    }

    private static void walkingDuringServerCatchUp(LegacyClientContext context,LegacyClientContext.World world,UUID id){
        var server=context.computeOnClient(Minecraft::getSingleplayerServer);
        world.getServer().runOnServer(current->{setUnseatedGear(current,id,3);turn(current,id,0);});
        context.waitTicks(35);
        placeAt(context,world,id,new Vec3(7,-.5,-3.7));
        context.runOnClient(game->faceLocalForward(game,id));
        var trace=new MotionTrace(context,id,false);
        var release=new java.util.concurrent.CountDownLatch(1);
        var entered=new java.util.concurrent.CompletableFuture<WalkAuthority>();
        context.runOnClient(game->game.options.keyUp.setDown(true));
        WalkAuthority start;
        try{
            context.waitTicks(8);
            var pending=server.submit(()->{
                entered.complete(walkAuthority(server,id));
                try{
                    check(release.await(3,java.util.concurrent.TimeUnit.SECONDS),"The simulated server stall has a bounded duration");
                }catch(InterruptedException error){
                    Thread.currentThread().interrupt();throw new AssertionError(error);
                }
            });
            try{start=entered.get(3,java.util.concurrent.TimeUnit.SECONDS);}
            catch(java.util.concurrent.ExecutionException|java.util.concurrent.TimeoutException error){throw new AssertionError(error);}
            catch(InterruptedException error){Thread.currentThread().interrupt();throw new AssertionError(error);}
            try{context.waitTicks(8);}
            finally{release.countDown();}
            pending.join();
            context.waitTicks(12);
        }finally{
            release.countDown();
            trace.close();
            context.runOnClient(game->game.options.keyUp.setDown(false));
        }
        var end=onServer(world,current->walkAuthority(current,id));
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_WALK_CATCH_UP start={} end={}",start,end);
        trace.verify("gear3-walk-after-server-stall",true);
        check(end.corrections()==start.corrections() && end.teleports()==start.teleports(),
                "A realistic burst of native walking input needs no server correction: "+start+" -> "+end);
        world.getServer().runOnServer(current->setUnseatedGear(current,id,1));
    }

    private static int flightGear(MinecraftServer server,UUID id){
        try{
            var type=Class.forName("com.mdk.cosmetic.CollectorAirships");
            var lookup=type.getDeclaredMethod("flights",MinecraftServer.class);lookup.setAccessible(true);
            return (Integer)renderField(((Map<?,?>)lookup.invoke(null,server)).get(id),"gear");
        }catch(ReflectiveOperationException error){throw new AssertionError(error);}
    }

    private static void scrollWheel(LegacyClientContext context,int direction,int count){
        context.runOnClient(game->{
            try{
                var scroll=game.mouseHandler.getClass().getDeclaredMethod("onScroll",long.class,double.class,double.class);
                scroll.setAccessible(true);
                for(int i=0;i<count;i++)scroll.invoke(game.mouseHandler,game.getWindow().getWindow(),0D,(double)direction);
            }catch(ReflectiveOperationException error){throw new AssertionError(error);}
        });
        context.waitTicks(3);
    }

    private static void verifyWheelGears(LegacyClientContext context,LegacyClientContext.World world,UUID id){
        scrollWheel(context,1,3);
        check(onServer(world,server->flightGear(server,id))==3,"Native wheel chooses third forward gear without W");
        context.waitTicks(28);
        var initial=onServer(world,server->pose(server,id));
        context.waitTicks(10);
        var onward=onServer(world,server->pose(server,id));
        var forward=Vec3.directionFromRotation(0,initial.heading()+initial.yaw());
        check(onward.center().subtract(initial.center()).dot(forward)>1,
                "A selected forward gear alone provides sustained thrust");
        LegacyClientContext.HELD.add(GLFW.GLFW_KEY_W);
        try{context.waitTicks(10);}finally{LegacyClientContext.HELD.remove(GLFW.GLFW_KEY_W);}
        var withW=onServer(world,server->pose(server,id));
        LegacyClientContext.HELD.add(GLFW.GLFW_KEY_S);
        try{context.waitTicks(10);}finally{LegacyClientContext.HELD.remove(GLFW.GLFW_KEY_S);}
        var withS=onServer(world,server->pose(server,id));
        check(withW.center().subtract(onward.center()).dot(forward)>1
                        && withS.center().subtract(withW.center()).dot(forward)>1
                        && onServer(world,server->flightGear(server,id))==3,
                "W and S neither change the gear nor override wheel-selected thrust");
        scrollWheel(context,-1,6);
        check(onServer(world,server->flightGear(server,id))==-3,"Native wheel crosses zero into third reverse gear");
        context.waitTicks(35);
        var reversing=onServer(world,server->pose(server,id));
        context.waitTicks(12);
        check(onServer(world,server->pose(server,id)).center().subtract(reversing.center()).dot(forward)<-.6,
                "Negative selected gears drive the hull backwards without S");
        scrollWheel(context,1,3);
        context.waitTicks(40);
        var hovering=onServer(world,server->pose(server,id));
        context.waitTicks(12);
        check(onServer(world,server->flightGear(server,id))==0
                        && onServer(world,server->pose(server,id)).center().distanceTo(hovering.center())<.025,
                "Neutral gear smoothly brakes into a stationary hover");
        scrollWheel(context,1,12);
        check(onServer(world,server->flightGear(server,id))==7,"Light hull has seven forward gears");
        scrollWheel(context,-1,16);
        check(onServer(world,server->flightGear(server,id))==-3,"Reverse wheel limit is minus three");
        scrollWheel(context,1,3);
        context.waitTicks(40);
        check(onServer(world,server->flightGear(server,id))==0,"Wheel returns to neutral before the first-gear flight course");
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_NATIVE_WHEEL_GEARS_OK");
    }

    private static void faceDirection(Minecraft game,Vec3 direction){
        float wanted=(float)(Mth.atan2(-direction.x,direction.z)*Mth.RAD_TO_DEG);
        game.player.turn(Mth.wrapDegrees(wanted-game.player.getYRot())/.15,0);
    }

    private static void movingCollisionCourse(LegacyClientContext context,LegacyClientContext.World world,UUID id){
        world.getServer().runOnServer(server->{setUnseatedGear(server,id,1);turn(server,id,0);});
        context.waitTicks(32);
        placeAt(context,world,id,new Vec3(-3.9,-.5,4));
        var wallStart=context.computeOnClient(game->clientPhysicsPose(id).toLocal(game.player.position()));
        context.runOnClient(game->{
            var pose=clientPhysicsPose(id);
            faceDirection(game,pose.toWorld(new Vec3(-1,0,0)).subtract(pose.center()));
            game.options.keyUp.setDown(true);
        });
        try{context.waitTicks(14);}finally{context.runOnClient(game->game.options.keyUp.setDown(false));}
        context.waitTicks(6);
        var wall=context.computeOnClient(game->clientPhysicsPose(id).toLocal(game.player.position()));
        check(wall.x> -4.26 && wall.x< -4.06 && Math.abs(wall.z-wallStart.z)<.25 && wall.y>-.75,
                "A cruising full-block side wall stops the real player body without penetration: "+wall);
        var ceiling=new java.util.ArrayList<Vec3>();
        java.util.function.Consumer<net.neoforged.neoforge.client.event.ClientTickEvent.Post> capture=event->{
            var game=Minecraft.getInstance();ceiling.add(clientPhysicsPose(id).toLocal(game.player.position()));
        };
        context.runOnClient(game->{net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(capture);game.options.keyJump.setDown(true);});
        try{
            context.waitTicks(2);context.runOnClient(game->game.options.keyJump.setDown(false));context.waitTicks(18);
        }finally{context.runOnClient(game->{game.options.keyJump.setDown(false);net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(capture);});}
        double high=ceiling.stream().mapToDouble(Vec3::y).max().orElseThrow();
        check(high<-.23 && high>-.48 && ceiling.getLast().y>-.75,
                "The moving ceiling resolves upward collisions, including the head rather than feet only: peak="+high+" samples="+ceiling);
        double stairHigh=walkShape(context,world,id,new Vec3(-4,-.5,-1.7),-1);
        check(stairHigh>.38 && stairHigh<.7,"A moving stair exposes both lower and upper collision surfaces: peak="+stairHigh);
        double slabHigh=walkShape(context,world,id,new Vec3(-4,-.5,.7),1);
        check(slabHigh>-.1 && slabHigh<.2,"A moving lower slab exposes its half-height top: peak="+slabHigh);
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_MOVING_SHAPES_OK wall={} ceiling={} stair={} slab={}",wall,high,stairHigh,slabHigh);
    }

    private static double walkShape(LegacyClientContext context,LegacyClientContext.World world,UUID id,Vec3 start,int sign){
        placeAt(context,world,id,start);
        var samples=new java.util.ArrayList<Vec3>();
        java.util.function.Consumer<net.neoforged.neoforge.client.event.ClientTickEvent.Post> capture=event->{
            var game=Minecraft.getInstance();samples.add(clientPhysicsPose(id).toLocal(game.player.position()));
        };
        context.runOnClient(game->{
            var pose=clientPhysicsPose(id);
            faceDirection(game,pose.toWorld(new Vec3(0,0,sign)).subtract(pose.center()));
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(capture);
            game.options.keyUp.setDown(true);
        });
        try{context.waitTicks(13);}finally{context.runOnClient(game->{
            game.options.keyUp.setDown(false);net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(capture);
        });}
        context.waitTicks(8);
        var end=context.computeOnClient(game->clientPhysicsPose(id).toLocal(game.player.position()));
        check(Math.abs(end.x-start.x)<.25 && sign*(end.z-start.z)>1.55 && end.y>-.8,
                "The native player traverses the moving partial-block course: "+start+" -> "+end+" samples="+samples);
        return samples.stream().mapToDouble(Vec3::y).max().orElseThrow();
    }

    /** A world-fixed dock is deliberately outside the glue graph: boarding must be learned from new contact. */
    private static void leaveAndReboard(LegacyClientContext context,LegacyClientContext.World world,UUID id){
        int nativeTeleports=onServer(world,server->passengerTeleports(server,id));
        world.getServer().runOnServer(server->{setUnseatedGear(server,id,1);turn(server,id,0);});
        context.waitTicks(32);
        var original=new java.util.LinkedHashMap<BlockPos,net.minecraft.world.level.block.state.BlockState>();
        var offTarget=onServer(world,server->{
            var level=server.overworld();var ship=pose(server,id);
            int blockY=Mth.floor(ship.toWorld(new Vec3(-8,-.5,1.5)).y)-1;
            var bounds=ship.bounds(new net.minecraft.world.phys.AABB(-12,-1,-65,-6,1,65));
            for(int x=Mth.floor(bounds.minX)-1;x<=Mth.ceil(bounds.maxX)+1;x++)
                for(int z=Mth.floor(bounds.minZ)-1;z<=Mth.ceil(bounds.maxZ)+1;z++){
                    var at=new BlockPos(x,blockY,z);
                    var local=ship.toLocal(Vec3.atCenterOf(at));
                    if(local.x<-11 || local.x>-7 || Math.abs(local.z)>62)continue;
                    original.put(at,level.getBlockState(at));
                    level.setBlockAndUpdate(at,Blocks.STONE_BRICKS.defaultBlockState());
                }
            return ship.toWorld(new Vec3(-9,-.5,1.5));
        });
        try{
            actualBoardingTravel(context,id,false,offTarget);
            context.waitTicks(8);
            context.runOnClient(game->check(CollectorShipRenderer.stamp(game.player)==null && game.player.onGround(),
                    "The player genuinely left the hull and stands on a fixed world block"));
            var shipBefore=onServer(world,server->pose(server,id).center());
            context.waitTicks(5);
            check(onServer(world,server->pose(server,id).center()).distanceTo(shipBefore)>.12,
                    "The hull keeps moving while its former passenger is outside");
            actualBoardingTravel(context,id,true,null);
            context.waitTicks(8);
            context.runOnClient(game->{
                check(CollectorShipRenderer.stamp(game.player)!=null && !game.player.isPassenger(),
                        "Actual contact reattaches an ordinary unseated passenger");
                var pose=clientPhysicsPose(id);
                faceDirection(game,pose.toWorld(new Vec3(1,0,0)).subtract(pose.center()));
                game.player.setXRot(6);
            });
            int corrections=onServer(world,server->passengerCorrections(server,id));
            var trace=new MotionTrace(context,id,false);
            context.runOnClient(game->game.options.keyUp.setDown(true));
            try{context.waitTicks(20);}finally{trace.close();context.runOnClient(game->game.options.keyUp.setDown(false));}
            trace.verify("after-real-reboard",true);
            check(onServer(world,server->passengerCorrections(server,id))==corrections,
                    "A newly reboarded passenger walks without repeated realignment packets");
            check(onServer(world,server->passengerTeleports(server,id))==nativeTeleports,
                    "Departure and boarding contain no native server teleport corrections or test teleports");
            org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_ACTUAL_REBOARD_OK");
        }finally{world.getServer().runOnServer(server->{
            var level=server.overworld();original.forEach((at,state)->level.setBlockAndUpdate(at,state));
        });}
    }

    private static void actualBoardingTravel(LegacyClientContext context,UUID id,boolean boarding,Vec3 offTarget){
        var finished=new java.util.concurrent.atomic.AtomicBoolean();
        var aborted=new java.util.concurrent.atomic.AtomicBoolean();
        int[] age={0},jumpAt={-1};
        var samples=new java.util.ArrayList<String>();
        java.util.function.Consumer<net.neoforged.neoforge.client.event.ClientTickEvent.Post> drive=event->{
            var game=Minecraft.getInstance();var player=game.player;var ship=clientPhysicsPose(id);
            if(player==null || ship==null){
                samples.add("Lost the visible ship before reaching the landing surface");
                game.options.keyUp.setDown(false);game.options.keyJump.setDown(false);aborted.set(true);return;
            }
            var local=ship.toLocal(player.position());var stamp=CollectorShipRenderer.stamp(player);
            samples.add("tick="+player.tickCount+" local="+local+" ground="+player.onGround()+" attached="+(stamp!=null));
            if(age[0]>4 && player.onGround() && (boarding?stamp!=null && local.x> -3.45 && Math.abs(local.z-3)<.08
                    :stamp==null && local.x< -7.1)){
                finished.set(true);game.options.keyUp.setDown(false);game.options.keyJump.setDown(false);return;
            }
            // Approach north of the real corner column, then walk into the clear south corridor.
            var target=boarding?ship.toWorld(local.x< -4.8 ? new Vec3(-4.4,-.5,1.8) : new Vec3(-3.1,-.5,3)):offTarget;
            faceDirection(game,target.subtract(player.position()));
            var ahead=target.subtract(player.position()).multiply(1,0,1).normalize().scale(.45);
            var foot=player.position().add(ahead);
            var supportProbe=new net.minecraft.world.phys.AABB(foot.x-.2,foot.y-.6,foot.z-.2,foot.x+.2,foot.y-.03,foot.z+.2);
            if(jumpAt[0]<0 && player.onGround() && game.level.noCollision(player,supportProbe))jumpAt[0]=age[0];
            game.options.keyJump.setDown(jumpAt[0]>=0 && age[0]-jumpAt[0]<2);
            game.options.keyUp.setDown(true);age[0]++;
        };
        context.runOnClient(game->net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(drive));
        try{
            for(int tick=0;tick<85 && !finished.get() && !aborted.get();tick++)context.waitTick();
        }finally{context.runOnClient(game->{
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(drive);
            game.options.keyUp.setDown(false);game.options.keyJump.setDown(false);
        });}
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_BOARDING boarding={} samples={}",boarding,samples);
        check(finished.get(),"The survival player "+(boarding?"jumps back onto the moving deck":"leaves the moving deck onto a fixed dock")
                +" using native movement, with no teleport or seat: "+samples);
    }

    private static Vec3 cruiseSneak(LegacyClientContext context,LegacyClientContext.World world,UUID id){
        var start=onServer(world,server->pose(server,id).toLocal(server.getPlayerList().getPlayers().getFirst().position()));
        float[] camera=new float[2],restore=new float[2];
        var samples=new java.util.ArrayList<String>();
        var failure=new AtomicReference<String>();
        var finished=new java.util.concurrent.atomic.AtomicBoolean();
        long[] ticks={0,0};
        int[] warmup={0};
        Vec3[] previous={start};
        java.util.function.Consumer<net.neoforged.neoforge.client.event.ClientTickEvent.Post> probe=event->{
            if(finished.get())return;
            var game=Minecraft.getInstance();
            long tick=LegacyClientContext.TICKS.get();
            var ship=clientPhysicsPose(id);
            var local=ship.toLocal(game.player.position());
            boolean key=game.options.keyShift.isDown(),input=game.player.input.shiftKeyDown;
            boolean crouching=game.player.isCrouching();
            // A task submitted after LocalPlayer.tick takes effect at the following native input tick.
            if(warmup[0]++==0)return;
            var step=local.subtract(previous[0]);previous[0]=local;
            var velocity=ship.toLocal(game.player.position().add(game.player.getDeltaMovement())).subtract(local);
            samples.add("tick="+tick+" key="+key+" input="+input+" crouching="+crouching
                    +" local="+local+" step="+step+" velocity="+velocity);
            if(ticks[0]==0)ticks[0]=tick;
            ticks[1]=tick;
            String error=null;
            if(!key || !input || !crouching)error="Cruising sneak must activate the key, input and crouching pose";
            else if(Math.abs(Mth.wrapDegrees(game.player.getYRot()-camera[0]))>=1
                    || Math.abs(game.player.getXRot()-camera[1])>=1)error="Cruising sneak must preserve free mouse yaw and pitch";
            else if(Math.abs(local.x)>=5.5 || Math.abs(local.z)>=5.5 || local.y<=start.y-.4)
                error="Sneaking must keep the survival passenger on the cruising platform";
            if(error!=null)failure.compareAndSet(null,error+"; "+samples.getLast());
            double distance=Math.hypot(local.x-start.x,local.z-start.z);
            if(error!=null || distance>=.8 || tick-ticks[0]>=11){
                game.options.keyUp.setDown(false);game.options.keyShift.setDown(false);
                finished.set(true);
                return;
            }
            game.player.turn(10,-3);
            camera[0]=game.player.getYRot();camera[1]=game.player.getXRot();
        };
        context.runOnClient(game->{
            check(!game.player.getAbilities().flying && !game.player.isCreative() && !game.player.isPassenger(),
                    "The cruising movement probe uses an unseated survival passenger");
            restore[0]=game.player.getYRot();restore[1]=game.player.getXRot();
            var ship=clientPhysicsPose(id);
            // Aim toward the nearer end of the outer walkway, with at least one block of clearance.
            double direction=start.z>3 ? -1 : 1;
            var along=ship.toWorld(new Vec3(0,0,direction)).subtract(ship.center());
            game.player.setYRot((float)(Mth.atan2(-along.x,along.z)*Mth.RAD_TO_DEG));
            game.player.setXRot(8);
            camera[0]=game.player.getYRot();camera[1]=game.player.getXRot();
            game.options.keyShift.setDown(true);
            game.options.keyUp.setDown(true);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(probe);
        });
        try{context.waitFor(game->finished.get());}
        finally{
            context.runOnClient(game->{
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(probe);
                game.options.keyUp.setDown(false);game.options.keyShift.setDown(false);
                game.player.setYRot(restore[0]);game.player.setXRot(restore[1]);
            });
        }
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_CRUISE_SNEAK_SAMPLES {}",String.join(" | ",samples));
        check(failure.get()==null,String.valueOf(failure.get()));
        context.waitTicks(8);
        var after=onServer(world,server->pose(server,id).toLocal(server.getPlayerList().getPlayers().getFirst().position()));
        double walked=Math.hypot(after.x-start.x,after.z-start.z);
        long elapsed=Math.max(1,ticks[1]-ticks[0]+2);
        check(walked>.12 && walked<1.1 && walked/elapsed<.13 && Math.abs(after.y-start.y)<.3,
                "Cruising Shift walking remains slow, bounded and supported instead of sliding overboard: "+start+" -> "+after);
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_CRUISE_SNEAK_OK ticks={} blocksPerTick={} start={} end={}",
                elapsed,walked/elapsed,start,after);
        return after;
    }
    private static void placeAt(LegacyClientContext context,LegacyClientContext.World world,UUID id,Vec3 local){
        world.getServer().runOnServer(server->{
            var player=server.getPlayerList().getPlayers().getFirst();
            var at=pose(server,id).toWorld(local);
            player.connection.teleport(at.x,at.y+.02,at.z,0,0);
        });
        context.waitTicks(4);
    }
    private static void turn(MinecraftServer server,UUID id,int keys){
        try {
            var type=Class.forName("com.mdk.cosmetic.CollectorAirships");
            var lookup=type.getDeclaredMethod("flights",MinecraftServer.class);lookup.setAccessible(true);
            var flight=((Map<?,?>)lookup.invoke(null,server)).get(id);
            var control=flight.getClass().getDeclaredField("keys");control.setAccessible(true);control.setInt(flight,keys);
        }catch(ReflectiveOperationException error){throw new AssertionError(error);}
    }
    private static void useAir(LegacyClientContext context,UUID id,BlockPos original){
        lookAt(context,id,Vec3.atLowerCornerOf(original.subtract(BASE)));
        context.runOnClient(game->{
            try{
                var use=Minecraft.class.getDeclaredMethod("startUseItem");use.setAccessible(true);use.invoke(game);
            }catch(ReflectiveOperationException error){throw new AssertionError(error);}
        });
    }
    private static void lookAt(LegacyClientContext context,UUID id,Vec3 point){
        context.runOnClient(game->{
            var ship=clientPhysicsPose(id);
            var eye=game.player.getEyePosition();
            var direction=ship.toWorld(point).subtract(eye);
            game.player.setYRot((float)(Mth.atan2(-direction.x,direction.z)*Mth.RAD_TO_DEG));
            game.player.setXRot((float)(-Mth.atan2(direction.y,direction.horizontalDistance())*Mth.RAD_TO_DEG));
        });
    }

    private static void openAirStation(LegacyClientContext context,UUID id,BlockPos original) {
        context.runOnClient(game->PacketDistributor.sendToServer(new CollectorShip.AirUse(id,original.subtract(BASE))));
    }

    private static <T> T onServer(LegacyClientContext.World world,Function<MinecraftServer,T> action) {
        var result=new AtomicReference<T>();
        world.getServer().runOnServer(server->result.set(action.apply(server)));
        return result.get();
    }

    private static Object assembly(MinecraftServer server,UUID id) {
        try {
            var type=Class.forName("com.mdk.cosmetic.CollectorAirshipData");
            var data=type.getDeclaredMethod("get",MinecraftServer.class);
            var byId=type.getDeclaredMethod("get",UUID.class);
            data.setAccessible(true);
            byId.setAccessible(true);
            return byId.invoke(data.invoke(null,server),id);
        } catch(ReflectiveOperationException error) {throw new AssertionError(error);}
    }

    private static CollectorShipPose pose(MinecraftServer server,UUID id) {
        var assembly=assembly(server,id);
        check(assembly!=null,"The detached hull exists");
        try {
            var pose=assembly.getClass().getDeclaredMethod("pose");
            pose.setAccessible(true);
            return (CollectorShipPose)pose.invoke(assembly);
        } catch(ReflectiveOperationException error) {throw new AssertionError(error);}
    }

    private static boolean powered(MinecraftServer server,UUID id) {
        try {
            var type=Class.forName("com.mdk.cosmetic.CollectorAirships");
            var flights=type.getDeclaredMethod("flights",MinecraftServer.class);
            flights.setAccessible(true);
            var flight=((Map<?,?>)flights.invoke(null,server)).get(id);
            check(flight!=null,"The hull remains deployed after its engine stops");
            var powered=flight.getClass().getDeclaredField("powered");
            powered.setAccessible(true);
            return powered.getBoolean(flight);
        } catch(ReflectiveOperationException error) {throw new AssertionError(error);}
    }

    private static void use(ServerPlayer player,BlockPos pos) {
        check(player.distanceToSqr(Vec3.atCenterOf(pos))<64 && player.mayInteract(player.level(),pos),
                "Pilot can reach the ship station: player="+player.position()+" station="+pos);
        check(player.level().getBlockState(pos).is(CollectorShip.CONTROL_ITEM.get().getBlock())
                || player.level().getBlockState(pos).is(CollectorShip.HELM_ITEM.get().getBlock()),"Ship station exists");
        var hit=new BlockHitResult(Vec3.atCenterOf(pos),Direction.NORTH,pos,false);
        check(player.gameMode.useItemOn(player,player.serverLevel(),player.getMainHandItem(),InteractionHand.MAIN_HAND,hit)
                .consumesAction(),"Ship block opens its interface");
    }

    private static CollectorShip.Panel panel(Minecraft game) {
        try {
            var field=CollectorShipScreen.class.getDeclaredField("panel");
            field.setAccessible(true);
            return (CollectorShip.Panel)field.get(game.screen);
        } catch(ReflectiveOperationException error) {throw new AssertionError(error);}
    }

    private static void pressConsole(Minecraft game,int y) {
        var screen=game.screen;
        float scale = Math.min(1F, Math.min((screen.width - 12F) / 552, (screen.height - 12F) / 326));
        int left = Math.round((screen.width / scale - 552) / 2);
        int top = Math.round((screen.height / scale - 326) / 2);
        check(screen.mouseClicked((left + 407) * scale, (top + y) * scale, 0), "Press the current console button");
    }

    private static void check(boolean pass,String message){if(!pass)throw new AssertionError(message);}
}

