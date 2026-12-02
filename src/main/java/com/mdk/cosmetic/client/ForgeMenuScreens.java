package com.mdk.cosmetic.client;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.world.inventory.*;
public final class ForgeMenuScreens extends net.minecraftforge.eventbus.api.event.MutableEvent
        implements net.minecraftforge.fml.event.IModBusEvent {
    public static net.minecraftforge.eventbus.api.bus.EventBus<ForgeMenuScreens> getBus(net.minecraftforge.eventbus.api.bus.BusGroup group) {
        return net.minecraftforge.fml.event.IModBusEvent.getBus(group, ForgeMenuScreens.class);
    }

 public <M extends AbstractContainerMenu,S extends Screen & MenuAccess<M>> void register(MenuType<M> type,MenuScreens.ScreenConstructor<M,S> factory){MenuScreens.register(type,factory);}
}
