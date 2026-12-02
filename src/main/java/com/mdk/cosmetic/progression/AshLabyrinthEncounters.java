package com.mdk.cosmetic.progression;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.VanillaGameEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;




final class AshLabyrinthEncounters extends SavedData implements com.mdk.cosmetic.platform.LegacySavedData {

    private static final net.minecraft.world.level.saveddata.SavedDataType<AshLabyrinthEncounters> FACTORY = com.mdk.cosmetic.platform.SavedDataTypes.create("mdk_ash_garrisons", AshLabyrinthEncounters::new, AshLabyrinthEncounters::load);

    private static final int PATROL_LIMIT = 4;

    private static final int SENTRY_LIMIT = 5;

    private final Map<BlockPos, Garrison> cities = new HashMap<>();



    private AshLabyrinthEncounters() {}



    static void register() {

        net.minecraftforge.event.VanillaGameEvent.BUS.addListener(AshLabyrinthEncounters::sound);

        net.minecraftforge.event.entity.living.LivingDeathEvent.BUS.addListener(AshLabyrinthEncounters::died);

        net.minecraftforge.event.entity.EntityLeaveLevelEvent.BUS.addListener(AshLabyrinthEncounters::removed);

    }



    private static AshLabyrinthEncounters get(ServerLevel level) {

        return level.getDataStorage().computeIfAbsent(FACTORY);

    }



    static void visit(ServerLevel level, BlockPos center, ServerPlayer visitor) {

        if (visitor.tickCount % 20 != 0 || visitor.isCreative() || level.getDifficulty() == Difficulty.PEACEFUL) return;

        var data = get(level);

        var city = data.cities.computeIfAbsent(center, ignored -> new Garrison());

        if (city.defeated) return;

        long time = level.getGameTime();

        if (city.patrols.size() < PATROL_LIMIT && city.nextPatrol <= time) {

            city.nextPatrol = time + 110;

            var ground = visitor.blockPosition();

            int y = Math.min(center.getY() + NetherLabyrinthPiece.HIGHEST - 4, Math.max(center.getY() + 9, ground.getY() + 6));

            var patrol = EncounterActors.ASH_PATROL.get().create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);

            if (patrol != null && findPosition(level, patrol, center, new BlockPos(ground.getX(), y, ground.getZ()), null)) {

                patrol.configure(center);

                patrol.setPatrolRoute(NetherLabyrinthPiece.patrolWaypoints(center));

                patrol.setPersistenceRequired();

                if (level.addFreshEntity(patrol)) {

                    city.patrols.add(patrol.getUUID());

                    data.setDirty();

                }

            }

        }

        if (city.boss == null && !city.defeated && city.nextBoss <= time

                && visitor.blockPosition().closerThan(center, 36) && level.hasChunkAt(center)) {

            city.nextBoss = time + 40;

            var boss = EncounterActors.ASH_COLOSSUS.get().create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);

            if (boss == null) return;

            boss.snapTo(center.getX() + .5, center.getY(), center.getZ() + .5, 0, 0);

            if (!level.getBlockState(center.below()).blocksMotion() || !level.noCollision(boss)

                    || !level.getEntitiesOfClass(ServerPlayer.class, boss.getBoundingBox()).isEmpty()) return;

            boss.configure(center);

            boss.setPersistenceRequired();

