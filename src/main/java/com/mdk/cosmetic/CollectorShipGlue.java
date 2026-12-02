package com.mdk.cosmetic;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;




/** An inspection-scoped index. Moving ships never rediscover their attachment graph. */

final class CollectorShipGlue {

    private record Anchor(BlockPos pos,int radius,boolean relay) {}

    private final ServerLevel level;

    private final CollectorMemoryCoreBlockEntity memory;

    private final Predicate<UUID> owner;

    private final Set<BlockPos> hull;

    private final Set<BlockPos> liquids=new HashSet<>();

    private final int limit;

    private final LongOpenHashSet chunks=new LongOpenHashSet();

    private final Long2ObjectOpenHashMap<Set<Anchor>> unseen=new Long2ObjectOpenHashMap<>();

    private final Long2ObjectOpenHashMap<BitSet> checkedCargo=new Long2ObjectOpenHashMap<>();

    private final ArrayDeque<Anchor> pending=new ArrayDeque<>();

    private final Map<BlockPos,CollectorShipGlueRegion> regions=new HashMap<>();



    CollectorShipGlue(ServerLevel level,CollectorMemoryCoreBlockEntity memory,Set<BlockPos> hull) {

        this(level,memory,hull,memory==null ? id->true : memory.access()::permitsId);

    }



    CollectorShipGlue(ServerLevel level,CollectorMemoryCoreBlockEntity memory,Set<BlockPos> hull,Predicate<UUID> owner) {

        this.level=level;

        this.memory=memory;

        this.owner=owner;

        this.hull=hull;

        this.limit=CollectorGameSettings.shipMax(level);

    }



    String collect(Set<BlockPos> foundation) {

        for(var pos:foundation) {

            if(!(level.getBlockEntity(pos) instanceof MysteryBlocks.Skin skin))return "foundation";

            if(!allowed(skin))return "owner";

            indexChunk(pos.getX()>>4,pos.getZ()>>4);

            var seed=anchor(pos,skin);

            var bucket=unseen.get(bucket(pos));

            if(bucket!=null && bucket.remove(seed))pending.add(seed);

        }

        return expand();

    }



    String collectAt(BlockPos station) {

        int x=station.getX(),y=station.getY(),z=station.getZ();

        for(int cx=(x-5)>>4;cx<=(x+5)>>4;cx++)for(int cz=(z-5)>>4;cz<=(z+5)>>4;cz++)

            if(!indexChunk(cx,cz))return "unloaded";

        for(int bx=(x-5)>>3;bx<=(x+5)>>3;bx++)for(int by=(y-5)>>3;by<=(y+5)>>3;by++)

            for(int bz=(z-5)>>3;bz<=(z+5)>>3;bz++){

                var nearby=unseen.get(SectionPos.asLong(bx,by,bz));

                if(nearby==null)continue;

                var it=nearby.iterator();

                while(it.hasNext()){

                    var seed=it.next();

                    if(seed.relay() || !region(seed).contains(station))continue;

                    it.remove();

                    pending.add(seed);

                    hull.add(seed.pos());

                }

            }

        return pending.isEmpty() ? "anchor" : expand();

    }



    private String expand() {

        while(!pending.isEmpty()) {

            var anchor=pending.removeFirst();

            if(!connect(anchor))return "unloaded";

            if(hull.size()>limit)return "max_blocks";

            if(!anchor.relay()) {

                String failure=collectCargo(anchor);

                if(!failure.isEmpty())return failure;

            }

        }

        return collectPools();

    }



    // Test whole connected pools after the last glue region. The inspected volume bounds the

    // search even when the ship stands in an ocean. Waterlogged cargo keeps its block state.

    private String collectPools() {

        var pendingCells=new ArrayDeque<BlockPos>();

        var pool=new ArrayList<BlockPos>();

        var poolVisited=new HashSet<BlockPos>();

        for(var first:liquids){

            if(!poolVisited.add(first))continue;

            pendingCells.add(first);

            pool.clear();

            boolean aboard=true;

            while(!pendingCells.isEmpty()){

                var cell=pendingCells.removeFirst();

                pool.add(cell);

                for(var face:net.minecraft.core.Direction.values()){

                    var neighbor=cell.relative(face);

                    if(hull.contains(neighbor))continue;

                    if(liquids.contains(neighbor)){

                        if(poolVisited.add(neighbor))pendingCells.add(neighbor);

                        continue;

                    }

                    if(!level.hasChunkAt(neighbor)){aboard=false;continue;}

                    if(face==net.minecraft.core.Direction.DOWN)aboard=false;

                    if(level.getBlockState(neighbor).getBlock() instanceof LiquidBlock)aboard=false;

                }

            }

            if(aboard){

                hull.addAll(pool);

                if(hull.size()>limit)return "max_blocks";

            }

        }

        return "";

    }



    private boolean allowed(MysteryBlocks.Skin skin) {

        return skin.placedOwner()==null || owner.test(skin.placedOwner());

    }

    private static Anchor anchor(BlockPos pos,MysteryBlocks.Skin skin) {

        return new Anchor(pos.immutable(),skin.radius(),skin.isStatic());

    }

    private static long bucket(BlockPos pos) {

        return SectionPos.asLong(pos.getX()>>3,pos.getY()>>3,pos.getZ()>>3);

    }

