package com.mdk.cosmetic;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.FlowerBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.PitcherCropBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** The set of plants with unambiguous, renewable harvesting and planting rules. */
final class CollectorFarmPlants {
    private static final net.minecraft.tags.TagKey<Block> SAPLINGS = net.minecraft.tags.TagKey.create(
            net.minecraft.core.registries.Registries.BLOCK, net.minecraft.resources.Identifier.fromNamespaceAndPath("c", "saplings"));
    private static final int LOG_LIMIT = 256;
    private static final int LEAF_LIMIT = 512;
    private static final int TREE_HEIGHT = 36;
    private static final int CROWN_RADIUS = 8;
    record TreePart(BlockPos position, BlockState state) {}

    private CollectorFarmPlants() {}

    private static Block blockFor(ItemStack stack) {
        if (stack.is(Items.COCOA_BEANS)) return Blocks.COCOA;
        if (stack.is(Items.SWEET_BERRIES)) return Blocks.SWEET_BERRY_BUSH;
        if (stack.is(Items.BAMBOO)) return Blocks.BAMBOO_SAPLING;
        return stack.getItem() instanceof BlockItem block ? block.getBlock() : Blocks.AIR;
    }

    static boolean supports(ItemStack stack, boolean trees) {
        if (stack.isEmpty()) return false;
        var block = blockFor(stack);
        if (trees) return block instanceof SaplingBlock || block.defaultBlockState().is(SAPLINGS);
        return block instanceof CropBlock || block instanceof FlowerBlock || block instanceof StemBlock
                || block == Blocks.PITCHER_CROP || block == Blocks.NETHER_WART || block == Blocks.SWEET_BERRY_BUSH
                || block == Blocks.COCOA || block == Blocks.CACTUS || block == Blocks.SUGAR_CANE
                || block == Blocks.BAMBOO_SAPLING || block == Blocks.SUNFLOWER || block == Blocks.LILAC
                || block == Blocks.ROSE_BUSH || block == Blocks.PEONY;
    }

    static BlockState plantingState(ServerLevel level, BlockPos position, ItemStack seed) {
        var block = blockFor(seed);
        var state = block.defaultBlockState();
        if (block == Blocks.COCOA) {
            for (var direction : Direction.Plane.HORIZONTAL) {
                var candidate = state.setValue(BlockStateProperties.HORIZONTAL_FACING, direction);
                if (candidate.canSurvive(level, position)) return candidate;
            }
            return null;
        }
        if (block instanceof DoublePlantBlock && block != Blocks.PITCHER_CROP
                && (!available(level, position.above()) || !level.getBlockState(position.above()).isAir())) return null;
        return state.canSurvive(level, position) ? state : null;
    }

    static boolean collectible(ServerLevel level, BlockPos position, BlockState state, ItemStack seed) {
        var block = state.getBlock();
        var planted = blockFor(seed);
        if (block instanceof CropBlock crop) return block == planted && crop.isMaxAge(state);
        if (block == Blocks.NETHER_WART) return block == planted && state.getValue(NetherWartBlock.AGE) == 3;
        if (block == Blocks.SWEET_BERRY_BUSH) return block == planted && state.getValue(SweetBerryBushBlock.AGE) == 3;
        if (block == Blocks.COCOA) return block == planted && state.getValue(CocoaBlock.AGE) == 2;
        if (block == Blocks.PITCHER_CROP)
            return block == planted && state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.LOWER
                    && state.getValue(PitcherCropBlock.AGE) == 4;
        if (block == Blocks.CACTUS || block == Blocks.SUGAR_CANE || block == Blocks.BAMBOO) {
            boolean matches = block == planted || block == Blocks.BAMBOO && planted == Blocks.BAMBOO_SAPLING;
            return matches && available(level, position.below()) && level.getBlockState(position.below()).is(block);
        }
        if ((block == Blocks.MELON && planted == Blocks.MELON_STEM) || (block == Blocks.PUMPKIN && planted == Blocks.PUMPKIN_STEM)) {
            var stem = block == Blocks.MELON ? Blocks.ATTACHED_MELON_STEM : Blocks.ATTACHED_PUMPKIN_STEM;
            for (var direction : Direction.Plane.HORIZONTAL) {
                var adjacent = position.relative(direction);
                if (!available(level, adjacent)) continue;
                var neighbor = level.getBlockState(adjacent);
                if (neighbor.is(stem) && neighbor.getValue(BlockStateProperties.HORIZONTAL_FACING) == direction.getOpposite()) return true;
            }
            return false;
        }
        if (block instanceof DoublePlantBlock) return block == planted && state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.LOWER;
        if (block instanceof FlowerBlock) {
            return block == planted || CollectorBotany.seedsFor(block).map(seed::is).orElse(false);
        }
        return false;
    }

    static boolean available(ServerLevel level, BlockPos position) {
        return !level.isOutsideBuildHeight(position) && level.getWorldBorder().isWithinBounds(position) && level.hasChunkAt(position);
    }

    static boolean largePlanting(ItemStack seed) { return seed.is(Items.DARK_OAK_SAPLING); }

