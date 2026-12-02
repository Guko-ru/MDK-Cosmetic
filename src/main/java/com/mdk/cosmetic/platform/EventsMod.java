package com.mdk.cosmetic.platform;

import net.minecraft.world.entity.EntityTypes;

import java.util.HashMap;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;

public final class EventsMod {
    private EventsMod() {}

    public static Holder<Attribute> SWIM_SPEED;

    public static void initialize() {
        SWIM_SPEED = Registry.registerForHolder(BuiltInRegistries.ATTRIBUTE,
                Identifier.fromNamespaceAndPath("mdkcosmetic", "swim_speed"),
                new RangedAttribute("screen.mdkcosmetic.armor_t4_swim", 1.0, 0.0, 16.0).setSyncable(true));
        var playerDefaults = DefaultAttributes.getSupplier(EntityTypes.PLAYER);
        var attributes = new HashMap<>(playerDefaults.instances);
        attributes.put(SWIM_SPEED, new AttributeInstance(SWIM_SPEED, changed -> {}));
        FabricDefaultAttributeRegistry.register(EntityTypes.PLAYER, new AttributeSupplier(attributes));
    }
}
