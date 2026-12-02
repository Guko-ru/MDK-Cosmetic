package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorArmorTiers;
import com.mdk.cosmetic.CollectorEssenceDrops;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.city.CityHumanoid;
import com.mdk.cosmetic.city.CityRegistry;
import java.util.ArrayList;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mdkcosmetic_validation")
@PrefixGameTestTemplate(false)
public final class ShardCityTests {
    @GameTest(template = "empty")
    public static void enemyEquipmentAndCollectorLoot(GameTestHelper h) {
        var level = h.getLevel();
        var guard = CityRegistry.GUARD.get().create(level);
        var boss = CityRegistry.BOSS.get().create(level);
        h.assertTrue(guard != null && boss != null, "Both custom types must create");
        guard.equip();
        boss.equip();
        h.assertTrue(guard.getMaxHealth() == 10 && boss.getMaxHealth() == 200, "Expected 5 hearts and 200 HP");
        h.assertTrue(boss.getBbHeight() == guard.getBbHeight() * 2 && boss.getBbWidth() > guard.getBbWidth() * 2,
                "Boss dimensions should follow its enlarged humanoid model");
        h.assertTrue(CollectorArmorTiers.fullSet(guard, 1) && CollectorArmorTiers.fullSet(boss, 1), "Both should wear the complete T1 set");
        h.assertTrue(Set.of(Items.TRIDENT, Items.DIAMOND_SWORD, Items.MACE).contains(guard.getMainHandItem().getItem()),
                "Guard must spawn with one of the three weapons");
        h.assertTrue(!guard.canAttackType(boss.getType()) && !boss.canAttackType(guard.getType()), "City enemies must be allies");
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
        var drops = new ArrayList<ItemEntity>();
        var event = new LivingDropsEvent(guard, level.damageSources().playerAttack(player), drops, true);
        CollectorEssenceDrops.onDrops(event);
        h.assertTrue(drops.isEmpty(), "An ordinary weapon must not drop shards");
        var enchantment = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(CollectorEssenceDrops.COLLECTOR);
        player.getMainHandItem().enchant(enchantment, 1);
        for (int roll = 0; roll < 20; roll++) {
            drops.clear();
            CollectorEssenceDrops.onDrops(event);
            h.assertTrue(drops.size() == 1 && drops.getFirst().getItem().is(MDKCosmetic.POWER_ESSENCE.get())
                    && drops.getFirst().getItem().getCount() == 2, "Collector guarantees exactly two shards");
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 160)
    public static void citySoundAndPersistentBossDefeat(GameTestHelper h) throws ReflectiveOperationException {
        var level = h.getLevel();
        var center = h.absolutePos(new BlockPos(3, 33, 3));
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(center.getX() + .5, center.getY(), center.getZ() + .5);
        CityTestWorld.createCity(level, center);
        for (int x = -16; x <= 16; x++) for (int z = -16; z <= 16; z++)
            level.setBlockAndUpdate(center.offset(x, -1, z), Blocks.DEEPSLATE_BRICKS.defaultBlockState());
        var area = new AABB(center).inflate(25);
        // Call the zone lifecycle without introducing a fake network connection into the live player list.
        Class<?> cityData = Class.forName("com.mdk.cosmetic.city.CityData");
        var get = cityData.getDeclaredMethod("get", net.minecraft.server.level.ServerLevel.class);
        var discover = cityData.getDeclaredMethod("discover", net.minecraft.server.level.ServerLevel.class, BlockPos.class, int.class);
        var awaken = cityData.getDeclaredMethod("awaken", net.minecraft.server.level.ServerLevel.class, BlockPos.class);
        get.setAccessible(true);
        discover.setAccessible(true);
        awaken.setAccessible(true);
        var data = get.invoke(null, level);
        discover.invoke(data, level, center, 0);
        awaken.invoke(data, level, center);
        awaken.invoke(data, level, center);
        var bosses = level.getEntitiesOfClass(CityHumanoid.class, area, CityHumanoid::isCityBoss);
        h.assertTrue(bosses.size() == 1, "City spawns its boss once");
        CityHumanoid boss = bosses.getFirst();
        var cow = EntityType.COW.create(level);
        cow.setPos(center.getX() + .5, center.getY(), center.getZ() + .5);
        h.assertTrue(!level.addFreshEntity(cow), "The active city must prevent unrelated spawns");
        level.gameEvent(player, GameEvent.STEP, center);
        h.assertTrue(guards(level, area) == 0 && boss.getTarget() == player,
                "Footsteps alert the boss without spawning guards");
        level.gameEvent(player, GameEvent.ENTITY_DAMAGE, center);
        h.assertTrue(guards(level, area) == 0, "Combat sounds do not spawn guards");
        level.setBlockAndUpdate(center.east(), Blocks.DARK_OAK_DOOR.defaultBlockState());
        level.gameEvent(player, GameEvent.BLOCK_OPEN, center.east());
        level.setBlockAndUpdate(center.west(), Blocks.CHEST.defaultBlockState());
        level.gameEvent(player, GameEvent.CONTAINER_OPEN, center.west());
        level.setBlockAndUpdate(center.north(), Blocks.TUFF_BRICKS.defaultBlockState());
        level.destroyBlock(center.north(), false, boss);
        h.assertTrue(guards(level, area) == 3, "Door, chest and boss breaking a block should each spawn one guard");
        h.assertTrue(level.getEntitiesOfClass(CityHumanoid.class, area, mob -> !mob.isCityBoss())
                        .stream().allMatch(mob -> mob.getTarget() == player && mob.distanceToSqr(player) < 16),
                "Noise guards spawn within melee distance and acquire the responsible player immediately");

        boss.setHealth(0);
        boss.die(level.damageSources().playerAttack(player));
        level.gameEvent(player, GameEvent.CONTAINER_OPEN, center.west());
        h.assertTrue(guards(level, area) == 3, "Defeated city must stop reacting to noise");
        var other = EntityType.COW.create(level);
        other.setPos(center.getX() + .5, center.getY(), center.getZ() + .5);
        h.assertTrue(level.addFreshEntity(other), "Normal spawning resumes after defeat");
        awaken.invoke(data, level, center);
        h.assertTrue(level.getEntitiesOfClass(CityHumanoid.class, area, entity -> entity.isCityBoss() && entity.isAlive()).isEmpty(),
                "The city boss stays dead");
        h.succeed();
    }

    private static int guards(net.minecraft.server.level.ServerLevel level, AABB area) {
        return level.getEntitiesOfClass(CityHumanoid.class, area, entity -> !entity.isCityBoss()).size();
    }
}
