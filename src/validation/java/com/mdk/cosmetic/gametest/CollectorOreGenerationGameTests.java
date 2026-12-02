package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorGeology;
import com.mdk.cosmetic.MDKCosmetic;
import com.mojang.serialization.JsonOps;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mdkcosmetic_industry_validation")
@PrefixGameTestTemplate(false)
public final class CollectorOreGenerationGameTests {
    @GameTest(template = "automation_empty", timeoutTicks = 160)
    public static void allEightOresUseRegisteredGenerationAndTools(GameTestHelper game) {
        var world = game.getLevel();
        var registries = world.registryAccess();
        var features = registries.registryOrThrow(Registries.PLACED_FEATURE);
        var biomes = registries.registryOrThrow(Registries.BIOME);
        var generator = world.getChunkSource().getGenerator();
        var center = game.absolutePos(new BlockPos(6, 160, 6));
        var actor = AutomationGameTests.player(game, center);
        actor.getAbilities().instabuild = false;
        var ops = RegistryOps.create(JsonOps.INSTANCE, registries);

        for (var ore : CollectorGeology.Ore.values()) {
            var key = ResourceKey.create(Registries.PLACED_FEATURE,
                    ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID, "geology/" + ore.id));
            var feature = features.getHolderOrThrow(key).value();
            var selectedBiome = switch (ore) {
                case SPHALERITE -> Biomes.BADLANDS;
                case CINNABAR -> Biomes.DRIPSTONE_CAVES;
                case NETHER_PYRITE -> Biomes.NETHER_WASTES;
                case VOID_OPAL -> Biomes.END_HIGHLANDS;
                default -> Biomes.PLAINS;
            };
            var opposite = selectedBiome == Biomes.NETHER_WASTES ? Biomes.PLAINS : Biomes.NETHER_WASTES;
            require(biomes.getHolderOrThrow(selectedBiome).value().getGenerationSettings().hasFeature(feature)
                            && !biomes.getHolderOrThrow(opposite).value().getGenerationSettings().hasFeature(feature),
                    ore.id + " is installed in the real biome generation settings and excluded from the wrong dimension");
            var serialized = PlacedFeature.DIRECT_CODEC.encodeStart(ops, feature).getOrThrow()
                    .getAsJsonObject().getAsJsonArray("placement");
            var height = serialized.get(2).getAsJsonObject().getAsJsonObject("height");
            require(height.getAsJsonObject("min_inclusive").get("absolute").getAsInt() == ore.minY
                            && height.getAsJsonObject("max_inclusive").get("absolute").getAsInt() == ore.maxY,
                    ore.id + " registers both documented height bounds");
            var chance = serialized.get(0).getAsJsonObject();
            require(chance.get(ore.attempts > 0 ? "count" : "chance").getAsInt() == Math.abs(ore.attempts),
                    ore.id + " registers the documented count or chance");
            var placement = new PlacementContext(world, generator, Optional.of(feature));
            if (ore.attempts > 0) {
                require(feature.placement().getFirst().getPositions(placement, RandomSource.create(29), center).count() == ore.attempts,
                        ore.id + " count filter yields one candidate per attempt");
            } else {
                var random = RandomSource.create(71023);
                long attempts = 0;
                for (int i = 0; i < 4096; i++) attempts += feature.placement().getFirst().getPositions(placement, random, center).count();
                require(Math.abs(attempts / 4096D - 1D / -ore.attempts) < .03,
                        ore.id + " rare filter samples at the configured probability");
            }
            var host = switch (ore) {
                case NETHER_PYRITE -> Blocks.NETHERRACK;
                case VOID_OPAL -> Blocks.END_STONE;
                case CINNABAR, WOLFRAMITE, ASTRAL_BERYL -> Blocks.DEEPSLATE;
                default -> Blocks.STONE;
            };
            var low = center.offset(-5, -3, -5);
            var high = center.offset(5, 3, 5);
            for (var at : BlockPos.betweenClosed(low, high)) world.setBlock(at, host.defaultBlockState(), Block.UPDATE_CLIENTS);
            // The flat test world supplies no underground terrain. Exercise the registered ore feature in a controlled host.
            for (int i = 0; i < 12; i++) {
                if (feature.feature().value().place(world, generator, RandomSource.create(203 + i), center)) break;
            }
            BlockPos deposit = null;
            for (var at : BlockPos.betweenClosed(low, high)) if (world.getBlockState(at).is(ore.block())) {
                deposit = at.immutable();
                break;
            }
            require(deposit != null, ore.id + " generates a vein in its matching host rock");
            var oreState = world.getBlockState(deposit);
            var pickaxes = java.util.List.of(Items.WOODEN_PICKAXE, Items.STONE_PICKAXE, Items.IRON_PICKAXE,
                    Items.DIAMOND_PICKAXE, Items.NETHERITE_PICKAXE, MDKCosmetic.COLLECTOR_PICKAXE.get());
            var wrong = new ItemStack(pickaxes.get(ore.tier - 1));
            var right = new ItemStack(pickaxes.get(ore.tier));
            if (ore.tier < 5) require(!wrong.isCorrectToolForDrops(oreState), ore.id + " rejects the preceding mining tier");
            else {
                actor.setItemInHand(InteractionHand.MAIN_HAND, wrong);
                require(oreState.getDestroyProgress(actor, world, deposit) == 0
                                && Block.getDrops(oreState, world, deposit, null, actor, wrong).isEmpty(),
                        ore.id + " rejects netherite on both the physical mining and loot paths");
            }
            actor.setItemInHand(InteractionHand.MAIN_HAND, right);
            var loot = Block.getDrops(oreState, world, deposit, null, actor, right);
            require(right.isCorrectToolForDrops(oreState) && oreState.getDestroyProgress(actor, world, deposit) > 0
                            && loot.size() == 1 && loot.getFirst().is(ore.raw()),
                    ore.id + " uses its documented tool and drops the correct raw mineral");
        }
        game.succeed();
    }

    private static void require(boolean condition, String description) {
        if (!condition) throw new GameTestAssertException(description);
    }
}
