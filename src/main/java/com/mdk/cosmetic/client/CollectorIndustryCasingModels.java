package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorGeology;
import com.mdk.cosmetic.MDKCosmetic;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;

/** Framing follows the outside of a connected casing, with quads prepared during model baking. */
final class CollectorIndustryCasingModels {
    private static final ModelProperty<Integer> NEIGHBORS = new ModelProperty<>();
    private static final String GEOLOGY = "geology", PLANT = "plant", TIMBER = "timber";

    private CollectorIndustryCasingModels() {}

    static void registerModels(com.mdk.cosmetic.client.AdditionalModelsEvent event) {
        for (String name : List.of(GEOLOGY, PLANT, TIMBER)) {
            event.register(model(name, "_panel"));
            event.register(model(name, "_node"));
            for (int rail = 0; rail < 4; rail++) event.register(model(name, "_rail_" + rail));
        }
    }

    static void bake(ModelEvent.ModifyBakingResult event) {
        install(event.getResults().blockStateModels(), GEOLOGY, CollectorGeology.CASING.get(),
                List.of(CollectorGeology.GENERATOR.get(), CollectorGeology.COMPRESSOR.get(), CollectorGeology.CRUSHER.get()));
        install(event.getResults().blockStateModels(), PLANT, CollectorEssenceIndustry.PLANT_PRESS_CASING.get(),
                List.of(CollectorEssenceIndustry.PLANT_PRESS.get()));
        install(event.getResults().blockStateModels(), TIMBER, CollectorEssenceIndustry.WOOD_PRESS_CASING.get(),
                List.of(CollectorEssenceIndustry.WOOD_PRESS.get()));
    }

    private static ModelResourceLocation model(String name, String part) {
        return new ModelResourceLocation(ResourceLocation.fromNamespaceAndPath(
                MDKCosmetic.MOD_ID, "block/industry_shell/" + name + part), "standalone");
    }

    private static void install(Map<ModelResourceLocation, BakedModel> models, String name, Block casing,
                                List<Block> controllers) {
        var plate = models.get(model(name, "_panel"));
        var node = models.get(model(name, "_node"));
        if (plate == null || node == null) return;
        var rails = new ArrayList<BakedModel>(4);
        for (int rail = 0; rail < 4; rail++) {
            var part = models.get(model(name, "_rail_" + rail));
            if (part == null) return;
            rails.add(part);
        }
        var state = casing.defaultBlockState();
        models.computeIfPresent(BlockModelShaper.stateToModelLocation(state),
                (key, original) -> new Casing(original, casing, controllers, plate, node, rails));
    }

    private static final class Casing extends BakedModelWrapper<BakedModel> {
        private static final Direction[] DIRECTIONS = Direction.values();
        private final Block main;
        private final List<Block> controllers;
        private final Map<Direction, List<List<BakedQuad>>> panels = new EnumMap<>(Direction.class);

        Casing(BakedModel original, Block main, List<Block> controllers, BakedModel base, BakedModel node, List<BakedModel> rails) {
            super(original);
            this.main = main;
            this.controllers = controllers;
            var random = RandomSource.create(0);
            var state = main.defaultBlockState();
            for (var face : DIRECTIONS) {
                var masks = new ArrayList<List<BakedQuad>>(17);
                var surface = base.getQuads(state, face, random, ModelData.EMPTY, null);
                for (int mask = 0; mask < 16; mask++) {
                    var quads = new ArrayList<>(surface);
                    if (mask == 0) quads.addAll(node.getQuads(state, face, random, ModelData.EMPTY, null));
                    for (int edge = 0; edge < 4; edge++) {
                        if ((mask & 1 << edge) != 0) {
                            quads.addAll(rails.get(edge).getQuads(state, face, random, ModelData.EMPTY, null));
                        }
                    }
                    masks.add(List.copyOf(quads));
                }
                masks.add(List.copyOf(surface));
                panels.put(face, List.copyOf(masks));
            }
        }

        @Override public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
            int connections = 0;
            for (var dir : DIRECTIONS) {
                var neighbor = level.getBlockState(pos.relative(dir)).getBlock();
                if (neighbor == main || controllers.contains(neighbor)) connections |= 1 << dir.ordinal();
                if (neighbor == CollectorEssenceIndustry.PIPE.get()) connections |= 1 << (dir.ordinal() + 6);
            }
            return (connections & 63) == 0 ? data : data.derive().with(NEIGHBORS, connections).build();
        }

        @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random, ModelData data,
                                                   RenderType type) {
            var joins = data.get(NEIGHBORS);
            if (side == null || joins == null) return super.getQuads(state, side, random, data, type);
            int mask = exposedEdges(side, joins);
            boolean pipe = (joins & 1 << (side.ordinal() + 6)) != 0;
            return panels.get(side).get(mask == 0 && pipe ? 16 : mask);
        }

        private static int exposedEdges(Direction side, int joins) {
            return switch (side) {
                case NORTH -> edges(joins, Direction.EAST, Direction.WEST, Direction.UP, Direction.DOWN);
                case SOUTH -> edges(joins, Direction.WEST, Direction.EAST, Direction.UP, Direction.DOWN);
                case WEST -> edges(joins, Direction.NORTH, Direction.SOUTH, Direction.UP, Direction.DOWN);
                case EAST -> edges(joins, Direction.SOUTH, Direction.NORTH, Direction.UP, Direction.DOWN);
                case UP -> edges(joins, Direction.WEST, Direction.EAST, Direction.NORTH, Direction.SOUTH);
                case DOWN -> edges(joins, Direction.WEST, Direction.EAST, Direction.SOUTH, Direction.NORTH);
            };
        }

        private static int edges(int mask, Direction left, Direction right, Direction top, Direction bottom) {
            return missing(mask, left) | missing(mask, right) << 1 | missing(mask, top) << 2 | missing(mask, bottom) << 3;
        }

        private static int missing(int mask, Direction direction) {
            return (mask & 1 << direction.ordinal()) == 0 ? 1 : 0;
        }
    }
}
