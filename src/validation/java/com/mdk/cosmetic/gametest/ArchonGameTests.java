package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.core.component.DataComponents;

@net.neoforged.neoforge.gametest.GameTestHolder("mdkcosmetic_validation")
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class ArchonGameTests {
    private static final EquipmentSlot[] SLOTS={EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET};
    private static void check(boolean value,String why){if(!value)throw new AssertionError(why);}
    @GameTest(template="empty") public static void tierThreeHasRealImprovedNativeStats(GameTestHelper h){
        int[] expected={6,10,8,6};int total=0;
        for(int i=0;i<4;i++){
            var slot=SLOTS[i];var stack=new ItemStack(CollectorArmorTiers.piece(3,slot));var old=new ItemStack(CollectorArmorTiers.piece(2,slot));double[] defense={0},tough={0},knock={0};
            stack.forEachModifier(slot,(attribute,modifier)->{if(attribute.equals(Attributes.ARMOR))defense[0]+=modifier.amount();if(attribute.equals(Attributes.ARMOR_TOUGHNESS))tough[0]+=modifier.amount();if(attribute.equals(Attributes.KNOCKBACK_RESISTANCE))knock[0]+=modifier.amount();});
            check(defense[0]==expected[i]&&tough[0]==6&&Math.abs(knock[0]-.15)<1e-6,"Every T3 piece needs its real native improved stats");total+=expected[i];
            check(stack.getMaxDamage()*5==old.getMaxDamage()*6,"T3 must have twenty percent more durability");
            check(stack.get(DataComponents.ITEM_NAME).getStyle().getColor().getValue()==0xFFAA00,"All T3 names must be gold");
            check(CollectorArmorTiers.tier(stack,slot)==3&&((ArmorItem)stack.getItem()).getEquipmentSlot()==slot,"Distinct native armor type and tier");
        }
        check(total==30&&Attributes.ARMOR.value().sanitizeValue(total)==30,"Full T3 defense must work within the unchanged native attribute range");h.succeed();
    }
    @GameTest(template="empty") public static void tierThreeControlsAndRealSmithingTemplatesWork(GameTestHelper h){
        var p=h.makeMockPlayer(GameType.SURVIVAL);for(var slot:SLOTS)p.setItemSlot(slot,new ItemStack(CollectorArmorTiers.piece(3,slot)));
        var menu=new CollectorEquipmentMenu(1,p.getInventory());check(menu.count(3)==4&&menu.count(2)==0&&menu.fullArmor()&&menu.getSlot(1).isActive(),"Three-tier synchronization and original fuel slot must recognize T3");
        check(!menu.clickMenuButton(p,0),"Legacy fear selector is disabled after transfer to the pedestal");
        for(int id:new int[]{1,2,110,5})check(menu.clickMenuButton(p,id),"Advanced armor controls must accept T3: "+id);
        check(CollectorEquipmentData.flag(p,"T3NightVision")&&CollectorEquipmentData.flag(p,"T3Flight")&&CollectorEquipmentData.get(p,"T3Speed")==10&&CollectorEquipmentData.flag(p,"T3NoFall"),"T3 must retain T2 abilities without acquiring T1 settings");
        for(var slot:SLOTS){
            var input=new net.minecraft.world.item.crafting.SmithingRecipeInput(new ItemStack(Items.SENTRY_ARMOR_TRIM_SMITHING_TEMPLATE),new ItemStack(CollectorArmorTiers.piece(3,slot)),new ItemStack(Items.DIAMOND));
            var recipe=h.getLevel().getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.SMITHING,input,h.getLevel());check(recipe.isPresent()&&recipe.get().value().assemble(input,h.getLevel().registryAccess()).has(DataComponents.TRIM),"Every volumetric T3 piece accepts native smithing trims");
        }
        p.setItemSlot(EquipmentSlot.CHEST,new ItemStack(MDKCosmetic.COLLECTOR_CHESTPLATE.get()));check(menu.fullArmor()&&menu.count(3)==3&&menu.count(2)==1,"Mixed advanced T2/T3 retains the advanced set controls");
        p.setItemSlot(EquipmentSlot.CHEST,new ItemStack(MDKCosmetic.SHARD_GUARD_CHESTPLATE.get()));check(!menu.fullArmor()&&menu.getSlot(1).isActive(),"T1 supports fuel in a mixed set and cannot inherit advanced fear");
        check(CollectorOffers.COUNT>500 && CollectorOffers.count(CollectorOffers.EXCLUSIVE)==2,"Vanilla catalogue and the two special orbs");
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_ARCHON_SERVER_OK: native T3 defense 30, toughness 6, resistance .15, durability +20 percent, gold names, three-tier controls and all smithing recipes verified");h.succeed();
    }
}
