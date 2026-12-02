package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorHelperEntities;
import com.mdk.cosmetic.CollectorHelpers;
import com.mdk.cosmetic.HelperSkills;
import com.mojang.authlib.GameProfile;
import java.lang.reflect.Method;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mdkcosmetic_validation")
@PrefixGameTestTemplate(false)
public final class WardenMimicGameTests {
    @GameTest(template = "empty", timeoutTicks = 160)
    public static void summonedWardenStaysAboveGroundAtTenHearts(GameTestHelper helper) {
        var level = helper.getLevel();
        var arena = helper.absolutePos(new BlockPos(2, 90, 2));
        for (int x = -6; x <= 6; x++) {
            for (int z = -6; z <= 6; z++) {
                level.setBlockAndUpdate(arena.offset(x, -1, z), Blocks.STONE.defaultBlockState());
                if (Math.abs(x) == 6 || Math.abs(z) == 6) {
                    for (int y = 0; y < 3; y++)
                        level.setBlockAndUpdate(arena.offset(x, y, z), Blocks.STONE.defaultBlockState());
                }
            }
        }

        var owner = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "warden-mimic-test"));
        owner.setGameMode(GameType.SURVIVAL);
        owner.moveTo(arena.getX() + .5, arena.getY(), arena.getZ() + .5, 0, 20);
        int form = HelperSkills.FORMS.indexOf(HelperSkills.FORMS.stream()
                .filter(candidate -> candidate.mob() == EntityType.WARDEN).findFirst().orElseThrow());
        var data = CollectorHelpers.data(owner);
        HelperSkills.acquire(data, 1, 0);
        HelperSkills.acquire(data, 1, HelperSkills.formNode(form));
        owner.getPersistentData().put("MDKHelpers", data);

        Method action = method(CollectorHelpers.class, "action", ServerPlayer.class, CollectorHelpers.Action.class);
        Method ownerTick = method(CollectorHelperEntities.class, "ownerTick", ServerPlayer.class);
        invoke(action, owner, new CollectorHelpers.Action(9, form));
        var wardens = level.getEntitiesOfClass(Warden.class, new AABB(arena).inflate(8));
        helper.assertTrue(wardens.size() == 1, "The unlocked Warden must spawn through the real ability");
        var warden = wardens.getFirst();
        helper.assertTrue(warden.getHealth() == 20 && warden.getMaxHealth() == 20,
                "The Warden mimic starts at ten hearts");
        helper.assertTrue(warden.getBrain().hasMemoryValue(MemoryModuleType.DIG_COOLDOWN),
                "Summoning initializes the Warden's dig cooldown");

        warden.getBrain().setMemoryWithExpiry(MemoryModuleType.DIG_COOLDOWN, Unit.INSTANCE, 20);
        helper.onEachTick(() -> invoke(ownerTick, owner));
        helper.runAfterDelay(120, () -> {
            try {
                helper.assertTrue(warden.tickCount >= 110 && level.getEntity(warden.getUUID()) == warden
                        && warden.isAlive() && warden.getPose() != Pose.DIGGING,
                        "The same Warden must stay spawned after six seconds of world ticks");
                helper.assertFalse(warden.getBrain().hasMemoryValue(MemoryModuleType.ATTACK_TARGET),
                        "The Warden remains idle when no enemy is present");
                helper.assertTrue(warden.getBrain().hasMemoryValue(MemoryModuleType.DIG_COOLDOWN)
                        && warden.getHealth() == 20 && warden.getMaxHealth() == 20,
                        "The idle Warden renews its dig cooldown and keeps ten hearts");
            } finally {
                invoke(action, owner, new CollectorHelpers.Action(9, -1));
            }
            helper.succeed();
        });
    }

    private static Method method(Class<?> owner, String name, Class<?>... parameters) {
        try {
            var method = owner.getDeclaredMethod(name, parameters);
            method.setAccessible(true);
            return method;
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }

    private static void invoke(Method method, Object... arguments) {
        try {
            method.invoke(null, arguments);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }
}
