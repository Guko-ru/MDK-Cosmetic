package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorArmorTiers;
import com.mdk.cosmetic.CollectorEquipmentMenu;
import com.mdk.cosmetic.client.CollectorEquipmentScreen;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import org.lwjgl.glfw.GLFW;
import org.slf4j.LoggerFactory;

final class Status41Review {
    private static final EquipmentSlot[] ARMOR = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private Status41Review() {}

    static void host(LegacyClientContext context, LegacyClientContext.Server server, LanClientFixture pair) {
        server.runOnServer(game -> {
            var guest = game.getPlayerList().getPlayerByName("StatusPeer");
            var owner = game.getPlayerList().getPlayerByName(pair.read("host"));
            guest.setGameMode(GameType.SURVIVAL);
            owner.setGameMode(GameType.SURVIVAL);
            for (int i = 0; i < ARMOR.length; i++) {
                var piece = new ItemStack(CollectorArmorTiers.piece(4, ARMOR[i]));
                piece.setDamageValue(piece.getMaxDamage() * i / 4);
                guest.setItemSlot(ARMOR[i], piece);
            }
            guest.getAttribute(Attributes.MAX_HEALTH).setBaseValue(128);
            guest.setHealth(77);
            guest.getFoodData().setFoodLevel(14);
            guest.getFoodData().setSaturation(6.0f);
        });
        pair.signal("status41-ready");
        pair.await(context,"guest checked helper menus",mc->pair.has("status41-menu"));
        server.runOnServer(game -> {
            var guest=game.getPlayerList().getPlayerByName("StatusPeer");
            check(guest.getHealth()>0,"guest available");
            var menu=new CollectorEquipmentMenu(99,guest.getInventory());
            check(!menu.clickMenuButton(guest,15)&&!menu.clickMenuButton(guest,22),"server rejects removed toggles");
            guest.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.ABSORPTION,1200));
            guest.getFoodData().setSaturation(5);
            guest.getFoodData().setExhaustion(0);
        });
        context.waitTicks(35);
        server.runOnServer(game -> game.getPlayerList().getPlayerByName("StatusPeer").getFoodData().setSaturation(4));
        context.waitTicks(24);
        server.runOnServer(game -> game.getPlayerList().getPlayerByName("StatusPeer").getFoodData().setSaturation(3));
        pair.await(context,"guest saw absorption and saturation",mc->pair.has("status41-shown"));
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_STATUS41_OK health, armor, food, saturation and both helper sections");
    }

    static void guest(LegacyClientContext context,LanClientFixture pair) {
        pair.await(context,"received high HP, durability and food from server",mc->pair.has("status41-ready")&&mc.player!=null
                &&mc.player.getHealth()>=77&&mc.player.getMaxHealth()>=128&&mc.player.getFoodData().getFoodLevel()==14);
        context.runOnClient(mc->{mc.gui.getChat().clearMessages(false);mc.getToasts().clear();});
        context.waitTicks(8);
        context.takeScreenshot("hud41-damaged-armor");

        context.getInput().pressKey(GLFW.GLFW_KEY_C);
        context.waitForScreen(CollectorEquipmentScreen.class);
        var screen=context.computeOnClient(mc->(CollectorEquipmentScreen)mc.screen);
        click(context,163,142);
        context.runOnClient(mc->mc.getToasts().clear());
        context.takeScreenshot("hud41-helper-picker");
        click(context,170,160);
        context.runOnClient(mc->{
            Object helpers=field(screen,"helpers");
            check(!(boolean)field(helpers,"choosing")&&!(boolean)field(helpers,"abilities"),"skills section selected");
        });
        context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        click(context,163,142);
        click(context,315,160);
        context.runOnClient(mc->{
            Object helpers=field(screen,"helpers");
            check(!(boolean)field(helpers,"choosing")&&(boolean)field(helpers,"abilities"),"manage section selected");
        });
        context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        click(context,344,77);
        context.runOnClient(mc->mc.getToasts().clear());
        context.takeScreenshot("hud41-cinder-controls");
        context.runOnClient(mc->{
            var active=(CollectorEquipmentMenu)mc.player.containerMenu;
            check(active.tier(EquipmentSlot.CHEST)==4,"T4 chest screen stays open");
        });
        context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        pair.signal("status41-menu");
        pair.await(context,"received 4 extra health and saturation loss",mc->mc.player.getAbsorptionAmount()==4
                &&mc.player.getFoodData().getSaturationLevel()<=3);
        context.waitTicks(6);
        context.takeScreenshot("hud41-absorption-and-saturation");
        WikiNativeValidation.reviewFieldTables(context);
        pair.signal("status41-shown");
    }

    private static void click(LegacyClientContext context,int relativeX,int relativeY) {
        context.runOnClient(mc->{
            var screen=mc.screen;
            double scale=((Number)field(screen,"scale")).doubleValue();
            double x=(((Number)field(screen,"leftPos")).intValue()+relativeX)*scale;
            double y=(((Number)field(screen,"topPos")).intValue()+relativeY)*scale;
            screen.mouseClicked(x,y,0);
            screen.mouseReleased(x,y,0);
        });
        context.waitTicks(3);
    }

    private static Object field(Object target,String name) {
        for (Class<?> type=target.getClass();type!=null;type=type.getSuperclass()) {
            try {
                var field=type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(target);
            } catch (NoSuchFieldException ignored) {
            } catch (ReflectiveOperationException error) {
                throw new AssertionError(error);
            }
        }
        throw new AssertionError("Missing "+name);
    }

    private static void check(boolean condition,String label) {
        if (!condition) throw new AssertionError(label);
    }
}
