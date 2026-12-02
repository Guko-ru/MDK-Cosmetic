package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.client.EditBoxFilter;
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
abstract class EditBoxFilterMixin implements EditBoxFilter {
    @Shadow private int cursorPos;
    @Shadow private int highlightPos;
    @Shadow private int maxLength;
    @Shadow private String value;
    @Unique private Predicate<String> mdk$predicate;

    @Override public void mdk$filter(Predicate<String> predicate) {
        mdk$predicate = predicate;
    }

    @Inject(method = "setValue", at = @At("HEAD"), cancellable = true)
    private void mdk$validateValue(String next, CallbackInfo callback) {
        if (mdk$predicate != null && !mdk$predicate.test(next)) callback.cancel();
    }

    @Inject(method = "insertText", at = @At("HEAD"), cancellable = true)
    private void mdk$validateInsertion(String incoming, CallbackInfo callback) {
        if (mdk$predicate == null) return;
        int start = Math.min(cursorPos, highlightPos);
        int finish = Math.max(cursorPos, highlightPos);
        int limit = maxLength - value.length() + finish - start;
        if (limit <= 0) return;
        String text = StringUtil.filterText(incoming);
        if (text.length() > limit) {
            if (Character.isHighSurrogate(text.charAt(limit - 1))) limit--;
            text = text.substring(0, limit);
        }
        if (!mdk$predicate.test(value.substring(0, start) + text + value.substring(finish))) callback.cancel();
    }
}
