package com.mdk.cosmetic.progression;

import net.minecraft.world.entity.EntityTypes;

import com.mdk.cosmetic.MDKCosmetic;
import java.util.Comparator;
import java.util.List;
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
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import static com.mdk.cosmetic.progression.EncounterAttack.Pattern;




public final class EncounterBoss extends Monster {

    @Override protected net.minecraft.sounds.SoundEvent getAmbientSound() { return isArchon() ? ActorSounds.RIFT.get() : ActorSounds.ASH.get(); }

    @Override protected net.minecraft.sounds.SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source) { return ActorSounds.WOUND.get(); }

    @Override protected net.minecraft.sounds.SoundEvent getDeathSound() { return ActorSounds.FADE.get(); }



    private static final EntityDataAccessor<Integer> ATTACK = SynchedEntityData.defineId(EncounterBoss.class, EntityDataSerializers.INT);

    private static final EntityDataAccessor<Integer> START = SynchedEntityData.defineId(EncounterBoss.class, EntityDataSerializers.INT);

    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(EncounterBoss.class, EntityDataSerializers.INT);

    private static final double HOME_RANGE = 32;



    private final ServerBossEvent bar;

    private BlockPos home;

    private UUID lastFocus;

    private Vec3 forward = new Vec3(0, 0, 1);

    private Vec3 combatOrigin = Vec3.ZERO;

    private Vec3 aim = Vec3.ZERO;

    private List<Vec3> marks = List.of();

    private List<ServerPlayer> nearby = List.of();

    private int recovery = 12;

    private int thrustTicks;

    private int nextStep;

    private double footTravel;

    private int defenseReadyAt;

    private int skirtWall;

    private int sequence;

    private int blinkTicks;

    private long lastBlink;

    public long lastCombatBlink() { return lastBlink; }

    private static final int RALLY = -1;



    public EncounterBoss(EntityType<? extends EncounterBoss> type, Level level) {

        super(type, level);

        boolean end = isArchon();

        bar = new ServerBossEvent(java.util.UUID.randomUUID(), getDisplayName(), end ? BossEvent.BossBarColor.PURPLE : BossEvent.BossBarColor.RED,

                BossEvent.BossBarOverlay.NOTCHED_10);

        bar.setVisible(false);

        setPersistenceRequired();

    }



    public static AttributeSupplier.Builder attributes(boolean archon) {

        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, archon ? 7000 : 2000)

                .add(Attributes.MOVEMENT_SPEED, archon ? .60 : .33).add(Attributes.ATTACK_DAMAGE, archon ? 42 : 24)

                .add(Attributes.FOLLOW_RANGE, 42).add(Attributes.KNOCKBACK_RESISTANCE, archon ? .8 : .95)

                .add(Attributes.ARMOR, archon ? 10 : 8).add(Attributes.STEP_HEIGHT, 1.15);

    }



    @Override protected net.minecraft.world.InteractionResult mobInteract(net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand) {

        if(isArchon() && hand==net.minecraft.world.InteractionHand.MAIN_HAND && !player.isSpectator()) {

            if (level().isClientSide()) return net.minecraft.world.InteractionResult.SUCCESS;

            if (player instanceof ServerPlayer visitor && com.mdk.cosmetic.endcity.EndCityRegistry.peaceful(this,visitor.level())) {

                com.mdk.cosmetic.endcity.ArchonDialogue.open(visitor,this);

                return net.minecraft.world.InteractionResult.CONSUME;

            }

        }

        return super.mobInteract(player,hand);

    }

    public boolean isArchon() { return getType() == EncounterActors.RIFT_ARCHON.get(); }

    public int phase() { return entityData.get(PHASE); }

    public int rallyTicks() { return (isArchon() ? 19 : 21) - phase(); }

    public int actionId() { return entityData.get(ATTACK); }

    public int actionAge() { return Math.max(0, (int) level().getGameTime() - entityData.get(START)); }

    public BlockPos encounterHome() { return home; }

    public void configure(BlockPos position) { home = position.immutable(); }



    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {

        super.defineSynchedData(builder);

        builder.define(ATTACK, 0).define(START, 0).define(PHASE, 1);

    }




    @Override public boolean removeWhenFarAway(double distance) { return false; }

    @Override public boolean canAttack(net.minecraft.world.entity.LivingEntity target) { return target.getType() == EntityTypes.PLAYER && super.canAttack(target); }

    @Override public boolean causeFallDamage(double distance, float multiplier, DamageSource source) {

        return !isArchon() && super.causeFallDamage(distance, multiplier, source);

    }

    @Override public boolean canBeAffected(MobEffectInstance effect) {

        return (!isArchon() || !effect.getEffect().is(MobEffects.SLOWNESS.unwrapKey().orElseThrow()))

                && super.canBeAffected(effect);

    }



    @Override public void startSeenByPlayer(ServerPlayer viewer) {

        super.startSeenByPlayer(viewer);

        bar.addPlayer(viewer);

    }



    @Override public void stopSeenByPlayer(ServerPlayer viewer) {

        super.stopSeenByPlayer(viewer);

        bar.removePlayer(viewer);

    }



    @Override public boolean hurtServer(net.minecraft.server.level.ServerLevel serverWorld, DamageSource source, float amount) {

        if (source.is(DamageTypes.GENERIC_KILL)) return super.hurtServer(serverWorld, source, amount);

        if (actionId() == RALLY || phase() < phaseForHealth()) return false;

        if (source.getEntity() instanceof ServerPlayer attacker && !attacker.isCreative() && !eligible(attacker)) return false;

        var move = EncounterAttack.byId(actionId());

        Vec3 counterStep = null;

        boolean braced = false;

        if (move != null && tickCount >= defenseReadyAt && actionAge() < move.windup() - 3

                && source.getDirectEntity() instanceof ServerPlayer attacker && eligible(attacker)

                && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_ARMOR)

                && forward.dot(attacker.position().subtract(position()).multiply(1,0,1).normalize()) > .55) {

            if (!isArchon() && (move.pattern() == Pattern.CONE || move.pattern() == Pattern.RING)) {

                braced = true;

                amount *= .35f;

            } else if (isArchon() && (move.pattern() == Pattern.DASH || move.pattern() == Pattern.FORK)) {

                Vec3 side = new Vec3(forward.z, .12, -forward.x);

                if (sequence % 2 == 0) side = side.multiply(-1,1,-1);

                if (level().noCollision(this, getBoundingBox().expandTowards(side.scale(1.5)))) {

                    counterStep = side.scale(.96);

                    amount *= .65f;

                }

            }

        }

        boolean damaged = super.hurtServer(serverWorld, source, amount);

        if (damaged && braced) {

            defenseReadyAt = tickCount + 45;

            playSound(ActorSounds.IMPACT.get(), .7f, 1.26f);

        } else if (damaged && counterStep != null) {

            defenseReadyAt = tickCount + 57;

            // Apply after native knockback so the hit cannot halve the visible lateral step.

            setDeltaMovement(counterStep);

            needsSync = true;

            playSound(ActorSounds.SWEEP.get(), .72f, 1.18f);

        }

        return damaged;

    }



    @Override protected void actuallyHurt(net.minecraft.server.level.ServerLevel serverWorld, DamageSource source, float amount) {

        float threshold = getMaxHealth() * (phase() == 1 ? .5f : .16f);

        super.actuallyHurt(serverWorld, source, amount);

        if (phase() < 3 && getHealth() < threshold && !source.is(DamageTypes.GENERIC_KILL)) setHealth(threshold);

    }



    @Override public void aiStep() {

        double xBefore = getX(), zBefore = getZ();

        super.aiStep();

        if (!(level() instanceof ServerLevel level) || !isAlive()) return;

        if (home == null) configure(blockPosition());

        bar.setProgress(getHealth() / getMaxHealth());

        if(isArchon() && com.mdk.cosmetic.endcity.EndCityRegistry.peaceful(this,level) && !isNoAi()) {

            if(actionId()!=0) action(0);

            setTarget(null); setNoGravity(false); bar.setVisible(false);

            if(tickCount%100==0 && !com.mdk.cosmetic.endcity.ArchonDialogue.conversing(this)) {

                int turn=Math.floorMod((int)(level.getGameTime()/240),4);

                var point=home.relative(net.minecraft.core.Direction.from2DDataValue(turn),6);

                if(level.hasChunkAt(point) && level.getBlockState(point.below()).blocksMotion())

                    getNavigation().moveTo(point.getX()+.5,point.getY(),point.getZ()+.5,.45);

            }

            return;

        }

        if (isNoAi() || level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) {

            if (actionId() != 0) action(0);

            setTarget(null);

            setNoGravity(false);

            bar.setVisible(false);

            return;

        }

        if (tickCount % 8 == 0 || getTarget() != null && !eligible(getTarget())) refreshTargets(level);

        setNoGravity(isArchon() && eligible(getTarget()));

        double travel = Math.hypot(getX() - xBefore, getZ() - zBefore);

        if (!isArchon() && onGround() && travel > .015 && travel < 2) {

            footTravel += travel;

            if (footTravel > 2 && tickCount >= nextStep) {

                footTravel %= 2;

                nextStep = tickCount + 6;

                if (!isSilent()) level.playSound(null, blockPosition(), ActorSounds.STEP.get(), SoundSource.HOSTILE, 1.6f, .79f);

            }

        } else footTravel = 0;

        bar.setVisible(!nearby.isEmpty());

        if (getTarget() instanceof ServerPlayer focus && eligible(focus)) {

            ++blinkTicks;

            if (blinkTicks == 188) {

                level.sendParticles(ParticleTypes.REVERSE_PORTAL, focus.getX(), focus.getY()+1, focus.getZ(), 20, 1.5, .5, 1.5, .07);

            }

            if (blinkTicks >= 200 && actionId() != RALLY && blinkNear(level, focus)) {

                action(0);

                blinkTicks = 0;

                lastBlink = level.getGameTime();

            }

        } else blinkTicks = 0;

        // Multi-hit charges can carry a boss over a rim. Recover to the arena instead of pathfinding up a sheer wall.

        if (getY()<home.getY()-9 && level.hasChunkAt(home)) {

            Vec3 back=Vec3.atBottomCenterOf(home);

            var landing=getBoundingBox().move(back.subtract(position()));

            if (level.noCollision(this,landing) && !level.containsAnyLiquid(landing)

                    && level.getBlockState(home.below()).blocksMotion()) {

                teleportTo(back.x,back.y,back.z);

                setDeltaMovement(Vec3.ZERO);

                resetFallDistance();

                action(0);

                recovery=8;

            }

        }

        if (phaseForHealth() > phase()) {

            entityData.set(PHASE, phaseForHealth());

            rally(level);

        }

        if (actionId() == RALLY) {

            if (actionAge() == 7) level.sendParticles(ParticleTypes.PORTAL, getX(), getY() + 1.9, getZ(), 38, 1.1, 1.7, 1.1, .2);

            if (actionAge() >= rallyTicks()) {

                action(0);

                recovery = 3;

            }

            return;

        }

        if (actionId() != 0) {

            resolve(level);

            return;

        }

        if (recovery > 0) recovery--;

        if (distanceToSqr(Vec3.atBottomCenterOf(home)) > HOME_RANGE * HOME_RANGE) {

            setTarget(null);

            setNoGravity(false);

            getNavigation().moveTo(home.getX() + .5, home.getY(), home.getZ() + .5, 1.25);

            return;

        }

        if (getTarget() == null) return;

        getLookControl().setLookAt(getTarget(), 28, 22);

        double distance = distanceToSqr(getTarget());

        pursue(level, getTarget(), false);

        if (recovery == 0 && distance <= HOME_RANGE * HOME_RANGE * 4 && hasLineOfSight(getTarget())) {

            var choices = EncounterAttack.forPhase(isArchon() ? 3 : 2, phase());

            int offset = (int) (getUUID().getLeastSignificantBits() & 0xFFL) % choices.size();

            var next = choices.get(Math.floorMod(sequence + offset, choices.size()));

            // Advance to an attack that reaches the target instead of stalling on a melee slot.

            for (int i = 1; i < choices.size() && distance > next.reach() * next.reach()

                    && next.pattern() != Pattern.MARKS && next.pattern() != Pattern.IMPACT && next.pattern() != Pattern.CROSS && next.pattern() != Pattern.WELL; i++) {

                sequence++;

                next = choices.get(Math.floorMod(sequence + offset, choices.size()));

            }

            if (getTarget() instanceof ServerPlayer player) begin(level, next, player);

        }

    }



    private void pursue(ServerLevel level, net.minecraft.world.entity.LivingEntity target, boolean casting) {

        Vec3 to = target.position().subtract(position());

        double range = to.horizontalDistance();

        if (!isArchon()) {

            if (range > 3.4 && tickCount % 6 == 0) {

                getNavigation().moveTo(target, casting ? 1.42 : 1.63 + .16 * phase());

            } else if (range <= 3.4) getNavigation().stop();

            return;

        }

        getNavigation().stop();

        Vec3 heading = to.multiply(1,0,1).normalize();

        double closing = range > 4 ? (casting ? .27 : .48 + .06 * phase()) : 0;

        Vec3 side = new Vec3(-heading.z, 0, heading.x).scale((sequence % 2 == 0 ? 1 : -1) * (range < 11 ? .23 : .075));

        Vec3 course = heading.scale(closing).add(side).scale(2);

        boolean obstacle = course.lengthSqr() > .01 && !level.noCollision(this, getBoundingBox().expandTowards(course.normalize().scale(1.6)));

        double height = target.getY() + (range > 8 ? 2.7 : 1.15);

        double lift = Math.clamp((height - getY()) * .22, -.39, .39);

        if (obstacle && level.noCollision(this,getBoundingBox().expandTowards(0,.9,0))) {

            lift = .49;

            course = course.scale(.18);

        } else if (obstacle) {

            // A ceiling prevents a vertical escape. Keep the same shoulder against the wall

            // until the boss clears its edge; changing sides each tick traps it in a doorway.

            Vec3 tangent = new Vec3(-heading.z,0,heading.x);

            if (skirtWall == 0) skirtWall = sequence % 2 == 0 ? 1 : -1;

            if (!level.noCollision(this,getBoundingBox().expandTowards(tangent.scale(skirtWall)))) skirtWall = -skirtWall;

            course = tangent.scale(skirtWall * .42);

            lift = Math.min(0, lift);

        } else skirtWall = 0;

        Vec3 fromHome = position().subtract(Vec3.atBottomCenterOf(home)).multiply(1,0,1);

        if (fromHome.lengthSqr() > (HOME_RANGE-2)*(HOME_RANGE-2) && course.dot(fromHome)>0)

            course = course.subtract(fromHome.scale(course.dot(fromHome)/fromHome.lengthSqr()));

        setDeltaMovement(getDeltaMovement().lerp(new Vec3(course.x, lift*2, course.z), .55));

        needsSync = true;

    }



    @Override protected void playStepSound(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {

        // The colossus emits weight-bearing impacts on the server; the archon hovers during combat.

    }



    private boolean blinkNear(ServerLevel world, ServerPlayer target) {

        // Search around the target for room for the entire boss and a solid landing.

        double angle = Math.toRadians(target.getYRot()) + Math.PI / 2;

        for (int direction = 0; direction < 8; direction++) {

            double turn = angle + direction * Math.PI / 4;

            var base = BlockPos.containing(target.getX() + 4 * Math.cos(turn), target.getY(), target.getZ() + 4 * Math.sin(turn));

            if (!world.hasChunkAt(base) || !world.getWorldBorder().isWithinBounds(base)) continue;

            for (int y = 2; y >= -5; y--) {

                var feet = base.above(y);

                if (!world.getBlockState(feet.below()).isFaceSturdy(world, feet.below(), net.minecraft.core.Direction.UP)) continue;

                var dest = Vec3.atBottomCenterOf(feet);

                var box = getBoundingBox().move(dest.subtract(position()));

                if (dest.distanceToSqr(Vec3.atBottomCenterOf(home)) > HOME_RANGE * HOME_RANGE ||

                        !world.noCollision(this, box) || world.containsAnyLiquid(box)) continue;

                world.sendParticles(ParticleTypes.REVERSE_PORTAL, getX(), getY()+1.5, getZ(), 26, .6, 1, .6, .1);

                getNavigation().stop();

                teleportTo(dest.x, dest.y, dest.z);

                setDeltaMovement(Vec3.ZERO);

                lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, target.getEyePosition());

                world.sendParticles(ParticleTypes.PORTAL, dest.x, dest.y+1.5, dest.z, 30, .6, 1, .6, .1);

                recovery = 6;

                return true;

            }

        }

        blinkTicks = 190;

        return false;

    }



    private int phaseForHealth() {

        float maximum = getMaxHealth(), health = getHealth();

        return health <= maximum * .16f ? 3 : health <= maximum * .5f ? 2 : 1;

    }



    int encounterTier() { return isArchon() ? 3 : 2; }



    boolean diagnosticsActive() {

        return isAlive() && !isNoAi() && level().getDifficulty() != net.minecraft.world.Difficulty.PEACEFUL;

    }



    boolean combatParticipant(ServerPlayer player) { return eligible(player); }



    boolean diagnosticsInArena(ServerPlayer player) {

        if (!player.isAlive() || player.level() != level()) return false;

        var center = home == null ? position() : Vec3.atBottomCenterOf(home);

        var difference = player.position().subtract(center);

        return difference.horizontalDistanceSqr() <= HOME_RANGE * HOME_RANGE && Math.abs(difference.y) <= 18;

    }



    void diagnosePhase(ServerLevel level, int phase) {

        if (home == null) configure(blockPosition());

        if (phaseForHealth() != phase) {

            float threshold = phase == 1 ? 1f : phase == 2 ? .5f : .16f;

            setHealth(getMaxHealth() * threshold);

        }

        entityData.set(PHASE, phase);

        rally(level);

    }



    void diagnoseAttack(ServerLevel level, EncounterAttack move, ServerPlayer target) {

        if (home == null) configure(blockPosition());

        refreshTargets(level);

        if (eligible(target)) setTarget(target);

        begin(level, move, target, java.util.stream.Stream.concat(java.util.stream.Stream.of(target), nearby.stream())

                .distinct().limit(8).map(ServerPlayer::position).toList());

    }



    private void rally(ServerLevel level) {

        sequence = 0;

        action(RALLY);

        getNavigation().stop();

        setDeltaMovement(getDeltaMovement().multiply(.15,.25,.15));

        level.playSound(null, blockPosition(), ActorSounds.RALLY.get(),

                SoundSource.HOSTILE, 1.05f, isArchon() ? 1.12f : .88f);

    }



    private boolean eligible(net.minecraft.world.entity.LivingEntity entity) {

        return entity instanceof ServerPlayer player && !player.isCreative() && !player.isSpectator()

                && (home == null ? player.isAlive() && player.level() == level() : diagnosticsInArena(player));

    }



    private void refreshTargets(ServerLevel level) {

        Vec3 center = Vec3.atBottomCenterOf(home);

        nearby = level.getEntitiesOfClass(ServerPlayer.class, new AABB(center, center).inflate(HOME_RANGE, 18, HOME_RANGE), this::eligible)

                .stream().sorted(Comparator.comparingDouble(this::distanceToSqr)).toList();

        if (nearby.isEmpty()) setTarget(null);

        else if (!eligible(getTarget()) || actionId() == 0 && recovery == 0) {

            setTarget(nearby.stream().filter(player -> !player.getUUID().equals(lastFocus)).findFirst().orElse(nearby.getFirst()));

        }

    }



    private void begin(ServerLevel level, EncounterAttack move, ServerPlayer target) {

        var focusMarks = nearby.stream().limit(8).map(ServerPlayer::position).toList();

        begin(level, move, target, focusMarks.isEmpty() ? List.of(target.position()) : focusMarks);

    }



    private void begin(ServerLevel level, EncounterAttack move, ServerPlayer target, List<Vec3> focusMarks) {

        sequence++;

        lastFocus = target.getUUID();

        combatOrigin = position();

        aim = target.position();

        forward = aim.subtract(combatOrigin).multiply(1, 0, 1).normalize();

        if (forward.lengthSqr() < .1) forward = new Vec3(0, 0, 1);

        marks = focusMarks;

        getNavigation().stop();

        action(move.id());

        level.playSound(null, blockPosition(), move.pattern() == Pattern.DASH || move.pattern() == Pattern.IMPACT

                        ? ActorSounds.SWEEP.get() : ActorSounds.CAST.get(),

                SoundSource.HOSTILE, .82f, (isArchon() ? 1.20f : .84f) + move.phase() * .025f);

        show(level, move, hazards(move, 0), false);

    }



    private void action(int action) {

        thrustTicks = 0;

        entityData.set(ATTACK, action);

        entityData.set(START, (int) level().getGameTime());

    }



    private void resolve(ServerLevel level) {

        var move = EncounterAttack.byId(actionId());

        int age = actionAge();

        if (move == null || age >= move.duration()) {

            action(0);

            recovery = (isArchon() ? 11 : 13) - phase() * 2;

            return;

        }

        float yaw = (float) Math.toDegrees(Math.atan2(-forward.x, forward.z));

        setYRot(yaw);

        yBodyRot = yaw;

        yHeadRot = yaw;

        int pulse = move.pulse(age);

        if (pulse >= 0) {

            var hazards = hazards(move, pulse);

            show(level, move, hazards, true);

            hit(level, move, hazards);

            if (move.pattern() == Pattern.DASH || move.pattern() == Pattern.IMPACT)

                thrustTicks = move.pattern() == Pattern.DASH ? 7 : 5;

        }

        if (thrustTicks > 0) {

            getNavigation().stop();

            Vec3 course = aim.subtract(position()).multiply(1,0,1);

            double speed = isArchon() ? 1.22 : 1.04;

            Vec3 step = course.normalize().scale(Math.min(Math.max(0, course.length() - 1.65), speed));

            boolean clear = level.noCollision(this,getBoundingBox().expandTowards(step));

            if (!clear || step.lengthSqr() < .01) thrustTicks = 0;

            else {

                setDeltaMovement(step.x, isArchon() ? Math.clamp((aim.y + .9 - getY()) * .32,-.5,.45)

                        : getDeltaMovement().y, step.z);

                needsSync = true;

                thrustTicks--;

            }

        } else if (eligible(getTarget())) {

            if (move.pattern() != Pattern.DASH && move.pattern() != Pattern.IMPACT || age < move.windup() - 4)

                pursue(level, getTarget(), true);

        }

        if (pulse >= 0) return;

        int next = move.nextPulse(age);

        if (next >= 0 && age > 0 && age % 5 == 0) show(level, move, hazards(move, next), false);

    }



    record Hazard(Pattern pattern, Vec3 origin, Vec3 facing, double reach, double width) {

        boolean hits(Vec3 at) {

            Vec3 delta = at.subtract(origin);

            if (Math.abs(delta.y) > (pattern == Pattern.MARKS || pattern == Pattern.WELL || pattern == Pattern.IMPACT ? 4 : 2.6)) return false;

            Vec3 flat = delta.multiply(1, 0, 1);

            double distance = flat.horizontalDistance();

            return switch (pattern) {

                case CONE -> distance <= reach && (distance < 1 || flat.dot(facing) >= distance * width);

                case RING -> distance >= reach - width && distance <= reach;

                case MARKS, WELL, IMPACT -> distance <= width;

                default -> EncounterAttack.withinLane(flat, facing, reach, width);

            };

        }

    }



    List<Hazard> hazards(EncounterAttack move, int pulse) {

        double reach = move.reach(), width = move.width();

        Vec3 side = EncounterAttack.rotate(forward, Math.PI / 2);

        return switch (move.pattern()) {

            case MARKS -> marks.stream().map(mark -> new Hazard(Pattern.MARKS,

                    mark.add(side.scale(pulse == 0 ? 0 : pulse == 1 ? 2 : -2)), forward, 0, width)).toList();

            case IMPACT, WELL -> List.of(new Hazard(move.pattern(), aim, forward, 0, width + pulse * .5));

            case RING -> List.of(new Hazard(Pattern.RING, combatOrigin, forward, reach + pulse * 2.8, width));

            case FORK -> List.of(

                    new Hazard(Pattern.LANE, combatOrigin, forward, reach, width),

                    new Hazard(Pattern.LANE, combatOrigin, EncounterAttack.rotate(forward, .38 + pulse * .08), reach, width),

                    new Hazard(Pattern.LANE, combatOrigin, EncounterAttack.rotate(forward, -.38 - pulse * .08), reach, width));

            case CROSS -> List.of(new Hazard(Pattern.LANE, aim.subtract(forward.scale(reach * .5)), forward, reach, width),

                    new Hazard(Pattern.LANE, aim.subtract(side.scale(reach * .5)), side, reach, width));

            case LANES -> List.of(new Hazard(Pattern.LANE, combatOrigin.add(side.scale(2.9)), forward, reach, width),

                    new Hazard(Pattern.LANE, combatOrigin.subtract(side.scale(2.9)), forward, reach, width));

            case DASH -> List.of(new Hazard(Pattern.LANE, combatOrigin.add(forward.scale(pulse * 3.5)), forward, reach, width));

            case CONE -> List.of(new Hazard(Pattern.CONE, combatOrigin,

                    EncounterAttack.rotate(forward, pulse == 0 ? 0 : pulse == 1 ? .45 : -.45), reach, width));

            case LANE -> List.of(new Hazard(Pattern.LANE, combatOrigin, forward, reach, width));

        };

    }



    private void hit(ServerLevel level, EncounterAttack move, List<Hazard> hazards) {

        level.playSound(null, blockPosition(), isArchon() ? ActorSounds.SWEEP.get() : ActorSounds.IMPACT.get(),

                SoundSource.HOSTILE, .94f, .86f + phase() * .09f);

        for (var player : nearby) {

            if (!eligible(player)) continue;

            for (Hazard hazard : hazards) {

                if (!hazard.hits(player.position()) || !clearPath(level, hazard.origin(), player)) continue;

                if (player.hurtOrSimulate(damageSources().mobAttack(this), move.damage() * (isArchon() ? 3 : 2))) {

                    if (move.pattern() == Pattern.WELL) {

                        var pull = hazard.origin().subtract(player.position()).multiply(1, 0, 1).normalize().scale(.55);

                        player.push(pull.x, .16, pull.z);

                        player.hurtMarked = true;

                    } else if (move.pattern() == Pattern.RING || move.pattern() == Pattern.IMPACT || move.pattern() == Pattern.DASH) {

                        var push = player.position().subtract(hazard.origin()).multiply(1, 0, 1).normalize().scale(.54);

                        player.push(push.x, .23, push.z);

                        player.hurtMarked = true;

                        if (isArchon() && move.pattern() != Pattern.DASH) {

                            player.setTicksFrozen(Math.max(player.getTicksFrozen(), 70 + phase() * 10));

                        }

                    } else if (isArchon() && move.pattern() == Pattern.MARKS) {

                        player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 0), this);

                    } else if (!isArchon() && (move.pattern() == Pattern.FORK || move.pattern() == Pattern.LANES)) {

                        player.igniteForSeconds(2);

                    }

                }

                break;

            }

        }

    }



    private boolean clearPath(ServerLevel level, Vec3 start, Player player) {

        return level.clip(new ClipContext(start.add(0, .85, 0), player.getEyePosition(),

                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;

    }



    private void show(ServerLevel level, EncounterAttack move, List<Hazard> hazards, boolean strike) {

        boolean ice = isArchon() && (move.pattern() == Pattern.RING || move.pattern() == Pattern.IMPACT);

        net.minecraft.core.particles.ParticleOptions particle = ice ? ParticleTypes.SNOWFLAKE : strike ? (isArchon() ? net.minecraft.core.particles.PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F) : ParticleTypes.FLAME)

                : (isArchon() ? ParticleTypes.END_ROD : ParticleTypes.SMALL_FLAME);

        for (Hazard h : hazards) {

            double y = h.origin().y + .18;

            if (h.pattern() == Pattern.CONE || h.pattern() == Pattern.RING || h.pattern() == Pattern.MARKS

                    || h.pattern() == Pattern.WELL || h.pattern() == Pattern.IMPACT) {

                double size = h.pattern() == Pattern.CONE || h.pattern() == Pattern.RING ? h.reach() : h.width();

                double span = h.pattern() == Pattern.CONE ? Math.acos(h.width()) : Math.PI;

                int steps = h.pattern() == Pattern.CONE ? 14 : 20;

                for (int i = 0; i < steps; i++) {

                    Vec3 bearing = EncounterAttack.rotate(h.facing(), -span + 2 * span * i / (steps - 1));

                    Vec3 dot = h.origin().add(bearing.scale(size));

                    level.sendParticles(particle, dot.x, y, dot.z, 1, .04, .04, .04, strike ? .08 : 0);

                }

                if (h.pattern() == Pattern.RING) {

                    for (int i = 0; i < 17; i++) {

                        Vec3 dot = h.origin().add(EncounterAttack.rotate(h.facing(), i * Math.PI * 2 / 17).scale(size - h.width()));

                        level.sendParticles(particle, dot.x, y, dot.z, 1, .04, .04, .04, strike ? .08 : 0);

                    }

                }

            } else {

                Vec3 side = EncounterAttack.rotate(h.facing(), Math.PI / 2).scale(h.width());

                for (int i = 0; i <= 9; i++) {

                    Vec3 dot = h.origin().add(h.facing().scale(h.reach() * i / 9));

                    level.sendParticles(particle, dot.x + side.x, y, dot.z + side.z, 1, 0, .04, 0, strike ? .08 : 0);

                    level.sendParticles(particle, dot.x - side.x, y, dot.z - side.z, 1, 0, .04, 0, strike ? .08 : 0);

                }

            }

        }

    }



    @Override protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean credited) {

        super.dropCustomDeathLoot(level, source, credited);

        if (getPersistentData().getBooleanOr("CityRuneVictory", false)) com.mdk.cosmetic.platform.EntityDrops.spawn(this, new net.minecraft.world.item.ItemStack(com.mdk.cosmetic.RunicProgression.rune(isArchon() ? 3 : 2),5));

        if (!credited) return;

        if (isArchon()) {

            com.mdk.cosmetic.platform.EntityDrops.spawn(this, MDKCosmetic.PURIFIED_COLLECTOR_COIN.get());

        } else {

            com.mdk.cosmetic.platform.EntityDrops.spawn(this, MDKCosmetic.CHARGED_POWER_ESSENCE.get());

            if (random.nextFloat() < .02f) com.mdk.cosmetic.platform.EntityDrops.spawn(this, MDKCosmetic.COLLECTOR_PICKAXE.get());

        }

    }



    @Override public void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag nbt = new CompoundTag();


        super.addAdditionalSaveData(output);

        nbt.putBoolean("CityStats40",true);

        if (home != null) nbt.putLong("EncounterHome", home.asLong());

    
        com.mdk.cosmetic.platform.LegacyValues.write(output, nbt);
    }



    @Override public void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag nbt = com.mdk.cosmetic.platform.LegacyValues.read(input);


        super.readAdditionalSaveData(input);

        if(!nbt.getBooleanOr("CityStats40", false)) {

            int old=isArchon()?340:280;

            var hp=getAttribute(Attributes.MAX_HEALTH);

            if(hp.getBaseValue()==old) {

                hp.setBaseValue(isArchon()?7000:2000);

                setHealth(getMaxHealth()*Math.clamp(nbt.getFloatOr("Health", 0F)/old,0f,1f));

            }

            getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(isArchon()?.60:.33);

            getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(isArchon()?42:24);

        }

        if (nbt.contains("EncounterHome")) configure(BlockPos.of(nbt.getLongOr("EncounterHome", 0L)));

        entityData.set(PHASE, phaseForHealth());

    }

}



