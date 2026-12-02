package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import com.mdk.cosmetic.client.CollectorMonitorScreen;
import com.mdk.cosmetic.client.CollectorSpawnerScreen;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.TripWireBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Real client packets, native redstone tick scheduling and actual-world entity spawning on a cruising ship. */
final class CollectorShipMechanismClientChecks {
    private static final BlockPos BUTTON=new BlockPos(4,0,-4),LAMP=new BlockPos(4,0,-3),LEVER=new BlockPos(5,0,-3),
            DOOR=new BlockPos(3,0,-5),PLATE=new BlockPos(6,0,-3),WIRE=new BlockPos(6,0,-1),
            SPAWNER=new BlockPos(5,0,-5),MONITOR=new BlockPos(3,0,5);
    private CollectorShipMechanismClientChecks(){}

    static void setup(ServerLevel level,BlockPos base,ServerPlayer owner){
        level.setBlockAndUpdate(base.offset(BUTTON),Blocks.STONE_BUTTON.defaultBlockState().setValue(ButtonBlock.FACE,AttachFace.FLOOR));
        level.setBlockAndUpdate(base.offset(LAMP),Blocks.REDSTONE_LAMP.defaultBlockState());
        level.setBlockAndUpdate(base.offset(LEVER),Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE,AttachFace.FLOOR));
        level.setBlockAndUpdate(base.offset(DOOR),Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF,DoubleBlockHalf.LOWER));
        level.setBlockAndUpdate(base.offset(DOOR).above(),Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER));
        level.setBlockAndUpdate(base.offset(PLATE),Blocks.STONE_PRESSURE_PLATE.defaultBlockState());
        level.setBlockAndUpdate(base.offset(WIRE),Blocks.TRIPWIRE.defaultBlockState());
        level.setBlockAndUpdate(base.offset(SPAWNER),CollectorSpawnerRegistry.BLOCK.get().defaultBlockState());
        var state=CollectorMonitorRegistry.BLOCK.get().defaultBlockState().setValue(CollectorMonitorBlock.FACING,Direction.NORTH);
        level.setBlockAndUpdate(base.offset(MONITOR),state);
        CollectorMonitorRegistry.BLOCK.get().setPlacedBy(level,base.offset(MONITOR),state,owner,ItemStack.EMPTY);
    }

    static void run(LegacyClientContext context,LegacyClientContext.World world,UUID id,BlockPos base){
        var restore=onServer(world,server->pose(server,id).toLocal(player(server).position()));
        var start=onServer(world,server->pose(server,id).center());
        context.runOnClient(game->{game.setScreen(null);game.options.keyUp.setDown(false);game.options.keyDown.setDown(false);
            game.options.keyLeft.setDown(false);game.options.keyRight.setDown(false);game.options.keyJump.setDown(false);game.options.keyShift.setDown(false);});
        try{
            place(context,world,id,new Vec3(6,-.47,-4));
            use(context,id,BUTTON);
            context.waitTicks(2);
            check(onServer(world,server->backing(server,id).getBlockState(at(server,id,BUTTON)).getValue(ButtonBlock.POWERED)),
                    "A real right-click packet presses the moving stone button");
            context.waitTicks(25);
            check(!onServer(world,server->backing(server,id).getBlockState(at(server,id,BUTTON)).getValue(ButtonBlock.POWERED)),
                    "The native scheduled button tick releases the button during flight");
            use(context,id,LEVER);context.waitTicks(3);
            check(onServer(world,server->backing(server,id).getBlockState(at(server,id,LEVER)).getValue(LeverBlock.POWERED)
                    && backing(server,id).getBlockState(at(server,id,LAMP)).getValue(RedstoneLampBlock.LIT)),
                    "The native moving lever powers the adjacent redstone lamp");
            use(context,id,LEVER);context.waitTicks(6);
            check(!onServer(world,server->backing(server,id).getBlockState(at(server,id,LAMP)).getValue(RedstoneLampBlock.LIT)),
                    "The native lamp delay switches the light back off");
            use(context,id,DOOR);context.waitTicks(3);
            check(onServer(world,server->backing(server,id).getBlockState(at(server,id,DOOR)).getValue(DoorBlock.OPEN)
                    && backing(server,id).getBlockState(at(server,id,DOOR).above()).getValue(DoorBlock.OPEN)),
                    "Both halves of the moving door open through ordinary block interaction");
            use(context,id,DOOR);context.waitTicks(2);

            place(context,world,id,new Vec3(6,-.47,-3));context.waitTicks(4);
            check(onServer(world,server->backing(server,id).getBlockState(at(server,id,PLATE)).getValue(PressurePlateBlock.POWERED)),
                    "An actual unseated passenger presses the pressure plate");
            place(context,world,id,new Vec3(7,-.47,-3));context.waitTicks(25);
            check(!onServer(world,server->backing(server,id).getBlockState(at(server,id,PLATE)).getValue(PressurePlateBlock.POWERED)),
                    "The scheduled plate query releases after the passenger leaves");
            place(context,world,id,new Vec3(6,-.47,-1));context.waitTicks(4);
            check(onServer(world,server->backing(server,id).getBlockState(at(server,id,WIRE)).getValue(TripWireBlock.POWERED)),
                    "Native tripwire observes the same real passenger's deck-local body");

            place(context,world,id,new Vec3(6,-.47,-4));
            use(context,id,SPAWNER);context.waitForScreen(CollectorSpawnerScreen.class);context.waitTicks(6);
            check(onServer(world,server->player(server).containerMenu instanceof CollectorSpawnerMenu
                    && player(server).containerMenu.stillValid(player(server))),"The custom spawner stays editable while the hull moves");
            int[] beforePayment={0};
            world.getServer().runOnServer(server->{
                var inventory=player(server).getInventory();
                beforePayment[0]=inventory.countItem(MDKCosmetic.POWER_ESSENCE.get());
                check(inventory.add(new ItemStack(MDKCosmetic.POWER_ESSENCE.get(),5)),"Supply the exact upgrade payment");
            });
            context.waitTicks(2);
            context.runOnClient(game->game.gameMode.handleInventoryButtonClick(game.player.containerMenu.containerId,CollectorSpawnerMenu.BUY));
            context.waitTicks(3);
            check(onServer(world,server->((CollectorSpawnerMenu)player(server).containerMenu).available(0)
                    && player(server).getInventory().countItem(MDKCosmetic.POWER_ESSENCE.get())==beforePayment[0]),
                    "A real moving-spawner UI packet unlocks its setting and consumes exactly five actual shards");
            context.takeScreenshot("moving-ship-spawner-interface");
            context.runOnClient(game->game.player.closeContainer());
            UUID[] identity=new UUID[1];
            world.getServer().runOnServer(server->{
                var spawner=(CollectorSpawnerBlockEntity)backing(server,id).getBlockEntity(at(server,id,SPAWNER));
                identity[0]=spawner.identity();
                var settings=new CompoundTag();var owned=new CompoundTag();owned.putBoolean("minecraft:cow",true);
                settings.putUUID("Identity",identity[0]);settings.put("Owned",owned);settings.putString("Chosen","minecraft:cow");
                settings.putInt("Flags",1);settings.putInt("Remaining",1);
                invoke(spawner,"restore",new Class<?>[]{CompoundTag.class},settings);
            });
            context.waitTicks(4);
            world.getServer().runOnServer(server->{
                var spawner=(CollectorSpawnerBlockEntity)backing(server,id).getBlockEntity(at(server,id,SPAWNER));
                check(spawner.active(),"The moving spawner detects real-world nearby players");
                var mobs=server.overworld().getEntitiesOfClass(Mob.class,new AABB(pose(server,id).center(),pose(server,id).center()).inflate(20),
                        mob->identity[0].equals(mob.getPersistentData().getUUID("MDKSpawner")));
                check(!mobs.isEmpty() && mobs.stream().allMatch(mob->mob.level()==player(server).level()),
                        "Spawner-created mobs exist in the actual flight world, rather than the isolated workshop");
                invoke(spawner,"toggle",new Class<?>[]{int.class},1);mobs.forEach(Mob::discard);
            });

            place(context,world,id,new Vec3(3,-.47,3));
            use(context,id,MONITOR);context.waitForScreen(CollectorMonitorScreen.class);
            context.runOnClient(game->{
                var screen=game.screen;
                float scale=Math.max(.20F,Math.min(1F,Math.min((screen.width-8F)/574,(screen.height-8F)/316)));
                int left=Math.round((screen.width/scale-574)/2),top=Math.round((screen.height/scale-316)/2);
                check(screen.mouseClicked((left+40)*scale,(top+110)*scale,0),"Focus the moving monitor document");
                screen.mouseReleased((left+40)*scale,(top+110)*scale,0);
                screen.keyPressed(GLFW.GLFW_KEY_A,0,GLFW.GLFW_MOD_CONTROL);
                for(char letter:"Cruising memory {memory.types}".toCharArray())check(screen.charTyped(letter,0),"Type into the moving monitor editor");
                check(screen.mouseClicked((left+490)*scale,(top+291)*scale,0),"Save the document using the real editor button");
                screen.mouseReleased((left+490)*scale,(top+291)*scale,0);
            });
            context.waitTicks(8);
            check(onServer(world,server->((CollectorMonitorBlockEntity)backing(server,id).getBlockEntity(at(server,id,MONITOR))).resolvedAnchor()
                    .page().getString("Text").equals("Cruising memory {memory.types}")),"A real client Save packet edits the original ship monitor");
            context.takeScreenshot("moving-ship-monitor-editor");
            check(onServer(world,server->pose(server,id).center().distanceToSqr(start))>.1,"All mechanism checks ran while the ship was actually moving");
            org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_MECHANISMS_OK button lever lamp door plate tripwire spawner monitor");
        }finally{
            context.runOnClient(game->{if(game.player!=null)game.player.closeContainer();game.setScreen(null);});
            place(context,world,id,restore);
        }
    }
    private static void place(LegacyClientContext context,LegacyClientContext.World world,UUID id,Vec3 local){
        world.getServer().runOnServer(server->{var p=player(server);var point=pose(server,id).toWorld(local);
            p.setDeltaMovement(Vec3.ZERO);p.connection.teleport(point.x,point.y,point.z,0,0);p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);});
        context.waitTicks(4);
    }
    private static void use(LegacyClientContext context,UUID id,BlockPos relative){
        context.runOnClient(game->PacketDistributor.sendToServer(new CollectorShip.AirUse(id,relative)));
    }
    private static ServerPlayer player(MinecraftServer server){return server.getPlayerList().getPlayers().getFirst();}
    private static Object flight(MinecraftServer server,UUID id){
        try{var type=Class.forName("com.mdk.cosmetic.CollectorAirships");var method=type.getDeclaredMethod("flights",MinecraftServer.class);
            method.setAccessible(true);var flight=((Map<?,?>)method.invoke(null,server)).get(id);check(flight!=null,"The native cruise flight exists");return flight;
        }catch(ReflectiveOperationException error){throw new AssertionError(error);}
    }
    private static Object field(Object object,String name){try{Field field=object.getClass().getDeclaredField(name);field.setAccessible(true);return field.get(object);}
        catch(ReflectiveOperationException error){throw new AssertionError(error);}}
    private static Object invoke(Object object,String name,Class<?>[] types,Object... args){
        try{var method=object.getClass().getDeclaredMethod(name,types);method.setAccessible(true);return method.invoke(object,args);}
        catch(ReflectiveOperationException error){throw new AssertionError(error);}
    }
    private static Object workshop(MinecraftServer server,UUID id){return field(flight(server,id),"workshop");}
    private static ServerLevel backing(MinecraftServer server,UUID id){return (ServerLevel)invoke(workshop(server,id),"level",new Class<?>[0]);}
    private static BlockPos at(MinecraftServer server,UUID id,BlockPos relative){return (BlockPos)invoke(workshop(server,id),"pos",new Class<?>[]{BlockPos.class},relative);}
    private static CollectorShipPose pose(MinecraftServer server,UUID id){return (CollectorShipPose)invoke(field(flight(server,id),"ship"),"pose",new Class<?>[0]);}
    private static <T> T onServer(LegacyClientContext.World world,Function<MinecraftServer,T> action){var value=new AtomicReference<T>();world.getServer().runOnServer(server->value.set(action.apply(server)));return value.get();}
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}
