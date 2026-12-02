package com.mdk.cosmetic.combat;



import com.mdk.cosmetic.SwordSkillValues;

import java.util.ArrayList;

import java.util.Comparator;

import java.util.List;

import java.util.HashSet;

import java.util.Map;

import java.util.Set;

import java.util.UUID;

import java.util.WeakHashMap;

import net.minecraft.server.level.ServerLevel;

import net.minecraft.world.InteractionHand;

import net.minecraft.world.item.ItemStack;

import com.mdk.cosmetic.platform.Events.PlayerTickEvent;

import net.minecraft.server.level.ServerPlayer;

import net.minecraft.world.damagesource.DamageTypes;

import net.minecraft.world.entity.LivingEntity;

import net.minecraft.world.entity.ai.attributes.Attributes;

import net.minecraft.world.entity.player.Player;

import net.minecraft.world.item.enchantment.EnchantmentHelper;

import net.minecraft.world.level.ClipContext;

import net.minecraft.world.phys.AABB;

import net.minecraft.world.phys.HitResult;

import net.minecraft.world.phys.Vec3;

import com.mdk.cosmetic.platform.CommonHooks;

import com.mdk.cosmetic.platform.Events.LivingIncomingDamageEvent;

import com.mdk.cosmetic.platform.Events.SweepAttackEvent;



/** One weapon swing: one ordinary primary attack, plus separately protected sweep victims. */

final class DualFinishers {

    static final double RADIUS = 3;

    private static final float BONUS = 2;

    private static final double HALF_WIDTH = .63, HALF_HEIGHT = 1.45;

    private record Hit(ServerPlayer attacker, LivingEntity target) {}

    private static final ThreadLocal<Hit> PRIMARY = new ThreadLocal<>();

    private DualFinishers() {}



    static void disableVanillaSweep(SweepAttackEvent event) {

        var hit = PRIMARY.get();

        if (hit != null && event.getEntity() == hit.attacker && event.getTarget() == hit.target)

            event.setSweeping(false);

    }



    static void addFinisherDamage(LivingIncomingDamageEvent event) {

        var hit = PRIMARY.get();

        if (hit != null && event.getAmount() > 0 && hit.target == event.getEntity() && hit.attacker == event.getSource().getDirectEntity()

                && event.getSource().is(DamageTypes.PLAYER_ATTACK))

            event.setAmount(event.getAmount() + BONUS);

    }



    private record Geometry(Vec3 eye, Vec3 forward, Vec3 right, Vec3 up, Vec3 center, double reach, double radius, boolean circle) {

        static Geometry capture(ServerPlayer p, double radius, DualCombat.SlashFlight flight) {

            var forward = flight==null ? p.getLookAngle() : flight.forward();

            var right = Vec3.directionFromRotation(0,(flight==null ? p.getYRot() : flight.yaw())+90);

            return new Geometry(flight==null ? p.getEyePosition() : flight.eye(),forward,right,right.cross(forward).normalize(),

                    p.position().add(0,p.getBbHeight()*.55,0), flight==null ? 0 : flight.length(),radius,flight==null);

        }

    }



    private record Volley(ServerLevel level, Geometry shape, InteractionHand hand, ItemStack source, ItemStack snapshot,

                          float strength, float base, Set<UUID> hit, long start, int waves) {}

    private static final Map<ServerPlayer,List<Volley>> PENDING = new WeakHashMap<>();



    static void strike(ServerPlayer player, LivingEntity direct, DualCombat.Move move, InteractionHand hand,

                       double radius,int waves,DualCombat.SlashFlight flight) {

        var shape = Geometry.capture(player,radius,flight);

        var nearby = targets(player,shape,0,Math.min(shape.reach,SwordSkillValues.SLASH_SPEED));

        nearby.remove(direct);

        var source = player.getMainHandItem();

        var volley = new Volley(player.level(),shape,hand,source,source.copy(),player.getAttackStrengthScale(.5f),

                (float)player.getAttributeValue(Attributes.ATTACK_DAMAGE),new HashSet<>(),player.level().getGameTime(),waves);

        LivingEntity primary = direct != null ? direct : nearby.isEmpty() ? null : nearby.removeFirst();

        if (primary != null) {

            volley.hit.add(primary.getUUID());

            var previous = PRIMARY.get();

            try {

                PRIMARY.set(new Hit(player,primary));

                DualCombat.strike(player,primary,direct == null ? DualCombat.Move.CUT : move);

            } finally {

                if (previous == null) PRIMARY.remove(); else PRIMARY.set(previous);

            }

            sweep(player,volley,nearby);

        } else player.resetAttackStrengthTicker();

        if (waves>1 || shape.reach>SwordSkillValues.SLASH_SPEED)

            PENDING.computeIfAbsent(player,ignored->new ArrayList<>()).add(volley);

    }



