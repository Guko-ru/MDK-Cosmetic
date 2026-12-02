package com.mdk.cosmetic.client;

import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.LivingEntity;

/** Render state used immediately by one of the mod's humanoid actor renderers. */
public final class HumanoidActorState<T extends LivingEntity> extends HumanoidRenderState {
    private T entity;
    float partialTick;

    public T entity() { return entity; }

    public void capture(T entity, float partialTick) {
        this.entity = entity;
        this.partialTick = partialTick;
    }
}