            if (level.addFreshEntity(boss)) {

                city.boss = boss.getUUID();

                data.setDirty();

            }

        }

    }



    private static void sound(VanillaGameEvent event) {

        if (!(event.getLevel() instanceof ServerLevel level) || !level.dimension().equals(Level.NETHER)

                || level.getDifficulty() == Difficulty.PEACEFUL

                || !(event.getCause() instanceof ServerPlayer player) || player.isCreative() || player.isSpectator()) return;

        var sound = event.getVanillaEvent();

        if (sound != GameEvent.BLOCK_DESTROY.value() && sound != GameEvent.CONTAINER_OPEN.value()) return;

        var block = BlockPos.containing(event.getEventPosition());

        var state = level.getBlockState(block);

        if (sound == GameEvent.CONTAINER_OPEN.value() && !state.is(Blocks.CHEST) && !state.is(Blocks.TRAPPED_CHEST)) return;

        var center = NetherLabyrinthWorldgen.center(level, block);

        if (center == null) return;

        var city = get(level).cities.computeIfAbsent(center, ignored -> new Garrison());

        if (city.defeated) return;

        long time = level.getGameTime();

        if (time < city.nextSentry) return;

        city.nextSentry = time + 85;

        var nearby = new AABB(block).inflate(30, 12, 30);

        if (level.getEntitiesOfClass(Mob.class, nearby, mob -> mob.getType() == EncounterActors.ASH_SENTRY.get()).size() >= SENTRY_LIMIT)

            return;

        var guard = EncounterActors.ASH_SENTRY.get().create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);

        if (guard == null || !findPosition(level, guard, center, player.blockPosition(), player)) return;

        guard.configure(center);

        guard.setTarget(player);

        level.addFreshEntity(guard);

    }



    private static boolean findPosition(ServerLevel level, Mob mob, BlockPos center, BlockPos near, ServerPlayer target) {

        boolean grounded = target != null;

        for (int i = 0; i < 28; i++) {

            int dx = level.getRandom().nextInt(17) - 8, dz = level.getRandom().nextInt(17) - 8;

            if (dx * dx + dz * dz < 16) continue;

            var feet = near.offset(dx, grounded ? level.getRandom().nextInt(3) - 1 : 0, dz);

            if (!NetherLabyrinthPiece.contains(center, feet) || !level.hasChunkAt(feet)

                    || grounded && !level.getBlockState(feet.below()).blocksMotion()) continue;

            mob.snapTo(feet.getX() + .5, feet.getY(), feet.getZ() + .5, level.getRandom().nextFloat() * 360, 0);

            if (level.noCollision(mob) && (!grounded || !mob.getBoundingBox().intersects(target.getBoundingBox()))) return true;

        }

        return false;

    }



    private static void died(LivingDeathEvent event) {

        var mob = event.getEntity();

        if (mob.level() instanceof ServerLevel level && level.dimension().equals(Level.NETHER)) retire(level, mob, true);

    }



    private static void removed(EntityLeaveLevelEvent event) {

        if (event.getEntity().getRemovalReason() == Entity.RemovalReason.DISCARDED

                && event.getLevel() instanceof ServerLevel level && level.dimension().equals(Level.NETHER))

            retire(level, event.getEntity(), false);

    }



    private static void retire(ServerLevel level, Entity mob, boolean killed) {

        BlockPos home;

        if (mob instanceof EncounterBoss boss) home = boss.encounterHome();

        else if (mob instanceof AshSoldier patrol && patrol.isPatrol()) home = patrol.encounterHome();

        else return;

        if (home == null) return;

        var data = get(level);

        var city = data.cities.get(home);

        if (city == null) return;

        if (mob.getUUID().equals(city.boss) && !city.defeated) {

            city.defeated = killed;

            if (killed) mob.getPersistentData().putBoolean("CityRuneVictory",true);

            if (!killed) city.boss = null;

            data.setDirty();

        } else if (city.patrols.remove(mob.getUUID())) {

            city.nextPatrol = level.getGameTime() + (killed ? 1_200 : 100);

            data.setDirty();

        }

    }



    private static AshLabyrinthEncounters load(CompoundTag tag, HolderLookup.Provider providers) {

        var data = new AshLabyrinthEncounters();

        var list = tag.getListOrEmpty("Cities");

        for (int i = 0; i < list.size(); i++) {

            var row = list.getCompoundOrEmpty(i);

            var city = new Garrison();

            city.boss = row.read("Boss", net.minecraft.core.UUIDUtil.CODEC).isPresent() ? row.read("Boss", net.minecraft.core.UUIDUtil.CODEC).orElse(null) : null;

            city.defeated = row.getBooleanOr("Defeated", false);

            city.nextPatrol = row.getLongOr("PatrolCooldown", 0L);

            var patrol = row.getListOrEmpty("Patrols");

            for (int j = 0; j < patrol.size(); j++) {

                var member = patrol.getCompoundOrEmpty(j);

                if (member.read("Mob", net.minecraft.core.UUIDUtil.CODEC).isPresent()) city.patrols.add(member.read("Mob", net.minecraft.core.UUIDUtil.CODEC).orElse(null));

            }

            data.cities.put(BlockPos.of(row.getLongOr("Center", 0L)), city);

        }

        return data;

    }



    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider providers) {

        var list = new ListTag();

        cities.forEach((center, city) -> {

            var row = new CompoundTag();

            row.putLong("Center", center.asLong());

            if (city.boss != null) row.store("Boss", net.minecraft.core.UUIDUtil.CODEC, city.boss);

            row.putBoolean("Defeated", city.defeated);

            row.putLong("PatrolCooldown", city.nextPatrol);

            var patrol = new ListTag();

            for (var id : city.patrols) {

                var member = new CompoundTag();

                member.store("Mob", net.minecraft.core.UUIDUtil.CODEC, id);

                patrol.add(member);

            }

            row.put("Patrols", patrol);

            list.add(row);

        });

        tag.put("Cities", list);

        return tag;

    }



    private static final class Garrison {

        final List<UUID> patrols = new ArrayList<>();

        UUID boss;

        boolean defeated;

        long nextPatrol, nextBoss, nextSentry;

    }

}

