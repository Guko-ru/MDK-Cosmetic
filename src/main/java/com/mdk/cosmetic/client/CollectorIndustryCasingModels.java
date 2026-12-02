package com.mdk.cosmetic.client;
import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorGeology;
import com.mdk.cosmetic.MDKCosmetic;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.ModelEvent;
/** Framing follows the outside of a connected casing, with quads prepared during model baking. */
final class CollectorIndustryCasingModels {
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
        install(event, event.getBakingResult().blockStateModels(), GEOLOGY, CollectorGeology.CASING.get(),
                List.of(CollectorGeology.GENERATOR.get(), CollectorGeology.COMPRESSOR.get(), CollectorGeology.CRUSHER.get()));
        install(event, event.getBakingResult().blockStateModels(), PLANT, CollectorEssenceIndustry.PLANT_PRESS_CASING.get(),
                List.of(CollectorEssenceIndustry.PLANT_PRESS.get()));
        install(event, event.getBakingResult().blockStateModels(), TIMBER, CollectorEssenceIndustry.WOOD_PRESS_CASING.get(),
                List.of(CollectorEssenceIndustry.WOOD_PRESS.get()));
    }
    private static Identifier model(String name, String part) {
        return Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID, "block/industry_shell/" + name + part);
    }
    private static void install(ModelEvent.ModifyBakingResult event, Map<BlockState, BlockStateModel> models, String name, Block casing,
                                List<Block> controllers) {
        var plate = AdditionalModelsEvent.baked(event, model(name, "_panel"));
        var node = AdditionalModelsEvent.baked(event, model(name, "_node"));
        if (plate == null || node == null) return;
        var rails = new ArrayList<BlockStateModel>(4);
        for (int rail = 0; rail < 4; rail++) {
            var part = AdditionalModelsEvent.baked(event, model(name, "_rail_" + rail));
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
        @Override public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
            int connections = 0;
            for (var dir : DIRECTIONS) {
                var neighbor = level.getBlockState(pos.relative(dir)).getBlock();
                if (neighbor == main || controllers.contains(neighbor)) connections |= 1 << dir.ordinal();
                if (neighbor == CollectorEssenceIndustry.PIPE.get()) connections |= 1 << (dir.ordinal() + 6);
            }
            return (connections & 63) == 0 ? original.createGeometryKey(level, pos, state, random) : connections;
        }
        @Override public net.minecraft.client.renderer.texture.TextureAtlasSprite particleIcon() {
            return original.particleIcon();
        }
        @Override public void collectParts(RandomSource random, List<BlockModelPart> output) {
            original.collectParts(random, output);
        }
        @Override public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockModelPart> output) {
            if (!(createGeometryKey(level, pos, state, random) instanceof Integer joins)) {
                original.collectParts(level, pos, state, random, output);
                return;
            }
            output.add(new BlockModelPart() {
                @Override public List<BakedQuad> getQuads(Direction face) {
                    if (face == null) return List.of();
                    int mask = exposedEdges(face, joins);
                    boolean pipe = (joins & 1 << (face.ordinal() + 6)) != 0;
                    return panels.get(face).get(mask == 0 && pipe ? 16 : mask);
                }
                @Override public boolean useAmbientOcclusion() { return true; }
                @Override public net.minecraft.client.renderer.texture.TextureAtlasSprite particleIcon() { return original.particleIcon(); }
            });
        }
        private static List<BakedQuad> quads(BlockStateModel model, Direction face, RandomSource random) {
            List<BakedQuad> output = new ArrayList<>();
            for (BlockModelPart part : model.collectParts(random)) output.addAll(part.getQuads(face));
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
