package com.mdk.cosmetic.client;

import net.minecraft.client.renderer.ShapeRenderer;



import com.mdk.cosmetic.*;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;

import com.mojang.blaze3d.vertex.VertexFormat;

import java.util.List;

import net.minecraft.client.Minecraft;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import net.minecraft.client.gui.components.Button;

import net.minecraft.client.gui.components.Tooltip;

import net.minecraft.client.gui.screens.Screen;

import net.minecraft.client.multiplayer.ClientLevel;

import net.minecraft.client.renderer.LevelRenderer;



import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;

import net.minecraft.core.BlockPos;

import net.minecraft.core.Direction;

import net.minecraft.network.chat.Component;

import net.minecraft.world.InteractionHand;

import net.minecraft.world.item.ItemStack;

import net.minecraft.world.phys.AABB;

import net.minecraft.world.phys.BlockHitResult;

import net.minecraft.world.phys.HitResult;

import com.mdk.cosmetic.platform.Dist;

import com.mdk.cosmetic.platform.SubscribeEvent;

import com.mdk.cosmetic.platform.EventBusSubscriber;

import com.mdk.cosmetic.platform.client.ClientEvents.ClientTickEvent;

import com.mdk.cosmetic.platform.client.ClientEvents.InputEvent;

import com.mdk.cosmetic.platform.client.ClientEvents.RenderLevelStageEvent;

import com.mdk.cosmetic.platform.Networking;

import static com.mdk.cosmetic.MultitoolGeology.label;



@EventBusSubscriber(modid=MDKCosmetic.MOD_ID,value=Dist.CLIENT)

public final class MultitoolControl {

    private record Target(ClientLevel world,BlockPos center,Direction face,int size) {}

    private record Reading(ClientLevel world,List<BlockPos> cells,long expires) {}

    private static Target target;

    private static Reading reading;

    private static List<BlockPos> preview=List.of();

    private static final RenderType SURVEY_LINES = RenderType.create("mdkcosmetic_survey",
            net.minecraft.client.renderer.rendertype.RenderSetup.builder(
                    com.mojang.blaze3d.pipeline.RenderPipeline.builder(net.minecraft.client.renderer.RenderPipelines.LINES_SNIPPET)
                            .withLocation(net.minecraft.resources.Identifier.fromNamespaceAndPath("mdkcosmetic", "survey"))
                            .withDepthStencilState(java.util.Optional.empty())
                            .withColorTargetState(new com.mojang.blaze3d.pipeline.ColorTargetState(
                                    com.mojang.blaze3d.pipeline.BlendFunction.TRANSLUCENT))
                            .withCull(false).build()).bufferSize(1536).createRenderSetup());

    private MultitoolControl() {}

    @SubscribeEvent public static void open(InputEvent.InteractionKeyMappingTriggered event) {

        var mc=Minecraft.getInstance();

        if (!event.isUseItem() || event.getHand()!=InteractionHand.MAIN_HAND || mc.player==null || mc.screen!=null

                || mc.player.isSpectator() || mc.hitResult==null || mc.hitResult.getType()!=HitResult.Type.MISS

                || !PedestalSkills.isTool(mc.player.getMainHandItem())) return;

        event.setCanceled(true);

        event.setSwingHand(false);

        mc.setScreen(new Settings());

    }

