package com.mdk.cosmetic.progression;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;

/** Arena ownership survives saves and restricts opponents to the participants of one match. */
public interface ArenaOpponent {
    BlockPos center();
    static boolean allowed(Entity source, ArenaOpponent target) {
        if (!(target instanceof Entity mob) || !(mob.level() instanceof net.minecraft.server.level.ServerLevel w))return false;
        return ArenaMatches.allows(w,target.center(),mob.getUUID(),source);
    }
}