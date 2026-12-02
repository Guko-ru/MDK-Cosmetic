package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;

@net.neoforged.neoforge.gametest.GameTestHolder("mdkcosmetic_validation")
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class ResonanceServerTests {
    @GameTest(template="empty") public static void ordinaryEquipmentHasNoTierControlsAndT2AcceptsCoins(GameTestHelper h){
        var p=h.makeMockPlayer(GameType.SURVIVAL);p.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.TURTLE_HELMET));
        p.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Items.DIAMOND_CHESTPLATE));p.setItemSlot(EquipmentSlot.LEGS,new ItemStack(Items.DIAMOND_LEGGINGS));p.setItemSlot(EquipmentSlot.FEET,new ItemStack(Items.DIAMOND_BOOTS));
        var menu=new CollectorEquipmentMenu(1,p.getInventory());
        if(!menu.armorStack(EquipmentSlot.HEAD).is(Items.TURTLE_HELMET)||!menu.armorStack(EquipmentSlot.CHEST).is(Items.DIAMOND_CHESTPLATE))throw new AssertionError("Untiered equipped items must remain visible to the UI");
        for(int action:new int[]{0,1,2,3,4,5,110})if(menu.clickMenuButton(p,action))throw new AssertionError("Ordinary equipment cannot acquire tier abilities through forged buttons");
        if(menu.getSlot(1).isActive())throw new AssertionError("Ordinary equipment has no active fuel slot");
        p.setItemSlot(EquipmentSlot.CHEST,new ItemStack(MDKCosmetic.COLLECTOR_CHESTPLATE.get()));
        if(menu.getSlot(1).mayPlace(new ItemStack(MDKCosmetic.POWER_ESSENCE.get()))||!menu.getSlot(1).mayPlace(new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get())))throw new AssertionError("T2 accepts collector coins only");
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_RESONANCE_SERVER_OK: untiered equipment visible, tier abilities isolated, T2 uses collector coins");h.succeed();
    }
}
