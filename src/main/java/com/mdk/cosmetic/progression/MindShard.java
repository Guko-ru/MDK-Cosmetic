package com.mdk.cosmetic.progression;



import java.util.UUID;

import com.mdk.cosmetic.MDKCosmetic;

import net.minecraft.core.particles.ParticleTypes;

import net.minecraft.core.registries.Registries;

import net.minecraft.nbt.CompoundTag;

import net.minecraft.resources.ResourceKey;

import net.minecraft.resources.Identifier;

import net.minecraft.world.damagesource.DamageType;

import net.minecraft.world.effect.MobEffectInstance;

import net.minecraft.world.effect.MobEffects;

import net.minecraft.world.entity.Entity;

import net.minecraft.world.entity.EntityType;

import net.minecraft.world.entity.LivingEntity;

import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;

import net.minecraft.world.item.Item;

import net.minecraft.world.level.Level;

import net.minecraft.world.phys.EntityHitResult;

import net.minecraft.world.phys.HitResult;



public final class MindShard extends ThrowableItemProjectile {

    private static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,

            Identifier.fromNamespaceAndPath("mdkcosmetic","mind_shard"));

    private UUID target;

    public MindShard(EntityType<? extends MindShard> type, Level level) { super(type, level); setNoGravity(true); }

    MindShard(VoidTrader owner, LivingEntity victim) {

        super(VoidIslands.SHARD.get(), owner, owner.level(), new net.minecraft.world.item.ItemStack(MDKCosmetic.POWER_ESSENCE.get()));

        setNoGravity(true);

        target = victim.getUUID();

    }

    @Override protected Item getDefaultItem() { return MDKCosmetic.POWER_ESSENCE.get(); }

    @Override protected boolean canHitEntity(Entity entity) { return entity.getUUID().equals(target) && super.canHitEntity(entity); }

    @Override protected void onHitEntity(EntityHitResult hit) {

        if (!level().isClientSide() && hit.getEntity() instanceof LivingEntity victim && canHitEntity(victim)

                && victim.hurtOrSimulate(damageSources().source(DAMAGE, this, getOwner()), 2f)) {

            victim.addEffect(new MobEffectInstance(MobEffects.BLINDNESS,100,0),getOwner());

            victim.addEffect(new MobEffectInstance(MobEffects.WITHER,100,0),getOwner());

        }

    }

    @Override protected void onHit(HitResult result) {

        super.onHit(result);

        if (!level().isClientSide()) discard();

    }

    @Override public void tick() {

        super.tick();

        if (level().isClientSide()) level().addParticle(ParticleTypes.END_ROD,getX(),getY(),getZ(),0,0,0);

        else if (tickCount >= 70 || target == null) discard();

    }

    @Override public void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag tag = new CompoundTag();


        super.addAdditionalSaveData(output);

        if(target!=null) tag.store("Quarry",net.minecraft.core.UUIDUtil.CODEC,target);

    
        com.mdk.cosmetic.platform.LegacyValues.write(output, tag);
    }

    @Override public void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);


        super.readAdditionalSaveData(input);

        target=tag.read("Quarry",net.minecraft.core.UUIDUtil.CODEC).isPresent() ? tag.read("Quarry",net.minecraft.core.UUIDUtil.CODEC).orElseThrow() : null;

    }

}

