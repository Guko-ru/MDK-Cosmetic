package com.mdk.cosmetic.endcity;



import com.mdk.cosmetic.progression.ActorSounds;

import com.mdk.cosmetic.MDKCosmetic;

import java.util.EnumSet;

import java.util.List;

import java.util.Locale;

import net.minecraft.core.BlockPos;

import net.minecraft.nbt.CompoundTag;

import net.minecraft.network.chat.Component;

import net.minecraft.network.syncher.EntityDataAccessor;

import net.minecraft.network.syncher.EntityDataSerializers;

import net.minecraft.network.syncher.SynchedEntityData;

import net.minecraft.server.level.ServerLevel;

import net.minecraft.world.InteractionHand;

import net.minecraft.world.InteractionResult;

import net.minecraft.world.entity.AgeableMob;

import net.minecraft.world.entity.EntityType;

import net.minecraft.world.entity.EquipmentSlot;

import net.minecraft.world.entity.Mob;

import net.minecraft.world.entity.ai.attributes.AttributeSupplier;

import net.minecraft.world.entity.ai.attributes.Attributes;

import net.minecraft.world.entity.ai.goal.FloatGoal;

import net.minecraft.world.entity.ai.goal.Goal;

import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;

import net.minecraft.world.entity.ai.goal.LookAtTradingPlayerGoal;

import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;

import net.minecraft.world.entity.ai.goal.TradeWithPlayerGoal;

import net.minecraft.world.entity.npc.villager.AbstractVillager;

import net.minecraft.world.entity.player.Player;

import net.minecraft.world.item.Item;

import net.minecraft.world.item.ItemStack;

import net.minecraft.world.item.Items;

import net.minecraft.world.item.trading.ItemCost;

import net.minecraft.world.item.trading.MerchantOffer;

import net.minecraft.world.level.Level;

import net.minecraft.world.phys.Vec3;



/** Peaceful merchant protocol with one fixed town route and visible work per citizen. */

public final class ArchonCitizen extends AbstractVillager {

    @Override protected net.minecraft.sounds.SoundEvent getAmbientSound() { return ActorSounds.CITIZEN.get(); }

    @Override protected net.minecraft.sounds.SoundEvent getTradeUpdatedSound(boolean valid) { return ActorSounds.CITIZEN.get(); }

    @Override public net.minecraft.sounds.SoundEvent getNotifyTradeSound() { return ActorSounds.BARGAIN.get(); }

