package com.mdk.cosmetic.progression;



import com.mdk.cosmetic.MDKCosmetic;

import com.mdk.cosmetic.UnoEntity;

import net.minecraft.core.BlockPos;

import net.minecraft.core.component.DataComponents;

import net.minecraft.core.particles.ParticleTypes;

import net.minecraft.nbt.CompoundTag;

import net.minecraft.server.level.ServerLevel;

import net.minecraft.world.damagesource.DamageSource;

import net.minecraft.world.effect.*;

import net.minecraft.world.entity.*;

import net.minecraft.world.entity.ai.attributes.*;

import net.minecraft.world.item.ItemStack;

import net.minecraft.world.item.component.ItemAttributeModifiers;

import net.minecraft.world.level.Level;



public final class ArenaHerald extends UnoEntity implements ArenaOpponent {

    private BlockPos arena;

    public ArenaHerald(EntityType<? extends ArenaHerald> type,Level level) {

        super(type,level);setPersistenceRequired();xpReward=0;

    }

    public static AttributeSupplier.Builder attributes(){

        return UnoEntity.attributes().add(Attributes.MAX_HEALTH,50000).add(Attributes.ATTACK_DAMAGE,500);

    }

    public void prepare(BlockPos center) {

        arena=center.immutable();

        for(var slot:new EquipmentSlot[]{EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET}){

            setItemSlot(slot,new ItemStack(com.mdk.cosmetic.CollectorArmorTiers.piece(4,slot)));setDropChance(slot,0);

        }

        var sword=new ItemStack(MDKCosmetic.COLLECTOR_SWORD.get());

        sword.set(DataComponents.ATTRIBUTE_MODIFIERS,ItemAttributeModifiers.EMPTY);

        setItemSlot(EquipmentSlot.MAINHAND,sword);setDropChance(EquipmentSlot.MAINHAND,0);setHealth(getMaxHealth());

    }

    @Override public BlockPos center(){return arena;}

    @Override protected void updatePreferredPlayerTarget() {

        if(!(level() instanceof ServerLevel w))return;

        if(!ArenaMatches.active(w,arena,getUUID())){discard();return;}

        setTarget(ArenaMatches.participant(w,arena));

    }

    public Boolean arenaAlliance(Entity other) {

        if(level() instanceof ServerLevel w && arena!=null)return other!=ArenaMatches.participant(w,arena);

        return null;

    }

    @Override protected void throwPoison(ServerLevel w,LivingEntity target){

        // Keep the poison cast tied to the registered duelist even when a spectator stands beside them.

        if(target!=ArenaMatches.participant(w,arena))return;

        target.addEffect(new MobEffectInstance(MobEffects.POISON,220,0),this);

        w.sendParticles(ParticleTypes.WITCH,target.getX(),target.getY()+1,target.getZ(),25,.45,.6,.45,.05);

    }

    @Override public boolean hurtServer(net.minecraft.server.level.ServerLevel serverWorld, DamageSource s,float damage){return ArenaOpponent.allowed(s.getEntity(),this) && super.hurtServer(serverWorld, s,damage);}

    @Override public void die(DamageSource s){

        if(dead)return;super.die(s);if(dead && level() instanceof ServerLevel w)ArenaMatches.defeated(w,arena,getUUID());

    }

    @Override public void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag t = new CompoundTag();
super.addAdditionalSaveData(output);if(arena!=null)t.putLong("Arena",arena.asLong());
        com.mdk.cosmetic.platform.LegacyValues.write(output, t);
    }

    @Override public void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag t = com.mdk.cosmetic.platform.LegacyValues.read(input);
super.readAdditionalSaveData(input);arena=t.contains("Arena")?BlockPos.of(t.getLongOr("Arena",0L)):null;}

}