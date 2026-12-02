package com.mdk.cosmetic;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;
import com.mdk.cosmetic.platform.RegistryEntry;
import com.mdk.cosmetic.platform.RegistryBatch;

public final class MysteryBlocks {
    private MysteryBlocks() {}
    public static final List<RegistryEntry<Item,BlockItem>> CREATIVE_ITEMS=new ArrayList<>();
    private static final List<RegistryEntry<Block,? extends Block>> BLOCKS=new ArrayList<>();
    private static RegistryEntry<Item,BlockItem> white;
    private static RegistryEntry<BlockEntityType<?>,BlockEntityType<Skin>> entity;

    public static void register(RegistryBatch<Block> blocks,RegistryBatch<Item> items,RegistryBatch<BlockEntityType<?>> entities) {
        String[] dyes={"white","orange","magenta","light_blue","yellow","lime","pink","gray","light_gray","cyan","purple","blue","brown","green","red","black"};
        for(String color:dyes) {
            String base=color+"_mystery_block";
            var full=blocks.register(base,() -> new Cube(properties()));
            var slab=blocks.register(color+"_mystery_slab",() -> new Slab(properties()));
            var stairs=blocks.register(color+"_mystery_stairs",() -> new Stairs(full.get().defaultBlockState(),properties()));
            BLOCKS.add(full); BLOCKS.add(slab); BLOCKS.add(stairs);
            var fullItem=items.<BlockItem>register(base,() -> new FaceItem(full.get()));
            CREATIVE_ITEMS.add(fullItem);
            CREATIVE_ITEMS.add(items.register(color+"_mystery_stairs",() -> new FaceItem(stairs.get())));
            CREATIVE_ITEMS.add(items.register(color+"_mystery_slab",() -> new FaceItem(slab.get())));
            registerShape(blocks,items,color+"_mystery_trapdoor",() -> new Trapdoor(properties().noOcclusion()));
            registerShape(blocks,items,color+"_mystery_fence",() -> new Fence(properties()));
            registerShape(blocks,items,color+"_mystery_carpet",() -> new Carpet(properties()));
            registerShape(blocks,items,color+"_mystery_door",() -> new Door(properties().noOcclusion()));
            registerShape(blocks,items,color+"_mystery_button",() -> new Button(properties().noCollision()));
            registerShape(blocks,items,color+"_mystery_pressure_plate",() -> new Plate(properties().noCollision()));
            if(color.equals("white"))white=fullItem;
        }
        entity=entities.register("mystery_skin",() -> new BlockEntityType<>(Skin::new, java.util.Set.copyOf(BLOCKS.stream().map(RegistryEntry::get).toList())));
    }

    private static void registerShape(RegistryBatch<Block> blocks,RegistryBatch<Item> items,String name,
                                      java.util.function.Supplier<Block> factory) {
        var block=blocks.register(name,factory);
        BLOCKS.add(block);
        CREATIVE_ITEMS.add(items.register(name,() -> block.get() instanceof Door ? new DoorItem(block.get()) : new FaceItem(block.get())));
    }

