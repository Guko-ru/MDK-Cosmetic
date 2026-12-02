package com.mdk.cosmetic.platform;

import java.util.Arrays;
import java.util.Set;
import java.util.HashSet;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class LifecycleEvents {
    private LifecycleEvents() {}

    public static final class EntityAttributeCreationEvent {
        public void put(EntityType<? extends LivingEntity> entity, AttributeSupplier attributes) {
            FabricDefaultAttributeRegistry.register(entity, attributes);
        }
    }

    public static final class BlockEntityTypeAddBlocksEvent {
        public void modify(BlockEntityType<?> type, Block... blocks) {
            Set<Block> supported = new HashSet<>(type.validBlocks);
            supported.addAll(Arrays.asList(blocks));
            type.validBlocks = Set.copyOf(supported);
        }
    }

    public static final class FMLCommonSetupEvent {
        public CompletableFuture<Void> enqueueWork(Runnable work) {
            work.run();
            return CompletableFuture.completedFuture(null);
        }

        public <T> CompletableFuture<T> enqueueWork(Supplier<T> work) {
            return CompletableFuture.completedFuture(work.get());
        }
    }
}

