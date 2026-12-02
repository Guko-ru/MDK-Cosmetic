package com.mdk.cosmetic.client;

import com.mdk.cosmetic.*;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;

final class WayfinderColors {
    private static final int[] COLORS = {0x57d8ff, 0xffcf49, 0xba78ff, 0xc5c0ff};
    static void register(BusGroup bus) {
        net.minecraftforge.client.event.RegisterColorHandlersEvent.Block.getBus(bus).addListener((RegisterColorHandlersEvent.Block event) -> event.register((state,level,pos,index) -> {
            int axis = ((CollectorWayfinderBlock)state.getBlock()).axis;
            if (axis==3 && level!=null && pos!=null && level.getBlockEntity(CollectorWayfinderBlock.base(pos,
                    state.getValue(CollectorWayfinderBlock.PART))) instanceof CollectorWayfinderBlockEntity be)
                return 0xff000000 | be.color();
            return 0xff000000 | COLORS[axis];
        }, CollectorDevices.X.get(), CollectorDevices.Y.get(), CollectorDevices.Z.get(), CollectorDevices.STABLE.get()));
        net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent.getBus(bus).addListener((net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent event) -> event.enqueueWork(() -> {
            for (var block : java.util.List.of(CollectorDevices.X.get(), CollectorDevices.Y.get(), CollectorDevices.Z.get(), CollectorDevices.STABLE.get()))
                CollectorItemModels.tint((stack,index) -> 0xff000000 | COLORS[block.axis],block.asItem());
        }));
    }
    private WayfinderColors() {}
}
