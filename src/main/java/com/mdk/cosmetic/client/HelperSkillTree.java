package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorHelpers;
import com.mdk.cosmetic.HelperSkills;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import org.joml.Vector3f;

final class HelperSkillTree {
    static final int LEFT=22, TOP=79, RIGHT=318, BOTTOM=264;
    private static final double CENTER_X=(LEFT+RIGHT)/2.0, CENTER_Y=(TOP+BOTTOM)/2.0;
    private static final double DEFAULT_ZOOM=.57;
    private static final double RING_SPACING=71, NODE_SPACING=50;
    private static final int LEARNED_GOLD=0xFFFFCF68, SELECTED_WHITE=0xFFFDF5FF;
    private static final double[] BEARINGS={-.80,-1.42,-1.10,-.23};
    private static final double[] TURNS={.15,.42,-.14,-.29};
    private static final double[] WIDTHS={1.30,1.18,1.24,1.32};
    private static final Layout[] MAPS={
            new Layout(0),new Layout(1),new Layout(2),new Layout(3)
    };

    private record Point(double x,double y){}
    private record Ray(HelperSkills.Node node,int depth,double angle){}
    private static final class Layout {
        final List<HelperSkills.Node> nodes;
        final Map<Integer,Point> points=new HashMap<>();
        final double minX,maxX,minY,maxY,fit;

        Layout(int branch){
            nodes=List.copyOf(HelperSkills.nodes(branch));
            var children=new HashMap<Integer,List<HelperSkills.Node>>();
            for(var node:nodes){
                if(node.parent()>=0)children.computeIfAbsent(node.parent(),ignored->new ArrayList<>()).add(node);
            }
            var radiation=new ArrayList<Ray>(nodes.size());
            var capacity=new HashMap<Integer,Double>();
            double bearing=BEARINGS[branch];
            place(HelperSkills.node(branch,0),0,bearing-Math.PI,bearing+Math.PI,children,capacity,radiation);
            var byDepth=new ArrayList<List<Ray>>();
            for(var ray:radiation){
                while(byDepth.size()<=ray.depth)byDepth.add(new ArrayList<>());
                byDepth.get(ray.depth).add(ray);
            }
            double radius=0,x1=0,x2=0,y1=0,y2=0;
            points.put(0,new Point(0,0));
            for(int depth=1;depth<byDepth.size();depth++){
                var ring=byDepth.get(depth);
                double gap=minimumAngle(ring);
                radius=Math.max(radius+RING_SPACING,NODE_SPACING/(2*Math.sin(gap/2)));
                double turn=TURNS[branch]*Math.min(1,depth/7.0);
                for(var ray:ring){
                    double angle=ray.angle+turn;
                    double x=radius*Math.cos(angle)*WIDTHS[branch],y=radius*Math.sin(angle);
                    points.put(ray.node.id(),new Point(x,y));
                    x1=Math.min(x1,x);x2=Math.max(x2,x);y1=Math.min(y1,y);y2=Math.max(y2,y);
                }
            }
            minX=x1-29;maxX=x2+29;minY=y1-29;maxY=y2+29;
            fit=Math.min((RIGHT-LEFT-28)/(maxX-minX),(BOTTOM-TOP-14)/(maxY-minY));
        }

        private static void place(HelperSkills.Node node,int depth,double start,double end,
                Map<Integer,List<HelperSkills.Node>> children,Map<Integer,Double> capacity,List<Ray> output){
            output.add(new Ray(node,depth,(start+end)/2));
            var routes=children.getOrDefault(node.id(),List.of());
            double weights=0;
            for(var child:routes)weights+=weight(child.id(),children,capacity);
            double angle=start;
            for(var child:routes){
                double next=angle+(end-start)*weight(child.id(),children,capacity)/weights;
                place(child,depth+1,angle,next,children,capacity,output);
                angle=next;
            }
        }

