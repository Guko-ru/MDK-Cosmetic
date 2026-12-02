package com.mdk.cosmetic.platform;

import java.util.ArrayList;
import java.util.List;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** Mod-owned event contexts. Fabric callbacks and mixins dispatch these in original listener order. */
public final class Events {
    private Events() {}
    public static class Event {
        private boolean canceled;
        public boolean isCanceled(){return canceled;}
        public void setCanceled(boolean canceled){this.canceled=canceled;}
    }
    public static class EntityEvent extends Event {
        private final Entity entity;
        public EntityEvent(Entity entity){this.entity=entity;}
        public Entity getEntity(){return entity;}
    }
    public static class LivingEvent extends EntityEvent {
        public LivingEvent(LivingEntity entity){super(entity);}
        @Override public LivingEntity getEntity(){return (LivingEntity)super.getEntity();}
    }
    public static class PlayerEvent extends EntityEvent {
        public PlayerEvent(Player player){super(player);}
        @Override public Player getEntity(){return (Player)super.getEntity();}
        public static final class Clone extends PlayerEvent {
            private final Player original;
            public Clone(Player player,Player original){super(player);this.original=original;}
            public Player getOriginal(){return original;}
        }
        public static final class PlayerLoggedOutEvent extends PlayerEvent { public PlayerLoggedOutEvent(Player player) { super(player); } }
        public static final class PlayerChangedDimensionEvent extends PlayerEvent { public PlayerChangedDimensionEvent(Player player) { super(player); } }
        public static final class StartTracking extends PlayerEvent {
            private final Entity target;
            public StartTracking(Player player, Entity target) { super(player); this.target = target; }
            public Entity getTarget() { return target; }
        }
        public static final class PlayerLoggedInEvent extends PlayerEvent { public PlayerLoggedInEvent(Player p){super(p);} }
        public static final class PlayerRespawnEvent extends PlayerEvent { public PlayerRespawnEvent(Player p){super(p);} }
        public static final class ItemCraftedEvent extends PlayerEvent {
            private final ItemStack crafting;
            public ItemCraftedEvent(Player p,ItemStack crafting){super(p);this.crafting=crafting;}
            public ItemStack getCrafting(){return crafting;}
        }
        public static final class BreakSpeed extends PlayerEvent {
            private final BlockState state;
            private float speed;
            public BreakSpeed(Player p,BlockState state,float speed){super(p);this.state=state;this.speed=speed;}
            public BlockState getState(){return state;}
            public float getNewSpeed(){return speed;}
            public void setNewSpeed(float speed){this.speed=speed;}
        }
    }
    public static final class EntityJoinLevelEvent extends EntityEvent {
        private final boolean fromDisk;
        public EntityJoinLevelEvent(Entity e) { this(e, false); }
        public EntityJoinLevelEvent(Entity e, boolean fromDisk) { super(e); this.fromDisk = fromDisk; }
        public boolean loadedFromDisk() { return fromDisk; }
        public Level getLevel(){return getEntity().level();}
    }
    public static class EntityTickEvent extends EntityEvent {
        public EntityTickEvent(Entity e){super(e);}
        public static final class Post extends EntityTickEvent { public Post(Entity e){super(e);} }
    }
    public static class PlayerTickEvent extends PlayerEvent {
        public PlayerTickEvent(Player p){super(p);}
        public static final class Post extends PlayerTickEvent { public Post(Player p){super(p);} }
    }
    public static final class ServerTickEvent {
        public record Post(MinecraftServer getServer) {}
    }
    public static final class PlayerInteractEvent {
        public static final class RightClickBlock extends PlayerEvent {
            private final InteractionHand hand;
            private final BlockHitResult hit;
            private InteractionResult result = InteractionResult.PASS;
            private TriState useBlock = TriState.DEFAULT;
            private TriState useItem = TriState.DEFAULT;
            public RightClickBlock(Player player, InteractionHand hand, BlockHitResult hit) { super(player); this.hand = hand; this.hit = hit; }
            public InteractionHand getHand() { return hand; }
            public Level getLevel() { return getEntity().level(); }
            public BlockPos getPos() { return hit.getBlockPos(); }
            public Direction getFace() { return hit.getDirection(); }
            public BlockHitResult getHitVec() { return hit; }
            public ItemStack getItemStack() { return getEntity().getItemInHand(hand); }
            public InteractionResult getCancellationResult() { return result; }
            public void setCancellationResult(InteractionResult result) { this.result = result; }
            public TriState getUseItem() { return useItem; }
            public void setUseItem(TriState value) { this.useItem = value; }
            public TriState getUseBlock() { return useBlock; }
            public void setUseBlock(TriState value) { this.useBlock = value; }
        }
        public static final class LeftClickBlock extends PlayerEvent {
            public enum Action { START, STOP, ABORT, CLIENT_HOLD }
            private final BlockPos pos;
            private final Direction face;
            private final Action action;
            public LeftClickBlock(Player player, BlockPos pos, Direction face, Action action) {
                super(player);
                this.pos = pos;
                this.face = face;
                this.action = action;
            }
            public BlockPos getPos() { return pos; }
            public Direction getFace() { return face; }
            public Action getAction() { return action; }
            public Level getLevel() { return getEntity().level(); }
        }
        public static final class EntityInteract extends PlayerEvent {
            private final Entity target;
            private final InteractionHand hand;
            private InteractionResult result=InteractionResult.PASS;
            public EntityInteract(Player p,Entity target,InteractionHand hand){super(p);this.target=target;this.hand=hand;}
            public Entity getTarget(){return target;}
            public InteractionHand getHand(){return hand;}
            public InteractionResult getCancellationResult(){return result;}
            public void setCancellationResult(InteractionResult result){this.result=result;}
        }
    }
    public static final class LivingDropsEvent extends LivingEvent {
        private final DamageSource source;
        private final List<ItemEntity> drops;
        public LivingDropsEvent(LivingEntity e,DamageSource source,List<ItemEntity> drops){super(e);this.source=source;this.drops=drops;}
        public DamageSource getSource(){return source;}
        public List<ItemEntity> getDrops(){return drops;}
    }
    public static final class LivingDeathEvent extends LivingEvent {
        private final DamageSource source;
        public LivingDeathEvent(LivingEntity e,DamageSource source){super(e);this.source=source;}
        public DamageSource getSource(){return source;}
    }
    public static final class LivingFallEvent extends LivingEvent { public LivingFallEvent(LivingEntity e){super(e);} }
    public static final class LivingChangeTargetEvent extends LivingEvent {
        private LivingEntity target;
        public LivingChangeTargetEvent(LivingEntity e,LivingEntity target){super(e);this.target=target;}
        public LivingEntity getNewAboutToBeSetTarget(){return target;}
        public void setNewAboutToBeSetTarget(LivingEntity value) { target = value; }
    }
    public static final class LivingDamageEvent {
        public static final class Post extends LivingEvent {
            private final DamageSource source;
            private final float damage;
            public Post(LivingEntity entity, DamageSource source, float damage) {
                super(entity);
                this.source = source;
                this.damage = damage;
            }
            public DamageSource getSource() { return source; }
            public float getNewDamage() { return damage; }
        }
        public static final class Pre extends LivingEvent {
            private final DamageSource source; private float amount;
            public Pre(LivingEntity e,DamageSource source,float amount){super(e);this.source=source;this.amount=amount;}
            public DamageSource getSource(){return source;}
            public float getNewDamage(){return amount;}
            public void setNewDamage(float amount){this.amount=amount;}
        }
    }
    public static final class EntityInvulnerabilityCheckEvent extends EntityEvent {
        private final DamageSource source;private boolean invulnerable;
        public EntityInvulnerabilityCheckEvent(Entity e,DamageSource source,boolean original){super(e);this.source=source;invulnerable=original;}
        public DamageSource getSource(){return source;}
        public void setInvulnerable(boolean value){invulnerable=value;}
        public boolean isInvulnerable(){return invulnerable;}
    }
    public static final class ExplosionEvent {
        public record Detonate(Level getLevel,List<BlockPos> getAffectedBlocks) {}
    }
    public static final class BlockEvent {
        public static final class BreakEvent extends Event {
            private final Player player;
            private final BlockState state;
            private final LevelAccessor level;
            private final BlockPos pos;
            public BreakEvent(LevelAccessor level, BlockPos pos, BlockState state, Player player) {
                this.level = level;
                this.pos = pos;
                this.state = state;
                this.player = player;
            }
            public LevelAccessor getLevel() { return level; }
            public BlockPos getPos() { return pos; }
            public Player getPlayer(){return player;}
            public BlockState getState(){return state;}
        }
        public static final class EntityPlaceEvent extends Event {
            private final LevelAccessor level;
            private final BlockPos pos;
            public EntityPlaceEvent(LevelAccessor level, BlockPos pos) {
                this.level = level;
                this.pos = pos;
            }
            public LevelAccessor getLevel() { return level; }
            public BlockPos getPos() { return pos; }
        }
    }
    public static final class BlockDropsEvent extends Event {
        private final net.minecraft.server.level.ServerLevel getLevel;
        private final BlockState getState;
        private final Entity getBreaker;
        private final ItemStack getTool;
        private final BlockPos getPos;
        private final BlockEntity getBlockEntity;
        private final List<ItemEntity> getDrops;
        private int droppedExperience;

