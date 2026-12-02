package com.mdk.cosmetic;

import java.util.function.BooleanSupplier;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

/** Opens real server inventories using a distance check against the corresponding moving deck. */
final class CollectorShipAccess {
    private record Session(BlockEntity entity,Level level,BlockPos pos,AbstractContainerMenu menu,BooleanSupplier reachable){}
    private static final WeakHashMap<Player,Session> SESSIONS=new WeakHashMap<>();
    private static final WeakHashMap<Player,DeckInventory> OPEN=new WeakHashMap<>();
    private CollectorShipAccess() {}

    /** Uses the original live block and actual held item, with no inventory or block-entity copies. */
    static boolean use(ServerPlayer player,ServerLevel backing,BlockPos at,InteractionHand hand,BlockHitResult hit,BooleanSupplier accessible){
        if(player.isSpectator() || !player.isAlive() || !backing.hasChunkAt(at) || !accessible.getAsBoolean())return false;
        var state=backing.getBlockState(at);
        if(!state.getBlock().isEnabled(backing.enabledFeatures()))return false;
        var entity=backing.getBlockEntity(at);
        BooleanSupplier live=()->CollectorShipInteraction.outside(accessible::getAsBoolean) && backing.hasChunkAt(at)
                && (entity==null ? backing.getBlockState(at).is(state.getBlock()) : backing.getBlockEntity(at)==entity);
        var oldMenu=player.containerMenu;
        boolean used=CollectorShipInteraction.call(CollectorShipWorkshop.at(backing,at),player,()->{
            var event=new net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock(player,hand,at,hit);
            if(net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock.BUS.post(event))return event.getCancellationResult().consumesAction();
            var stack=player.getItemInHand(hand);
            var criterion=stack.copy();
            var context=new net.minecraft.world.item.context.UseOnContext(backing,player,hand,stack,hit);
            boolean wrench=player.mayBuild() && !stack.isEmpty() && !player.getCooldowns().isOnCooldown(stack)
                    && event.getUseItem()!=net.minecraftforge.common.util.Result.DENY
                    && (stack.is(WRENCHES) || net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(CREATE_WRENCH));
            if(wrench){
                var first=stack.onItemUseFirst(context);
                if(first!=net.minecraft.world.InteractionResult.PASS)return first.consumesAction();
            }
            if(event.getUseBlock()==net.minecraftforge.common.util.Result.DENY)return wrench && useTool(player,stack,context);
            boolean holding=!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty();
            if(event.getUseBlock()!=net.minecraftforge.common.util.Result.ALLOW && player.isSecondaryUseActive() && holding
                    && !(player.getMainHandItem().doesSneakBypassUse(backing,at,player)
                    && player.getOffhandItem().doesSneakBypassUse(backing,at,player)))return wrench && useTool(player,stack,context);
            // Keep distance-aware wrappers for native containers and the memory terminal.
            if(!wrench && hand==InteractionHand.MAIN_HAND && open(player,backing,at,()->CollectorShipInteraction.outside(accessible::getAsBoolean))){
                net.minecraft.advancements.triggers.CriteriaTriggers.DEFAULT_BLOCK_USE.trigger(player,at);
                return true;
            }
            var itemResult=state.useItemOn(stack,backing,player,hand,hit);
            if(itemResult.consumesAction()){
                net.minecraft.advancements.triggers.CriteriaTriggers.ITEM_USED_ON_BLOCK.trigger(player,at,criterion);
                return true;
            }
            if(itemResult==InteractionResult.TRY_WITH_EMPTY_HAND && hand==InteractionHand.MAIN_HAND
                    && state.useWithoutItem(backing,player,hit).consumesAction()){
                net.minecraft.advancements.triggers.CriteriaTriggers.DEFAULT_BLOCK_USE.trigger(player,at);
                return true;
            }
            return wrench && useTool(player,stack,context);
        });
        if(player.containerMenu!=oldMenu)
            SESSIONS.put(player,new Session(entity,backing,at.immutable(),player.containerMenu,live));
        return used;
    }

    private static final net.minecraft.resources.Identifier CREATE_WRENCH=
            net.minecraft.resources.Identifier.fromNamespaceAndPath("create","wrench");
    private static final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> WRENCHES=
            net.minecraft.tags.ItemTags.create(net.minecraft.resources.Identifier.fromNamespaceAndPath("c","tools/wrench"));
    private static boolean useTool(ServerPlayer player,ItemStack tool,net.minecraft.world.item.context.UseOnContext context){
        int count=tool.getCount();
        var result=tool.useOn(context);
        if(player.isCreative())tool.setCount(count);
        return result.consumesAction();
    }