        private static double weight(int id,Map<Integer,List<HelperSkills.Node>> children,Map<Integer,Double> capacity){
            var cached=capacity.get(id);
            if(cached!=null)return cached;
            double weight=0;
            for(var child:children.getOrDefault(id,List.of()))weight+=weight(child.id(),children,capacity);
            weight=Math.max(1,weight);
            capacity.put(id,weight);
            return weight;
        }

        private static double minimumAngle(List<Ray> ring){
            if(ring.size()<2)return Math.PI;
            var angles=ring.stream().mapToDouble(Ray::angle).sorted().toArray();
            double minimum=angles[0]+Math.PI*2-angles[angles.length-1];
            for(int i=1;i<angles.length;i++)minimum=Math.min(minimum,angles[i]-angles[i-1]);
            return Math.max(.01,minimum);
        }
    }

    int selected=-1;
    private int branch,pressed=-1;
    private double scale,panX,panY,dragDistance;
    private boolean held;
    private long selectedAt;

    HelperSkillTree(){reset(0);}
    void reset(int branch){
        this.branch=branch;
        selected=-1;
        center();
    }
    void center(){
        scale=DEFAULT_ZOOM;
        panX=0;
        panY=0;
        held=false;
        pressed=-1;
    }
    private int x(int node){return (int)Math.round(CENTER_X+panX+MAPS[branch].points.get(node).x*scale);}
    private int y(int node){return (int)Math.round(CENTER_Y+panY+MAPS[branch].points.get(node).y*scale);}
    private int size(HelperSkills.Node node){
        return Math.max(node.active()?10:8,(int)Math.round((node.active()?46:34)*scale));
    }
    boolean click(double x,double y){
        if(!inView(x,y))return false;
        held=true;
        pressed=at(x,y);
        dragDistance=0;
        return true;
    }
    boolean drag(double dx,double dy){
        if(!held)return false;
        dragDistance+=Math.hypot(dx,dy);
        if(dragDistance>=2){
            panX+=dx;
            panY+=dy;
            constrainPan();
        }
        return true;
    }
    void release(){
        if(held&&pressed>=0&&dragDistance<2){
            selected=pressed;
            selectedAt=net.minecraft.Util.getMillis();
        }
        held=false;
        pressed=-1;
    }
    private void constrainPan(){
        var layout=MAPS[branch];
        double halfW=(RIGHT-LEFT)/2.0-24,halfH=(BOTTOM-TOP)/2.0-24;
        panX=Math.clamp(panX,-halfW-layout.maxX*scale,halfW-layout.minX*scale);
        panY=Math.clamp(panY,-halfH-layout.maxY*scale,halfH-layout.minY*scale);
    }
    boolean zoom(double x,double y,double delta){
        if(!inView(x,y))return false;
        double next=Math.clamp(scale*Math.pow(1.16,delta),Math.min(DEFAULT_ZOOM,MAPS[branch].fit*.85),1.65);
        panX=x-CENTER_X-(x-CENTER_X-panX)*next/scale;
        panY=y-CENTER_Y-(y-CENTER_Y-panY)*next/scale;
        scale=next;
        constrainPan();
        return true;
    }
    void draw(GuiGraphics g,int left,int top,int mx,int my,CompoundTag tag){
        int color=0xFF000000|CollectorHelpers.COLORS[branch];
        clip(g);
        drawBackground(g,color);
        var layout=MAPS[branch];
        boolean preview=selected>=0&&HelperSkills.available(tag,branch,selected);
        double progress=preview ? (net.minecraft.Util.getMillis()-selectedAt)/360.0:0;
        for(var node:layout.nodes){
            int parent=node.parent();
            if(parent<0)continue;
            boolean met=HelperSkills.has(tag,branch,parent);
            boolean owned=HelperSkills.has(tag,branch,node.id());
            int hops=preview&&!owned?distanceFromSelection(node):-1;
            drawConnection(g,HelperSkills.node(branch,parent),node,color,met,owned,hops,progress);
        }
        int hover=hovered(mx,my);
        for(var node:layout.nodes){
            int x=x(node.id()),y=y(node.id()),size=size(node),half=size/2;
            if(!visible(x-half-5,y-half-5,x+half+6,y+half+6))continue;
            boolean owned=HelperSkills.has(tag,branch,node.id());
            boolean available=HelperSkills.available(tag,branch,node.id());
            drawNode(g,node,x-half,y-half,size,color,owned,available,node.id()==selected,node.id()==hover);
            if(preview&&!owned&&node.parent()==selected){
                int alpha=(int)(108+91*Math.sin(progress*2.4));
                g.renderOutline(x-half-3,y-half-3,size+6,size+6,alpha<<24|0xFFD268);
            }
        }
        g.disableScissor();
        g.renderOutline(LEFT,TOP,RIGHT-LEFT,BOTTOM-TOP,EquipmentResonanceTheme.mix(color,0xFF120F20,.7));
        int corner=EquipmentResonanceTheme.mix(color,0xFF160D24,.25);
        g.fill(LEFT,TOP,LEFT+14,TOP+1,corner);
        g.fill(RIGHT-14,BOTTOM-1,RIGHT,BOTTOM,corner);
    }
    private static void clip(GuiGraphics g){
        var matrix=g.pose().last().pose();
        var a=matrix.transformPosition(LEFT,TOP,0,new Vector3f());
        var b=matrix.transformPosition(RIGHT,BOTTOM,0,new Vector3f());
        g.enableScissor(Math.round(a.x),Math.round(a.y),Math.round(b.x),Math.round(b.y));
    }
    private void drawBackground(GuiGraphics g,int color){
        int base=EquipmentResonanceTheme.mix(color,0xFF100D1D,.96);
        g.fillGradient(LEFT,TOP,RIGHT,BOTTOM,EquipmentResonanceTheme.mix(color,base,.92),base);
        int pitch=Math.max(9,(int)Math.round(scale*34));
        int firstX=LEFT+Math.floorMod(x(0)-LEFT,pitch),firstY=TOP+Math.floorMod(y(0)-TOP,pitch);
        int minor=EquipmentResonanceTheme.mix(color,base,.942);
        int major=EquipmentResonanceTheme.mix(color,base,.89);
        for(int x=firstX-pitch;x<RIGHT;x+=pitch){
            boolean bright=Math.floorMod((x-x(0))/pitch,4)==0;
            g.fill(x,TOP,x+1,BOTTOM,bright?major:minor);
        }
        for(int y=firstY-pitch;y<BOTTOM;y+=pitch){
            boolean bright=Math.floorMod((y-y(0))/pitch,4)==0;
            g.fill(LEFT,y,RIGHT,y+1,bright?major:minor);
        }
        int speck=EquipmentResonanceTheme.mix(color,base,.75);
        for(int i=0;i<30;i++){
            int x=LEFT+Math.floorMod(i*197+i*i*23+x(0),RIGHT-LEFT);
            int y=TOP+Math.floorMod(i*107+i*i*13+y(0),BOTTOM-TOP);
            g.fill(x,y,x+1,y+1,speck);
        }
    }
    private int distanceFromSelection(HelperSkills.Node node){
        int distance=0;
        for(int parent=node.parent();parent>=0;parent=HelperSkills.parent(branch,parent)){
            if(parent==selected)return distance;
            distance++;
        }
        return -1;
    }
    private void drawConnection(GuiGraphics g,HelperSkills.Node from,HelperSkills.Node to,
            int color,boolean met,boolean learned,int hops,double progress){
        int x0=x(from.id()),y0=y(from.id()),x1=x(to.id()),y1=y(to.id());
        if(!visible(Math.min(x0,x1),Math.min(y0,y1),Math.max(x0,x1),Math.max(y0,y1)))return;
        int dx=x1-x0,dy=y1-y0;
        int length=(int)Math.ceil(Math.hypot(dx,dy)),half=scale>=.69?2:1;
        int stroke=learned&&met?0xFFB8883E:met?EquipmentResonanceTheme.mix(color,0xFF140F23,.50):
                EquipmentResonanceTheme.mix(color,0xFF292235,.69);
        if(hops>=0)stroke=EquipmentResonanceTheme.mix(stroke,LEARNED_GOLD,.20);
        var pose=g.pose();
        pose.pushPose();
        pose.translate(x0,y0,0);
        pose.mulPose(Axis.ZP.rotation((float)Math.atan2(dy,dx)));
        g.fill(0,-half-1,length,half+1,0xFF100B16);
        g.fill(0,-half,length,half+1,stroke);
        int head=size(from)/2+2,tail=length-size(to)/2-2;
        if(tail-head>7){
            int chevron=(head+tail)/2;
            int arrowTint=learned&&met?LEARNED_GOLD:EquipmentResonanceTheme.mix(stroke,0xFFDDC6EA,.34);
            for(int row=-2;row<=2;row++){
                int tip=chevron+2-Math.abs(row);
                g.fill(tip,row,tip+1,row+1,arrowTint);
            }
        }
        if(hops>=0&&tail>head)drawPulse(g,head,tail,progress-hops*.72);
        pose.popPose();
    }
    private static void drawPulse(GuiGraphics g,int start,int end,double progress){
        double cycle=progress-Math.floor(progress/2.5)*2.5;
        if(progress<0||cycle>=1)return;
        int distance=end-start;
        for(int i=3;i>=0;i--){
            double phase=cycle-i*.10;
            if(phase<0)continue;
            int x=start+(int)Math.round(distance*phase);
            int tint=i==0?0xFFFFEDAF:i==1?LEARNED_GOLD:0xFFD49142;
            if(i==0)g.fill(x-3,-4,x+4,5,0x5AFFB642);
            g.fill(x-1,-1,x+2,2,tint);
            if(i>0&&distance>15){
                int y=(i%2==0?1:-1)*(2+i);
                g.fill(x,y,x+1,y+1,tint);
            }
        }
    }
    private void drawNode(GuiGraphics g,HelperSkills.Node node,int x,int y,int size,int color,
            boolean learned,boolean available,boolean selected,boolean hover){
        boolean active=node.active();
        int rim=learned?LEARNED_GOLD:selected?SELECTED_WHITE:available?EquipmentResonanceTheme.mix(color,0xFFFFF5FF,.27):
                EquipmentResonanceTheme.mix(color,0xFF40344F,.54);
        int inset=active?2:1;
        g.fill(x-2,y-2,x+size+2,y+size+2,0xFF100A17);
        if(active){
            int third=Math.max(3,size/3);
            g.fill(x-4,y+third,x+size+4,y+size-third,rim);
            g.fill(x+third,y-4,x+size-third,y+size+4,rim);
        }
        g.fill(x-1,y-1,x+size+1,y+size+1,rim);
        g.fill(x,y,x+size,y+size,0xFF140D20);
        HelperSkillIcons.draw(g,branch,node.id(),x+inset,y+inset,size-2*inset);
        if(!learned&&!available&&!selected)g.fill(x+inset,y+inset,x+size-inset,y+size-inset,0x34120F21);
        if(learned){
            g.fill(x,y+size-1,x+size,y+size+1,LEARNED_GOLD);
        }else if(!available){
            int pinX=x+size-4,pinY=y+size-3;
            g.fill(pinX-1,pinY-2,pinX+6,pinY+5,0xFF181323);
            g.renderOutline(pinX+1,pinY-2,3,3,rim);
            g.fill(pinX,pinY,pinX+5,pinY+4,rim);
            g.fill(pinX+2,pinY+1,pinX+3,pinY+3,0xFF191425);
        }
        if(selected||hover){
            int mark=selected?rim:EquipmentResonanceTheme.mix(rim,0xFFFFFFFF,.47);
            int endX=x+size,endY=y+size;
            g.fill(x-3,y-3,x+2,y-2,mark);
            g.fill(x-3,y-2,x-2,y+2,mark);
            g.fill(endX-2,endY+2,endX+3,endY+3,mark);
            g.fill(endX+2,endY-2,endX+3,endY+2,mark);
        }
    }
    private static boolean visible(int x0,int y0,int x1,int y1){
        return x1>=LEFT&&x0<RIGHT&&y1>=TOP&&y0<BOTTOM;
    }
    int hovered(int mx,int my){return at(mx,my);}
    private int at(double mx,double my){
        if(!inView(mx,my))return -1;
        int best=-1;
        double nearest=Double.POSITIVE_INFINITY;
        for(var node:MAPS[branch].nodes){
            double dx=x(node.id())-mx,dy=y(node.id())-my;
            if(Math.max(Math.abs(dx),Math.abs(dy))>size(node)/2.0+1)continue;
            double distance=dx*dx+dy*dy;
            if(distance<nearest){nearest=distance;best=node.id();}
        }
        return best;
    }
    static boolean inView(double x,double y){return x>=LEFT&&x<RIGHT&&y>=TOP&&y<BOTTOM;}

