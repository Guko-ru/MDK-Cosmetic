package com.mdk.cosmetic.client;

import com.mdk.cosmetic.mixin.client.GuiScissorStackAccessor;
import java.lang.reflect.Field;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;

/** Shares the active GUI scissor rectangle with in-game Wiki and JEI previews. */
final class NativeGuiClip {
    private static final Field SCISSOR_STACK = scissorField();

    private NativeGuiClip() {}

    private static Field scissorField() {
        try {
            var field = GuiGraphicsExtractor.class.getDeclaredField("scissorStack");
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException error) {
            throw new ExceptionInInitializerError(error);
        }
    }

    static ScreenRectangle current(GuiGraphicsExtractor graphics) {
        try {
            return ((GuiScissorStackAccessor) SCISSOR_STACK.get(graphics)).mdk$peek();
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
    }
}
