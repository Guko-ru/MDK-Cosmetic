package com.mdk.cosmetic.eyes;

import com.google.gson.Gson;
import net.minecraft.nbt.CompoundTag;

/** Bounded cosmetic data only. No texture uploads or world-changing actions. */
public record EyeProfile(boolean enabled, boolean automatic, String skinHash,
        long left, long right, long outerLeft, long outerRight, long protectedBase, long protectedOuter,
        int leftLid, int rightLid, int strength, int frequency, int animations) {
    public static final int ALL=(1<<EyeAnimation.values().length)-1;
    private static final Gson GSON=new Gson();
    public static EyeProfile defaults(){return new EyeProfile(true,true,"",0,0,0,0,0,0,-1,-1,1,1,ALL);}
    public EyeProfile {
        skinHash=skinHash!=null&&skinHash.matches("[a-f0-9]{64}")?skinHash:"";
        left&=~protectedBase;right&=~(protectedBase|left);
        outerLeft&=~protectedOuter;outerRight&=~(protectedOuter|outerLeft);
        // The front is 8x8. Four-by-four eyes are the largest editable region.
        if(!valid(left))left=0;if(!valid(right))right=0;if(!valid(outerLeft))outerLeft=0;if(!valid(outerRight))outerRight=0;
        leftLid=leftLid<0?-1:leftLid&0xFFFFFF;rightLid=rightLid<0?-1:rightLid&0xFFFFFF;
        strength=Math.clamp(strength,0,2);frequency=Math.clamp(frequency,0,2);animations&=ALL;
    }
    private static boolean valid(long mask){if(Long.bitCount(mask)>16)return false;var b=bounds(mask);return b[2]<=4&&b[3]<=4;}
    public static long bit(int x,int y){return x>=0&&x<8&&y>=0&&y<8?1L<<(y*8+x):0;}
    public static long rectangle(int x,int y,int w,int h){long m=0;for(int j=y;j<y+h;j++)for(int i=x;i<x+w;i++)m|=bit(i,j);return m;}
    public static int[] bounds(long mask){if(mask==0)return new int[]{0,0,0,0};int x0=8,y0=8,x1=0,y1=0;for(int i=0;i<64;i++)if((mask&(1L<<i))!=0){x0=Math.min(x0,i%8);x1=Math.max(x1,i%8);y0=Math.min(y0,i/8);y1=Math.max(y1,i/8);}return new int[]{x0,y0,x1-x0+1,y1-y0+1};}
    public boolean allows(EyeAnimation a){return (animations&(1<<a.ordinal()))!=0;}
    public boolean hasEyes(){return (left|right|outerLeft|outerRight)!=0;}
    public EyeProfile resolved(String hash,long l,long r,long ol,long or){return new EyeProfile(enabled,false,hash,l,r,ol,or,protectedBase,protectedOuter,leftLid,rightLid,strength,frequency,animations);}
    public EyeProfile enabled(boolean on){return new EyeProfile(on,automatic,skinHash,left,right,outerLeft,outerRight,protectedBase,protectedOuter,leftLid,rightLid,strength,frequency,animations);}
    public String json(){return GSON.toJson(this);}
    public static EyeProfile parse(String json){if(json==null||json.length()>4096)throw new IllegalArgumentException("Eye profile length");var p=GSON.fromJson(json,EyeProfile.class);if(p==null)throw new IllegalArgumentException("Empty eye profile");return p;}
    public CompoundTag save(){var tag=new CompoundTag();tag.putString("Profile",json());return tag;}
    public static EyeProfile load(CompoundTag tag){try{return tag.contains("Profile")?parse(tag.getStringOr("Profile", "")):defaults();}catch(RuntimeException ex){return defaults();}}
}
