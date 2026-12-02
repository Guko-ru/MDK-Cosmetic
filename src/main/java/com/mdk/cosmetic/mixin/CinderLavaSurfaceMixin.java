package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.CinderEffects;
import com.mdk.cosmetic.CinderRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Match the rendered lava surface; vanilla's half-block strider shelf submerges player boots. */
@Mixin(LiquidBlock.class)
public abstract class CinderLavaSurfaceMixin {
    @Inject(method="getCollisionShape",at=@At("HEAD"),cancellable=true)
    private void cinder$visibleSurface(BlockState state,BlockGetter world,BlockPos pos,CollisionContext context,CallbackInfoReturnable<VoxelShape> result){
        if (!(context instanceof EntityCollisionContext entityContext)
                || !(entityContext.getEntity() instanceof LivingEntity entity)
                || entity.isShiftKeyDown()
                || !CinderEffects.wears(entity, EquipmentSlot.FEET)
                || !entity.hasEffect(CinderRegistry.LAVA_WALK)) return;
        var fluid=state.getFluidState();
        if (!fluid.is(FluidTags.LAVA)) return;
        if(world.getFluidState(pos.above()).is(FluidTags.LAVA))return;
        var surface=Shapes.box(0,0,0,1,fluid.getHeight(world,pos),1);
        if(context.isAbove(surface,pos,true))result.setReturnValue(surface);
    }
}
