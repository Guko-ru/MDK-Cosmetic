package com.mdk.cosmetic.city;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.visitors.CollectFields;
import net.minecraft.nbt.visitors.FieldSelector;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.saveddata.SavedData;




final class CityData extends SavedData implements com.mdk.cosmetic.platform.LegacySavedData {

    private static final net.minecraft.world.level.saveddata.SavedDataType<CityData> FACTORY = com.mdk.cosmetic.platform.SavedDataTypes.create("mdkcosmetic_shard_cities", CityData::new, CityData::load);

    private static final String STRUCTURE_ID = "mdkcosmetic:shard_city";

    private static final FieldSelector SAVED_START = new FieldSelector("structures", "starts", CompoundTag.TYPE, STRUCTURE_ID);

    private final Map<BlockPos, Status> cities = new HashMap<>();

    private final Map<BlockPos, Integer> expandedRadius = new HashMap<>();

    private final Set<Long> knownStarts = new HashSet<>();

    private final Set<Long> pendingReads = new HashSet<>();

    private final Map<Long, Long> nextReadTick = new HashMap<>();



    private enum Status { DORMANT, ACTIVE, DEFEATED }



    static CityData get(ServerLevel level) {

        return level.getDataStorage().computeIfAbsent(FACTORY);

    }



    private static CityData load(CompoundTag tag, HolderLookup.Provider registry) {

        CityData data = new CityData();

        var list = tag.getListOrEmpty("Cities");

        for (int i = 0; i < list.size(); i++) {

            var row = list.getCompoundOrEmpty(i);

            int phase = row.getIntOr("Phase", 0);

            if (phase >= 0 && phase < Status.values().length) {

                var center = BlockPos.of(row.getLongOr("Center", 0L));

                data.cities.put(center, Status.values()[phase]);

                if (row.getIntOr("Radius", 0) == ShardCityBlueprints.RADIUS) data.expandedRadius.put(center, ShardCityBlueprints.RADIUS);

                data.knownStarts.add(net.minecraft.world.level.ChunkPos.containing(center).pack());

            }

        }

        return data;

    }



    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registry) {

        var list = new net.minecraft.nbt.ListTag();

        cities.forEach((center, status) -> {

            var row = new CompoundTag();

            row.putLong("Center", center.asLong());

            row.putInt("Phase", status.ordinal());

            if (expandedRadius.containsKey(center)) row.putInt("Radius", radius(center));

            list.add(row);

        });

        tag.put("Cities", list);

        return tag;

    }



    void discover(ServerLevel level, BlockPos pos, int reach) {

        int sectionX = pos.getX() >> 4, sectionZ = pos.getZ() >> 4;

        discoverChunk(level, sectionX, sectionZ, reach > 0);

        for (int radius = 2; radius <= (reach + 15) / 16; radius += 2) {

            for (int dx = -radius; dx <= radius; dx += radius)

                for (int dz = -radius; dz <= radius; dz += radius)

                    if (dx != 0 || dz != 0) discoverChunk(level, sectionX + dx, sectionZ + dz, true);

        }

    }



    private void discoverChunk(ServerLevel level, int x, int z, boolean resolveStarts) {

        var cache = level.getChunkSource();

        var chunk = cache.getChunkNow(x, z);

        if (chunk == null) return;

        chunk.getAllReferences().forEach((structure, references) -> {

            if (!(structure instanceof ShardCityStructure)) return;

            for (long ref : references) {

                if (knownStarts.contains(ref)) continue;

                var source = net.minecraft.world.level.ChunkPos.unpack(ref);

                ChunkAccess ready = cache.getChunkNow(source.x(), source.z());

                if (ready == null) {

                    var holder = ((com.mdk.cosmetic.mixin.ForgeTracking)(Object) cache.chunkMap).mdk$visibleChunk(ref);

                    if (holder != null) ready = holder.getChunkIfPresent(ChunkStatus.STRUCTURE_STARTS);

                }

                var start = ready == null ? null : ready.getStartForStructure(structure);

                if (start != null && start.isValid()) {

                    for (var piece : start.getPieces()) {

                        if (piece instanceof ShardCityPiece city) remember(ref, city.center(), city.radius());

                    }

                } else if (resolveStarts) {

                    readSavedStart(level, ref);

                }

            }

        });

    }



    private void readSavedStart(ServerLevel level, long source) {

        long now = level.getGameTime();

        if (now < nextReadTick.getOrDefault(source, 0L) || !pendingReads.add(source)) return;

        // A reference identifies the exact saved start. Read only its NBT field without

        // adding a chunk ticket or making the server tick wait for world generation.

        var fields = new CollectFields(SAVED_START);

        level.getChunkSource().chunkScanner().scanChunk(net.minecraft.world.level.ChunkPos.unpack(source), fields)

                .whenCompleteAsync((ignored, error) -> {

                    pendingReads.remove(source);

                    if (knownStarts.contains(source)) return;

                    if (error == null && fields.getResult() instanceof CompoundTag root) {

                        var start = root.getCompoundOrEmpty("structures").getCompoundOrEmpty("starts").getCompoundOrEmpty(STRUCTURE_ID);

                        var pieces = start.getListOrEmpty("Children");

                        for (int i = 0; i < pieces.size(); i++) {

                            var piece = pieces.getCompoundOrEmpty(i);

                            if (CityRegistry.PIECE.getId().toString().equals(piece.getStringOr("id", ""))

                                    && (piece.get("Center") instanceof net.minecraft.nbt.LongTag)) {

                                var center = BlockPos.of(piece.getLongOr("Center", 0L));

                                if (net.minecraft.world.level.ChunkPos.containing(center).pack() != source) continue;

                                remember(source, center, ShardCityPiece.radius(piece.getIntOr("CityLayoutVersion", 0)));

                                return;

                            }

                        }

                    }

                    // A neighboring chunk can reference a city before its start reaches disk.

                    nextReadTick.put(source, level.getGameTime() + 100);

                }, level.getServer());

    }



    private void remember(long source, BlockPos center, int radius) {

        knownStarts.add(source);

        nextReadTick.remove(source);

        if (radius == ShardCityBlueprints.RADIUS) expandedRadius.put(center, radius);

        if (cities.putIfAbsent(center, Status.DORMANT) == null) setDirty();

    }



    int radius(BlockPos center) { return expandedRadius.getOrDefault(center, ShardCityPiece.RADIUS); }



    int outsideDistance(BlockPos center, BlockPos pos) {

        return Math.max(Math.abs(pos.getX() - center.getX()), Math.abs(pos.getZ() - center.getZ())) - radius(center);

    }



    BlockPos near(BlockPos pos, int reach) {

        BlockPos result = null;

        int best = reach + 1;

        for (var entry : cities.entrySet()) {

            BlockPos center = entry.getKey();

            if (entry.getValue() == Status.DEFEATED || pos.getY() < center.getY() - 24 || pos.getY() > center.getY() + 90) continue;

            int distance = outsideDistance(center, pos);

            if (distance < best) {

                best = distance;

                result = center;

            }

        }

        return result;

    }



    boolean active(BlockPos center) { return cities.get(center) == Status.ACTIVE; }



    void awaken(ServerLevel level, BlockPos center) {

        if (cities.get(center) != Status.DORMANT || !level.isPositionEntityTicking(center)

                || level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) return;

        UUID uuid = bossId(center);

        if (level.getEntity(uuid) instanceof CityHumanoid) {

            cities.put(center, Status.ACTIVE);

            setDirty();

            return;

        }

        CityHumanoid boss = CityRegistry.BOSS.get().create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);

        if (boss == null) return;

        boss.setUUID(uuid);

        boss.assign(center, null);

        boss.snapTo(center.getX() + .5, center.getY(), center.getZ() + .5, 0, 0);

        boss.equip();

        if (level.addFreshEntity(boss)) {

            cities.put(center, Status.ACTIVE);

            setDirty();

        }

    }



    void defeat(BlockPos center, UUID boss) {

        if (bossId(center).equals(boss) && cities.get(center) != Status.DEFEATED) {

            cities.put(center, Status.DEFEATED);

            setDirty();

        }

    }



    private static UUID bossId(BlockPos center) {

        return UUID.nameUUIDFromBytes(("mdkcosmetic:shard_colossus:" + center.asLong()).getBytes(StandardCharsets.UTF_8));

    }

}

