package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.platform.ItemPropertiesAccess;
import com.mdk.cosmetic.platform.RegistryContext;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Item.Properties.class)
public abstract class ItemPropertiesMixin implements ItemPropertiesAccess {
    @Unique private Integer mdk$durability;

    @Override public Integer mdk$originalDurability() { return mdk$durability; }

    @Inject(method = "component", at = @At("HEAD"))
    private void mdk$recordDurability(DataComponentType<?> type, Object value,
            CallbackInfoReturnable<Item.Properties> callback) {
        if (type == DataComponents.MAX_DAMAGE) mdk$durability = (Integer) value;
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void mdk$id(CallbackInfo callback) { RegistryContext.applyItem((Item.Properties) (Object) this); }
}
