package com.mdk.cosmetic.eyes;

import java.util.*;

/** Local proposals from shape, contrast and neighbouring colours, never a guessed replacement of the whole face. */
public final class EyeDetector {
    public record Candidate(long left,long right,int width,int height,double score){}
    public record Result(List<Candidate> candidates,int[] palette,boolean confident){public boolean found(){return !candidates.isEmpty();}}
    public static double luminance(int c){return ((c>>16)&255)*.2126+((c>>8)&255)*.7152+(c&255)*.0722;}
    public static double distance(int a,int b){double d=0;for(int s=0;s<24;s+=8){int n=((a>>s)&255)-((b>>s)&255);d+=n*n;}return Math.sqrt(d);}
    public static int[] palette(int[] base){
        Map<Integer,Integer> count=new HashMap<>();for(int x=0;x<8;x++){int c=base[56+x];if((c>>>24)>128)count.merge(c,1,Integer::sum);}
        var sorted=new ArrayList<>(count.entrySet());sorted.sort(Map.Entry.<Integer,Integer>comparingByValue().reversed());List<Integer> chosen=new ArrayList<>();
        for(var e:sorted){if(chosen.stream().noneMatch(c->distance(c,e.getKey())<14))chosen.add(e.getKey());if(chosen.size()==4)break;}
        return chosen.stream().mapToInt(Integer::intValue).toArray();
    }
    private static int chroma(int c){int r=(c>>16)&255,g=(c>>8)&255,b=c&255;return Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b));}
    private static boolean skin(int c,int[] palette){for(int p:palette)if(distance(c,p)<28&&(chroma(p)<12||chroma(c)>=chroma(p)*.4))return true;return false;}
    private static double score(int[] face,int[] palette,int x,int y,int w,int h){
        double lo=255,hi=0,dark=0,skin=0,border=0,total=0;
        for(int j=y;j<y+h;j++)for(int i=x;i<x+w;i++){int c=face[j*8+i];lo=Math.min(lo,luminance(c));hi=Math.max(hi,luminance(c));if(luminance(c)<100)dark++;if(skin(c,palette))skin++;}
        for(int i=x;i<x+w;i++){if(y>0){total++;if(skin(face[(y-1)*8+i],palette))border++;}if(y+h<8){total++;if(skin(face[(y+h)*8+i],palette))border++;}}
        for(int j=y;j<y+h;j++){if(x>0){total++;if(skin(face[j*8+x-1],palette))border++;}if(x+w<8){total++;if(skin(face[j*8+x+w],palette))border++;}}
        double cut=0;for(int j=y;j<y+h;j++){if(x>0&&!skin(face[j*8+x-1],palette)&&distance(face[j*8+x-1],face[j*8+x])<90)cut++;if(x+w<8&&!skin(face[j*8+x+w],palette)&&distance(face[j*8+x+w],face[j*8+x+w-1])<90)cut++;}
        return Math.min((hi-lo)/140,1.5)+dark/(w*h)*1.1-skin/(w*h)*2.5-.08*w*h-.16*Math.abs(w-h)-.12*Math.abs(y+(h-1)/2.0-5.5)+3.0*border/Math.max(1,total)-.6*cut/h;
    }
    public static Result detect(int[] base,int[] outer){
        if(base.length!=64||outer.length!=64)throw new IllegalArgumentException("Front face must be 8x8");int[] palette=palette(base);if(palette.length==0)return new Result(List.of(),palette,false);
        List<Candidate> all=new ArrayList<>();
        for(int w=1;w<=3;w++)for(int h=1;h<=3;h++)for(int y=2;y+h<=7;y++)for(int l=0;l+w<=4;l++)for(int r=4;r+w<=8;r++){
            double score=score(base,palette,l,y,w,h)+score(base,palette,r,y,w,h)-.5*Math.abs(l+r+w-1-7)-.10*Math.abs(l+(w-1)/2.0-1.5)-.10*Math.abs(r+(w-1)/2.0-5.5);
            int occluded=0;for(int j=y;j<y+h;j++)for(int i=0;i<w;i++){if((outer[j*8+l+i]>>>24)>128)occluded++;if((outer[j*8+r+i]>>>24)>128)occluded++;}score-=3.2*occluded/(w*h);
            all.add(new Candidate(EyeProfile.rectangle(l,y,w,h),EyeProfile.rectangle(r,y,w,h),w,h,score));
        }
        all.sort(Comparator.comparingDouble(Candidate::score).reversed());List<Candidate> choices=new ArrayList<>();
        for(var c:all){if(c.score<1.1)break;if(choices.stream().noneMatch(old->old.left==c.left&&old.right==c.right))choices.add(c);if(choices.size()==6)break;}
        // Highly occluded faces or an almost-uniform lower face always get a confirmation step.
        boolean confident=false;if(!choices.isEmpty()){
            var c=choices.getFirst();long eyes=c.left|c.right;int hidden=0;for(int i=0;i<64;i++)if((eyes&(1L<<i))!=0&&(outer[i]>>>24)>128)hidden++;
            double separation=choices.size()<2?1:c.score-choices.get(1).score;
            confident=c.score>=3.5&&separation>.14&&hidden<=Long.bitCount(eyes)/4&&palette.length<=3;
        }
        return new Result(List.copyOf(choices),palette,confident);
    }
}
