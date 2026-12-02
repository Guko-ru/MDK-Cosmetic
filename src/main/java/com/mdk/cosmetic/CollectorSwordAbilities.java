package com.mdk.cosmetic;

import com.mdk.cosmetic.platform.Events.LivingDamageEvent;
import com.mdk.cosmetic.platform.Events.PlayerTickEvent;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;




public final class CollectorSwordAbilities {

    public static final int[] COOLDOWNS = {0, 200, 1200, 1200};

    private static final net.minecraft.resources.ResourceKey<net.minecraft.world.damagesource.DamageType> LIGHTNING =

            net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DAMAGE_TYPE,

                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID, "sword_lightning"));

    private record Storm(ServerLevel level, Vec3 center, long start, int rank, ItemStack weapon) {}

    private static final Map<UUID, Storm> STORMS = new HashMap<>();

    private CollectorSwordAbilities() {}



    public static boolean canHit(ServerPlayer owner, LivingEntity victim) {

        return victim != owner && victim.isAlive() && !victim.isSpectator() && !owner.isAlliedTo(victim)

                && !(victim instanceof CollectorEchoEntity)

                && !(victim instanceof net.minecraft.world.entity.TamableAnimal pet && pet.isOwnedBy(owner))

                && (!(victim instanceof net.minecraft.world.entity.player.Player player) || owner.canHarmPlayer(player));

    }



    public static int remaining(ServerPlayer player, int ability) {

        return (int) Math.clamp(com.mdk.cosmetic.platform.PersistentData.of(player).getLongOr("MDKSwordCooldown" + ability,0L)

                - player.level().getServer().overworld().getGameTime(), 0, COOLDOWNS[ability]);

    }



    private static void cooldown(ServerPlayer player, int ability) {

        com.mdk.cosmetic.platform.PersistentData.of(player).putLong("MDKSwordCooldown" + ability,

                player.level().getServer().overworld().getGameTime() + COOLDOWNS[ability]);

        CollectorStyleNetwork.sync(player);

    }



    public static void onMeleeHit(LivingDamageEvent.Post event) {

        if (event.getNewDamage() <= 0 || !event.getSource().is(DamageTypes.PLAYER_ATTACK)

                || !(event.getSource().getDirectEntity() instanceof ServerPlayer player)) return;

        var sword = player.getMainHandItem();

        int rank = PedestalSkills.level(sword, PedestalSkills.Skill.ECHO);

        if (rank == 0 || remaining(player, 1) != 0 || !canHit(player, event.getEntity())) return;

        var victim = event.getEntity();

        int count = SwordSkillValues.echoCount(rank);

        boolean spawned = false;

        for (int i = 0; i < count; i++) {

            var clone = MDKCosmetic.COLLECTOR_ECHO.get().create(player.level(), net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);

            if (clone == null) continue;

            var target = i == 0 ? victim : player.level().getEntitiesOfClass(LivingEntity.class,

                    victim.getBoundingBox().inflate(5), e -> e != victim && e instanceof Enemy && canHit(player, e)

                            && player.hasLineOfSight(e)).stream().min(Comparator.comparingDouble(victim::distanceToSqr)).orElse(victim);

            clone.bind(player, target, sword, rank, i);

            var side = Vec3.directionFromRotation(0, player.getYRot() + (i == 0 ? 90 : -90)).scale(.95);

            var position = player.position().add(side);

            clone.snapTo(position.x, position.y, position.z, player.getYRot(), 0);

            if (!player.level().noCollision(clone)) clone.snapTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0);

            spawned |= player.level().addFreshEntity(clone);

        }

        if (spawned) cooldown(player, 1);

    }



    private static int rank(ServerPlayer player, int ability, InteractionHand hand) {

        return switch (ability) {

            case 2 -> PedestalSkills.level(player.getItemInHand(hand), PedestalSkills.Skill.PUSH);

            case 3 -> PedestalSkills.level(player.getItemInHand(hand), PedestalSkills.Skill.STORM);

            default -> 0;

        };

    }



    public static void activate(ServerPlayer player, int ability) {

        var hand = rank(player, ability, InteractionHand.MAIN_HAND) > 0 ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;

        activate(player, ability, hand);

    }



    public static void activate(ServerPlayer player, int ability, InteractionHand hand) {

        int rank = rank(player, ability, hand);

        if (rank == 0 || player.isSpectator() || !player.isAlive()) return;

        if (remaining(player, ability) > 0) {

            player.displayClientMessage(Component.translatable("screen.mdkcosmetic.style.cooldown",

                    (remaining(player, ability) + 19) / 20), true);

            return;

        }

        if (ability == 2) CollectorSwordWave.start(player, rank);

        else {

            Vec3 eye = player.getEyePosition();

            var hit = player.level().clip(new ClipContext(eye, eye.add(player.getLookAngle().scale(40)),

                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));

            Vec3 center = hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS

                    ? player.position().add(Vec3.directionFromRotation(0, player.getYRot()).scale(18)) : hit.getLocation();

            STORMS.put(player.getUUID(), new Storm(player.level(), center, player.level().getGameTime() + 8, rank, player.getItemInHand(hand)));

            player.level().playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.LIGHTNING_BOLT_THUNDER,

                    net.minecraft.sounds.SoundSource.PLAYERS, .65F, 1.2F);

        }

        cooldown(player, ability);

    }



    public static void tick(PlayerTickEvent.Post event) {

        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        var storm = STORMS.get(player.getUUID());

        if (storm == null) return;

        var level = storm.level();

        long age = level.getGameTime() - storm.start();

        int duration = SwordSkillValues.stormTicks(storm.rank());

        if (level != player.level() || age >= duration || !player.isAlive()) {

            STORMS.remove(player.getUUID());

            return;

        }

        var center = storm.center();

        double radius = SwordSkillValues.stormWidth(storm.rank()) / 2;

        if (age < 0) {

            if (age % 2 == 0) level.sendParticles(ParticleTypes.ELECTRIC_SPARK, center.x, center.y+.15, center.z,

                    12, radius*.6, .08, radius*.6, .02);

            return;

        }

        if (age % 3 == 0) {

            for (int y = 0; y <= 18; y += 2) {

                level.sendParticles(y % 6 == 0 ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.END_ROD,

                        center.x, center.y + y, center.z, 5, radius*.4, .4, radius*.4, .03);

            }

        }

        if (age % 10 == 0) {

            var box = new AABB(center.x-radius, center.y-1, center.z-radius, center.x+radius, center.y+18, center.z+radius);

            var source = new net.minecraft.world.damagesource.DamageSource(

                    level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE)

                            .getOrThrow(LIGHTNING), player);

            float pulse = (float)SwordSkillValues.stormDamage(storm.rank()) / ((duration+9)/10);

            for (var victim : level.getEntitiesOfClass(LivingEntity.class, box, target -> canHit(player, target))) {

                if (victim.hurtOrSimulate(source, pulse) && !victim.isAlive()) creditKill(player, storm.weapon());

            }

        }

    }



    static void creditKill(ServerPlayer player, ItemStack weapon) {

        if (weapon == player.getMainHandItem() || weapon == player.getOffhandItem())

            CollectorSwordProgress.recordKill(player, weapon);

    }



    public static void logout(com.mdk.cosmetic.platform.Events.PlayerEvent.PlayerLoggedOutEvent event) {

        STORMS.remove(event.getEntity().getUUID());

        CollectorSwordWave.clear(event.getEntity().getUUID());

    }

}

