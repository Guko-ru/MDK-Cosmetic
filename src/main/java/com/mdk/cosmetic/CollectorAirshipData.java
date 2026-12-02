package com.mdk.cosmetic;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

/** Persists assembled hulls as block snapshots. Engine and helm sessions begin again when explicitly started. */
final class CollectorAirshipData extends SavedData {
    private static final Factory<CollectorAirshipData> FACTORY =
            new Factory<>(CollectorAirshipData::new, CollectorAirshipData::load, null);
    private final Map<UUID, Assembly> assemblies = new LinkedHashMap<>();

    record Assembly(UUID id, UUID owner, ResourceKey<Level> dimension, BlockPos sourceCore, Direction front,
                    Map<BlockPos, CollectorShipWorld.Snapshot> parts, Set<BlockPos> air, int cargo, CollectorShipPose pose) {
        Assembly {
            sourceCore = sourceCore.immutable();
            parts = Map.copyOf(parts);
            air = Set.copyOf(air);
            if (!parts.containsKey(sourceCore) || !front.getAxis().isHorizontal()) {
                throw new IllegalArgumentException("Invalid airship snapshot");
            }
        }

        Assembly withPose(CollectorShipPose next) {
            return pose.equals(next) ? this : new Assembly(id, owner, dimension, sourceCore, front, parts, air, cargo, next);
        }
    }

