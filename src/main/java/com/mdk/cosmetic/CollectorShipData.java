package com.mdk.cosmetic;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

final class CollectorShipData extends SavedData {
    private static final Factory<CollectorShipData> FACTORY=new Factory<>(CollectorShipData::new, CollectorShipData::load, null);
    record Ship(ResourceKey<Level> dimension,BlockPos core,Direction front,UUID owner) {}
    private final Map<UUID,Ship> ships=new HashMap<>();
    private final Map<UUID,UUID> spawn=new HashMap<>();

    static CollectorShipData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY,"mdk_collector_ships");
    }

    void remember(UUID id,Ship ship) {if(!ship.equals(ships.put(id,ship)))setDirty();}
    void bind(UUID player,UUID id) {spawn.put(player,id);setDirty();}
    void clear(UUID player) {if(spawn.remove(player)!=null)setDirty();}
    UUID binding(UUID player){return spawn.get(player);}
    Ship ship(UUID id){return ships.get(id);}

    private static CollectorShipData load(CompoundTag tag,HolderLookup.Provider registry) {
        var data=new CollectorShipData();
        for(var value:tag.getList("Ships",Tag.TAG_COMPOUND)) {
            var ship=(CompoundTag)value;
            var dimension=ResourceLocation.tryParse(ship.getString("Dimension"));
            if(dimension!=null && ship.hasUUID("Id") && ship.hasUUID("Owner"))data.ships.put(ship.getUUID("Id"),
                    new Ship(ResourceKey.create(Registries.DIMENSION,dimension),BlockPos.of(ship.getLong("Core")),
                            Direction.from2DDataValue(ship.getByte("Front")),ship.getUUID("Owner")));
        }
        for(var value:tag.getList("Respawns",Tag.TAG_COMPOUND)) {
            var link=(CompoundTag)value;
            if(link.hasUUID("Player") && link.hasUUID("Ship"))data.spawn.put(link.getUUID("Player"),link.getUUID("Ship"));
        }
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider registry) {
        var list=new ListTag();
        ships.forEach((id,ship)->{
            var point=new CompoundTag();
            point.putUUID("Id",id);point.putUUID("Owner",ship.owner);
            point.putString("Dimension",ship.dimension.location().toString());point.putLong("Core",ship.core.asLong());
            point.putByte("Front",(byte)ship.front.get2DDataValue());list.add(point);
        });
        tag.put("Ships",list);
        var bindings=new ListTag();
        spawn.forEach((player,ship)->{
            var link=new CompoundTag();link.putUUID("Player",player);link.putUUID("Ship",ship);bindings.add(link);
        });
        tag.put("Respawns",bindings);
        return tag;
    }
}

