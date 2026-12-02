package com.mdk.cosmetic.client;

import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.core.component.DataComponents;

public final class ArmorRendering {
    private static final ThreadLocal<HumanoidRenderState> CURRENT = new ThreadLocal<>();

    private ArmorRendering() {}

    public static HumanoidRenderState set(HumanoidRenderState state) {
        HumanoidRenderState previous = CURRENT.get();
        if (state == null) CURRENT.remove(); else CURRENT.set(state);
        return previous;
    }

    static HumanoidRenderState state() { return CURRENT.get(); }

    public static boolean baby() {
        var state = CURRENT.get();
        return state != null && state.isBaby;
    }

    public static LivingEntity actor() {
        var state = CURRENT.get();
        return state == null ? null : EquipmentRenderData.actor(state);
    }

    public static float partialTick() {
        var state = CURRENT.get();
        return state == null ? 0 : net.minecraft.client.Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }

    public static EquipmentSlot slot(ItemStack stack) {
        var equipment = stack.get(DataComponents.EQUIPPABLE);
        return equipment == null ? EquipmentSlot.HEAD : equipment.slot();
    }
}
