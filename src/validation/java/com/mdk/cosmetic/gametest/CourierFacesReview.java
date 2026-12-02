package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.slf4j.LoggerFactory;

import java.util.List;

/** Two barrels with a port on every side. Each port has its own resource so a crossed face cannot pass. */
public final class CourierFacesReview {
    private static final BlockPos CORE_CENTER=new BlockPos(24,216,16);
    private static final BlockPos IMPORT=new BlockPos(22,219,24), EXPORT=IMPORT.east(3);
    private static final List<Item> IN=List.of(Items.COAL,Items.IRON_INGOT,Items.GOLD_INGOT,Items.QUARTZ,Items.REDSTONE,Items.DIAMOND);
    private static final List<Item> OUT=List.of(Items.EMERALD,Items.FLINT,Items.COPPER_INGOT,Items.AMETHYST_SHARD,Items.LAPIS_LAZULI,Items.CLAY_BALL);

    public static void run(LegacyClientContext context, LegacyClientContext.Server server) {
        String name=context.computeOnClient(mc->mc.player.getScoreboardName());
        server.runOnServer(mc->{
            var player=mc.getPlayerList().getPlayerByName(name);
            var level=player.serverLevel();
            player.setGameMode(GameType.CREATIVE);
            player.getAbilities().flying=true;
            player.onUpdateAbilities();
            player.connection.teleport(23.5,221,18,0,12);
            level.setDayTime(6000);
            MachineGameTests.build(level,CORE_CENTER,true);
            for(var support:List.of(IMPORT,EXPORT))level.setBlockAndUpdate(support,Blocks.BARREL.defaultBlockState());
        });
        context.waitTicks(30);
        server.runOnServer(mc->{
            var player=mc.getPlayerList().getPlayerByName(name);
            var level=player.serverLevel();
            var core=(CollectorMemoryCoreBlockEntity)level.getBlockEntity(CORE_CENTER.below(2));
            core.resonance().updatePower();
            require(core.automationReady(),"The fixture must use a powered collector memory");
            var source=(BarrelBlockEntity)level.getBlockEntity(IMPORT);
            for(var outward:Direction.values()){
                int index=outward.ordinal();
                source.setItem(index,new ItemStack(IN.get(index),index+1));
                core.deposit(new ItemStack(OUT.get(index),index+1));
                for(boolean importing:new boolean[]{true,false}){
                    var support=importing?IMPORT:EXPORT;
                    var block=importing?CollectorAutomationRegistry.IMPORT.get():CollectorAutomationRegistry.EXPORT.get();
                    var stack=new ItemStack(block);
                    player.setItemInHand(InteractionHand.MAIN_HAND,stack);
                    var normal=Vec3.atLowerCornerOf(outward.getNormal());
                    var hit=new BlockHitResult(Vec3.atCenterOf(support).add(normal.scale(.5)),outward,support,false);
                    require(stack.useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,hit)).consumesAction(),"Actual placement on "+outward);
                    var pos=support.relative(outward);
                    var state=level.getBlockState(pos);
                    require(state.is(block)&&state.getValue(CollectorTransferBlock.FACING)==outward.getOpposite(),"Saved facing points into support "+outward);
                    var port=(CollectorTransferBlockEntity)level.getBlockEntity(pos);
                    port.link.bind(core);
                    port.filter(0,new ItemStack((importing?IN:OUT).get(index)));
                    checkIntersections(pos,support,outward,state.getShape(level,pos));
                    checkIntersections(pos,support,outward,state.getCollisionShape(level,pos));
                }
            }
        });
        context.waitTicks(14);
        server.runOnServer(mc->{
            var level=mc.getPlayerList().getPlayerByName(name).serverLevel();
            var core=(CollectorMemoryCoreBlockEntity)level.getBlockEntity(CORE_CENTER.below(2));
            var source=(BarrelBlockEntity)level.getBlockEntity(IMPORT);
            var target=(BarrelBlockEntity)level.getBlockEntity(EXPORT);
            for(var face:Direction.values()){
                int i=face.ordinal();
                require(source.getItem(i).isEmpty()&&core.consumeStored(IN.get(i),i+1),"Imported from "+face);
                require(target.countItem(OUT.get(i))==i+1,"Exported to "+face);
                for(var support:List.of(IMPORT,EXPORT)){
                    var port=(CollectorTransferBlockEntity)level.getBlockEntity(support.relative(face));
                    require(port.moved()==i+1,"Correct port carried its own item on "+face);
                }
            }
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_COURIER_TRANSFER_OK 12 real placements, 12 filtered transfers, both outline and collision on 6 faces");
        });
        context.waitFor(mc->mc.level!=null && mc.level.getBlockState(EXPORT.below()).is(CollectorAutomationRegistry.EXPORT.get()));
        context.runOnClient(CourierFacesReview::verifyModels);
        boolean previousHud=context.computeOnClient(mc->mc.options.hideGui);
        int previousFov=context.computeOnClient(mc->mc.options.fov().get());
        var previousClouds=context.computeOnClient(mc->mc.options.cloudStatus().get());
        context.runOnClient(mc->{
            mc.options.hideGui=true;
            mc.options.fov().set(45);
            mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
            mc.getToasts().clear();
        });
        try{
            capture(context,server,name,222.1f,59,"courier-top");
            capture(context,server,name,213.7f,-59,"courier-underside");
        }finally{
            context.runOnClient(mc->{
                mc.options.hideGui=previousHud;
                mc.options.fov().set(previousFov);
                mc.options.cloudStatus().set(previousClouds);
            });
        }
    }

    private static void checkIntersections(BlockPos pos,BlockPos support,Direction outward,VoxelShape shape){
        var normal=Vec3.atLowerCornerOf(outward.getNormal());
        var tangent=outward.getAxis()==Direction.Axis.X?new Vec3(0,0,1):new Vec3(1,0,0);
        for(double offset:new double[]{0,4.5/16,5.5/16}){
            var surface=Vec3.atCenterOf(support).add(normal.scale(.5)).add(tangent.scale(offset));
            var hit=shape.clip(surface.add(normal.scale(1.2)),surface,pos);
            if(offset>5.0/16){
                require(hit==null,"Clear space outside the plate at "+outward);
            }else{
                var expected=surface.add(normal.scale((offset==0?4:3)/16.0));
                require(hit!=null && hit.getDirection()==outward && hit.getLocation().distanceTo(expected)<1.e-6,
                        "Ray and collision meet the actual casing or projecting face at "+pos+" facing "+outward);
            }
        }
    }

    /** Also callable independently on the second client, using real baked assets for every old save state. */
    public static void verifyModels(Minecraft mc){
        for(var block:List.of(CollectorAutomationRegistry.IMPORT.get(),CollectorAutomationRegistry.EXPORT.get())){
            for(var facing:Direction.values()){
                for(boolean lit:new boolean[]{false,true}){
                    // The same palette entry is on disk in pre-fix worlds and stored ship snapshots.
                    var entry=new CompoundTag();
                    entry.putString("Name",BuiltInRegistries.BLOCK.getKey(block).toString());
                    var props=new CompoundTag();
                    props.putString("facing",facing.getSerializedName());
                    props.putString("lit",String.valueOf(lit));
                    entry.put("Properties",props);
                    var state=NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(),entry);
                    require(state.is(block) && state.getValue(CollectorTransferBlock.FACING)==facing,"Saved state loaded from old palette");
                    require(state.getLightEmission(mc.level,BlockPos.ZERO)==(lit?4:0),"Activity changes the emitted light level");
                    var model=mc.getBlockRenderer().getBlockModel(state);
                    var quads=model.getQuads(state,null,RandomSource.create(1),ModelData.EMPTY,null);
                    String expected="block/bus_"+(block.importer?"import":"export")+(lit?"_active":"");
                    var plate=quads.stream().filter(q->q.getSprite().contents().name().getPath().equals(expected)).toList();
                    require(plate.size()==1 && plate.getFirst().getDirection()==facing.getOpposite(),"Outward indicator "+state+" uses its own "+expected);
                    int[] vertices=plate.getFirst().getVertices();
                    var normal=Vec3.atLowerCornerOf(facing.getNormal());
                    for(int i=0;i<4;i++){
                        int at=i*(vertices.length/4);
                        var vertex=new Vec3(Float.intBitsToFloat(vertices[at]),Float.intBitsToFloat(vertices[at+1]),Float.intBitsToFloat(vertices[at+2]));
                        double projection=vertex.subtract(.5,.5,.5).dot(normal);
                        require(Math.abs(projection-.25)<1.e-5,"Visible front panel must coincide with the collision surface on "+state);
                    }
                }
            }
        }
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_COURIER_BAKED_OK all 24 vanilla baked models: indicator texture, plane and normal");
    }
    private static void capture(LegacyClientContext c,LegacyClientContext.Server server,String playerName,double eyeBase,float pitch,String title){
        server.runOnServer(mc->mc.getPlayerList().getPlayerByName(playerName).connection.teleport(24,eyeBase,22,0,pitch));
        c.waitTicks(14);
        c.takeScreenshot(title);
    }
    private static void require(boolean passed,String message){if(!passed)throw new AssertionError(message);}
}
