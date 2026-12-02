package com.mdk.cosmetic.client;

import java.util.function.Predicate;
import net.minecraft.client.gui.components.EditBox;

public interface EditBoxFilter {
    void mdk$filter(Predicate<String> predicate);

    static void set(EditBox box, Predicate<String> predicate) {
        ((EditBoxFilter) box).mdk$filter(predicate);
    }
}
