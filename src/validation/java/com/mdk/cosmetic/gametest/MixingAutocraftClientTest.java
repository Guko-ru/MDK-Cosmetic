package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorAutocraft;
import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorEssenceTank;
import com.mdk.cosmetic.CollectorExtractCatalog;
import com.mdk.cosmetic.CollectorExtractor;
import com.mdk.cosmetic.CollectorLinkMenu;
import com.mdk.cosmetic.CollectorMemoryCoreBlockEntity;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.client.CollectorLinkScreen;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.function.Predicate;

/** Runs Heart binding, recipe search and task creation via the real client input and menu packets. */
final class MixingAutocraftClientTest {
    private static final BlockPos CENTER = new BlockPos(30, 110, 0);
    private static final BlockPos CORE = CENTER.below(2), LINK = CENTER.north();
    private static final BlockPos MIXER = CENTER.east(10);
    private static final BlockPos FIRST = MIXER.east(4), SECOND = FIRST.north(3);
    private static final ResourceLocation RECIPE = ResourceLocation.parse("mdkcosmetic:mix/refine/ferrous_nectar");
    private static final int AMOUNT = 2;

    private MixingAutocraftClientTest() {}

    static void run(LegacyClientContext context, LegacyClientContext.World world) {
        var blend = CollectorAutocraft.mixingRecipe(RECIPE);
        int batch = CollectorExtractCatalog.MIX_INPUT * AMOUNT;
        ExchangeClientTest.buildOwnedMemory(context, world);
        var server = world.getServer();
        server.runOnServer(mc -> {
            var level = mc.overworld();
            IndustryIntegrationGameTests.mixer(level, MIXER);
            for (int z = 0; z <= 3; z++)
                IndustryClientTest.set(level, MIXER.east(3).north(z), CollectorEssenceIndustry.PIPE.get());
            var first = IndustryIntegrationGameTests.tank(level, FIRST);
            IndustryIntegrationGameTests.tank(level, SECOND);
            require(IndustryIntegrationGameTests.fill(first, blend.first(), batch), "Initial tank holds only the first liquid");
        });
        openLink(context, server);
        openQueue(context, false);
        click(context, 75, 57);
        click(context, 236, 77);
        require(context.computeOnClient(client -> field(client, "draftMode").toString().equals("TABLE")),
                "Clicking the locked third tab did not change the mode");
        IndustryClientTest.close(context);

        move(context, server, CORE.below(2), new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_LINK_KEY.get()));
        IndustryClientTest.use(context, CORE, Direction.DOWN);
        context.waitTicks(8);
        move(context, server, MIXER.below(2), null);
        IndustryClientTest.use(context, MIXER, Direction.DOWN);
        context.waitTicks(10);
        server.runOnServer(mc -> {
            var memory = (CollectorMemoryCoreBlockEntity) mc.overworld().getBlockEntity(CORE);
            require(CollectorExtractor.linkedMixers(memory).stream().anyMatch(mixer -> mixer.getBlockPos().equals(MIXER)),
                    "The two native Heart clicks did not link the assembled mixer");
        });

        openLink(context, server);
        openQueue(context, true);
        click(context, 75, 57);
        click(context, 47, 56);
        context.getInput().type("Железный нектар");
        click(context, 236, 77);
        require(context.computeOnClient(client -> field(client, "draftMode").toString().equals("MIXING")),
                "The bound mixer did not unlock the third task type");
        click(context, 81, 177);
        click(context, 25, 56);
        String term = new ItemStack(Items.IRON_INGOT).getHoverName().getString();
        context.getInput().type(term);
        await(context, "Localized search finds the iron-ingot refining recipe", client ->
                field(client, "filtered") instanceof List<?> filtered && filtered.size() == 1
                        && filtered.getFirst() instanceof CollectorAutocraft.RecipeEntry recipe && recipe.id().equals(RECIPE));
        click(context, 27, 80);
        click(context, 153, 173);
        context.getInput().pressKey(GLFW.GLFW_KEY_BACKSPACE);
        context.getInput().type(Integer.toString(AMOUNT));
        ExchangeClientTest.pointLink(context, 27, 80);
        context.takeScreenshot("collector-autocraft-mixing-recipe");
        click(context, 230, 173);
        click(context, 217, 177);
        await(context, "Saved mixing task with the exact selected recipe and quantity", client -> {
            var state = ExchangeClientTest.autocraftState(client);
            return state != null && state.tasks().stream().anyMatch(task -> task.mixing() && task.name().equals("Железный нектар"));
        });
        click(context, 54, 80);
        await(context, "Details show the saved two-ingot step", client -> {
            var step = step(client);
            return step != null && step.recipe().equals(RECIPE) && step.amount() == AMOUNT;
        });
        click(context, 218, 58);
        await(context, "Running step waits for exactly one missing liquid dose", client -> {
            var state = ExchangeClientTest.autocraftState(client);
            var step = step(client);
            if (step == null || !state.detail().running() || !step.status().equals("waiting") || step.completed() != 0
                    || step.missingFluids().size() != 1) return false;
            var missing = step.missingFluids().getFirst();
            return missing.liquidIndex() == CollectorExtractCatalog.index(blend.second())
                    && missing.millibuckets() == CollectorExtractCatalog.MIX_INPUT;
        });
        context.runOnClient(client -> client.getToasts().clear());
        ExchangeClientTest.pointLink(context, 92, 80);
        context.takeScreenshot("collector-autocraft-mixing-waiting");