    private record TreeSpecies(String namespace, String trunk, String leaf) {
        private boolean log(BlockState state) {
            if (!state.is(BlockTags.LOGS)) return false;
            var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
            return id.getNamespace().equals(namespace) && (id.getPath().equals(trunk + "_log")
                    || id.getPath().equals(trunk + "_wood") || id.getPath().equals(trunk + "_stem")
                    || id.getPath().equals(trunk + "_hyphae"));
        }
        private boolean leaves(BlockState state) {
            if (!state.is(BlockTags.LEAVES) || state.hasProperty(LeavesBlock.PERSISTENT) && state.getValue(LeavesBlock.PERSISTENT))
                return false;
            var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
            return id.getNamespace().equals(namespace)
                    && (id.getPath().equals(leaf + "_leaves") || leaf.equals("azalea") && id.getPath().equals("flowering_azalea_leaves"));
        }
    }

    private static TreeSpecies species(ItemStack seed) {
        var id = BuiltInRegistries.BLOCK.getKey(blockFor(seed));
        String name = id.getPath();
        if (name.equals("azalea") || name.equals("flowering_azalea")) return new TreeSpecies(id.getNamespace(), "oak", "azalea");
        if (name.equals("mangrove_propagule")) return new TreeSpecies(id.getNamespace(), "mangrove", "mangrove");
        if (!name.endsWith("_sapling")) return null;
        String kind = name.substring(0, name.length() - "_sapling".length());
        return new TreeSpecies(id.getNamespace(), kind, kind);
    }

    static boolean root(ServerLevel level, BlockPos position, BlockState trunk, ItemStack seed) {
        var species = species(seed);
        if (species == null || !species.log(trunk) || !available(level, position.below()) || !available(level, position.above()))
            return false;
        var soil = level.getBlockState(position.below());
        return (plantingState(level, position, seed) != null || seed.is(Items.MANGROVE_PROPAGULE)
                && (soil.is(Blocks.MANGROVE_ROOTS) || soil.is(Blocks.MUDDY_MANGROVE_ROOTS)))
                && species.log(level.getBlockState(position.above()));
    }

    static List<TreePart> tree(ServerLevel level, BlockPos root, ItemStack seed, Predicate<BlockPos> allowed) {
        var species = species(seed);
        if (species == null) return List.of();
        var seen = new HashSet<BlockPos>();
        var logs = new ArrayList<TreePart>();
        Queue<BlockPos> next = new ArrayDeque<>();
        next.add(root);
        seen.add(root);
        while (!next.isEmpty()) {
            var position = next.remove();
            if (!available(level, position)) continue;
            var state = level.getBlockState(position);
            if (!species.log(state)) continue;
            if (!inCrown(position, root) || !allowed.test(position) || logs.size() >= LOG_LIMIT) return List.of();
            logs.add(new TreePart(position, state));
            for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                var neighbor = position.offset(dx, dy, dz);
                if (neighbor.getY() >= root.getY() && seen.add(neighbor)) next.add(neighbor);
            }
        }
        if (logs.size() < 2) return List.of();
        var leaves = canopy(level, root, species, logs, allowed, seen);
        if (leaves.isEmpty()) return List.of();
        logs.sort(Comparator.comparingInt((TreePart part) -> part.position().getY()).reversed());
        var result = new ArrayList<>(leaves);
        result.addAll(logs);
        return result;
    }

    private static List<TreePart> canopy(ServerLevel level, BlockPos root, TreeSpecies species,
            List<TreePart> logs, Predicate<BlockPos> allowed, Set<BlockPos> scratch) {
        var leaves = new ArrayList<TreePart>();
        var steps = new HashMap<BlockPos, Integer>();
        Queue<BlockPos> queue = new ArrayDeque<>();
        scratch.clear();
        for (var log : logs) {
            queue.add(log.position());
            steps.put(log.position(), 0);
            scratch.add(log.position());
        }
        while (!queue.isEmpty() && leaves.size() < LEAF_LIMIT) {
            var current = queue.remove();
            int step = steps.get(current);
            if (step == 6) continue;
            for (var direction : Direction.values()) {
                var next = current.relative(direction);
                if (!scratch.add(next) || !inCrown(next, root) || !available(level, next)) continue;
                var state = level.getBlockState(next);
                if (!species.leaves(state) || !allowed.test(next)) continue;
                // A nearer trunk outside this tree owns the leaf. Adjacent canopies may touch.
                if (state.hasProperty(LeavesBlock.DISTANCE) && state.getValue(LeavesBlock.DISTANCE) <= step) continue;
                leaves.add(new TreePart(next, state));
                if (leaves.size() == LEAF_LIMIT) break;
                steps.put(next, step + 1);
                queue.add(next);
            }
        }
        return leaves;
    }

    private static boolean inCrown(BlockPos position, BlockPos root) {
        return Math.abs(position.getX() - root.getX()) <= CROWN_RADIUS
                && Math.abs(position.getZ() - root.getZ()) <= CROWN_RADIUS
                && position.getY() >= root.getY() && position.getY() - root.getY() <= TREE_HEIGHT;
    }
}
