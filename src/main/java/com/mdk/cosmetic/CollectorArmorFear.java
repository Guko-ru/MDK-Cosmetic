package com.mdk.cosmetic;



import net.minecraft.server.level.ServerLevel;

import net.minecraft.server.level.ServerPlayer;

import net.minecraft.world.entity.EquipmentSlot;

import net.minecraft.world.entity.Mob;

import net.minecraft.world.entity.PathfinderMob;

import net.minecraft.world.entity.TamableAnimal;

import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;

import net.minecraft.world.entity.ai.goal.Goal;

import net.minecraft.world.entity.monster.Enemy;

import net.minecraft.world.entity.npc.AbstractVillager;

import net.minecraft.world.entity.player.Player;

import com.mdk.cosmetic.platform.Events.EntityJoinLevelEvent;

import com.mdk.cosmetic.platform.Events.LivingChangeTargetEvent;

import com.mdk.cosmetic.platform.Events.LivingDamageEvent;

import com.mdk.cosmetic.platform.Events.EntityTickEvent;



public final class CollectorArmorFear {

    static final String TAUNT_CD = "MDKTauntCooldown", FEAR_CD = "MDKFearCooldown";

    private static final String TAUNT = "MDKTaunted", FEAR = "MDKFrightened", ACTIVE = "MDKTauntUntil";

    private CollectorArmorFear() {}



    public static boolean fullSet(Player player) {

        return player.isAlive() && !player.isSpectator() && CollectorArmorTiers.fullSet(player)

                && CollectorArmorFuel.powered(player,EquipmentSlot.HEAD) && CollectorArmorFuel.powered(player,EquipmentSlot.CHEST)

                && CollectorArmorFuel.powered(player,EquipmentSlot.LEGS) && CollectorArmorFuel.powered(player,EquipmentSlot.FEET);

    }



    private static boolean eligible(Mob mob, Player caster) {

        return mob.isAlive() && mob.canAttack(caster) && !mob.isAlliedTo(caster)

                && !(mob instanceof TamableAnimal || mob instanceof AbstractVillager || exempt(mob));

    }



    private static boolean exempt(Mob mob) {

        return mob instanceof net.minecraft.world.entity.boss.wither.WitherBoss

                || mob instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon

                || mob instanceof net.minecraft.world.entity.monster.warden.Warden

                || mob instanceof net.minecraft.world.entity.monster.ElderGuardian

                || mob instanceof net.minecraft.world.entity.monster.Evoker

                || mob instanceof CollectorSoulEntity || mob instanceof CollectorHeartEntity

                || mob instanceof UnoEntity || mob instanceof com.mdk.cosmetic.city.CityHumanoid

                || mob instanceof com.mdk.cosmetic.progression.EncounterBoss

                || mob instanceof com.mdk.cosmetic.progression.AshSoldier

                || mob instanceof com.mdk.cosmetic.endcity.ArchonCitizen;

    }



    private static int scaled(int rank, int min, int max) {

        return min + Math.round((max-min) * (Math.clamp(rank, 1, 100)-1) / 99f);

    }

    public static int fearRadius(int rank) { return scaled(rank, 3, 10); }

    public static int fearTicks(int rank) { return scaled(rank, 20, 100); }

    public static int tauntRadius(int rank) { return scaled(rank, 5, 16); }

    public static int tauntTicks(int rank) { return scaled(rank, 40, 160); }

    public static int remaining(ServerPlayer player) {

        return (int)Math.max(0L, com.mdk.cosmetic.platform.PersistentData.of(player).getLongOr(TAUNT_CD, 0L) - player.level().getGameTime());

    }



    static void migrate(ServerPlayer player) {

        var old = CollectorEquipmentData.tag(player);

        for(int tier=3;tier<=4;tier++) {

            String prefix="T"+tier;

            if ((old.getBooleanOr(prefix+"Rays", false) || old.getBooleanOr(prefix+"RayPlayers", false))

                    && !old.getBooleanOr(prefix+"RaysMigrated", false) && CollectorArmorTiers.tier(player,EquipmentSlot.HEAD)==tier) {

                var helmet=player.getItemBySlot(EquipmentSlot.HEAD);

                if(PedestalSkills.level(helmet,PedestalSkills.Skill.ARMOR_LIGHTNING)==0)

                    PedestalSkills.setLevel(helmet,PedestalSkills.Skill.ARMOR_LIGHTNING,1);

                old.putBoolean(prefix+"RaysMigrated",true);old.remove(prefix+"Rays");

            }

        }

        if (old.getBooleanOr("T4Inferno",false) && CollectorArmorTiers.tier(player,EquipmentSlot.CHEST)==4) {

            var chest=player.getItemBySlot(EquipmentSlot.CHEST);

            if(PedestalSkills.level(chest,PedestalSkills.Skill.INFERNO)==0)PedestalSkills.setLevel(chest,PedestalSkills.Skill.INFERNO,1);

            old.remove("T4Inferno");

        }

        for (String key : new String[]{"FearMode", "T4FearMode"}) {

            if (!old.contains(key)) continue;

            int mode = old.getIntOr(key, 0);

            if (mode != 1 && mode != 2) continue;

            var slot = mode == 1 ? EquipmentSlot.HEAD : EquipmentSlot.CHEST;

            var skill = mode == 1 ? PedestalSkills.Skill.FEAR : PedestalSkills.Skill.TAUNT;

            int tier = CollectorArmorTiers.tier(player, slot);

            if (tier < 2 || (tier == 4) != key.equals("T4FearMode")) continue;

            var stack = player.getItemBySlot(slot);

            if (PedestalSkills.level(stack, skill) == 0) PedestalSkills.setLevel(stack, skill, 1);

            old.remove(key);

        }

    }



