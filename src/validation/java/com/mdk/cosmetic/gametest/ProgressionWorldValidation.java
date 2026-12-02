package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorArmorTiers;
import com.mdk.cosmetic.CollectorVoidInstances;
import com.mdk.cosmetic.CollectorVoidPortalController;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.progression.ProgressionMist;
import com.mdk.cosmetic.progression.VoidIslands;
import com.mdk.cosmetic.progression.VoidTrader;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.LoggerFactory;

final class ProgressionWorldValidation {
    private ProgressionWorldValidation() {}

    static void verify(ServerStartedEvent event) {
        var server = event.getServer();
        try {
            var world = server.getLevel(CollectorVoidPortalController.VOID);
            check(world != null && world.dimensionType().bedWorks(), "VOID keeps working beds");
            var registered = world.registryAccess().registryOrThrow(Registries.STRUCTURE).getHolderOrThrow(VoidIslands.KEY);
            var locate = world.getChunkSource().getGenerator().findNearestMapStructure(world, HolderSet.direct(registered),
                    new BlockPos(0, 90, 0), 100, false);
            check(locate != null, "The flat VOID generator actually locates an island");
            var hint = locate.getFirst();
            for (int dx = -32; dx <= 32; dx += 16) for (int dz = -32; dz <= 32; dz += 16)
                world.getChunkAt(hint.offset(dx, 0, dz));
            BlockPos island = null;
            for (int y = 77; y <= 109 && island == null; y++)
                island = VoidIslands.center(world, new BlockPos(hint.getX(), y, hint.getZ()));
            check(island != null, "Island structure reference survives a full chunk load");
            check(world.getBlockState(island).is(Blocks.PURPUR_BLOCK) && world.getBlockState(island.above()).isAir(),
                    "Natural island has its actual landing dais");
            check(world.getBlockState(island.below(12)).blocksMotion() && world.getBlockState(island.below(26)).isAir(),
                    "The land tapers and floats without filling the void below");
            int band = CollectorVoidInstances.SPACING;
            check(Math.abs(Math.floorMod(island.getX() + band / 2, band) - band / 2) >= 128
                            || Math.abs(Math.floorMod(island.getZ() + band / 2, band) - band / 2) >= 128,
                    "Natural island protects the reserved personal realm distance");
            var actor = CombatPlayerFactory.create(world);
            var observer = CombatPlayerFactory.create(world);
            checkTrader(world, island, actor, observer);
            checkArmorAndDamage(world, actor);
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_EXPEDITION_WORLD_OK natural VOID island={}, two visitors one trader, five exclusive offers, tier profiles and pure damage", island);
        } catch (Throwable error) {
            LoggerFactory.getLogger("mdkcosmetic-test").error("MDK_EXPEDITION_WORLD_FAILED", error);
        } finally {
            server.halt(false);
        }
    }

    private static void checkTrader(ServerLevel world, BlockPos island, ServerPlayer actor, ServerPlayer observer)
            throws ReflectiveOperationException {
        Method visit = VoidIslands.class.getDeclaredMethod("visit", ServerLevel.class, ServerPlayer.class);
        visit.setAccessible(true);
        for (var player : new ServerPlayer[]{actor, observer}) {
            player.setPos(island.getX() + .5, island.getY() + 1, island.getZ() + .5);
            player.tickCount = 20;
            visit.invoke(null, world, player);
        }
        var traders = world.getEntitiesOfClass(VoidTrader.class, new AABB(island).inflate(9));
        check(traders.size() == 1, "Concurrent visitors share one island trader");
        var trader = traders.getFirst();
        check(CollectorArmorTiers.fullSet(trader, 4) && trader.isNoGravity() && trader.getTarget() == null,
                "Island trader is a floating neutral T4 merchant");
        var first = trader.getOffers().getFirst();
        check(!first.isOutOfStock(), "An unused offer begins in stock");
        first.increaseUses();
        check(trader.getOffers().getFirst().isOutOfStock(), "One purchase exhausts the shared trade");
        int mods = 0, offers = 0;
        var random = net.minecraft.util.RandomSource.create(326217L);
        for (int run = 0; run < 600; run++) {
            var candidate = VoidIslands.TRADER.get().create(world);
            check(candidate != null, "Trader registry factory");
            candidate.getRandom().setSeed(random.nextLong());
            var pool = candidate.getOffers();
            boolean hasRune=Math.floorMod(candidate.getUUID().hashCode(),20)==0;
            check(pool.size() == (hasRune?6:5), "Five ordinary offers plus an occasional separate rune");
            Set<net.minecraft.world.item.Item> seen = new HashSet<>();
            for (var offer : pool) {
                var item = offer.getResult();
                check(item.getCount() == 1 && offer.getMaxUses() == 1 && seen.add(item.getItem()),
                        "An offer holds one unique item with one shared use");
                var cost = offer.getCostA();
                check(cost.is(MDKCosmetic.CHARGED_POWER_ESSENCE.get()) || cost.is(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get()),
                        "The trader only accepts coins");
                if(item.is(com.mdk.cosmetic.RunicProgression.rune(4))) {
                    check(hasRune && cost.is(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get()) && cost.getCount()==32,"One rare rune for its fixed price");
                    continue;
                }
                if (BuiltInRegistries.ITEM.getKey(item.getItem()).getNamespace().equals("mdkcosmetic")) mods++;
                offers++;
            }
        }
        float fraction = (float) mods / offers;
        check(fraction > .17f && fraction < .23f, "Seeded offers have about one fifth mod items: " + fraction);
    }

    private static void checkArmorAndDamage(ServerLevel world, ServerPlayer actor) throws ReflectiveOperationException {
        var slots = new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int tier = 0; tier <= 4; tier++) {
            for (var slot : slots) actor.setItemSlot(slot, tier == 0 ? ItemStack.EMPTY : new ItemStack(CollectorArmorTiers.piece(tier, slot)));
            check(ProgressionMist.lowestTier(actor) == tier, "Armor tier from all four active pieces");
            check(ProgressionMist.sight(ProgressionMist.Zone.ASH, tier) == (tier >= 2 ? ProgressionMist.Sight.ASH : ProgressionMist.Sight.RED), "Nether mist threshold");
            check(ProgressionMist.sight(ProgressionMist.Zone.ARCHON, tier) == (tier >= 3 ? ProgressionMist.Sight.VIOLET : ProgressionMist.Sight.RED), "End mist threshold");
            check(ProgressionMist.sight(ProgressionMist.Zone.VOID, tier) == (tier == 4 ? ProgressionMist.Sight.BLUE : ProgressionMist.Sight.DENSE_BLUE), "VOID mist threshold");
        }
        actor.setItemSlot(EquipmentSlot.HEAD, new ItemStack(CollectorArmorTiers.piece(1, EquipmentSlot.HEAD)));
        check(ProgressionMist.lowestTier(actor) == 1, "The lowest piece controls mixed sets");
        actor.setGameMode(GameType.SURVIVAL);
        var loginProtection = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
        loginProtection.setAccessible(true);
        loginProtection.setInt(actor, 0);
        actor.getAttribute(Attributes.MAX_HEALTH).setBaseValue(120);
        actor.setHealth(120);
        actor.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 500, 3));
        var mist = world.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolder(ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "progression_mist")).orElseThrow();
        var source = new DamageSource(mist);
        check(actor.hurt(source, 10) && actor.getHealth() == 110, "Ten damage bypasses armor and resistance");
        check(actor.hurt(source, 42) && actor.getHealth() == 68, "Forty-two damage bypasses cooldown too");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
