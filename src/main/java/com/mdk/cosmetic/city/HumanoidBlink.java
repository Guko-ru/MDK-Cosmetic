package com.mdk.cosmetic.city;

import com.mdk.cosmetic.progression.ActorSounds;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class HumanoidBlink {
    private HumanoidBlink() {}

    public static boolean near(Mob mob, LivingEntity target) {
        return near(mob, target, box -> true);
    }

    static boolean near(Mob mob, LivingEntity target, Predicate<AABB> insideTerritory) {
        if (!(mob.level() instanceof ServerLevel server)) return false;
        for (int i=0;i<24;i++) {
            double a=2*Math.PI*mob.getRandom().nextDouble();
            double r=1.5D+1.1D*mob.getRandom().nextDouble();
            double x=target.getX()+Math.cos(a)*r;
            double z=target.getZ()+Math.sin(a)*r;
            for (int dy=1;dy>=-2;dy--) {
                double y=Math.floor(target.getY())+dy;
                BlockPos feet=BlockPos.containing(x,y,z);
                AABB box=mob.getBoundingBox().move(x-mob.getX(), y-mob.getY(),z-mob.getZ());
                if (!insideTerritory.test(box) || !server.getWorldBorder().isWithinBounds(box)
                        || !server.hasChunksAt(BlockPos.containing(box.minX, box.minY - 1, box.minZ),
                                              BlockPos.containing(box.maxX, box.maxY, box.maxZ))
                        || !server.getBlockState(feet.below()).isFaceSturdy(server,feet.below(),Direction.UP)
                        || box.intersects(target.getBoundingBox()) || !server.noCollision(mob,box)
                        || server.containsAnyLiquid(box)) continue;
                Vec3 old=mob.position();
                server.playSound(null,mob.blockPosition(),ActorSounds.CAST.get(),SoundSource.HOSTILE,1.4F,0.85F);
                server.sendParticles(ParticleTypes.PORTAL,old.x,old.y+1D,old.z,30,0.3D,0.8D,0.3D,0.13D);
                mob.teleportTo(x,y,z);
                mob.setDeltaMovement(Vec3.ZERO);
                mob.fallDistance = 0;
                server.playSound(null,mob.blockPosition(),ActorSounds.CAST.get(),SoundSource.HOSTILE,1.4F,1.05F);
                server.sendParticles(ParticleTypes.REVERSE_PORTAL,x,y+1D,z,35,0.35D,0.8D,0.35D,0.1D);
                mob.getNavigation().stop();
                return true;
            }
        }
        return false;
    }

}
