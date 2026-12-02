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
public final class CinderArmorGeometry implements ResourceManagerReloadListener {
    public static final CinderArmorGeometry INSTANCE = new CinderArmorGeometry();
    public static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "textures/models/armor/cinder_armor_layer_1.png");
    private record Node(float[] pivot, float[] rotation, float[][] faces, int[] children, ArmorMeshJoint joint) {}
    private record Clip(float length, boolean loop, Map<Integer, Map<String, float[][]>> tracks) {}
    public record Root(int node,net.minecraft.world.entity.EquipmentSlot slot,String bone,float[] world) {}
    private record Mesh(Node[] nodes,Clip[] clips,int polygons,Map<net.minecraft.world.entity.EquipmentSlot,List<Root>> roots) {}
    private volatile Mesh mesh;
    private static final float[] ZERO={0,0,0}, ONE={1,1,1};
    private CinderArmorGeometry() {}
    public int polygons() { return mesh == null ? 0 : mesh.polygons; }
    public boolean ready() { return mesh != null; }
    @Override public void onResourceManagerReload(ResourceManager manager) {
        var id=ResourceLocation.fromNamespaceAndPath("mdkcosmetic","cinder/cinder_mesh.json");
        try (var in=manager.open(id); var reader=new InputStreamReader(in,StandardCharsets.UTF_8)) {
            var data=JsonParser.parseReader(reader).getAsJsonObject();
            var rawNodes=data.getAsJsonArray("nodes");Node[] nodes=new Node[rawNodes.size()];
            for(int i=0;i<nodes.length;i++) {
                var n=rawNodes.get(i).getAsJsonObject();
                var rawFaces=n.getAsJsonArray("faces");float[][] faces=new float[rawFaces.size()][];
                for(int f=0;f<faces.length;f++){faces[f]=array(rawFaces.get(f).getAsJsonArray());if(faces[f].length!=33)throw new IllegalArgumentException("Invalid mesh face");}
                var ch=n.getAsJsonArray("children");int[] children=new int[ch.size()];for(int k=0;k<children.length;k++)children[k]=ch.get(k).getAsInt();
                String name=n.has("name")?n.get("name").getAsString():"";
                nodes[i]=new Node(array(n.getAsJsonArray("pivot")),array(n.getAsJsonArray("rotation")),faces,children,ArmorMeshJoint.fromGroup(name));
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
            if(nodes.length<9 || clips.length!=4)throw new IllegalStateException("Incomplete Cinder armor mesh");
            var roots = new EnumMap<net.minecraft.world.entity.EquipmentSlot, List<Root>>(net.minecraft.world.entity.EquipmentSlot.class);
            for (var entry : data.getAsJsonArray("roots")) {
                var r = entry.getAsJsonObject();
                var slot = net.minecraft.world.entity.EquipmentSlot.valueOf(r.get("slot").getAsString());
                var root = new Root(r.get("node").getAsInt(), slot, r.get("bone").getAsString(), array(r.getAsJsonArray("world")));
                roots.computeIfAbsent(slot, ignored -> new ArrayList<>()).add(root);
            }
            roots.replaceAll((slot, parts) -> List.copyOf(parts));
            mesh=new Mesh(nodes,clips,data.get("polygons").getAsInt(),Map.copyOf(roots));
        } catch(Exception error){throw new IllegalStateException("Unable to load Cinder Blockbench armor mesh",error);}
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
    public List<Root> roots(net.minecraft.world.entity.EquipmentSlot slot){Mesh data=mesh;return data==null?List.of():data.roots.getOrDefault(slot,List.of());}
    public void renderRoot(int root,PoseStack pose,VertexConsumer out,int light,int overlay,int color,int clip,float seconds){
        renderRoot(root,pose,out,light,overlay,color,clip,seconds,0);
    }
    void renderRoot(int root,PoseStack pose,VertexConsumer out,int light,int overlay,int color,int clip,float seconds,float jointAngle) {
        Mesh data=mesh;if(data==null)return;Clip animation=data.clips[Math.clamp(clip,0,data.clips.length-1)];
        float time=animation.loop?((seconds%animation.length)+animation.length)%animation.length:Math.clamp(seconds,0,animation.length);
        draw(data,root,animation,time,pose,out,light,overlay,color,jointAngle);
    }
    private static void draw(Mesh mesh,int index,Clip clip,float time,PoseStack pose,VertexConsumer out,int light,int overlay,int color,float jointAngle){
        Node node=mesh.nodes[index];var channels=clip.tracks.get(index);
        float[] p=sample(channels,"position",time,ZERO),r=sample(channels,"rotation",time,ZERO),s=sample(channels,"scale",time,ONE);
        pose.pushPose();pose.translate(node.pivot[0]+p[0],node.pivot[1]+p[1],node.pivot[2]+p[2]);
        if (node.joint == ArmorMeshJoint.HINGE && jointAngle != 0) pose.mulPose(Axis.XN.rotation(jointAngle));
        // Blockbench stores ZYX Euler rotations around each named group's own pivot.
        pose.mulPose(Axis.ZP.rotationDegrees(node.rotation[2]+r[2]));
        pose.mulPose(Axis.YP.rotationDegrees(node.rotation[1]+r[1]));
        pose.mulPose(Axis.XP.rotationDegrees(node.rotation[0]+r[0]));
        pose.scale(s[0],s[1],s[2]);var matrix=pose.last();
        boolean trim=out instanceof net.minecraft.client.renderer.SpriteCoordinateExpander;
        float seamAngle = node.joint.seamRotation * jointAngle;
        float sin = seamAngle == 0 ? 0 : (float) Math.sin(seamAngle);
        float cos = seamAngle == 0 ? 1 : (float) Math.cos(seamAngle);
        int atlasFrame = (int) (time * 8) % 16;
        for(float[] f:node.faces){
            if(trim&&f[24]==0)continue;
            int packed=f[0]==1?LightTexture.FULL_BRIGHT:light;
            ArmorMeshJoint.face(f, trim, matrix, out, color, overlay, packed, seamAngle, sin, cos, atlasFrame, 1f / 16);
        }
        for(int child:node.children)draw(mesh,child,clip,time,pose,out,light,overlay,color,jointAngle);
        pose.popPose();
    }
}
