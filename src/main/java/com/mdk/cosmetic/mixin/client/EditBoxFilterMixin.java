package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.platform.client.EditBoxFilter;
import java.util.function.Predicate;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.util.StringUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EditBox.class)
public abstract class EditBoxFilterMixin implements EditBoxFilter {
    @Shadow private int cursorPos;
    @Shadow private int highlightPos;
    @Shadow private int maxLength;
    @Shadow public abstract String getValue();

    @Unique private Predicate<String> mdk$filter;

    @Override public void mdk$setFilter(Predicate<String> filter) {
        mdk$filter = filter;
    }

    @Inject(method = "setValue", at = @At("HEAD"), cancellable = true)
    private void mdk$checkValue(String value, CallbackInfo callback) {
        if (mdk$filter != null && !mdk$filter.test(value)) callback.cancel();
    }

    @Inject(method = "insertText", at = @At("HEAD"), cancellable = true)
    private void mdk$checkInsertion(String text, CallbackInfo callback) {
        if (mdk$filter == null) return;
        var existing = getValue();
        int start = Math.min(cursorPos, highlightPos);
        int end = Math.max(cursorPos, highlightPos);
        int capacity = Math.max(0, maxLength - existing.length() + end - start);
        var inserted = StringUtil.filterText(text);
        if (inserted.length() > capacity) inserted = inserted.substring(0, capacity);
        if (!mdk$filter.test(existing.substring(0, start) + inserted + existing.substring(end))) {
            callback.cancel();
        }
    }
}

