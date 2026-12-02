package com.mdk.cosmetic;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import java.util.UUID;
/** Resolving never force-loads chunks and never redirects a stale link to a replacement core. */
public final class CollectorTransferLink {
    private String dimension="";private BlockPos pos=BlockPos.ZERO;private UUID identity,binder;
    public boolean linked(){return identity!=null;}public String dimension(){return dimension;}public BlockPos pos(){return pos;}
    public void bind(CollectorMemoryCoreBlockEntity core,UUID actor){bind(core);binder=actor;}
    public void bind(CollectorMemoryCoreBlockEntity core){binder=core.resonance().owner();dimension=core.getLevel().dimension().location().toString();pos=core.getBlockPos().immutable();identity=core.identity();}
    /** A portable device carries a destination. Its former operator's permission is never transferred. */
    public void placedBy(net.minecraft.world.entity.LivingEntity placer) {
        if(!linked())return;
        if(!(placer instanceof net.minecraft.world.entity.player.Player actor)){
            binder=null;identity=null;return;
        }
        binder=actor.getUUID();
        if(com.mdk.cosmetic.platform.ServerAccess.get(actor)!=null) {
            var target=resolve(com.mdk.cosmetic.platform.ServerAccess.get(actor));
            if(target!=null)target.access().permits(actor,CollectorMemoryAccess.STORAGE);
        }
    }
    boolean canConfigure(net.minecraft.world.entity.player.Player actor) {
        if(!linked() || actor.level().isClientSide())return true;
        var target=resolve(com.mdk.cosmetic.platform.ServerAccess.get(actor));
        return target!=null && target.access().permits(actor,CollectorMemoryAccess.STORAGE);
    }
    public int state(MinecraftServer server){if(!linked())return 1;var id=ResourceLocation.tryParse(dimension);if(id==null)return 1;var level=server.getLevel(ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,id));if(level==null||!level.hasChunkAt(pos))return 2;for(int x:new int[]{-2,2})for(int z:new int[]{-2,2})if(!level.hasChunkAt(pos.offset(x,0,z)))return 2;var c=core(server);if(c==null)return 1;return c.automationReady()?0:3;}
    private CollectorMemoryCoreBlockEntity resolve(MinecraftServer server){var id=ResourceLocation.tryParse(dimension);if(server==null||identity==null||id==null)return null;var level=server.getLevel(ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,id));if(level==null||!level.hasChunkAt(pos))return null;return level.getBlockEntity(pos) instanceof CollectorMemoryCoreBlockEntity c&&c.identity().equals(identity)?c:null;}
    public CollectorMemoryCoreBlockEntity core(MinecraftServer server){var core=resolve(server);return core!=null&&(binder==null||core.access().permitsId(binder))?core:null;}
    boolean boundBy(UUID actor) { return actor.equals(binder); }

    CollectorMemoryCoreBlockEntity followingShip(MinecraftServer server) {
        var target = resolve(server);
        if (target == null && identity != null && server != null) {
            target = CollectorAirships.loadedMemory(server, identity);
            if (target == null) {
                var dock = CollectorShipData.get(server).ship(identity);
                if (dock != null) {
                    var level = server.getLevel(dock.dimension());
                    if (level != null && level.hasChunkAt(dock.core())
                            && level.getBlockEntity(dock.core()) instanceof CollectorMemoryCoreBlockEntity core
                            && identity.equals(core.identity())) target = core;
                }
            }
        }
        return target != null && binder != null && target.access().permitsId(binder) ? target : null;
    }
    public CompoundTag save(){var t=new CompoundTag();if(identity!=null){t.putString("Dimension",dimension);t.putLong("Pos",pos.asLong());t.store("Identity", net.minecraft.core.UUIDUtil.CODEC,identity);if(binder!=null)t.store("Binder", net.minecraft.core.UUIDUtil.CODEC,binder);}return t;}
    public void load(CompoundTag t){binder=t.read("Binder", net.minecraft.core.UUIDUtil.CODEC).isPresent()?t.read("Binder", net.minecraft.core.UUIDUtil.CODEC).orElse(null):null;dimension=t.getStringOr("Dimension", "");pos=BlockPos.of(t.getLongOr("Pos", 0L));identity=t.read("Identity", net.minecraft.core.UUIDUtil.CODEC).isPresent()?t.read("Identity", net.minecraft.core.UUIDUtil.CODEC).orElse(null):null;}
}