    static void clear(net.minecraft.server.MinecraftServer server){
        SESSIONS.keySet().removeIf(player->player instanceof ServerPlayer actor && actor.level().getServer()==server);
        OPEN.keySet().removeIf(player->player instanceof ServerPlayer actor && actor.level().getServer()==server);
    }

    /**
     * The caller validates access to the actual vessel, including dimension, ownership and position on each check.
     * The backing level only supplies live block and inventory data.
     */
    static boolean open(ServerPlayer player, ServerLevel backing, BlockPos at, BooleanSupplier accessible) {
        if (player.isSpectator() || !player.isAlive() || !backing.hasChunkAt(at) || !accessible.getAsBoolean()) return false;

        var state = backing.getBlockState(at);
        var entity = backing.getBlockEntity(at);
        BooleanSupplier live = () -> accessible.getAsBoolean() && backing.hasChunkAt(at)
                && (entity == null ? backing.getBlockState(at).is(state.getBlock()) : backing.getBlockEntity(at) == entity);
        if (entity instanceof CollectorLinkBlockEntity link) return openLink(player, link, live);
        if (entity instanceof CollectorMemoryCoreBlockEntity core) {
            var center = CollectorMemoryStructure.soulCenter(at);
            for (var side : Direction.Plane.HORIZONTAL) {
                var neighbor = center.relative(side);
                if (!backing.hasChunkAt(neighbor)) continue;
                if (backing.getBlockEntity(neighbor) instanceof CollectorLinkBlockEntity link && link.memoryCore() == core)
                    return openLink(player, link, () -> live.getAsBoolean() && backing.hasChunkAt(neighbor)
                            && backing.getBlockEntity(neighbor) == link && link.memoryCore() == core);
            }
            return false;
        }
        if (state.is(Blocks.CRAFTING_TABLE)) {
            var access = ContainerLevelAccess.create(backing, at);
            boolean opened = openMenu(player, new SimpleMenuProvider((id, inventory, actor) ->
                    new CraftingMenu(id, inventory, access) {
                        @Override public boolean stillValid(Player viewer) { return valid(viewer, player, live); }
                    }, Component.translatable("container.crafting")));
            if (opened) player.awardStat(Stats.INTERACT_WITH_CRAFTING_TABLE);
            return opened;
        }
        if (!(entity instanceof BaseContainerBlockEntity container) || !container.canOpen(player)) return false;
        if (container instanceof ChestBlockEntity chest && state.getBlock() instanceof ChestBlock block) {
            ChestBlockEntity other = null;
            if (state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
                var second = at.relative(ChestBlock.getConnectedDirection(state));
                if (!backing.hasChunkAt(second) || !backing.getBlockState(second).is(block)
                        || !(backing.getBlockEntity(second) instanceof ChestBlockEntity pair) || !pair.canOpen(player)) return false;
                other = pair;
            }
            Container real = ChestBlock.getContainer(block, state, backing, at, false);
            if (real == null || real.getContainerSize() != (other == null ? 27 : 54)) return false;
            var companion = other;
            BooleanSupplier chestLive = companion == null ? live : () -> live.getAsBoolean()
                    && backing.hasChunkAt(companion.getBlockPos()) && backing.getBlockEntity(companion.getBlockPos()) == companion;
            var inventory = new DeckInventory(real, player, chestLive);
            var title = chest.hasCustomName() || companion == null ? chest.getDisplayName()
                    : companion.hasCustomName() ? companion.getDisplayName() : Component.translatable("container.chestDouble");
            var provider = new SimpleMenuProvider((id, items, actor) -> {
                chest.unpackLootTable(player);
                if (companion != null) companion.unpackLootTable(player);
                return companion == null ? ChestMenu.threeRows(id, items, inventory) : ChestMenu.sixRows(id, items, inventory);
            }, title);
            boolean opened = openMenu(player, provider);
            if (opened) player.awardStat(block == Blocks.TRAPPED_CHEST ? Stats.TRIGGER_TRAPPED_CHEST : Stats.OPEN_CHEST);
            return opened;
        }
        var inventory = new DeckInventory(container, player, live);
        var title = container.getDisplayName();
        return switch (container) {
            case BarrelBlockEntity barrel -> openMenu(player, new SimpleMenuProvider((id, items, actor) -> {
                barrel.unpackLootTable(player);
                return ChestMenu.threeRows(id, items, inventory);
            }, title));
            case HopperBlockEntity hopper -> openMenu(player, new SimpleMenuProvider((id, items, actor) ->
                    new HopperMenu(id, items, inventory), title));
            case DispenserBlockEntity dispenser -> openMenu(player, new SimpleMenuProvider((id, items, actor) ->
                    new DispenserMenu(id, items, inventory), title));
            case ShulkerBoxBlockEntity shulker -> !shulker.isClosed() || canOpenShulker(backing, at, shulker)
                    ? openMenu(player, new SimpleMenuProvider((id, items, actor) -> {
                        shulker.unpackLootTable(player);
                        return new ShulkerBoxMenu(id, items, inventory);
                    }, title)) : false;
            default -> {
                if(!openMenu(player,container))yield false;
                SESSIONS.put(player,new Session(container,backing,at.immutable(),player.containerMenu,live));
                yield true;
            }
        };
    }
    private static Session currentSession(Player player){
        if(!(player instanceof ServerPlayer))return null;
        var session=SESSIONS.get(player);
        if(session!=null && player.containerMenu!=session.menu()){
            SESSIONS.remove(player);
            return null;
        }
        return session;
    }
    static Boolean valid(BlockEntity container,Player player){
        var session=currentSession(player);
        if(session==null || session.entity()!=container)return null;
        return player.isAlive() && !player.isSpectator() && session.reachable().getAsBoolean();
    }
    static Boolean valid(ContainerLevelAccess access,Player player){
        var session=currentSession(player);
        if(session==null)return null;
        // ContainerLevelAccess wraps its callback result in Optional.of.
        boolean onDeck=access.evaluate((level,pos)->session.level()==level && session.pos().equals(pos),false);
        if(!onDeck)return null;
        return player.isAlive() && !player.isSpectator() && session.reachable().getAsBoolean();
    }
    static int viewers(Container container){
        int count=0;
        for(var entry:OPEN.entrySet()){
            var opened=entry.getValue();
            if(opened.stillValid(entry.getKey()) && (opened.target()==container
                    || opened.target() instanceof net.minecraft.world.CompoundContainer combined && combined.contains(container)))count++;
        }
        return count;
    }