    public static void onHurt(LivingDamageEvent.Post event) {

        if (event.getNewDamage() <= 0 || !(event.getEntity() instanceof ServerPlayer player) || !player.isAlive()

                || !(event.getSource().getEntity() instanceof Mob attacker) || !eligible(attacker, player)) return;

        long now = player.level().getGameTime();

        var data = com.mdk.cosmetic.platform.PersistentData.of(player);

        if (data.getLongOr(FEAR_CD, 0L) > now || data.getLongOr(ACTIVE, 0L) > now) return;

        int rank = PedestalSkills.level(player.getItemBySlot(EquipmentSlot.HEAD), PedestalSkills.Skill.FEAR);

        if (rank == 0) return;

        int radius = fearRadius(rank);

        var targets = player.serverLevel().getEntitiesOfClass(PathfinderMob.class, player.getBoundingBox().inflate(radius),

                m -> m instanceof Enemy && eligible(m, player) && player.distanceToSqr(m) <= radius*radius

                        && com.mdk.cosmetic.platform.PersistentData.of(m).getLongOr(TAUNT+"Until", 0L) <= now);

        if (targets.isEmpty()) return;

        for (Mob target : targets) {

            mark(target, player, FEAR, now + fearTicks(rank));

            if (target.getTarget() == player) target.setTarget(null);

        }

        data.putLong(FEAR_CD, now + 200);

        particles(player, net.minecraft.core.particles.ParticleTypes.SMOKE);

    }



    public static void taunt(ServerPlayer player) {

        int rank = PedestalSkills.level(player.getItemBySlot(EquipmentSlot.CHEST), PedestalSkills.Skill.TAUNT);

        if (rank == 0 || !player.isAlive() || player.isSpectator() || remaining(player) > 0) return;

        long now = player.level().getGameTime(), until = now + tauntTicks(rank);

        int radius = tauntRadius(rank);

        com.mdk.cosmetic.platform.PersistentData.of(player).putLong(TAUNT_CD, now + 400);

        com.mdk.cosmetic.platform.PersistentData.of(player).putLong(ACTIVE, until);

        for (Mob mob : player.serverLevel().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(radius),

                m -> eligible(m,player) && player.distanceToSqr(m) <= radius * radius)) {

            clear(mob, FEAR);

            mark(mob, player, TAUNT, until);

            mob.setTarget(player);

        }

        particles(player, net.minecraft.core.particles.ParticleTypes.ANGRY_VILLAGER);

