package com.mdk.cosmetic.city;

import net.minecraft.world.entity.EntityTypes;



import com.mdk.cosmetic.progression.ActorSounds;

import com.mdk.cosmetic.CollectorArmorTiers;

import com.mdk.cosmetic.MDKCosmetic;

import com.mdk.cosmetic.ShardGuardEffects;

import java.util.ArrayList;

import java.util.Collections;

import java.util.List;

import java.util.Random;

import java.util.UUID;

import net.minecraft.core.BlockPos;

import net.minecraft.core.particles.ParticleTypes;

import net.minecraft.nbt.CompoundTag;

import net.minecraft.network.syncher.EntityDataAccessor;

import net.minecraft.network.syncher.EntityDataSerializers;

import net.minecraft.network.syncher.SynchedEntityData;

import net.minecraft.server.level.ServerBossEvent;

import net.minecraft.server.level.ServerLevel;

import net.minecraft.server.level.ServerPlayer;

import net.minecraft.sounds.SoundSource;

import net.minecraft.tags.DamageTypeTags;

import net.minecraft.tags.FluidTags;

import net.minecraft.world.BossEvent;

import net.minecraft.world.damagesource.DamageSource;

import net.minecraft.world.effect.MobEffectInstance;

import net.minecraft.world.effect.MobEffects;

import net.minecraft.world.entity.EntityType;

import net.minecraft.world.entity.EquipmentSlot;

import net.minecraft.world.entity.ai.attributes.AttributeSupplier;

import net.minecraft.world.entity.ai.attributes.Attributes;

import net.minecraft.world.entity.ai.goal.FloatGoal;

import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;

import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;

import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;

import net.minecraft.world.entity.ai.util.LandRandomPos;

import net.minecraft.world.entity.monster.Monster;

import net.minecraft.world.entity.player.Player;

import net.minecraft.world.item.ItemStack;

import net.minecraft.world.item.Items;

import net.minecraft.world.level.Level;

import net.minecraft.world.level.material.FluidState;

import net.minecraft.world.phys.AABB;

import net.minecraft.world.phys.Vec3;

import com.mdk.cosmetic.platform.EventHooks;



/** The two city enemies share equipment and a synchronized humanoid animation rig. */

public final class CityHumanoid extends Monster {

    @Override protected net.minecraft.sounds.SoundEvent getAmbientSound() { return ActorSounds.ASH.get(); }