    public static void receive(MultitoolGeology.Survey result) {

        var world=Minecraft.getInstance().level;

        if(world!=null && world.dimension().identifier().equals(result.dimension()))

            reading=new Reading(world,result.cells(),world.getGameTime()+100);

    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {

        var mc=Minecraft.getInstance();

        if(reading!=null && (reading.world!=mc.level || reading.world.getGameTime()>=reading.expires)) reading=null;

        if(mc.level!=null && mc.player!=null && !mc.player.isSpectator() && mc.screen==null

                && mc.hitResult instanceof BlockHitResult hit && hit.getType()==HitResult.Type.BLOCK) {

            var tool=mc.player.getMainHandItem();

            int size=MultitoolExcavation.selectedSize(tool);

            if(size>1 && MultitoolExcavation.eligible(mc.level,hit.getBlockPos(),tool)) {

                var next=new Target(mc.level,hit.getBlockPos(),hit.getDirection(),size);

                if(!next.equals(target)||mc.level.getGameTime()%4==0) {

                    target=next;

                    preview=MultitoolExcavation.footprint(next.center,next.face,size).stream()

                            .filter(p->MultitoolExcavation.eligible(mc.level,p,tool)).toList();

                }

                return;

            }

        }

        target=null;

        preview=List.of();

    }

    @SubscribeEvent public static void draw(RenderLevelStageEvent event) {

        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS)return;

        var mc=Minecraft.getInstance();

        if(mc.player==null||mc.options.hideGui||mc.screen!=null||!PedestalSkills.isTool(mc.player.getMainHandItem())

                ||preview.isEmpty()&&reading==null)return;

        var poses=event.getPoseStack();

        var eye=event.getCamera().position();

        poses.pushPose();poses.translate(-eye.x,-eye.y,-eye.z);

        var buffers=mc.renderBuffers().bufferSource();

        if(!preview.isEmpty()) {

            var lines=buffers.getBuffer(RenderTypes.lines());

            for(var pos:preview) com.mdk.cosmetic.client.RenderBounds.wire(poses,lines,new AABB(pos).inflate(.001),.3f,.82f,.88f,.5f);

            buffers.endBatch(RenderTypes.lines());

        }

        if(reading!=null&&reading.world==mc.level&&!reading.cells.isEmpty()) {

            var lines=buffers.getBuffer(SURVEY_LINES);

            for(var pos:reading.cells) com.mdk.cosmetic.client.RenderBounds.wire(poses,lines,new AABB(pos).deflate(.025),1f,.72f,.28f,.85f);

            buffers.endBatch(SURVEY_LINES);

        }

        poses.popPose();

    }

    public static final class Settings extends Screen {

        private final EquipmentResonanceTheme theme=new EquipmentResonanceTheme(true);

        private int slot,x,y,w,h;

        private ItemStack shown=ItemStack.EMPTY;

        public Settings(){super(label("title"));}

        private ItemStack tool(){return minecraft.player.getMainHandItem();}

        @Override protected void init() {

            if(minecraft.player==null)return;

            slot=minecraft.player.getInventory().getSelectedSlot();

            shown=tool().copy();

            w=Math.min(width-8,316);h=Math.min(height-6,248);

            x=(width-w)/2;y=(height-h)/2;

            int cw=(w-26)/3,ch=(h-156)/3;

            for(int n=1;n<=9;n++) {

                var button=new Control(x+10+(n-1)%3*(cw+3),y+43+(n-1)/3*(ch+3),cw,ch,

                        Component.literal(n+" × "+n),n,n==MultitoolExcavation.selectedSize(shown));

                button.active=n<=MultitoolExcavation.maxSize(PedestalSkills.level(shown,PedestalSkills.Skill.EXCAVATION));

                if(!button.active)button.setTooltip(Tooltip.create(label("requires",MultitoolExcavation.requiredLevel(n))));

                addRenderableWidget(button);

            }

            var locale=java.util.Locale.forLanguageTag(minecraft.getLanguageManager().getSelected().replace('_','-'));

            var numbers=java.text.NumberFormat.getNumberInstance(locale);

            for(int row=0;row<2;row++) {

                int setting=row==0?MultitoolTuning.SCAN:MultitoolTuning.DRILL,kw=(w-83)/5;

                for(int m=0;m<5;m++) {

                    Component name=setting==MultitoolTuning.SCAN?(m==0?label("manual"):label("seconds",numbers.format(MultitoolTuning.period(m)/20.0)))

                            :Component.literal("×"+numbers.format(MultitoolTuning.speed(m)));

                    var button=new Control(x+73+m*kw,y+h-96+row*26,kw-2,22,name,setting+m,MultitoolTuning.mode(shown,setting)==m);

                    button.active=MultitoolTuning.rank(shown,setting)>=MultitoolTuning.unlock(m);

                    button.setTooltip(Tooltip.create(button.active?label(setting==MultitoolTuning.SCAN?"auto_tip":"pace_tip"):label("requires",MultitoolTuning.unlock(m))));

                    addRenderableWidget(button);

                }

            }

            int scan=PedestalSkills.level(shown,PedestalSkills.Skill.GEO_SCAN);

            var survey=new Control(x+10,y+h-36,w-20,25,label("survey"),0,false);

            survey.active=scan>0;

            survey.setTooltip(Tooltip.create(scan>0?label("radius",MultitoolGeology.radius(scan)):label("survey_locked")));

            addRenderableWidget(survey);

        }

