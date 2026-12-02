package com.mdk.cosmetic.client;

import com.google.gson.*;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** The actual Blockbench meshes, pivots and three keyframed clips, decoded once per resource reload. */
public final class ShardGuardHelmetGeometry implements ResourceManagerReloadListener {
    public static final ShardGuardHelmetGeometry INSTANCE = new ShardGuardHelmetGeometry();
    public static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "textures/models/armor/shard_guard_helmet_layer_1.png");
    private record Node(float[] pivot, float[] rotation, float[][] faces, int[] children) {}
    private record Clip(float length, boolean loop, Map<Integer, Map<String, float[][]>> tracks) {}
    private record Mesh(Node[] nodes, Clip[] clips, int polygons) {}
    private volatile Mesh mesh;
    private static final float[] ZERO={0,0,0}, ONE={1,1,1};
    private ShardGuardHelmetGeometry() {}
    public int polygons() { return mesh == null ? 0 : mesh.polygons; }
    public boolean ready() { return mesh != null; }
    @Override public void onResourceManagerReload(ResourceManager manager) {
        var id=ResourceLocation.fromNamespaceAndPath("mdkcosmetic","shard_guard/helmet_mesh.json");
        try (var in=manager.open(id); var reader=new InputStreamReader(in,StandardCharsets.UTF_8)) {
            var data=JsonParser.parseReader(reader).getAsJsonObject();
            var rawNodes=data.getAsJsonArray("nodes");Node[] nodes=new Node[rawNodes.size()];
            for(int i=0;i<nodes.length;i++) {
                var n=rawNodes.get(i).getAsJsonObject();
                var rawFaces=n.getAsJsonArray("faces");float[][] faces=new float[rawFaces.size()][];
                for(int f=0;f<faces.length;f++){faces[f]=array(rawFaces.get(f).getAsJsonArray());if(faces[f].length!=33)throw new IllegalArgumentException("Invalid mesh face");}
                var ch=n.getAsJsonArray("children");int[] children=new int[ch.size()];for(int k=0;k<children.length;k++)children[k]=ch.get(k).getAsInt();
                nodes[i]=new Node(array(n.getAsJsonArray("pivot")),array(n.getAsJsonArray("rotation")),faces,children);
            }
            var rawClips=data.getAsJsonArray("animations");Clip[] clips=new Clip[rawClips.size()];
            for(int i=0;i<clips.length;i++){
                var c=rawClips.get(i).getAsJsonObject();Map<Integer,Map<String,float[][]>> tracks=new HashMap<>();
                for(var t:c.getAsJsonArray("tracks")){
                    var tr=t.getAsJsonObject();Map<String,float[][]> channels=new HashMap<>();
                    for(var entry:tr.getAsJsonObject("channels").entrySet()){
                        var keys=entry.getValue().getAsJsonArray();float[][] values=new float[keys.size()][];
                        for(int k=0;k<values.length;k++)values[k]=array(keys.get(k).getAsJsonArray());
                        channels.put(entry.getKey(),values);
                    }
                    tracks.put(tr.get("bone").getAsInt(),Map.copyOf(channels));
                }
                clips[i]=new Clip(c.get("length").getAsFloat(),c.get("loop").getAsBoolean(),Map.copyOf(tracks));
            }
            if(nodes.length!=26 || clips.length!=3)throw new IllegalStateException("Incomplete Shard Guard mesh");
            mesh=new Mesh(nodes,clips,data.get("polygons").getAsInt());
        } catch(Exception error){throw new IllegalStateException("Unable to load Shard Guard Blockbench mesh",error);}
    }
    private static float[] array(JsonArray a){float[] v=new float[a.size()];for(int i=0;i<v.length;i++)v[i]=a.get(i).getAsFloat();return v;}
    /** Sample the native numeric keyframes, including Blockbench's Catmull-Rom interpolation. */
    private static float[] sample(Map<String,float[][]> channels,String channel,float time,float[] fallback){
        if(channels==null || !channels.containsKey(channel))return fallback;
        float[][] keys=channels.get(channel);if(keys.length==0)return fallback;
        int j=0;while(j<keys.length-1 && keys[j+1][0]<=time)j++;
        float[] a=keys[j],b=keys[Math.min(j+1,keys.length-1)];
        float t=b[0]==a[0]?0:Math.clamp((time-a[0])/(b[0]-a[0]),0,1);float[] result=new float[3];
        for(int axis=0;axis<3;axis++){
            int k=axis+1;
            if(a[4]==0)result[axis]=a[k]+(b[k]-a[k])*t;
            else {
                float p0=keys[Math.max(0,j-1)][k],p1=a[k],p2=b[k],p3=keys[Math.min(keys.length-1,j+2)][k];
                result[axis]=.5f*((2*p1)+(-p0+p2)*t+(2*p0-5*p1+4*p2-p3)*t*t+(-p0+3*p1-3*p2+p3)*t*t*t);
            }
        }
        return result;
    }
    public void render(PoseStack pose,VertexConsumer out,int light,int overlay,int color,int clip,float seconds){
        Mesh data=mesh;if(data==null)return;Clip animation=data.clips[Math.clamp(clip,0,data.clips.length-1)];
        float time=animation.loop?((seconds%animation.length)+animation.length)%animation.length:Math.clamp(seconds,0,animation.length);
        draw(data,0,animation,time,pose,out,light,overlay,color);
    }
    private static void draw(Mesh mesh,int index,Clip clip,float time,PoseStack pose,VertexConsumer out,int light,int overlay,int color){
        Node node=mesh.nodes[index];var channels=clip.tracks.get(index);
        float[] p=sample(channels,"position",time,ZERO),r=sample(channels,"rotation",time,ZERO),s=sample(channels,"scale",time,ONE);
        pose.pushPose();pose.translate(node.pivot[0]+p[0],node.pivot[1]+p[1],node.pivot[2]+p[2]);
        // Blockbench stores ZYX Euler rotations around each named group's own pivot.
        pose.mulPose(Axis.ZP.rotationDegrees(node.rotation[2]+r[2]));
        pose.mulPose(Axis.YP.rotationDegrees(node.rotation[1]+r[1]));
        pose.mulPose(Axis.XP.rotationDegrees(node.rotation[0]+r[0]));
        pose.scale(s[0],s[1],s[2]);var matrix=pose.last();
        boolean trim=out instanceof net.minecraft.client.renderer.SpriteCoordinateExpander;
        for(float[] f:node.faces){
            if(trim&&f[24]==0)continue;
            int packed=f[0]==1?LightTexture.FULL_BRIGHT:light;
            for(int k=4;k<24;k+=5){int uv=25+(k-4)/5*2;
                out.addVertex(matrix,f[k],f[k+1],f[k+2]).setColor(color).setUv(trim?f[uv]:f[k+3],trim?f[uv+1]:f[k+4])
                    .setOverlay(overlay).setLight(packed).setNormal(matrix,f[1],f[2],f[3]);}
        }
        for(int child:node.children)draw(mesh,child,clip,time,pose,out,light,overlay,color);
        pose.popPose();
    }
}
