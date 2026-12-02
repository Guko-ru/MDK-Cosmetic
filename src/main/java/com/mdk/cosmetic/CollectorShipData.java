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

final class CollectorShipData extends SavedData implements com.mdk.cosmetic.platform.LegacySavedData {
    private static final net.minecraft.world.level.saveddata.SavedDataType<CollectorShipData> FACTORY =
            com.mdk.cosmetic.platform.SavedDataTypes.create("mdk_collector_ships", CollectorShipData::new, CollectorShipData::load);
    record Ship(ResourceKey<Level> dimension,BlockPos core,Direction front,UUID owner) {}
    private final Map<UUID,Ship> ships=new HashMap<>();
    private final Map<UUID,UUID> spawn=new HashMap<>();

    static CollectorShipData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY);
    }

    void remember(UUID id,Ship ship) {if(!ship.equals(ships.put(id,ship)))setDirty();}
    void bind(UUID player,UUID id) {spawn.put(player,id);setDirty();}
    void clear(UUID player) {if(spawn.remove(player)!=null)setDirty();}
    UUID binding(UUID player){return spawn.get(player);}
    Ship ship(UUID id){return ships.get(id);}

    private static CollectorShipData load(CompoundTag tag,HolderLookup.Provider registry) {
        var data=new CollectorShipData();
        for(var value:tag.getListOrEmpty("Ships")) {
            var ship=(CompoundTag)value;
            var dimension=ResourceLocation.tryParse(ship.getStringOr("Dimension",""));
            if(dimension!=null && ship.read("Id",net.minecraft.core.UUIDUtil.CODEC).isPresent() && ship.read("Owner",net.minecraft.core.UUIDUtil.CODEC).isPresent())data.ships.put(ship.read("Id",net.minecraft.core.UUIDUtil.CODEC).orElseThrow(),
                    new Ship(ResourceKey.create(Registries.DIMENSION,dimension),BlockPos.of(ship.getLongOr("Core",0L)),
                            Direction.from2DDataValue(ship.getByteOr("Front",(byte)0)),ship.read("Owner",net.minecraft.core.UUIDUtil.CODEC).orElseThrow()));
        }
        for(var value:tag.getListOrEmpty("Respawns")) {
            var link=(CompoundTag)value;
            if(link.read("Player",net.minecraft.core.UUIDUtil.CODEC).isPresent() && link.read("Ship",net.minecraft.core.UUIDUtil.CODEC).isPresent())data.spawn.put(link.read("Player",net.minecraft.core.UUIDUtil.CODEC).orElseThrow(),link.read("Ship",net.minecraft.core.UUIDUtil.CODEC).orElseThrow());
        }
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider registry) {
        var list=new ListTag();
        ships.forEach((id,ship)->{
            var point=new CompoundTag();
            point.store("Id",net.minecraft.core.UUIDUtil.CODEC,id);point.store("Owner",net.minecraft.core.UUIDUtil.CODEC,ship.owner);
            point.putString("Dimension",ship.dimension.location().toString());point.putLong("Core",ship.core.asLong());
            point.putByte("Front",(byte)ship.front.get2DDataValue());list.add(point);
        });
        tag.put("Ships",list);
        var bindings=new ListTag();
        spawn.forEach((player,ship)->{
            var link=new CompoundTag();link.store("Player",net.minecraft.core.UUIDUtil.CODEC,player);link.store("Ship",net.minecraft.core.UUIDUtil.CODEC,ship);bindings.add(link);
        });
        tag.put("Respawns",bindings);
        return tag;
    }
}

