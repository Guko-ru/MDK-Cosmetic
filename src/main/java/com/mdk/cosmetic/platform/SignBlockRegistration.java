package com.mdk.cosmetic.platform;

import com.mdk.cosmetic.mixin.SignBlockEntityTypeAccessor;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class SignBlockRegistration {
    private SignBlockRegistration() {}

    public static void allow(BlockEntityType<?> type, Block... blocks) {
        var state = (SignBlockEntityTypeAccessor) (Object) type;
        var expanded = new HashSet<>(state.mdk$validBlocks());
        Collections.addAll(expanded, blocks);
        state.mdk$validBlocks(Set.copyOf(expanded));
    }
}
