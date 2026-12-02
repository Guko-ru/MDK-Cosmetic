package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.platform.Events;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.clock.ClockTimeMarker;
import net.minecraft.world.clock.ServerClockManager;
import net.minecraft.world.clock.WorldClock;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public abstract class ServerWorldHooksMixin {
    @Inject(method = "gameEvent", at = @At("HEAD"))
    private void mdk$gameEvent(Holder<GameEvent> event, Vec3 pos, GameEvent.Context context, CallbackInfo callback) {
        Events.dispatch(new Events.VanillaGameEvent((ServerLevel) (Object) this, event, pos, context.sourceEntity()));
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/clock/ServerClockManager;moveToTimeMarker(Lnet/minecraft/core/Holder;Lnet/minecraft/resources/ResourceKey;)Lnet/minecraft/world/clock/ServerClockManager$MoveResult;"))
    private ServerClockManager.MoveResult mdk$sleep(ServerClockManager clocks, Holder<WorldClock> clock,
            ResourceKey<ClockTimeMarker> marker, Operation<ServerClockManager.MoveResult> original) {
        var advanced = original.call(clocks, clock, marker);
        if (advanced == ServerClockManager.MoveResult.MOVED) {
            Events.dispatch(new Events.SleepFinishedTimeEvent((ServerLevel) (Object) this, clocks.getInstance(clock).totalTicks()));
        }
        return advanced;
    }
}