    private static net.minecraft.world.level.block.state.BlockBehaviour.Properties properties() {
        return net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).strength(2.2F,6F);
    }
    public static Item whiteBlockItem() {return white.get();}
    public static boolean isMystery(Block block) {return block instanceof Surface;}
    public record Attachment(int radius,boolean isStatic) {
        public static final Attachment DEFAULT=new Attachment(1,false);
        public Attachment {radius=Math.clamp(radius,1,5);}
        static Attachment read(CompoundTag tag) {
            return new Attachment(tag.getIntOr("MDKAttachmentRadius", 0),tag.getBooleanOr("MDKStaticAttachment", false));
        }
        void write(CompoundTag tag) {
            if(radius==1)tag.remove("MDKAttachmentRadius"); else tag.putInt("MDKAttachmentRadius",radius);
            if(isStatic)tag.putBoolean("MDKStaticAttachment",true); else tag.remove("MDKStaticAttachment");
        }
    }
    public static Attachment attachment(ItemStack stack) {
        var data=stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        return data==null ? Attachment.DEFAULT : Attachment.read(data.copyTag());
    }
    public static void configure(ItemStack stack,int radius,boolean isStatic) {
        net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA,stack,
                new Attachment(radius,isStatic)::write);
    }
    public static int radius(BlockGetter level,BlockPos pos) {
        return level.getBlockEntity(pos) instanceof Skin skin ? skin.radius() : 1;
    }
    public static boolean isStatic(BlockGetter level,BlockPos pos) {
        return level.getBlockEntity(pos) instanceof Skin skin && skin.isStatic();
    }
    public static int shape(Block block) {
        if(block instanceof SlabBlock)return 1;
        if(block instanceof StairBlock)return 2;
        if(block instanceof TrapDoorBlock)return 3;
        if(block instanceof FenceBlock)return 4;
        if(block instanceof CarpetBlock)return 5;
        if(block instanceof DoorBlock)return 6;
        if(block instanceof ButtonBlock)return 7;
        if(block instanceof BasePressurePlateBlock)return 8;
        // Some mods implement an independent block class and advertise its family only through vanilla tags.
        var state=block.defaultBlockState();
        if(state.is(BlockTags.SLABS))return 1;
        if(state.is(BlockTags.STAIRS))return 2;
        if(state.is(BlockTags.TRAPDOORS))return 3;
        if(state.is(BlockTags.FENCES))return 4;
        if(state.is(BlockTags.WOOL_CARPETS))return 5;
        if(state.is(BlockTags.DOORS))return 6;
        if(state.is(BlockTags.BUTTONS))return 7;
        if(state.is(BlockTags.PRESSURE_PLATES))return 8;
        return 0;
    }
    public static boolean compatible(Block block,int shape) {
        if(isMystery(block) || shape(block)!=shape)return false;
        var state=block.defaultBlockState();
        return state.getRenderShape()==RenderShape.MODEL && (shape!=0 || state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE,BlockPos.ZERO));
    }

    public static Block skin(ItemStack stack) {
        var data=stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        return data==null ? null : skin(data.copyTag());
    }
    private static Block skin(CompoundTag tag) {
        var key=Identifier.tryParse(tag.getStringOr("MDKMysterySkin", ""));
        return key==null ? null : BuiltInRegistries.BLOCK.getOptional(key).orElse(null);
    }
    public static void skin(ItemStack stack,Block block) {
        net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA,stack,tag -> write(tag,block));
    }
    private static void write(CompoundTag tag,Block block) {
        if(block==null)tag.remove("MDKMysterySkin");
        else tag.putString("MDKMysterySkin",BuiltInRegistries.BLOCK.getKey(block).toString());
    }

    private static void place(Level level,BlockPos pos,ItemStack stack,LivingEntity placer) {
        var face=skin(stack);
        var attachment=attachment(stack);
        var owner=placer instanceof Player ? placer.getUUID() : null;
        if(level.getBlockEntity(pos) instanceof Skin tile && (tile.face!=face || !tile.attachment.equals(attachment) || !java.util.Objects.equals(tile.owner,owner))
                && (face==null || compatible(face,shape(tile.getBlockState().getBlock())))) {
            tile.face=face;
            tile.attachment=attachment;
            tile.owner=owner;
            tile.setChanged();
            var state=tile.getBlockState();
            level.sendBlockUpdated(pos,state,state,Block.UPDATE_CLIENTS);
        }
    }

    private static List<ItemStack> drops(List<ItemStack> drops,Block block,LootParams.Builder builder) {
        if(builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof Skin tile) {
            for(var stack:drops)if(stack.is(block.asItem())){
                if(tile.face!=null)skin(stack,tile.face);
                if(!tile.attachment.equals(Attachment.DEFAULT))configure(stack,tile.radius(),tile.isStatic());
            }
        }
        return drops;
    }

    private interface Surface extends EntityBlock,net.minecraftforge.common.extensions.IForgeBlock {
        @Override default BlockEntity newBlockEntity(BlockPos pos,BlockState state) {return new Skin(pos,state);}
        default ItemStack copySkin(net.minecraft.world.level.LevelReader level,BlockPos pos,BlockState state,boolean includeData) {
            var stack=new ItemStack(state.getBlock());
            if(level.getBlockEntity(pos) instanceof Skin tile) {
                if(tile.face!=null)skin(stack,tile.face);
                if(!tile.attachment.equals(Attachment.DEFAULT))configure(stack,tile.radius(),tile.isStatic());
            }
            return stack;
        }
    }
    private static final class Cube extends Block implements Surface {
        @Override protected ItemStack getCloneItemStack(net.minecraft.world.level.LevelReader level,BlockPos pos,BlockState state,boolean includeData) {
            return copySkin(level,pos,state,includeData);
        }
        Cube(Properties props){super(props);}
        @Override public void setPlacedBy(Level l,BlockPos p,BlockState s,LivingEntity who,ItemStack stack){place(l,p,stack,who);}
        @Override public List<ItemStack> getDrops(BlockState s,LootParams.Builder b){return drops(super.getDrops(s,b),this,b);}
    }
    private static final class Slab extends SlabBlock implements Surface {
        @Override protected ItemStack getCloneItemStack(net.minecraft.world.level.LevelReader level,BlockPos pos,BlockState state,boolean includeData) {
            return copySkin(level,pos,state,includeData);
        }
        Slab(Properties props){super(props);}
        @Override protected boolean canBeReplaced(BlockState state,net.minecraft.world.item.context.BlockPlaceContext ctx) {
            if(ctx.getItemInHand().is(asItem()) && ctx.getLevel().getBlockEntity(ctx.getClickedPos()) instanceof Skin tile
                    && (tile.face!=skin(ctx.getItemInHand()) || !tile.attachment.equals(attachment(ctx.getItemInHand()))))return false;
            return super.canBeReplaced(state,ctx);
        }
        @Override public void setPlacedBy(Level l,BlockPos p,BlockState s,LivingEntity who,ItemStack stack){place(l,p,stack,who);}
        @Override public List<ItemStack> getDrops(BlockState s,LootParams.Builder b){return drops(super.getDrops(s,b),this,b);}
    }
    private static final class Stairs extends StairBlock implements Surface {
        @Override protected ItemStack getCloneItemStack(net.minecraft.world.level.LevelReader level,BlockPos pos,BlockState state,boolean includeData) {
            return copySkin(level,pos,state,includeData);
        }
        Stairs(BlockState base,Properties props){super(base,props);}
        @Override public void setPlacedBy(Level l,BlockPos p,BlockState s,LivingEntity who,ItemStack stack){place(l,p,stack,who);}
        @Override public List<ItemStack> getDrops(BlockState s,LootParams.Builder b){return drops(super.getDrops(s,b),this,b);}
    }

    private static final class Trapdoor extends TrapDoorBlock implements Surface {
        @Override protected ItemStack getCloneItemStack(net.minecraft.world.level.LevelReader level,BlockPos pos,BlockState state,boolean includeData) {
            return copySkin(level,pos,state,includeData);
        }
        Trapdoor(Properties props){super(BlockSetType.OAK,props);}
    }
    private static final class Fence extends FenceBlock implements Surface {
        @Override protected ItemStack getCloneItemStack(net.minecraft.world.level.LevelReader level,BlockPos pos,BlockState state,boolean includeData) {
            return copySkin(level,pos,state,includeData);
        }
        Fence(Properties props){super(props);}
    }
    private static final class Carpet extends CarpetBlock implements Surface {
        @Override protected ItemStack getCloneItemStack(net.minecraft.world.level.LevelReader level,BlockPos pos,BlockState state,boolean includeData) {
            return copySkin(level,pos,state,includeData);
        }
        Carpet(Properties props){super(props);}
    }
    private static final class Door extends DoorBlock implements Surface {
        @Override protected ItemStack getCloneItemStack(net.minecraft.world.level.LevelReader level,BlockPos pos,BlockState state,boolean includeData) {
            return copySkin(level,pos,state,includeData);
        }
        Door(Properties props){super(BlockSetType.OAK,props);}
        @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity who,ItemStack stack) {
            super.setPlacedBy(level,pos,state,who,stack);
            place(level,pos,stack,who);
            place(level,pos.above(),stack,who);
        }
    }
    private static final class Button extends ButtonBlock implements Surface {
        @Override protected ItemStack getCloneItemStack(net.minecraft.world.level.LevelReader level,BlockPos pos,BlockState state,boolean includeData) {
            return copySkin(level,pos,state,includeData);
        }
        Button(Properties props){super(BlockSetType.OAK,30,props);}
    }
    private static final class Plate extends PressurePlateBlock implements Surface {
        @Override protected ItemStack getCloneItemStack(net.minecraft.world.level.LevelReader level,BlockPos pos,BlockState state,boolean includeData) {
            return copySkin(level,pos,state,includeData);
        }
        Plate(Properties props){super(BlockSetType.OAK,props);}
    }

    private static InteractionResult openSkins(Level level,Player player,InteractionHand hand) {
        if(player instanceof ServerPlayer server)MysterySkins.open(server,hand);
        return InteractionResult.SUCCESS.heldItemTransformedTo(player.getItemInHand(hand));
    }

    private static final class FaceItem extends BlockItem {
        FaceItem(Block block){super(block,new Item.Properties());}
        @Override public InteractionResult use(Level level,Player player,InteractionHand hand) {
            return openSkins(level,player,hand);
        }
        @Override public net.minecraft.world.InteractionResult place(net.minecraft.world.item.context.BlockPlaceContext context) {
            var stack = context.getItemInHand().copy();
            var pos = context.getClickedPos();
            var result = super.place(context);
            if (result.consumesAction()) MysteryBlocks.place(context.getLevel(), pos, stack, context.getPlayer());
            return result;
        }
    }

    private static final class DoorItem extends DoubleHighBlockItem {
        DoorItem(Block block){super(block,new Item.Properties());}
        @Override public InteractionResult use(Level level,Player player,InteractionHand hand) {
            return openSkins(level,player,hand);
        }
    }

    public static final class Skin extends BlockEntity {
        public static final ModelProperty<Block> MODEL=new ModelProperty<>();
        private Block face;
        private Attachment attachment=Attachment.DEFAULT;
        private java.util.UUID owner;
        public java.util.UUID placedOwner(){return owner;}
        public Block face(){return face;}
        public int radius(){return attachment.radius();}
        public boolean isStatic(){return attachment.isStatic();}
        Skin(BlockPos pos,BlockState state){super(entity.get(),pos,state);}
        @Override protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag tag = new CompoundTag();
        HolderLookup.Provider access = getLevel() == null ? net.minecraft.core.RegistryAccess.EMPTY : getLevel().registryAccess();
super.saveAdditional(output);saveSkin(tag);
        com.mdk.cosmetic.platform.LegacyValues.write(output, tag);
    }
        @Override protected void loadAdditional(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);
        HolderLookup.Provider access = input.lookup();