        @Override public void tick() {

            if(minecraft.player==null||minecraft.player.getInventory().getSelectedSlot()!=slot||!PedestalSkills.isTool(tool())){onClose();return;}

            if(!ItemStack.isSameItemSameComponents(tool(),shown))rebuildWidgets();

        }

        private final class Control extends Button {

            private final int action;

            private final boolean selected;

            Control(int x,int y,int w,int h,Component name,int action,boolean selected) {

                super(x,y,w,h,name,b->{Networking.sendToServer(new MultitoolGeology.Action(slot,action));if(action==0)onClose();},DEFAULT_NARRATION);

                this.action=action;this.selected=selected;

            }

            @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float partial) {

                int a=theme.accent(),l=getX(),t=getY(),r=l+getWidth(),b=t+getHeight(),cy=(t+b)/2;

                int rim=selected?a:isHoveredOrFocused()&&active?EquipmentResonanceTheme.mix(0xffaf9686,a,.65):active?0xff735d58:0xff47414b;

                g.fillGradient(l,t,r,b,theme.tint(selected?0xff463849:0xff312c36),theme.tint(0xff211f28));

                EquipmentResonanceTheme.frame(g,l,t,getWidth(),getHeight(),rim);

                if(selected)g.fill(l+3,b-2,r-3,b-1,a);

                int color=active?0xfff1e8e5:0xff928998;

                if(action>=10) {g.centeredText(font,getMessage(),(l+r)/2,cy-4,color);return;}

                if(action==0) PedestalGlyphs.draw(g,PedestalSkills.Skill.GEO_SCAN,l+7,cy-10,20);

                else {

                    int step=action<=4?3:2,origin=l+16-action*step/2;

                    for(int row=0;row<action;row++)for(int col=0;col<action;col++){

                        int px=origin+col*step,py=cy-action*step/2+row*step;

                        g.fill(px,py,px+step-1,py+step-1,selected?a:color);

                    }

                }

                g.text(font,getMessage(),l+31,cy-4,color,false);

                if(!active)PedestalGlyphs.draw(g,19,r-13,cy-5,10);

            }

        }

        @Override public boolean isPauseScreen(){return false;}

        @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float partial){

            extractTransparentBackground(g);

            theme.update(minecraft.player);

            g.fillGradient(x,y,x+w,y+h,theme.tint(0xff302a36),theme.tint(0xff191820));

            EquipmentResonanceTheme.frame(g,x,y,w,h,theme.accent());

            theme.slot(g,x+16,y+13);g.fakeItem(shown,x+16,y+13);

            g.text(font,title,x+44,y+8,theme.accent(),false);

            int n=MultitoolExcavation.selectedSize(shown);

            g.text(font,label("current",PedestalSkills.tier(shown),n+" × "+n),x+44,y+24,0xffded1df,false);

            g.text(font,label("cadence"),x+10,y+h-89,theme.accent(),false);

            g.text(font,label("pace"),x+10,y+h-63,theme.accent(),false);

        }

    }

}

