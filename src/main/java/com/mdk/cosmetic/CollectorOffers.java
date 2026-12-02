package com.mdk.cosmetic;



import java.util.ArrayList;

import java.util.List;

import java.util.regex.Pattern;

import net.minecraft.core.HolderLookup;

import net.minecraft.core.registries.BuiltInRegistries;

import net.minecraft.world.entity.EquipmentSlot;

import net.minecraft.world.item.*;



public final class CollectorOffers {

    public static final int EXCLUSIVE=0, MISC=1, ROULETTE_ONLY=2;

    private static final int COINS_PER_PURIFIED = 64;

    private static final int PREMIUM_PRICE = 48;

    private record Price(int coins,boolean purified) {

        int value(){return coins*(purified?COINS_PER_PURIFIED:1);}

        int rouletteWeight(){int value=value();return Math.max(1,1000/(value*value));}

        boolean salePurified(){return purified || coins * 2 >= COINS_PER_PURIFIED;}

        int saleCost(){

            if (purified) return coins >= PREMIUM_PRICE ? coins : Math.min(COINS_PER_PURIFIED,coins * 2);

            return salePurified() ? Math.ceilDiv(coins * 2,COINS_PER_PURIFIED) : coins * 2;

        }

    }

    private record Offer(String id,Item item,int count,Price price,int weight,int rare) {}

    private static final Price PRIZE_ONLY=new Price(0,false);

    private static final List<EquipmentSlot> ARMOR=List.of(EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET);

    private static final Pattern EXCLUDED=Pattern.compile(".*(spawn_egg|command_block|structure_block|structure_void|jigsaw|barrier|debug_stick|knowledge_book|player_head|bedrock|end_portal_frame|reinforced_deepslate|trial_spawner|vault|infested_.*)|light|air|spawner|enchanted_book|trial_key|ominous_trial_key|crafter|netherite_scrap|ancient_debris|netherite_ingot|netherite_block");

    private static final List<Offer> OFFERS=create();

    public static final int COUNT=OFFERS.size();

    private CollectorOffers(){}



    private static List<Offer> create(){

        var result=new ArrayList<Offer>();

        result.add(new Offer("greed_orb",MDKCosmetic.GREED_ORB.get(),1,coins(5),0,200));

        result.add(new Offer("productivity_orb",MDKCosmetic.PRODUCTIVITY_ORB.get(),1,coins(7),0,200));

        for(var entry:BuiltInRegistries.ITEM.entrySet()){

            var id=entry.getKey().identifier();var item=entry.getValue();String name=id.getPath();

            if(!id.getNamespace().equals("minecraft") || !item.isEnabled(net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS)

                    || item.components().has(net.minecraft.core.component.DataComponents.EQUIPPABLE) || item.components().has(net.minecraft.core.component.DataComponents.TOOL) || item instanceof BowItem || item instanceof CrossbowItem

                    || item instanceof TridentItem || item instanceof MaceItem || item instanceof ShieldItem || item instanceof FishingRodItem

                    || item instanceof ShearsItem || item instanceof FlintAndSteelItem || item instanceof BrushItem || item.components().has(net.minecraft.core.component.DataComponents.GLIDER)

                    || item instanceof BucketItem || item instanceof MinecartItem || item instanceof BoatItem || EXCLUDED.matcher(name).matches())continue;

            var price=price(name,item);

            int count=name.equals("goat_horn")||name.endsWith("shulker_box")||name.equals("nautilus_shell")||name.equals("ender_eye")

                    ?64:item.getDefaultInstance().getMaxStackSize();

            result.add(new Offer(name,item,count,price,item==Items.DRAGON_EGG?0:price.rouletteWeight(),0));

        }

        result.subList(2,result.size()).sort(java.util.Comparator.comparingInt((Offer o)->o.price.value()).thenComparing(Offer::id));

        for(int tier=1;tier<=4;tier++){

            int t=tier;

            for(var slot:ARMOR){

                var item=CollectorArmorTiers.piece(t,slot);

                var name="armor_t"+tier+"_"+slot.getSerializedName();

                result.add(new Offer(name,item,1,PRIZE_ONLY,0,new int[]{0,200,50,10,1}[tier]));

            }

        }

        result.add(new Offer("collector_pickaxe",MDKCosmetic.COLLECTOR_PICKAXE.get(),1,PRIZE_ONLY,0,200));

        result.add(new Offer("collector_sword",MDKCosmetic.COLLECTOR_SWORD.get(),1,PRIZE_ONLY,0,200));

        result.add(new Offer("collector_memory_core",MDKCosmetic.COLLECTOR_MEMORY_CORE_ITEM.get(),1,PRIZE_ONLY,0,200));

        result.add(new Offer("collector_backpack_death_vault",MDKCosmetic.COLLECTOR_BACKPACK_DEATH_VAULT.get(),1,PRIZE_ONLY,0,100));

        return List.copyOf(result);

    }



