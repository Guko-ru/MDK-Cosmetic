package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorEssencePipe;
import com.mdk.cosmetic.CollectorEssenceTank;
import com.mdk.cosmetic.CollectorExtractCatalog;
import com.mdk.cosmetic.CollectorFarm;
import com.mdk.cosmetic.CollectorFarmMenu;
import com.mdk.cosmetic.CollectorLiquidProcessor;
import com.mdk.cosmetic.CollectorLiquidProcessorMenu;
import com.mdk.cosmetic.CollectorMachineAssembly;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.lang.reflect.Field;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.LoggerFactory;

import static com.mdk.cosmetic.gametest.AutomationGameTests.check;

/** Uses the released mod's ordinary packets on both clients while the third JVM runs the uninstrumented server. */
final class DedicatedIndustryChecks {
    private static final String LIQUID = "edelweiss";
    private static final int DOSE = CollectorExtractCatalog.YIELD;
    private static final BlockPos PRESS = new BlockPos(12, 108, 0);
    private static final BlockPos ELBOW = new BlockPos(15, 109, 1);
    private static final BlockPos TANK = new BlockPos(16, 107, 1);
    private static final BlockPos FARM = new BlockPos(25, 108, 0);
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("mdkcosmetic-test");
    private static final Field ACTION_BAR = actionBarField();

    private DedicatedIndustryChecks() {}

    static void run(LegacyClientContext client, LanClientFixture fixture, boolean operator) {
        String role = operator ? "operator" : "guest";
        fixture.signal(role + "-industry-ready");
        var post = PRESS.above().relative(operator ? Direction.WEST : Direction.EAST);
        fixture.await(client, role + " obtains a working site and the assigned stock", mc ->
                mc.player.getX() > 10 && mc.player.getX() < 15
                && mc.player.getInventory().getItem(9).is(operator ? MDKCosmetic.POWER_ESSENCE.get() : CollectorExtractCatalog.sourceItem(LIQUID))
                && CollectorMachineAssembly.assembled(mc.level.getBlockState(PRESS))
                && CollectorMachineAssembly.assembled(mc.level.getBlockState(post))
                && mc.level.getBlockEntity(TANK) instanceof CollectorEssenceTank tank && tank.formed());
        client.runOnClient(mc -> {
            var target = Vec3.atCenterOf(post).add(operator ? -.22 : .22, 0, -.20);
            var hit = mc.level.clip(new ClipContext(mc.player.getEyePosition(), target, ClipContext.Block.OUTLINE,
                    ClipContext.Fluid.NONE, mc.player));
            check(hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(post), "Native click hits the assembled press post");
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
        });
        seeMenu(client, fixture, role + " opens the same press via its visible casing", menu -> menu.tanks() == 1 && !menu.running());
        client.runOnClient(mc -> {
            var menu = mc.player.containerMenu;
            var supply = menu.slots.stream().filter(slot -> slot.container == mc.player.getInventory()
                    && slot.getContainerSlot() == 9).findFirst().orElseThrow();
            check(!supply.getItem().isEmpty(), "The press menu exposes the player's assigned stock");
            mc.gameMode.handleInventoryMouseClick(menu.containerId, supply.index, 0, ClickType.QUICK_MOVE, mc.player);
        });
        seeMenu(client, fixture, role + " deposits its own supply", operator
                ? menu -> menu.getSlot(CollectorLiquidProcessor.FUEL).getItem().is(MDKCosmetic.POWER_ESSENCE.get())
                : menu -> menu.getSlot(CollectorLiquidProcessor.RAW).getItem().getCount() == 4);
        seeMenu(client, fixture, role + " sees the same flower and fuel inventories", menu ->
                menu.getSlot(CollectorLiquidProcessor.RAW).getItem().getCount() == 4
                && menu.getSlot(CollectorLiquidProcessor.FUEL).getItem().is(MDKCosmetic.POWER_ESSENCE.get()));
        fixture.signal(role + "-press-input");
        if (operator) {
            fixture.await(client, "Guest confirmed receipt of both press slots", mc -> fixture.has("guest-press-input"));
            toggle(client);
        }
        seeMenu(client, fixture, role + " receives running status", CollectorLiquidProcessorMenu::running);
        fixture.await(client, role + " sees the working model and correct flowing color and bend", mc ->
                mc.level.getBlockState(PRESS).getValue(CollectorEssenceIndustry.PRESS_ACTIVE)
                && mc.level.getBlockEntity(ELBOW) instanceof CollectorEssencePipe pipe
                && pipe.color() == CollectorExtractCatalog.get(LIQUID).color()
                && pipe.input() == Direction.WEST && pipe.output() == Direction.DOWN);
        fixture.await(client, role + " sees a finished dose in the tank", mc ->
                mc.level.getBlockEntity(TANK) instanceof CollectorEssenceTank tank && tank.amount() >= DOSE
                && LIQUID.equals(tank.liquid()));
        client.takeScreenshot("dedicated-press-" + role);
        fixture.signal(role + "-dedicated-dose");
        if (!operator) {
            fixture.await(client, "Operator saw the same dose before the guest stops production", mc ->
                    fixture.has("operator-dedicated-dose"));
            toggle(client);
        }
        seeMenu(client, fixture, role + " sees guest's stop action", menu -> !menu.running());
        IndustryClientTest.close(client);
        LOG.info("MDK_DEDICATED_PRESS_OK {} assembled model, shared slots and menu stop, WEST to DOWN and >= {} mB", role, DOSE);
        fixture.signal(role + "-press-stopped");
        if (operator) {
            fixture.await(client, "Both clients closed the same press", mc -> fixture.has("guest-press-stopped"));
            fixture.signal("dedicated-shared-product");
        }
        farm(client, fixture, operator);
    }

