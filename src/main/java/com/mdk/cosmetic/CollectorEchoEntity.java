package com.mdk.cosmetic;

import com.mdk.cosmetic.progression.ActorSounds;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;




public final class CollectorEchoEntity extends Mob {

    @Override protected net.minecraft.sounds.SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source) { return ActorSounds.WOUND.get(); }

    @Override protected net.minecraft.sounds.SoundEvent getDeathSound() { return ActorSounds.FADE.get(); }



    private static final EntityDataAccessor<Optional<net.minecraft.world.entity.EntityReference<LivingEntity>>> OWNER =

            SynchedEntityData.defineId(CollectorEchoEntity.class, EntityDataSerializers.OPTIONAL_LIVING_ENTITY_REFERENCE);

    private UUID target;

    private float damage;

    private int life, nextAttack;

    private net.minecraft.world.item.ItemStack sourceSword;



    public CollectorEchoEntity(EntityType<? extends Mob> type, Level level) {

        super(type, level);

        setSilent(true);

    }



    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {

        super.defineSynchedData(builder);

        builder.define(OWNER, Optional.empty());

    }



    public Optional<UUID> owner() { return entityData.get(OWNER).map(net.minecraft.world.entity.EntityReference::getUUID); }



    void bind(ServerPlayer player, LivingEntity victim, net.minecraft.world.item.ItemStack source, int rank, int index) {

        entityData.set(OWNER, (Optional.of(player.getUUID())).map(net.minecraft.world.entity.EntityReference::<LivingEntity>of));

        target = victim.getUUID();

        sourceSword = source;

        life = SwordSkillValues.echoTicks(rank);

        // A successful melee hit just gave this victim vanilla hurt immunity.

        nextAttack = 10 + 10 * index;

        damage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE)

                * SwordSkillValues.echoPercent(rank) / (100F * SwordSkillValues.echoCount(rank));

        getAttribute(Attributes.MAX_HEALTH).setBaseValue(SwordSkillValues.echoHealth(rank));

        setHealth(getMaxHealth());

        for (EquipmentSlot slot : EquipmentSlot.values()) {

            setItemSlot(slot, player.getItemBySlot(slot).copy());

            setDropChance(slot, 0);

        }

    }



    @Override public void tick() {

        super.tick();

        if (!(level() instanceof ServerLevel server)) return;

        if (tickCount >= life || owner().isEmpty()

                || !(server.getEntity(owner().get()) instanceof ServerPlayer player) || !player.isAlive()) {

            discard();

            return;

        }

        if (server.getEntity(target) instanceof LivingEntity victim && CollectorSwordAbilities.canHit(player, victim)) {

            getLookControl().setLookAt(victim);

            if (tickCount % 5 == 1) getNavigation().moveTo(victim, 1.45);

            if (tickCount >= nextAttack && distanceToSqr(victim) <= 9 && hasLineOfSight(victim)) {

                swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);

                boolean landed = victim.hurtOrSimulate(damageSources().mobAttack(this), damage);

                nextAttack = tickCount + (landed ? 20 : 2);

                if (landed && !victim.isAlive()) CollectorSwordAbilities.creditKill(player,sourceSword);

            }

        } else getNavigation().stop();

    }



    @Override public boolean shouldBeSaved() { return false; }

    @Override protected void dropAllDeathLoot(ServerLevel level, net.minecraft.world.damagesource.DamageSource source) {}

    @Override protected void pushEntities() {}

}