        public BlockDropsEvent(net.minecraft.server.level.ServerLevel level, BlockState state, BlockEntity blockEntity, Entity breaker,
                               ItemStack tool, BlockPos pos, List<ItemEntity> drops, int droppedExperience) {
            this.getLevel = level;
            this.getState = state;
            this.getBreaker = breaker;
            this.getTool = tool;
            this.getPos = pos;
            this.getBlockEntity = blockEntity;
            this.getDrops = drops;
            this.droppedExperience = droppedExperience;
        }
        public net.minecraft.server.level.ServerLevel getLevel() { return getLevel; }
        public BlockState getState() { return getState; }
        public Entity getBreaker() { return getBreaker; }
        public ItemStack getTool() { return getTool; }
        public BlockPos getPos() { return getPos; }
        public BlockEntity getBlockEntity() { return getBlockEntity; }
        public List<ItemEntity> getDrops() { return getDrops; }
        public int getDroppedExperience() { return droppedExperience; }
        public void setDroppedExperience(int value) { droppedExperience = value; }
    }
    public static final class ItemEntityPickupEvent {
        public record Post(Player getPlayer,ItemStack getOriginalStack,ItemStack getCurrentStack) {}
    }
    public static final class ItemAttributeModifierEvent {
        private final ItemStack stack;private final List<ItemAttributeModifiers.Entry> entries;
        public ItemAttributeModifierEvent(ItemStack stack,ItemAttributeModifiers original){this.stack=stack;this.entries=new ArrayList<>(original.modifiers());}
        public ItemStack getItemStack(){return stack;}
        public void addModifier(Holder<Attribute> attribute,AttributeModifier modifier,EquipmentSlotGroup slot){entries.add(new ItemAttributeModifiers.Entry(attribute,modifier,slot));}
        public ItemAttributeModifiers result(boolean show){return new ItemAttributeModifiers(List.copyOf(entries),show);}
    }

