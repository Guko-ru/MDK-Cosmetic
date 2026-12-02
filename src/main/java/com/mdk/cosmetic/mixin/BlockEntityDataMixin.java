package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.platform.PersistentData;
import com.mdk.cosmetic.platform.VisualBlockEntity;
import com.mdk.cosmetic.platform.LegacyValues;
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
public abstract class BlockEntityDataMixin implements PersistentData {
    @Unique private CompoundTag mdk$persistentData = new CompoundTag();

    @Override public CompoundTag mdk$getPersistentData() {
        return mdk$persistentData;
    }

    @Inject(method = {"loadWithComponents", "loadCustomOnly"}, at = @At("HEAD"), cancellable = true)
    private void mdk$restore(ValueInput input, CallbackInfo callback) {
        var self = (BlockEntity) (Object) this;
        if (input.getBooleanOr(VisualBlockEntity.UPDATE_MARKER, false) && self instanceof VisualBlockEntity visuals
                && self.getLevel() != null && self.getLevel().isClientSide()) {
            visuals.handleUpdateTag(LegacyValues.read(input), input.lookup());
            callback.cancel();
            return;
        }
        mdk$persistentData = PersistentData.load(input);
    }

    @Inject(method = {"saveWithoutMetadata(Lnet/minecraft/world/level/storage/ValueOutput;)V", "saveCustomOnly(Lnet/minecraft/world/level/storage/ValueOutput;)V"}, at = @At("RETURN"))
    private void mdk$store(ValueOutput output, CallbackInfo callback) {
        PersistentData.save(output, mdk$persistentData);
    }
}
