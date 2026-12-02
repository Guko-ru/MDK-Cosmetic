package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mdkcosmetic_validation")
@PrefixGameTestTemplate(false)
public final class GuardianTrainingTests {
    @GameTest(template = "empty")
    public static void guardianOwnerBonusesArePermanentAndStackWithEquipment(GameTestHelper h) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "guard-training"));
        player.setGameMode(GameType.SURVIVAL);
        var data = CollectorHelpers.data(player);
        player.setHealth(12);
        player.getAttribute(Attributes.ARMOR).setBaseValue(60);
        HelperSkills.acquire(data, 2, 0);
        HelperSkills.acquire(data, 2, HelperGuardianTraining.HEALTH_START);
        HelperSkills.acquire(data, 2, HelperGuardianTraining.ARMOR_START);
        refresh(player, data);
        h.assertTrue(player.getMaxHealth() == 20 && player.getArmorValue() == 60,
                "Reagent nodes alone must not award player stat bonuses");

        for (int rank = 0; rank < HelperGuardianTraining.PLAYER_BONUS_RANKS; rank++) {
            HelperSkills.acquire(data, 2, HelperGuardianTraining.HEALTH_START + 1 + rank * 2);
            HelperSkills.acquire(data, 2, HelperGuardianTraining.ARMOR_START + 1 + rank * 2);
        }
        data.putBoolean("Hidden2", true);
        data.putBoolean("Away2", true);
        refresh(player, data);
        refresh(player, data);
        h.assertTrue(player.getMaxHealth() == 40 && player.getArmorValue() == 70 && player.getHealth() == 12,
                "Ten purchased ranks each must add +10 hearts and +10 armor without healing or duplication");

        refresh(player, data.copy());
        h.assertTrue(player.getMaxHealth() == 40 && player.getArmorValue() == 70,
                "Reloading progress must preserve Guardian-owned passives while hidden and away");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void guardianFollowToggleRequiresItsOwnUnlock(GameTestHelper h) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "guardian-follow"));
        var data = CollectorHelpers.data(player);
        HelperSkills.acquire(data, 2, 49);
        h.assertTrue(!toggleFollow(player, data), "Summoning alone must not enable following");
        HelperSkills.acquire(data, 2, HelperGuardianTraining.FOLLOW);
        h.assertTrue(toggleFollow(player, data) && HelperGuardianTraining.follow(data.copy()),
                "The purchased skill must persist the follow toggle");
        h.assertTrue(toggleFollow(player, data) && !HelperGuardianTraining.follow(data),
                "The second toggle must return to patrol mode");
        h.succeed();
    }
    private static void refresh(ServerPlayer player, net.minecraft.nbt.CompoundTag data){
        invoke("refresh",player,data);
    }
    private static boolean toggleFollow(ServerPlayer player, net.minecraft.nbt.CompoundTag data){
        return (boolean)invoke("toggleFollow",player,data);
    }
    private static Object invoke(String name,ServerPlayer player, net.minecraft.nbt.CompoundTag data){
        try{
            var method=HelperGuardianTraining.class.getDeclaredMethod(name,ServerPlayer.class,net.minecraft.nbt.CompoundTag.class);
            method.setAccessible(true);
            return method.invoke(null,player,data);
        }catch(ReflectiveOperationException error){throw new AssertionError(error);}
    }
}