    public record ItemTooltipEvent(ItemStack getItemStack, List<net.minecraft.network.chat.Component> getToolTip) {}

    public record BuildCreativeModeTabContentsEvent(ResourceKey<net.minecraft.world.item.CreativeModeTab> getTabKey,
            java.util.function.Consumer<net.minecraft.world.level.ItemLike> output) {
        public void accept(net.minecraft.world.level.ItemLike item) { output.accept(item); }
    }

    public static final FabricEventBus BUS = new FabricEventBus();

    public static <E> E dispatch(E event) {
        return BUS.post(event);
    }

    public record RegisterCommandsEvent(CommandDispatcher<CommandSourceStack> getDispatcher) {}

    public static final class EntityLeaveLevelEvent extends EntityEvent {
        public EntityLeaveLevelEvent(Entity entity) { super(entity); }
        public Level getLevel() { return getEntity().level(); }
    }

    public static final class EntityTravelToDimensionEvent extends EntityEvent {
        private final ResourceKey<Level> dimension;
        public EntityTravelToDimensionEvent(Entity entity, ResourceKey<Level> dimension) {
            super(entity);
            this.dimension = dimension;
        }
        public ResourceKey<Level> getDimension() { return dimension; }
    }

    public static final class LivingIncomingDamageEvent extends LivingEvent {
        private final DamageSource source;
        private float amount;
        public LivingIncomingDamageEvent(LivingEntity entity, DamageSource source, float amount) {
            super(entity);
            this.source = source;
            this.amount = amount;
        }
        public DamageSource getSource() { return source; }
        public float getAmount() { return amount; }
        public void setAmount(float amount) { this.amount = amount; }
    }

    public static final class LivingKnockBackEvent extends LivingEvent {
        public LivingKnockBackEvent(LivingEntity entity) { super(entity); }
    }

    public static final class LivingExperienceDropEvent extends LivingEvent {
        private int amount;
        public LivingExperienceDropEvent(LivingEntity entity, int amount) {
            super(entity);
            this.amount = amount;
        }
        public int getDroppedExperience() { return amount; }
        public void setDroppedExperience(int value) { this.amount = value; }
    }

    public static final class LivingEquipmentChangeEvent extends LivingEvent {
        private final EquipmentSlot slot;
        private final ItemStack from, to;
        public LivingEquipmentChangeEvent(LivingEntity entity, EquipmentSlot slot, ItemStack from, ItemStack to) {
            super(entity);
            this.slot = slot;
            this.from = from;
            this.to = to;
        }
        public EquipmentSlot getSlot() { return slot; }
        public ItemStack getFrom() { return from; }
        public ItemStack getTo() { return to; }
    }

    public static final class LivingConversionEvent {
        private LivingConversionEvent() {}
        public static final class Pre extends LivingEvent {
            public Pre(LivingEntity entity) { super(entity); }
        }
    }

