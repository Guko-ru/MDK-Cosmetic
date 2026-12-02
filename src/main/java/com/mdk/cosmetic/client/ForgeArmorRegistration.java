package com.mdk.cosmetic.client;

import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.event.MutableEvent;
import net.minecraftforge.eventbus.api.bus.EventBus;
import net.minecraftforge.fml.event.IModBusEvent;

public final class ForgeArmorRegistration extends MutableEvent implements IModBusEvent {
        public static net.minecraftforge.eventbus.api.bus.EventBus<ForgeArmorRegistration> getBus(net.minecraftforge.eventbus.api.bus.BusGroup group) { return IModBusEvent.getBus(group, ForgeArmorRegistration.class); }
    public void registerItem(ForgeArmorExtensions.Appearance appearance, Item... items) {
        new ForgeArmorExtensions.Registration().registerItem(appearance, items);
    }
}