super.loadAdditional(input);read(tag);}
        private void saveSkin(CompoundTag tag) {
            write(tag,face);attachment.write(tag);
            if(owner!=null)tag.store("MDKPlacedOwner", net.minecraft.core.UUIDUtil.CODEC,owner);
        }
        private void read(CompoundTag tag) {
            owner=tag.read("MDKPlacedOwner", net.minecraft.core.UUIDUtil.CODEC).isPresent() ? tag.read("MDKPlacedOwner", net.minecraft.core.UUIDUtil.CODEC).orElse(null) : null;
            var candidate=skin(tag);
            face=candidate!=null && compatible(candidate,shape(getBlockState().getBlock())) ? candidate : null;
            attachment=Attachment.read(tag);
        }
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider access) {var tag=new CompoundTag();saveSkin(tag);return tag;}
        /** Detached render copies have no matching block in the physical client world's chunk. */
        public void readShipVisual(CompoundTag tag){read(tag);}
        @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
        @Override public void handleUpdateTag(net.minecraft.world.level.storage.ValueInput input,HolderLookup.Provider access) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);
            read(tag); requestModelDataUpdate();
            if(level!=null)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_ALL);
        }
        @Override public void onDataPacket(net.minecraft.network.Connection connection,net.minecraft.world.level.storage.ValueInput input,HolderLookup.Provider access) {
            handleUpdateTag(input,access);
        }
        @Override public ModelData getModelData(){return face==null ? ModelData.EMPTY : ModelData.builder().with(MODEL,face).build();}
    }
}