    public static final class MobDespawnEvent extends LivingEvent {
        public enum Result { DEFAULT, DENY, ALLOW }
        private Result result = Result.DEFAULT;
        public MobDespawnEvent(Mob mob) { super(mob); }
        @Override public Mob getEntity() { return (Mob) super.getEntity(); }
        public Result getResult() { return result; }
        public void setResult(Result value) { result = value; }
    }

    public static final class AttackEntityEvent extends PlayerEvent {
        private final Entity target;
        public AttackEntityEvent(Player player, Entity target) {
            super(player);
            this.target = target;
        }
        public Entity getTarget() { return target; }
    }

    public static final class SweepAttackEvent extends PlayerEvent {
        private final Entity target;
        private boolean sweeping;
        public SweepAttackEvent(Player player, Entity target, boolean sweeping) {
            super(player);
            this.target = target;
            this.sweeping = sweeping;
        }
        public Entity getTarget() { return target; }
        public boolean isSweeping() { return sweeping; }
        public void setSweeping(boolean value) { sweeping = value; }
    }

    public static class PlayerContainerEvent extends PlayerEvent {
        private final AbstractContainerMenu container;
        private PlayerContainerEvent(Player player, AbstractContainerMenu container) {
            super(player);
            this.container = container;
        }
        public AbstractContainerMenu getContainer() { return container; }
        public static final class Open extends PlayerContainerEvent {
            public Open(Player player, AbstractContainerMenu container) { super(player, container); }
        }
        public static final class Close extends PlayerContainerEvent {
            public Close(Player player, AbstractContainerMenu container) { super(player, container); }
        }
    }

    public static final class PlayerRespawnPositionEvent extends PlayerEvent {
        private TeleportTransition transition;
        public PlayerRespawnPositionEvent(Player player, TeleportTransition transition) {
            super(player);
            this.transition = transition;
        }
        public TeleportTransition getDimensionTransition() { return transition; }
        public void setDimensionTransition(TeleportTransition value) { this.transition = value; }
    }

    public static final class LevelTickEvent {
        private LevelTickEvent() {}
        public record Post(Level getLevel) {}
    }

    public static final class LevelEvent {
        private LevelEvent() {}
        public record Unload(Level getLevel) {}
    }

    public record ServerStoppingEvent(MinecraftServer getServer) {}
    public record ServerStoppedEvent(MinecraftServer getServer) {}

    public static class ChunkEvent {
        private final LevelAccessor level;
        private final ChunkAccess chunk;
        protected ChunkEvent(LevelAccessor level, ChunkAccess chunk) { this.level = level; this.chunk = chunk; }
        public LevelAccessor getLevel() { return level; }
        public ChunkAccess getChunk() { return chunk; }
        public static final class Load extends ChunkEvent {
            private final boolean newChunk;
            public Load(LevelAccessor level, ChunkAccess chunk, boolean newChunk) {
                super(level, chunk);
                this.newChunk = newChunk;
            }
            public boolean isNewChunk() { return newChunk; }
        }
        public static final class Unload extends ChunkEvent {
            public Unload(LevelAccessor level, ChunkAccess chunk) { super(level, chunk); }
        }
    }

    public static class ChunkDataEvent extends ChunkEvent {
        private final CompoundTag data;
        protected ChunkDataEvent(LevelAccessor level, ChunkAccess chunk, CompoundTag data) {
            super(level, chunk);
            this.data = data;
        }
        public CompoundTag getData() { return data; }
        public static final class Load extends ChunkDataEvent {
            public Load(LevelAccessor level, ChunkAccess chunk, CompoundTag data) { super(level, chunk, data); }
        }
        public static final class Save extends ChunkDataEvent {
            public Save(LevelAccessor level, ChunkAccess chunk, CompoundTag data) { super(level, chunk, data); }
        }
    }

    public record VanillaGameEvent(Level getLevel, Holder<GameEvent> getVanillaEvent, Vec3 getEventPosition, Entity getCause) {}
    public record SleepFinishedTimeEvent(Level getLevel, long getNewTime) {}

    public static final class PistonEvent {
        private PistonEvent() {}
        public static final class Pre extends Event {
            private final Level level;
            private final BlockPos pos;
            private final Direction direction;
            private final PistonStructureResolver resolver;
            public Pre(Level level, BlockPos pos, Direction direction, PistonStructureResolver resolver) {
                this.level = level;
                this.pos = pos;
                this.direction = direction;
                this.resolver = resolver;
            }
            public Level getLevel() { return level; }
            public BlockPos getPos() { return pos; }
            public Direction getDirection() { return direction; }
            public PistonStructureResolver getStructureHelper() { return resolver; }
        }
    }

}