    private static Price coins(int count){return new Price(count,false);}

    private static Price purified(int count){return new Price(count,true);}

    private static Price price(String id,Item item){

        if(id.endsWith("_smithing_template"))return purified(10);

        if(id.endsWith("shulker_box"))return purified(20);

        if(id.endsWith("_head")||id.endsWith("_skull"))return purified(1);

        if(id.endsWith("anvil"))return coins(50);

        if(id.endsWith("bookshelf"))return coins(8);

        if(id.matches(".*(copper_block|cut_copper|chiseled_copper|copper_grate|copper_bulb|copper_door|copper_trapdoor).*"

                +"|(?:waxed_)?(?:exposed|weathered|oxidized)_copper"))return coins(40);

        var explicit=switch(id){

            case "blaze_powder","breeze_rod","fermented_spider_eye","firework_rocket","phantom_membrane"->coins(5);

            case "blaze_rod","brewing_stand","slime_block","redstone_block","honey_block"->coins(40);

            case "bone","firework_star"->coins(3);

            case "leather","brick","charcoal","chorus_fruit","coal","fire_charge","map",

                    "glistering_melon_slice","glow_item_frame","honeycomb","magma_cream"->coins(2);

            case "book","clock","compass","copper_ingot"->coins(4);

            case "echo_shard","ender_eye","nautilus_shell"->coins(12);

            case "end_crystal"->purified(4);

            case "experience_bottle"->coins(8);

            case "ghast_tear","heart_of_the_sea"->purified(2);

            case "goat_horn","emerald"->coins(10);

            case "recovery_compass","totem_of_undying"->coins(20);

            case "bone_block"->coins(27);

            case "cauldron"->coins(30);

            case "conduit"->purified(5);

            case "shulker_shell","diamond"->coins(32);

            case "lapis_ore","deepslate_lapis_ore"->coins(64);

            case "nether_star","enchanted_golden_apple"->purified(64);

            case "beacon"->purified(64);

            case "dragon_egg"->purified(64);

            case "dragon_breath"->purified(4);

            case "heavy_core"->purified(48);

            case "diamond_block"->purified(5);

            case "emerald_block","gold_block","raw_gold_block","lapis_block"->purified(2);

            case "diamond_ore","deepslate_diamond_ore","emerald_ore","deepslate_emerald_ore"->purified(2);

            case "iron_block","raw_iron_block"->coins(45);

            case "gold_ore","deepslate_gold_ore","gilded_blackstone"->coins(24);

            case "iron_ore","deepslate_iron_ore"->coins(16);

            case "copper_ore","deepslate_copper_ore","raw_copper_block","redstone_ore","deepslate_redstone_ore"->coins(12);

            case "raw_gold","gold_ingot","lapis_lazuli","ender_pearl","wind_charge"->coins(8);

            case "raw_iron","iron_ingot","golden_apple","obsidian","crying_obsidian","amethyst_shard"->coins(5);

            case "raw_copper","gunpowder","prismarine_shard","prismarine_crystals","glow_ink_sac",

                    "rabbit_foot","turtle_scute","armadillo_scute","glowstone_dust"->coins(4);

            case "slime_ball"->coins(7);

            case "jukebox","enchanting_table","ender_chest","respawn_anchor"->coins(48);

            case "lodestone"->purified(16);

            case "hopper","piston","sticky_piston","observer","comparator","dispenser","dropper","detector_rail",

                    "powered_rail","activator_rail","daylight_detector","blast_furnace","smoker","stonecutter","bell"->coins(16);

            case "sponge","wet_sponge"->coins(20);

            case "golden_carrot","cookie","baked_potato"->coins(2);

            default->null;

        };

        if(explicit!=null)return explicit;

        if(id.startsWith("music_disc_"))return id.matches("music_disc_(5|pigstep|relic|precipice|creator.*)")?purified(1):coins(16);

        if(id.endsWith("_pottery_sherd")||id.endsWith("_banner_pattern"))return coins(12);

        if(id.startsWith("cooked_"))return coins(2);

        if(id.matches("(.*glazed_terracotta|.*concrete|.*bricks.*|packed_mud|mud_brick.*)")&&!id.contains("nether")&&!id.contains("prismarine")&&!id.contains("blackstone")&&!id.contains("deepslate")&&!id.contains("stone_brick"))return coins(3);

        if(id.matches("ice|torch|soul_torch|redstone_torch|.*candle|.*campfire|jack_o_lantern")

                ||id.matches(".*(end_stone|prismarine|blackstone|nether_brick|shroomlight|froglight|lantern|glowstone|sea_lantern|redstone_lamp|coral_block|moss_block|_ice|magma_block).*"))return coins(4);

        if(id.matches(".*(glass|cobblestone|cobbled_deepslate).*|sand|red_sand|gravel|dirt|grass_block|pumpkin|carved_pumpkin|redstone"))return coins(1);

        if(id.matches(".*(log|wood|stem|hyphae|planks|wool|terracotta|concrete_powder|sandstone|deepslate|stone_brick).*|stone|netherrack|chiseled_stone_bricks|chiseled_deepslate"))return coins(2);

        if(item instanceof BlockItem&&id.endsWith("_ore"))return coins(8);

        return switch(item.getDefaultInstance().getRarity()){

            case EPIC->purified(4);

            case RARE->coins(24);

            case UNCOMMON->coins(8);

            default->coins(item instanceof BlockItem?2:1);

        };

    }

