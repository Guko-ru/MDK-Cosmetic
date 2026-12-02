package com.mdk.cosmetic;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.util.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.saveddata.SavedData;
import com.mdk.cosmetic.CollectorAirshipData.Assembly;
import com.mdk.cosmetic.CollectorShipWorld.Snapshot;

/** Genuine block entities continue ticking in an isolated, persistently assigned chunk plot. */
public final class CollectorShipWorkshop {
    static final ResourceKey<Level> DIMENSION=ResourceKey.create(Registries.DIMENSION,
            Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"ship_workshop"));
    private final ServerLevel level;
    private final Assembly original;
    private final BlockPos core;
    private final LongSet chunks;
    private static final TicketType PRELOAD = new TicketType(TicketType.NO_TIMEOUT, TicketType.FLAG_LOADING);

    public static void registerPreloadTicket() {
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.TICKET_TYPE,
                Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID, "ship_preload"), PRELOAD);
    }
    private static final Map<ServerLevel,Map<BlockPos,CollectorShipWorkshop>> WATCHERS=new IdentityHashMap<>();
    private final Map<BlockPos,BlockPos> originalPositions=new LinkedHashMap<>();
    private final Set<BlockPos> dirty=new HashSet<>();
    private final Set<BlockPos> changedStates=new HashSet<>();
    private final Set<BlockPos> visualEntities=new HashSet<>();
    private final Map<BlockPos,Snapshot> captured=new LinkedHashMap<>();
    private final Map<BlockPos,CollectorShip.ShipPart> visible=new LinkedHashMap<>();
    private Map<BlockPos,Snapshot> lastCapture;
    private boolean watching;

    private ServerLevel world;
    private Supplier<CollectorShipPose> pose;
    private AABB localBounds;
    private List<Contact> contacts=List.of();
    record Contact(Entity entity,Vec3 position,AABB box){}
    private static final Map<ServerLevel,Set<CollectorShipWorkshop>> ACTIVE=new IdentityHashMap<>();

    static {
        com.mdk.cosmetic.platform.Events.BUS.addListener(
                (com.mdk.cosmetic.platform.Events.LevelEvent.Unload event)->{
                    if(event.getLevel() instanceof ServerLevel server){WATCHERS.remove(server);ACTIVE.remove(server);}
                });
    }

    private CollectorShipWorkshop(ServerLevel level,Assembly original,BlockPos core) {
        this.level=level;this.original=original;this.core=core;
        this.chunks=workshopChunks(original.parts().keySet(),original.sourceCore(),core);
        for(var position:original.parts().keySet()){
            var at=pos(position.subtract(original.sourceCore()));
            originalPositions.put(at,position);
            localBounds=localBounds==null ? new AABB(at) : localBounds.minmax(new AABB(at));
        }
        for(long chunk:chunks){
            var at=ChunkPos.unpack(chunk);
            if(!level.setChunkForced(at.x(),at.z(),true))level.getChunk(at.x(),at.z());
        }
    }

    private static LongSet workshopChunks(Set<BlockPos> positions,BlockPos origin,BlockPos core) {
        var hull=new LongOpenHashSet();
        var offset=core.subtract(origin);
        for(var at:positions)hull.add(ChunkPos.pack((at.getX()+offset.getX())>>4,(at.getZ()+offset.getZ())>>4));
        var chunks=new LongOpenHashSet();
        for(long chunk:hull) {
            int x=ChunkPos.getX(chunk),z=ChunkPos.getZ(chunk);
            for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)chunks.add(ChunkPos.pack(x+dx,z+dz));
        }
        return chunks;
    }

    record Preload(ServerLevel level,List<ChunkPos> tickets,CompletableFuture<Boolean> ready) implements AutoCloseable {
        @Override public void close() {
            var cache=level.getChunkSource();
            for(var at:tickets)cache.removeTicketWithRadius(PRELOAD, at, 0);
        }
    }

    static Preload preload(MinecraftServer server,UUID id,CollectorShipWorld.Hull hull) {
        var level=server.getLevel(DIMENSION);
        if(level==null)return null;
        var core=assign(server,id,hull.core());
        var cache=level.getChunkSource();
        var chunks=workshopChunks(hull.blocks(),hull.core(),core);
        var absent=new ArrayList<ChunkPos>();
        for(long chunk:chunks) {
            var at=ChunkPos.unpack(chunk);
            if(cache.getChunkNow(at.x(),at.z())==null)absent.add(at);
        }
        if(absent.isEmpty())return new Preload(level,List.of(),CompletableFuture.completedFuture(true));
        var positions=new ArrayList<ChunkPos>(chunks.size());
        for(long chunk:chunks){
            var at=ChunkPos.unpack(chunk);
            cache.addTicketWithRadius(PRELOAD, at, 0);
            positions.add(at);
        }
        // The 1.21.1 API runs a blocking chunk event loop when called from the server thread.
        // Off-thread calls only enqueue the chunk requests to the native chunk executor.
        var ready=CompletableFuture.supplyAsync(()->absent.stream().map(at->
                cache.getChunkFuture(at.x(),at.z(),ChunkStatus.FULL,true)).toList(),Util.backgroundExecutor())
                .thenCompose(jobs->CompletableFuture.allOf(jobs.toArray(CompletableFuture[]::new))
                        .thenApply(unused->jobs.stream().allMatch(job->job.join().isSuccess())))
                .orTimeout(30,TimeUnit.SECONDS)
                .exceptionally(failure->{
                    org.slf4j.LoggerFactory.getLogger(CollectorShipWorkshop.class)
                            .warn("Could not prepare workshop chunks for ship {}",id,failure);
                    return false;
                });
        return new Preload(level,List.copyOf(positions),ready);
    }

    static CollectorShipWorkshop open(MinecraftServer server,Assembly ship) {
        return open(server,ship,true);
    }
    static CollectorShipWorkshop prepare(MinecraftServer server,Assembly ship) {
        return open(server,ship,false);
    }
    private static CollectorShipWorkshop open(MinecraftServer server,Assembly ship,boolean resume) {
        var level=server.getLevel(DIMENSION);
        if(level==null)return null;
        var assigned=assign(server,ship.id(),ship.sourceCore());
        var result=new CollectorShipWorkshop(level,ship,assigned);
        if(resume && result.matchesOrigin(ship.id())){result.watch();return result;}
        if(result.memory()!=null || result.console()!=null || !CollectorShipWorld.restore(level,ship.parts(),ship.air(),ship.sourceCore(),assigned,
                Rotation.NONE,null,ship.dimension())){
            result.unforce();
            return null;
        }
        if(result.matchesOrigin(ship.id())){result.watch();return result;}
        result.clearAndClose();
        return null;
    }

    private static BlockPos assign(MinecraftServer server,UUID id,BlockPos source) {
        var plots=Plots.get(server);
        BlockPos assigned=plots.plots.get(id);
        if(assigned==null){
            int index=plots.next++;
            assigned=new BlockPos((index%4096)*4096+2048,source.getY(),(index/4096)*4096+2048);
            plots.plots.put(id,assigned);
            plots.setDirty();
        }
        return assigned;
    }

    ServerLevel level(){return level;}
    BlockPos core(){return core;}
    BlockPos pos(BlockPos relative){return core.offset(relative);}
    /** The actual world supplies entities and effects; only native blocks live in the workshop. */
    void bind(ServerLevel world,Supplier<CollectorShipPose> pose){
        this.world=world;this.pose=pose;
        ACTIVE.computeIfAbsent(level,unused->new HashSet<>()).add(this);
    }
    ServerLevel world(){return world;}
    UUID identity(){return original.id();}
    CollectorShipPose shipPose(){return pose==null?null:pose.get();}
    Vec3 worldPosition(Vec3 backing){return pose.get().toWorld(backing.subtract(Vec3.atCenterOf(core)));}
    Vec3 backingPosition(Vec3 real){return pose.get().toLocal(real).add(Vec3.atCenterOf(core));}
    AABB bounds(AABB backing){return pose.get().bounds(backing.move(Vec3.atCenterOf(core).scale(-1)));}
    AABB backingBounds(AABB real){
        AABB result=null;
        for(double x:new double[]{real.minX,real.maxX})for(double y:new double[]{real.minY,real.maxY})
            for(double z:new double[]{real.minZ,real.maxZ}){
                var point=backingPosition(new Vec3(x,y,z));
                var corner=new AABB(point,point);
                result=result==null ? corner : result.minmax(corner);
            }
        return result;
    }
    boolean canReach(Player player,BlockPos at,double range){
        return world!=null && player.level()==world && player.isAlive() && !player.isSpectator()
                && player.distanceToSqr(worldPosition(Vec3.atCenterOf(at)))<range*range
                && player.mayInteract(world,BlockPos.containing(worldPosition(Vec3.atCenterOf(at))));
    }
    public static boolean blocksFluidSpread(net.minecraft.world.level.BlockGetter view, BlockPos from, BlockPos to){
        if(!(view instanceof ServerLevel level) || !DIMENSION.equals(level.dimension()))return false;
        var ship=at(level,from);
        return ship!=null && !ship.originalPositions.containsKey(to);
    }
    static CollectorShipWorkshop at(Level level,BlockPos pos){
        if(!(level instanceof ServerLevel server))return null;
        var watched=WATCHERS.get(server);
        return watched==null ? null : watched.get(pos);
    }
    static CollectorShipWorkshop around(Level level,Vec3 point){
        if(!(level instanceof ServerLevel server))return null;
        var workshops=ACTIVE.get(server);
        if(workshops==null)return null;
        for(var workshop:workshops)if(workshop.world!=null && workshop.localBounds.inflate(16).contains(point))return workshop;
        return null;
    }
    static List<Contact> contacts(Level level,AABB area){
        if(!(level instanceof ServerLevel server))return List.of();
        var workshops=ACTIVE.get(server);
        if(workshops==null)return List.of();
        var result=new ArrayList<Contact>();
        for(var workshop:workshops)if(workshop.localBounds.inflate(2).intersects(area))
            for(var contact:workshop.contacts)if(!contact.entity().isRemoved() && contact.box().intersects(area))result.add(contact);
        return result;
    }

    /** Native contact callbacks and scheduled redstone ticks observe the same real deck occupants. */
    void tickContacts(){
        if(world==null || pose==null)return;
        var next=new ArrayList<Contact>();
        for(var entity:world.getEntities((Entity)null,bounds(localBounds).inflate(2),entity->!entity.isSpectator())){
            var position=backingPosition(entity.position());
            var box=backingBounds(entity.getBoundingBox()).deflate(.001);
            next.add(new Contact(entity,position,box));
        }
        contacts=List.copyOf(next);
        for(var contact:contacts){
            var box=contact.box();
            Vec3 current=Vec3.ZERO;
            int immersed=0;
            boolean lava=false,water=false;
            for(var mutable:BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY-.08,box.minZ),
                    BlockPos.containing(box.maxX,box.maxY,box.maxZ))){
                var at=mutable.immutable();
                if(!originalPositions.containsKey(at))continue;
                var state=level.getBlockState(at);
                if(state.isAir())continue;
                var fluid=state.getFluidState();
                if(!fluid.isEmpty() && box.minY<at.getY()+fluid.getHeight(level,at) && box.maxY>at.getY()){
                    lava|=fluid.is(net.minecraft.tags.FluidTags.LAVA);
                    water|=fluid.is(net.minecraft.tags.FluidTags.WATER);
                    if (contact.entity().isPushedByFluid()) {
                        double motionScale = fluid.is(net.minecraft.tags.FluidTags.LAVA)
                                ? (level.environmentAttributes().getValue(net.minecraft.world.attribute.EnvironmentAttributes.FAST_LAVA, at) ? .007 : .0023333333333333335) : .014;
                        current = current.add(fluid.getFlow(level, at).scale(motionScale));
                        immersed++;
                    }
                }
                CollectorShipInteraction.run(this,contact.entity(),()->{
                    state.entityInside(level,at,contact.entity(), net.minecraft.world.entity.InsideBlockEffectApplier.NOOP, false);
                    if(contact.entity().onGround() && box.minY>=at.getY()+.75 && box.minY<=at.getY()+1.08)
                        state.getBlock().stepOn(level,at,state,contact.entity());
                });
            }
            if(lava)contact.entity().lavaHurt();
            else if(water)contact.entity().clearFire();
            if(immersed>0 && current.lengthSqr()>0){
                var hull=pose.get();
                contact.entity().push(hull.toWorld(current.scale(1D/immersed)).subtract(hull.center()));
            }
        }
    }
    CollectorMemoryCoreBlockEntity memory(){
        return level.getBlockEntity(core) instanceof CollectorMemoryCoreBlockEntity memory ? memory : null;
    }
    CollectorShipStationBlockEntity console() {
        return level.getBlockEntity(core) instanceof CollectorShipStationBlockEntity console && console.control() ? console : null;
    }
    private boolean matchesOrigin(UUID id) {
        var memory=memory();
        var console=console();
        return memory!=null && memory.identity().equals(id) || console!=null && console.identity().equals(id);
    }

    /** The mutation hooks keep ordinary periodic persistence proportional to changed block entities. */
    Map<BlockPos,Snapshot> capture() {
        if(lastCapture!=null && dirty.isEmpty())return lastCapture;
        for(var at:dirty){
            var originalPosition=originalPositions.get(at);
            if(originalPosition==null)continue;
            var state=level.getBlockState(at);
            if(state.isAir()){captured.remove(originalPosition);continue;}
            var entity=level.getBlockEntity(at);
            var data=entity==null ? null : entity.saveWithFullMetadata(level.registryAccess());
            data=CollectorShipWorld.movedData(data,originalPosition,originalPositions,DIMENSION,original.dimension());
            captured.put(originalPosition,new Snapshot(state,data));
        }
        dirty.clear();
        lastCapture=Map.copyOf(captured);
        return lastCapture;
    }

    /** Docking and shutdown include ticker progress even when a vanilla ticker has not called setChanged yet. */
    Map<BlockPos,Snapshot> captureFresh() {
        dirty.addAll(originalPositions.keySet());
        return capture();
    }

    List<CollectorShip.ShipPart> visuals() {
        return List.copyOf(visible.values());
    }

    /** Poll live visual block entities only; static hull cells are revisited when their block state changes. */
    List<CollectorShip.ShipPart> pollVisualChanges() {
        var toVisit=new HashSet<>(visualEntities);
        toVisit.addAll(changedStates);
        var changes=new ArrayList<CollectorShip.ShipPart>();
        for(var at:toVisit){
            var originalPosition=originalPositions.get(at);
            if(originalPosition==null)continue;
            var relative=originalPosition.subtract(original.sourceCore());
            var state=level.getBlockState(at);
            var entity=level.getBlockEntity(at);
            if(entity!=null && !(entity instanceof MysteryBlocks.Skin))visualEntities.add(at);else visualEntities.remove(at);
            var tag=entity==null ? null : entity.getUpdateTag(level.registryAccess()).copy();
            if(entity instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest){
                if(tag==null)tag=new CompoundTag();
                tag.putInt("ShipOpen",CollectorShipAccess.viewers(chest));
            }
            if(tag!=null && tag.getLong("CorePos").isPresent())
                tag.putLong("CorePos",BlockPos.of(tag.getLongOr("CorePos",0L)).subtract(core).asLong());
            var part=new CollectorShip.ShipPart(relative,state,tag);
            if(!part.equals(visible.get(relative))){
                visible.put(relative,part);
                changes.add(part);
            }
        }
        changedStates.clear();

        return List.copyOf(changes);
    }

    public static void changed(Level world,BlockPos position) {
        if(!(world instanceof ServerLevel level) || !DIMENSION.equals(world.dimension()))return;
        var positions=WATCHERS.get(level);
        if(positions==null)return;
        var workshop=positions.get(position);
        if(workshop!=null){
            workshop.dirty.add(position.immutable());
            workshop.changedStates.add(position.immutable());
        }
    }

    private void watch(){
        watching=true;
        var positions=WATCHERS.computeIfAbsent(level,unused->new HashMap<>());
        for(var position:originalPositions.keySet()){
            positions.put(position,this);
            dirty.add(position);
            changedStates.add(position);

        }
    }

    boolean clearAndClose(){
        boolean installedMemory=memory()!=null;
        boolean restoreWatch=watching;
        unwatch();
        if(!CollectorShipWorld.removeRetiredWorkshop(level,originalPositions.keySet())){
            if(restoreWatch)watch();
            return false;
        }
        if(installedMemory)CollectorStressData.forLevel(level).clearAfterExplosion(CollectorMemoryStructure.soulCenter(core));
        unforce();
        return true;
    }

    private void unforce(){
        var active=ACTIVE.get(level);
        if(active!=null){active.remove(this);if(active.isEmpty())ACTIVE.remove(level);}
        contacts=List.of();world=null;pose=null;
        unwatch();
        for(long chunk:chunks){
            var at=ChunkPos.unpack(chunk);
            level.setChunkForced(at.x(),at.z(),false);
        }
    }

    private void unwatch(){
        if(!watching)return;
        watching=false;
        var watched=WATCHERS.get(level);
        if(watched!=null){
            for(var position:originalPositions.keySet())watched.remove(position,this);
            if(watched.isEmpty())WATCHERS.remove(level);
        }
    }

    private static final class Plots extends SavedData implements com.mdk.cosmetic.platform.LegacySavedData {
        private static final net.minecraft.world.level.saveddata.SavedDataType<Plots> FACTORY =
            com.mdk.cosmetic.platform.SavedDataTypes.create("mdk_ship_workshop_plots", Plots::new, Plots::load);
        private final Map<UUID,BlockPos> plots=new HashMap<>();
        private int next;
        static Plots get(MinecraftServer server){
            return server.overworld().getDataStorage().computeIfAbsent(FACTORY);
        }
        static Plots load(CompoundTag tag,HolderLookup.Provider access){
            var result=new Plots();
            result.next=Math.max(0,tag.getIntOr("Next",0));
            for(var value:tag.getListOrEmpty("Plots")){
                var plot=(CompoundTag)value;
                if(plot.read("Id",net.minecraft.core.UUIDUtil.CODEC).isPresent())result.plots.put(plot.read("Id",net.minecraft.core.UUIDUtil.CODEC).orElseThrow(),BlockPos.of(plot.getLongOr("Core",0L)));
            }
            return result;
        }
        @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider access){
            tag.putInt("Next",next);
            var entries=new ListTag();
            plots.forEach((id,position)->{
                var entry=new CompoundTag();entry.store("Id",net.minecraft.core.UUIDUtil.CODEC,id);entry.putLong("Core",position.asLong());entries.add(entry);
            });
            tag.put("Plots",entries);
            return tag;
        }
    }
}
