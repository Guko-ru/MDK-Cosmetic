package com.mdk.cosmetic.client;

import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.fml.event.IModBusEvent;

public final class ForgeArmorRegistration extends Event implements IModBusEvent {
    public void registerItem(ForgeArmorExtensions.Appearance appearance, Item... items) {
        new ForgeArmorExtensions.Registration().registerItem(appearance, items);
    }
}
