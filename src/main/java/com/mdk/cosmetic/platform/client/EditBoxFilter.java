package com.mdk.cosmetic.platform.client;

import java.util.function.Predicate;
import net.minecraft.client.gui.components.EditBox;

/** Validates numeric fields before the native edit box commits keyboard or pasted text. */
public interface EditBoxFilter {
    void mdk$setFilter(Predicate<String> filter);

    static void set(EditBox box, Predicate<String> filter) {
        ((EditBoxFilter) box).mdk$setFilter(filter);
    }
}