    private static void farm(LegacyClientContext client, LanClientFixture fixture, boolean operator) {
        fixture.await(client, "Both distinct clients received the finished farm", mc -> {
            var state = mc.level.getBlockState(FARM);
            var part = mc.level.getBlockState(FARM.east().above());
            return mc.player.getX() > 24 && state.is(CollectorFarm.CROP.get())
                    && Boolean.TRUE.equals(state.getValue(state.getBlock().getStateDefinition().getProperty("formed")))
                    && part.is(CollectorFarm.CASING.get())
                    && !Integer.valueOf(0).equals(part.getValue(part.getBlock().getStateDefinition().getProperty("farm_part")));
        });
        if (operator) {
            IndustryClientTest.use(client, FARM, Direction.NORTH);
            fixture.await(client, "Survival owner gets farm menu on dedicated server", mc -> mc.player.containerMenu instanceof CollectorFarmMenu);
            fixture.signal("dedicated-farm-owned");
            fixture.await(client, "Creative guest tried the same farm and confirmed its denial", mc -> fixture.has("dedicated-farm-denied"));
            IndustryClientTest.close(client);
        } else {
            fixture.await(client, "Guest remains creative without admin and owner opened the farm", mc ->
                    mc.player.getAbilities().instabuild && !mc.player.hasPermissions(2) && fixture.has("dedicated-farm-owned"));
            IndustryClientTest.use(client, FARM.east().above(), Direction.NORTH);
            fixture.await(client, "Dedicated server denies the creative visitor with an authoritative action bar message", mc ->
                    mc.screen == null && mc.player.containerMenu == mc.player.inventoryMenu && farmDenial(mc));
            fixture.signal("dedicated-farm-denied");
        }
        LOG.info("MDK_DEDICATED_FARM_OK {}", operator ? "owner opened" : "creative guest denied");
    }

    private static void seeMenu(LegacyClientContext client, LanClientFixture fixture, String label,
                                Predicate<CollectorLiquidProcessorMenu> matches) {
        fixture.await(client, label, mc -> mc.player.containerMenu instanceof CollectorLiquidProcessorMenu menu
                && mc.screen != null && matches.test(menu));
    }

    private static void toggle(LegacyClientContext client) {
        client.runOnClient(mc -> mc.gameMode.handleInventoryButtonClick(mc.player.containerMenu.containerId, 0));
    }

    private static boolean farmDenial(Minecraft mc) {
        try {
            return ACTION_BAR.get(mc.gui) instanceof Component message
                    && message.getContents() instanceof TranslatableContents text
                    && text.getKey().equals("memory_access.mdkcosmetic.denied");
        } catch (IllegalAccessException failure) {
            throw new AssertionError("Unable to read the action bar in the validation client", failure);
        }
    }

    private static Field actionBarField() {
        try {
            Field field = Gui.class.getDeclaredField("overlayMessageString");
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("Missing Minecraft 1.21.1 action bar in validation", failure);
        }
    }
}