    @Override protected net.minecraft.sounds.SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source) { return ActorSounds.WOUND.get(); }

    @Override protected net.minecraft.sounds.SoundEvent getDeathSound() { return ActorSounds.FADE.get(); }



    public static final int IDLE = 0, LEFT = 1, RIGHT = 2, HEAVY = 3, PARRY = 4, DODGE = 5, SPIN = 6, CHARGE = 7;

    public static final int SPIN_TICKS = 24;

    public static final int CHARGE_TICKS = 29;

    private static final int GUARD_LIFETIME = 60 * 20;

    private static final int STUCK_INTERVAL = 20;

    private static final int BLINK_INTERVAL = 200;

    private static final EntityDataAccessor<Integer> ACTION = SynchedEntityData.defineId(CityHumanoid.class, EntityDataSerializers.INT);

    private static final EntityDataAccessor<Integer> ACTION_START = SynchedEntityData.defineId(CityHumanoid.class, EntityDataSerializers.INT);

    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private static final int[] DURATION = {0, 12, 12, 18, 8, 9, SPIN_TICKS, CHARGE_TICKS};



    private final ServerBossEvent bossBar = new ServerBossEvent(java.util.UUID.randomUUID(), getDisplayName(), BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.NOTCHED_10);

    private boolean equipped;

    private int blinkCooldown = BLINK_INTERVAL;

    private int defenseCooldown;

    private int guardAttackCooldown;

    private long guardExpiresAt;

    private int chargeCooldown;

    private int pursuit;

    private int replan;

    private int combination;

    private int chaseTicks;

    private Vec3 heardAt;

    private Vec3 chargeDirection = Vec3.ZERO;

    private Vec3 progressOrigin;

    private BlockPos cityCenter;

    private List<BlockPos> patrolRoute;

    private int patrolIndex = -1;

    private int patrolDirection = 1;

    private int patrolLegTicks;

    private UUID assignedPlayer;

    private boolean chargeHit;

    private int spinRecovery;

    private int lastStepTick;

    private double stepTravel;



    public CityHumanoid(EntityType<? extends CityHumanoid> type, Level level) {

        super(type, level);

    }



    @Override public void checkDespawn() {
        if (!isCityBoss() && level().getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) discard();
        else super.checkDespawn();
    }



    public boolean isCityBoss() { return getType() == CityRegistry.BOSS.get(); }

    public int action() { return entityData.get(ACTION); }

    public int actionAge() { return (int) level().getGameTime() - entityData.get(ACTION_START); }



    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {

        super.defineSynchedData(builder);

        builder.define(ACTION, IDLE);

        builder.define(ACTION_START, 0);

    }



    public static AttributeSupplier.Builder guardAttributes() {

        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 10).add(Attributes.MOVEMENT_SPEED, .27)

                .add(Attributes.FOLLOW_RANGE, 32).add(Attributes.ATTACK_DAMAGE, 2);

    }



    public static AttributeSupplier.Builder bossAttributes() {

        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 200).add(Attributes.MOVEMENT_SPEED, .10)

                .add(Attributes.FOLLOW_RANGE, 36).add(Attributes.KNOCKBACK_RESISTANCE, .85)

                .add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.ATTACK_DAMAGE, 20);

    }



    @Override protected void registerGoals() {

        goalSelector.addGoal(0, new FloatGoal(this));

        if (!isCityBoss()) {

            targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));

            goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, .8, 0) {

                @Override public boolean canUse() { return getTarget() == null && super.canUse(); }

                @Override public boolean canContinueToUse() { return getTarget() == null && super.canContinueToUse(); }

            });

        }

        if (!isCityBoss()) goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8));

    }



    public void equip() {

        if (!isCityBoss() && guardExpiresAt == 0) guardExpiresAt = level().getGameTime() + GUARD_LIFETIME;

        if (equipped) return;

        equipped = true;

        for (EquipmentSlot slot : ARMOR) {

            setItemSlot(slot, new ItemStack(CollectorArmorTiers.piece(1, slot)));

            setDropChance(slot, 0);

        }

        if (!isCityBoss()) {

            var weapons = List.of(Items.TRIDENT, Items.DIAMOND_SWORD, Items.MACE);

            setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(weapons.get(random.nextInt(weapons.size()))));

            setDropChance(EquipmentSlot.MAINHAND, 0);

        } else {

            setPersistenceRequired();

        }

    }



    public void assign(BlockPos center, Player player) {

        cityCenter = center.immutable();

        patrolRoute = null;

        if (player != null) {

            assignedPlayer = player.getUUID();

            setTarget(player);

            setPersistenceRequired();

        }

    }



    @Override public boolean canAttack(net.minecraft.world.entity.LivingEntity target) {
        return target.getType() == EntityTypes.PLAYER && super.canAttack(target);
    }



    @Override public void aiStep() {

        double startX = getX(), startZ = getZ();

        super.aiStep();

        if (!(level() instanceof ServerLevel server) || !isAlive()) return;

        equip();

        if (!isCityBoss() && server.getGameTime() >= guardExpiresAt) {

            discard();

            return;

        }

        if (isNoAi()) return;

        footfall(server, Math.hypot(getX() - startX, getZ() - startZ));

        if (defenseCooldown > 0) defenseCooldown--;

        if (getTarget() != null && !valid(getTarget() instanceof Player player ? player : null)) setTarget(null);

        if (action() != IDLE && actionAge() >= DURATION[action()]) playAction(IDLE);

        if (isCityBoss()) {

            bossBar.setProgress(getHealth() / getMaxHealth());

            bossBar.setVisible(getTarget() != null);

            tickBoss(server);

        } else {

            tickGuard(server);

        }

    }



    private void tickGuard(ServerLevel server) {

        if (tickCount % 30 == 1) {

            if (CollectorArmorTiers.tier(this, EquipmentSlot.HEAD) == 1)

                addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 80, 0, false, false));

            if (CollectorArmorTiers.tier(this, EquipmentSlot.FEET) == 1)

                addEffect(new MobEffectInstance(MDKCosmetic.SHARD_WATER_WALKING.holder(), 80, 0, false, false));

        }

        if (guardAttackCooldown > 0) guardAttackCooldown--;

        if (chargeCooldown > 0) chargeCooldown--;

        if (assignedPlayer != null && server.getPlayerByUUID(assignedPlayer) instanceof ServerPlayer player

                && valid(player) && distanceToSqr(player) < 70 * 70 && getTarget() != player) {

            setTarget(player);

            replan = 0;

        }

        if (!(getTarget() instanceof Player target)) return;

        if (blinkCooldown > 0) blinkCooldown--;

        boolean canHit = isWithinMeleeAttackRange(target) && hasLineOfSight(target);

        if (blinkCooldown == 0 && !canHit) {

            blinkCooldown = HumanoidBlink.near(this, target) ? BLINK_INTERVAL : 10;

            canHit = isWithinMeleeAttackRange(target) && hasLineOfSight(target);

            replan = 0;

        }

        getLookControl().setLookAt(target, 90, 40);

        if (action() == CHARGE) {

            int age = actionAge();

            if (canHit || age >= 14 || horizontalCollision && age > 6) {

                playAction(IDLE);

            } else {

                if (age >= 5) {

                    setDeltaMovement(chargeDirection.x * .78, getDeltaMovement().y, chargeDirection.z * .78);

                    needsSync = true;

                }

                return;

            }

        }

        double gap = distanceToSqr(target);

        if (!canHit && chargeCooldown == 0 && gap > 25 && gap < 15 * 15 && action() == IDLE && hasLineOfSight(target)) {

            chargeDirection = horizontal(target.position().subtract(position()));

            getNavigation().stop();

            face(chargeDirection);

            chargeCooldown = 92;

            playAction(CHARGE);

            playSound(ActorSounds.SWEEP.get(), .64f, 1.12f);

            return;

        }

        if (canHit) {

            getNavigation().stop();

            if (guardAttackCooldown == 0 && ((action() != PARRY && action() != DODGE) || actionAge() >= 4)) {

                guardAttackCooldown = 10;

                doHurtTarget(server, target);

            }

        } else if (replan-- <= 0) {

            replan = 4;

            getNavigation().moveTo(target, 1.3);

        }

    }



    @Override public boolean canStandOnFluid(FluidState state) {

        return !isCityBoss() && state.is(FluidTags.WATER) && hasEffect(MDKCosmetic.SHARD_WATER_WALKING.holder())

                || super.canStandOnFluid(state);

    }



    @Override public boolean doHurtTarget(net.minecraft.server.level.ServerLevel serverWorld, net.minecraft.world.entity.Entity entity) {

        if (isCityBoss() || !(entity instanceof Player)) return false;

        playAction(++combination % 2 == 0 ? LEFT : RIGHT);

        return super.doHurtTarget(serverWorld, entity);

    }



    @Override public boolean hurtServer(net.minecraft.server.level.ServerLevel serverWorld, DamageSource source, float amount) {

        if (level() instanceof ServerLevel server && isAlive() && source.getEntity() instanceof Player attacker && valid(attacker)) {

            if (isCityBoss()) {

                hear(attacker.position(), attacker);

            } else {

                if (getTarget() != attacker) {

                    assignedPlayer = attacker.getUUID();

                    setTarget(attacker);

                    replan = 0;

                }

                if (defenseCooldown == 0 && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)

                        && defend(server, source, attacker)) return false;

            }

        }

        boolean damaged = super.hurtServer(serverWorld, source, amount);

        if (damaged && !isCityBoss() && level() instanceof ServerLevel

                && CollectorArmorTiers.tier(this, EquipmentSlot.CHEST) == 1

                && source.getEntity() instanceof Player player && ShardGuardEffects.canFreeze(player)) {

            player.addEffect(new MobEffectInstance(MDKCosmetic.SHARD_FROZEN.holder(), 40, 0, false, true, true));

        }

        return damaged;

    }



    private boolean defend(ServerLevel server, DamageSource source, Player attacker) {

        Vec3 toward = attacker.position().subtract(position()).normalize();

        if (source.getDirectEntity() == attacker && getViewVector(1).dot(toward) > .25 && random.nextFloat() < .27f) {

            defenseCooldown = 65;

            playAction(PARRY);

            playSound(ActorSounds.IMPACT.get(), .9f, 1.15f);

            return true;

        }

        if (random.nextFloat() >= .16f) return false;

        defenseCooldown = 95;

        playAction(DODGE);

        Vec3 side = new Vec3(-toward.z, 0, toward.x).scale(random.nextBoolean() ? .65 : -.65);

        push(side.x, .18, side.z);

        server.sendParticles(ParticleTypes.CLOUD, getX(), getY() + .8, getZ(), 8, .4, .3, .4, .05);

        return true;

    }



    public void hear(Vec3 location, Player player) {

        if (!isCityBoss() || !isAlive() || level().getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) return;

        if (heardAt == null) {

            replan = 0;

            getNavigation().stop();

        }

        heardAt = location;

        pursuit = 200;

        if (valid(player)) setTarget(player);

    }



    private void tickBoss(ServerLevel server) {

        if (server.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) {

            setTarget(null);

            heardAt = null;

            blinkCooldown = BLINK_INTERVAL;

            if (action() != IDLE) playAction(IDLE);

            patrolAtRest(server);

            return;

        }

        if (chargeCooldown > 0) chargeCooldown--;

        if (spinRecovery > 0) spinRecovery--;

        if (replan > 0) replan--;

        if (tickCount % 5 == 0) {

            Player nearby = server.getNearestPlayer(this, 2);

            if (valid(nearby) && hasLineOfSight(nearby)) hear(nearby.position(), nearby);

        }

        if (pursuit > 0 && --pursuit == 0) {

            heardAt = null;

            setTarget(null);

            getNavigation().stop();

        }

        Player player = getTarget() instanceof Player p ? p : null;

        if (valid(player) && hasLineOfSight(player) && distanceToSqr(player) <= 32 * 32) {

            heardAt = player.position();

            pursuit = 200;

        }

        if (!valid(player) || player.level() != server || heardAt == null) {

            blinkCooldown = BLINK_INTERVAL;

        } else if (--blinkCooldown <= 0) {

            if (blinkToOpponent(server, player)) {

                blinkCooldown = BLINK_INTERVAL;

                return;

            }

            blinkCooldown = 10;

        }

        if (action() != IDLE) {

            resolveBossAction(server);

            return;

        }

        if (heardAt == null) {

            patrolAtRest(server);

            return;

        }

        // Sprint uses vanilla's 30% speed modifier: .15 × 1.3 vs. the player's .10 × 1.3.

        setSprinting(true);

        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(.15);

        getLookControl().setLookAt(heardAt.x, heardAt.y + .8, heardAt.z, 55, 40);

        Vec3 heading = horizontal(heardAt.subtract(position()));

        double distance = position().distanceToSqr(heardAt);

        if (player != null && distanceToSqr(player) < 3.1 * 3.1 && hasLineOfSight(player)) {

            resetChaseProgress();

            playAction(switch (combination++ % 3) { case 0 -> LEFT; case 1 -> RIGHT; default -> HEAVY; });

            return;

        }

        if (player != null && chargeCooldown == 0 && distance >= 16 && distance <= 29 * 29 && hasLineOfSight(player)) {

            resetChaseProgress();

            chargeDirection = heading;

            chargeCooldown = 84;

            chargeHit = false;

            face(heading);

            playAction(CHARGE);

            playSound(ActorSounds.CAST.get(), .95f, .87f);

            return;

        }

        if (chaseIsStuck() && spinRecovery == 0) {

            spinRecovery = 80;

            playAction(SPIN);

            playSound(ActorSounds.SWEEP.get(), .88f, .81f);

            return;

        }

        if (distance < 1.5 && player == null) {

            heardAt = null;

            resetChaseProgress();

            return;

        }

        if (replan == 0) {

            replan = 10;

            getNavigation().moveTo(heardAt.x, heardAt.y, heardAt.z, 1);

        }

    }



    private boolean blinkToOpponent(ServerLevel level, Player target) {

        AABB home = null;

        if (cityCenter != null) {

            int radius = CityData.get(level).radius(cityCenter);

            home = AABB.encapsulatingFullBlocks(cityCenter.offset(-radius, -24, -radius), cityCenter.offset(radius, 90, radius));

            if (!home.contains(target.position())) return false;

        }

        AABB territory = home;

        if (!HumanoidBlink.near(this, target, box -> territory == null

                || territory.minX <= box.minX && territory.minY <= box.minY && territory.minZ <= box.minZ

                && territory.maxX >= box.maxX && territory.maxY >= box.maxY && territory.maxZ >= box.maxZ)) return false;

        playAction(IDLE);

        resetChaseProgress();

        replan = 0;

        heardAt = target.position();

        face(horizontal(heardAt.subtract(position())));

        return true;

    }



    private boolean chaseIsStuck() {

        if (progressOrigin == null) progressOrigin = position();

        if (++chaseTicks < STUCK_INTERVAL) return false;

        Vec3 movement = position().subtract(progressOrigin);

        boolean stuck = movement.horizontalDistanceSqr() < .16;

        progressOrigin = position();

        chaseTicks = 0;

        return stuck;

    }



    private void resetChaseProgress() {

        progressOrigin = null;

        chaseTicks = 0;

    }



    private void patrolAtRest(ServerLevel level) {

        resetChaseProgress();

        setSprinting(false);

        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(.10);

        patrol(level);

    }



    private void patrol(ServerLevel level) {

        if (getNavigation().isInProgress() && --patrolLegTicks > 0) return;

        boolean timedOut = getNavigation().isInProgress();

        getNavigation().stop();

        var cities = CityData.get(level);

        if (cityCenter != null) {

            if (patrolRoute == null) patrolRoute = ShardCityPiece.patrolWaypoints(cityCenter, cities.radius(cityCenter));

            if (!patrolRoute.isEmpty()) {

                if (patrolIndex < 0 || patrolIndex >= patrolRoute.size()) {

                    patrolIndex = closestPatrolWaypoint();

                } else if (timedOut) {

                    advancePatrol();

                }

                for (int attempts = 0; attempts < Math.min(6, patrolRoute.size()); attempts++) {

                    BlockPos next = patrolRoute.get(patrolIndex);

                    double distance = next.distToCenterSqr(position());

                    if (distance > 4 && distance < 36 * 36 && level.isPositionEntityTicking(next)) {

                        var path = getNavigation().createPath(next, 0);

                        if (path != null && path.canReach() && getNavigation().moveTo(path, 1.05)) {

                            patrolLegTicks = 320;

                            return;

                        }

                    }

                    advancePatrol();

                }

            }

        }

        Vec3 next = LandRandomPos.getPos(this, 13, 4, pos -> cityCenter == null || cities.outsideDistance(cityCenter, pos) <= -1

                ? pos.distSqr(blockPosition()) : Double.NEGATIVE_INFINITY);

        if (next != null && getNavigation().moveTo(next.x, next.y, next.z, 1.05)) patrolLegTicks = 240;

    }



    private int closestPatrolWaypoint() {

        int best = 0;

        double distance = Double.POSITIVE_INFINITY;

        for (int index = 0; index < patrolRoute.size(); index++) {

            double candidate = patrolRoute.get(index).distToCenterSqr(position());

            if (candidate < distance) {

                best = index;

                distance = candidate;

            }

        }

        return best;

    }



    private void advancePatrol() {

        if (patrolRoute.size() < 2) return;

        if (patrolIndex == 0) patrolDirection = 1;

        if (patrolIndex == patrolRoute.size() - 1) patrolDirection = -1;

        patrolIndex += patrolDirection;

    }



    private void resolveBossAction(ServerLevel level) {

        int age = actionAge();

        switch (action()) {

            case LEFT, RIGHT -> { if (age == 4) hitPlayers(20, 3.1, true); }

            case HEAVY -> { if (age == 7) hitPlayers(40, 3.45, true); }

            case SPIN -> {

                if (age % 3 == 0) smash(level, nearbyObstacles());

                if (age == 4 || age == 15) {

                    hitPlayers(20, 3.25, false);

                    level.sendParticles(ParticleTypes.SWEEP_ATTACK, getX(), getY() + 1.3, getZ(), 3, .9, .25, .9, 0);

                }

            }

            case CHARGE -> {

                if (chargeHit || age >= 23) return;

                if (age <= 10 && getTarget() instanceof Player opponent) {

                    var towards = horizontal(opponent.position().subtract(position()));

                    if (towards.lengthSqr() > .5) chargeDirection = horizontal(chargeDirection.lerp(towards, .22));

                }

                face(chargeDirection);

                if (age < 6) return;

                if (age % 3 == 0) smash(level, obstacles(chargeDirection));

                Vec3 delta = getDeltaMovement();

                double speed = Math.min(1.22, .64 + (age - 6) * .13);

                var ahead = position().add(chargeDirection.scale(speed + getBbWidth() * .55));

                var support = BlockPos.containing(ahead.add(0, -.15, 0));

                if (!level.getBlockState(support).blocksMotion() && !level.getBlockState(support.below()).blocksMotion()) {

                    setDeltaMovement(0, delta.y, 0);

                    playAction(IDLE);

                    replan = 0;

                    return;

                }

                setDeltaMovement(chargeDirection.x * speed, delta.y, chargeDirection.z * speed);

                needsSync = true;

                chargeHit = hitPlayers(20, 2.5, true);

                if (chargeHit) setDeltaMovement(getDeltaMovement().multiply(.18,1,.18));

            }

            default -> {}

        }

    }



    private ArrayList<BlockPos> obstacles(Vec3 direction) {

        var result = new ArrayList<BlockPos>();

        if (direction.lengthSqr() < .5) return result;

        Vec3 side = new Vec3(-direction.z, 0, direction.x);

        Vec3 front = position().add(direction.scale(1.18));

        for (int y = 0; y <= 3; y++) {

            for (int x = -1; x <= 1; x++) {

                var pos = BlockPos.containing(front.add(side.scale(x * .7)).add(0, y + .1, 0));

                if (!result.contains(pos)) result.add(pos);

            }

        }

        return result;

    }



    private ArrayList<BlockPos> nearbyObstacles() {

        var result = new ArrayList<BlockPos>();

        BlockPos origin = blockPosition();

        for (var pos : BlockPos.betweenClosed(origin.offset(-3, 0, -3), origin.offset(3, 3, 3))) {

            double dx = pos.getX() + .5 - getX();

            double dz = pos.getZ() + .5 - getZ();

            if (dx * dx + dz * dz <= 8.0) result.add(pos.immutable());

        }

        return result;

    }



    private void smash(ServerLevel level, ArrayList<BlockPos> blocks) {

        if (!EventHooks.canEntityGrief(level, this)) return;

        Collections.shuffle(blocks, new Random(random.nextLong()));

        int destroyed = 0;

        for (BlockPos pos : blocks) {

            if (!level.hasChunkAt(pos)) continue;

            var state = level.getBlockState(pos);

            if (state.isAir() || state.getCollisionShape(level, pos).isEmpty() || state.getDestroySpeed(level, pos) < 0

                    || !EventHooks.onEntityDestroyBlock(this, pos, state)) continue;

            if (level.destroyBlock(pos, true, this)) destroyed++;

            if (destroyed >= 5) break;

        }

        if (destroyed > 0) playSound(ActorSounds.IMPACT.get(), 1, .70f);

    }



    private boolean hitPlayers(float damage, double reach, boolean inFront) {

        boolean hit = false;

        for (Player p : level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(reach, .5, reach), CityHumanoid::valid)) {

            if (distanceToSqr(p) > reach * reach || !hasLineOfSight(p)

                    || inFront && horizontal(p.position().subtract(position())).dot(horizontal(getViewVector(1))) < -.15) continue;

            if (p.hurtOrSimulate(damageSources().mobAttack(this), damage)) {

                Vec3 away = horizontal(p.position().subtract(position()));

                p.push(away.x * .65, .2, away.z * .65);

                hit = true;

            }

        }

        return hit;

    }



    private static Vec3 horizontal(Vec3 v) { return new Vec3(v.x, 0, v.z).normalize(); }

    private static boolean valid(Player p) { return p != null && p.isAlive() && !p.isCreative() && !p.isSpectator(); }

    private void face(Vec3 direction) {

        if (direction.lengthSqr() > .5) {

            setYRot((float) Math.toDegrees(Math.atan2(-direction.x, direction.z)));

            setYBodyRot(getYRot());

            setYHeadRot(getYRot());

        }

    }



    private void playAction(int action) {

        entityData.set(ACTION_START, (int) level().getGameTime());

        entityData.set(ACTION, action);

        if (isCityBoss() && action != IDLE) getNavigation().stop();

    }



    @Override protected void playStepSound(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {

        // Ground travel drives one spatial sound for all clients, including a charging colossus.

    }



    private void footfall(ServerLevel level, double distance) {

        if (isSilent() || !onGround() || distance < .012 || distance > 2) {

            if (distance < .012 || !onGround()) stepTravel = 0;

            return;

        }

        stepTravel += distance;

        boolean heavy = isCityBoss();

        double stride = heavy ? 1.72 : 1.05;

        if (stepTravel < stride || tickCount - lastStepTick < (heavy ? 6 : 5)) return;

        stepTravel %= stride;

        lastStepTick = tickCount;

        level.playSound(null, getX(), getY() + .12, getZ(), ActorSounds.STEP.get(), SoundSource.HOSTILE,

                heavy ? 1.85f : .78f, (heavy ? .89f : 1.27f) + random.nextFloat() * .08f);

    }



    @Override public void startSeenByPlayer(ServerPlayer p) {

        super.startSeenByPlayer(p);

        if (isCityBoss()) bossBar.addPlayer(p);

    }

    @Override public void stopSeenByPlayer(ServerPlayer p) {

        super.stopSeenByPlayer(p);

        if (isCityBoss()) bossBar.removePlayer(p);

    }

    public boolean assignedCity() { return cityCenter != null; }

    @Override protected void dropCustomDeathLoot(ServerLevel level,DamageSource source,boolean credited) {

        super.dropCustomDeathLoot(level,source,credited);

        if (cityCenter == null || !CityData.get(level).active(cityCenter)) return;

        if (isCityBoss() || random.nextInt(10_000)==0)

            com.mdk.cosmetic.platform.EntityDrops.spawn(this, new net.minecraft.world.item.ItemStack(com.mdk.cosmetic.RunicProgression.rune(1),isCityBoss()?5:1));

    }

    @Override public void die(DamageSource source) {

        super.die(source);

        if (isCityBoss() && cityCenter != null && level() instanceof ServerLevel level)

            CityData.get(level).defeat(cityCenter, getUUID());

    }



    @Override public void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag tag = new CompoundTag();


        super.addAdditionalSaveData(output);

        tag.putBoolean("CityEquipped", equipped);

        tag.putInt("BlinkCooldown", blinkCooldown);

        tag.putInt("ChargeCooldown", chargeCooldown);

        if (guardExpiresAt != 0) tag.putLong("GuardExpiresAt", guardExpiresAt);

        if (patrolIndex >= 0) tag.putInt("PatrolIndex", patrolIndex);

        tag.putBoolean("PatrolReturning", patrolDirection < 0);

        if (cityCenter != null) tag.putLong("CityCenter", cityCenter.asLong());

        if (assignedPlayer != null) tag.store("AssignedPlayer",net.minecraft.core.UUIDUtil.CODEC,assignedPlayer);

    
        com.mdk.cosmetic.platform.LegacyValues.write(output, tag);
    }



    @Override public void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);


        super.readAdditionalSaveData(input);

        equipped = tag.getBooleanOr("CityEquipped",false);

        blinkCooldown = tag.contains("BlinkCooldown") ? tag.getIntOr("BlinkCooldown",0) : BLINK_INTERVAL;

        // Older saves allowed a full minute between rushes.

        chargeCooldown = Math.clamp(tag.getIntOr("ChargeCooldown",0),0,isCityBoss() ? 84 : 92);

        guardExpiresAt = tag.getLongOr("GuardExpiresAt",0L);

        patrolIndex = tag.contains("PatrolIndex") ? tag.getIntOr("PatrolIndex",0) : -1;

        patrolDirection = tag.getBooleanOr("PatrolReturning",false) ? -1 : 1;

        if (tag.contains("CityCenter")) cityCenter = BlockPos.of(tag.getLongOr("CityCenter",0L));

        if (tag.read("AssignedPlayer",net.minecraft.core.UUIDUtil.CODEC).isPresent()) assignedPlayer = tag.read("AssignedPlayer",net.minecraft.core.UUIDUtil.CODEC).orElseThrow();

    }

}



