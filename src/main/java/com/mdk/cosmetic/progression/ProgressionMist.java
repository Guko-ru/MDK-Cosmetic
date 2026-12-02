package com.mdk.cosmetic.progression;

import com.mdk.cosmetic.CollectorArmorTiers;
import com.mdk.cosmetic.CollectorVoidPortalController;
import com.mdk.cosmetic.endcity.EndCityRegistry;
import com.mdk.cosmetic.platform.ForgePayloads;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent.PlayerTickEvent;
import net.minecraftforge.eventbus.api.bus.BusGroup;




public final class ProgressionMist {

    public enum Zone {

        NONE(0, 0, 0),

        ASH(2, 100, 10),

        ARCHON(3, 20, 42),

        VOID(4, 0, 0);



        private final int tier;

        private final int period;

        private final int damage;



        Zone(int tier, int period, int damage) {

            this.tier = tier;

            this.period = period;

            this.damage = damage;

        }

    }



    public enum Sight { CLEAR, RED, ASH, VIOLET, DENSE_BLUE, BLUE }



    private static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,

            ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "progression_mist"));

    private static final EquipmentSlot[] ARMOR = {

            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET

    };

    private static final Map<ServerPlayer, Exposure> PLAYERS = new WeakHashMap<>();



    private ProgressionMist() {}



    public static void register(BusGroup bus) {

        com.mdk.cosmetic.platform.ForgePayloads.Registration.getBus(bus).addListener(ProgressionMistPayload::register);

        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(ProgressionMist::tick);

        AshLabyrinthEncounters.register();

    }



    public static int lowestTier(LivingEntity player) {

        int lowest = 4;

        for (var slot : ARMOR) lowest = Math.min(lowest, CollectorArmorTiers.tier(player, slot));

        return lowest;

    }



    public static Sight sight(Zone zone, int tier) {

        if (zone == Zone.NONE) return Sight.CLEAR;

        if (zone == Zone.VOID) return tier >= zone.tier ? Sight.BLUE : Sight.DENSE_BLUE;

        if (tier < zone.tier) return Sight.RED;

        return zone == Zone.ASH ? Sight.ASH : Sight.VIOLET;

    }



    private static void tick(PlayerTickEvent.Post event) {

        if (!(event.player() instanceof ServerPlayer player) || player.tickCount % 5 != 0) return;

        var level = player.level();

        var location = location(level, player.blockPosition());

        var zone = player.isAlive() && !player.isSpectator() ? location.zone : Zone.NONE;

        var old = PLAYERS.get(player);

        if (zone == Zone.NONE) {

            if (old != null) {

                PLAYERS.remove(player);

                send(player, Sight.CLEAR);

            }

            return;

        }

        if (zone == Zone.ASH) AshLabyrinthEncounters.visit(level, location.center, player);

        if (zone == Zone.VOID) VoidIslands.visit(level, player);



        int tier = lowestTier(player);

        var sight = sight(zone, tier);

        boolean sameLocation = old != null && old.zone == zone && old.level == level.dimension()

                && java.util.Objects.equals(old.center, location.center);

        if (!sameLocation || old.sight != sight) send(player, sight);

        long next = Long.MAX_VALUE;

        if (zone.damage != 0 && tier == 0 && !player.isCreative()) {

            long now = level.getGameTime();

            next = sameLocation && old.nextDamage != Long.MAX_VALUE ? old.nextDamage

                    : zone == Zone.ARCHON ? now : now + zone.period;

            if (next <= now) {

                var type = level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(DAMAGE);

                player.hurtOrSimulate(new net.minecraft.world.damagesource.DamageSource(type), zone.damage);

                next = now + zone.period;

            }

        }

        PLAYERS.put(player, new Exposure(zone, level.dimension(), location.center, sight, next));

        ProgressionMilestones.visit(player, zone, tier);

    }



    private static void send(ServerPlayer player, Sight sight) {

        ForgePayloads.sendToPlayer(player, new ProgressionMistPayload(player.level().dimension().location(), sight));

        if (sight == Sight.RED || sight == Sight.DENSE_BLUE)

            player.displayClientMessage(Component.translatable("message.mdkcosmetic.mist." + sight.name().toLowerCase(java.util.Locale.ROOT)), true);

    }



    private static Location location(ServerLevel level, BlockPos pos) {

        var dimension = level.dimension();

        if (dimension.equals(CollectorVoidPortalController.VOID)) return Location.VOID;

        if (dimension.equals(Level.NETHER)) {

            var center = NetherLabyrinthWorldgen.center(level, pos);

            if (center != null) return new Location(Zone.ASH, center);

        } else if (dimension.equals(Level.END)) {

            var center = EndCityRegistry.center(level, pos);

            if (center != null) return new Location(Zone.ARCHON, center);

        }

        return Location.OUTSIDE;

    }



    private record Location(Zone zone, BlockPos center) {

        static final Location VOID = new Location(Zone.VOID, null);

        static final Location OUTSIDE = new Location(Zone.NONE, null);

    }

    private record Exposure(Zone zone, ResourceKey<Level> level, BlockPos center, Sight sight, long nextDamage) {}

}

