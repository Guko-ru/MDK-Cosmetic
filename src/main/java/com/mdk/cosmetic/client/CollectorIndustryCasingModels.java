package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorGeology;
import com.mdk.cosmetic.MDKCosmetic;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.event.ModelEvent;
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

    private static Identifier model(String name, String part) {
        return Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID, "block/industry_shell/" + name + part);
    }

    private static void install(Map<BlockState, BlockStateModel> models, String name, Block casing,
                                List<Block> controllers) {
        var plate = AdditionalModelsEvent.baked(model(name, "_panel"));
        var node = AdditionalModelsEvent.baked(model(name, "_node"));
        if (plate == null || node == null) return;
        var rails = new ArrayList<BlockStateModel>(4);
        for (int rail = 0; rail < 4; rail++) {
            var part = AdditionalModelsEvent.baked(model(name, "_rail_" + rail));
            if (part == null) return;
            rails.add(part);
        }
        var state = casing.defaultBlockState();
        models.computeIfPresent(state,
                (key, original) -> new Casing(original, casing, controllers, plate, node, rails));
    }

    private static final class Casing implements BlockStateModel {
        private static final Direction[] DIRECTIONS = Direction.values();
        private final Block main;
        private final BlockStateModel original;
        private final List<Block> controllers;
        private final Map<Direction, List<List<BakedQuad>>> panels = new EnumMap<>(Direction.class);

        Casing(BlockStateModel original, Block main, List<Block> controllers, BlockStateModel base, BlockStateModel node, List<BlockStateModel> rails) {
            this.original = original;
            this.main = main;
            this.controllers = controllers;
            var random = RandomSource.create(0);
            var state = main.defaultBlockState();
            for (var face : DIRECTIONS) {
                var masks = new ArrayList<List<BakedQuad>>(17);
                var surface = quads(base, face, random);
                for (int mask = 0; mask < 16; mask++) {
                    var quads = new ArrayList<>(surface);
                    if (mask == 0) quads.addAll(quads(node, face, random));
                    for (int edge = 0; edge < 4; edge++) {
                        if ((mask & 1 << edge) != 0) {
                            quads.addAll(quads(rails.get(edge), face, random));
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

        @Override public net.minecraft.client.resources.model.sprite.Material.Baked particleMaterial() {
            return original.particleMaterial();
        }

        @Override public void collectParts(RandomSource random, List<BlockStateModelPart> output) {
            original.collectParts(random, output);
        }

        @Override public void collectParts(RandomSource random, List<BlockStateModelPart> output, ModelData data) {
            var joins = data.get(NEIGHBORS);
            if (joins == null) {
                original.collectParts(random, output, data);
                return;
            }
            output.add(new BlockStateModelPart() {
                @Override public List<BakedQuad> getQuads(Direction face) {
                    if (face == null) return List.of();
                    int mask = exposedEdges(face, joins);
                    boolean pipe = (joins & 1 << (face.ordinal() + 6)) != 0;
                    return panels.get(face).get(mask == 0 && pipe ? 16 : mask);
                }
                @Override public boolean useAmbientOcclusion() { return true; }
                @Override public int materialFlags() { return original.materialFlags(); }
                @Override public net.minecraft.client.resources.model.sprite.Material.Baked particleMaterial() { return original.particleMaterial(); }
            });
        }

        @Override public int materialFlags() { return original.materialFlags(); }

        private static List<BakedQuad> quads(BlockStateModel model, Direction face, RandomSource random) {
            List<BakedQuad> output = new ArrayList<>();
            var parts = new ArrayList<BlockStateModelPart>(2);
            model.collectParts(random, parts);
            for (var part : parts) output.addAll(part.getQuads(face));
            return List.copyOf(output);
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
