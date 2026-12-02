package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.CollectorVoidPortalController;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SerializableChunkData.class)
public abstract class ForgeVoidChunkLightingMixin {
    @Unique private static final String MDK_VOID_SKY = "mdkcosmetic:void_sky";
    @Unique private boolean mdk$voidSky;

    @Inject(method = "parse", at = @At("RETURN"))
    private static void mdk$readMarker(LevelHeightAccessor height, PalettedContainerFactory palettes, CompoundTag tag,
                                       CallbackInfoReturnable<SerializableChunkData> result) {
        if (result.getReturnValue() != null) {
            ((ForgeVoidChunkLightingMixin) (Object) result.getReturnValue()).mdk$voidSky = tag.getBooleanOr(MDK_VOID_SKY, false);
        }
    }

    @Inject(method = "read", at = @At("RETURN"))
    private void mdk$relight(ServerLevel level, PoiManager poi, RegionStorageInfo storage, ChunkPos pos,
                             CallbackInfoReturnable<ProtoChunk> result) {
        if (!mdk$voidSky && mdk$needsUpdate(level)) {
            result.getReturnValue().setLightCorrect(false);
            result.getReturnValue().markUnsaved();
        }
    }

    @Inject(method = "copyOf", at = @At("RETURN"))
    private static void mdk$capture(ServerLevel level, ChunkAccess chunk, CallbackInfoReturnable<SerializableChunkData> result) {
        ((ForgeVoidChunkLightingMixin) (Object) result.getReturnValue()).mdk$voidSky = mdk$needsUpdate(level) && chunk.isLightCorrect();
    }

    @Inject(method = "write", at = @At("RETURN"))
    private void mdk$writeMarker(CallbackInfoReturnable<CompoundTag> result) {
        if (mdk$voidSky) result.getReturnValue().putBoolean(MDK_VOID_SKY, true);
    }

    @Unique private static boolean mdk$needsUpdate(ServerLevel level) {
        return level.dimension().equals(CollectorVoidPortalController.VOID) && level.dimensionType().hasSkyLight();
    }
}
