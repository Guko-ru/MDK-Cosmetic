package com.mdk.cosmetic.endcity;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.nbt.NbtUtils;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

final class EndCityData extends SavedData implements com.mdk.cosmetic.platform.LegacySavedData {
    private static final net.minecraft.world.level.saveddata.SavedDataType<EndCityData> DATA_TYPE = com.mdk.cosmetic.platform.SavedDataTypes.create("mdk_archon_cities", EndCityData::new, EndCityData::read);
    private final Map<BlockPos, City> cities = new HashMap<>();

    static EndCityData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(DATA_TYPE);
    }

    City existing(BlockPos center) { return cities.get(center); }
    City city(BlockPos center) { return cities.computeIfAbsent(center.immutable(), ignored -> new City()); }
    boolean evacuated(BlockPos center) {
        var city = cities.get(center);
        return city != null && city.evacuated;
    }

    @Nullable BlockPos manualAt(BlockPos position) {
        for (var entry : cities.entrySet()) {
            if (entry.getValue().manual && ArchonCityPiece.box(entry.getKey()).isInside(position)) return entry.getKey();
        }
        return null;
    }

    void registerManual(BlockPos center) {
        city(center).manual = true;
        setDirty();
    }

    static final class City {
        long settledPosts;
        boolean evacuated;
        final CompoundTag visitors = new CompoundTag();
        CompoundTag visitor(UUID id) {
            String key=id.toString();
            if (!visitors.contains(key)) visitors.put(key,new CompoundTag());
            return visitors.getCompoundOrEmpty(key);
        }
        boolean manual;
        long summonsAt;
        final Set<UUID> attackers = new HashSet<>();
        @Nullable UUID boss;
        @Nullable UUID legacyBoss;

        boolean settled(int index) { return (settledPosts & 1L << index) != 0; }

        CompoundTag write(BlockPos center) {
            var row = new CompoundTag();
            row.putLong("Center",center.asLong());
            row.putLong("Posts",settledPosts);
            row.putBoolean("Defeated",evacuated);
            row.put("Visitors",visitors.copy());
            row.putBoolean("Manual",manual);
            row.putLong("SummonsAt",summonsAt);
            var engaged=new ListTag();
            for (UUID attacker:attackers) engaged.add(new net.minecraft.nbt.IntArrayTag(net.minecraft.core.UUIDUtil.uuidToIntArray(attacker)));
            row.put("Attackers",engaged);
            if (boss != null) row.store("Boss", net.minecraft.core.UUIDUtil.CODEC,boss);
            if (legacyBoss != null) row.store("LegacyBoss", net.minecraft.core.UUIDUtil.CODEC,legacyBoss);
            return row;
        }

        static City read(CompoundTag row) {
            var city = new City();
            city.settledPosts = row.getBooleanOr("Evacuated", false) ? 0L : row.getLongOr("Posts", 0L);
            city.evacuated = row.getBooleanOr("Defeated", false);
            city.visitors.merge(row.getCompoundOrEmpty("Visitors"));
            city.manual = row.getBooleanOr("Manual", false);
            city.summonsAt = row.getLongOr("SummonsAt", 0L);
            if ((row.get("Attackers") instanceof net.minecraft.nbt.ListTag)) {
                for (Tag entry:row.getListOrEmpty("Attackers")) city.attackers.add(net.minecraft.core.UUIDUtil.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE,entry).result().orElseThrow());
            } else if (row.read("Attacker", net.minecraft.core.UUIDUtil.CODEC).isPresent()) city.attackers.add(row.read("Attacker", net.minecraft.core.UUIDUtil.CODEC).orElse(null));
            city.boss = row.read("Boss", net.minecraft.core.UUIDUtil.CODEC).isPresent() ? row.read("Boss", net.minecraft.core.UUIDUtil.CODEC).orElse(null) : null;
            if (row.getBooleanOr("Evacuated", false) && !row.contains("Defeated")) {
                // Older worlds never recorded the ruler's death. Adopt it on load or seat a new ruler once.
                city.legacyBoss = city.boss;
                city.boss = null;
                city.attackers.clear();
                city.summonsAt = 0;
            } else if (row.read("LegacyBoss", net.minecraft.core.UUIDUtil.CODEC).isPresent()) city.legacyBoss = row.read("LegacyBoss", net.minecraft.core.UUIDUtil.CODEC).orElse(null);
            return city;
        }
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        var list = new ListTag();
        cities.forEach((center,city) -> list.add(city.write(center)));
        tag.put("Cities",list);
        return tag;
    }

    private static EndCityData read(CompoundTag tag, HolderLookup.Provider lookup) {
        var data = new EndCityData();
        var list = tag.getListOrEmpty("Cities");
        for (int index=0; index<list.size(); index++) {
            var row = list.getCompoundOrEmpty(index);
            data.cities.put(BlockPos.of(row.getLongOr("Center", 0L)),City.read(row));
        }
        return data;
    }
}
