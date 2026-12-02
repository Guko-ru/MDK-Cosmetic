package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorLinkMenu;
import com.mdk.cosmetic.CollectorMemoryCoreBlockEntity;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.client.CollectorLinkScreen;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.lang.reflect.Field;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class SmelterClientChecks {
    private static final BlockPos CORE = new BlockPos(30, 108, 0);

    private SmelterClientChecks() {}

    static void run(LegacyClientContext context, LegacyClientContext.World world) {
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            var core = (CollectorMemoryCoreBlockEntity)player.serverLevel().getBlockEntity(CORE);
            core.deposit(new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(), 64));
            core.deposit(new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(), 32));
            core.deposit(new ItemStack(MDKCosmetic.POWER_ESSENCE.get(), 32));
            core.deposit(new ItemStack(Items.RAW_GOLD, 3));
            player.getInventory().setItem(9, new ItemStack(Items.RAW_IRON, 3));
            player.containerMenu.broadcastChanges();
        });
        click(context, 495, 259);
        context.waitFor(client -> menu(client).smelterOpen());
        for (int target = 2; target <= 4; target++) {
            click(context, 510, 235);
            int count = target;
            context.waitFor(client -> menu(client).getFurnaceCount() == count);
        }
        context.waitFor(client -> menu(client).getSmelterRow() == 1);
        click(context, 510, 265);
        context.waitFor(client -> menu(client).getSmelterLevel() == 2);
        click(context, 457, 213);
        context.waitFor(client -> menu(client).getSmelterRow() == 0);

        click(context, 69, 219);
        context.waitFor(client -> menu(client).getCarried().is(Items.RAW_IRON));
        click(context, 364, 222);
        context.waitFor(client -> menu(client).getCarried().isEmpty());
        int memoryCell = context.computeOnClient(client -> {
            for (int i = 0; i < CollectorLinkMenu.MEMORY_SIZE; i++)
                if (menu(client).getSlot(CollectorLinkMenu.MEMORY_START + i).getItem().is(Items.RAW_GOLD)) return i;
            throw new AssertionError("Gold has no visible memory cell");
        });
        click(context, 318 + memoryCell % CollectorLinkMenu.MEMORY_COLUMNS * 18,
                99 + memoryCell / CollectorLinkMenu.MEMORY_COLUMNS * 18);
        context.waitFor(client -> menu(client).getCarried().is(Items.RAW_GOLD));
        click(context, 364, 245);
        context.waitFor(client -> menu(client).getSlot(CollectorLinkMenu.SMELT_OUTPUT).getItem().is(Items.IRON_INGOT)
                && menu(client).getSlot(CollectorLinkMenu.SMELT_OUTPUT + 2).getItem().is(Items.GOLD_INGOT));
        context.runOnClient(client -> client.getToasts().clear());
        context.getInput().setCursorPos(0,0);
        context.waitTicks(2);
        context.takeScreenshot("collector-smelter");
        click(context, 540, 194);
        context.waitFor(client -> !menu(client).smelterOpen() && menu(client).getSlot(CollectorLinkMenu.CRAFT_START).isActive());
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SMELTER_CLIENT_OK native slots with both player inventory and memory, purchase, global speed, scrollbar, and concurrent output");
    }

    private static CollectorLinkMenu menu(Minecraft client) {
        return ((CollectorLinkScreen)client.screen).getMenu();
    }

    private static void click(LegacyClientContext context, int x, int y) {
        var point = context.computeOnClient(client -> {
            var screen = (CollectorLinkScreen)client.screen;
            float scale = (float) field(screen, "uiScale");
            int left = (int) field(screen, "leftPos"), top = (int) field(screen, "topPos");
            double guiScale = client.getWindow().getGuiScale();
            return new double[] {(left + x) * scale * guiScale, (top + y) * scale * guiScale};
        });
        context.getInput().setCursorPos(point[0], point[1]);
        context.waitTick();
        context.getInput().pressMouse(0);
        context.waitTicks(2);
    }

    private static Object field(Object object, String name) {
        for (Class<?> type = object.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(object);
            } catch (NoSuchFieldException ignored) {
            } catch (ReflectiveOperationException error) {
                throw new AssertionError(error);
            }
        }
        throw new AssertionError("Missing screen field " + name);
    }
}
