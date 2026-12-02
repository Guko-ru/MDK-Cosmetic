package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.platform.ForgeBlockData;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockEntity.class)
abstract class ForgeBlockDataMixin implements ForgeBlockData {
    @Unique private static final String MDK_DATA = "NeoForgeData";
    @Unique private CompoundTag mdk$persistentBlockData = new CompoundTag();

    @Override
    public CompoundTag mdk$blockData() {
        return mdk$persistentBlockData;
    }

    @Inject(method = "saveWithoutMetadata(Lnet/minecraft/world/level/storage/ValueOutput;)V", at = @At("RETURN"))
    private void mdk$saveData(ValueOutput output, CallbackInfo callback) {
        if (!mdk$persistentBlockData.isEmpty()) output.store(MDK_DATA, CompoundTag.CODEC, mdk$persistentBlockData.copy());
    }

    @Inject(method = "loadWithComponents", at = @At("HEAD"))
    private void mdk$loadData(ValueInput input, CallbackInfo callback) {
        mdk$persistentBlockData = input.read(MDK_DATA, CompoundTag.CODEC).orElseGet(CompoundTag::new).copy();
    }
}
