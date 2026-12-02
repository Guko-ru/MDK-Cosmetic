package com.mdk.cosmetic.jei;

import com.mdk.cosmetic.*;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.*;
import mezz.jei.api.recipe.category.IRecipeCategory;

final class PedestalCategory implements IRecipeCategory<PedestalCategory.Upgrade> {
    record Upgrade(String id,Component name,ItemStack input,ItemStack output,List<ItemStack> cost,int rank) {}
    static final RecipeType<Upgrade> TYPE=RecipeType.create(MDKCosmetic.MOD_ID,"runic_training",Upgrade.class);
    private final IDrawable icon,background;
    PedestalCategory(IGuiHelper gui) {
        icon=gui.createDrawableIngredient(VanillaTypes.ITEM_STACK,new ItemStack(CollectorWeaponPedestal.ITEM.get()));
        background=gui.createBlankDrawable(156,70);
    }
    static List<Upgrade> entries() {
        var result=new ArrayList<Upgrade>();
        for(int current:new int[]{0,25,50,100}) {
            int tier=RunicProgression.required(current+1);
            var sword=CollectorSwordProgress.create(tier);
            for(var branch:CollectorWeaponUpgrades.Branch.values()){
                var in=sword.copy();
                CollectorWeaponUpgrades.setLevel(in,branch,current);
                var out=in.copy();CollectorWeaponUpgrades.setLevel(out,branch,current+1);
                result.add(new Upgrade(branch.id()+"_"+current,Component.translatable(branch.key()),in,out,CollectorWeaponUpgrades.costs(in,branch),current+1));
            }
            for(var skill:PedestalSkills.Skill.values()) {
                int usable=Math.max(tier,skill.minTier());
                var in=CollectorSwordProgress.create(usable);
                if(!skill.applies(in)){
                    in=RunicProgression.tool(usable);
                    if(!skill.applies(in))for(var slot:List.of(EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET)){
                        in=new ItemStack(CollectorArmorTiers.piece(usable,slot));if(skill.applies(in))break;
                    }
                }
                PedestalSkills.setLevel(in,skill,current);
                var out=in.copy();PedestalSkills.setLevel(out,skill,current+1);
                result.add(new Upgrade(skill.key()+"_"+current,skill.title(),in,out,PedestalSkills.price(in,skill),current+1));
            }
        }
        for(int tier=1;tier<4;tier++){
            var in=RunicProgression.tool(tier);
            result.add(new Upgrade("calibration_"+tier,Component.translatable("pedestal.mdkcosmetic.calibrate"),in,RunicProgression.tool(tier+1),PedestalSkills.calibrationPrice(in),tier+1));
        }
        return result;
    }
    public RecipeType<Upgrade> getRecipeType(){return TYPE;}
    public Component getTitle(){return Component.translatable("block.mdkcosmetic.collector_weapon_pedestal");}
    public IDrawable getIcon(){return icon;}
    @Override public int getWidth() { return background.getWidth(); }
    @Override public int getHeight() { return background.getHeight(); }
    public Identifier getRegistryName(Upgrade u){return Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"runic_training/"+u.id);}
    public void setRecipe(IRecipeLayoutBuilder b,Upgrade u,IFocusGroup focuses){
        b.addSlot(RecipeIngredientRole.INPUT,6,35).addItemStack(u.input);
        for(int i=0;i<u.cost.size();i++)b.addSlot(RecipeIngredientRole.INPUT,37+i*21,35).addItemStack(u.cost.get(i));
        b.addSlot(RecipeIngredientRole.OUTPUT,130,35).addItemStack(u.output);
    }
    public void draw(Upgrade u,IRecipeSlotsView slots,GuiGraphics g,double mx,double my){
        var font=Minecraft.getInstance().font;
        g.drawString(font,u.name,4,5,0xff443047,false);
        g.drawString(font,Component.translatable("pedestal.mdkcosmetic.level",u.rank),4,18,0xff594455,false);
        g.drawString(font,"+",26,39,0xff7b5a4b,false);g.drawString(font,"→",109,39,0xff7b5a4b,false);
    }
}
