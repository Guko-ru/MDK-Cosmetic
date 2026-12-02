package com.mdk.cosmetic.client;



import com.mdk.cosmetic.*;

import com.mojang.blaze3d.vertex.*;

import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;

import net.minecraft.client.renderer.*;

import net.minecraft.client.renderer.blockentity.*;

import net.minecraft.client.renderer.texture.OverlayTexture;

import net.minecraft.core.*;

import net.minecraft.resources.Identifier;

import net.minecraft.world.item.*;

import net.minecraft.world.level.block.entity.BlockEntity;

import net.minecraft.world.phys.*;

import java.util.*;

import static com.mdk.cosmetic.client.CollectorMachineMesh.*;



/** One coherent mechanism, three renderer roots. Casings need no per-block ticking entities. */

public final class CollectorMachineRenderer<T extends BlockEntity> implements ProceduralBlockRenderer<T> {

    private static final Identifier METAL=Identifier.fromNamespaceAndPath("mdkcosmetic","textures/block/collector_machine_brushed.png"),SOUL=Identifier.fromNamespaceAndPath("mdkcosmetic","textures/entity/collector_soul.png");

    private final CollectorSoulModel soul;

    private record Hologram(ItemStack stack,double x,double y,double z,float yaw,int seed){}

    public CollectorMachineRenderer(BlockEntityRendererProvider.Context context){soul=new CollectorSoulModel(context.bakeLayer(CollectorSoulModel.LAYER));}

    @Override public int getViewDistance(){return 64;}

    public AABB getRenderBoundingBox(T be){

        if(be instanceof CollectorMemoryCoreBlockEntity)return new AABB(be.getBlockPos()).expandTowards(0,4,0).inflate(2,0,2);

        return new AABB(be.getBlockPos()).inflate(be instanceof CollectorLinkBlockEntity?1:3);

    }

    @Override public void render(T be,float partial,PoseStack p,MultiBufferSource buffers,int light,int overlay, net.minecraft.world.phys.Vec3 camera){

        if(be.getLevel()==null)return;double time=be.getLevel().getGameTime()+partial;

        if(be instanceof CollectorLinkBlockEntity link)mouth(link,partial,time,p,buffers,light);

        else if(be instanceof CollectorSoulStorageBlockEntity storage)prison(storage,time,p,buffers,light);

        else if(be instanceof CollectorMemoryCoreBlockEntity memory){reactor(memory,time,p,buffers,light);CollectorAssemblyRenderer.render(memory,time,p,buffers,light);}

    }

    private static CollectorResonanceData binding(BlockEntity be){

        if(be instanceof CollectorMemoryCoreBlockEntity m)return m.resonance().powered()?m.resonance():null;

        BlockPos center=be.getBlockPos();if(be instanceof CollectorLinkBlockEntity link){var core=CollectorShipRenderer.blockEntity(center.relative(link.getBlockState().getValue(CollectorLinkBlock.FACING).getOpposite()),link.getLevel());if(core instanceof CollectorSoulStorageBlockEntity)center=core.getBlockPos();}

        return CollectorShipRenderer.blockEntity(center.below(2),be.getLevel()) instanceof CollectorMemoryCoreBlockEntity m&&m.resonance().powered()?m.resonance():null;

    }

    private static int hue(CollectorResonanceData r,double phase){return r==null||!r.powered()?0xFFFFFF:r.palette(phase);}

    private static double distance(BlockEntity be){return Minecraft.getInstance().gameRenderer.getMainCamera().position().distanceToSqr(CollectorShipRenderer.worldPosition(be.getBlockPos()));}

