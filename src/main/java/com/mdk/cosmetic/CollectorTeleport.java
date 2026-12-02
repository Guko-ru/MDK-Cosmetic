package com.mdk.cosmetic;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.*;
import net.minecraft.world.phys.Vec3;
/** Coordinate limits are retained; support, collisions and fluids deliberately do not restrict travel. */
public final class CollectorTeleport {
    private CollectorTeleport(){}
    public static boolean valid(ServerPlayer p,double x,double y,double z){var l=p.serverLevel();return Double.isFinite(x)&&Double.isFinite(y)&&Double.isFinite(z)&&Math.abs(x)<=29999984&&Math.abs(z)<=29999984&&y>=l.getMinBuildHeight()&&y+p.getBbHeight()<l.getMaxBuildHeight()&&l.getWorldBorder().isWithinBounds(BlockPos.containing(x,y,z));}
    public static void move(ServerPlayer p,double x,double y,double z){var l=p.serverLevel();l.getChunkAt(BlockPos.containing(x,y,z));p.closeContainer();l.playSound(null,p.blockPosition(),SoundEvents.ENDERMAN_TELEPORT,SoundSource.PLAYERS,.8F,.85F);p.connection.teleport(x,y,z,p.getYRot(),p.getXRot());p.fallDistance=0;p.setDeltaMovement(Vec3.ZERO);l.sendParticles(net.minecraft.core.particles.ParticleTypes.PORTAL,x,y+.8,z,40,.4,.7,.4,.05);l.playSound(null,BlockPos.containing(x,y,z),SoundEvents.ENDERMAN_TELEPORT,SoundSource.PLAYERS,.8F,1.15F);}
}
