package com.mdk.cosmetic;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import com.mdk.cosmetic.platform.Events.PlayerTickEvent;

/** A cast produces up to three fronts. A given target can be displaced only once per cast. */
public final class CollectorSwordWave {
    private static final Map<UUID, Wave> WAVES = new HashMap<>();
    private record Displacement(Vec3 direction, double remaining) {}
    private record Wave(Vec3 origin, ServerLevel level, long start, int rank, Set<UUID> hit, Map<UUID, Displacement> moving) {}
    private CollectorSwordWave() {}

    static void start(ServerPlayer player, int rank) {
        WAVES.put(player.getUUID(), new Wave(player.position().add(0,.6,0), player.serverLevel(),
                player.level().getGameTime(), rank, new HashSet<>(), new HashMap<>()));
        player.level().playSound(null, player.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS,.8F,1.45F);
    }

    static void clear(UUID id) { WAVES.remove(id); }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var wave = WAVES.get(player.getUUID());
        if (wave == null) return;
        if (wave.level != player.level() || !player.isAlive()) { clear(player.getUUID()); return; }
        long age = wave.level.getGameTime() - wave.start;
        int phase = (int)(age % 20);
        double distance = SwordSkillValues.pushDistance(wave.rank);
        // The expanding ring reaches nearby opponents first. Subsequent fronts can catch new arrivals.
        double range = 3 + distance * .6;
        double radius = Math.min(range, (phase+1)*1.5);
        if (age / 20 < SwordSkillValues.pushWaves(wave.rank) && phase*1.5 < range) {
            int points = (int)Math.ceil(10+radius*1.6);
            for (int i = 0; i < points; i++) {
                double angle = Math.PI*2*i/points;
                wave.level.sendParticles(i%4 == 0 ? ParticleTypes.END_ROD : ParticleTypes.REVERSE_PORTAL,
                        wave.origin.x+Math.cos(angle)*radius,wave.origin.y,wave.origin.z+Math.sin(angle)*radius,
                        1,0,.05,0,.01);
            }
            var box = new AABB(wave.origin,wave.origin).inflate(radius+.5,2.5,radius+.5);
            for (var target : wave.level.getEntitiesOfClass(LivingEntity.class, box,
                    e -> !(e instanceof Warden) && CollectorSwordAbilities.canHit(player,e))) {
                var delta = target.position().subtract(wave.origin).multiply(1,0,1);
                if (delta.lengthSqr() > (radius+.5)*(radius+.5) || !player.hasLineOfSight(target)
                        || !wave.hit.add(target.getUUID())) continue;
                var direction = delta.lengthSqr() < .0001 ? Vec3.directionFromRotation(0, player.getYRot()) : delta.normalize();
                double allowed = target instanceof com.mdk.cosmetic.progression.EncounterBoss
                        || target.getBbWidth() >= 2.5 ? Math.min(2,distance) : distance;
                wave.moving.put(target.getUUID(), new Displacement(direction, allowed));
                wave.level.sendParticles(ParticleTypes.CLOUD,target.getX(),target.getY()+.5,target.getZ(),8,.4,.3,.4,.08);
            }
        }
        var iter = wave.moving.entrySet().iterator();
        while (iter.hasNext()) {
            var entry = iter.next();
            var push = entry.getValue();
            if (!(wave.level.getEntity(entry.getKey()) instanceof LivingEntity target) || !CollectorSwordAbilities.canHit(player,target)) {
                iter.remove();
                continue;
            }
            double length = Math.min(1.4,push.remaining);
            Vec3 motion = push.direction.scale(length), start = target.position();
            var end = BlockPos.containing(start.add(motion));
            if (!wave.level.hasChunkAt(end) || !wave.level.getWorldBorder().isWithinBounds(end)) { iter.remove(); continue; }
            target.move(MoverType.SELF, motion);
            if (target instanceof ServerPlayer moved)
                moved.connection.teleport(moved.getX(),moved.getY(),moved.getZ(),moved.getYRot(),moved.getXRot());
            if (start.distanceToSqr(target.position()) + .001 < length*length || push.remaining-length <= .001)
                iter.remove();
            else entry.setValue(new Displacement(push.direction, push.remaining-length));
        }
        if (age >= (SwordSkillValues.pushWaves(wave.rank)-1)*20 + Math.ceil(range/1.5) && wave.moving.isEmpty())
            clear(player.getUUID());
    }
}
