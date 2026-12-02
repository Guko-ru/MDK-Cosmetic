package com.mdk.cosmetic.progression;

import net.minecraft.world.entity.EntityTypes;



import com.mdk.cosmetic.progression.ActorSounds;

import com.mdk.cosmetic.CollectorArmorTiers;

import com.mdk.cosmetic.MDKCosmetic;

import java.util.Comparator;

import java.util.List;

import net.minecraft.core.BlockPos;

import net.minecraft.core.particles.ParticleTypes;

import net.minecraft.nbt.CompoundTag;

import net.minecraft.network.syncher.EntityDataAccessor;

import net.minecraft.network.syncher.EntityDataSerializers;

import net.minecraft.network.syncher.SynchedEntityData;

import net.minecraft.server.level.ServerLevel;

import net.minecraft.server.level.ServerPlayer;

import net.minecraft.sounds.SoundEvents;

import net.minecraft.sounds.SoundSource;

import net.minecraft.world.damagesource.DamageSource;

import net.minecraft.world.entity.EntityType;

import net.minecraft.world.entity.EquipmentSlot;

import net.minecraft.world.entity.ai.attributes.AttributeSupplier;

import net.minecraft.world.entity.ai.attributes.Attributes;

import net.minecraft.world.entity.ai.goal.FloatGoal;

import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;

import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;

import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;

import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;

import net.minecraft.world.entity.monster.Monster;

import net.minecraft.world.entity.player.Player;

import net.minecraft.world.item.ItemStack;

import net.minecraft.world.item.Items;

import net.minecraft.world.level.ClipContext;

import net.minecraft.world.level.Level;

import net.minecraft.world.phys.AABB;

import net.minecraft.world.phys.HitResult;

import net.minecraft.world.phys.Vec3;



public final class AshSoldier extends Monster implements com.mdk.cosmetic.platform.FabricHooks.AddedToLevel {

    @Override protected net.minecraft.sounds.SoundEvent getAmbientSound() { return ActorSounds.ASH.get(); }

