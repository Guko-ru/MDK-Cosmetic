package com.mdk.cosmetic.platform;

import com.mdk.cosmetic.progression.ArenaProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;

public final class EventHooks {
    private EventHooks() {}

    public interface SpawnState {
        boolean mdk$spawnCanceled();
        void mdk$spawnCanceled(boolean canceled);
    }

    public static final class FinalizeSpawn extends Events.LivingEvent {
        private final ServerLevelAccessor level;
        private final EntitySpawnReason type;

        public FinalizeSpawn(Mob mob, ServerLevelAccessor level, EntitySpawnReason type) {
            super(mob);
            this.level = level;
            this.type = type;
        }

        public ServerLevelAccessor level() { return level; }
        public EntitySpawnReason type() { return type; }
    }

    public static SpawnGroupData finalizeMobSpawn(Mob mob, ServerLevelAccessor level, DifficultyInstance difficulty,
                                                  EntitySpawnReason type, SpawnGroupData group) {
        var event = Events.dispatch(new FinalizeSpawn(mob, level, type));
        ((SpawnState) mob).mdk$spawnCanceled(event.isCanceled());
        return event.isCanceled() ? group : mob.finalizeSpawn(level, difficulty, type, group);
    }

    public static boolean isSpawnCancelled(Mob mob) {
        return ((SpawnState) mob).mdk$spawnCanceled();
    }

    public static boolean canEntityGrief(Level level, Entity entity) {
        return level instanceof ServerLevel world && world.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
    }

    public static boolean onEntityDestroyBlock(LivingEntity actor, BlockPos pos, BlockState state) {
        return !(actor.level() instanceof ServerLevel level) || !ArenaProtection.protects(level, pos);
    }
}