    private CollectorShipGlueRegion region(Anchor anchor) {

        return regions.computeIfAbsent(anchor.pos(), pos -> anchor.relay()

                ? CollectorShipGlueRegion.relay(pos,anchor.radius(),this::activeRadius)

                : CollectorShipGlueRegion.around(pos,anchor.radius(),at->level.hasChunkAt(at) && MysteryBlocks.isStatic(level,at)));

    }

    private int activeRadius(BlockPos at) {

        return level.hasChunkAt(at) && level.getBlockEntity(at) instanceof MysteryBlocks.Skin skin && !skin.isStatic() && allowed(skin)

                ? skin.radius() : 0;

    }

    private boolean indexChunk(int x,int z) {

        long key=ChunkPos.asLong(x,z);

        if(chunks.contains(key))return true;

        var chunk=level.getChunkSource().getChunkNow(x,z);

        if(chunk==null)return false;

        chunks.add(key);

        for(var pos:chunk.getBlockEntitiesPos()) {

            if(MysteryBlocks.isMystery(chunk.getBlockState(pos).getBlock())

                    && level.getBlockEntity(pos) instanceof MysteryBlocks.Skin skin && allowed(skin))

                unseen.computeIfAbsent(bucket(pos),ignored->new HashSet<>()).add(anchor(pos,skin));

        }

        return true;

    }

    private boolean connect(Anchor current) {

        var pos=current.pos();

        int reach=current.radius()+5;

        int x=pos.getX(),y=pos.getY(),z=pos.getZ();

        for(int cx=(x-reach)>>4;cx<=(x+reach)>>4;cx++)

            for(int cz=(z-reach)>>4;cz<=(z+reach)>>4;cz++)

                if(!indexChunk(cx,cz))return false;

        for(int bx=(x-reach)>>3;bx<=(x+reach)>>3;bx++)

            for(int by=(y-reach)>>3;by<=(y+reach)>>3;by++)

                for(int bz=(z-reach)>>3;bz<=(z+reach)>>3;bz++) {

                    var nearby=unseen.get(SectionPos.asLong(bx,by,bz));

                    if(nearby==null)continue;

                    var it=nearby.iterator();

                    while(it.hasNext()) {

                        var other=it.next();

                        int distance=current.radius()+other.radius();

                        var at=other.pos();

                        if(Math.abs(x-at.getX())>distance || Math.abs(y-at.getY())>distance || Math.abs(z-at.getZ())>distance)continue;

                        var source=region(current);var target=region(other);

                        if(!source.intersects(target) || source.caps(pos,current.radius(),at)

                                || !other.relay() && target.caps(at,other.radius(),pos))continue;

                        it.remove();

                        pending.add(other);

                        hull.add(at);

                    }

                }

        return true;

    }



    private String collectCargo(Anchor anchor) {

        var area=region(anchor);

        int x0=area.minX(),x1=area.maxX();

        var cursor=new BlockPos.MutableBlockPos();

        for(int y=Math.max(level.getMinY(),area.minY());y<=Math.min(level.getMaxY()-1,area.maxY());y++)

            for(int z=area.minZ();z<=area.maxZ();z++)

                for(int x=x0;x<=x1;) {

                    int section=x>>4;

                    int end=Math.min(x1,(section<<4)+15);

                    var seen=checkedCargo.computeIfAbsent(SectionPos.asLong(section,y>>4,z>>4),ignored->new BitSet(4096));

                    int row=((y&15)<<8)|((z&15)<<4);

                    int last=row+(end&15);

                    for(int bit=seen.nextClearBit(row+(x&15));bit<=last;bit=seen.nextClearBit(bit+1)) {

                        cursor.set((section<<4)+(bit&15),y,z);

                        var state=level.getBlockState(cursor);

                        if(state.getBlock() instanceof LiquidBlock){liquids.add(cursor.immutable());continue;}

                        if(state.isAir() || MysteryBlocks.isMystery(state.getBlock())

                                || state.getDestroySpeed(level,cursor)<0 || state.is(Blocks.NETHER_PORTAL) || state.is(Blocks.END_PORTAL))continue;

                        if(memory!=null && state.is(MDKCosmetic.COLLECTOR_MEMORY_CORE.get()) && !cursor.equals(memory.getBlockPos()))

                            return "multiple_cores";

                        hull.add(cursor.immutable());

                        var partner=CollectorShipWorld.partner(cursor,state);

                        if(partner!=null) {

                            if(!level.hasChunkAt(partner))return "unloaded";

                            if(level.getBlockState(partner).is(state.getBlock()))hull.add(partner);

                        }

                        if(state.is(MDKCosmetic.COLLECTOR_AUTOCRAFT_SPIRE.get())) {

                            var foot=cursor.below(state.getValue(CollectorAutocraftSpire.PART).ordinal());

                            for(var part:CollectorAutocraftSpire.Part.values()) {

                                var segment=foot.above(part.ordinal());

                                var piece=level.getBlockState(segment);

                                if(piece.is(state.getBlock()) && piece.getValue(CollectorAutocraftSpire.PART)==part)hull.add(segment);

                            }

                        }

                        if(hull.size()>limit)return "max_blocks";

                    }

                    seen.set(row+(x&15),last+1);

                    x=end+1;

                }

        return "";

    }

}

