package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.platform.Events;
import com.mdk.cosmetic.platform.ChunkSerializationContext;
import net.minecraft.core.RegistryAccess;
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
public abstract class LevelChunkDataMixin implements ChunkSerializationContext {
    @Unique private CompoundTag mdk$originalTag;
    @Unique private ServerLevel mdk$sourceWorld;
    @Unique private ChunkAccess mdk$sourceChunk;

    @Override public void mdk$recordLoad(CompoundTag data) {
        mdk$originalTag = data;
    }

    @Override public void mdk$recordSave(ServerLevel world, ChunkAccess chunk) {
        mdk$sourceWorld = world;
        mdk$sourceChunk = chunk;
    }

    @Inject(method = "parse", at = @At("RETURN"))
    private static void mdk$parsed(LevelHeightAccessor height, net.minecraft.world.level.chunk.PalettedContainerFactory access, CompoundTag data,
                                   CallbackInfoReturnable<SerializableChunkData> result) {
        if (result.getReturnValue() != null) {
            ((ChunkSerializationContext) (Object) result.getReturnValue()).mdk$recordLoad(data);
        }
    }

    @Inject(method = "read", at = @At("RETURN"))
    private void mdk$load(ServerLevel level, PoiManager poi, RegionStorageInfo storage,
                          ChunkPos pos, CallbackInfoReturnable<ProtoChunk> result) {
        var original = mdk$originalTag;
        mdk$originalTag = null;
        Events.dispatch(new Events.ChunkDataEvent.Load(level, result.getReturnValue(),
                original == null ? new CompoundTag() : original));
    }

    @Inject(method = "copyOf", at = @At("RETURN"))
    private static void mdk$snapshot(ServerLevel level, ChunkAccess chunk,
                                     CallbackInfoReturnable<SerializableChunkData> result) {
        ((ChunkSerializationContext) (Object) result.getReturnValue()).mdk$recordSave(level, chunk);
    }

    @Inject(method = "write", at = @At("RETURN"))
    private void mdk$save(CallbackInfoReturnable<CompoundTag> result) {
        if (mdk$sourceWorld != null && mdk$sourceChunk != null) {
            Events.dispatch(new Events.ChunkDataEvent.Save(mdk$sourceWorld, mdk$sourceChunk, result.getReturnValue()));
            mdk$sourceWorld = null;
            mdk$sourceChunk = null;
        }
    }
}