    private void prison(CollectorSoulStorageBlockEntity be,double t,PoseStack p,MultiBufferSource b,int light){

        p.pushPose();p.translate(.5,.51+Math.sin(t*.035)*.035,.5);p.scale(.58F,-.58F,-.58F);

        var soulState = new net.minecraft.client.renderer.entity.state.LivingEntityRenderState(); soulState.ageInTicks=(float)t; soul.setupAnim(soulState);soul.renderToBuffer(p,b.getBuffer(net.minecraft.client.renderer.rendertype.RenderTypes.entityTranslucentEmissive(SOUL)),net.minecraft.util.LightCoordsUtil.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,0xFFFFFFFF);p.popPose();

        if(!be.isAssembled()||distance(be)>40*40)return;

        var r=binding(be);List<Hologram> icons=new ArrayList<>();var surface=b.getBuffer(CollectorMachineRenderTypes.SURFACE);

        for(int x=-1;x<=1;x++)for(int y=-1;y<=1;y++)for(int z=-1;z<=1;z++){

            var at=be.getBlockPos().offset(x,y,z);if(!CollectorShipRenderer.blockState(at,be.getLevel()).is(MDKCosmetic.COLLECTOR_CASING.get()))continue;

            var item=CollectorProjection.item(at,(long)t,r!=null);

            for(var d:Direction.values()){

                if(d.getStepX()!=0&&x!=d.getStepX()||d.getStepY()!=0&&y!=d.getStepY()||d.getStepZ()!=0&&z!=d.getStepZ())continue;

                if(r!=null&&r.linked())panel(p,surface,x,y,z,d,r,t);

                if(distance(be)<24*24){int seed=at.hashCode();icons.add(new Hologram(item,x+.5+d.getStepX()*.515,y+.5+d.getStepY()*.515+Math.sin(t*.04+seed)*.022,z+.5+d.getStepZ()*.515,d.ordinal(),seed));}

            }

        }

        for(var icon:icons){p.pushPose();p.translate(icon.x,icon.y,icon.z);var dir=Direction.values()[(int)icon.yaw];orient(p,dir);p.mulPose(Axis.YP.rotationDegrees(180));double f=(t%40)/40;float fade=(float)Math.min(1,Math.min(f*9,(1-f)*9));p.scale(.30F*fade,.30F*fade,.30F*fade);ModelSubmission.render(icon.stack,ItemDisplayContext.FIXED,net.minecraft.util.LightCoordsUtil.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,p,b,be.getLevel(),icon.seed);p.popPose();}

    }

    private static void orient(PoseStack p,Direction d){if(d==Direction.UP)p.mulPose(Axis.XP.rotationDegrees(90));else if(d==Direction.DOWN)p.mulPose(Axis.XP.rotationDegrees(-90));else p.mulPose(Axis.YP.rotationDegrees(180-d.toYRot()));}

    private static void panel(PoseStack p,VertexConsumer out,int x,int y,int z,Direction d,CollectorResonanceData r,double t){

        p.pushPose();p.translate(x+.5,y+.5,z+.5);orient(p,d);

        double phase=t*.002+x*.11+y*.08+z*.11;

        double pulse=.5+.5*Math.sin(t*.018+x*.3+z*.3+y*.4);

        int[] c={CollectorResonanceData.mix(0,r.palette(phase),.22+.13*pulse),CollectorResonanceData.mix(0,r.palette(phase+.13),.62),CollectorResonanceData.mix(r.palette(phase+.35),0xFFFFFF,.06),CollectorResonanceData.mix(0,r.palette(phase+.22),.43)};

        // A dark backing in this same pass prevents the sky from whitening translucent tier-one fields.

        quad(p,out,new double[][]{{-.35,-.35,-.5018},{-.35,.35,-.5018},{.35,.35,-.5018},{.35,-.35,-.5018}},new int[]{0x03050A,0x03050A,0x03050A,0x03050A},.90F);

        // Mostly empty glass, with a moving low-opacity aurora behind the physical bevel.

        quad(p,out,new double[][]{{-.35,-.35,-.502},{-.35,.35,-.502},{.35,.35,-.502},{.35,-.35,-.502}},c,(float)(.38+.05*Math.sin(t*.025+y)));

        double phaseY=t*.003+x*.13+z*.17;double yy=-.28+.56*(phaseY-Math.floor(phaseY));

        quad(p,out,new double[][]{{-.34,yy,-.503},{-.34,yy+.008,-.503},{.34,yy+.008,-.503},{.34,yy,-.503}},c,.28F);

        for(double side:new double[]{-.36,.36})quad(p,out,new double[][]{{side-.003,-.32,-.504},{side-.003,.32,-.504},{side+.003,.32,-.504},{side+.003,-.32,-.504}},c,.72F);

        // Illuminated corner clamps share the same rhythm as the hardware bevels.

        for(int u:new int[]{-1,1})for(int v:new int[]{-1,1}){

            double xx=u*.30,yy2=v*.30;int color=r.palette(phase+(u+v)*.1);int[] cc={color,color,color,color};

            quad(p,out,new double[][]{{xx-u*.075,yy2-.006,-.505},{xx-u*.075,yy2+.006,-.505},{xx,yy2+.006,-.505},{xx,yy2-.006,-.505}},cc,.85F);

            quad(p,out,new double[][]{{xx-.006,yy2,-.505},{xx-.006,yy2-v*.075,-.505},{xx+.006,yy2-v*.075,-.505},{xx+.006,yy2,-.505}},cc,.85F);

        }

        p.popPose();

    }

