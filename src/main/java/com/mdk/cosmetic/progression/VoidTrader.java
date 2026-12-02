package com.mdk.cosmetic.progression;



import com.mdk.cosmetic.CollectorArmorTiers;

import com.mdk.cosmetic.CollectorEssenceIndustry;

import com.mdk.cosmetic.MDKCosmetic;

import java.util.ArrayList;

import java.util.List;

import java.util.UUID;

import net.minecraft.core.BlockPos;

import net.minecraft.core.particles.ParticleTypes;

import net.minecraft.nbt.CompoundTag;

import net.minecraft.network.chat.Component;

import net.minecraft.server.level.ServerLevel;

import net.minecraft.server.level.ServerPlayer;

import net.minecraft.sounds.SoundEvent;

import net.minecraft.network.syncher.EntityDataAccessor;

import net.minecraft.network.syncher.EntityDataSerializers;

import net.minecraft.network.syncher.SynchedEntityData;

import net.minecraft.world.InteractionHand;

import net.minecraft.world.InteractionResult;

import net.minecraft.world.damagesource.DamageSource;

import net.minecraft.world.entity.EntityType;

import net.minecraft.world.entity.EquipmentSlot;

import net.minecraft.world.entity.ai.attributes.AttributeSupplier;

import net.minecraft.world.entity.ai.attributes.Attributes;

import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;

import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;

import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;

import net.minecraft.world.entity.player.Player;

import net.minecraft.world.item.Item;

import net.minecraft.world.item.ItemStack;

import net.minecraft.world.item.Items;

import net.minecraft.world.item.trading.ItemCost;

import net.minecraft.world.item.trading.MerchantOffer;

import net.minecraft.world.item.trading.MerchantOffers;

import net.minecraft.world.level.Level;

import net.minecraft.world.phys.Vec3;



public final class VoidTrader extends WanderingTrader implements com.mdk.cosmetic.platform.FabricHooks.AddedToLevel {

    private static final EntityDataAccessor<Integer> STANCE = SynchedEntityData.defineId(VoidTrader.class, EntityDataSerializers.INT);

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {

        super.defineSynchedData(data);

        data.define(STANCE,0);

    }

    public int combatStance() { return entityData.get(STANCE); }

    private BlockPos home;

    private BlockPos island;

    private int combatStep;

    private int dodgeCooldown;

    private boolean secondWind;

    private boolean runeSold;

    private long nextSalve;

    private UUID opponent;

    public void establishIsland(BlockPos anchor, BlockPos center) {

        establish(anchor);

        island = center.immutable();

    }

    BlockPos homeIsland() {

        if (island == null && home != null && level() instanceof ServerLevel world) island = VoidIslands.center(world,home);

        return island == null ? (home == null ? blockPosition() : home) : island;

    }

    boolean isIslandResident() { homeIsland(); return island != null; }

    boolean hostile() { return opponent != null && level().getGameTime() < provokedUntil; }

    @Override protected SoundEvent getAmbientSound() { return ActorSounds.SCOFF.get(); }

    @Override protected SoundEvent getHurtSound(DamageSource source) { return ActorSounds.WOUND.get(); }

    @Override protected SoundEvent getDeathSound() { return ActorSounds.FADE.get(); }

    @Override protected SoundEvent getTradeUpdatedSound(boolean valid) { return valid ? ActorSounds.BARGAIN.get() : ActorSounds.SCOFF.get(); }

    @Override public SoundEvent getNotifyTradeSound() { return ActorSounds.BARGAIN.get(); }

    private long provokedUntil;

    private int pulseCooldown;



    public VoidTrader(EntityType<? extends WanderingTrader> type, Level level) {

        super(type, level);

        setNoGravity(true);

        setPersistenceRequired();

        setDespawnDelay(0);

    }



    static AttributeSupplier.Builder attributes() {

        return WanderingTrader.createMobAttributes().add(Attributes.MAX_HEALTH, 180).add(Attributes.FOLLOW_RANGE, 30)

                .add(Attributes.MOVEMENT_SPEED, .18);

    }



    public void establish(BlockPos anchor) {

        home = anchor.immutable();

        equip();

    }



    private void equip() {

        for (var slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) {

            setItemSlot(slot, new ItemStack(CollectorArmorTiers.piece(4, slot)));

            setDropChance(slot, 0);

        }

    }



    @Override public void mdk$addedToLevel() {

        if (!level().isClientSide() && home == null) establish(blockPosition().below());

    }



