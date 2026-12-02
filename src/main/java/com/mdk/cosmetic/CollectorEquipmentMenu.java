package com.mdk.cosmetic;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Independent controls for each equipped tier. All mutations are checked against server equipment. */
public final class CollectorEquipmentMenu extends AbstractContainerMenu {
    public static final int BAG_SLOT=0,FUEL_SLOT=1,PLAYER_START=2;
    public static final int WIDTH=500,HEIGHT=308,INV_X=26,INV_Y=212,HOTBAR_Y=270,BAG_X=26,SPECIAL_Y=170,FUEL_X=166;
    private static final int FIRST_CHARGE_INDEX=37, DATA_COUNT=FIRST_CHARGE_INDEX+4;
    private static final EquipmentSlot[] ARMOR={EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET};
    private final Inventory inventory;
    private final SimpleContainer special;
    private final ContainerData settings;
    private boolean loading=true;
    public CollectorEquipmentMenu(int id,Inventory inv){
        super(MDKCosmetic.COLLECTOR_EQUIPMENT_MENU.get(),id);inventory=inv;
        settings=inv.player.level().isClientSide()?new SimpleContainerData(DATA_COUNT):new ContainerData(){
            @Override public int get(int i){return switch(i){
                case 0->CollectorEquipmentData.fearMode(inv.player);
                case 1->flagFor(inv.player,EquipmentSlot.HEAD)?1:0;
                case 2->flagFor(inv.player,EquipmentSlot.CHEST)?1:0;
                case 3->speedFor(inv.player);
                case 4->flagFor(inv.player,EquipmentSlot.FEET)?1:0;
                case 6,7,8,9->CollectorArmorTiers.tier(inv.player,ARMOR[i-6]);
                case 10->CollectorArmorTiers.count(inv.player,1);
                case 11->CollectorArmorTiers.count(inv.player,2);
                case 12->CollectorArmorTiers.count(inv.player,3);
                case 13->ArchonEffects.enabled(inv.player,"WaterBreathing")?1:0;
                case 14->ArchonEffects.enabled(inv.player,"AutoFeed")?1:0;
                case 15->ArchonEffects.enabled(inv.player,"IceSpikes")?1:0;
                case 16->ArchonEffects.enabled(inv.player,"IgnoreSlow")?1:0;
                case 17->ArchonEffects.value(inv.player,"FlightSpeed",ArchonEffects.maxSpeed(inv.player,EquipmentSlot.CHEST));
                case 18->ArchonEffects.jumpBlocks(inv.player);
                case 21->ArchonEffects.radius(inv.player);
                case 23->CollectorBackpackSkins.selected(inv.player);
                case 24->CollectorBackpackSkins.unlockedMask(inv.player);
                case 25->CollectorEquipmentData.get(inv.player,"BackpackSkinError");
                case 26->CollectorArmorTiers.count(inv.player,4);
                case 27->CinderEffects.reach(inv.player);case 28->CinderEffects.enabled(inv.player,"LavaVision")?1:0;
                case 31->CinderEffects.enabled(inv.player,"FireImmunity")?1:0;case 32->CinderEffects.swim(inv.player);
                case 33->CinderEffects.enabled(inv.player,"LavaWalk")?1:0;case 34->CinderEffects.enabled(inv.player,"SwimBoost")?1:0;
                case 35->CinderEffects.enabled(inv.player,"WaterWalk")?1:0;
                case 36->CollectorAdmin.available(inv.player)?1:0;
                case 37,38,39,40->(CollectorArmorFuel.remaining(inv.player,i-FIRST_CHARGE_INDEX+1)+19)/20;
                default->0;};}
            @Override public void set(int i,int value){}
            @Override public int getCount(){return DATA_COUNT;}
        };
        special=new SimpleContainer(2){@Override public void setChanged(){super.setChanged();if(!loading&&!inv.player.level().isClientSide()){
            CollectorEquipmentData.setBackpack(inv.player,getItem(0));CollectorEquipmentData.setFuel(inv.player,getItem(1));}}};
        if(!inv.player.level().isClientSide()){special.setItem(0,CollectorEquipmentData.backpack(inv.player));special.setItem(1,CollectorEquipmentData.fuel(inv.player));}
        loading=false;
        addSlot(new Slot(special,0,BAG_X,SPECIAL_Y){@Override public boolean mayPlace(ItemStack s){return s.getItem() instanceof CollectorBackpackItem;}@Override public int getMaxStackSize(){return 1;}});
        addSlot(new Slot(special,1,FUEL_X,SPECIAL_Y){
            @Override public boolean isActive(){return fuelSlotVisible();}
            @Override public boolean mayPlace(ItemStack s){return acceptsFuel(s);}
        });
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(inv,9+row*9+col,INV_X+col*18,INV_Y+row*18));
        for(int col=0;col<9;col++)addSlot(new Slot(inv,col,INV_X+col*18,HOTBAR_Y));
        addDataSlots(settings);
    }
    public boolean isAdmin(){return settings.get(36)!=0;}
    private static String key(EquipmentSlot slot,int tier){if(tier>=3)return "T"+tier+switch(slot){case HEAD->"NightVision";case CHEST->"Flight";case LEGS->"Speed";case FEET->"NoFall";default->throw new IllegalArgumentException();};return switch(slot){
        case HEAD->tier==1?"T1WaterBreathing":"NightVision";
        case CHEST->tier==1?"T1IceSpikes":"Flight";
        case LEGS->tier==1?"T1Speed":"Speed";
        case FEET->tier==1?"T1WaterWalking":"NoFall";
        default->throw new IllegalArgumentException();};}
    private static boolean flagFor(Player p,EquipmentSlot s){int t=CollectorArmorTiers.tier(p,s);return t==1?CollectorEquipmentData.t1Flag(p,key(s,t).substring(2)):t>=2&&CollectorEquipmentData.flag(p,key(s,t));}
    private static int speedFor(Player p){int t=CollectorArmorTiers.tier(p,EquipmentSlot.LEGS);return t==1?CollectorEquipmentData.t1Speed(p):t>=3?ArchonEffects.value(p,"Speed",ArchonEffects.maxSpeed(p,EquipmentSlot.LEGS)):Math.clamp(CollectorEquipmentData.get(p,"Speed"),0,10);}
    public int reach(){return settings.get(27);}public boolean lavaVision(){return settings.get(28)!=0;}
    public boolean fireImmunity(){return settings.get(31)!=0;}public int swimSpeed(){return settings.get(32);}
    public boolean lavaWalk(){return settings.get(33)!=0;}public boolean swimBoost(){return settings.get(34)!=0;}
    public int backpackSkinError(){return settings.get(25);}
    public int backpackSkin(){return settings.get(23);}
    public int skinUnlocks(){return settings.get(24);}
    public boolean rocketUnlocked(){return (skinUnlocks() & (1 << 4)) != 0;}
    public int tier(EquipmentSlot s){for(int i=0;i<4;i++)if(ARMOR[i]==s)return settings.get(6+i);return 0;}
    public int count(int tier){return settings.get(tier==1?10:tier==2?11:tier==4?26:12);}
    public int fearMode(){return settings.get(0);}public boolean nightVision(){return settings.get(1)!=0;}
    public boolean flight(){return settings.get(2)!=0;}public int speed(){return settings.get(3);}
    public boolean noFall(){return settings.get(4)!=0;}
    public boolean waterBreathing(){return settings.get(13)!=0;}public boolean autoFeed(){return settings.get(14)!=0;}
    public boolean iceSpikes(){return settings.get(15)!=0;}public boolean ignoreSlow(){return settings.get(16)!=0;}
    public int flightSpeed(){return settings.get(17);}public int jump(){return settings.get(18);}
    public boolean cinderWaterWalk(){return settings.get(35)!=0;}
    public int radius(){return settings.get(21);}
    public boolean fullArmor(){return count(2)+count(3)+count(4)==4;}public boolean helmet(){return tier(EquipmentSlot.HEAD)>0;}
    public boolean chest(){return tier(EquipmentSlot.CHEST)>0;}public boolean legs(){return tier(EquipmentSlot.LEGS)>0;}
    public boolean boots(){return tier(EquipmentSlot.FEET)>0;}
    public ItemStack armorStack(EquipmentSlot s){int t=tier(s);var stack=inventory.player.getItemBySlot(s);if(t==0)return stack;return CollectorArmorTiers.tier(stack,s)==t?stack:new ItemStack(CollectorArmorTiers.piece(t,s));}
    public ItemStack equipped(){return special.getItem(0);}public ItemStack fuelStack(){return special.getItem(1);}
    public int fuelSeconds(int tier){return tier>=1&&tier<=4?settings.get(FIRST_CHARGE_INDEX+tier-1):0;}
    public boolean fuelSlotVisible(){return !fuelStack().isEmpty()||armorTierPresent(1)||armorTierPresent(2)||armorTierPresent(3)||armorTierPresent(4);}
    private boolean armorTierPresent(int tier){
        for(var slot:ARMOR){
            int worn=inventory.player.level().isClientSide()?tier(slot):CollectorArmorTiers.tier(inventory.player,slot);
            if(worn==tier)return true;
        }
        return false;
    }
    private boolean acceptsFuel(ItemStack stack){
        for(int tier=1;tier<=4;tier++)if(armorTierPresent(tier)&&stack.is(CollectorArmorFuel.currency(tier)))return true;
        return false;
    }
    boolean consumeFuel(Item currency){
        var stack=fuelStack();if(!stack.is(currency))return false;
        stack.shrink(1);special.setChanged();return true;
    }
    @Override public boolean clickMenuButton(Player p,int button){
        if(!stillValid(p))return false;
        if(button>=100&&button<=140||button==3||button==4){
            int tier=CollectorArmorTiers.tier(p,EquipmentSlot.LEGS);if(tier==0)return false;
            int maximum=tier==4?40:tier==3?20:10;if(button>=100&&button-100>maximum)return false;
            int next=button>=100?button-100:Math.clamp(speedFor(p)+(button==3?1:-1),0,maximum);
            CollectorEquipmentData.set(p,key(EquipmentSlot.LEGS,tier),next);
        }else if(button==1||button==2||button==5){
            var slot=button==1?EquipmentSlot.HEAD:button==2?EquipmentSlot.CHEST:EquipmentSlot.FEET;int tier=CollectorArmorTiers.tier(p,slot);if(tier==0)return false;
            CollectorEquipmentData.flag(p,key(slot,tier),!flagFor(p,slot));
        }else if(button>=10&&button<=13){
            EquipmentSlot slot=switch(button){case 10,11->EquipmentSlot.HEAD;case 12->EquipmentSlot.CHEST;default->EquipmentSlot.LEGS;};
            if(!ArchonEffects.wears(p,slot))return false;
            String setting=switch(button){case 10->"WaterBreathing";case 11->"AutoFeed";case 12->"IceSpikes";default->"IgnoreSlow";};
            CollectorEquipmentData.flag(p,ArchonEffects.setting(p,setting),!ArchonEffects.enabled(p,setting));
        }else if(button>=200&&button<=240){
            if(!ArchonEffects.wears(p,EquipmentSlot.CHEST)||button-200>ArchonEffects.maxSpeed(p,EquipmentSlot.CHEST))return false;CollectorEquipmentData.set(p,ArchonEffects.setting(p,"FlightSpeed"),button-200);
        }else if(button>=301&&button<=308){
            if(!ArchonEffects.wears(p,EquipmentSlot.FEET))return false;CollectorEquipmentData.set(p,ArchonEffects.setting(p,"Jump"),button-300);
        }else if(button>=401&&button<=420){
            if(!(CollectorArmorTiers.fullSet(p,3)||CollectorArmorTiers.fullSet(p,4)))return false;CollectorEquipmentData.set(p,ArchonEffects.setting(p,"Radius"),button-400);
        }else if(button==20||(button>=23&&button<=26)){
            EquipmentSlot part=button==20?EquipmentSlot.HEAD:button==23||button==24?EquipmentSlot.LEGS:EquipmentSlot.FEET;
            if(!CinderEffects.wears(p,part))return false;String name=switch(button){case 20->"LavaVision";case 23->"FireImmunity";case 24->"SwimBoost";case 25->"LavaWalk";default->"WaterWalk";};CollectorEquipmentData.flag(p,"T4"+name,!CinderEffects.enabled(p,name));
        }else if(button>=500&&button<=590){if(!CinderEffects.wears(p,EquipmentSlot.HEAD))return false;CollectorEquipmentData.set(p,"T4Reach",10+button-500);
        }else if(button>=600&&button<=640){if(!CinderEffects.wears(p,EquipmentSlot.LEGS))return false;CollectorEquipmentData.set(p,"T4SwimSpeed",button-600);
        }else return false;
        broadcastChanges();return true;
    }
    @Override public ItemStack quickMoveStack(Player p,int index){
        if(index<0||index>=slots.size())return ItemStack.EMPTY;var slot=slots.get(index);if(!slot.hasItem()||!slot.isActive())return ItemStack.EMPTY;
        var moving=slot.getItem();var original=moving.copy();
        if(index<PLAYER_START){if(!moveItemStackTo(moving,PLAYER_START,slots.size(),true))return ItemStack.EMPTY;}
        else if(moving.getItem() instanceof CollectorBackpackItem&&equipped().isEmpty()){if(!moveItemStackTo(moving,0,1,false))return ItemStack.EMPTY;}
        else if(acceptsFuel(moving)&&fuelStack().getCount()<64){if(!moveItemStackTo(moving,1,2,false))return ItemStack.EMPTY;}
        else return ItemStack.EMPTY;
        if(moving.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();special.setChanged();return original;
    }
    @Override public boolean stillValid(Player p){return p.isAlive();}
}