    @Override protected net.minecraft.sounds.SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source) { return ActorSounds.WOUND.get(); }

    @Override protected net.minecraft.sounds.SoundEvent getDeathSound() { return ActorSounds.FADE.get(); }



    private static final EntityDataAccessor<Integer> SHOT = SynchedEntityData.defineId(AshSoldier.class, EntityDataSerializers.INT);

    private static final List<EquipmentSlot> ARMOR = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

    private static final int GUARD_LIFETIME = 80 * 20;

    private static final int PATROL_WINDUP = 16;



    private BlockPos home;

    private List<BlockPos> patrolRoute = List.of();

    private int waypoint;

    private boolean equipped;

    private long expires;

    private long nextShot;

    private Vec3 shotPoint;



    public AshSoldier(EntityType<? extends AshSoldier> type, Level level) {

        super(type, level);

        if (isPatrol()) setNoGravity(true);

    }



    public static AttributeSupplier.Builder attributes(boolean flying) {

        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 200)

                .add(Attributes.MOVEMENT_SPEED, .36).add(Attributes.FOLLOW_RANGE, flying ? 36 : 29)

                .add(Attributes.ATTACK_DAMAGE, flying ? 11 : 10).add(Attributes.STEP_HEIGHT, 1.05);

    }



    public boolean isPatrol() { return getType() == EncounterActors.ASH_PATROL.get(); }

    public BlockPos encounterHome() { return home; }

    public int shotAge() {

        int start = entityData.get(SHOT);

        return start == Integer.MIN_VALUE ? -1 : (int) level().getGameTime() - start;

    }

    public void configure(BlockPos position) {

        home = position.immutable();

        if (isPatrol()) setPersistenceRequired();

    }

    public void setPatrolRoute(List<BlockPos> route) {

        patrolRoute = List.copyOf(route);

        if (!patrolRoute.isEmpty()) {

            var closest = patrolRoute.stream().min(Comparator.comparingDouble(pos -> distanceToSqr(Vec3.atCenterOf(pos)))).orElseThrow();

            waypoint = patrolRoute.indexOf(closest);

        }

    }



    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {

        super.defineSynchedData(builder);

        builder.define(SHOT, Integer.MIN_VALUE);

    }



    @Override protected void registerGoals() {

        if (isPatrol()) return;

        goalSelector.addGoal(0, new FloatGoal(this));

        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.2, false));

        goalSelector.addGoal(4, new WaterAvoidingRandomStrollGoal(this, .85));

        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8));

        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 12, true, false,

                (player, world) -> player instanceof ServerPlayer p && valid(p)));

    }



    @Override public boolean canAttack(net.minecraft.world.entity.LivingEntity target) {
        return target.getType() == EntityTypes.PLAYER && super.canAttack(target);
    }



    @Override public void mdk$addedToLevel() {

        if (level() instanceof ServerLevel server && isAlive() && !equipped) equip(server);

    }



    @Override public void aiStep() {

        super.aiStep();

        if (!(level() instanceof ServerLevel level) || !isAlive()) return;

        if (!equipped) equip(level);

        if (expires > 0 && expires <= level.getGameTime()) {

            discard();

            return;

        }

        if (!isNoAi() && isPatrol()) patrol(level);

    }



    private boolean valid(ServerPlayer player) {

        if (!player.isAlive() || player.isCreative() || player.isSpectator()) return false;

        return home == null || Math.abs((double) player.getX() - home.getX() - .5) <= 150

                && Math.abs((double) player.getZ() - home.getZ() - .5) <= 150;

    }



    private void equip(ServerLevel level) {

        equipped = true;

        for (EquipmentSlot slot : ARMOR) {

            if (getItemBySlot(slot).isEmpty()) setItemSlot(slot, new ItemStack(CollectorArmorTiers.piece(2, slot)));

            setDropChance(slot, 0);

        }

        var weapon = isPatrol() ? Items.CROSSBOW : Items.IRON_SWORD;

        if (getMainHandItem().isEmpty()) setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(weapon));

        setDropChance(EquipmentSlot.MAINHAND, 0);

        if (!isPatrol() && expires == 0) expires = level.getGameTime() + GUARD_LIFETIME;

    }



    private void patrol(ServerLevel level) {

        if (home != null && patrolRoute.isEmpty()) {

            setPatrolRoute(List.of(home.offset(-95, 12, -95), home.offset(95, 12, -95),

                    home.offset(95, 12, 95), home.offset(-95, 12, 95)));

        }

        if (tickCount % 20 == 0) {

            var candidates = level.getEntitiesOfClass(ServerPlayer.class, getBoundingBox().inflate(30, 18, 30), this::valid);

            setTarget(candidates.stream().filter(this::hasLineOfSight).min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null));

        }

        int age = shotAge();

        if (age >= PATROL_WINDUP + 6) {

            entityData.set(SHOT, Integer.MIN_VALUE);

            shotPoint = null;

        } else if (age == PATROL_WINDUP && shotPoint != null) strike(level);

        if (shotAge() < 0 && getTarget() instanceof ServerPlayer target && valid(target) && level.getGameTime() >= nextShot) {

            nextShot = level.getGameTime() + 70;

            shotPoint = target.position();

            entityData.set(SHOT, (int) level.getGameTime());

            level.playSound(null, blockPosition(), ActorSounds.CAST.get(), SoundSource.HOSTILE, .85f, .8f);

            level.sendParticles(ParticleTypes.SMALL_FLAME, shotPoint.x, shotPoint.y + .25, shotPoint.z, 16, .75, .12, .75, .02);

        }

        if (shotPoint != null) {

            turnToward(shotPoint);

            setDeltaMovement(getDeltaMovement().scale(.55));

            return;

        }

        if (patrolRoute.isEmpty()) return;

        var destination = Vec3.atCenterOf(patrolRoute.get(waypoint));

        if (position().distanceToSqr(destination) < 3.5 * 3.5) waypoint = (waypoint + 1) % patrolRoute.size();

        var heading = destination.subtract(position());

        var velocity = heading.normalize().scale(.45);

        if (horizontalCollision && heading.y > -2) velocity = velocity.add(0, .12, 0);

        setDeltaMovement(getDeltaMovement().scale(.58).add(velocity.scale(.42)));

        turnToward(position().add(velocity));

    }



    private void turnToward(Vec3 goal) {

        Vec3 delta = goal.subtract(position());

        if (delta.horizontalDistanceSqr() > .001) {

            float yaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));

            float next = net.minecraft.util.Mth.approachDegrees(getYRot(), yaw, 12);

            setYRot(next);

            yHeadRot = next;

            yBodyRot = next;

        }

    }



    private void strike(ServerLevel level) {

        var start = getEyePosition();

        var direction = shotPoint.add(0, .7, 0).subtract(start);

        for (int i = 0; i < 13; i++) {

            var particle = start.add(direction.scale(i / 12.0));

            level.sendParticles(ParticleTypes.SMALL_FLAME, particle.x, particle.y, particle.z, 1, 0, 0, 0, 0);

        }

        level.playSound(null, blockPosition(), ActorSounds.SWEEP.get(), SoundSource.HOSTILE, .8f, .9f);

        for (var player : level.getEntitiesOfClass(ServerPlayer.class, new AABB(shotPoint, shotPoint).inflate(1.65, 2, 1.65), this::valid)) {

            if (level.clip(new ClipContext(start, player.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this))

                    .getType() == HitResult.Type.MISS) player.hurtOrSimulate(damageSources().mobAttack(this), 11f);

        }

    }



    @Override protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean credited) {

        super.dropCustomDeathLoot(level, source, credited);

        if (home != null && random.nextInt(10_000) == 0) com.mdk.cosmetic.platform.EntityDrops.spawn(this, com.mdk.cosmetic.RunicProgression.rune(2));

    }



    @Override public void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag nbt = new CompoundTag();


        super.addAdditionalSaveData(output);

        nbt.putBoolean("CityStats40",true);

        if (home != null) nbt.putLong("EncounterHome", home.asLong());

        if (!patrolRoute.isEmpty()) nbt.putLongArray("PatrolRoute", patrolRoute.stream().mapToLong(BlockPos::asLong).toArray());

        nbt.putInt("Waypoint", waypoint);

        nbt.putLong("EncounterExpiry", expires);

    
        com.mdk.cosmetic.platform.LegacyValues.write(output, nbt);
    }



    @Override public void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag nbt = com.mdk.cosmetic.platform.LegacyValues.read(input);


        super.readAdditionalSaveData(input);

        if(!nbt.getBooleanOr("CityStats40",false)) {

            int old=isPatrol()?38:30;

            var hp=getAttribute(Attributes.MAX_HEALTH);

            if(hp.getBaseValue()==old) {

                hp.setBaseValue(200);

                setHealth(getMaxHealth()*Math.clamp(nbt.getFloatOr("Health",0F)/old,0f,1f));

            }

            getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(.36);

            getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(isPatrol()?11:10);

        }

        if (nbt.contains("EncounterHome")) configure(BlockPos.of(nbt.getLongOr("EncounterHome",0L)));

        var route = nbt.getLongArray("PatrolRoute").orElse(new long[0]);

        if (route.length > 0 && route.length <= 24) {

            patrolRoute = java.util.Arrays.stream(route).mapToObj(BlockPos::of).toList();

            waypoint = Math.floorMod(nbt.getIntOr("Waypoint",0), patrolRoute.size());

        }

        expires = nbt.getLongOr("EncounterExpiry",0L);

    }

}



