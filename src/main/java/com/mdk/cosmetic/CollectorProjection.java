package com.mdk.cosmetic;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
/** One independent deterministic shuffled catalogue per casing, changing every forty server ticks. */
public final class CollectorProjection {
    private CollectorProjection(){}
    private static final int[] BASIC=eligible(false),UPGRADED=eligible(true);
    private static int[] eligible(boolean memory){return java.util.stream.IntStream.range(0,CollectorOffers.COUNT).filter(i->CollectorOffers.purchasable(i)&&(memory||!CollectorOffers.requiresMemory(i))).toArray();}
    public static int offer(BlockPos pos,long tick,boolean memory){
        int[] eligible=memory?UPGRADED:BASIC;
        long seed = net.minecraft.util.Mth.getSeed(pos);
        seed = net.minecraft.util.Mth.murmurHash3Mixer((int) (seed ^ (seed >>> 32)));
        int offset=Math.floorMod(seed,eligible.length);
        int step=1+Math.floorMod(seed>>>16,eligible.length-1);while(gcd(step,eligible.length)!=1)step=step%(eligible.length-1)+1;
        return eligible[Math.floorMod(offset+Math.floorDiv(tick,40)*step,eligible.length)];
    }
    private static int gcd(int a,int b){while(b!=0){int c=a%b;a=b;b=c;}return a;}
    public static ItemStack item(BlockPos pos,long tick,boolean memory){return CollectorOffers.preview(offer(pos,tick,memory)).copyWithCount(1);}
}
