package com.mdk.cosmetic.city;

import com.mdk.cosmetic.CollectorArmorTiers;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.platform.ForgePayloads;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent.PlayerTickEvent;
import net.minecraftforge.event.VanillaGameEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;




final class CityEvents {

    private static final List<EquipmentSlot> ARMOR = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

    private static final int[] SPAWN_HEIGHTS = {0, 1, -1, 2, -2};

    private static final Map<ServerPlayer, Exposure> EXPOSURE = new WeakHashMap<>();



    private CityEvents() {}



    static void register() {

        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(CityEvents::tickPlayer);

        net.minecraftforge.event.VanillaGameEvent.BUS.addListener(CityEvents::onSound);

        net.minecraftforge.event.entity.EntityJoinLevelEvent.BUS.addListener((java.util.function.Predicate<net.minecraftforge.event.entity.EntityJoinLevelEvent>)CityEvents::onMobJoin);

    }



    static int lowestTier(Player p) {

        int minimum = 4;

        for (EquipmentSlot slot : ARMOR) minimum = Math.min(minimum, CollectorArmorTiers.tier(p, slot));

        return minimum;

    }



    private static void tickPlayer(PlayerTickEvent.Post event) {

        if (!(event.player() instanceof ServerPlayer player) || player.tickCount % 10 != 0) return;

        ServerLevel level = player.level();

        Exposure old = EXPOSURE.get(player);

        if (level.dimension() != Level.OVERWORLD || !player.isAlive() || player.isSpectator()) {

            clear(player, old);

            return;

        }

        var data = CityData.get(level);

        BlockPos pos = player.blockPosition();

        BlockPos center = data.near(pos, 128);

        if (center == null && (old != null || player.tickCount % 20 == 0)) {

            data.discover(level, pos, 128);

            center = data.near(pos, 128);

        }

        if (center == null) {

            clear(player, old);

            return;

        }



        int outside = data.outsideDistance(center, pos);

        boolean inside = outside <= 0;

        if (inside) data.awaken(level, center);

        int tier = lowestTier(player);

        int exposure = 0;

        boolean injured = false;

        int flash = 0;

        boolean inMist = outside < ShardCityPiece.FOG_APPROACH;

        if (inMist && tier == 0 && !player.isCreative()) {

            boolean stillInside = old != null && center.equals(old.center) && old.inMist && old.tier == 0;

            exposure = stillInside ? old.ticks + 10 : 10;

            injured = stillInside && old.injured;

            if (exposure % 600 == 0) injured |= player.hurtOrSimulate(level.damageSources().magic(), 4f);

            if (injured && exposure % 1200 == 0) flash = 1 + exposure / 1200 % 3;

        }

        EXPOSURE.put(player, new Exposure(center, tier, inMist, exposure, injured));

        ForgePayloads.sendToPlayer(player, new CityPayload(tier, center, inside, injured, flash, data.radius(center)));

    }



    private static void clear(ServerPlayer player, Exposure old) {

        if (old != null) {

            EXPOSURE.remove(player);

            ForgePayloads.sendToPlayer(player, CityPayload.CLEAR);

        }

    }



