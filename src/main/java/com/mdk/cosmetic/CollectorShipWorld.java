package com.mdk.cosmetic;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;




final class CollectorShipWorld {

    private static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger(CollectorShipWorld.class);

    private static final ThreadLocal<Boolean> MOVING=ThreadLocal.withInitial(()->false);

    static final double MAX_CORE_HEIGHT=256.5;

    private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_MOVE_BY_PISTON|Block.UPDATE_SUPPRESS_DROPS;

    private static final Comparator<BlockPos> COLUMN_BOTTOM_UP=Comparator

            .comparingInt((BlockPos pos)->pos.getX()>>4).thenComparingInt(pos->pos.getZ()>>4)

            .thenComparingInt(BlockPos::getX).thenComparingInt(BlockPos::getZ).thenComparingInt(BlockPos::getY);

    record Hull(BlockPos core,Direction front,Set<BlockPos> blocks,Set<BlockPos> air,int cargo,int top,String error) {

        boolean ready(){return error.isEmpty();}

    }

    record Snapshot(BlockState state,CompoundTag data) {

        Snapshot {if(data!=null)data=data.copy();}

        @Override public CompoundTag data(){return data==null ? null : data.copy();}

    }

    record CollisionHull(List<AABB> volumes,List<AABB> solids) {}

    private CollectorShipWorld(){}

    static boolean moving(){return MOVING.get();}



    static Hull read(ServerLevel level,BlockPos core) {

        var center=CollectorMemoryStructure.soulCenter(core);

        var foundation=new LinkedHashSet<BlockPos>();

        var blocks=new LinkedHashSet<BlockPos>();

        var air=new HashSet<BlockPos>();

        if(!CollectorMemoryStructure.inspect(level,center).formed() || !level.getBlockState(center).is(MDKCosmetic.COLLECTOR_SOUL_STORAGE.get()))

            return invalid(core,"memory");

        Direction front=null;

        for(var dir:Direction.Plane.HORIZONTAL) {

            var link=level.getBlockState(center.relative(dir));

            if(link.is(MDKCosmetic.COLLECTOR_LINK.get()) && link.getValue(CollectorLinkBlock.FACING)==dir){front=dir;break;}

        }

        if(front==null)return invalid(core,"memory");

        for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++) {

            var floor=core.offset(x,-1,z);

            if(!level.hasChunkAt(floor))return invalid(core,"unloaded");

            if(Math.abs(x)==2 || Math.abs(z)==2)foundation.add(floor);

            else if(!level.getBlockState(floor).isAir())return invalid(core,"hollow");

            else air.add(floor);

        }

        for(var dir:Direction.Plane.HORIZONTAL) {

            for(int i=3;i<=5;i++)foundation.add(core.relative(dir,i).below());

        }

        for(var pos:foundation) {

            if(!level.hasChunkAt(pos))return invalid(core,"unloaded");

            if(!MysteryBlocks.isMystery(level.getBlockState(pos).getBlock()))return invalid(core,"foundation");

        }

        blocks.addAll(foundation);

        for(int x=-2;x<=2;x++)for(int y=-2;y<=2;y++)for(int z=-2;z<=2;z++) {

            var at=center.offset(x,y,z);

            if(!level.hasChunkAt(at))return invalid(core,"unloaded");

            var state=level.getBlockState(at);

            if(!state.isAir())blocks.add(at);

            else if(CollectorMemoryStructure.isOpenSpace(x,y,z))air.add(at);

        }

        int structural=blocks.size();

        var memory=(CollectorMemoryCoreBlockEntity)level.getBlockEntity(core);

        if(memory==null)return invalid(core,"memory");

        String cargoError=new CollectorShipGlue(level,memory,blocks).collect(foundation);

        if(!cargoError.isEmpty())return invalid(core,cargoError);

        CollectorSacrificialFrame.includeCompleteRings(level,blocks);

        CollectorEssenceTank.includeCompleteTanks(level,blocks);

        if(blocks.size()>CollectorGameSettings.shipMax(level))return invalid(core,"max_blocks");

