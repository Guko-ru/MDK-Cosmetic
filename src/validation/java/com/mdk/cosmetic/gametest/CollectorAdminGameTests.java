package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorAdmin;
import com.mdk.cosmetic.CollectorAdminCatalog;
import com.mdk.cosmetic.CollectorAutocraftSpire;
import com.mdk.cosmetic.CollectorEquipmentMenu;
import com.mdk.cosmetic.CollectorSpawnerRegistry;
import com.mdk.cosmetic.CollectorSpawnerCatalog;
import com.mdk.cosmetic.CollectorMemoryCoreBlockEntity;
import com.mdk.cosmetic.CollectorMemoryStructure;
import com.mdk.cosmetic.CollectorStructure;
import com.mdk.cosmetic.CollectorVoidPortalController;
import com.mdk.cosmetic.MDKCosmetic;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.mdk.cosmetic.gametest.AutomationGameTests.check;

@GameTestHolder("mdkcosmetic_validation")
@PrefixGameTestTemplate(false)
public final class CollectorAdminGameTests {
    @GameTest(template="automation_empty", timeoutTicks=90)
    public static void fullInstallationFacesOperatorAndProtectsOccupiedBlocks(GameTestHelper helper) {
        var level = helper.getLevel();
        var center = helper.absolutePos(new BlockPos(6,7,6));
        var front = Direction.EAST;
        var obstruction = center.offset(2,0,0);
        level.setBlockAndUpdate(obstruction,Blocks.CHEST.defaultBlockState());
        try {
            var build = CollectorAdmin.class.getDeclaredMethod("build",ServerLevel.class,BlockPos.class,Direction.class,int.class);
            build.setAccessible(true);
            check(obstruction.equals(build.invoke(null,level,center,front,4)) && level.getBlockState(center).isAir()
                    && level.getBlockState(obstruction).is(Blocks.CHEST),"A blocked structure must make no partial placement");
            level.removeBlock(obstruction,false);
            check(build.invoke(null,level,center,front,4)==null
                    && CollectorStructure.inspect(level,center.relative(front),front).formed(),"3×3×3 is oriented toward the operator");
            helper.runAfterDelay(25,() -> {
                var core = (CollectorMemoryCoreBlockEntity)level.getBlockEntity(CollectorMemoryStructure.memoryCorePos(center));
                check(core != null && CollectorVoidPortalController.hasFinalShell(level,center)
                        && CollectorAutocraftSpire.ready(core),"The full build forms memory, meteor faces and all three spires");
                helper.succeed();
            });
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    @GameTest(template="automation_empty")
    public static void creativeAloneCannotGrantGearOnDedicatedServer(GameTestHelper helper) {
        var player = AutomationGameTests.player(helper,helper.absolutePos(new BlockPos(5,3,5)));
        player.setGameMode(GameType.CREATIVE);
        var menu = new CollectorEquipmentMenu(7,player.getInventory());
        player.containerMenu = menu;
        try {
            var handle = CollectorAdmin.class.getDeclaredMethod("handle",ServerPlayer.class,CollectorAdmin.Action.class);
            handle.setAccessible(true);
            check(!CollectorAdmin.available(player) && !menu.isAdmin(),"A dedicated non-operator has no admin access");
            handle.invoke(null,player,new CollectorAdmin.Action(7,8,""));
            check(player.getInventory().countItem(MDKCosmetic.COLLECTOR_SWORD.get())==0,"A forged packet cannot give equipment");
            var grant = CollectorAdmin.class.getDeclaredMethod("handleGrant", ServerPlayer.class, CollectorAdmin.Grant.class);
            grant.setAccessible(true);
            grant.invoke(null, player, new CollectorAdmin.Grant(7, player.getUUID().toString(), CollectorAdminCatalog.Group.ITEM,
                    "mdkcosmetic:power_essence", 10));
            check(player.getInventory().countItem(MDKCosmetic.POWER_ESSENCE.get()) == 0,"A forged granular grant is denied too");
            helper.succeed();
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    @GameTest(template="automation_empty")
    public static void dedicatedCommandsRequireOperatorAndInspectorIsReadOnly(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var dispatcher = server.getCommands().getDispatcher();
        var command = dispatcher.getRoot().getChild("mdkadmin");
        check(command != null, "The administrator command is registered");
        var actor = AutomationGameTests.player(helper, helper.absolutePos(new BlockPos(4, 3, 4)), "AdminPermission");
        actor.setGameMode(GameType.CREATIVE);
        actor.setExperienceLevels(13);
        String inspect = "mdkadmin inspect \"@s\" property experience";
        check(!command.canUse(actor.createCommandSourceStack()) && !runCommand(inspect, actor.createCommandSourceStack()),
                "A Creative non-operator cannot discover or execute the inspector");
        check(command.canUse(server.createCommandSourceStack().withPermission(4))
                && !command.canUse(server.createCommandSourceStack().withPermission(2)),
                "The non-player command source must have server-console permissions");
        server.getPlayerList().op(actor.getGameProfile());
        try {
            actor.setGameMode(GameType.SURVIVAL);
            check(command.canUse(actor.createCommandSourceStack()) && runCommand(inspect, actor.createCommandSourceStack()),
                    "A Survival operator can read the exact property");
            check(actor.experienceLevel == 13, "Reading the property leaves the player's level unchanged");
            check(!runCommand("mdkadmin inspect \"@s\" property missing_example", actor.createCommandSourceStack()),
                    "An unknown inspect key is refused");
        } finally {
            server.getPlayerList().deop(actor.getGameProfile());
        }
        check(!command.canUse(actor.createCommandSourceStack()), "Removing operator status revokes command access");
        helper.succeed();
    }

    private static boolean runCommand(String command, CommandSourceStack source) {
        try {
            return source.getServer().getCommands().getDispatcher().execute(command, source.withSuppressedOutput()) > 0;
        } catch (CommandSyntaxException denied) {
            return false;
        }
    }

    @GameTest(template="automation_empty", timeoutTicks=120)
    public static void quickIndustryAndDeckUseProtectedExactPlans(GameTestHelper helper) {
        var level = helper.getLevel();
        var actor = AutomationGameTests.player(helper, helper.absolutePos(new BlockPos(1,9,1)));
        try {
            var group = Class.forName("com.mdk.cosmetic.CollectorAdminIndustry");
            var build = group.getDeclaredMethod("build", ServerPlayer.class, CollectorAdmin.Build.class, BlockPos.class, Direction.class);
            build.setAccessible(true);
            var standalone = java.util.List.of(CollectorAdmin.Build.PLANT_PRESS, CollectorAdmin.Build.WOOD_PRESS,
                    CollectorAdmin.Build.GENERATOR, CollectorAdmin.Build.COMPRESSOR, CollectorAdmin.Build.TANK,
                    CollectorAdmin.Build.MONITOR, CollectorAdmin.Build.SACRIFICIAL, CollectorAdmin.Build.SHIP_DECK);
            for (var choice : standalone) {
                int index = standalone.indexOf(choice);
                var base = helper.absolutePos(new BlockPos(8+9*(index % 4),150,8+9*(index / 4)));
                for (int x : new int[]{-4,4}) for (int z : new int[]{-4,4}) level.getChunkAt(base.offset(x, 0, z));
                level.setBlockAndUpdate(base, Blocks.CHEST.defaultBlockState());
                check(base.equals(build.invoke(null, actor, choice, base, Direction.EAST)),
                        "The occupied site is rejected for " + choice.id());
                check(level.getBlockState(base).is(Blocks.CHEST) && level.getBlockState(base.above()).isAir(),
                        "The initial rejection leaves the site intact for " + choice.id());
                level.removeBlock(base,false);
                check(build.invoke(null, actor, choice, base, Direction.EAST) == null,
                        "Clear site builds " + choice.id());
                var control = switch (choice) {
                    case GENERATOR, COMPRESSOR -> base.above();
                    case SHIP_DECK -> base.south().above();
                    case SACRIFICIAL -> base.north();
                    default -> base;
                };
                var expected = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(choice.icon()));
                check(level.getBlockState(control).is(expected), "The plan used the real component for " + choice.id());
            }
            helper.succeed();
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    @GameTest(template="automation_empty")
    public static void sideEffectFreeLimitsAndIndividualSpawnerUpgrade(GameTestHelper helper) {
        var player = AutomationGameTests.player(helper, helper.absolutePos(new BlockPos(5,3,5)));
        try {
            var apply = CollectorAdminCatalog.class.getDeclaredMethod("apply", ServerPlayer.class, CollectorAdminCatalog.Group.class,
                    String.class, int.class);
            apply.setAccessible(true);
            check(!(Boolean)apply.invoke(null,player,CollectorAdminCatalog.Group.SPAWNER,"upgrade/speed",99)
                    && player.getInventory().countItem(CollectorSpawnerRegistry.ITEM.get()) == 0,
                    "A rejected preset leaves the inventory unchanged");
            check((Boolean)apply.invoke(null,player,CollectorAdminCatalog.Group.SPAWNER,"upgrade/speed",3),
                    "One valid spawner upgrade is granted");
            var spawner = player.getInventory().items.stream().filter(stack -> stack.is(CollectorSpawnerRegistry.ITEM.get())).findFirst().orElseThrow();
            var data = spawner.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
            var purchased = data.getIntArray("Purchased");
            check(purchased.length == CollectorSpawnerCatalog.UPGRADES.length && purchased[1] == 3
                            && java.util.Arrays.stream(purchased).sum() == 3 && data.getInt("Available") == 2
                            && data.getCompound("Owned").isEmpty(), "Only the exact upgrade level is configured");
            helper.succeed();
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }
}