    static Component title(int branch,int node){
        return HelperSkills.title(branch,node);
    }
    static Component detail(int branch,int node,CompoundTag tag){
        if(node<=0)return CollectorHelpersOverlay.tr(node==0?"awaken_desc":"select_node_desc");
        var skill=HelperSkills.node(branch,node);
        if(!skill.detail().isBlank())return CollectorHelpersOverlay.tr(skill.detail());
        int lane=HelperSkills.lane(node);
        if(lane<0){
            int step=HelperSkills.step(node);
            return CollectorHelpersOverlay.tr("foundation_"+branch,branch==0?64+8*step:branch==1?step*10:branch==2?step*5:step*4);
        }
        if(branch==1){
            int form=HelperSkills.formAt(node),power=HelperSkills.powerAt(node);
            if(form>=0)return CollectorHelpersOverlay.tr(form==5?"mimic_form_5":form==4?"wolf_desc":"decoy_desc",HelperSkills.FORMS.get(form).mob().getDescription());
            if(power>=0)return CollectorHelpersOverlay.tr("power_desc_"+power);
        }
        if(node==49){
            if(branch==1)return CollectorHelpersOverlay.tr("power_desc_7");
            if(branch==2)return CollectorHelpersOverlay.tr("guard_desc");
            if(branch==3)return CollectorHelpersOverlay.tr("phantom_tp_desc");
        }
        if(branch==3&&node==28)return CollectorHelpersOverlay.tr("phantom_mechanisms_desc");
        if(branch==3&&node==29)return CollectorHelpersOverlay.tr("phantom_containers_desc");
        int rank=projectedRank(branch,node,lane,tag);
        Object[] values=switch(branch){
            case 0->new Object[]{new int[]{1900-140*rank,96+8*rank,1+rank,128+32*rank}[lane]};
            case 1->new Object[]{new int[]{8*rank,6+rank,20+3*rank,4+rank}[lane]};
            case 2->switch(lane){
                case 0->new Object[]{rank,70+4*rank};
                case 1->new Object[]{rank,decimal(5+rank*.25),420-rank*16,decimal(2+rank*.5)};
                case 2->new Object[]{rank,0,600-20*rank};
                default->new Object[]{8+2*rank};
            };
            default->new Object[]{new int[]{1+19*rank/12,9*Math.min(4,(rank+2)/3),240+13*rank,28+4*rank}[lane],60+5*rank};
        };
        return CollectorHelpersOverlay.tr("detail_"+branch+"_"+lane,values);
    }
    private static int projectedRank(int branch,int node,int lane,CompoundTag tag){
        int rank=HelperSkills.rank(tag,branch,lane);
        if(HelperSkills.has(tag,branch,node))return rank;
        for(int prerequisite=HelperSkills.parent(branch,node);prerequisite>=HelperSkills.START[lane];
                prerequisite=HelperSkills.parent(branch,prerequisite)){
            if(!HelperSkills.has(tag,branch,prerequisite))rank++;
        }
        return Math.max(HelperSkills.requiredRank(branch,node),rank)+1;
    }
    private static String decimal(double value){return String.format(Locale.ROOT,"%.2f",value).replaceAll("0+$","").replaceAll("\\.$","");}
}
