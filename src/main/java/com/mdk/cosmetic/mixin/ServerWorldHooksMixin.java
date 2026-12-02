package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.platform.Events;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public abstract class ServerWorldHooksMixin {
    @Inject(method = "gameEvent", at = @At("HEAD"))
    private void mdk$gameEvent(Holder<GameEvent> event, Vec3 pos, GameEvent.Context context, CallbackInfo callback) {
        Events.dispatch(new Events.VanillaGameEvent((ServerLevel) (Object) this, event, pos, context.sourceEntity()));
    }

    @ModifyArg(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;setDayTime(J)V"))
    private long mdk$sleep(long time) {
        Events.dispatch(new Events.SleepFinishedTimeEvent((ServerLevel) (Object) this, time));
        return time;
    }
}