        server.runOnServer(mc -> {
            var level = mc.overworld();
            require(((CollectorEssenceTank) level.getBlockEntity(FIRST)).amount() == batch,
                    "Waiting must retain the first stock");
            require(IndustryIntegrationGameTests.fill((CollectorEssenceTank) level.getBlockEntity(SECOND), blend.second(), batch),
                    "Second batch supplied to the real tank");
        });
        await(context, "Running task finishes and sends two iron ingots to visible storage", client -> {
            var state = ExchangeClientTest.autocraftState(client);
            var step = step(client);
            if (step == null || state.detail().running() || !state.detail().status().equals("done") || step.completed() != AMOUNT)
                return false;
            var menu = ((CollectorLinkScreen) client.screen).getMenu();
            for (int i = CollectorLinkMenu.MEMORY_START; i < CollectorLinkMenu.CRAFT_START; i++)
                if (menu.getSlot(i).getItem().is(Items.IRON_INGOT)
                        && menu.getMemoryQuantity(i - CollectorLinkMenu.MEMORY_START) == AMOUNT) return true;
            return false;
        });
        IndustryClientTest.shot(context, "collector-autocraft-mixing-completed");
        LoggerFactory.getLogger("mdkcosmetic-test").info(
                "MDK_MIXING_AUTOCRAFT_CLIENT_OK native Heart binding, localized search, missing {} mB, then {} iron ingots in storage",
                CollectorExtractCatalog.MIX_INPUT, AMOUNT);
    }

    private static void openLink(LegacyClientContext context, LegacyClientContext.Server server) {
        move(context, server, CENTER.north(5), ItemStack.EMPTY);
        IndustryClientTest.use(context, LINK, Direction.NORTH);
        await(context, "Right click opens the assembled phase-II terminal",
                client -> client.screen instanceof CollectorLinkScreen screen && screen.getMenu().isMemoryReady());
    }

    private static void openQueue(LegacyClientContext context, boolean mixing) {
        click(context, 365, 280);
        await(context, mixing ? "Bound mixing recipes arrive" : "Unbound queue mode stays locked", client -> {
            var state = ExchangeClientTest.autocraftState(client);
            return state != null && state.ready() && state.mixingReady() == mixing && !Boolean.TRUE.equals(field(client, "catalogLoading"));
        });
    }

    private static void move(LegacyClientContext context, LegacyClientContext.Server server, BlockPos at, ItemStack held) {
        server.runOnServer(mc -> {
            var player = mc.getPlayerList().getPlayers().getFirst();
            IndustryClientTest.set(player.serverLevel(), at.below(), Blocks.STONE);
            if (held != null) player.getInventory().setItem(player.getInventory().selected, held);
            player.inventoryMenu.broadcastFullState();
            player.setDeltaMovement(Vec3.ZERO);
            player.connection.teleport(at.getX() + .5, at.getY(), at.getZ() + .5, 0, 0);
        });
        context.waitTicks(8);
    }

    private static Object field(Minecraft client, String name) { return ExchangeClientTest.autocraftField(client, name); }

    private static CollectorAutocraft.StepView step(Minecraft client) {
        var state = ExchangeClientTest.autocraftState(client);
        return state == null || state.detail() == null || state.detail().steps().isEmpty()
                ? null : state.detail().steps().getFirst();
    }

    private static void click(LegacyClientContext context, int x, int y) {
        ExchangeClientTest.pointLink(context, x, y);
        context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        context.waitTicks(3);
    }

    private static void await(LegacyClientContext context, String label, Predicate<Minecraft> next) {
        LanClientFixture.check(context, null, label, next);
    }

    private static void require(boolean found, String description) {
        if (!found) throw new AssertionError(description);
    }
}