    private static Offer offer(int i){return OFFERS.get(Math.clamp(i,0,COUNT-1));}

    public static boolean purchasable(int i){return i>=0&&i<COUNT&&cost(i)>0;}

    public static boolean requiresMemory(int i){return false;}

    public static Item currency(int i){return CollectorGameSettings.shopCurrency(i,offer(i).price.salePurified(),baseCost(i));}

    public static boolean purifiedPrice(int i){return currency(i)==MDKCosmetic.PURIFIED_COLLECTOR_COIN.get();}

    public static int quantity(int i){return offer(i).count;}

    public static boolean bundled(int i){return quantity(i)>preview(i).getMaxStackSize();}

    public static int baseCost(int i){return offer(i).price.saleCost();}

    public static boolean basePurifiedPrice(int i){return offer(i).price.salePurified();}

    public static int cost(int i){return CollectorGameSettings.shopCost(i,baseCost(i),offer(i).price.salePurified());}

    public static int stress(int i){return Math.clamp(offer(i).price.coins,1,8);}

    public static int rarity(int i){return offer(i).rare;}

    public static int commonWeight(int i){return offer(i).weight;}

    public static int category(int i){return rarity(i)>0?cost(i)>0?EXCLUSIVE:ROULETTE_ONLY:MISC;}

    public static String id(int i){return offer(i).id;}

    public static int indexOfId(String id){for(int i=0;i<COUNT;i++)if(id(i).equals(id))return i;return -1;}

    public static Item product(int i){return offer(i).item;}

    public static ItemStack preview(int i){

        if(id(i).equals("collector_sword"))return CollectorSwordProgress.create();

        var stack=new ItemStack(product(i));

        stack.setCount(Math.min(quantity(i),stack.getMaxStackSize()));

        return stack;

    }

    public static ItemStack delivery(int i,HolderLookup.Provider registries){

        var stack=preview(i);

        if(stack.is(Items.GOAT_HORN))registries.lookupOrThrow(net.minecraft.core.registries.Registries.INSTRUMENT)

                .get(net.minecraft.world.item.Instruments.PONDER_GOAT_HORN)

                .ifPresent(instrument->stack.set(net.minecraft.core.component.DataComponents.INSTRUMENT, new net.minecraft.world.item.component.InstrumentComponent(instrument)));

        return stack.copyWithCount(quantity(i));

    }

    public static List<ItemStack> prizes(int i,int multiplier){return prizes(i,multiplier,null);}

    public static List<ItemStack> prizes(int i,int multiplier,HolderLookup.Provider registries){



        var stack=registries==null?preview(i):delivery(i,registries);

        var id=id(i);

        int quantity=id.matches("diamond|iron_ingot|gold_ingot")?16:quantity(i);

        stack.setCount(quantity*multiplier);

        return List.of(stack);

    }

    public static int visibleCount(int category,boolean memory){return count(category);}

    public static int count(int category){return (int)java.util.stream.IntStream.range(0,COUNT).filter(i->category(i)==category).count();}

    public static int indexAt(int category,int pos){return java.util.stream.IntStream.range(0,COUNT).filter(i->category(i)==category).skip(Math.max(0,pos)).findFirst().orElse(-1);}

}

