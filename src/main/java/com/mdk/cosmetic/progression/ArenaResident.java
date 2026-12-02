package com.mdk.cosmetic.progression;



import com.mdk.cosmetic.CollectorArmorTiers;

import net.minecraft.core.BlockPos;

import net.minecraft.nbt.CompoundTag;

import net.minecraft.network.chat.Component;

import net.minecraft.network.syncher.*;

import net.minecraft.server.level.ServerLevel;

import net.minecraft.server.level.ServerPlayer;

import net.minecraft.world.damagesource.DamageSource;

import net.minecraft.sounds.SoundEvent;

import net.minecraft.world.InteractionHand;

import net.minecraft.world.InteractionResult;

import net.minecraft.world.entity.*;

import net.minecraft.world.entity.ai.attributes.*;

import net.minecraft.world.entity.ai.goal.*;

import net.minecraft.world.entity.player.Player;

import net.minecraft.world.item.ItemStack;

import net.minecraft.world.item.Items;

import net.minecraft.world.level.Level;



public final class ArenaResident extends PathfinderMob {

    private static final EntityDataAccessor<Boolean> DESK=SynchedEntityData.defineId(ArenaResident.class,EntityDataSerializers.BOOLEAN);

    private BlockPos arena;

    private boolean registeredStation;

    public ArenaResident(EntityType<? extends PathfinderMob> type,Level level) {

        super(type,level);

        setPersistenceRequired();

        setPermanentlyInvulnerable(true);

    }

    static AttributeSupplier.Builder attributes() {

        return createMobAttributes().add(Attributes.MAX_HEALTH,60).add(Attributes.MOVEMENT_SPEED,.24);

    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {

        super.defineSynchedData(b); b.define(DESK,false);

    }

    public void station(BlockPos center,boolean registrar) {

        arena=center.immutable();entityData.set(DESK,registrar);

        setCustomName(Component.translatable(registrar?"arena.mdkcosmetic.registrar":"entity.mdkcosmetic.arena_resident"));setCustomNameVisible(registrar);

        for(var slot:new EquipmentSlot[]{EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET}) {

            setItemSlot(slot,new ItemStack(CollectorArmorTiers.piece(4,slot)));setDropChance(slot,0);

        }

        setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(registrar?Items.WRITABLE_BOOK:Items.NETHERITE_SWORD));

        setDropChance(EquipmentSlot.MAINHAND,0);

    }

    public boolean registrar() { return entityData.get(DESK); }

    public BlockPos center() { return arena; }

    static BlockPos desk(BlockPos center) { return center.offset(0,1,39); }



    // The registrar is the permanent dialogue NPC. The challenge spawns a separate ArenaHerald.

    @Override public boolean isInvulnerableTo(net.minecraft.server.level.ServerLevel serverWorld, DamageSource source) {

        return registrar() || super.isInvulnerableTo(serverWorld, source);

    }

    @Override public boolean isAttackable() { return !registrar() && super.isAttackable(); }

    @Override public boolean isPushable() { return !registrar() && super.isPushable(); }

    @Override public void setHealth(float health) { super.setHealth(registrar() ? getMaxHealth() : health); }



    static void restoreDesk(ServerLevel level,BlockPos center) {

        BlockPos home=desk(center);

        if (!level.isPositionEntityTicking(home) || !level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.pack(home))) return;

        var existing=level.getEntitiesOfClass(ArenaResident.class,new net.minecraft.world.phys.AABB(home).inflate(62),

                npc->npc.registrar() && npc.isAlive() && center.equals(npc.center()));

        ArenaResident registrar;

        if (existing.isEmpty()) {

            registrar=VoidIslands.ARENA_RESIDENT.get().create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);

            if (registrar==null) return;

            registrar.station(center,true);

            registrar.snapTo(home.getX()+.5,home.getY(),home.getZ()+.5,180,0);

            if (ArenaMatches.heraldInRing(level,center)) {

                registrar.setInvisible(true);

                registrar.setCustomNameVisible(false);

            }

            level.addFreshEntity(registrar);

        } else if (existing.size()>1) {

            // A displaced legacy NPC can load after its replacement. Preserve the oldest resident.

            existing.sort(java.util.Comparator.comparingInt((ArenaResident npc)->npc.tickCount).reversed()

                    .thenComparing(Entity::getUUID));

            for (int i=1;i<existing.size();i++) existing.get(i).discard();

        }

    }

    @Override protected void registerGoals() {

        goalSelector.addGoal(2,new LookAtPlayerGoal(this,Player.class,8));

        goalSelector.addGoal(3,new RandomLookAroundGoal(this));

    }

    @Override protected void customServerAiStep(net.minecraft.server.level.ServerLevel serverWorld) {

        super.customServerAiStep(serverWorld);

        if (arena==null) return;

        if (!registeredStation && level() instanceof ServerLevel w && w.dimension()==com.mdk.cosmetic.CollectorVoidPortalController.VOID) {

            ArenaProtection.remember(w,arena);

            registeredStation=true;

        }

        if (registrar()) {

            if(tickCount%10==0 && level() instanceof net.minecraft.server.level.ServerLevel w){

                boolean fighting=ArenaMatches.heraldInRing(w,arena);

                if(isInvisible()!=fighting){setInvisible(fighting);setCustomNameVisible(!fighting);}

            }

            if (tickCount%60==0 && distanceToSqr(arena.getX()+.5,arena.getY()+1,arena.getZ()+39.5)>2)

                teleportTo(arena.getX()+.5,arena.getY()+1,arena.getZ()+39.5);

        } else if (tickCount%90==0 && !isNoAi()) {

            swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);

            int sx=getX()>=arena.getX()?1:-1,sz=getZ()>=arena.getZ()?1:-1;

            getNavigation().moveTo(arena.getX()+sx*(28+random.nextInt(3))+.5,arena.getY()+1,

                    arena.getZ()+sz*(25+random.nextInt(4))+.5,.7);

        }

    }

    @Override protected InteractionResult mobInteract(Player p,InteractionHand hand) {

        if(p instanceof ServerPlayer sp && arena!=null) {

            if(registrar() && !isInvisible()) ArenaMatches.prompt(sp,this);

            else if(!registrar()) sp.sendSystemMessage(Component.translatable("arena.mdkcosmetic.fighter."+

                    Math.floorMod(getUUID().hashCode(),4)));

        }

        return (level().isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME);

    }

    @Override protected SoundEvent getAmbientSound() { return ActorSounds.CITIZEN.get(); }

    @Override public void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag t = new CompoundTag();


        super.addAdditionalSaveData(output); if(arena!=null)t.putLong("Arena",arena.asLong());t.putBoolean("Registrar",registrar());

    
        com.mdk.cosmetic.platform.LegacyValues.write(output, t);
    }

    @Override public void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag t = com.mdk.cosmetic.platform.LegacyValues.read(input);


        super.readAdditionalSaveData(input);arena=t.contains("Arena")?BlockPos.of(t.getLongOr("Arena",0L)):null;entityData.set(DESK,t.getBooleanOr("Registrar",false));

        if (registrar()) {

            setPermanentlyInvulnerable(true);

            setHealth(getMaxHealth());

            deathTime=0;

            dead=false;

        }

    }

}

