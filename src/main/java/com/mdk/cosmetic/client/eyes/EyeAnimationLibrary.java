package com.mdk.cosmetic.client.eyes;

import com.google.gson.*;
import com.mdk.cosmetic.eyes.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.*;
import java.nio.charset.StandardCharsets;
import java.io.InputStreamReader;
import java.util.*;

/** Every supported size loads its own tracks; manual asymmetric eyes sample independently. */
public final class EyeAnimationLibrary {
    public record Pose(float open,float x,float y,float pupil,float tilt){
        public static final Pose OPEN=new Pose(1,0,0,1,0);
        public Pose blend(Pose old,float t){return new Pose(old.open+(open-old.open)*t,old.x+(x-old.x)*t,old.y+(y-old.y)*t,old.pupil+(pupil-old.pupil)*t,old.tilt+(tilt-old.tilt)*t);}
        public Pose strength(int strength){float f=strength==0?.55f:strength==2?1.15f:1;return new Pose(open,x*f,y*f,1-(1-pupil)*f,tilt);}
    }
    public record Clip(float seconds,float[][] keys){}
    private static final Map<String,Map<EyeAnimation,Clip>> RIGS=new HashMap<>();
    public static final ResourceManagerReloadListener RELOAD=manager->{
        RIGS.clear();for(int w=1;w<=3;w++)for(int h=1;h<=3;h++){
            String size=w+"x"+h;try(var in=manager.open(ResourceLocation.fromNamespaceAndPath("mdkcosmetic","eyes/rigs/"+size+".json"));var reader=new InputStreamReader(in,StandardCharsets.UTF_8)){
                var object=JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("animations");var clips=new EnumMap<EyeAnimation,Clip>(EyeAnimation.class);
                for(var animation:EyeAnimation.values()){var a=object.getAsJsonObject(animation.key());if(a==null)throw new IllegalStateException("Missing eye animation "+animation);var rows=a.getAsJsonArray("keys");float[][] keys=new float[rows.size()][6];for(int i=0;i<keys.length;i++)for(int j=0;j<6;j++)keys[i][j]=rows.get(i).getAsJsonArray().get(j).getAsFloat();clips.put(animation,new Clip(a.get("seconds").getAsFloat(),keys));}RIGS.put(size,clips);
            }catch(Exception error){throw new IllegalStateException("Cannot load eye rig "+size,error);}
        }
    };
    public static Clip clip(EyeAnimation a,int w,int h){var rig=RIGS.get(Math.clamp(w,1,3)+"x"+Math.clamp(h,1,3));return rig==null?null:rig.get(a);}
    public static Pose sample(EyeAnimation a,int w,int h,float seconds,boolean loop){
        var c=clip(a,w,h);if(c==null)return Pose.OPEN;float t=loop?(seconds%c.seconds)/c.seconds:Math.clamp(seconds/c.seconds,0,1);int lo=0;while(lo+1<c.keys.length&&c.keys[lo+1][0]<=t)lo++;
        float[] p=c.keys[lo],q=c.keys[Math.min(lo+1,c.keys.length-1)];float f=p[0]==q[0]?0:Math.clamp((t-p[0])/(q[0]-p[0]),0,1);f=f*f*(3-2*f);float[] v=new float[5];for(int i=0;i<5;i++)v[i]=p[i+1]+(q[i+1]-p[i+1])*f;return new Pose(v[0],v[1],v[2],v[3],v[4]);
    }
}
