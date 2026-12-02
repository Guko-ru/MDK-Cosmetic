package com.mdk.cosmetic.mixin;

import java.util.Optional;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Older level.dat files retain the VOID preset's single, formerly shared island-and-arena override. */
@Mixin(FlatLevelSource.class)
abstract class LegacyVoidStructureSetsMixin {
    @ModifyExpressionValue(method="createState",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/levelgen/flat/FlatLevelGeneratorSettings;structureOverrides()Ljava/util/Optional;"))
    private Optional<HolderSet<StructureSet>> mdk$includeSavedVoidArena(
            Optional<HolderSet<StructureSet>> overrides, HolderLookup<StructureSet> sets, RandomState random, long seed) {
        if (overrides.isEmpty() || overrides.get().size()!=1) return overrides;
        var existing=overrides.get().get(0);
        if (!existing.is(ResourceKey.create(Registries.STRUCTURE_SET,ResourceLocation.fromNamespaceAndPath("mdkcosmetic","void_islands")))) return overrides;
        var settings=((FlatLevelSource)(Object)this).settings();
        var layers=settings.getLayersInfo();
        if (!settings.getBiome().is(Biomes.THE_VOID) || layers.size()!=1 || layers.getFirst().getHeight()!=1
                || !layers.getFirst().getBlockState().isAir()) return overrides;
        var arena=sets.get(ResourceKey.create(Registries.STRUCTURE_SET,ResourceLocation.fromNamespaceAndPath("mdkcosmetic","void_arenas")));
        if (arena.isEmpty()) return overrides;
        return Optional.of(HolderSet.direct(existing,arena.get()));
    }
}