    static void clear(Player player) { PENDING.remove(player); }



    static void tickWaves(PlayerTickEvent.Post event) {

        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        var volleys=PENDING.get(player);

        if(volleys==null)return;

        for(int i=volleys.size()-1;i>=0;i--) if(finished(player,volleys.get(i))) volleys.remove(i);

        if(volleys.isEmpty())PENDING.remove(player);

    }



    private static boolean finished(ServerPlayer player,Volley volley) {

        long age = player.level().getGameTime()-volley.start;

        int travelTicks=volley.shape.circle ? 1 : Math.max(1,(int)Math.ceil(volley.shape.reach/SwordSkillValues.SLASH_SPEED));

        int end=travelTicks+volley.waves-1;

        if (volley.level != player.level() || !player.isAlive() || !DualCombat.equipped(player)

                || player.getItemInHand(volley.hand)!=volley.source || age>=end) return true;

        if (age<1) return false;

        // Consecutive fronts overlap in adjacent slices. Query their union once per server tick.

        double back=Math.max(0,age-volley.waves+1)*SwordSkillValues.SLASH_SPEED;

        double front=Math.min(volley.shape.reach,(age+1)*SwordSkillValues.SLASH_SPEED);

        var victims = targets(player,volley.shape,back,front);

        if (volley.hand == InteractionHand.OFF_HAND)

            DualCombat.withSecondaryWeapon(player,() -> sweep(player,volley,victims));

        else sweep(player,volley,victims);

        return age==end-1;

    }



    private static void sweep(ServerPlayer player, Volley volley, List<LivingEntity> victims) {

        var source = player.damageSources().playerAttack(player);

        for (var victim : victims) {

            boolean first = volley.hit.isEmpty();

            if (!eligible(player,victim) || !volley.hit.add(victim.getUUID()) || !CommonHooks.onPlayerAttackTarget(player,victim)) continue;

            float enchanted = EnchantmentHelper.modifyDamage(player.level(),volley.snapshot,victim,source,volley.base)-volley.base;

            boolean hit = victim.hurtOrSimulate(source,volley.base*(.2f+.8f*volley.strength*volley.strength)+enchanted*volley.strength+BONUS);

            // A late arrival may be the first victim of an otherwise empty swing. Charge the weapon once.

            if (first && hit && !player.hasInfiniteMaterials() && volley.source.hurtEnemy(victim,player))

                volley.source.postHurtEnemy(victim,player);

        }

    }



    static boolean eligible(ServerPlayer p, LivingEntity victim) {

        return com.mdk.cosmetic.CollectorSwordAbilities.canHit(p,victim) && victim.isPickable()

                && p.level().getWorldBorder().isWithinBounds(victim.blockPosition());

    }



    private static List<LivingEntity> targets(ServerPlayer p,Geometry shape,double back,double front) {

        var eye=shape.eye; var right=shape.right; var forward=shape.forward; var up=shape.up; var center=shape.center;

        boolean circle=shape.circle;

        double radius=shape.radius, halfWidth=HALF_WIDTH*radius/RADIUS;

        var box = circle ? new AABB(center,center).inflate(radius)

                : new AABB(eye.add(forward.scale(back)),eye.add(forward.scale(front))).inflate(HALF_HEIGHT + halfWidth);

        var list = new ArrayList<>(p.level().getEntitiesOfClass(LivingEntity.class, box, e -> eligible(p,e)));

        list.removeIf(e -> {

            var bounds=e.getBoundingBox();

            if (circle) {

                if (bounds.distanceToSqr(center)>radius*radius) return true;

            } else {

                var delta=bounds.getCenter().subtract(eye);

                double near=delta.dot(forward), depth=extent(bounds,forward);

                if (near+depth<back || near-depth>front || Math.abs(delta.dot(right))>halfWidth+extent(bounds,right)

                        || Math.abs(delta.dot(up))>HALF_HEIGHT+extent(bounds,up)) return true;

            }

            // Match the view ray to the actual hitbox so a floor, narrow wall or window edge can stop a slash.

            var point = new Vec3(Math.clamp(eye.x,bounds.minX,bounds.maxX),

                    Math.clamp(eye.y,bounds.minY,bounds.maxY), Math.clamp(eye.z,bounds.minZ,bounds.maxZ));

            return p.level().clip(new ClipContext(eye,point,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p))

                    .getType()!=HitResult.Type.MISS;

        });

        list.sort(Comparator.comparingDouble(e -> e.distanceToSqr(p)));

        return list;

    }



    private static double extent(AABB box, Vec3 axis) {

        return .5*(Math.abs(axis.x)*box.getXsize()+Math.abs(axis.y)*box.getYsize()+Math.abs(axis.z)*box.getZsize());

    }

}



