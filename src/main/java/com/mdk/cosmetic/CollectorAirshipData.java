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
final class CollectorAirshipData extends SavedData implements com.mdk.cosmetic.platform.LegacySavedData {
    private static final net.minecraft.world.level.saveddata.SavedDataType<CollectorAirshipData> FACTORY = com.mdk.cosmetic.platform.SavedDataTypes.create("mdk_collector_airships", CollectorAirshipData::new, CollectorAirshipData::load);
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
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY);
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
        var entries = tag.getListOrEmpty("Assemblies");
        for (int i = 0; i < entries.size(); i++) {
            var entry = readAssembly(entries.getCompoundOrEmpty(i), blocks);
            if (entry != null) result.assemblies.putIfAbsent(entry.id, entry);
        }
        return result;
    }

    private static Assembly readAssembly(CompoundTag tag, HolderGetter<Block> blocks) {
        if (!tag.read("Id", net.minecraft.core.UUIDUtil.CODEC).isPresent() || !tag.read("Owner", net.minecraft.core.UUIDUtil.CODEC).isPresent() || !(tag.get("Core") instanceof net.minecraft.nbt.LongTag)
                || !(tag.get("Front") instanceof net.minecraft.nbt.NumericTag)) return null;
        String dimensionId = tag.getStringOr("Dimension", "");
        var dimension = dimensionId.isEmpty() ? null : ResourceLocation.tryParse(dimensionId);
        int facing = tag.getIntOr("Front", 0);
        if (dimension == null || facing < 0 || facing > 3) return null;

        var core = BlockPos.of(tag.getLongOr("Core", 0L));
        var front = Direction.from2DDataValue(facing);
        var partsList = tag.getListOrEmpty("Parts");
        long[] emptyPositions = tag.getLongArray("Air").orElse(new long[0]);
        if (partsList.isEmpty()) return null;
        var parts = new LinkedHashMap<BlockPos, CollectorShipWorld.Snapshot>();
        for (int i = 0; i < partsList.size(); i++) {
            var part = partsList.getCompoundOrEmpty(i);
            if (!(part.get("Pos") instanceof net.minecraft.nbt.LongTag) || !(part.get("State") instanceof net.minecraft.nbt.CompoundTag)) continue;
            var position = BlockPos.of(part.getLongOr("Pos", 0L));
            var stateTag = part.getCompoundOrEmpty("State");
            if (!plausiblePosition(core, position) || ResourceLocation.tryParse(stateTag.getStringOr("Name", "")) == null) continue;
            var state = NbtUtils.readBlockState(blocks, stateTag);
            if (state.isAir()) continue;
            var data = (part.get("BlockEntity") instanceof net.minecraft.nbt.CompoundTag) ? part.getCompoundOrEmpty("BlockEntity") : null;
            parts.putIfAbsent(position, new CollectorShipWorld.Snapshot(state, data));
        }
        if (!parts.containsKey(core)) return null;

        var air = new LinkedHashSet<BlockPos>();
        for (long value : emptyPositions) {
            var pos = BlockPos.of(value);
            if (plausiblePosition(core, pos) && !parts.containsKey(pos)) air.add(pos);
        }
        int cargo = Math.clamp(tag.getIntOr("Cargo", 0), 0, parts.size());
        var pose = readPose(tag.getCompoundOrEmpty("Pose"), core, front);
        return new Assembly(tag.read("Id", net.minecraft.core.UUIDUtil.CODEC).orElse(null), tag.read("Owner", net.minecraft.core.UUIDUtil.CODEC).orElse(null), ResourceKey.create(Registries.DIMENSION, dimension),
                core, front, parts, air, cargo, pose);
    }

    private static boolean plausiblePosition(BlockPos core, BlockPos position) {
        return Math.abs((long)position.getX()) <= 30_000_000
                && Math.abs(position.getY()) <= 2048
                && Math.abs((long)position.getZ()) <= 30_000_000;
    }

    private static CollectorShipPose readPose(CompoundTag tag, BlockPos core, Direction front) {
        var original = new CollectorShipPose(Vec3.atCenterOf(core), 0, 0, 0, front.toYRot());
        if (!(tag.get("X") instanceof net.minecraft.nbt.NumericTag) || !(tag.get("Y") instanceof net.minecraft.nbt.NumericTag)
                || !(tag.get("Z") instanceof net.minecraft.nbt.NumericTag)) return original;
        double x = tag.getDoubleOr("X", 0D), y = tag.getDoubleOr("Y", 0D), z = tag.getDoubleOr("Z", 0D);
        float yaw = tag.getFloatOr("Yaw", 0F), pitch = tag.getFloatOr("Pitch", 0F), roll = tag.getFloatOr("Roll", 0F);
        float heading = (tag.get("Heading") instanceof net.minecraft.nbt.NumericTag) ? tag.getFloatOr("Heading", 0F) : front.toYRot();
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
            entry.store("Id", net.minecraft.core.UUIDUtil.CODEC, assembly.id);
            entry.store("Owner", net.minecraft.core.UUIDUtil.CODEC, assembly.owner);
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
