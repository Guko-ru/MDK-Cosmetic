package com.mdk.cosmetic.platform.client;

import com.mdk.cosmetic.mixin.client.ClientInputVectors;
import net.minecraft.client.player.ClientInput;
import net.minecraft.world.phys.Vec2;

public final class MovementVectors {
    private MovementVectors() {}
    public static void set(ClientInput input, float forward, float left) {
        ((ClientInputVectors) input).mdk$moveVector(new Vec2(left, forward));
    }
}
