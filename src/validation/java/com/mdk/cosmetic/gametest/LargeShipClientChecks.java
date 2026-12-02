package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import com.mdk.cosmetic.client.CollectorShipRenderer;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL31;
import org.lwjgl.system.MemoryUtil;

public final class LargeShipClientChecks {
    private static final BlockPos BASE=new BlockPos(112,235,57),CONTROL=BASE.east(3),HELM=BASE.east(4),CHEST=BASE.east(6);
    private static final BlockPos TOP=BASE.above(35), NEARBY=TOP.east(44);
    public static void run(LegacyClientContext context,LegacyClientContext.World world){
        UUID[] identity={null};int[] expected={0};
        world.getServer().runOnServer(server->{
            var player=server.getPlayerList().getPlayers().getFirst();var level=player.serverLevel();
            player.openMenu(new SimpleMenuProvider((id,inv,p)->new CollectorEquipmentMenu(id,inv),Component.literal("Test setup")));
            call(CollectorGameSettings.class,"handle",new Class<?>[]{ServerPlayer.class,CollectorGameSettings.Request.class},player,new CollectorGameSettings.Request(player.containerMenu.containerId,true,"{\"ship.maximum_blocks\":20000}"));
            player.closeContainer();
            check(CollectorGameSettings.shipMax(level)==20000,"Administrative ship limit permits the test hull");
            for(int x=-48;x<=48;x+=16)for(int z=-48;z<=48;z+=16)level.getChunkAt(BASE.offset(x,0,z));
            check(call(CollectorAdmin.class,"build",new Class<?>[]{ServerLevel.class,BlockPos.class,Direction.class,int.class},level,BASE.above(2),Direction.NORTH,4)==null,"Memory, meteor tables and spires are constructed");
            var material=((BlockItem)MysteryBlocks.whiteBlockItem()).getBlock().defaultBlockState();
            for(int x=-36;x<=36;x++)for(int z=-36;z<=36;z++)
                if(Math.abs(x)>1 || Math.abs(z)>1)level.setBlock(BASE.offset(x,-1,z),material,2|16);
            for(int x=-36;x<=36;x++)for(int z=-36;z<=36;z++){
                level.setBlock(TOP.offset(x,0,z),Blocks.WHITE_WOOL.defaultBlockState(),2|16);
                level.setBlock(TOP.offset(x,-1,z),Blocks.SPRUCE_PLANKS.defaultBlockState(),2|16);
                if(Math.abs(x)<=22 && Math.abs(z)<=18)
                    level.setBlock(TOP.offset(x,-2,z),Blocks.SPRUCE_PLANKS.defaultBlockState(),2|16);
            }
            for(int y=5;y<=29;y+=6)anchor(level,BASE.offset(12,y,0),true);
            for(int x=-32;x<=32;x+=8)for(int z=-32;z<=32;z+=8)
                anchor(level,TOP.offset(x,-2,z),false);
            level.setBlockAndUpdate(NEARBY,Blocks.DARK_OAK_PLANKS.defaultBlockState());
            level.setBlockAndUpdate(CONTROL,CollectorShip.CONTROL_ITEM.get().getBlock().defaultBlockState());
            level.setBlockAndUpdate(HELM,CollectorShip.HELM_ITEM.get().getBlock().defaultBlockState());
            level.setBlockAndUpdate(CHEST,Blocks.CHEST.defaultBlockState());
            var chest=(ChestBlockEntity)level.getBlockEntity(CHEST);
            chest.setItem(0,new ItemStack(Items.EMERALD,53));
            var core=(CollectorMemoryCoreBlockEntity)level.getBlockEntity(BASE);
            core.access().placedBy(player);identity[0]=core.identity();
            Object hull=readHull(level,BASE);
            expected[0]=hullCount(hull);
            check(expected[0]>17500 && ((int)call(hull,"top",new Class<?>[0]))==270,
                    "Discovery includes the full-height hull: "+expected[0]);
            check(Boolean.FALSE.equals(call(type("CollectorAirships"),"launch",new Class<?>[]{ServerPlayer.class,CollectorMemoryCoreBlockEntity.class,hull.getClass()},player,core,hull)),"A failed payment cancels the staged launch");
            check(level.getBlockEntity(BASE)==core && level.getBlockEntity(CHEST)==chest && chest.getItem(0).getCount()==53,"Failed activation leaves original block entities untouched");
            for(int i=0;i<36;i++)core.deposit(new ItemStack(MDKCosmetic.POWER_ESSENCE.get(),64));
            var camera=Vec3.atCenterOf(CONTROL.south(3));
            player.getAbilities().flying=true;player.onUpdateAbilities();
            player.connection.teleport(camera.x,BASE.getY()+1,camera.z,180,24);
            // A visual payload from a modded BER can exceed one frame all by itself.
            var data=new CompoundTag();data.putByteArray("LargeVisual",new byte[155000]);
            var part=new CollectorShip.ShipPart(BlockPos.ZERO,material,data);
            @SuppressWarnings("unchecked")
            var pages=(List<byte[]>)call(CollectorShipTransfer.class,"encode",new Class<?>[]{List.class},List.of(part));
            check(pages.size()>2 && pages.stream().allMatch(a->a.length<=48*1024) && CollectorShipTransfer.decode(pages).equals(List.of(part)),"Oversized individual tags cross page boundaries without losing bytes");
        });
        // The newly assembled portal creates extra blocks on its first structure ticks.
        context.waitTicks(50);
        world.getServer().runOnServer(server->{
            var player=server.getPlayerList().getPlayers().getFirst();
            expected[0]=hullCount(readHull(player.serverLevel(),BASE));
            var camera=Vec3.atBottomCenterOf(CONTROL.south(3));
            player.setDeltaMovement(Vec3.ZERO);
            player.connection.teleport(camera.x,BASE.getY()+1,camera.z,180,24);
        });
        context.waitTicks(4);
        context.runOnClient(game->PacketDistributor.sendToServer(new CollectorShip.Command(CONTROL,0)));
        context.waitFor(game->game.level!=null && game.level.getBlockState(CONTROL).isAir());
        world.getServer().runOnServer(server->{
            var player=server.getPlayerList().getPlayers().getFirst();
            var record=assembly(server,identity[0]);
            check(record!=null,"Console accepted launch at player location "+player.position());
            int count=((java.util.Map<?,?>)call(record,"parts",new Class<?>[0])).size();
            check(count==expected[0],"Saved hull contains "+count+" of "+expected[0]+" source blocks");
            check(player.serverLevel().getBlockState(TOP).isAir() && player.serverLevel().getBlockState(NEARBY).is(Blocks.DARK_OAK_PLANKS),
                    "The roof at Y=270 moves and the nearby structure remains untouched");
        });
        context.runOnClient(game->game.setScreen(null));
        awaitVisual(context,identity[0],expected[0]);
        var first=context.computeOnClient(game->captureMesh(identity[0],"first"));
        context.runOnClient(game->{
            game.setScreen(null);
            // Simulate loss of a complete initial client snapshot while the server still tracks this observer.
            CollectorShipRenderer.remove(identity[0]);
            check(first.stream().allMatch(VertexBuffer::isInvalid),"Unwatch closes every old layer on the render thread");
        });
        awaitVisual(context,identity[0],expected[0]);
        var watched=context.computeOnClient(game->captureMesh(identity[0],"rewatch"));
        check(watched.stream().noneMatch(first::contains),"Rewatch uploads distinct buffers");
        context.takeScreenshot("large-ship-y270");
        context.runOnClient(game->{
            var stats=CollectorShipRenderer.visualStats().stream().filter(s->s.id().equals(identity[0])).findFirst().orElseThrow();
            org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("Large hull: {} parts, {} vertices, {} ms cached mesh bake",
                    stats.parts(),stats.vertices(),stats.lastBakeMs());
        });
        boolean repeated="1".equals(System.getenv("MDK_SHIP_PROBE_CROSSOVER"));
        if(repeated)compareMeshVariants(context,identity[0]);
        if("1".equals(System.getenv("MDK_SHIP_PROBE_LIGHT"))){
            var beforeLight=repeated ? context.computeOnClient(game->captureMesh(identity[0],"before-light")) : watched;
            if(repeated)System.setProperty("mdkcosmetic.qa.meshVariant",System.getenv().getOrDefault("MDK_SHIP_PROBE_VARIANT","index"));
            verifyLightRefresh(context,world,identity[0],beforeLight);
            if(repeated)System.clearProperty("mdkcosmetic.qa.meshVariant");
        }
        if("1".equals(System.getenv("MDK_SHIP_PROBE_VBO")))verifyChestInteraction(context,world,identity[0]);
        context.runOnClient(game->CollectorShipRenderer.resetVisualStats());
        exerciseMovingDeck(context,world,identity[0]);
        var dockMeshes=context.computeOnClient(game->captureMesh(identity[0],"before-dock"));
        world.getServer().runOnServer(server->{
            var player=server.getPlayerList().getPlayers().getFirst();var level=player.serverLevel();
            var db=call(type("CollectorAirshipData"),"get",new Class<?>[]{MinecraftServer.class},server);
            var record=call(db,"get",new Class<?>[]{UUID.class},identity[0]);
            check(level.getBlockState(CHEST).isAir() && record!=null && ((java.util.Map<?,?>)call(record,"parts",new Class<?>[0])).size()==expected[0],"All removed source blocks have saved flight records");
            var pose=livePose(server,identity[0]);
            var dock=BlockPos.containing(pose.center());
            var pos=pose.toWorld(new Vec3(3,0,1));player.connection.teleport(pos.x,pos.y,pos.z,180,20);
            var relative=CONTROL.subtract(BASE);
            call(type("CollectorAirships"),"command",new Class<?>[]{ServerPlayer.class,CollectorShip.AirCommand.class},player,new CollectorShip.AirCommand(identity[0],relative,0));
            call(type("CollectorAirships"),"command",new Class<?>[]{ServerPlayer.class,CollectorShip.AirCommand.class},player,new CollectorShip.AirCommand(identity[0],relative,3));
            check(call(db,"get",new Class<?>[]{UUID.class},identity[0])==null && level.getBlockEntity(dock) instanceof CollectorMemoryCoreBlockEntity restored && restored.identity().equals(identity[0]),"Docking returns the original core at "+dock);
            check(level.getBlockEntity(dock.offset(CHEST.subtract(BASE))) instanceof ChestBlockEntity chest && chest.getItem(0).is(Items.EMERALD) && chest.getItem(0).getCount()==53,"Workshop inventory survives the full round trip");
            check(level.getBlockState(dock.offset(TOP.subtract(BASE))).is(Blocks.WHITE_WOOL)
                    && level.getBlockState(NEARBY).is(Blocks.DARK_OAK_PLANKS),"High roof docks with the ship and nearby blocks stay put");
            var docked=readHull(level,dock);
            check(hullCount(docked)==expected[0],"All "+expected[0]+" blocks docked");
        });
        context.waitFor(game->dockMeshes.stream().allMatch(VertexBuffer::isInvalid));
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_LARGE_SHIP_BUFFER_CLOSE unwatch={} dock={}",
                first.size(),dockMeshes.size());
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_LARGE_SHIP_OK blocks={} roofY270 launch paging rewatch render firstGear passengerWalk passengerJump inventory dock nearbyIntact",expected[0]);
    }

    private static List<VertexBuffer> captureMesh(UUID shipId,String phase) {
        var stat=visual(shipId);
        var ships=(java.util.Map<?,?>)field(CollectorShipRenderer.class,"SHIPS");
        var ship=ships.get(shipId);
        var layers=(java.util.Map<?,?>)field(ship,"meshes");
        var entities=(java.util.Map<?,?>)field(ship,"entityDraws");
        var chest=entities.get(CHEST.subtract(BASE));
        check(chest!=null && !(Boolean)field(chest,"skipEntity"),"The chest uses its detached renderer");
        var buffers=layers.values().stream().map(layer->(VertexBuffer)field(layer,"buffer")).toList();
        check(!buffers.isEmpty() && buffers.stream().noneMatch(VertexBuffer::isInvalid),"Current layer buffers are valid");
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info(
                "MDK_LARGE_SHIP_MESH phase={} blocks={} layers={} BER={} vertices={} bakes={} bakeMs={} maxDrawMs={}",
                phase,stat.parts(),stat.layers(),entities.size(),stat.vertices(),stat.meshBuilds(),stat.lastBakeMs(),stat.maxDrawMs());
        return buffers;
    }

    private static CollectorShipRenderer.VisualStats visual(UUID shipId) {
        return CollectorShipRenderer.visualStats().stream().filter(stat->stat.id().equals(shipId)).findFirst().orElseThrow();
    }

    private static void verifyLightRefresh(LegacyClientContext context,LegacyClientContext.World world,UUID id,List<VertexBuffer> before) {
        BlockPos target=CONTROL.subtract(BASE);
        var ship=context.computeOnClient(game->((java.util.Map<?,?>)field(CollectorShipRenderer.class,"SHIPS")).get(id));
        var view=field(ship,"view");
        var point=context.computeOnClient(game->(BlockPos)call(view,"worldPos",new Class<?>[]{BlockPos.class},target));
        int packed=context.computeOnClient(game->(int)call(view,"light",new Class<?>[]{BlockPos.class},target));
        var initial=context.computeOnClient(game->visual(id));
        world.getServer().runOnServer(server->{
            var level=server.getPlayerList().getPlayers().getFirst().serverLevel();
            check(level.getBlockState(point).isAir(),"Test light is placed in a real air cell outside the moved terrain");
            level.setBlockAndUpdate(point,Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL,15));
        });
        context.waitFor(game->(int)call(view,"light",new Class<?>[]{BlockPos.class},target)!=packed);
        context.waitFor(game->visual(id).meshBuilds()>initial.meshBuilds() && before.stream().allMatch(VertexBuffer::isInvalid));
        var lit=context.computeOnClient(game->captureMesh(id,"relit"));
        var changed=context.computeOnClient(game->visual(id));
        check(changed.vertices()==initial.vertices() && changed.layers()==initial.layers() && lit.stream().noneMatch(before::contains),
                "Changed lighting replaces buffers without dropping geometry or increasing draw calls");
        world.getServer().runOnServer(server->server.getPlayerList().getPlayers().getFirst().serverLevel().removeBlock(point,false));
        context.waitFor(game->(int)call(view,"light",new Class<?>[]{BlockPos.class},target)==packed);
        context.waitFor(game->visual(id).meshBuilds()>changed.meshBuilds() && lit.stream().allMatch(VertexBuffer::isInvalid));
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_LARGE_SHIP_RELIGHT_OK packedBefore={} at={} rebuilt={}",
                packed,point,changed.meshBuilds());
    }

    private static void compareMeshVariants(LegacyClientContext context,UUID id) {
        var initial=context.computeOnClient(game->visual(id));
        String candidate=System.getenv().getOrDefault("MDK_SHIP_PROBE_VARIANT","index");
        var order=List.of("base",candidate,"base",candidate,candidate,"base",candidate,"base","base",candidate);
        var log=org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test");
        if("1".equals(System.getenv("MDK_SHIP_PROBE_VBO")))context.runOnClient(game->compareVertexStores(game,id,candidate));
        for(int trial=0;trial<order.size();trial++){
            String variant=order.get(trial);
            int before=context.computeOnClient(game->visual(id).meshBuilds());
            context.runOnClient(game->{
                System.setProperty("mdkcosmetic.qa.meshVariant",variant);
                var ship=((java.util.Map<?,?>)field(CollectorShipRenderer.class,"SHIPS")).get(id);
                try{
                    var dirty=ship.getClass().getDeclaredField("meshDirty");
                    dirty.setAccessible(true);
                    dirty.setBoolean(ship,true);
                }catch(ReflectiveOperationException error){throw new AssertionError(error);}
            });
            context.waitFor(game->visual(id).meshBuilds()>before);
            var measured=context.computeOnClient(game->visual(id));
            check(measured.vertices()==initial.vertices() && measured.layers()==initial.layers(),
                    "A repeated bake keeps the exact set of render layers and geometry size");
            log.info("MDK_SHIP_MESH_CROSSOVER trial={} warm={} variant={} wallMs={}",
                    trial,trial<2,variant,measured.lastBakeMs());
        }
        System.clearProperty("mdkcosmetic.qa.meshVariant");
    }

    private static void verifyChestInteraction(LegacyClientContext context,LegacyClientContext.World world,UUID id){
        BlockPos relative=CHEST.subtract(BASE);
        world.getServer().runOnServer(server->{
            var player=server.getPlayerList().getPlayers().getFirst();
            var point=livePose(server,id).toWorld(new Vec3(relative.getX(),-.49,2.25));
            player.setDeltaMovement(Vec3.ZERO);
            player.connection.teleport(point.x,point.y,point.z,180,0);
        });
        context.waitFor(game->{
            var pose=CollectorShipRenderer.physicsPose(id);
            if(pose==null || game.screen!=null)return false;
            var eye=game.player.getEyePosition();
            var aim=pose.toWorld(Vec3.atLowerCornerOf(relative)).subtract(eye);
            game.player.setYRot((float)(Mth.atan2(-aim.x,aim.z)*Mth.RAD_TO_DEG));
            game.player.setXRot((float)(-Mth.atan2(aim.y,aim.horizontalDistance())*Mth.RAD_TO_DEG));
            var target=CollectorShipRenderer.pick(eye,eye.add(game.player.getLookAngle().scale(game.player.blockInteractionRange())));
            return target!=null && target.id().equals(id) && target.relative().equals(relative);
        });
        context.runOnClient(game->call(game,"startUseItem",new Class<?>[0]));
        context.waitFor(game->game.player.containerMenu instanceof ChestMenu chest
                && chest.getSlot(0).getItem().is(Items.EMERALD) && chest.getSlot(0).getItem().getCount()==53);
        context.runOnClient(game->game.player.closeContainer());
        context.waitFor(game->game.screen==null);
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_LARGE_SHIP_INTERACTION_OK native-ray chest=53");
    }

    private static void compareVertexStores(Minecraft game,UUID id,String candidate) {
        var ship=((java.util.Map<?,?>)field(CollectorShipRenderer.class,"SHIPS")).get(id);
        try{
            var rendering=CollectorShipRenderer.class.getDeclaredField("rendering");
            rendering.setAccessible(true);
            var previous=rendering.get(null);
            var dirty=ship.getClass().getDeclaredField("meshDirty");
            dirty.setAccessible(true);
            rendering.set(null,ship);
            try{
                // Keep the light queue and the current ship transform fixed for both builds in each pair.
                for(var order:List.of(List.of("base",candidate),List.of(candidate,"base"),List.of("base",candidate))){
                    List<VertexStore> reference=null;
                    for(String variant:order){
                        System.setProperty("mdkcosmetic.qa.meshVariant",variant);
                        dirty.setBoolean(ship,true);
                        call(ship,"refreshGeometry",new Class<?>[]{Minecraft.class},game);
                        var actual=vertexStores(id);
                        if(reference==null)reference=actual;
                        else {
                            check(actual.equals(reference),"Visible vertex or index data differs: "+actual+" expected "+reference);
                            org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info(
                                    "MDK_SHIP_MESH_VBO_OK pair={} layers={} uploadedBytes={} hashes={}",order,actual.size(),
                                    actual.stream().mapToLong(store->(long)store.bytes+store.indexBytes).sum(),actual);
                        }
                    }
                }
            }finally{
                rendering.set(null,previous);
                System.clearProperty("mdkcosmetic.qa.meshVariant");
            }
        }catch(ReflectiveOperationException error){throw new AssertionError(error);}
    }

    private record VertexStore(int bytes,int indexBytes,String sha256,String indexSha256){}

    private static List<VertexStore> vertexStores(UUID shipId) {
        var ships=(java.util.Map<?,?>)field(CollectorShipRenderer.class,"SHIPS");
        var layers=(java.util.Map<?,?>)field(ships.get(shipId),"meshes");
        var result=new ArrayList<VertexStore>(layers.size());
        int previous=GL11.glGetInteger(GL31.GL_COPY_READ_BUFFER);
        try{
            for(var layer:layers.values()){
                var gpu=(VertexBuffer)field(layer,"buffer");
                int index=(int)field(gpu,"indexBufferId");
                int indexBytes=0;
                String indexHash="";
                if(index>0){
                    GL15.glBindBuffer(GL31.GL_COPY_READ_BUFFER,index);
                    indexBytes=GL15.glGetBufferParameteri(GL31.GL_COPY_READ_BUFFER,GL15.GL_BUFFER_SIZE);
                    if(indexBytes>0)indexHash=storeDigest(indexBytes,null);
                }
                GL15.glBindBuffer(GL31.GL_COPY_READ_BUFFER,(int)field(gpu,"vertexBufferId"));
                int bytes=GL15.glGetBufferParameteri(GL31.GL_COPY_READ_BUFFER,GL15.GL_BUFFER_SIZE);
                check(bytes>0,"A cached layer has a native vertex store");
                result.add(new VertexStore(bytes,indexBytes,storeDigest(bytes,gpu.getFormat()),indexHash));
            }
        }finally{GL15.glBindBuffer(GL31.GL_COPY_READ_BUFFER,previous);}
        return List.copyOf(result);
    }

    private static String storeDigest(int bytes,VertexFormat format) {
        var staging=MemoryUtil.memAlloc(bytes);
        try{
            GL15.glGetBufferSubData(GL31.GL_COPY_READ_BUFFER,0,staging);
            var digest=MessageDigest.getInstance("SHA-256");
            if(format==null)digest.update(staging);
            else{
                byte[] vertex=new byte[format.getVertexSize()];
                boolean[] defined=new boolean[vertex.length];
                for(var element:format.getElements()){
                    int offset=format.getOffset(element);
                    java.util.Arrays.fill(defined,offset,offset+element.byteSize(),true);
                }
                check(bytes%vertex.length==0,"GPU data consists of complete vertices");
                while(staging.hasRemaining()){
                    staging.get(vertex);
                    for(int i=0;i<vertex.length;i++)if(!defined[i])vertex[i]=0;
                    digest.update(vertex);
                }
            }
            return HexFormat.of().formatHex(digest.digest());
        }catch(NoSuchAlgorithmException e){throw new AssertionError(e);}
        finally{MemoryUtil.memFree(staging);}
    }

    private static Object field(Object target,String name) {
        try{
            var type=target instanceof Class<?> klass?klass:target.getClass();
            var accessed=type.getDeclaredField(name);
            accessed.setAccessible(true);
            return accessed.get(target instanceof Class<?>?null:target);
        }catch(ReflectiveOperationException error){throw new AssertionError(error);}
    }
    private static void anchor(ServerLevel level,BlockPos at,boolean relay){
        var stack=new ItemStack(MysteryBlocks.whiteBlockItem());
        MysteryBlocks.configure(stack,5,relay);
        var block=((BlockItem)stack.getItem()).getBlock();
        level.setBlock(at,block.defaultBlockState(),2|16);
        block.setPlacedBy(level,at,block.defaultBlockState(),null,stack);
    }
    private static void awaitVisual(LegacyClientContext context,UUID id,int count){
        for(int n=0;n<12;n++){
            var stats=context.computeOnClient(game->CollectorShipRenderer.visualStats());
            if(stats.stream().anyMatch(s->s.id().equals(id)&&s.parts()==count&&s.frames()>0&&s.vertices()>0))return;
            if(n==0 || n==6)org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("Awaiting {} visible parts for {}, client currently {}",count,id,stats);
            context.waitTicks(8);
        }
        throw new AssertionError("Client hull missing or incomplete: "+context.computeOnClient(game->CollectorShipRenderer.visualStats()));
    }
    private static Object assembly(MinecraftServer server,UUID id){
        var db=call(type("CollectorAirshipData"),"get",new Class<?>[]{MinecraftServer.class},server);
        return call(db,"get",new Class<?>[]{UUID.class},id);
    }
    private static CollectorShipPose livePose(MinecraftServer server,UUID id){
        var flights=(java.util.Map<?,?>)call(type("CollectorAirships"),"flights",new Class<?>[]{MinecraftServer.class},server);
        try{
            var flight=flights.get(id);
            var field=flight.getClass().getDeclaredField("ship");field.setAccessible(true);
            return (CollectorShipPose)call(field.get(flight),"pose",new Class<?>[0]);
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void exerciseMovingDeck(LegacyClientContext context,LegacyClientContext.World world,UUID id){
        Vec3[] center={null},feet={null};
        world.getServer().runOnServer(server->{
            var player=server.getPlayerList().getPlayers().getFirst();
            var pose=livePose(server,id);
            center[0]=pose.center();
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.getAbilities().flying=false;player.onUpdateAbilities();
            var near=pose.toWorld(new Vec3(4,-.49,-.8));
            player.connection.teleport(near.x,near.y,near.z,0,0);
            call(type("CollectorAirships"),"use",new Class<?>[]{ServerPlayer.class,CollectorShip.AirUse.class},player,new CollectorShip.AirUse(id,HELM.subtract(BASE)));
            check(player.getVehicle() instanceof CollectorShipSeat,"Large hull helm allows actual steering");
            call(type("CollectorAirships"),"input",new Class<?>[]{ServerPlayer.class,CollectorShip.Input.class},player,new CollectorShip.Input(0,1,false));
            call(type("CollectorAirships"),"input",new Class<?>[]{ServerPlayer.class,CollectorShip.Input.class},player,new CollectorShip.Input(0,0,true));
            var at=pose.toWorld(new Vec3(12,-.489,4));
            player.connection.teleport(at.x,at.y,at.z,0,0);
        });
        // A heavy hull's first gear cruises at 0.0268 blocks/tick and eases into it over several seconds.
        context.waitTicks(65);
        world.getServer().runOnServer(server->feet[0]=livePose(server,id).toLocal(server.getPlayerList().getPlayers().getFirst().position()));
        context.runOnClient(game->game.options.keyUp.setDown(true));
        try{context.waitTicks(20);}finally{context.runOnClient(game->game.options.keyUp.setDown(false));}
        world.getServer().runOnServer(server->{
            var player=server.getPlayerList().getPlayers().getFirst();
            var pose=livePose(server,id);var walked=pose.toLocal(player.position());
            check(pose.center().distanceTo(center[0])>.5,"Heavy ship moves in first gear after dismount");
            check(walked.subtract(feet[0]).horizontalDistance()>1 && Math.abs(walked.y+.5)<.4,"Passenger walks on the moving heavy deck: "+feet[0]+" -> "+walked);
        });
        var jumpStart=context.computeOnClient(game->CollectorShipRenderer.physicsPose(id).toLocal(game.player.position()));
        context.runOnClient(game->game.options.keyJump.setDown(true));
        try{context.waitTicks(3);}finally{context.runOnClient(game->game.options.keyJump.setDown(false));}
        context.waitFor(game->CollectorShipRenderer.physicsPose(id).toLocal(game.player.position()).y>jumpStart.y+.75);
        context.waitFor(game->game.player.onGround() && Math.abs(CollectorShipRenderer.physicsPose(id).toLocal(game.player.position()).y-jumpStart.y)<.15);
        context.runOnClient(game->{
            var stats=CollectorShipRenderer.visualStats().stream().filter(s->s.id().equals(id)).findFirst().orElseThrow();
            org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_LARGE_SHIP_DRAW blocks={} frames={} bakes={} meanDrawMs={} maxDrawMs={}",
                    stats.parts(),stats.frames(),stats.meshBuilds(),stats.meanDrawMs(),stats.maxDrawMs());
        });
    }
    private static Object readHull(ServerLevel level,BlockPos center){
        return call(type("CollectorShipWorld"),"read",new Class<?>[]{ServerLevel.class,BlockPos.class},level,center);
    }
    private static int hullCount(Object hull){
        check(Boolean.TRUE.equals(call(hull,"ready",new Class<?>[0])),"A real dockable hull is required: "+call(hull,"error",new Class<?>[0]));
        return ((Set<?>)call(hull,"blocks",new Class<?>[0])).size();
    }
    private static Class<?> type(String name){
        try{return Class.forName("com.mdk.cosmetic."+name);}
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static Object call(Object target,String method,Class<?>[] signature,Object... args){
        try{
            var cls=target instanceof Class<?> clazz?clazz:target.getClass();
            var m=cls.getDeclaredMethod(method,signature);m.setAccessible(true);return m.invoke(target instanceof Class<?>?null:target,args);
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void check(boolean good,String message){if(!good)throw new AssertionError(message);}
}
