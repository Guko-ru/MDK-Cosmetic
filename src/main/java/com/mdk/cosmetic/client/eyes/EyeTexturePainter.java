package com.mdk.cosmetic.client.eyes;

import com.mdk.cosmetic.eyes.*;
import com.mojang.blaze3d.platform.NativeImage;
import java.util.*;




/** Edits are clipped to exact masks. Protected pixels and every other skin texel remain original. */

public final class EyeTexturePainter {

    public static int argb(int rgba){return (rgba&0xFF00FF00)|((rgba&255)<<16)|((rgba>>>16)&255);}

    public static int rgba(int argb){return (argb&0xFF00FF00)|((argb&255)<<16)|((argb>>>16)&255);}

    private final int[] source;private final int size,outSize,factor;

    private final int[] base=new int[64],outer=new int[64],palette;

    public EyeTexturePainter(NativeImage image){

        size=image.getWidth();if(size!=image.getHeight()||size<64||size>512||size%64!=0)throw new IllegalArgumentException("Unsupported skin size");outSize=Math.max(256,size);factor=outSize/64;

        source=new int[size*size];for(int y=0;y<size;y++)for(int x=0;x<size;x++)source[y*size+x]=image.getPixel(x, y);

        for(int y=0;y<8;y++)for(int x=0;x<8;x++){base[y*8+x]=original(8+x+.5,8+y+.5);outer[y*8+x]=original(40+x+.5,8+y+.5);}palette=EyeDetector.palette(base);

    }

    public int size(){return outSize;}public int[] base(){return base.clone();}public int[] outer(){return outer.clone();}public int[] palette(){return palette.clone();}

    public int original(double x,double y){int px=Math.clamp((int)(x*size/64),0,size-1),py=Math.clamp((int)(y*size/64),0,size-1);return source[py*size+px];}

    public NativeImage image(){var out=new NativeImage(outSize,outSize,false);for(int y=0;y<outSize;y++)for(int x=0;x<outSize;x++)out.setPixel(x,y,source[(y*size/outSize)*size+x*size/outSize]);return out;}



    boolean overlayPixel(int u, int v) {

        int density = size / 64;

        int startX = u * density, startY = v * density;

        for (int y = startY; y < startY + density; y++) {

            for (int x = startX; x < startX + density; x++) {

                if (source[y * size + x] >>> 24 != 0) return true;

            }

        }

        return false;

    }

    private static boolean contains(long mask,int x,int y){return (mask&EyeProfile.bit(x,y))!=0;}

    private int lid(int x,int y,int explicit,long mask,int[] face){

        if(explicit>=0)return 0xFF000000|explicit;if(palette.length==0)return face[y*8+x];

        // Closest nearby non-eye pixel from the lower-face palette preserves local shading.

        int best=palette[0];double score=Double.MAX_VALUE;for(int py=0;py<8;py++)for(int px=0;px<8;px++)if(!contains(mask,px,py))for(int p:palette){double color=EyeDetector.distance(face[py*8+px],p);double d=Math.abs(px-x)+Math.abs(py-y)+color/30;if(d<score){score=d;best=p;}}

        return 0xFF000000|(best&0xFFFFFF);

    }

    private void eye(NativeImage out,long mask,int offset,int lidColor,EyeAnimationLibrary.Pose pose){

        if(mask==0)return;int[] face=offset==8?base:outer;var b=EyeProfile.bounds(mask);double lo=255,hi=0;int bright=0xFFFFFFFF,dark=face[b[1]*8+b[0]];

        for(int i=0;i<64;i++)if((mask&(1L<<i))!=0){double l=EyeDetector.luminance(face[i]);if(l<lo){lo=l;dark=face[i];}if(l>hi){hi=l;bright=face[i];}}

        boolean solid=hi<145||hi-lo<30;double threshold=solid?256:lo+(hi-lo)*.63;double sumX=0,sumY=0,n=0;

        for(int i=0;i<64;i++)if((mask&(1L<<i))!=0&&(face[i]>>>24)>100&&EyeDetector.luminance(face[i])<threshold){sumX+=i%8+.5;sumY+=i/8+.5;n++;}

        double cx=n==0?b[0]+b[2]/2.0:sumX/n,cy=n==0?b[1]+b[3]/2.0:sumY/n;

        int[] lids=new int[64];for(int i=0;i<64;i++)if((mask&(1L<<i))!=0)lids[i]=lid(i%8,i/8,lidColor,mask,face);

        double open=Math.clamp(pose.open(),0,1),pupil=Math.clamp(pose.pupil(),.35,1.15),top=b[1]+b[3]*(1-open)*.5,bottom=top+b[3]*open;

        for(int y=b[1]*factor;y<(b[1]+b[3])*factor;y++)for(int x=b[0]*factor;x<(b[0]+b[2])*factor;x++){

            int cellX=x/factor,cellY=y/factor;if(!contains(mask,cellX,cellY))continue;double fx=(x+.5)/factor,fy=(y+.5)/factor;int skin=lids[cellY*8+cellX],color=skin;

            double tilt=pose.tilt()*(fx-b[0]-b[2]/2.0);

            if(open>.005&&fy>=top+tilt&&fy<bottom+tilt){

                double sy=b[1]+(fy-top-tilt)/open;int original=original(offset+fx,8+sy);color=original;

                boolean moving=Math.abs(pose.x())+Math.abs(pose.y())+Math.abs(pupil-1)>.005;

                if(moving){

                    if(EyeDetector.luminance(original)<threshold)color=solid?skin:bright;

                    double sx=cx+(fx-cx-pose.x())/pupil,iy=cy+(sy-cy-pose.y())/pupil;

                    if(contains(mask,(int)Math.floor(sx),(int)Math.floor(iy))){int iris=original(offset+sx,8+iy);if((iris>>>24)>100&&EyeDetector.luminance(iris)<threshold)color=iris;}

                }

            }else if(open<=.005&&Math.abs(fy-(b[1]+b[3]*.52))<.11){color=dark;}

            out.setPixel(offset*factor+x,8*factor+y,color);

        }

    }

    public void paint(NativeImage out,EyeProfile p,EyeAnimationLibrary.Pose left,EyeAnimationLibrary.Pose right){

        // Restore the complete front regions before applying a new mask or pose, preventing trails.

        for(int offset:new int[]{8,40})for(int y=0;y<8*factor;y++)for(int x=0;x<8*factor;x++)out.setPixel(offset*factor+x,8*factor+y,original(offset+(x+.5)/factor,8+(y+.5)/factor));

        eye(out,p.left()&~p.protectedBase(),8,p.leftLid(),left);eye(out,p.right()&~p.protectedBase(),8,p.rightLid(),right);

        eye(out,p.outerLeft()&~p.protectedOuter(),40,p.leftLid(),left);eye(out,p.outerRight()&~p.protectedOuter(),40,p.rightLid(),right);

    }

}