    @Override protected net.minecraft.sounds.SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source) { return ActorSounds.WOUND.get(); }

    @Override protected net.minecraft.sounds.SoundEvent getDeathSound() { return ActorSounds.FADE.get(); }



    private static final EntityDataAccessor<Integer> ROLE =

            SynchedEntityData.defineId(ArchonCitizen.class, EntityDataSerializers.INT);

    private static final Role[] ROLES = Role.values();

    private BlockPos city;

    private int post = -1;

    private int stop;

    private long nextRestock;

    private int pause;

    private int mealTicks;



    public enum Role {

        RESIDENT, GARDENER, ARTISAN, GUARD, TRADER, OUTFITTER, PROVISIONER;



        public String id() { return name().toLowerCase(Locale.ROOT); }

        public boolean merchant() { return ordinal() >= TRADER.ordinal(); }

        public boolean worker() { return this == GARDENER || this == ARTISAN; }

    }



    public ArchonCitizen(EntityType<? extends ArchonCitizen> type, Level level) { super(type, level); }



    static AttributeSupplier.Builder attributes() {

        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 1000).add(Attributes.MOVEMENT_SPEED, .54)

                .add(Attributes.ATTACK_DAMAGE, 15).add(Attributes.FOLLOW_RANGE, 36).add(Attributes.KNOCKBACK_RESISTANCE, .35);

    }



    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {

        super.defineSynchedData(builder);

        builder.define(ROLE, Role.RESIDENT.ordinal());

    }



    public Role role() { return ROLES[Math.clamp(entityData.get(ROLE), 0, ROLES.length - 1)]; }

    public int station() {return post;}

    public BlockPos city() { return city; }



    public void setRole(Role role) {

        entityData.set(ROLE, role.ordinal());

        if (level().isClientSide()) return;

        offers = null;

        setItemSlot(EquipmentSlot.MAINHAND, switch (role) {

            case GUARD -> new ItemStack(Items.IRON_SWORD);

            case GARDENER -> new ItemStack(Items.IRON_HOE);

            case ARTISAN -> new ItemStack(Items.IRON_PICKAXE);

            case TRADER, OUTFITTER, PROVISIONER -> new ItemStack(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get());

            default -> ItemStack.EMPTY;

        });

        setDropChance(EquipmentSlot.MAINHAND, 0);

    }



    void assign(BlockPos center, int station) {

        city = center.immutable();

        post = station;

        setCustomName(ArchonDialogue.name(station));

        setRole(ArchonCityPlan.POSTS.get(station).role());

        equip();

    }



    void equip() {

        setItemSlot(EquipmentSlot.HEAD, new ItemStack(MDKCosmetic.ARCHON_HELMET.get()));

        setItemSlot(EquipmentSlot.CHEST, new ItemStack(MDKCosmetic.ARCHON_CHESTPLATE.get()));

        setItemSlot(EquipmentSlot.LEGS, new ItemStack(MDKCosmetic.ARCHON_LEGGINGS.get()));

        setItemSlot(EquipmentSlot.FEET, new ItemStack(MDKCosmetic.ARCHON_BOOTS.get()));

        for (var slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET))

            setDropChance(slot, 0);

        setPersistenceRequired();

    }



    @Override public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(

            net.minecraft.world.level.ServerLevelAccessor level, net.minecraft.world.DifficultyInstance difficulty,

            net.minecraft.world.entity.EntitySpawnReason reason, net.minecraft.world.entity.SpawnGroupData group) {

        var data = super.finalizeSpawn(level, difficulty, reason, group);

        equip();

        return data;

    }



    @Override protected void registerGoals() {

        goalSelector.addGoal(0, new FloatGoal(this));

        goalSelector.addGoal(1, new TradeWithPlayerGoal(this));

        goalSelector.addGoal(1, new LookAtTradingPlayerGoal(this));

        goalSelector.addGoal(1,new net.minecraft.world.entity.ai.goal.MeleeAttackGoal(this,1.15,true));

        goalSelector.addGoal(2, new TownRoute());

        goalSelector.addGoal(3, new TownGreeting());

        goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 8, .03f));

        goalSelector.addGoal(5, new RandomLookAroundGoal(this));

    }



    @Override protected InteractionResult mobInteract(Player player, InteractionHand hand) {

        if (!isAlive() || hand!=InteractionHand.MAIN_HAND || player.isSpectator() || getTarget()!=null) return InteractionResult.PASS;

        if(city!=null) {

            if(player instanceof net.minecraft.server.level.ServerPlayer visitor) ArchonDialogue.open(visitor,this);

            return (level().isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME);

        }

        if (role().merchant() && !isTrading()) {

            if(player instanceof net.minecraft.server.level.ServerPlayer visitor) trade(visitor);

            return (level().isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME);

        }

        return super.mobInteract(player,hand);

    }

    void trade(net.minecraft.server.level.ServerPlayer player) {

        if(isTrading() || getTarget()!=null) return;

        setTradingPlayer(player);

        openTradingScreen(player,getDisplayName(),1);

    }

    void defend(net.minecraft.server.level.ServerPlayer attacker) {

        ArchonDialogue.interrupt(this);

        if(getTradingPlayer() instanceof net.minecraft.server.level.ServerPlayer visitor) visitor.closeContainer();

        setTradingPlayer(null);

        if(!attacker.isCreative()) setTarget(attacker);

    }

    @Override protected void dropCustomDeathLoot(ServerLevel level,net.minecraft.world.damagesource.DamageSource source,boolean credited) {

        super.dropCustomDeathLoot(level,source,credited);

        if(city!=null && random.nextInt(10000)==0) com.mdk.cosmetic.platform.EntityDrops.spawn(this, com.mdk.cosmetic.RunicProgression.rune(3));

    }



    @Override public Component getName() {

        return hasCustomName() ? super.getName() : Component.translatable("entity.mdkcosmetic.archon_citizen." + role().id());

    }



    @Override protected void updateTrades(ServerLevel level) {

        switch (role()) {

            case TRADER -> {

                sell(Items.ELYTRA, 1, 12, 1);

                sell(Items.DRAGON_HEAD, 1, 6, 1);

                sell(Items.SHULKER_SHELL, 2, 3, 5);

                sell(Items.ENDER_CHEST, 1, 3, 4);

            }

            case OUTFITTER -> {

                sell(Items.DIAMOND_SWORD, 1, 5, 2);

                sell(Items.DIAMOND_PICKAXE, 1, 6, 2);

                sell(Items.DIAMOND_CHESTPLATE, 1, 8, 2);

                sell(Items.SPIRE_ARMOR_TRIM_SMITHING_TEMPLATE, 1, 8, 1);

                sell(Items.SHULKER_BOX, 1, 5, 3);

            }

            case PROVISIONER -> {

                sell(Items.ENDER_PEARL, 8, 2, 6);

                sell(Items.CHORUS_FRUIT, 16, 1, 10);

                sell(Items.CHORUS_FLOWER, 2, 1, 6);

                sell(Items.END_ROD, 16, 1, 8);

                sell(Items.PURPUR_BLOCK, 32, 1, 8);

            }

            default -> { sell(Items.CHORUS_FRUIT,8,1,8); sell(Items.END_STONE_BRICKS,16,1,6); }

        }

    }



    private void sell(Item result, int count, int coins, int uses) {

        offers.add(new MerchantOffer(new ItemCost(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get(), coins),

                new ItemStack(result,count), uses, 0, 0f));

    }



    @Override public void notifyTrade(MerchantOffer offer) {

        super.notifyTrade(offer);

        if (getTradingPlayer() instanceof net.minecraft.server.level.ServerPlayer player)

            EndCityRegistry.award(player, "archon_market");

    }



    @Override protected void rewardTradeXp(MerchantOffer offer) {}

    @Override public boolean showProgressBar() { return false; }

    @Override public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob other) { return null; }



    @Override public void tick() {

        if (level() instanceof ServerLevel level && city != null

                && tickCount % 10 == 0 && EndCityData.get(level).evacuated(city)) {

            evacuate();

            return;

        }

        super.tick();

        if (level().isClientSide()) return;

        boolean talking=isTrading() || ArchonDialogue.conversing(this);

        if (mealTicks>0 && (--mealTicks==0 || getTarget()!=null || talking)) {

            stopUsingItem(); setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY); mealTicks=0;

        }

        if(talking) return;

        if (city!=null && level() instanceof ServerLevel world && (tickCount+getId())%40==0) {

            if (!hasCustomName()) setCustomName(ArchonDialogue.name(post));

            var state=EndCityData.get(world).city(city);

            var target=getTarget();

            if (!(target instanceof net.minecraft.server.level.ServerPlayer enemy) || !state.attackers.contains(enemy.getUUID())

                    || !enemy.isAlive() || enemy.isCreative() || enemy.isSpectator() || enemy.level()!=world) {

                var nearest=state.attackers.stream().map(world::getPlayerByUUID)

                        .filter(p->p!=null && p.isAlive() && !p.isCreative() && !p.isSpectator())

                        .min(java.util.Comparator.comparingDouble(this::distanceToSqr)).orElse(null);

                setTarget(nearest);

            }

            if (getTarget()==null && random.nextInt(4)==0) dailyWork(world);

        }

        if (offers != null && level().getGameTime() >= nextRestock) {

            offers.forEach(MerchantOffer::resetUses);

            nextRestock = level().getGameTime() + 24_000;

        }

        if (role().worker() && pause > 6 && tickCount % 19 == 0 && post >= 0 && post < ArchonCityPlan.LOTS.size()) {

            var lot = ArchonCityPlan.LOTS.get(post);

            var worksite = city.offset(lot.x(),0,lot.z());

            int side = getX() >= worksite.getX()+.5 ? 1 : -1;

            getLookControl().setLookAt(worksite.getX()+.5+side*(role() == Role.ARTISAN ? 7 : 3),

                    worksite.getY()+.45,worksite.getZ()+.5 + (role() == Role.ARTISAN ? 2 : 0));

            swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);

        }

    }



    private void dailyWork(ServerLevel world) {

        if (role()==Role.ARTISAN || role()==Role.GARDENER) {

            var specimens=world.getEntitiesOfClass(net.minecraft.world.entity.monster.Enderman.class,getBoundingBox().inflate(7),

                    mob -> mob.isAlive() && !mob.hasCustomName() && !mob.isPersistenceRequired() && mob.getVehicle()==null);

            if(!specimens.isEmpty()) {

                var specimen=specimens.getFirst();

                getLookControl().setLookAt(specimen);

                swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);

                world.sendParticles(net.minecraft.core.particles.ParticleTypes.PORTAL,specimen.getX(),specimen.getY()+1,specimen.getZ(),24,.3,.8,.3,.25);

                if (random.nextInt(4)==0) specimen.discard();

                return;

            }

        }

        if (random.nextBoolean()) {

            if(!getOffhandItem().isEmpty()) return;

            setItemSlot(EquipmentSlot.OFFHAND,new ItemStack(Items.CHORUS_FRUIT));

            setDropChance(EquipmentSlot.OFFHAND,0); startUsingItem(InteractionHand.OFF_HAND); mealTicks=18;

            world.sendParticles(new net.minecraft.core.particles.ItemParticleOption(net.minecraft.core.particles.ParticleTypes.ITEM,

                    Items.CHORUS_FRUIT),getX(),getEyeY()-.1,getZ(),6,.12,.08,.12,.03);

        } else {

            var peers=world.getEntitiesOfClass(ArchonCitizen.class,getBoundingBox().inflate(5),c->c!=this && city.equals(c.city()) && c.getTarget()==null);

            if(!peers.isEmpty()) {

                var neighbor=peers.getFirst(); getLookControl().setLookAt(neighbor); neighbor.getLookControl().setLookAt(this);

                playSound(ActorSounds.CITIZEN.get(),.45f,.9f+random.nextFloat()*.22f);

            }

        }

    }

    void evacuate() {

        if (getTradingPlayer() instanceof net.minecraft.server.level.ServerPlayer player) player.closeContainer();

        setTradingPlayer(null);

        discard();

    }



    @Override public void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag tag = new CompoundTag();


        super.addAdditionalSaveData(output);

        tag.putBoolean("CityStats40",true);

        tag.putInt("MealTicks",mealTicks);

        tag.putInt("ArchonRole", role().ordinal());

        tag.putLong("ArchonRestock", nextRestock);

        if (city != null) {

            tag.putLong("ArchonCity", city.asLong());

            tag.putInt("ArchonPost", post);

        }

    
        com.mdk.cosmetic.platform.LegacyValues.write(output, tag);
    }



    @Override public void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);


        super.readAdditionalSaveData(input);

        if(!tag.getBooleanOr("CityStats40",false)) {

            int old=36;

            var hp=getAttribute(Attributes.MAX_HEALTH);

            if(hp.getBaseValue()==old) {

                hp.setBaseValue(1000);

                setHealth(getMaxHealth()*Math.clamp(tag.getFloatOr("Health",0F)/old,0f,1f));

            }

            getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(.54);

            getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(15);

        }

        entityData.set(ROLE, Math.clamp(tag.getIntOr("ArchonRole",0), 0, ROLES.length-1));

        mealTicks=Math.clamp(tag.getIntOr("MealTicks",0),0,18);

        nextRestock = tag.getLongOr("ArchonRestock",0L);

        if (tag.contains("ArchonCity")) {

            city = BlockPos.of(tag.getLongOr("ArchonCity",0L));

            post = tag.getIntOr("ArchonPost",0);

            if (!hasCustomName()) setCustomName(ArchonDialogue.name(post));

        }

    }



    private final class TownRoute extends Goal {

        private BlockPos destination;

        private int remaining;



        TownRoute() { setFlags(EnumSet.of(Flag.MOVE)); }

        @Override public boolean canUse() {

            if (ArchonDialogue.conversing(ArchonCitizen.this) || getTarget()!=null || city == null || post < 0 || post >= ArchonCityPlan.POSTS.size() || isTrading()) return false;

            if (pause > 0) { --pause; return false; }

            var route = ArchonCityPlan.POSTS.get(post).route();

            destination = city.offset(route.get(stop));

            stop = (stop + 1) % route.size();

            return level().hasChunkAt(destination);

        }

        @Override public void start() {

            remaining = 180;

            getNavigation().moveTo(destination.getX()+.5, destination.getY(), destination.getZ()+.5,

                    role() == Role.GUARD ? .8 : .63);

        }

        @Override public boolean canContinueToUse() {

            return !ArchonDialogue.conversing(ArchonCitizen.this) && !isTrading() && !getNavigation().isDone() && remaining-- > 0

                    && distanceToSqr(Vec3.atBottomCenterOf(destination)) > .6;

        }

        @Override public void stop() {

            getNavigation().stop();

            pause = role() == Role.GUARD ? 12 : 26 + random.nextInt(40);

        }

    }



    private final class TownGreeting extends Goal {

        private ArchonCitizen partner;

        private int remaining;



        TownGreeting() { setFlags(EnumSet.of(Flag.LOOK)); }



        @Override public boolean canUse() {

            if (ArchonDialogue.conversing(ArchonCitizen.this) || city == null || role() != Role.RESIDENT || pause < 22 || isTrading() || random.nextInt(17) != 0) return false;

            partner = null;

            double closest = 12;

            for (var nearby : level().getEntitiesOfClass(ArchonCitizen.class, getBoundingBox().inflate(3.5))) {

                if (nearby == ArchonCitizen.this || nearby.role() != Role.RESIDENT || nearby.pause < 18

                        || nearby.isTrading() || ArchonDialogue.conversing(nearby) || !city.equals(nearby.city())) continue;

                double distance = distanceToSqr(nearby);

                if (distance < closest) {

                    closest = distance;

                    partner = nearby;

                }

            }

            return partner != null;

        }



        @Override public void start() { remaining = adjustedTickDelay(20); }



        @Override public boolean canContinueToUse() {

            return !ArchonDialogue.conversing(ArchonCitizen.this) && !ArchonDialogue.conversing(partner) && remaining > 0 && partner.isAlive() && !partner.isTrading()

                    && partner.pause > 4 && distanceToSqr(partner) < 16;

        }



        @Override public void tick() {

            getLookControl().setLookAt(partner);

            partner.getLookControl().setLookAt(ArchonCitizen.this);

            if (--remaining == adjustedTickDelay(15)) swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);

        }



        @Override public void stop() { partner = null; }

    }

}

