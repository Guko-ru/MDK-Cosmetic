package com.mdk.cosmetic.platform.client;

import com.mdk.cosmetic.client.CollectorBackpackDesign;
import com.mdk.cosmetic.client.CollectorStyleClient;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.color.item.ItemTintSources;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperties;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.renderer.special.SpecialModelRenderers;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public final class CollectorItemModels {
    private static final Map<Item, Tint> TINTS = new IdentityHashMap<>();
    private static final Map<ResourceLocation, EquipmentRenderer> EQUIPMENT = new java.util.HashMap<>();

    private CollectorItemModels() {}

    public interface Tint { int color(ItemStack stack, int index); }

    public interface EquipmentRenderer {
        void render(ItemStack stack, ItemDisplayContext display, PoseStack pose, MultiBufferSource buffers, int light, int overlay);
    }

    public static void initialize() {
        ItemTintSources.ID_MAPPER.put(id("cosmetic_color"), CosmeticTint.CODEC);
        RangeSelectItemModelProperties.ID_MAPPER.put(id("backpack_skin"), BackpackSkin.CODEC);
        RangeSelectItemModelProperties.ID_MAPPER.put(id("sword_style"), SwordStyle.CODEC);
        SpecialModelRenderers.ID_MAPPER.put(id("collector_equipment"), Equipment.CODEC);
    }

    public static void tint(Tint tint, Item... items) {
        for (Item item : items) TINTS.put(item, tint);
    }

    public static void equipment(ResourceLocation item, EquipmentRenderer renderer) {
        if (EQUIPMENT.putIfAbsent(item, renderer) != null) {
            throw new IllegalArgumentException("Duplicate equipment model " + item);
        }
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("mdkcosmetic", path);
    }

    public record CosmeticTint(int index) implements ItemTintSource {
        public static final MapCodec<CosmeticTint> CODEC = Codec.INT.fieldOf("index").xmap(CosmeticTint::new, CosmeticTint::index);

        @Override public int calculate(ItemStack stack, ClientLevel level, LivingEntity owner) {
            if (stack.is(com.mdk.cosmetic.MDKCosmetic.POWER_ESSENCE.get())) {
                com.mdk.cosmetic.client.ResonantShardColor.prepare(stack, owner);
            }
            var tint = TINTS.get(stack.getItem());
            return tint == null ? 0xFFFFFFFF : net.minecraft.util.ARGB.opaque(tint.color(stack, index));
        }

        @Override public MapCodec<CosmeticTint> type() { return CODEC; }
    }

    public record BackpackSkin() implements RangeSelectItemModelProperty {
        public static final MapCodec<BackpackSkin> CODEC = MapCodec.unit(new BackpackSkin());

        @Override public float get(ItemStack stack, ClientLevel level, net.minecraft.world.entity.ItemOwner holder, int seed) {
            return CollectorBackpackDesign.model(stack, holder instanceof LivingEntity living ? living : null) / 16f;
        }

        @Override public MapCodec<BackpackSkin> type() { return CODEC; }
    }

    public record SwordStyle() implements RangeSelectItemModelProperty {
        public static final MapCodec<SwordStyle> CODEC = MapCodec.unit(new SwordStyle());

        @Override public float get(ItemStack stack, ClientLevel level, net.minecraft.world.entity.ItemOwner holder, int seed) {
            return CollectorStyleClient.model(stack, holder instanceof LivingEntity living ? living : null);
        }

        @Override public MapCodec<SwordStyle> type() { return CODEC; }
    }

    public record Equipment(ResourceLocation item) implements SpecialModelRenderer.Unbaked {
        public static final MapCodec<Equipment> CODEC = ResourceLocation.CODEC.fieldOf("item").xmap(Equipment::new, Equipment::item);

        @Override public SpecialModelRenderer<?> bake(SpecialModelRenderer.BakingContext context) {
            var renderer = EQUIPMENT.get(item);
            if (renderer == null) throw new IllegalStateException("No registered Collector Model for " + item);
            return new SpecialModelRenderer<ItemStack>() {
                @Override public void getExtents(java.util.Set<org.joml.Vector3f> output) {
                    output.add(new org.joml.Vector3f(0, 0, 0));
                    output.add(new org.joml.Vector3f(1, 1, 1));
                }

                @Override public ItemStack extractArgument(ItemStack stack) { return stack.copy(); }

                @Override public void submit(ItemStack stack, ItemDisplayContext display, PoseStack pose,
                        net.minecraft.client.renderer.SubmitNodeCollector queue, int light, int overlay, boolean foil, int outline) {
                    if (stack == null || stack.isEmpty()) return;
                    try (var geometry = new com.mdk.cosmetic.client.DeferredGeometry(queue)) {
                        renderer.render(stack, display, pose, geometry, light, overlay);
                    }
                }
            };
        }

        @Override public MapCodec<Equipment> type() { return CODEC; }
    }
}

