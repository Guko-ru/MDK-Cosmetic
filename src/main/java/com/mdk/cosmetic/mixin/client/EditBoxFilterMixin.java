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
    @Shadow private int maxLength;
    @Shadow private int cursorPos;
    @Shadow private int highlightPos;
    @Shadow public abstract String getValue();
    @Unique private Predicate<String> mdk$predicate;

    @Override public void mdk$filter(Predicate<String> filter) { mdk$predicate = filter; }

    @Inject(method = "setValue", at = @At("HEAD"), cancellable = true)
    private void mdk$replaceValue(String value, CallbackInfo callback) {
        if (mdk$predicate != null && !mdk$predicate.test(value)) callback.cancel();
    }

    @Inject(method = "insertText", at = @At("HEAD"), cancellable = true)
    private void mdk$insertText(String input, CallbackInfo callback) {
        if (mdk$predicate == null) return;
        int from = Math.min(cursorPos, highlightPos), to = Math.max(cursorPos, highlightPos);
        String previous = getValue();
        String text = StringUtil.filterText(input);
        int available = Math.max(0, maxLength - (previous.length() - to + from));
        String result = previous.substring(0, from) + text.substring(0, Math.min(text.length(), available))
                + previous.substring(to);
        if (!mdk$predicate.test(result)) callback.cancel();
    }
}