        int top=blocks.stream().mapToInt(BlockPos::getY).max().orElse(core.getY());

        return new Hull(core,front,Set.copyOf(blocks),Set.copyOf(air),blocks.size()-structural,top,"");

    }



    /** A free-standing hull is rooted at its control console instead of a fixed foundation template. */

    static Hull readAttached(ServerLevel level,BlockPos station,java.util.function.Predicate<UUID> allowed) {

        var blocks=new LinkedHashSet<BlockPos>();

        String error=new CollectorShipGlue(level,null,blocks,allowed).collectAt(station);

        if(!error.isEmpty())return invalid(station,error);

        var wheels=blocks.stream().filter(at->level.getBlockState(at).is(CollectorShip.HELM_ITEM.get().getBlock()))

                .min(Comparator.comparingDouble(station::distSqr));

        if(wheels.isEmpty())return invalid(station,"helm_missing");

        Direction front=level.getBlockState(wheels.get()).getValue(HorizontalDirectionalBlock.FACING).getOpposite();

        var cores=blocks.stream().filter(at->level.getBlockState(at).is(MDKCosmetic.COLLECTOR_MEMORY_CORE.get())).toList();

        if(cores.size()>1)return invalid(station,"multiple_cores");

        BlockPos pivot=cores.isEmpty() ? station : cores.getFirst();

        if(cores.isEmpty() && blocks.stream().filter(at->level.getBlockState(at).is(CollectorShip.CONTROL_ITEM.get().getBlock())).count()>1)

            return invalid(station,"multiple_consoles");

        var air=new HashSet<BlockPos>();

        if(!cores.isEmpty()) {

            var center=CollectorMemoryStructure.soulCenter(pivot);

            if(!CollectorMemoryStructure.inspect(level,center).formed())return invalid(station,"memory");

            for(var direction:Direction.Plane.HORIZONTAL) {

                var link=level.getBlockState(center.relative(direction));

                if(link.is(MDKCosmetic.COLLECTOR_LINK.get()) && link.getValue(CollectorLinkBlock.FACING)==direction)front=direction;

            }

            // A glued core always takes its complete, formed storage chamber with it.

            for(int x=-2;x<=2;x++)for(int y=-2;y<=2;y++)for(int z=-2;z<=2;z++){

                var at=center.offset(x,y,z);

                if(!level.hasChunkAt(at))return invalid(station,"unloaded");

                if(!level.getBlockState(at).isAir())blocks.add(at);

                else if(CollectorMemoryStructure.isOpenSpace(x,y,z))air.add(at);

            }

        }

        CollectorSacrificialFrame.includeCompleteRings(level,blocks);

        CollectorEssenceTank.includeCompleteTanks(level,blocks);

        if(blocks.size()>CollectorGameSettings.shipMax(level))return invalid(station,"max_blocks");

        int top=blocks.stream().mapToInt(BlockPos::getY).max().orElse(pivot.getY());

        return new Hull(pivot,front,Set.copyOf(blocks),Set.copyOf(air),blocks.size(),top,"");

    }



    private static Hull invalid(BlockPos pos,String error){return new Hull(pos,Direction.NORTH,Set.of(),Set.of(),0,pos.getY(),error);}



    static BlockPos partner(BlockPos pos,BlockState state) {

        if(state.hasProperty(DoorBlock.HALF))return state.getValue(DoorBlock.HALF)==DoubleBlockHalf.LOWER ? pos.above() : pos.below();

        if(state.getBlock() instanceof BedBlock)return pos.relative(state.getValue(BedBlock.PART)==BedPart.FOOT ?

                state.getValue(BedBlock.FACING) : state.getValue(BedBlock.FACING).getOpposite());

        if(state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE)!=ChestType.SINGLE)

            return pos.relative(ChestBlock.getConnectedDirection(state));

        return null;

    }



    static Map<BlockPos,Snapshot> capture(ServerLevel level,Hull hull,ServerPlayer pilot) {

        if(!hull.ready() || hull.blocks().isEmpty())return null;

        for(var pos:hull.blocks()) {

            if(!level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos) || level.getBlockState(pos).isAir()

                    || !level.getWorldBorder().isWithinBounds(pos) || pilot!=null && !pilot.mayInteract(level,pos))return null;

        }

        for(var pos:hull.air())

            if(!level.hasChunkAt(pos) || !level.getBlockState(pos).isAir())return null;



        var snapshot=new LinkedHashMap<BlockPos,Snapshot>();

        try {

            var access=level.registryAccess();

            for(var pos:hull.blocks()) {

                var entity=level.getBlockEntity(pos);

                snapshot.put(pos,new Snapshot(level.getBlockState(pos),

                        entity==null ? null : entity.saveWithFullMetadata(access)));

            }

        } catch(RuntimeException failure) {

            LOG.error("Could not capture Collector hull at {}",hull.core(),failure);

            return null;

        }



        return snapshot;

    }



    static Map<BlockPos,Snapshot> detach(ServerLevel level,Hull hull,ServerPlayer pilot) {

        var snapshot=capture(level,hull,pilot);

        return snapshot!=null && commitDetach(level,hull,snapshot) ? snapshot : null;

    }



    static boolean commitDetach(ServerLevel level,Hull hull,Map<BlockPos,Snapshot> snapshot) {

        MOVING.set(true);

        try {

            for(var pos:hull.blocks())

                if(level.getBlockEntity(pos) instanceof CollectorMemoryCoreBlockEntity core)

                    CollectorMemoryAutomation.invalidate(core);

            clear(level,hull.blocks());

            if(snapshot.get(hull.core()).state().is(MDKCosmetic.COLLECTOR_MEMORY_CORE.get()))

                CollectorStressData.forLevel(level).clearAfterExplosion(CollectorMemoryStructure.soulCenter(hull.core()));

            return true;

        } catch(RuntimeException failure) {

            LOG.error("Could not detach Collector hull at {}, restoring source blocks",hull.core(),failure);

            // If restoration itself throws, the caller must keep the staged workshop intact.

            put(level,snapshot);

            return false;

        } finally {MOVING.remove();}

    }



    static boolean restore(ServerLevel level,Map<BlockPos,Snapshot> parts,Set<BlockPos> reservedAir,

                           BlockPos sourceCore,BlockPos targetCore,Rotation rotation,ServerPlayer pilot) {

        return restore(level,parts,reservedAir,sourceCore,targetCore,rotation,pilot,level.dimension());

    }



    static boolean restore(ServerLevel level,Map<BlockPos,Snapshot> parts,Set<BlockPos> reservedAir,

                           BlockPos sourceCore,BlockPos targetCore,Rotation rotation,ServerPlayer pilot,

                           net.minecraft.resources.ResourceKey<Level> sourceDimension) {

        if(parts.isEmpty())return false;

        BlockPos step=targetCore.subtract(sourceCore);

        var destinations=new LinkedHashMap<BlockPos,BlockPos>();

        for(var old:parts.keySet()) {

            var pos=transform(old,sourceCore,step,rotation);

            if(!available(level,pos) || pilot!=null && !pilot.mayInteract(level,pos))return false;

            destinations.put(old,pos);

        }

        for(var old:reservedAir)if(!available(level,transform(old,sourceCore,step,rotation)))return false;



        var target=new LinkedHashMap<BlockPos,Snapshot>();

        try {

            for(var entry:parts.entrySet()) {

                var part=entry.getValue();

                var pos=destinations.get(entry.getKey());

                target.put(pos,new Snapshot(part.state().rotate(rotation),movedData(part.data,pos,destinations,

                        sourceDimension,level.dimension())));

            }

        } catch(RuntimeException failure) {

            LOG.error("Could not prepare Collector hull for placement at {}",targetCore,failure);

            return false;

        }



        var installed=new LinkedHashSet<BlockPos>();

        MOVING.set(true);

        try {

            put(level,target,installed);

        } catch(RuntimeException failure) {

            LOG.error("Could not restore Collector hull at {}",targetCore,failure);

            try {clear(level,installed);}

            catch(RuntimeException rollback) {LOG.error("Could not remove partially restored Collector hull",rollback);}

            return false;

        } finally {MOVING.remove();}



        var sourceSoul=CollectorMemoryStructure.soulCenter(sourceCore);

        var targetSoul=CollectorMemoryStructure.soulCenter(targetCore);

        var soul=parts.get(sourceSoul);

        if(soul!=null && soul.data!=null && soul.data.contains("CollectorStress")) {

            var stress=CollectorStressData.forLevel(level);

            stress.store(targetSoul,soul.data.getIntOr("CollectorStress", 0),soul.data.getBooleanOr("CollectorEverActivated", false));

        }

        return true;

    }



    /** Bounds occupied by transformed block volumes. The lattice is centered on the source core. */

    static AABB bounds(Map<BlockPos,Snapshot> parts,BlockPos sourceCore,CollectorShipPose pose) {

        return bounds(collisionHull(parts,Set.of(),sourceCore),pose);

    }



    static CollisionHull collisionHull(Map<BlockPos,Snapshot> parts,Set<BlockPos> reservedAir,BlockPos sourceCore) {

        var cells=new HashSet<BlockPos>();

        for(var pos:parts.keySet())cells.add(pos.subtract(sourceCore));

        var solids=mergeCells(cells);

        for(var pos:reservedAir)cells.add(pos.subtract(sourceCore));

        return new CollisionHull(reservedAir.isEmpty() ? solids : mergeCells(cells),solids);

    }



    /** Merge only completely occupied rectangles, preserving the exact union of lattice cells. */

    static List<AABB> mergeCells(Set<BlockPos> cells) {

        var remaining=new HashSet<>(cells);

        var ordered=new ArrayList<>(cells);

        ordered.sort(Comparator.<BlockPos>comparingInt(BlockPos::getY).thenComparingInt(BlockPos::getZ).thenComparingInt(BlockPos::getX));

        var boxes=new ArrayList<AABB>();

        for(var start:ordered) {

            if(!remaining.contains(start))continue;

            int x=start.getX(),y=start.getY(),z=start.getZ();

            int endX=x,endY=y,endZ=z;

            while(remaining.contains(new BlockPos(endX+1,y,z)))endX++;

            while(fullSlice(remaining,x,endX,y,y,endZ+1,endZ+1))endZ++;

            while(fullSlice(remaining,x,endX,endY+1,endY+1,z,endZ))endY++;

            for(var pos:BlockPos.betweenClosed(x,y,z,endX,endY,endZ))remaining.remove(pos);

            boxes.add(new AABB(x-.5,y-.5,z-.5,endX+.5,endY+.5,endZ+.5));

        }

        return List.copyOf(boxes);

    }



    private static boolean fullSlice(Set<BlockPos> cells,int minX,int maxX,int minY,int maxY,int minZ,int maxZ) {

        for(var pos:BlockPos.betweenClosed(minX,minY,minZ,maxX,maxY,maxZ))

            if(!cells.contains(pos))return false;

        return true;

    }



    static AABB bounds(CollisionHull hull,CollectorShipPose pose) {

        var rotation=new CollisionPose(pose);

        AABB bounds=null;

        for(var volume:hull.solids()) {

            var cell=rotation.bounds(volume);

            bounds=bounds==null ? cell : bounds.minmax(cell);

        }

        return bounds==null ? new AABB(pose.center(),pose.center()) : bounds;

    }



    static boolean canOccupy(ServerLevel level,Map<BlockPos,Snapshot> parts,Set<BlockPos> reservedAir,

                             BlockPos sourceCore,CollectorShipPose pose) {

        return canOccupy(level,collisionHull(parts,reservedAir,sourceCore),pose);

    }



    static boolean canOccupy(ServerLevel level,CollisionHull hull,CollectorShipPose pose) {

        if(hull.volumes().isEmpty())return false;

        var rotation=new CollisionPose(pose);

        for(var volume:hull.volumes())if(!fits(level,rotation,volume))return false;

        return true;

    }



    private static boolean fits(ServerLevel level,CollisionPose rotation,AABB volume) {

        var broad=rotation.bounds(volume);

        var border=level.getWorldBorder();

        double epsilon=CollisionPose.EPSILON;

        if(broad.minY<level.getMinY()-epsilon || broad.maxY>level.getMaxY()+epsilon

                || broad.minX<border.getMinX()-epsilon || broad.maxX>border.getMaxX()+epsilon

                || broad.minZ<border.getMinZ()-epsilon || broad.maxZ>border.getMaxZ()+epsilon)return false;

        var interior=broad.deflate(epsilon);

        int minX=net.minecraft.util.Mth.floor(interior.minX),maxX=net.minecraft.util.Mth.floor(interior.maxX);

        int minZ=net.minecraft.util.Mth.floor(interior.minZ),maxZ=net.minecraft.util.Mth.floor(interior.maxZ);

        for(int x=minX>>4;x<=(maxX>>4);x++)for(int z=minZ>>4;z<=(maxZ>>4);z++)

            if(!level.hasChunk(x,z))return false;

        // Open sky is common for a large deck. Include the same neighboring cells as

        // BlockCollisions, since fences and other shapes can extend outside their cells.

        if((maxX-minX>=8 || maxZ-minZ>=8 || interior.getYsize()>=8)

                && emptySections(level,interior))return true;

        var collisions=new net.minecraft.world.level.BlockCollisions<>(level,(net.minecraft.world.entity.Entity) null,interior,false,(pos,shape)->shape);

        while(collisions.hasNext()){

            var shape=collisions.next();

            for(var obstacle:shape.toAabbs())

                if(rotation.overlaps(volume,obstacle))return false;

        }

        return true;

    }



    private static boolean emptySections(ServerLevel level,AABB area) {

        var padded=area.inflate(CollisionPose.EPSILON);

        int minX=net.minecraft.util.Mth.floor(padded.minX)-1,maxX=net.minecraft.util.Mth.floor(padded.maxX)+1;

        int minZ=net.minecraft.util.Mth.floor(padded.minZ)-1,maxZ=net.minecraft.util.Mth.floor(padded.maxZ)+1;

        int low=Math.max(level.getMinY(),net.minecraft.util.Mth.floor(padded.minY)-1);

        int high=Math.min(level.getMaxY()-1,net.minecraft.util.Mth.floor(padded.maxY)+1);

        int bottom=level.getSectionIndex(low),top=level.getSectionIndex(high);

        for(int x=minX>>4;x<=(maxX>>4);x++)for(int z=minZ>>4;z<=(maxZ>>4);z++) {

            var chunk=level.getChunkSource().getChunkNow(x,z);

            if(chunk==null)return false;

            for(int i=bottom;i<=top;i++)if(!chunk.getSection(i).hasOnlyAir())return false;

        }

        return true;

    }



    /** Separating axes for rotated rectangular hull volumes against Minecraft's world collision boxes. */

    private static final class CollisionPose {

        static final double EPSILON=1.0E-7;

        private static final List<Vec3> WORLD_AXES=List.of(new Vec3(1,0,0),new Vec3(0,1,0),new Vec3(0,0,1));

        private record Axis(Vec3 direction,double x,double y,double z) {

            double radius(AABB box) {return (x*box.getXsize()+y*box.getYsize()+z*box.getZsize())*.5;}

        }

        private final List<Axis> axes=new ArrayList<>(15);

        private final Vec3 center,right,up,forward;



        CollisionPose(CollectorShipPose pose) {

            center=pose.center();

            right=pose.toWorld(WORLD_AXES.get(0)).subtract(center).normalize();

            up=pose.toWorld(WORLD_AXES.get(1)).subtract(center).normalize();

            forward=pose.toWorld(WORLD_AXES.get(2)).subtract(center).normalize();

            var local=List.of(right,up,forward);

            for(var axis:WORLD_AXES)add(axis,local);

            for(var axis:local)add(axis,local);

            for(var global:WORLD_AXES)for(var axis:local)add(global.cross(axis),local);

        }



        private void add(Vec3 direction,List<Vec3> local) {

            double length=direction.length();

            if(length<=EPSILON)return;

            Vec3 axis=direction.scale(1/length);

            axes.add(new Axis(axis,Math.abs(local.get(0).dot(axis)),Math.abs(local.get(1).dot(axis)),

                    Math.abs(local.get(2).dot(axis))));

        }



        Vec3 cellCenter(AABB box) {

            var local=box.getCenter();

            double x=local.x,y=local.y,z=local.z;

            return center.add(right.x*x+up.x*y+forward.x*z,right.y*x+up.y*y+forward.y*z,right.z*x+up.z*y+forward.z*z);

        }



        AABB bounds(AABB box) {

            var center=cellCenter(box);

            double halfX=axes.get(0).radius(box),halfY=axes.get(1).radius(box),halfZ=axes.get(2).radius(box);

            return new AABB(center.x-halfX,center.y-halfY,center.z-halfZ,

                    center.x+halfX,center.y+halfY,center.z+halfZ);

        }



        boolean overlaps(AABB volume,AABB obstacle) {

            Vec3 center=cellCenter(volume);

            Vec3 separation=obstacle.getCenter().subtract(center);

            for(var axis:axes) {

                var direction=axis.direction();

                double radius=(Math.abs(direction.x)*obstacle.getXsize()+Math.abs(direction.y)*obstacle.getYsize()

                        +Math.abs(direction.z)*obstacle.getZsize())*.5;

                if(Math.abs(separation.dot(direction))>=axis.radius(volume)+radius-EPSILON)return false;

            }

            return true;

        }

    }



    private static boolean available(ServerLevel level,BlockPos pos) {

        return !level.isOutsideBuildHeight(pos) && level.hasChunkAt(pos)

                && level.getWorldBorder().isWithinBounds(pos) && level.getBlockState(pos).isAir();

    }



    static BlockPos transform(BlockPos p,BlockPos core,BlockPos step,Rotation rotation) {

        return p.subtract(core).rotate(rotation).offset(core).offset(step);

    }



    static CompoundTag movedData(CompoundTag old,BlockPos to,Map<BlockPos,BlockPos> moves,

            net.minecraft.resources.ResourceKey<Level> sourceDimension,net.minecraft.resources.ResourceKey<Level> destinationDimension) {

        if(old==null)return null;

        var tag=old.copy();

        tag.putInt("x",to.getX());tag.putInt("y",to.getY());tag.putInt("z",to.getZ());

        var links=tag.getCompoundOrEmpty("Page").getCompoundOrEmpty("Sources");

        for(var key:links.keySet()) {

            var source=links.getCompoundOrEmpty(key);

            moveLink(source,moves,sourceDimension,destinationDimension);

        }

        if(tag.getStringOr("id", "").startsWith("create:") && tag.contains("Speed")){

            var source=tag.read("Source", BlockPos.CODEC);

            var network=tag.getCompoundOrEmpty("Network");

            BlockPos generator=(network.get("Id") instanceof net.minecraft.nbt.LongTag) ? moves.get(BlockPos.of(network.getLongOr("Id", 0L))) : null;

            if(source.isPresent() && !moves.containsKey(source.get()) || (network.get("Id") instanceof net.minecraft.nbt.LongTag) && generator==null){

                // A shaft bolted to a dockside power source disconnects when the ship leaves.

                tag.remove("Source");tag.remove("Network");tag.putFloat("Speed",0);

            }else{

                source.ifPresent(p->tag.store("Source",BlockPos.CODEC,moves.get(p)));

                if(generator!=null)network.putLong("Id",generator.asLong());

            }

        }

        rebase(tag,"CorePos",moves);

        moveLink(tag.getCompoundOrEmpty("Memory"),moves,sourceDimension,destinationDimension);

        moveLink(tag.getCompoundOrEmpty("SacrificialLink"),moves,sourceDimension,destinationDimension);

        moveLink(tag.getCompoundOrEmpty("EngineLink"),moves,sourceDimension,destinationDimension);

        var transfer=tag.getCompoundOrEmpty("Transfer").getCompoundOrEmpty("Link");

        if(transfer.getStringOr("Dimension", "").equals(sourceDimension.identifier().toString())) {

            moveLink(transfer,moves,sourceDimension,destinationDimension);

            rebase(transfer,"Core",moves);

        }

        return tag;

    }



    private static void moveLink(CompoundTag tag,Map<BlockPos,BlockPos> moves,

            net.minecraft.resources.ResourceKey<Level> source,net.minecraft.resources.ResourceKey<Level> destination) {

        if(!tag.getStringOr("Dimension", "").equals(source.identifier().toString()) || !(tag.get("Pos") instanceof net.minecraft.nbt.LongTag))return;

        if(moves.containsKey(BlockPos.of(tag.getLongOr("Pos", 0L)))){

            rebase(tag,"Pos",moves);

            tag.putString("Dimension",destination.identifier().toString());

        }

    }



    static boolean removeAssembly(ServerLevel level,Collection<BlockPos> positions) {

        MOVING.set(true);

        try {

            clear(level,positions);

            return true;

        } catch(RuntimeException failure) {

            LOG.error("Could not remove backed Collector hull",failure);

            return false;

        } finally { MOVING.remove(); }

    }



    private static void rebase(CompoundTag nbt,String key,Map<BlockPos,BlockPos> moves) {

        if(!(nbt.get(key) instanceof net.minecraft.nbt.LongTag))return;

        var to=moves.get(BlockPos.of(nbt.getLongOr(key, 0L)));

        if(to!=null)nbt.putLong(key,to.asLong());

    }



    private static void clear(ServerLevel level,Collection<BlockPos> positions) {

        clear(level,positions,false);

    }



    private static void clear(ServerLevel level,Collection<BlockPos> positions,boolean retiringWorkshop) {

        if(retiringWorkshop){

            // This isolated plot has no remaining customers. Avoid empty BE removal callbacks

            // and empty its columns from the bottom before lowering their heightmaps.

            var ordered=new ArrayList<>(positions);

            ordered.sort(COLUMN_BOTTOM_UP);

            positions=ordered;

        }

        for(var p:positions)if(!retiringWorkshop || level.getBlockEntity(p)!=null)level.removeBlockEntity(p);

        for(var p:positions)if(!level.getBlockState(p).isAir() && !level.setBlock(p,Blocks.AIR.defaultBlockState(),FLAGS))

            throw new IllegalStateException("Cannot clear block "+p);

    }



    static boolean removeRetiredWorkshop(ServerLevel level,Collection<BlockPos> positions) {

        MOVING.set(true);

        try {

            clear(level,positions,true);

            return true;

        } catch(RuntimeException failure) {

            LOG.error("Could not clear the retired Collector workshop",failure);

            return false;

        } finally { MOVING.remove(); }

    }



    private static void put(ServerLevel level,Map<BlockPos,Snapshot> blocks) {

        put(level,blocks,null);

    }



    private static void put(ServerLevel level,Map<BlockPos,Snapshot> blocks,Set<BlockPos> installed) {

        for(var entry:blocks.entrySet()) {

            var p=entry.getKey();var snapshot=entry.getValue();

            if(installed!=null)installed.add(p);

            if(!level.setBlock(p,snapshot.state,FLAGS) && !level.getBlockState(p).equals(snapshot.state))

                throw new IllegalStateException("Cannot set block "+p);

        }

        for(var entry:blocks.entrySet()) {

            var p=entry.getKey();var snapshot=entry.getValue();

            if(snapshot.data==null)continue;

            var entity=BlockEntity.loadStatic(p,snapshot.state,snapshot.data(),level.registryAccess());

            if(entity==null)throw new IllegalStateException("Cannot load block entity "+p);

            level.removeBlockEntity(p);

            level.setBlockEntity(entity);

            entity.setChanged();

            level.sendBlockUpdated(p,snapshot.state,snapshot.state,Block.UPDATE_CLIENTS);

        }

    }

}