    static CollectorAirshipData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "mdk_collector_airships");
    }

    Assembly get(UUID id) { return assemblies.get(id); }

    void put(Assembly assembly) {
        if (!assembly.equals(assemblies.put(assembly.id, assembly))) setDirty();
    }

    Assembly remove(UUID id) {
        var removed = assemblies.remove(id);
        if (removed != null) setDirty();
        return removed;
    }

    Collection<Assembly> all() { return List.copyOf(assemblies.values()); }

    private static CollectorAirshipData load(CompoundTag tag, HolderLookup.Provider registries) {
        var result = new CollectorAirshipData();
        var blocks = registries.lookupOrThrow(Registries.BLOCK);
        var entries = tag.getList("Assemblies", Tag.TAG_COMPOUND);
        for (int i = 0; i < entries.size(); i++) {
            var entry = readAssembly(entries.getCompound(i), blocks);
            if (entry != null) result.assemblies.putIfAbsent(entry.id, entry);
        }
        return result;
    }

    private static Assembly readAssembly(CompoundTag tag, HolderGetter<Block> blocks) {
        if (!tag.hasUUID("Id") || !tag.hasUUID("Owner") || !tag.contains("Core", Tag.TAG_LONG)
                || !tag.contains("Front", Tag.TAG_ANY_NUMERIC)) return null;
        String dimensionId = tag.getString("Dimension");
        var dimension = dimensionId.isEmpty() ? null : ResourceLocation.tryParse(dimensionId);
        int facing = tag.getInt("Front");
        if (dimension == null || facing < 0 || facing > 3) return null;

        var core = BlockPos.of(tag.getLong("Core"));
        var front = Direction.from2DDataValue(facing);
        var partsList = tag.getList("Parts", Tag.TAG_COMPOUND);
        long[] emptyPositions = tag.getLongArray("Air");
        if (partsList.isEmpty()) return null;
        var parts = new LinkedHashMap<BlockPos, CollectorShipWorld.Snapshot>();
        for (int i = 0; i < partsList.size(); i++) {
            var part = partsList.getCompound(i);
            if (!part.contains("Pos", Tag.TAG_LONG) || !part.contains("State", Tag.TAG_COMPOUND)) continue;
            var position = BlockPos.of(part.getLong("Pos"));
            var stateTag = part.getCompound("State");
            if (!plausiblePosition(core, position) || ResourceLocation.tryParse(stateTag.getString("Name")) == null) continue;
            var state = NbtUtils.readBlockState(blocks, stateTag);
            if (state.isAir()) continue;
            var data = part.contains("BlockEntity", Tag.TAG_COMPOUND) ? part.getCompound("BlockEntity") : null;
            parts.putIfAbsent(position, new CollectorShipWorld.Snapshot(state, data));
        }
        if (!parts.containsKey(core)) return null;

        var air = new LinkedHashSet<BlockPos>();
        for (long value : emptyPositions) {
            var pos = BlockPos.of(value);
            if (plausiblePosition(core, pos) && !parts.containsKey(pos)) air.add(pos);
        }
        int cargo = Math.clamp(tag.getInt("Cargo"), 0, parts.size());
        var pose = readPose(tag.getCompound("Pose"), core, front);
        return new Assembly(tag.getUUID("Id"), tag.getUUID("Owner"), ResourceKey.create(Registries.DIMENSION, dimension),
                core, front, parts, air, cargo, pose);
    }

    private static boolean plausiblePosition(BlockPos core, BlockPos position) {
        return Math.abs((long)position.getX()) <= 30_000_000
                && Math.abs(position.getY()) <= 2048
                && Math.abs((long)position.getZ()) <= 30_000_000;
    }

    private static CollectorShipPose readPose(CompoundTag tag, BlockPos core, Direction front) {
        var original = new CollectorShipPose(Vec3.atCenterOf(core), 0, 0, 0, front.toYRot());
        if (!tag.contains("X", Tag.TAG_ANY_NUMERIC) || !tag.contains("Y", Tag.TAG_ANY_NUMERIC)
                || !tag.contains("Z", Tag.TAG_ANY_NUMERIC)) return original;
        double x = tag.getDouble("X"), y = tag.getDouble("Y"), z = tag.getDouble("Z");
        float yaw = tag.getFloat("Yaw"), pitch = tag.getFloat("Pitch"), roll = tag.getFloat("Roll");
        float heading = tag.contains("Heading", Tag.TAG_ANY_NUMERIC) ? tag.getFloat("Heading") : front.toYRot();
        if (!(Math.abs(x) <= 33_554_431 && Math.abs(y) <= 2048 && Math.abs(z) <= 33_554_431)
                || !Float.isFinite(yaw) || !Float.isFinite(pitch) || !Float.isFinite(roll) || !Float.isFinite(heading)) {
            return original;
        }
        return new CollectorShipPose(new Vec3(x, y, z), yaw, pitch, roll, heading);
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        var list = new ListTag();
        for (var assembly : assemblies.values()) {
            var entry = new CompoundTag();
            entry.putUUID("Id", assembly.id);
            entry.putUUID("Owner", assembly.owner);
            entry.putString("Dimension", assembly.dimension.location().toString());
            entry.putLong("Core", assembly.sourceCore.asLong());
            entry.putByte("Front", (byte) assembly.front.get2DDataValue());
            entry.putInt("Cargo", assembly.cargo);
            entry.put("Pose", writePose(assembly.pose));
            var parts = new ListTag();
            for (var block : assembly.parts.entrySet()) {
                var part = new CompoundTag();
                part.putLong("Pos", block.getKey().asLong());
                part.put("State", NbtUtils.writeBlockState(block.getValue().state()));
                var blockEntity = block.getValue().data();
                if (blockEntity != null) part.put("BlockEntity", blockEntity);
                parts.add(part);
            }
            entry.put("Parts", parts);
            entry.putLongArray("Air", assembly.air.stream().mapToLong(BlockPos::asLong).toArray());
            list.add(entry);
        }
        tag.put("Assemblies", list);
        return tag;
    }

    private static CompoundTag writePose(CollectorShipPose pose) {
        var tag = new CompoundTag();
        tag.putDouble("X", pose.center().x);
        tag.putDouble("Y", pose.center().y);
        tag.putDouble("Z", pose.center().z);
        tag.putFloat("Yaw", pose.yaw());
        tag.putFloat("Pitch", pose.pitch());
        tag.putFloat("Roll", pose.roll());
        tag.putFloat("Heading", pose.heading());
        return tag;
    }
}
