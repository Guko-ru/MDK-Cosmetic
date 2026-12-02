package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorAutocraft;
import com.mdk.cosmetic.CollectorAutomationRegistry;
import com.mdk.cosmetic.CollectorBackpackData;
import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorEssenceTank;
import com.mdk.cosmetic.CollectorExtractCatalog;
import com.mdk.cosmetic.CollectorExtractor;
import com.mdk.cosmetic.CollectorExtractorMenu;
import com.mdk.cosmetic.CollectorFarm;
import com.mdk.cosmetic.CollectorLinkBlockEntity;
import com.mdk.cosmetic.CollectorLinkMenu;
import com.mdk.cosmetic.CollectorMemoryAccess;
import com.mdk.cosmetic.CollectorMemoryAutomation;
import com.mdk.cosmetic.CollectorMemoryCoreBlockEntity;
import com.mdk.cosmetic.CollectorMeteorRecipes;
import com.mdk.cosmetic.CollectorShip;
import com.mdk.cosmetic.CollectorShipStationBlockEntity;
import com.mdk.cosmetic.CollectorTransferBlockEntity;
import com.mdk.cosmetic.CollectorTransferLink;
import com.mdk.cosmetic.CollectorTransferMenu;
import com.mdk.cosmetic.CollectorVoidPortalController;
import com.mdk.cosmetic.MDKCosmetic;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@GameTestHolder("mdkcosmetic_industry_validation")
@PrefixGameTestTemplate(false)
public final class IndustryIntegrationGameTests {
    @GameTest(template = "automation_empty", timeoutTicks = 100)
    public static void oneHeartLinksEngineMixerAndCourier(GameTestHelper game) {
        AutomationGameTests.machine(game, core -> {
            var level = game.getLevel();
            var owner = AutomationGameTests.player(game, core.getBlockPos());
            core.access().placedBy(owner);
            owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_LINK_KEY.get()));
            click(owner, core.getBlockPos());

            var console = core.getBlockPos().above(3).east(6);
            level.setBlockAndUpdate(console, CollectorShip.CONTROL_ITEM.get().getBlock().defaultBlockState());
            click(owner, console);
            var station = (CollectorShipStationBlockEntity) level.getBlockEntity(console);
            var engineLink = station.saveWithoutMetadata(level.registryAccess()).getCompound("EngineLink");
            AutomationGameTests.check(engineLink.hasUUID("Identity") && engineLink.getUUID("Identity").equals(core.identity()),
                    "A normal Heart click must reach the console's real engine binding");

            var courier = console.south(3);
            level.setBlockAndUpdate(courier, CollectorAutomationRegistry.EXPORT.get().defaultBlockState());
            click(owner, courier);
            var port = (CollectorTransferBlockEntity) level.getBlockEntity(courier);
            AutomationGameTests.check(port.link.core(level.getServer()) == core,
                    "The same selected Heart binds a second device");

            var mixer = mixer(level, console.offset(7, -2, 0));
            click(owner, mixer.getBlockPos());
            var menu = (CollectorExtractorMenu) mixer.createMenu(9, owner.getInventory(), owner);
            game.runAfterDelay(20, () -> {
                AutomationGameTests.check(menu.powered() && !menu.getSlot(CollectorExtractor.FUEL).isActive(),
                        "A real assembled mixer receives power and hides its fuel slot");
                AutomationGameTests.check(owner.getMainHandItem().getCount() == 1, "The binding Heart is reusable");
                game.succeed();
            });
        });
    }

    @GameTest(template = "automation_empty", timeoutTicks = 180)
    public static void twoOwnersUseTheHeartWithoutMixingEngineStorageAndPortalRights(GameTestHelper game) {
        var level = game.getLevel();
        var first = game.absolutePos(new BlockPos(5, 8, 5));
        var second = first.east(11);
        CinderGameTests.shell(level, first);
        MachineGameTests.build(level, second, true);
        var a = (CollectorMemoryCoreBlockEntity) level.getBlockEntity(first.below(2));
        var b = (CollectorMemoryCoreBlockEntity) level.getBlockEntity(second.below(2));
        var messages = new ArrayList<String>();
        var ownerA = CombatPlayerFactory.create(level, UUID.randomUUID(), "FirstOwner");
        var ownerB = CombatPlayerFactory.create(level, UUID.randomUUID(), "SecondOwner", packet -> {
            Component component = switch (packet) {
                case ClientboundSetActionBarTextPacket bar -> bar.text();
                case ClientboundSystemChatPacket chat when chat.overlay() -> chat.content();
                default -> null;
            };
            if (component != null && component.getContents() instanceof TranslatableContents text) messages.add(text.getKey());
        });
        for (var owner : List.of(ownerA, ownerB)) {
            owner.setGameMode(GameType.SURVIVAL);
            owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_LINK_KEY.get()));
        }
        a.access().placedBy(ownerA);
        b.access().placedBy(ownerB);
        var console = first.north(6);
        var consoleState = CollectorShip.CONTROL_ITEM.get().getBlock().defaultBlockState();
        level.setBlockAndUpdate(console, consoleState);
        consoleState.getBlock().setPlacedBy(level, console, consoleState, ownerB, new ItemStack(CollectorShip.CONTROL_ITEM.get()));
        var farmPos = first.north(9).east(3);
        var farmState = CollectorFarm.CROP.get().defaultBlockState();
        level.setBlockAndUpdate(farmPos, farmState);
        farmState.getBlock().setPlacedBy(level, farmPos, farmState, ownerB, new ItemStack(CollectorFarm.CROP_ITEM.get()));
        game.runAfterDelay(35, () -> {
            var station = (CollectorShipStationBlockEntity) level.getBlockEntity(console);
            click(ownerB, b.getBlockPos());
            click(ownerB, console);
            AutomationGameTests.check(savedIdentity(station, "EngineLink").equals(b.identity())
                    && messages.equals(List.of("message.mdkcosmetic.heart_memory_selected", "screen.mdkcosmetic.ship.memory_linked")),
                    "Ordinary Heart clicks choose a core and bind its console with no monitor message: " + messages);
            ownerB.setShiftKeyDown(true);
            click(ownerB, console);
            ownerB.setShiftKeyDown(false);
            AutomationGameTests.check(messages.getLast().equals("message.mdkcosmetic.heart_source_selected")
                    && savedIdentity(station, "EngineLink").equals(b.identity()), "Sneaking chooses the console data source and leaves the engine binding");
            click(ownerA, a.getBlockPos());
            click(ownerA, console);
            AutomationGameTests.check(savedIdentity(station, "EngineLink").equals(b.identity()), "First owner cannot rebind the second owner's console");
            int storage = CollectorMemoryAccess.STORAGE;
            int engine = CollectorMemoryAccess.ENGINE;
            int portal = CollectorMemoryAccess.PORTAL;
            grant(a, ownerA, ownerB, storage);
            click(ownerB, a.getBlockPos());
            click(ownerB, console);
            AutomationGameTests.check(savedIdentity(station, "EngineLink").equals(b.identity()),
                    "Shared storage alone does not permit an engine link");
            click(ownerB, farmPos);
            var farm = level.getBlockEntity(farmPos);
            var farmBinding = farm.saveWithoutMetadata(level.registryAccess()).getCompound("Memory");
            AutomationGameTests.check(farmBinding.getUUID("Identity").equals(a.identity())
                    && farmBinding.getUUID("Binder").equals(ownerB.getUUID()), "The farm owner may bind their farm to permitted storage");
            click(ownerA, farmPos);
            AutomationGameTests.check(farm.saveWithoutMetadata(level.registryAccess()).getCompound("Memory").equals(farmBinding),
                    "Another core owner cannot change either the farm's storage or the identity of its binder");
            var heart = ownerB.getMainHandItem();
            var bag = new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_REINFORCED.get());
            CollectorBackpackData.saveItems(bag, List.of(new ItemStack(Items.EMERALD, 7)), level.registryAccess());
            ownerB.setItemInHand(InteractionHand.OFF_HAND, heart);
            ownerB.setItemInHand(InteractionHand.MAIN_HAND, bag);
            click(ownerB, a.getBlockPos());
            AutomationGameTests.check(CollectorBackpackData.accessibleCore(bag, ownerB) == a
                    && CollectorMemoryAutomation.count(a, new ItemStack(Items.EMERALD)) == 7
                    && CollectorMemoryAutomation.count(b, new ItemStack(Items.EMERALD)) == 0,
                    "Offhand Heart binds a reinforced pack to the selected working core; deposited items stay in its inventory");
            ownerB.setItemInHand(InteractionHand.MAIN_HAND, heart);
            ownerB.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            grant(a, ownerA, ownerB, storage | engine);
            click(ownerB, console);
            AutomationGameTests.check(savedIdentity(station, "EngineLink").equals(a.identity()), "Engine permission enables the intended pult link");
            var gateway = first.above(2);
            enterPortal(level, gateway, ownerB);
            AutomationGameTests.check(ownerB.serverLevel() == level && messages.getLast().equals("memory_access.mdkcosmetic.denied"),
                    "With storage and engine rights, the contact still denies portal entry");
            grant(a, ownerA, ownerB, storage | portal);
            enterPortal(level, gateway, ownerB);
            var destination = level.getServer().getLevel(CollectorVoidPortalController.VOID);
            AutomationGameTests.check(!a.access().permits(ownerB, engine)
                    && (destination == null ? messages.getLast().equals("message.mdkcosmetic.void_unavailable")
                    : ownerB.serverLevel() == destination), "Actual portal contact passes authorization with its own grant");
            grant(a, ownerA, ownerB, 0);
            var publishedLink = new CollectorTransferLink();
            publishedLink.load(farmBinding);
            AutomationGameTests.check(publishedLink.core(level.getServer()) == null
                    && CollectorBackpackData.accessibleCore(bag, ownerB) == null && b.access().isOwner(ownerB),
                    "Revoking shared storage suspends remote inventory and automation while preserving the second owner's core");
            if (destination != null) ownerB.discard();
            org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info(
                    "MDK_HEART_RIGHTS_OK two owners; normal console binding and sneak routing; offhand backpack; farm ownership; separate portal authorization");
            game.succeed();
        });
    }

    private static UUID savedIdentity(net.minecraft.world.level.block.entity.BlockEntity entity, String tag) {
        return entity.saveWithoutMetadata(entity.getLevel().registryAccess()).getCompound(tag).getUUID("Identity");
    }

    private static void grant(CollectorMemoryCoreBlockEntity core, ServerPlayer owner, ServerPlayer member, int flags) {
        var applied = invoke(CollectorMemoryAccess.class, "edit", new Class<?>[]{ServerPlayer.class, String.class, int.class},
                core.access(), owner, member.getGameProfile().getName(), flags);
        AutomationGameTests.check(Boolean.TRUE.equals(applied), "Owner applies the requested permission flags");
    }

    private static void enterPortal(ServerLevel level, BlockPos gateway, ServerPlayer actor) {
        var state = level.getBlockState(gateway);
        AutomationGameTests.check(state.is(MDKCosmetic.COLLECTOR_VOID_PORTAL.get()), "The assembled roof contains a real active portal");
        actor.setPos(Vec3.atBottomCenterOf(gateway));
        state.entityInside(level, gateway, actor);
        CollectorVoidPortalController.travelAfterMovement(new PlayerTickEvent.Post(actor));
    }

    @GameTest(template = "automation_empty", timeoutTicks = 250)
    public static void mixingQueueWaitsAndResumesAcrossSave(GameTestHelper game) {
        AutomationGameTests.machine(game, core -> {
            var level = game.getLevel();
            var owner = AutomationGameTests.player(game, core.getBlockPos());
            core.access().placedBy(owner);
            owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_LINK_KEY.get()));
            click(owner, core.getBlockPos());
            var center = core.getBlockPos().east(10);
            var mixer = mixer(level, center);
            click(owner, center);
            var linkPos = core.getBlockPos().above(2).north();
            var terminal = (CollectorLinkBlockEntity) level.getBlockEntity(linkPos);
            var menu = (CollectorLinkMenu) terminal.createMenu(9, owner.getInventory(), owner);
            var first = tank(level, center.east(4));
            var second = tank(level, center.east(4).north(3));
            var pipes = List.of(center.east(3), center.east(3).north(), center.east(3).north(2), center.east(3).north(3));
            for (var at : pipes) level.setBlockAndUpdate(at, CollectorEssenceIndustry.PIPE.get().defaultBlockState());
            var blend = CollectorAutocraft.mixingRecipe(ResourceLocation.parse("mdkcosmetic:mix/refine/ferrous_nectar"));
            AutomationGameTests.check(blend != null, "The selected refinement is registered");
            AutomationGameTests.check(fill(first, blend.first(), 500), "Set up only the first fluid");
            core.deposit(new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(), 32));
            var step = new CollectorAutocraft.StepInput(ResourceLocation.parse("mdkcosmetic:mix/refine/ferrous_nectar"), 2);
            var save = new CollectorAutocraft.Request(9, 1, -1, "Ore chain", false, List.of(step), -1, false, 0, -1, true);
            var catalog = new CollectorAutocraft.Request(9, 0, -1, "", false, List.of(), -1, false, 0, 1);
            game.startSequence()
                    .thenWaitUntil(() -> AutomationGameTests.check(CollectorExtractor.linkedMixers(core).contains(mixer),
                            "The click-bound mixer becomes available"))
                    .thenExecute(() -> {
                        var saved = snapshot(core, level, owner, menu, save);
                        AutomationGameTests.check(saved.mixingReady() && saved.result().equals("saved"), "Create the third task type");
                        var start = new CollectorAutocraft.Request(9, 2, 1, "", false, List.of(), -1, false, 0, 1);
                        AutomationGameTests.check(snapshot(core, level, owner, menu, start).result().equals("started"), "Start refinement");
                    })
                    .thenWaitUntil(() -> {
                        var view = snapshot(core, level, owner, menu, catalog).detail().steps().getFirst();
                        AutomationGameTests.check(view.status().equals("waiting") && view.missingFluids().size() == 1
                                && view.missingFluids().getFirst().liquidIndex() == CollectorExtractCatalog.index(blend.second())
                                && view.missingFluids().getFirst().millibuckets() == 250 && first.amount() == 500,
                                "An incomplete batch reports the missing 250 mB and consumes nothing");
                    })
                    .thenExecute(() -> AutomationGameTests.check(fill(second, blend.second(), 500), "Add the other liquid"))
                    .thenWaitUntil(() -> AutomationGameTests.check(countIron(core) == 1, "One exact portion becomes one iron ingot"))
                    .thenExecute(() -> {
                        var provider = level.registryAccess();
                        core.importMemory(core.exportMemory(provider), provider);
                        AutomationGameTests.check(first.amount() == 250 && second.amount() == 250,
                                "First output consumed one full batch");
                    })
                    .thenWaitUntil(() -> AutomationGameTests.check(countIron(core) == 2, "Reloaded task produces only the remaining unit"))
                    .thenExecute(() -> {
                        var done = snapshot(core, level, owner, menu, catalog).detail();
                        AutomationGameTests.check(done.mixing() && !done.running() && done.steps().getFirst().completed() == 2
                                && first.amount() == 0 && second.amount() == 0, "Completion is conserved and saved");
                    })
                    .thenSucceed();
        });
    }

    @GameTest(template = "automation_empty")
    public static void mintRequiresExactIngredientsOnTheirPanels(GameTestHelper game) {
        for (String id : List.of("mystery_coin_mint", "purified_coin_mint")) {
            var recipe = CollectorMeteorRecipes.recipes().stream().filter(row -> row.id().equals(id)).findFirst().orElseThrow();
            var inputs = new ArrayList<>(recipe.cells().stream().map(slot -> slot.examples().getFirst()).toList());
            var match = CollectorMeteorRecipes.match(inputs);
            boolean ordinary = id.equals("mystery_coin_mint");
            var fill = ordinary ? MDKCosmetic.POWER_ESSENCE.get() : MDKCosmetic.CHARGED_POWER_ESSENCE.get();
            var output = ordinary ? MDKCosmetic.CHARGED_POWER_ESSENCE.get() : MDKCosmetic.PURIFIED_COLLECTOR_COIN.get();
            AutomationGameTests.check(match != null && match.id().equals(id) && match.output().is(output)
                    && match.output().getCount() == (ordinary ? 4 : 1), "The complete fixed grid creates exactly the intended coins");
            var fillers = inputs.stream().filter(stack -> stack.is(fill)).count();
            AutomationGameTests.check(fillers == (ordinary ? 20 : 21)
                    && inputs.stream().filter(stack -> !stack.is(fill)).map(ItemStack::getItem).distinct().count() == 27 - fillers,
                    "All remaining panel slots contain the specified non-interchangeable essences");
            inputs.set(4, new ItemStack(CollectorEssenceIndustry.element("aurorite")));
            AutomationGameTests.check(CollectorMeteorRecipes.match(inputs) == null, "A random essence cannot replace an ingredient");
        }
        game.succeed();
    }

    @GameTest(template = "automation_empty", timeoutTicks = 1100)
    public static void physicalMintProducesBothCoinsAndCleansAllPanels(GameTestHelper game) {
        var level = game.getLevel();
        var center = game.absolutePos(new BlockPos(6, 8, 6));
        CinderGameTests.shell(level, center);
        var core = (com.mdk.cosmetic.CollectorMemoryCoreBlockEntity) level.getBlockEntity(center.below(2));
        var player = CinderGameTests.player(game);
        var regular = MDKCosmetic.CHARGED_POWER_ESSENCE.get();
        var purified = MDKCosmetic.PURIFIED_COLLECTOR_COIN.get();
        var normalIngredients = mintIngredients("mystery_coin_mint");
        var purifiedIngredients = mintIngredients("purified_coin_mint");

        var sequence = game.startSequence().thenWaitUntil(() -> AutomationGameTests.check(core.automationReady()
                && com.mdk.cosmetic.CollectorVoidPortalController.hasFinalShell(level, center), "Assemble all three meteor panels"));
        for (int round = 1; round <= 6; round++) {
            int expected = round * 4;
            sequence.thenExecute(() -> CinderGameTests.insert(core, player, normalIngredients))
                    .thenWaitUntil(() -> AutomationGameTests.check(core.assembly().isEmpty()
                            && CollectorMemoryAutomation.count(core, new ItemStack(regular)) == expected,
                            "One physical cast pays four ordinary coins and clears its ingredients"));
        }
        sequence.thenExecute(() -> {
                    AutomationGameTests.check(core.consumeStored(regular, 21), "Withdraw the twenty-one newly minted inputs");
                    CinderGameTests.insert(core, player, purifiedIngredients);
                })
                .thenWaitUntil(() -> AutomationGameTests.check(core.assembly().isEmpty()
                        && CollectorMemoryAutomation.count(core, new ItemStack(purified)) == 1,
                        "The physical panels mint exactly one purified coin"))
                .thenExecute(() -> AutomationGameTests.check(CollectorMemoryAutomation.count(core, new ItemStack(regular)) == 3,
                        "The change in ordinary coin stock is exact"))
                .thenSucceed();
    }

    private static List<ItemStack> mintIngredients(String id) {
        return CollectorMeteorRecipes.recipes().stream().filter(recipe -> recipe.id().equals(id)).findFirst().orElseThrow()
                .cells().stream().map(slot -> slot.examples().getFirst()).toList();
    }

    @GameTest(template = "automation_empty")
    public static void courierScrollsAndPersistsFiltersBeyondNine(GameTestHelper game) {
        var at = game.absolutePos(new BlockPos(2, 3, 2));
        var level = game.getLevel();
        level.setBlockAndUpdate(at, CollectorAutomationRegistry.EXPORT.get().defaultBlockState());
        var courier = (CollectorTransferBlockEntity) level.getBlockEntity(at);
        var player = AutomationGameTests.player(game, at);
        var menu = new CollectorTransferMenu(2, player.getInventory(), courier, courier.data);
        var ordinary = List.of(Items.STONE, Items.GRAVEL, Items.IRON_INGOT, Items.POPPY, Items.WHEAT, Items.GOLD_INGOT,
                Items.DIRT, Items.CACTUS, Items.CLAY_BALL, Items.EMERALD, Items.DIAMOND, Items.END_STONE);
        for (var item : ordinary) {
            player.getInventory().setItem(9, new ItemStack(item, 3));
            menu.quickMoveStack(player, CollectorTransferMenu.PLAYER_START);
            AutomationGameTests.check(player.getInventory().getItem(9).getCount() == 3, "A ghost copy preserves the real stack");
        }
        AutomationGameTests.check(courier.filterCount() == 12 && menu.visibleFilterRow() > 0
                && courier.matches(new ItemStack(Items.END_STONE)), "Twelfth template is visible and used");
        menu.clickMenuButton(player, CollectorTransferMenu.SCROLL_UP);
        var copy = new CollectorTransferBlockEntity(at, courier.getBlockState());
        copy.readConfig(courier.config(level.registryAccess()), level.registryAccess());
        AutomationGameTests.check(copy.filterCount() == 12 && copy.matches(new ItemStack(Items.END_STONE))
                && !copy.matches(new ItemStack(Items.BEDROCK)), "Saved filter preserves exact entries and order");
        game.succeed();
    }

    static CollectorExtractor mixer(ServerLevel level, BlockPos center) {
        for (int y = 0; y < 5; y++) for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            if (CollectorExtractor.shell(x, y, z))
                level.setBlockAndUpdate(center.offset(x, y, z), CollectorEssenceIndustry.CASING.get().defaultBlockState());
        }
        level.setBlockAndUpdate(center, CollectorEssenceIndustry.EXTRACTOR.get().defaultBlockState());
        return (CollectorExtractor) level.getBlockEntity(center);
    }

    static CollectorEssenceTank tank(ServerLevel level, BlockPos corner) {
        for (int x = 0; x < 3; x++) for (int z = 0; z < 2; z++) {
            var pos = corner.offset(x, 0, z);
            level.setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(pos, CollectorEssenceIndustry.TANK.get().defaultBlockState());
        }
        return (CollectorEssenceTank) invoke(CollectorEssenceTank.class, "at", new Class<?>[]{ServerLevel.class, BlockPos.class},
                null, level, corner);
    }

    static boolean fill(CollectorEssenceTank tank, String liquid, long amount) {
        return (boolean) invoke(CollectorEssenceTank.class, "add", new Class<?>[]{String.class, long.class}, tank, liquid, amount);
    }

    static void click(ServerPlayer player, BlockPos at) {
        player.setPos(at.getX() + .5, at.getY() + 1, at.getZ() + .5);
        var hit = new BlockHitResult(Vec3.atCenterOf(at).add(0, .5, 0), Direction.UP, at, false);
        player.gameMode.useItemOn(player, player.serverLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
    }

    private static long countIron(com.mdk.cosmetic.CollectorMemoryCoreBlockEntity core) {
        return CollectorMemoryAutomation.count(core, new ItemStack(Items.IRON_INGOT));
    }

    private static CollectorAutocraft.Snapshot snapshot(com.mdk.cosmetic.CollectorMemoryCoreBlockEntity core, ServerLevel level,
            ServerPlayer player, CollectorLinkMenu menu, CollectorAutocraft.Request request) {
        return (CollectorAutocraft.Snapshot) invoke(CollectorAutocraft.class, "handle",
                new Class<?>[]{ServerLevel.class, ServerPlayer.class, CollectorLinkMenu.class, CollectorAutocraft.Request.class},
                core.autocraft(), level, player, menu, request);
    }

    private static Object invoke(Class<?> owner, String name, Class<?>[] signature, Object target, Object... arguments) {
        try {
            var method = owner.getDeclaredMethod(name, signature);
            method.setAccessible(true);
            return method.invoke(target, arguments);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }
}