    @Override protected void registerGoals() {

        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 10f));

        goalSelector.addGoal(7, new RandomLookAroundGoal(this));

    }



    @Override protected void customServerAiStep(net.minecraft.server.level.ServerLevel serverWorld) {

        super.customServerAiStep(serverWorld);

        if (!(level() instanceof ServerLevel world) || home == null) return;

        Vec3 anchor = Vec3.atCenterOf(home).add(0, .85, 0);

        long time = world.getGameTime();

        var target = opponent == null ? null : world.getPlayerByUUID(opponent);

        if (target != null && target.isAlive() && target.distanceToSqr(anchor) <= 42*42 && hasLineOfSight(target)) provokedUntil=time+280;

        if (target == null || !target.isAlive() || target.isSpectator() || time >= provokedUntil

                || target.distanceToSqr(anchor) > 42 * 42) {

            opponent = null;

            target = null;

        }

        if (pulseCooldown > 0) pulseCooldown--;

        if (dodgeCooldown > 0) dodgeCooldown--;

        if (target != null) {

            battle(world, target, time);

            return;

        }

        entityData.set(STANCE,0);

        if (isTrading()) {

            setDeltaMovement(getDeltaMovement().scale(.45));

            return;

        }

        double angle = (time + getId() * 23L) * .023;

        double radius = 2.8;

        Vec3 destination = anchor.add(Math.cos(angle) * radius, .23 * Math.sin(angle * 2), Math.sin(angle) * radius);

        Vec3 offset = destination.subtract(position()).scale(.17);

        if (offset.lengthSqr() > .018) offset = offset.normalize().scale(.134);

        if (world.noCollision(this, getBoundingBox().move(offset))) setDeltaMovement(offset);

        else setDeltaMovement(Vec3.ZERO);

    }



    private void battle(ServerLevel world, Player target, long time) {

        int phase = getHealth() > getMaxHealth() * .55 ? 1 : getHealth() > getMaxHealth() * .22 ? 2 : 3;

        getLookControl().setLookAt(target, 50, 45);

        double angle = time * (.032 + phase * .006) + getId();

        int attack = combatStep % 4;

        boolean rush = attack == 1 && pulseCooldown < 13;

        entityData.set(STANCE,rush ? 2 : pulseCooldown<=12 ? 3 : 1);

        Vec3 orbit = rush ? target.getEyePosition() : target.position().add(Math.cos(angle)*7, 2.2 + Math.sin(angle)*1.25, Math.sin(angle)*7);

        Vec3 motion = orbit.subtract(position()).scale(.18);

        double speed = rush ? .95 : .40 + phase*.05;

        if (motion.lengthSqr()>speed*speed) motion=motion.normalize().scale(speed);

        if (world.noCollision(this,getBoundingBox().move(motion))) setDeltaMovement(getDeltaMovement().lerp(motion,.45));

        else setDeltaMovement(0,.18,0);

        if (pulseCooldown == 12) {

            world.sendParticles(ParticleTypes.REVERSE_PORTAL,getX(),getEyeY(),getZ(),16,.45,.4,.45,.05);

            playSound(ActorSounds.ORDER.get(),1,.9f);

        }

        if (pulseCooldown > 0 || !hasLineOfSight(target)) return;

        if (getHealth() < getMaxHealth() * .35 && time >= nextSalve && !secondWind) {

            heal(12);

            nextSalve = time+600;

            world.sendParticles(ParticleTypes.HAPPY_VILLAGER,getX(),getEyeY(),getZ(),12,.4,.6,.4,.01);

        }

        if (attack == 1 && distanceToSqr(target)<16) {

            target.hurtOrSimulate(damageSources().mobAttack(this),6+phase);

            target.push(0,.33,0);

            target.hurtMarked=true;

        } else {

            Vec3 aim = target.getEyePosition().add(target.getDeltaMovement().scale(2)).subtract(getEyePosition()).normalize();

            for (int i=-1;i<=1;i++) {

                var bolt = new MindShard(this,target);

                Vec3 line=aim.yRot((float)(i*(attack==2 ? .17 : .09)));

                bolt.setPos(getEyePosition().add(line.scale(.4)));

                bolt.shoot(line.x,line.y,line.z,attack==3?1.4f:1.05f,0);

                world.addFreshEntity(bolt);

            }

            if(attack==3 && phase>=2 && distanceToSqr(target)<42) {

                Vec3 push=target.position().subtract(position()).normalize().scale(.7);

                target.push(push.x,.20,push.z);

                target.hurtMarked=true;

            }

        }

        if (attack == 3 && phase >= 2) {

            // A second, visibly charged sonic thrust along the sight line.

            Vec3 ray = target.getEyePosition().subtract(getEyePosition());

            double length=ray.length();

            if (length > 0 && length<=18) {

                Vec3 line=ray.normalize();

                for (int n=1; n<=length; n+=2) {

                    Vec3 pt=getEyePosition().add(line.scale(n));

                    world.sendParticles(ParticleTypes.SONIC_BOOM, pt.x,pt.y,pt.z,1,0,0,0,0);

                }

                target.hurtOrSimulate(damageSources().sonicBoom(this),5f);

            }

        }

        combatStep++;

        pulseCooldown=49-phase*6;

        playSound(ActorSounds.CAST.get(),1,1.18f);

    }



    @Override protected void actuallyHurt(net.minecraft.server.level.ServerLevel serverWorld, DamageSource source, float amount) {

        super.actuallyHurt(serverWorld, source,amount);

        // The island patron gets one last stand, just like Uno with his totem.

        if (getHealth() <= 0 && !secondWind && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)

                && level() instanceof ServerLevel world) {

            secondWind=true;

            setHealth(getMaxHealth()*.18f);

            world.sendParticles(ParticleTypes.TOTEM_OF_UNDYING,getX(),getEyeY(),getZ(),40,.6,.8,.6,.35);

            playSound(ActorSounds.RALLY.get(),1,.78f);

            pulseCooldown=14;

        }

    }



    @Override public void die(DamageSource source) {

        if (!level().isClientSide() && getKillCredit() instanceof ServerPlayer player) TraderContract.defeat(player,this);

        super.die(source);

    }



    @Override public boolean hurtServer(net.minecraft.server.level.ServerLevel serverWorld, DamageSource source, float amount) {

        if (!super.hurtServer(serverWorld, source, amount)) return false;

        if (source.getEntity() instanceof ServerPlayer attacker && isAlive()) {

            boolean newFight = !hostile();

            opponent = attacker.getUUID();

            provokedUntil = level().getGameTime() + 280;

            if (newFight) pulseCooldown = 16;

            if (!newFight && dodgeCooldown == 0 && getHealth() < getMaxHealth()*.55) {

                Vec3 dodge = attacker.getLookAngle().yRot((random.nextBoolean()?1:-1)*1.57f).multiply(1,0,1).normalize().scale(3.5).add(0,.65,0);

                if (level().noCollision(this,getBoundingBox().move(dodge))) {

                    teleportTo(getX()+dodge.x,getY()+dodge.y,getZ()+dodge.z);

                    dodgeCooldown=65;

                }

            }

            if (getTradingPlayer() instanceof ServerPlayer buyer) buyer.closeContainer();

            setTradingPlayer(null);

        }

        return true;

    }



    @Override public InteractionResult mobInteract(Player player, InteractionHand hand) {

        if (opponent != null && level().getGameTime() < provokedUntil) {

            if (player instanceof ServerPlayer server)

                server.displayClientMessage(Component.translatable("message.mdkcosmetic.void_trader.provoked"), true);

            return (level().isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME);

        }

        if (!(player instanceof ServerPlayer buyer)) return InteractionResult.SUCCESS;

        if (!isAlive() || buyer.isSpectator() || isTrading()) return InteractionResult.CONSUME;

        var stage = TraderContract.stage(buyer,this);

        if (stage == TraderContract.Stage.RETURN) TraderContract.unlock(buyer,this);

        else if (stage != TraderContract.Stage.OPEN) {

            if (hand == InteractionHand.MAIN_HAND) {

                playSound(stage == TraderContract.Stage.OFFER ? ActorSounds.SCOFF.get() : ActorSounds.ORDER.get(), 1, 1);

                TraderContract.prompt(buyer, this, stage);

            }

            return InteractionResult.CONSUME;

        }

        return super.mobInteract(player, hand);

    }



    @Override public MerchantOffers getOffers() {

        var islandOffers = super.getOffers();

        // Wandering-trader integrations can prepend emerald trades on interaction, including in older saves.

        // Preserve the existing offer objects so purchases and sold-out stock survive opening and reloading.

        islandOffers.removeIf(offer -> {

            ItemStack price = offer.getBaseCostA();

            return !(price.is(MDKCosmetic.CHARGED_POWER_ESSENCE.get()) || price.is(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get()))

                    || !offer.getCostB().isEmpty() || offer.getMaxUses() != 1;

        });

        // A trader's collection is fixed across visits and reloads, including merchants from older worlds.

        if (Math.floorMod(getUUID().hashCode(),20)==0) {

            var rune=com.mdk.cosmetic.RunicProgression.rune(4);

            var offer=islandOffers.stream().filter(entry->entry.getResult().is(rune)).findFirst().orElse(null);

            if(offer==null){

                offer=new MerchantOffer(new ItemCost(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get(),32),new ItemStack(rune),1,0,0);

                islandOffers.add(offer);

            }

            if(runeSold) offer.setToOutOfStock();

        }

        return islandOffers;

    }



    @Override protected void updateTrades(net.minecraft.server.level.ServerLevel tradeLevel) {

        var gems = new ArrayList<>(List.of(Items.DIAMOND, Items.EMERALD, Items.AMETHYST_SHARD, Items.LAPIS_LAZULI,

                Items.QUARTZ, Items.GOLD_INGOT, Items.ANCIENT_DEBRIS));

        var curios = new ArrayList<Item>(List.of(MDKCosmetic.COLLECTOR_METEOR_BLOCK.get().asItem(),

                MDKCosmetic.COLLECTOR_PICKAXE.get(), CollectorEssenceIndustry.PIPE_ITEM.get(),

                CollectorEssenceIndustry.TANK_ITEM.get(), MDKCosmetic.POWER_ESSENCE.get(),

                CollectorEssenceIndustry.element("aurorite"), CollectorEssenceIndustry.element("ferroseed")));

        for (int i = 0; i < 5; i++) {

            boolean gem = getRandom().nextInt(5) != 0;

            var pool = gem ? gems : curios;

            var item = pool.remove(getRandom().nextInt(pool.size()));

            boolean purified = !gem || item == Items.ANCIENT_DEBRIS || getRandom().nextInt(4) == 0;

            int cost = purified ? 1 + getRandom().nextInt(gem ? 2 : 5) : 4 + getRandom().nextInt(13);

            if (item == MDKCosmetic.COLLECTOR_PICKAXE.get()) cost = Math.max(4, cost);

            var payment = purified ? MDKCosmetic.PURIFIED_COLLECTOR_COIN.get() : MDKCosmetic.CHARGED_POWER_ESSENCE.get();

            offers.add(new MerchantOffer(new ItemCost(payment, cost), new ItemStack(item), 1, 0, 0));

        }

    }



    @Override public void notifyTrade(MerchantOffer offer) {

        super.notifyTrade(offer);

        if(offer.getResult().is(com.mdk.cosmetic.RunicProgression.rune(4))) runeSold=true;

        if (getTradingPlayer() instanceof ServerPlayer player) ProgressionMilestones.award(player, "void_trade");

    }



    @Override public void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag tag = new CompoundTag();


        super.addAdditionalSaveData(output);

        tag.putBoolean("IslandLastStand",secondWind);

        tag.putBoolean("IslandRuneSold",runeSold);

        tag.putLong("IslandNextSalve",nextSalve);

        if (island != null) tag.putLong("PactIsland", island.asLong());

        if (home != null) tag.putLong("IslandHome", home.asLong());

        if (opponent != null) {

            tag.store("IslandOpponent",net.minecraft.core.UUIDUtil.CODEC,opponent);

            tag.putLong("IslandProvoked", provokedUntil);

        }

    
        com.mdk.cosmetic.platform.LegacyValues.write(output, tag);
    }



    @Override public void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);


        super.readAdditionalSaveData(input);

        secondWind=tag.getBooleanOr("IslandLastStand",false);

        runeSold=tag.getBooleanOr("IslandRuneSold",false);

        nextSalve=tag.getLongOr("IslandNextSalve",0L);

        island = tag.contains("PactIsland") ? BlockPos.of(tag.getLongOr("PactIsland",0L)) : null;

        home = tag.contains("IslandHome") ? BlockPos.of(tag.getLongOr("IslandHome",0L)) : null;

        opponent = tag.read("IslandOpponent",net.minecraft.core.UUIDUtil.CODEC).isPresent() ? tag.read("IslandOpponent",net.minecraft.core.UUIDUtil.CODEC).orElseThrow() : null;

        provokedUntil = tag.getLongOr("IslandProvoked",0L);

        setDespawnDelay(0);

    }

}

