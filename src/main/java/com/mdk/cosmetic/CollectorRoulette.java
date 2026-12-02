package com.mdk.cosmetic;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

/** One server-owned prize table, shared by the draw and its odds display. */
public final class CollectorRoulette {
    public static final int QUERY=0, BUY_ONE=1, BUY_TEN=2, SPIN_ONE=3, SPIN_TEN=4, CLOSE=5;
    public static final int OK=0, MEMORY_REQUIRED=1, NO_COINS=2, NO_SPINS=3, MEMORY_FULL=4, BUSY=5, CREDIT_LIMIT=6, INVALID=7;
    public static final int MAX_CREDITS=100_000;
    public static final int DOUBLE_PERCENT=5;
    private static final int TICKETS=800_000;
    private static final int[] PRIZE_OFFERS=java.util.stream.IntStream.range(0,CollectorOffers.COUNT)
            .filter(CollectorRoulette::eligible).toArray();
    private static final int[] VANILLA=java.util.stream.IntStream.range(0,CollectorOffers.COUNT)
            .filter(i->CollectorOffers.commonWeight(i)>0).toArray();
    private static final int[] MOD_PRIZES=java.util.stream.IntStream.range(0,CollectorOffers.COUNT)
            .filter(i->CollectorOffers.rarity(i)>0).toArray();
    private static final int VANILLA_WEIGHT=java.util.Arrays.stream(VANILLA).map(CollectorOffers::commonWeight).sum();
    private static final Odds REGULAR=new Odds(2);
    private static final Odds BOOSTED=new Odds(3);

    private static final class Odds {
        private final int multiplier,cap,vanillaMinimum,modTotal,weightedTickets;

        Odds(int multiplier) {
            this.multiplier=multiplier;
            int max=java.util.Arrays.stream(MOD_PRIZES).map(CollectorOffers::rarity).max().orElseThrow()*multiplier;
            int limit=max;
            // Reserve a share for price-weighted vanilla draws after giving every vanilla item a floor.
            while(limit>0&&total(multiplier,limit)+(long)(limit+1)*VANILLA.length>TICKETS*9L/10)limit--;
            cap=limit;
            vanillaMinimum=cap+1;
            modTotal=total(multiplier,cap);
            weightedTickets=TICKETS-modTotal-vanillaMinimum*VANILLA.length;
        }

        private static int total(int multiplier,int cap){
            return java.util.Arrays.stream(MOD_PRIZES).map(id->Math.min(cap,CollectorOffers.rarity(id)*multiplier)).sum();
        }

        int modTickets(int offer){return Math.min(cap,CollectorOffers.rarity(offer)*multiplier);}

        double chance(int offer) {
            double tickets=exclusive(offer)?modTickets(offer):
                    vanillaMinimum+weightedTickets*(double)CollectorOffers.commonWeight(offer)/VANILLA_WEIGHT;
            return 100*tickets/TICKETS;
        }

        int sample(RandomSource random) {
            int ticket=random.nextInt(TICKETS);
            if(ticket<modTotal){
                for(int id:MOD_PRIZES)if((ticket-=modTickets(id))<0)return id;
                throw new IllegalStateException("Invalid mod prize table");
            }
            ticket-=modTotal;
            int flatTickets=vanillaMinimum*VANILLA.length;
            if(ticket<flatTickets)return VANILLA[ticket/vanillaMinimum];
            int weighted=random.nextInt(VANILLA_WEIGHT);
            for(int id:VANILLA)if((weighted-=CollectorOffers.commonWeight(id))<0)return id;
            throw new IllegalStateException("Empty vanilla prize table");
        }
    }

    public record Prize(int offer,int multiplier,boolean boosted) {
        public List<ItemStack> stacks(net.minecraft.core.HolderLookup.Provider registries){return CollectorOffers.prizes(offer,multiplier,registries);}
        public ItemStack stack(){return stacks(null).getFirst();}
    }
    private CollectorRoulette(){}
    public static boolean eligible(int offer){
        return offer>=0&&offer<CollectorOffers.COUNT
                &&(CollectorOffers.commonWeight(offer)>0||exclusive(offer));
    }
    public static int prizeCount(){return PRIZE_OFFERS.length;}
    public static int offerAt(int index){return PRIZE_OFFERS[index];}
    public static boolean exclusive(int offer){return CollectorOffers.rarity(offer)>0;}
    public static double baseChance(int offer,boolean boosted){return eligible(offer)?(boosted?BOOSTED:REGULAR).chance(offer):0;}
    public static double chance(int offer,boolean boosted){return eligible(offer)?CollectorGameSettings.rouletteChance(offer,boosted,baseChance(offer,boosted)):0;}
    public static int rollOffer(RandomSource random,boolean boosted){int configured=CollectorGameSettings.rouletteOffer(random,boosted);return configured>=0?configured:(boosted?BOOSTED:REGULAR).sample(random);}
    public static List<Prize> roll(RandomSource random,int count,int boostedCount){
        if((count!=1&&count!=10)||boostedCount<0||boostedCount>count)throw new IllegalArgumentException("Invalid roll size");
        List<Prize> prizes=new ArrayList<>(count);
        for(int i=0;i<count;i++){boolean boosted=i<boostedCount;prizes.add(new Prize(rollOffer(random,boosted),random.nextInt(100)<DOUBLE_PERCENT?2:1,boosted));}
        return List.copyOf(prizes);
    }
    public static int color(int offer){
        String id=CollectorOffers.id(offer);
        if(id.startsWith("armor_t"))return switch(id.charAt(7)){case '1'->0xFF75E5FA;case '2'->0xFFBF8DEB;case '3'->0xFFFFD27A;default->0xFFFF793E;};
        return switch(id){
            case "collector_pickaxe","collector_sword" -> 0xFFF36D9E;
            case "greed_orb","productivity_orb" -> 0xFFC487F4;
            case "collector_memory_core","collector_backpack_death_vault" -> 0xFFF0A861;
            case "diamond","netherite_ingot" -> 0xFF6DBDE6;
            default -> 0xFF8CABC0;
        };
    }
}
