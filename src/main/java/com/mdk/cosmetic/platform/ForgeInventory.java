package com.mdk.cosmetic.platform;

import com.mdk.cosmetic.MDKCosmetic;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.eventbus.api.event.MutableEvent;
import net.minecraftforge.eventbus.api.bus.EventBus;
import net.minecraftforge.fml.event.IModBusEvent;
import net.minecraftforge.items.IItemHandler;

public final class ForgeInventory {
    private static final Map<BlockEntityType<?>, BiFunction<BlockEntity, Direction, IItemHandler>> entities
            = new IdentityHashMap<>();
    private static final Map<Block, BlockHandler> blocks = new IdentityHashMap<>();
    private static final Map<BlockEntity, Map<Direction, LazyOptional<IItemHandler>>> exposed
            = new WeakHashMap<>();
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID, "automation");

    private ForgeInventory() {}

    public static final class Capabilities {
        public static final class ItemHandler {
            public static final Capability<IItemHandler> BLOCK = ForgeCapabilities.ITEM_HANDLER;
        }
    }

    @FunctionalInterface
    public interface BlockHandler {
        IItemHandler at(Level level, BlockPos pos, BlockState state, BlockEntity entity, Direction side);
    }

    public static final class RegisterCapabilitiesEvent extends MutableEvent implements IModBusEvent {
        public static net.minecraftforge.eventbus.api.bus.EventBus<RegisterCapabilitiesEvent> getBus(net.minecraftforge.eventbus.api.bus.BusGroup group) { return IModBusEvent.getBus(group, RegisterCapabilitiesEvent.class); }
        @SuppressWarnings("unchecked")
        public <T extends BlockEntity> void registerBlockEntity(Capability<IItemHandler> capability,
                BlockEntityType<T> type, BiFunction<T, Direction, IItemHandler> provider) {
            entities.put(type, (entity, side) -> provider.apply((T) entity, side));
        }

        public void registerBlock(Capability<IItemHandler> capability, BlockHandler provider, Block... candidates) {
            for (Block block : candidates) blocks.put(block, provider);
        }
    }

    public static void register() {
        AttachCapabilitiesEvent.BlockEntities.BUS.addListener(ForgeInventory::attach);
    }

    private static void attach(AttachCapabilitiesEvent.BlockEntities event) {
        BlockEntity entity = event.getObject();
        if (entities.containsKey(entity.getType())) {
            var bySide = new IdentityHashMap<Direction, LazyOptional<IItemHandler>>();
            exposed.put(entity, bySide);
            event.addListener(() -> {
                invalidate(bySide);
                exposed.remove(entity);
            });
            event.addCapability(ID, new ICapabilityProvider() {
                @Override
                public <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side) {
                    if (capability != ForgeCapabilities.ITEM_HANDLER) return LazyOptional.empty();
                    var existing = bySide.get(side);
                    if (existing != null) return existing.cast();
                    var handler = entities.get(entity.getType()).apply(entity, side);
                    if (handler == null) return LazyOptional.empty();
                    var attached = LazyOptional.of(() -> handler);
                    bySide.put(side, attached);
                    return attached.cast();
                }
            });
        }
    }

    public static void invalidate(Level level, BlockPos pos) {
        var bySide = exposed.get(level.getBlockEntity(pos));
        if (bySide != null) invalidate(bySide);
    }

    private static void invalidate(Map<Direction, LazyOptional<IItemHandler>> bySide) {
        var prior = java.util.List.copyOf(bySide.values());
        bySide.clear();
        prior.forEach(LazyOptional::invalidate);
    }

    public static IItemHandler find(Level level, BlockPos pos, Direction direction) {
        var state = level.getBlockState(pos);
        var entity = level.getBlockEntity(pos);
        BlockHandler direct = blocks.get(state.getBlock());
        if (direct != null) return direct.at(level, pos, state, entity, direction);
        return entity == null ? null : entity.getCapability(ForgeCapabilities.ITEM_HANDLER, direction).orElse(null);
    }
}