    private static boolean canOpenShulker(ServerLevel backing, BlockPos at, ShulkerBoxBlockEntity shulker) {
        var facing = shulker.getBlockState().getValue(net.minecraft.world.level.block.ShulkerBoxBlock.FACING);
        var next = at.relative(facing);
        return backing.hasChunkAt(next) && backing.getBlockState(next).getCollisionShape(backing, next).isEmpty();
    }

    private static boolean openLink(ServerPlayer player, CollectorLinkBlockEntity link, BooleanSupplier live) {
        if (!link.canOpen(player)) return false;
        var inventory = new DeckInventory(link, player, live);
        return openMenu(player, new SimpleMenuProvider((id, items, actor) ->
                new CollectorLinkMenu(id, items, inventory, link.data, link), link.getDisplayName()));
    }

    private static boolean openMenu(ServerPlayer player, MenuProvider provider) {
        return player.openMenu(provider).isPresent();
    }

    private static boolean valid(Player viewer, ServerPlayer owner, BooleanSupplier supplier) {
        return viewer == owner && viewer.isAlive() && !viewer.isSpectator() && supplier.getAsBoolean();
    }

    /** Preserves each original container's limits, slot rules and opening hooks. */
    private record DeckInventory(Container target, ServerPlayer owner, BooleanSupplier live) implements Container {
        @Override public int getContainerSize() { return target.getContainerSize(); }
        @Override public boolean isEmpty() { return target.isEmpty(); }
        @Override public ItemStack getItem(int slot) { return target.getItem(slot); }
        @Override public ItemStack removeItem(int slot, int count) { return target.removeItem(slot, count); }
        @Override public ItemStack removeItemNoUpdate(int slot) { return target.removeItemNoUpdate(slot); }
        @Override public void setItem(int slot, ItemStack item) { target.setItem(slot, item); }
        @Override public int getMaxStackSize() { return target.getMaxStackSize(); }
        @Override public int getMaxStackSize(ItemStack item) { return target.getMaxStackSize(item); }
        @Override public void setChanged() { target.setChanged(); }
        @Override public boolean stillValid(Player viewer) { return valid(viewer, owner, live); }
        @Override public void startOpen(net.minecraft.world.entity.ContainerUser viewer) { target.startOpen(viewer); if (viewer instanceof Player player) OPEN.put(player,this); }
        @Override public void stopOpen(net.minecraft.world.entity.ContainerUser viewer) { target.stopOpen(viewer); if (viewer instanceof Player player) OPEN.remove(player,this); }
        @Override public boolean canPlaceItem(int slot, ItemStack item) { return target.canPlaceItem(slot, item); }
        @Override public boolean canTakeItem(Container destination, int slot, ItemStack item) {
            return target.canTakeItem(destination, slot, item);
        }
        @Override public void clearContent() { target.clearContent(); }
    }
}