    private static void reactor(CollectorMemoryCoreBlockEntity be,double t,PoseStack p,MultiBufferSource b,int light){

        var r=be.resonance();p.pushPose();p.translate(.5,.5,.5);

        var metal=b.getBuffer(net.minecraft.client.renderer.rendertype.RenderTypes.entitySolid(METAL));

        for(int ring=0;ring<3;ring++){p.pushPose();p.mulPose(Axis.XP.rotationDegrees(30+ring*53));p.mulPose(Axis.ZP.rotationDegrees(ring*57));p.mulPose(Axis.YP.rotationDegrees((float)t*(ring%2==0?1.3F:-1.8F)));ring(p,metal,.25+ring*.055,ring==1?0x9496A3:0x383B48,net.minecraft.util.LightCoordsUtil.FULL_BRIGHT);p.popPose();}

        p.popPose();var glow=b.getBuffer(CollectorMachineRenderTypes.ENERGY);

        spark(p,glow,.5,.5,.5,.19,hue(r,t*.005),.9F);

        for(int i=0;i<26;i++){double a=t*.115+i*2.399,y=.5+Math.sin(t*.074+i*1.7)*.31;double radius=.13+.19*(.5+.5*Math.sin(i+t*.06));spark(p,glow,.5+Math.cos(a)*radius,y,.5+Math.sin(a)*radius,.022+(i%3)*.004,hue(r,t*.002+i*.09),.75F);}

        if(distance(be)>40*40)return;int density=distance(be)<24*24?6:3;

        List<BlockPos> cells=new ArrayList<>();var surface=b.getBuffer(CollectorMachineRenderTypes.SURFACE);

        for(int x=-2;x<=2;x++)for(int y=0;y<=4;y++)for(int z=-2;z<=2;z++){

            var at=be.getBlockPos().offset(x,y,z);var state=CollectorShipRenderer.blockState(at,be.getLevel());boolean memory=state.is(MDKCosmetic.COLLECTOR_MEMORY_CASING.get()),meteor=state.is(MDKCosmetic.COLLECTOR_METEOR_BLOCK.get());if(!memory&&!meteor)continue;cells.add(new BlockPos(x,y,z));

            if(r.linked()&&r.powered())for(var d:Direction.values())if(!CollectorShipRenderer.blockState(at.relative(d),be.getLevel()).is(state.getBlock()))panel(p,surface,x,y,z,d,r,t);

        }

        glow=b.getBuffer(CollectorMachineRenderTypes.ENERGY);

        for(var cell:cells){int x=cell.getX(),y=cell.getY(),z=cell.getZ();var at=be.getBlockPos().offset(cell);boolean meteor=CollectorShipRenderer.blockState(at,be.getLevel()).is(MDKCosmetic.COLLECTOR_METEOR_BLOCK.get());int seed=at.hashCode();

            for(var d:Direction.values()){

                if(CollectorShipRenderer.blockState(at.relative(d),be.getLevel()).is(CollectorShipRenderer.blockState(at,be.getLevel()).getBlock()))continue;

                p.pushPose();p.translate(x+.5,y+.5,z+.5);orient(p,d);

                for(int i=0;i<(meteor?density+3:density);i++){

                    double a=t*(meteor?.035:.018)+seed+i*2.399,xx=Math.sin(a)*.29,yy=Math.cos(a*.79+i)*.28;

                    int color=r.linked()&&r.powered()?hue(r,t*.002+i*.13+seed*.01):meteor?0xF47AC5:0xFFFFFF;double size=meteor?.034:.022;

                    float alpha=(float)(.5+.4*(.5+.5*Math.sin(t*.09+i+seed)));int[] cc={color,color,color,color};

                    quad(p,glow,new double[][]{{xx-size,yy,-.509},{xx,yy+size,-.509},{xx+size,yy,-.509},{xx,yy-size,-.509}},cc,alpha*.22F);

                    size*=.37;quad(p,glow,new double[][]{{xx-size,yy,-.510},{xx,yy+size,-.510},{xx+size,yy,-.510},{xx,yy-size,-.510}},cc,alpha);

                }p.popPose();

            }

        }

        if(!r.powered())return;

        for(int x:new int[]{-2,2})for(int z:new int[]{-2,2}){boolean post=true;for(int y=0;y<=4;y++)if(!CollectorShipRenderer.blockState(be.getBlockPos().offset(x,y,z),be.getLevel()).is(MDKCosmetic.COLLECTOR_MEMORY_CASING.get()))post=false;if(post){int color=hue(r,t*.002);for(int face=0;face<2;face++){double px=x+.5+(face==0?Math.signum(x)*.507:0),pz=z+.5+(face==1?Math.signum(z)*.507:0);conduit(p,glow,px,.18,pz,px,4.82,pz,color,.68F);for(int i=0;i<4;i++){double yy=(t*.035+i)%4;spark(p,glow,px,yy+.5,pz,.04,color,.9F);}}}}

    }