    private static boolean onMobJoin(EntityJoinLevelEvent event) {
        boolean canceled = false;
        listener: {
            if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD
    
                    || !(event.getEntity() instanceof Mob mob) || permitted(mob)
    
                    || event.loadedFromDisk() && (mob.isPersistenceRequired() || mob.hasCustomName())) break listener;
    
            var data = CityData.get(level);
    
            var pos = mob.blockPosition();
    
            if (data.near(pos, 0) == null) data.discover(level, pos, 0);
    
            if (data.near(pos, 0) != null) canceled = true;
    
        
        }
        return canceled;
    }



    private static boolean permitted(Mob mob) {

        return mob instanceof CityHumanoid

                || mob.getType() == MDKCosmetic.COLLECTOR_HEART_ENTITY.get()

                || mob.getType() == MDKCosmetic.COLLECTOR_SOUL_ENTITY.get()

                || mob.getType() == MDKCosmetic.UNO_ENTITY.get();

    }



    private static void onSound(VanillaGameEvent event) {

        if (!(event.getLevel() instanceof ServerLevel level)) return;

        var sound = event.getVanillaEvent();

        var point = event.getEventPosition();

        var cause = event.getCause();

        Player player = cause instanceof Player p && !p.isSpectator() && !p.isCreative() ? p : null;

        boolean footsteps = sound == GameEvent.STEP.value() || sound == GameEvent.HIT_GROUND.value() || sound == GameEvent.SWIM.value();

        if (!(cause instanceof CityHumanoid) && (!footsteps || !(cause instanceof Player p) || !p.isShiftKeyDown())

                && sound != GameEvent.ENTITY_DAMAGE.value() && sound != GameEvent.ENTITY_DIE.value()) {

            for (CityHumanoid boss : level.getEntitiesOfClass(CityHumanoid.class, new AABB(point, point).inflate(10), CityHumanoid::isCityBoss)) {

                if (boss.position().distanceToSqr(point) <= 100) boss.hear(point, player);

            }

        }

        if (level.dimension() != Level.OVERWORLD || level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) return;

        boolean opening = sound == GameEvent.CONTAINER_OPEN.value() || sound == GameEvent.BLOCK_OPEN.value();

        boolean breaking = sound == GameEvent.BLOCK_DESTROY.value();

        if (!opening && !breaking) return;

        var pos = BlockPos.containing(point);

        var block = level.getBlockState(pos);

        if (sound == GameEvent.CONTAINER_OPEN.value() && !block.is(Blocks.CHEST) && !block.is(Blocks.TRAPPED_CHEST)) return;

        if (sound == GameEvent.BLOCK_OPEN.value() && !block.is(net.minecraft.tags.BlockTags.DOORS)) return;

        Player target = player;

        if (breaking && cause instanceof CityHumanoid boss && boss.isCityBoss() && boss.getTarget() instanceof Player pursued)

            target = pursued;

        if (target == null) return;



        var data = CityData.get(level);

        var center = data.near(pos, 0);

        if (center == null) {

            data.discover(level, pos, 0);

            center = data.near(pos, 0);

        }

        if (center != null) spawnGuard(level, center, pos, target);

    }



    private static void spawnGuard(ServerLevel level, BlockPos center, BlockPos sound, Player target) {

        CityHumanoid guard = CityRegistry.GUARD.get().create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);

        if (guard == null) return;

        Vec3 landing = findGuardLanding(level, guard, target, target.position(), 4, true);

        if (landing == null) landing = findGuardLanding(level, guard, target, target.position(), 4, false);

        if (landing == null) landing = findGuardLanding(level, guard, target, Vec3.atBottomCenterOf(sound), 7, false);

        if (landing == null) return;

        float yaw = (float) Math.toDegrees(Math.atan2(landing.x - target.getX(), target.getZ() - landing.z));

        guard.snapTo(landing.x, landing.y, landing.z, yaw, 0);

        guard.equip();

        guard.assign(center, target);

        level.addFreshEntity(guard);

    }



    private static Vec3 findGuardLanding(ServerLevel level, CityHumanoid guard, Player target, Vec3 around,

            int maximumRadius, boolean requireSight) {

        double startAngle = level.getRandom().nextDouble() * Math.PI * 2;

        for (double radius = 1.1; radius <= maximumRadius; radius += .65) {

            for (int step = 0; step < 12; step++) {

                double angle = startAngle + step * Math.PI / 6;

                double x = around.x + Math.cos(angle) * radius;

                double z = around.z + Math.sin(angle) * radius;

                for (int offset : SPAWN_HEIGHTS) {

                    double y = Math.floor(around.y) + offset;

                    BlockPos feet = BlockPos.containing(x, y, z);

                    if (!level.hasChunkAt(feet) || !level.getBlockState(feet.below()).blocksMotion()) continue;

                    guard.setPos(x, y, z);

                    if (!level.noCollision(guard) || guard.getBoundingBox().intersects(target.getBoundingBox())) continue;

                    if (!requireSight || level.clip(new ClipContext(guard.getEyePosition(), target.getEyePosition(),

                            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, guard)).getType() == HitResult.Type.MISS) {

                        return guard.position();

                    }

                }

            }

        }

        return null;

    }



    private record Exposure(BlockPos center, int tier, boolean inMist, int ticks, boolean injured) {}

}

