package com.mdk.cosmetic;

import net.minecraft.nbt.CompoundTag;

/** The fluid already in a chamber, including operations interrupted by pausing or saving. */
final class CollectorExtractionBatch {
    final int mode, recipe;
    int phase, first, second, result, worked;

    CollectorExtractionBatch(int mode, int recipe) {
        this.mode = mode;
        this.recipe = recipe;
        phase = mode == CollectorExtractor.EXTRACT ? CollectorExtractor.PROCESSING : CollectorExtractor.INTAKE;
    }
    private CollectorExtractCatalog.Blend blend() { return CollectorExtractCatalog.BLENDS.get(recipe); }
    String firstId() { return mode == CollectorExtractor.MIX ? blend().first() : resultId(); }
    String secondId() { return mode == CollectorExtractor.MIX ? blend().second() : ""; }
    String resultId() {
        return mode == CollectorExtractor.EXTRACT ? CollectorExtractCatalog.EXTRACTS.get(recipe).id() : blend().liquid().id();
    }
    int firstTarget() {
        return switch (mode) {
            case CollectorExtractor.MIX -> CollectorExtractCatalog.MIX_INPUT;
            case CollectorExtractor.BOTTLE -> CollectorExtractCatalog.BOTTLE_COST;
            case CollectorExtractor.HARDEN, CollectorExtractor.REFINE -> CollectorExtractCatalog.SOLID_COST;
            default -> 0;
        };
    }
    int secondTarget() { return mode == CollectorExtractor.MIX ? CollectorExtractCatalog.MIX_INPUT : 0; }
    int resultTarget() {
        return mode == CollectorExtractor.EXTRACT ? CollectorExtractCatalog.YIELD
                : mode == CollectorExtractor.MIX ? CollectorExtractCatalog.MIX_OUTPUT : firstTarget();
    }
    int processingTicks() { return mode == CollectorExtractor.MIX ? 40 : 20; }
    net.minecraft.world.item.ItemStack item() {
        return switch (mode) {
            case CollectorExtractor.BOTTLE -> blend().potion();
            case CollectorExtractor.REFINE -> new net.minecraft.world.item.ItemStack(CollectorExtractCatalog.refinedItem(blend().solid()));
            default -> new net.minecraft.world.item.ItemStack(CollectorEssenceIndustry.element(blend().solid()));
        };
    }
    int progress() {
        return switch (phase) {
            case CollectorExtractor.INTAKE -> 500 * (first + second) / Math.max(1, firstTarget() + secondTarget());
            case CollectorExtractor.PROCESSING -> 500 + 200 * Math.min(worked, processingTicks()) / processingTicks();
            case CollectorExtractor.OUTGOING -> 700 + 300 * (resultTarget() - result) / resultTarget();
            case CollectorExtractor.DELIVERY -> 950;
            default -> 0;
        };
    }
    CompoundTag save() {
        var tag = new CompoundTag();
        tag.putInt("Mode", mode);
        tag.putString("Liquid", resultId());
        tag.putInt("Phase", phase);
        tag.putInt("First", first);
        tag.putInt("Second", second);
        tag.putInt("Result", result);
        tag.putInt("Worked", worked);
        return tag;
    }
    static CollectorExtractionBatch load(CompoundTag tag) {
        int mode = tag.getIntOr("Mode", 0);
        if (mode < CollectorExtractor.EXTRACT || mode > CollectorExtractor.REFINE) return null;
        var catalog = mode == CollectorExtractor.EXTRACT ? CollectorExtractCatalog.EXTRACTS
                : CollectorExtractCatalog.BLENDS.stream().map(CollectorExtractCatalog.Blend::liquid).toList();
        String id = tag.getStringOr("Liquid", "");
        int recipe = -1;
        for (int i = 0; i < catalog.size(); i++) {
            if (catalog.get(i).id().equals(id)) { recipe = i; break; }
        }
        if (recipe < 0) return null;
        int phase = tag.getIntOr("Phase", 0);
        boolean producesFluid = mode == CollectorExtractor.EXTRACT || mode == CollectorExtractor.MIX;
        if (phase < CollectorExtractor.INTAKE || phase > CollectorExtractor.DELIVERY
                || mode == CollectorExtractor.EXTRACT && phase == CollectorExtractor.INTAKE
                || phase == CollectorExtractor.DELIVERY && producesFluid
                || phase == CollectorExtractor.OUTGOING && !producesFluid) return null;
        var batch = new CollectorExtractionBatch(mode, recipe);
        batch.phase = phase;
        batch.first = Math.clamp(tag.getIntOr("First", 0), 0, batch.firstTarget());
        batch.second = Math.clamp(tag.getIntOr("Second", 0), 0, batch.secondTarget());
        batch.result = Math.clamp(tag.getIntOr("Result", 0), 0, batch.resultTarget());
        batch.worked = Math.clamp(tag.getIntOr("Worked", 0), 0, batch.processingTicks());
        return batch;
    }
}