        CollectorStyleNetwork.sync(player);

    }



    private static void particles(ServerPlayer player, net.minecraft.core.particles.SimpleParticleType type) {

        player.serverLevel().sendParticles(type, player.getX(), player.getEyeY(), player.getZ(), 12, .55,.32,.55, .02);

    }

    private static void mark(Mob mob, Player player, String tag, long until) {

        var data = com.mdk.cosmetic.platform.PersistentData.of(mob);

        data.store(tag,net.minecraft.core.UUIDUtil.CODEC,player.getUUID());

        data.putLong(tag+"Until",until);

    }

    private static void clear(Mob mob, String tag) {

        var data = com.mdk.cosmetic.platform.PersistentData.of(mob);

        data.remove(tag);

        data.remove(tag+"Until");

    }

    private static boolean marked(Mob mob, Player player, String tag) {

        var data = com.mdk.cosmetic.platform.PersistentData.of(mob);

        return data.getLongOr(tag+"Until", 0L) > mob.level().getGameTime() && data.read(tag,net.minecraft.core.UUIDUtil.CODEC).isPresent()

                && player.isAlive() && !player.isSpectator() && data.read(tag,net.minecraft.core.UUIDUtil.CODEC).orElseThrow().equals(player.getUUID());

    }



    private static final class CollectorAvoidGoal extends AvoidEntityGoal<Player> {

        CollectorAvoidGoal(PathfinderMob mob) {

            super(mob,Player.class,16.0F,1.25D,1.65D, entity -> entity instanceof Player player && marked(mob, player, FEAR));

        }

        @Override public boolean canUse() { return com.mdk.cosmetic.platform.PersistentData.of(mob).read(FEAR,net.minecraft.core.UUIDUtil.CODEC).isPresent() && super.canUse(); }

        @Override public boolean canContinueToUse() { return toAvoid != null && marked(mob,toAvoid,FEAR) && super.canContinueToUse(); }

    }

    private static final class CollectorProvokedGoal extends Goal {

        private final PathfinderMob mob;

        private int cooldown;

        CollectorProvokedGoal(PathfinderMob mob) {

            this.mob = mob;

            setFlags(java.util.EnumSet.of(Flag.MOVE, Flag.LOOK));

        }

        @Override public boolean canUse() { return mob.getTarget() instanceof Player p && marked(mob,p,TAUNT); }

        @Override public void tick() {

            if (!(mob.getTarget() instanceof Player player)) return;

            mob.getLookControl().setLookAt(player,30,30);

            mob.getNavigation().moveTo(player,1.2D);

            if (cooldown > 0) cooldown--;

            if (cooldown == 0 && mob.distanceToSqr(player) < 4.0) {

                player.hurtOrSimulate(mob.damageSources().mobAttack(mob),2.0F);

                cooldown = 25;

            }

        }

        @Override public void stop() { mob.getNavigation().stop(); }

    }



    public static void onMobJoin(EntityJoinLevelEvent event) {

        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof PathfinderMob mob) || exempt(mob)) return;

        if (mob instanceof Enemy) {

            if (mob.goalSelector.getAvailableGoals().stream().noneMatch(g -> g.getGoal() instanceof CollectorAvoidGoal))

                mob.goalSelector.addGoal(1, new CollectorAvoidGoal(mob));

        } else if (!(mob instanceof TamableAnimal || mob instanceof AbstractVillager)

                && mob.goalSelector.getAvailableGoals().stream().noneMatch(g -> g.getGoal() instanceof CollectorProvokedGoal)) {

            mob.goalSelector.addGoal(3, new CollectorProvokedGoal(mob));

        }

    }

    public static void onTargetChange(LivingChangeTargetEvent event) {

        if (!(event.getEntity() instanceof Mob mob) || !(mob.level() instanceof ServerLevel level)) return;

        var data=com.mdk.cosmetic.platform.PersistentData.of(mob);

        if (data.read(TAUNT,net.minecraft.core.UUIDUtil.CODEC).isPresent() && data.getLongOr(TAUNT+"Until", 0L) > level.getGameTime()) {

            var caster=level.getPlayerByUUID(data.read(TAUNT,net.minecraft.core.UUIDUtil.CODEC).orElseThrow());

            if (caster!=null && eligible(mob,caster) && PedestalSkills.level(caster.getItemBySlot(EquipmentSlot.CHEST),PedestalSkills.Skill.TAUNT)>0) {

                event.setNewAboutToBeSetTarget(caster);

                return;

            }

        }

        if (event.getNewAboutToBeSetTarget() instanceof Player p && marked(mob,p,FEAR)) event.setCanceled(true);

    }

    public static void onMobTick(EntityTickEvent.Post event) {

        if (!(event.getEntity() instanceof Mob mob) || mob.tickCount % 5 != 0 || !(mob.level() instanceof ServerLevel server)) return;

        var data = com.mdk.cosmetic.platform.PersistentData.of(mob);

        if (data.read(FEAR,net.minecraft.core.UUIDUtil.CODEC).isPresent() && data.getLongOr(FEAR+"Until", 0L) <= server.getGameTime()) clear(mob,FEAR);

        if (!data.read(TAUNT,net.minecraft.core.UUIDUtil.CODEC).isPresent()) return;

        var owner = server.getPlayerByUUID(data.read(TAUNT,net.minecraft.core.UUIDUtil.CODEC).orElseThrow());

        if (owner != null && marked(mob,owner,TAUNT) && eligible(mob,owner)

                && PedestalSkills.level(owner.getItemBySlot(EquipmentSlot.CHEST), PedestalSkills.Skill.TAUNT) > 0) {

            if (mob.getTarget() != owner) mob.setTarget(owner);

        } else {

            clear(mob,TAUNT);

            if (owner != null && mob.getTarget() == owner) mob.setTarget(null);

        }

    }

}

