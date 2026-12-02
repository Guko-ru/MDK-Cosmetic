package com.mdk.cosmetic.client;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;

final class EntityActorState<T extends Entity> extends EntityRenderState {
    T entity;
    float yaw;
    float partialTick;
}
