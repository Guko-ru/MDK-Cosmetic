package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorLinkBlockEntity;
import com.mdk.cosmetic.CollectorLinkMenu;
import com.mdk.cosmetic.CollectorMemoryCoreBlockEntity;
import com.mdk.cosmetic.CollectorMemorySmelter;
import com.mdk.cosmetic.MDKCosmetic;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.mdk.cosmetic.gametest.AutomationGameTests.check;

@GameTestHolder("mdkcosmetic_validation")
@PrefixGameTestTemplate(false)
public final class SmelterGameTests {
    @GameTest(template = "automation_empty", timeoutTicks = 145)
    public static void automaticChannelsShowProgressRejectInventoryClicksAndCommitOnce(GameTestHelper helper) {
        var world = helper.getLevel();
        var iron = ResourceLocation.withDefaultNamespace("iron_ingot_from_smelting_raw_iron");
        var gold = ResourceLocation.fromNamespaceAndPath("mdkcosmetic_validation","autosmelting_custom");
        var produced = new int[2];
        var active = new CollectorMemorySmelter[1];
        helper.onEachTick(() -> {
            if (active[0] == null) return;
            if (produced[0] == 0) produced[0] += active[0].autoSmelt(world,0,iron,1).produced();
            if (produced[1] == 0) produced[1] += active[0].autoSmelt(world,1,gold,1).produced();
        });
        AutomationGameTests.machine(helper, core -> {
            var linkPos = core.getBlockPos().above(2).north();
            var link = (CollectorLinkBlockEntity) world.getBlockEntity(linkPos);
            var player = AutomationGameTests.player(helper, linkPos);
            core.access().placedBy(player);
            var menu = new CollectorLinkMenu(1, player.getInventory(), link, link.data, link);
            player.containerMenu = menu;
            var smelter = core.smelter();
            core.deposit(new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(), 32));
            check(menu.clickMenuButton(player, CollectorLinkMenu.SMELT_TOGGLE)
                    && menu.clickMenuButton(player, CollectorLinkMenu.SMELT_ADD), "Two native work channels are available");

            core.deposit(new ItemStack(Items.RAW_IRON));
            check(smelter.autoSmelt(world, 1, gold, 1).status().equals("waiting"), "The empty recipe starts waiting");
            core.deposit(new ItemStack(Items.CALCITE));
            active[0] = smelter;
            helper.runAfterDelay(16, () -> {
                int slot = CollectorLinkMenu.SMELT_INPUT;
                check(menu.isSmelterRowLocked(0) && menu.isSmelterRowLocked(1)
                        && menu.getSmeltProgress(0) > 0 && menu.getSlot(slot).getItem().is(Items.RAW_IRON),
                        "Both active channels publish a live ingredient and lock native cells");
                check(!menu.getSlot(slot).mayPickup(player) && !menu.getSlot(slot).mayPlace(new ItemStack(Items.RAW_IRON)),
                        "Running slots reject both actions");
                menu.clicked(slot, 0, ClickType.PICKUP, player);
                check(menu.getCarried().isEmpty(),"No projected ingredient can reach the cursor");
                check(menu.quickMoveStack(player,slot).isEmpty(),"No projected ingredient can quick-move");
                check(stored(core,Items.RAW_IRON)==1,"Stock remains intact before the timer completes, actual "
                        +stored(core,Items.RAW_IRON)+", progress "+menu.getSmeltProgress(0));
            });
            helper.runAfterDelay(76, () -> {
                check(produced[0] == 1 && produced[1] == 1 && stored(core, Items.RAW_IRON) == 0
                        && stored(core, Items.CALCITE) == 0 && stored(core, Items.IRON_INGOT) == 1
                        && stored(core, Items.GOLD_INGOT) == 1, "Concurrent jobs commit exactly once each");
                check(menu.getSlot(CollectorLinkMenu.SMELT_OUTPUT).getItem().is(Items.IRON_INGOT)
                        && !menu.getSlot(CollectorLinkMenu.SMELT_OUTPUT).mayPickup(player),
                        "The last transferred result is visible and cannot be withdrawn again");
                smelter.releaseAutomatic(0);
                smelter.releaseAutomatic(1);
                var slot = menu.getSlot(CollectorLinkMenu.SMELT_INPUT);
                check(!menu.isSmelterRowLocked(0) && slot.getItem().isEmpty() && slot.mayPickup(player),
                        "Stopping restores manual access without exposing mirrored items");
                core.setItem(0, new ItemStack(Items.RAW_IRON));
                check(!smelter.canStartAutomatic(0), "An occupied manual channel must be emptied before an automatic run");
                helper.succeed();
            });
        });
    }

    private static void allowWorkshopGuest(CollectorMemoryCoreBlockEntity core, net.minecraft.server.level.ServerPlayer owner,
            net.minecraft.server.level.ServerPlayer guest) {
        try {
            var edit = com.mdk.cosmetic.CollectorMemoryAccess.class.getDeclaredMethod("edit",
                    net.minecraft.server.level.ServerPlayer.class, String.class, int.class);
            edit.setAccessible(true);
            check((boolean) edit.invoke(core.access(), owner, guest.getGameProfile().getName(),
                    com.mdk.cosmetic.CollectorMemoryAccess.STORAGE), "Owner grants the second player workshop access");
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private static long stored(CollectorMemoryCoreBlockEntity core, Item item) {
        return core.countAt(core.automationIndex(new ItemStack(item)));
    }

    @GameTest(template = "automation_empty", timeoutTicks = 110)
    public static void sharedFurnacesChargeExactPricesPreserveLegacySlotsAndRunInParallel(GameTestHelper helper) {
        AutomationGameTests.machine(helper, core -> {
            var world = helper.getLevel();
            var lookup = world.registryAccess();
            var linkPos = core.getBlockPos().above(2).north();
            var link = (CollectorLinkBlockEntity) world.getBlockEntity(linkPos);
            var player = AutomationGameTests.player(helper, linkPos);
            var other = AutomationGameTests.player(helper, linkPos, "smelter_guest");
            core.access().placedBy(player);
            allowWorkshopGuest(core, player, other);
            var one = new CollectorLinkMenu(1, player.getInventory(), link, link.data, link);
            var two = new CollectorLinkMenu(2, other.getInventory(), link, link.data, link);
            player.containerMenu = one;
            other.containerMenu = two;

            core.setItem(0, new ItemStack(Items.RAW_IRON, 3));
            core.setItem(1, new ItemStack(Items.COAL, 4));
            core.furnaceData.set(2, 8);
            var old = core.exportMemory(lookup);
            old.putInt("Burn", 12);
            old.putInt("BurnTotal", 20);
            core.importMemory(old, lookup);
            check(core.smelter().count() == 1 && core.smelter().level() == 1 && core.smelter().progress(0) == 8
                    && core.getItem(0).is(Items.RAW_IRON) && core.getItem(1).getCount() == 4,
                    "Legacy inputs, remaining fuel and progress load into the first furnace");

            check(!one.clickMenuButton(player, CollectorLinkMenu.SMELT_ADD), "Upgrades are blocked with smelter closed");
            check(one.clickMenuButton(player, CollectorLinkMenu.SMELT_TOGGLE)
                    && two.clickMenuButton(other, CollectorLinkMenu.SMELT_TOGGLE), "Both players can access the workshop");
            check(one.getSlot(CollectorLinkMenu.SMELT_INPUT).isActive()
                    && !one.getSlot(CollectorLinkMenu.SMELT_INPUT + 2).isActive()
                    && !one.getSlot(CollectorLinkMenu.CRAFT_START).isActive(), "Exactly one usable furnace and no hidden crafting access");

            var coins = MDKCosmetic.CHARGED_POWER_ESSENCE.get();
            var purified = MDKCosmetic.PURIFIED_COLLECTOR_COIN.get();
            core.deposit(new ItemStack(coins, 30));
            check(!one.clickMenuButton(player, CollectorLinkMenu.SMELT_ADD), "Incomplete payment preserves all coins");
            player.getInventory().setItem(0, new ItemStack(coins, 2));
            check(one.clickMenuButton(player, CollectorLinkMenu.SMELT_ADD) && core.smelter().count() == 2
                    && player.getInventory().countItem(coins) == 0 && core.rouletteCoins() == 0,
                    "Purchase takes exact payment from both wallet and memory");
            for (int i = 0; i < 2; i++) core.deposit(new ItemStack(coins, 64));
            for (int i = 0; i < 4; i++) check(one.clickMenuButton(player, CollectorLinkMenu.SMELT_ADD), "First five purchases use ordinary coins");
            core.deposit(new ItemStack(coins, 32));
            check(!one.clickMenuButton(player, CollectorLinkMenu.SMELT_ADD) && core.rouletteCoins() == 32,
                    "Sixth paid furnace requires the purified currency");
            core.deposit(new ItemStack(purified));
            check(one.clickMenuButton(player, CollectorLinkMenu.SMELT_ADD) && core.smelter().count() == 7
                    && one.getSmelterRow() == 4 && two.getSmelterRow() == 0, "Each viewer scrolls independently");

            for (int step = 1; step < CollectorMemorySmelter.MAX_LEVEL; step++) {
                var price = CollectorMemorySmelter.levelPrice(step);
                core.deposit(new ItemStack(price.currency(), price.count()));
                check(one.clickMenuButton(player, CollectorLinkMenu.SMELT_UPGRADE)
                        && core.smelter().level() == step + 1, "Global level purchased one step at a time");
            }
            check(core.smelter().ticksPerItem() == 15 && !one.clickMenuButton(player, CollectorLinkMenu.SMELT_UPGRADE),
                    "Level 10 is shared and capped at 15 ticks per item");

            two.setCarried(new ItemStack(Items.RAW_GOLD, 2));
            two.clicked(CollectorLinkMenu.SMELT_INPUT + 2, 0, ClickType.PICKUP, other);
            one.setCarried(new ItemStack(Items.RAW_COPPER, 2));
            one.clicked(CollectorLinkMenu.SMELT_INPUT + 4, 0, ClickType.PICKUP, player);
            check(two.getCarried().isEmpty() && one.getCarried().isEmpty()
                    && core.smelter().stack(1, false).is(Items.RAW_GOLD) && core.smelter().stack(6, false).is(Items.RAW_COPPER),
                    "Native clicked slots reference the selected channel, independent of other viewers");

            helper.runAfterDelay(17, () -> {
                check(core.getItem(2).is(Items.IRON_INGOT) && core.smelter().stack(1, true).is(Items.GOLD_INGOT)
                        && core.smelter().stack(6, true).is(Items.COPPER_INGOT), "Three independent channels smelt concurrently");
                check(core.getItem(1).isEmpty() && core.countAt(core.automationIndex(new ItemStack(Items.COAL))) == 4,
                        "Unused legacy fuel migrates into memory intact");
                check(!one.getSlot(CollectorLinkMenu.SMELT_OUTPUT + 4).mayPlace(new ItemStack(Items.RAW_COPPER)),
                        "Output rejects inserts");
                var saved = core.exportMemory(lookup);
                var portable = new CollectorMemoryCoreBlockEntity(core.getBlockPos(), core.getBlockState());
                portable.importMemory(saved, lookup);
                check(portable.smelter().count() == 7 && portable.smelter().level() == 10
                        && portable.smelter().progress(6) > 0 && portable.smelter().stack(6, false).getCount() == 1
                        && portable.smelter().stack(6, true).getCount() == 1,
                        "Transfer/save preserves paid workshop levels, inputs, progress and outputs");
                check(one.clickMenuButton(player, CollectorLinkMenu.SMELT_TOGGLE)
                        && !one.getSlot(CollectorLinkMenu.SMELT_INPUT).isActive()
                        && one.getSlot(CollectorLinkMenu.CRAFT_START).isActive()
                        && two.getSlot(CollectorLinkMenu.SMELT_INPUT).isActive(), "Closure restores crafting for that viewer only");
                helper.succeed();
            });
        });
    }
}
