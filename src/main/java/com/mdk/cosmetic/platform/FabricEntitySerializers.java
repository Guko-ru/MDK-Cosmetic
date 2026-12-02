package com.mdk.cosmetic.platform;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricTrackedDataRegistry;

public final class FabricEntitySerializers {
    private FabricEntitySerializers() {}

    public static final EntityDataSerializer<Optional<UUID>> OPTIONAL_UUID =
            EntityDataSerializer.forValueType(ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC));

    public static void register() {
        FabricTrackedDataRegistry.register(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "optional_uuid"), OPTIONAL_UUID);
    }
}
