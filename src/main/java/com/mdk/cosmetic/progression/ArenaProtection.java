package com.mdk.cosmetic.progression;

import com.mdk.cosmetic.CollectorVoidPortalController;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.PistonEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;




@EventBusSubscriber(modid="mdkcosmetic")

public final class ArenaProtection extends SavedData implements com.mdk.cosmetic.platform.LegacySavedData {

    private static final Identifier ARENA=Identifier.fromNamespaceAndPath("mdkcosmetic","void_arena");

    private static final net.minecraft.world.level.saveddata.SavedDataType<ArenaProtection> FACTORY = com.mdk.cosmetic.platform.SavedDataTypes.create("mdk_arena_preserves", ArenaProtection::new, ArenaProtection::load);

    private final Set<BlockPos> centers=new HashSet<>();

    private final Map<Long,List<BlockPos>> byChunk=new HashMap<>();

    private static ArenaProtection data(ServerLevel w){return w.getDataStorage().computeIfAbsent(FACTORY);}

    private void index(BlockPos c){

        if(!centers.add(c))return;

        for(int x=(c.getX()-53)>>4;x<=(c.getX()+53)>>4;x++)for(int z=(c.getZ()-53)>>4;z<=(c.getZ()+53)>>4;z++)

            byChunk.computeIfAbsent(ChunkPos.pack(x,z),k->new ArrayList<>(1)).add(c);

    }

    static void remember(ServerLevel w,BlockPos c){var d=data(w);if(!d.centers.contains(c)){d.index(c);d.setDirty();}}

    private static ArenaProtection load(CompoundTag t,HolderLookup.Provider regs){

        var d=new ArenaProtection();for(long l:t.getLongArray("Islands").orElse(new long[0]))d.index(BlockPos.of(l));return d;

    }

    @Override public CompoundTag save(CompoundTag t,HolderLookup.Provider regs){t.putLongArray("Islands",centers.stream().mapToLong(BlockPos::asLong).toArray());return t;}

    private static boolean contains(BlockPos c,BlockPos p){

        return p.getY()>=c.getY()-26 && p.getY()<=c.getY()+17 && Math.abs(p.getX()-c.getX())<=53 && Math.abs(p.getZ()-c.getZ())<=53;

    }

    public static boolean protects(ServerLevel w,BlockPos p){

        return centerAt(w,p)!=null;

    }

    private static BlockPos centerAt(ServerLevel w,BlockPos p) {

        if(w.dimension()!=CollectorVoidPortalController.VOID || !w.getServer().isSameThread())return null;

        var centers=data(w).byChunk.get(ChunkPos.pack(p));if(centers!=null)for(var c:centers)if(contains(c,p))return c;

        if(p.getY()<132 || p.getY()>175)return null;

        // Structure starts live in one chunk; the reference gives its coordinates without loading it.

        var chunk=w.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4);if(chunk==null)return null;

        var structure=w.registryAccess().lookupOrThrow(Registries.STRUCTURE).getValue(ARENA);

        if(structure!=null)for(long ref:chunk.getReferencesForStructure(structure)){

            var start=net.minecraft.world.level.ChunkPos.unpack(ref);

            var center=new BlockPos(start.getMiddleBlockX(),158,start.getMiddleBlockZ());

            if(contains(center,p))return center;

        }

        return null;

    }

    @SubscribeEvent public static void checkRegistrars(net.neoforged.neoforge.event.tick.LevelTickEvent.Post event) {

        if (!(event.getLevel() instanceof ServerLevel w) || w.dimension()!=CollectorVoidPortalController.VOID

                || w.getGameTime()%80!=0 || w.players().isEmpty()) return;

        var checked=new HashSet<BlockPos>();

        for (var visitor:w.players()) {

            BlockPos center=centerAt(w,visitor.blockPosition());

            if (center!=null && visitor.blockPosition().closerThan(ArenaResident.desk(center),32) && checked.add(center))

                ArenaResident.restoreDesk(w,center);

        }

    }

    @SubscribeEvent public static void handleBreakBlock(net.neoforged.neoforge.event.level.block.BreakBlockEvent e) {
        if (breakBlock(e)) e.setCanceled(true);
    }

    public static boolean breakBlock(net.neoforged.neoforge.event.level.block.BreakBlockEvent e) {
        boolean canceled = false;
        listener: {
    if(e.getLevel() instanceof ServerLevel w && protects(w,e.getPos()))canceled = true;
        }
        return canceled;
    }

    @SubscribeEvent public static void handlePlace(BlockEvent.EntityPlaceEvent e) {
        if (place(e)) e.setCanceled(true);
    }

    public static boolean place(BlockEvent.EntityPlaceEvent e) {
        boolean canceled = false;
        listener: {
    if(e.getLevel() instanceof ServerLevel w && protects(w,e.getPos()))canceled = true;
        }
        return canceled;
    }

    @SubscribeEvent public static void handlePiston(PistonEvent.Pre e) {
        if (piston(e)) e.setCanceled(true);
    }

    public static boolean piston(PistonEvent.Pre e) {
        boolean canceled = false;
        listener: {
            if(!(e.getLevel() instanceof ServerLevel w) || w.dimension()!=CollectorVoidPortalController.VOID)break listener;
    
            if(protects(w,e.getPos()) || protects(w,e.getPos().relative(e.getDirection()))){canceled = true;break listener;}
    
            var push=e.getStructureHelper();if(push==null || !push.resolve())break listener;
    
            for(var pos:push.getToPush())if(protects(w,pos) || protects(w,pos.relative(push.getPushDirection()))){canceled = true;break listener;}
    
            for(var pos:push.getToDestroy())if(protects(w,pos)){canceled = true;break listener;}
    
        
        }
        return canceled;
    }

    @SubscribeEvent public static void explosion(ExplosionEvent.Detonate e){if(e.getLevel() instanceof ServerLevel w && w.dimension()==CollectorVoidPortalController.VOID)e.getAffectedBlocks().removeIf(p->protects(w,p));}

}