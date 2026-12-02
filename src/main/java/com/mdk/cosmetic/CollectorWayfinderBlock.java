package com.mdk.cosmetic;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;




public final class CollectorWayfinderBlock extends Block implements EntityBlock, com.mdk.cosmetic.platform.ForgeLegacyRemoval {

    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 12);

    // Old saves and one-block structures keep their footprint until a player places a full obelisk.

    public static final int COMPACT = 12;

    public final int axis;

    private static final VoxelShape[] SHAPES = new VoxelShape[13];



    static {

        for (int part = 0; part < 12; part++) {

            int x = (part % 2) * 16, z = (part / 2 % 2) * 16, y = part / 4 * 16;

            VoxelShape shape = Shapes.empty();

            for (var band : new int[][]{{0,3,0},{3,6,2},{6,8,4},{8,11,5},{11,30,7},

                    {30,33,6},{33,36,7},{36,39,8},{39,42,10},{42,45,12},{45,48,14}}) {

                int lower = Math.max(y, band[0]), upper = Math.min(y + 16, band[1]);

                int r = band[2];

                if (lower < upper) shape = Shapes.or(shape, box(Math.max(x,r)-x, lower-y, Math.max(z,r)-z,

                        Math.min(x+16,32-r)-x, upper-y, Math.min(z+16,32-r)-z));

            }

            SHAPES[part] = shape.optimize();

        }

        SHAPES[COMPACT] = box(2.5, 0, 2.5, 13.5, 16, 13.5);

    }



    public CollectorWayfinderBlock(int axis, Properties properties) {

        super(properties);

        this.axis = axis;

        registerDefaultState(stateDefinition.any().setValue(PART, COMPACT));

    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) { builder.add(PART); }

    @Override protected MapCodec<? extends Block> codec(){return simpleCodec(p -> new CollectorWayfinderBlock(axis,p));}

    @Override public float getExplosionResistance(BlockState s,BlockGetter l,BlockPos p,net.minecraft.world.level.Explosion e){return Float.POSITIVE_INFINITY;}

    public static BlockPos base(BlockPos pos, int part) {

        return part == COMPACT ? pos : pos.offset(-(part % 2), -(part / 4), -(part / 2 % 2));

    }

    static BlockPos at(BlockPos base, int part) { return base.offset(part % 2, part / 4, part / 2 % 2); }

    @Override protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext ctx){return SHAPES[s.getValue(PART)];}

    @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){

        return s.getValue(PART) % 12 == 0 ? new CollectorWayfinderBlockEntity(p,s) : null;

    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {

        var level = context.getLevel();

        var player = context.getPlayer();

        for (int part = 0; part < 12; part++) {

            var pos = at(context.getClickedPos(),part);

            var state = defaultBlockState().setValue(PART,part);

            if (!level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)

                    || !level.getBlockState(pos).canBeReplaced() || !level.isUnobstructed(state,pos,CollisionContext.empty())

                    || player != null && (!level.mayInteract(player,pos) || !player.mayUseItemAt(pos,Direction.UP,context.getItemInHand()))) return null;

        }

        return defaultBlockState().setValue(PART,0);

    }

    @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity actor,ItemStack stack) {

        if (level.isClientSide() || state.getValue(PART) != 0) return;

        for(int i=1;i<12;i++) level.setBlock(at(pos,i),state.setValue(PART,i),Block.UPDATE_ALL);

        if(actor instanceof ServerPlayer player && level.getBlockEntity(pos) instanceof CollectorWayfinderBlockEntity be) be.bind(player);

    }

    @Override public void mdk$onRemoval(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving) {

        int part = state.getValue(PART);

        if (!level.isClientSide() && !next.is(this) && part != COMPACT && !CollectorShip.moving()) {

            BlockPos origin = base(pos,part);

            if (part == 0) {

                for (int i=1;i<12;i++) {

                    var other=at(origin,i);

                    var segment=level.getBlockState(other);

                    if(segment.is(this) && segment.getValue(PART)==i) level.removeBlock(other,false);

                }

            } else {

                var root=level.getBlockState(origin);

                if(root.is(this) && root.getValue(PART)==0) level.removeBlock(origin,false);

            }

        }

        

    }

    @Override public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(Level level,BlockState state,net.minecraft.world.level.block.entity.BlockEntityType<T> type) {

        if(level.isClientSide() || axis!=3 || type!=CollectorDevices.BE.get() || state.getValue(PART)%12!=0) return null;

        return (world,pos,s,entity)->{if((world.getGameTime()+pos.asLong())%40==0 && entity instanceof CollectorWayfinderBlockEntity be)be.refresh();};

    }

    private void open(Level l,BlockPos p,BlockState s,Player player) {

        if(player instanceof ServerPlayer server && l.getBlockEntity(base(p,s.getValue(PART))) instanceof CollectorWayfinderBlockEntity be) {

            be.bind(server);

            server.openMenu(be);

        }

    }

    @Override protected InteractionResult useItemOn(ItemStack stack,BlockState s,Level l,BlockPos p,Player player,InteractionHand hand,BlockHitResult hit){

        if(hand!=InteractionHand.MAIN_HAND)return InteractionResult.TRY_WITH_EMPTY_HAND;

        open(l,p,s,player);return InteractionResult.SUCCESS;

    }

    @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player player,BlockHitResult hit){

        open(l,p,s,player);return (l.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME);

    }

}

