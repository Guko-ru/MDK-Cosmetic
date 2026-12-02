package com.mdk.cosmetic.gametest;
import com.mdk.cosmetic.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import java.util.*;

@net.neoforged.neoforge.gametest.GameTestHolder("mdkcosmetic_validation")
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class MachineGameTests {
    private static void check(boolean v,String why){if(!v)throw new AssertionError(why);}
    private static final EquipmentSlot[] SLOTS={EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET};
    static void gear(net.minecraft.world.entity.player.Player p,int tier){for(var s:SLOTS)p.setItemSlot(s,new ItemStack(CollectorArmorTiers.piece(tier,s)));}
    static void build(net.minecraft.server.level.ServerLevel l,BlockPos c,boolean memory){
        for(int x=-1;x<=1;x++)for(int y=-1;y<=1;y++)for(int z=-1;z<=1;z++)l.setBlock(c.offset(x,y,z),MDKCosmetic.COLLECTOR_CASING.get().defaultBlockState(),3);
        l.setBlock(c,MDKCosmetic.COLLECTOR_SOUL_STORAGE.get().defaultBlockState(),3);l.setBlock(c.north(),MDKCosmetic.COLLECTOR_LINK.get().defaultBlockState().setValue(CollectorLinkBlock.FACING,Direction.NORTH),3);
        if(memory)upgrade(l,c);
    }
    static void upgrade(net.minecraft.server.level.ServerLevel l,BlockPos c){for(int x=-2;x<=2;x++)for(int y=-2;y<=2;y++)for(int z=-2;z<=2;z++){var pos=c.offset(x,y,z);if(x==0&&y==-2&&z==0)l.setBlock(pos,MDKCosmetic.COLLECTOR_MEMORY_CORE.get().defaultBlockState(),3);else if(CollectorMemoryStructure.isCasing(x,y,z))l.setBlock(pos,MDKCosmetic.COLLECTOR_MEMORY_CASING.get().defaultBlockState(),3);else if(CollectorMemoryStructure.isOpenSpace(x,y,z))l.setBlock(pos,Blocks.AIR.defaultBlockState(),3);}}
    @GameTest(template="empty") public static void helperRoutesBranchAndKeepPurchasedProgress(GameTestHelper h){
        var tag=new net.minecraft.nbt.CompoundTag();
        tag.putBoolean("Core",true);
        for(int branch=0;branch<4;branch++){
            int size=0;
            for(int repeat=0;repeat<HelperSkills.total(branch);repeat++){
                var available=new java.util.ArrayList<HelperSkills.Node>();
                for(var node:HelperSkills.nodes(branch))if(HelperSkills.available(tag,branch,node.id()))available.add(node);
                if(available.isEmpty())break;
                for(var node:available){HelperSkills.acquire(tag,branch,node.id());size++;}
            }
            check(size==HelperSkills.total(branch),"Every node in helper "+branch+" can be reached");
        }
        var fork=new net.minecraft.nbt.CompoundTag();
        fork.putBoolean("Core",true);
        HelperSkills.acquire(fork,0,0);
        check(HelperSkills.available(fork,0,60)&&HelperSkills.available(fork,0,80),"Mining and logging open independently");
        HelperSkills.acquire(fork,0,60);
        check(HelperSkills.available(fork,0,61)&&HelperSkills.available(fork,0,66),"Ore mining and Silk Touch are separate lanes");
        HelperSkills.acquire(fork,0,61);
        check(!HelperSkills.has(fork,0,67),"Mining iron does not unlock Silk Touch for iron");
        var old=new net.minecraft.nbt.CompoundTag();
        old.putBoolean("Core",true);
        old.putLong("Skills3",15L|(1L<<28)|(1L<<29));
        check(HelperSkills.rank(old,3,2)==2&&HelperSkills.has(old,3,28)&&HelperSkills.has(old,3,29),
                "A saved Phantom retains access to containers");
        h.succeed();
    }
    @GameTest(template="empty") public static void visualModelsRemainSolidAndPacketsNeverContainStorage(GameTestHelper h){
        var pos=h.absolutePos(new BlockPos(1,2,1));for(var block:List.of(MDKCosmetic.COLLECTOR_CASING.get(),MDKCosmetic.COLLECTOR_SOUL_STORAGE.get(),MDKCosmetic.COLLECTOR_LINK.get(),MDKCosmetic.COLLECTOR_MEMORY_CASING.get(),MDKCosmetic.COLLECTOR_MEMORY_CORE.get(),MDKCosmetic.COLLECTOR_METEOR_BLOCK.get())){
            var s=block.defaultBlockState();check(!s.canOcclude()&&!s.getCollisionShape(h.getLevel(),pos).isEmpty(),"Transparent mechanical modules retain their original solid collision");
        }
        var state=MDKCosmetic.COLLECTOR_MEMORY_CORE.get().defaultBlockState();var core=new CollectorMemoryCoreBlockEntity(pos,state);core.setLevel(h.getLevel());core.deposit(new ItemStack(Items.DIAMOND,23));
        var tag=core.getUpdateTag(h.getLevel().registryAccess());check(tag.contains("VisualResonance")&&!tag.contains("CollectorMemory")&&!tag.contains("Entries")&&!tag.contains("RouletteAccounts"),"Tracking packets contain only visual state, never stored items or personal spin balances");
        h.succeed();
    }
    @GameTest(template="empty") public static void ownerPaletteWeightedColorsAndPortableMemoryPersist(GameTestHelper h){
        var p=net.neoforged.neoforge.common.util.FakePlayerFactory.get(h.getLevel(),new com.mojang.authlib.GameProfile(UUID.randomUUID(),"machine-owner"));gear(p,3);var other=net.neoforged.neoforge.common.util.FakePlayerFactory.get(h.getLevel(),new com.mojang.authlib.GameProfile(UUID.randomUUID(),"machine-other"));gear(other,1);
        var pos=h.absolutePos(new BlockPos(1,2,1));var core=new CollectorMemoryCoreBlockEntity(pos,MDKCosmetic.COLLECTOR_MEMORY_CORE.get().defaultBlockState());core.setLevel(h.getLevel());
        check(core.resonance().dominant()==0xFFFFFF&&!core.resonance().linked(),"Unlinked memory uses white particles");
        check(core.resonance().bind(p)&&core.resonance().dominant()==0xFFAA00,"First binder's actual gold T3 names define resonance");
        check(!core.resonance().bind(other)&&!core.resonance().updateFrom(other)&&core.resonance().owner().equals(p.getUUID()),"Other observers and later backpack links cannot replace the visual owner");
        gear(p,2);p.setItemSlot(EquipmentSlot.HEAD,new ItemStack(MDKCosmetic.SHARD_GUARD_HELMET.get()));p.setItemSlot(EquipmentSlot.FEET,new ItemStack(MDKCosmetic.ARCHON_BOOTS.get()));core.resonance().updateFrom(p);
        int purple=CollectorResonanceData.nameColor(new ItemStack(MDKCosmetic.COLLECTOR_CHESTPLATE.get()));check(core.resonance().weight(purple)==.5&&core.resonance().weight(0x55FFFF)==.25&&core.resonance().weight(0xFFAA00)==.25,"Mixed armor contributes one vote per occupied slot");
        core.deposit(new ItemStack(Items.DIAMOND,17));var saved=core.exportMemory(h.getLevel().registryAccess());var copy=new CollectorMemoryCoreBlockEntity(pos,core.getBlockState());copy.setLevel(h.getLevel());copy.importMemory(saved,h.getLevel().registryAccess());
        check(copy.identity().equals(core.identity())&&copy.resonance().owner().equals(p.getUUID())&&copy.resonance().weight(purple)==.5&&copy.view(0).getCount()==17,"Portable memory retains its identity, items, owner and color votes");
        var old=saved.copy();old.remove("VisualResonance");copy.importMemory(old,h.getLevel().registryAccess());check(!copy.resonance().linked()&&copy.resonance().dominant()==0xFFFFFF&&copy.view(0).getCount()==17,"Legacy memories migrate without losing contents");h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=180) public static void pricedShopOrdersUseCorrectCurrencyAndDelivery(GameTestHelper h){
        String removed="trial_key ominous_trial_key crafter netherite_scrap ancient_debris netherite_ingot netherite_block";
        for(var id:removed.split(" "))check(CollectorOffers.indexOfId(id)==-1,"Removed offer "+id);
        var prices=Map.ofEntries(
                Map.entry("blaze_powder",10),Map.entry("bone",6),Map.entry("leather",4),
                Map.entry("book",8),Map.entry("breeze_rod",10),Map.entry("brick",4),Map.entry("charcoal",4),
                Map.entry("chorus_fruit",4),Map.entry("coal",4),Map.entry("clock",8),Map.entry("compass",8),
                Map.entry("copper_ingot",8),Map.entry("echo_shard",24),Map.entry("ender_eye",24),Map.entry("experience_bottle",16),
                Map.entry("fermented_spider_eye",10),Map.entry("firework_rocket",10),Map.entry("fire_charge",4),Map.entry("map",4),
                Map.entry("firework_star",6),Map.entry("glistering_melon_slice",4),Map.entry("glow_item_frame",4),Map.entry("goat_horn",20),
                Map.entry("emerald",20),Map.entry("honeycomb",4),Map.entry("magma_cream",4),Map.entry("nautilus_shell",24),
                Map.entry("phantom_membrane",10),Map.entry("recovery_compass",40),Map.entry("totem_of_undying",40),
                Map.entry("bookshelf",16),Map.entry("chiseled_bookshelf",16),Map.entry("bone_block",54),
                Map.entry("cauldron",60),Map.entry("greed_orb",10),Map.entry("productivity_orb",14));
        prices.forEach((id,cost)->{
            int offer=CollectorOffers.indexOfId(id);
            check(offer>=0&&CollectorOffers.cost(offer)==cost&&CollectorOffers.currency(offer)==MDKCosmetic.CHARGED_POWER_ESSENCE.get(),
                    "Correct ordinary price for "+id);
            check(CollectorOffers.quantity(offer)==(id.equals("totem_of_undying")||id.endsWith("_orb")?1:64),"Correct quantity for "+id);
        });
        Map.ofEntries(Map.entry("end_crystal",8),Map.entry("ghast_tear",4),Map.entry("heart_of_the_sea",4),
                Map.entry("netherite_upgrade_smithing_template",20),Map.entry("sentry_armor_trim_smithing_template",20),
                Map.entry("conduit",10),Map.entry("creeper_head",2),Map.entry("wither_skeleton_skull",2),Map.entry("red_shulker_box",40),
                Map.entry("shulker_box",40),Map.entry("nether_star",64),Map.entry("enchanted_golden_apple",64),
                Map.entry("heavy_core",48),Map.entry("dragon_egg",64),Map.entry("beacon",64),Map.entry("diamond",1),
                Map.entry("shulker_shell",1),Map.entry("lapis_ore",2),Map.entry("blaze_rod",2),Map.entry("anvil",2),
                Map.entry("damaged_anvil",2),Map.entry("chipped_anvil",2),Map.entry("waxed_oxidized_cut_copper_stairs",2),
                Map.entry("brewing_stand",2)).forEach((id,cost)->{
            int offer=CollectorOffers.indexOfId(id);
            check(offer>=0&&CollectorOffers.cost(offer)==cost&&CollectorOffers.currency(offer)==MDKCosmetic.PURIFIED_COLLECTOR_COIN.get()
                            &&CollectorOffers.quantity(offer)==64,"Correct purified stack price for "+id);
        });
        var level=h.getLevel();var center=h.absolutePos(new BlockPos(2,5,2));build(level,center,true);
        h.runAfterDelay(20,()->{
            var link=(CollectorLinkBlockEntity)level.getBlockEntity(center.north());
            var p=net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,
                    new com.mojang.authlib.GameProfile(UUID.randomUUID(),"shop-order"));
            p.setGameMode(GameType.SURVIVAL);p.setPos(center.getX()+.5,center.getY(),center.getZ()-2.5);
            link.memoryCore().access().placedBy(p);
            var menu=new CollectorLinkMenu(1,p.getInventory(),link,link.data,link);
            int offer=CollectorOffers.indexOfId("red_shulker_box");
            check(link.isActive()&&menu.clickMenuButton(p,offer),"Shop selects the purified bundle");
            link.setItem(0,new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(),64));
            h.runAfterDelay(45,()->{
                check(!link.canCompleteTrade()&&link.getItem(1).isEmpty(),"Ordinary coins cannot pay a purified price");
                link.setItem(0,new ItemStack(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get(),41));
                h.runAfterDelay(45,()->{
                    check(link.canCompleteTrade()&&link.getItem(1).getCount()==1,"Shop preview uses a legal single-box stack");
                    menu.clicked(1,0,net.minecraft.world.inventory.ClickType.PICKUP,p);
                    var memory=link.memoryCore();
                    check(link.getItem(0).getCount()==1&&memory!=null&&memory.countAt(0)==64
                            &&memory.view(0).is(Items.RED_SHULKER_BOX)&&memory.view(0).getCount()==1,"Pays once and deposits 64 individually stackable boxes");
                    menu.clicked(1,0,net.minecraft.world.inventory.ClickType.PICKUP,p);
                    check(memory.countAt(0)==64&&link.getItem(0).getCount()==1,"Repeated output click cannot duplicate");
                    org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHOP_PRICES_OK requested prices, currencies, exclusions, and legal 64-unit bundle delivery");
                    h.succeed();
                });
            });
        });
    }
    @GameTest(template="empty") public static void controllerMawTracksMultipleMenusAndClientInterpolation(GameTestHelper h){
        var pos=h.absolutePos(new BlockPos(1,2,1));h.getLevel().setBlock(pos,MDKCosmetic.COLLECTOR_LINK.get().defaultBlockState(),3);var link=(CollectorLinkBlockEntity)h.getLevel().getBlockEntity(pos);var p=net.neoforged.neoforge.common.util.FakePlayerFactory.get(h.getLevel(),new com.mojang.authlib.GameProfile(UUID.randomUUID(),"maw-first"));var q=net.neoforged.neoforge.common.util.FakePlayerFactory.get(h.getLevel(),new com.mojang.authlib.GameProfile(UUID.randomUUID(),"maw-second"));
        var a=new CollectorLinkMenu(1,p.getInventory(),link,link.data,link);var b=new CollectorLinkMenu(2,q.getInventory(),link,link.data,link);check(link.viewerCount()==2&&link.getUpdateTag(h.getLevel().registryAccess()).getInt("MechanicalViewers")==2,"Both real menu constructors open the same maw");a.removed(p);check(link.viewerCount()==1,"One closing viewer cannot close another player's maw");b.removed(q);check(link.viewerCount()==0,"Last viewer closes the maw");
        var tag=new net.minecraft.nbt.CompoundTag();tag.putInt("MechanicalViewers",1);link.handleUpdateTag(tag,h.getLevel().registryAccess());for(int i=0;i<10;i++)CollectorLinkBlockEntity.clientTick(link);check(link.mouth(1)==1,"Jaw animation reaches its open pose");tag.putInt("MechanicalViewers",0);link.handleUpdateTag(tag,h.getLevel().registryAccess());for(int i=0;i<10;i++)CollectorLinkBlockEntity.clientTick(link);check(link.mouth(1)==0,"Jaw animation closes smoothly after the last viewer");
        check(!link.getUpdateTag(h.getLevel().registryAccess()).contains("Items"),"Maw packets do not expose trade slots");org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_MACHINE_SERVER_OK: solid transparent modules, actual backpack binding, owner-only weighted palette, private packets, portable/legacy memory and multi-viewer articulated maw verified");h.succeed();
    }
}