    private static void mouth(CollectorLinkBlockEntity be,float partial,double t,PoseStack p,MultiBufferSource b,int light){

        var r=binding(be);float open=be.mouth(partial);open=open*open*(3-2*open);

        p.pushPose();p.translate(.5,.5,.5);p.mulPose(Axis.YP.rotationDegrees(180-be.getBlockState().getValue(CollectorLinkBlock.FACING).toYRot()));

        var metal=b.getBuffer(net.minecraft.client.renderer.rendertype.RenderTypes.entitySolid(METAL));

        for(int half=0;half<2;half++){

            int sign=half==0?1:-1;p.pushPose();p.translate(0,sign*.34,.12);p.mulPose(Axis.XP.rotationDegrees(sign*open*58));

            box(p,metal,-.38,sign==1?-.28:-.11,-.58,.38,sign==1?.11:.28,-.26,0x292C38,light);

            box(p,metal,-.35,sign==1?-.285:.25,-.59,.35,sign==1?-.25:.285,-.30,0x8B8C99,light);

            for(int tooth=0;tooth<5;tooth++){

                double x=-.29+tooth*.145+(sign<0?.035:0);p.pushPose();p.translate(x,-sign*.26,-.51);p.mulPose(Axis.ZP.rotationDegrees(45));box(p,metal,-.045,-.10,-.045,.045,.10,.045,0x7B7D89,light);p.popPose();

            }p.popPose();

        }

        var glow=b.getBuffer(CollectorMachineRenderTypes.ENERGY);

        for(int half=0;half<2;half++){int sign=half==0?1:-1;p.pushPose();p.translate(0,sign*.34,.12);p.mulPose(Axis.XP.rotationDegrees(sign*open*58));int c=hue(r,t*.002+half*.12);quad(p,glow,new double[][]{{-.31,-.007,-.592},{-.31,.007,-.592},{.31,.007,-.592},{.31,-.007,-.592}},new int[]{c,c,c,c},.75F);p.popPose();}

        for(int side:new int[]{-1,1})for(int i=0;i<3;i++)spark(p,glow,side*.37,-.18+i*.18,-.37,.025,hue(r,t*.002+i*.15),.7F);

        p.popPose();

    }

}

