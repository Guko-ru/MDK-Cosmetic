package com.mdk.cosmetic.client;

import com.mdk.cosmetic.*;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;

final class WayfinderColors {
    private static final int[] COLORS = {0x57d8ff, 0xffcf49, 0xba78ff, 0xc5c0ff};
    static void register(BusGroup bus) {
        RegisterColorHandlersEvent.Block.BUS.addListener(event -> {
            var tint = new net.minecraft.client.color.block.BlockTintSource() {
                @Override public int color(net.minecraft.world.level.block.state.BlockState state) {
                    return 0xff000000 | COLORS[((CollectorWayfinderBlock) state.getBlock()).axis];
                }
                @Override public int colorInWorld(net.minecraft.world.level.block.state.BlockState state,
                        net.minecraft.client.renderer.block.BlockAndTintGetter level, net.minecraft.core.BlockPos pos) {
                    int axis = ((CollectorWayfinderBlock) state.getBlock()).axis;
                    if (axis == 3 && level.getBlockEntity(CollectorWayfinderBlock.base(pos,
                            state.getValue(CollectorWayfinderBlock.PART))) instanceof CollectorWayfinderBlockEntity be) {
                        return 0xff000000 | be.color();
                    }
                    return color(state);
                }
            };
            event.register(java.util.List.of(tint), CollectorDevices.X.get(), CollectorDevices.Y.get(),
                    CollectorDevices.Z.get(), CollectorDevices.STABLE.get());
        });
        net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent.getBus(bus).addListener((net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent event) -> event.enqueueWork(() -> {
            for (var block : java.util.List.of(CollectorDevices.X.get(), CollectorDevices.Y.get(), CollectorDevices.Z.get(), CollectorDevices.STABLE.get()))
                CollectorItemModels.tint((stack,index) -> 0xff000000 | COLORS[block.axis],block.asItem());
        }));
    }
    private WayfinderColors() {}
}
