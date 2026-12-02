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

final class EndCityData extends SavedData {
    private final Map<BlockPos, City> cities = new HashMap<>();

    static EndCityData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(EndCityData::new, EndCityData::read, null), "mdk_archon_cities");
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
            return visitors.getCompound(key);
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
            for (UUID attacker:attackers) engaged.add(NbtUtils.createUUID(attacker));
            row.put("Attackers",engaged);
            if (boss != null) row.putUUID("Boss",boss);
            if (legacyBoss != null) row.putUUID("LegacyBoss",legacyBoss);
            return row;
        }

        static City read(CompoundTag row) {
            var city = new City();
            city.settledPosts = row.getBoolean("Evacuated") ? 0L : row.getLong("Posts");
            city.evacuated = row.getBoolean("Defeated");
            city.visitors.merge(row.getCompound("Visitors"));
            city.manual = row.getBoolean("Manual");
            city.summonsAt = row.getLong("SummonsAt");
            if (row.contains("Attackers",Tag.TAG_LIST)) {
                for (Tag entry:row.getList("Attackers",Tag.TAG_INT_ARRAY)) city.attackers.add(NbtUtils.loadUUID(entry));
            } else if (row.hasUUID("Attacker")) city.attackers.add(row.getUUID("Attacker"));
            city.boss = row.hasUUID("Boss") ? row.getUUID("Boss") : null;
            if (row.getBoolean("Evacuated") && !row.contains("Defeated")) {
                // Older worlds never recorded the ruler's death. Adopt it on load or seat a new ruler once.
                city.legacyBoss = city.boss;
                city.boss = null;
                city.attackers.clear();
                city.summonsAt = 0;
            } else if (row.hasUUID("LegacyBoss")) city.legacyBoss = row.getUUID("LegacyBoss");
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
        var list = tag.getList("Cities", Tag.TAG_COMPOUND);
        for (int index=0; index<list.size(); index++) {
            var row = list.getCompound(index);
            data.cities.put(BlockPos.of(row.getLong("Center")),City.read(row));
        }
        return data;
    }
}
