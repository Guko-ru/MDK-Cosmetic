package com.mdk.cosmetic;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.level.BlockEvent;




/** Stable meteor relic: the Collector pickaxe is the only survival harvesting tool. */

public final class CollectorMeteorBlock extends Block implements com.mdk.cosmetic.platform.ForgeLegacyRemoval {

    @Override public void mdk$onRemoval(BlockState s,net.minecraft.world.level.Level l,BlockPos p,BlockState next,boolean moving){

        if(!l.isClientSide()&&!s.is(next.getBlock())&&!CollectorShip.moving()){var c=CollectorResonanceData.nearby(l,p);if(c!=null)c.assembly().removedMeteor(p);}

    }

    @Override protected net.minecraft.world.InteractionResult useItemOn(net.minecraft.world.item.ItemStack stack,BlockState s,net.minecraft.world.level.Level l,BlockPos p,Player player,net.minecraft.world.InteractionHand hand,net.minecraft.world.phys.BlockHitResult hit){

        var c=CollectorResonanceData.nearby(l,p);return c!=null&&c.assembly().index(p,hit.getDirection())>=0?net.minecraft.world.InteractionResult.SUCCESS:net.minecraft.world.InteractionResult.TRY_WITH_EMPTY_HAND;

    }

    public CollectorMeteorBlock(Properties props) { super(props); }



    @Override public float getDestroyProgress(BlockState state, Player player, BlockGetter world, BlockPos pos) {

        if (!player.getAbilities().instabuild && !player.getMainHandItem().is(MDKCosmetic.COLLECTOR_PICKAXE.get()))

            return 0.0F;

        return super.getDestroyProgress(state, player, world, pos);

    }



    public static boolean onBreak(BlockEvent.BreakEvent event) {
        boolean canceled = false;
        listener: {
            if (!event.getState().is(MDKCosmetic.COLLECTOR_METEOR_BLOCK.get())) break listener;
    
            Player player = event.getPlayer();
    
            if (player != null && !player.getAbilities().instabuild
    
                    && !player.getMainHandItem().is(MDKCosmetic.COLLECTOR_PICKAXE.get()))
    
                canceled = true;
    
        
        }
        return canceled;
    }

    @Override public void animateTick(net.minecraft.world.level.block.state.BlockState state,net.minecraft.world.level.Level level,net.minecraft.core.BlockPos pos,net.minecraft.util.RandomSource random){CollectorResonanceData.ambient(level,pos,random,true);}

}

