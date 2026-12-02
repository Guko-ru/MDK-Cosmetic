package com.mdk.cosmetic.client.eyes;

import com.mdk.cosmetic.client.EquipmentResonanceTheme;
import com.mdk.cosmetic.eyes.*;
import com.mojang.authlib.GameProfile;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.*;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import org.joml.Quaternionf;
import org.joml.Vector3f;




/** Modal child of the equipment screen: opening it never closes or recreates the inventory menu. */

public final class EyeEditorOverlay {

    private enum Route { CHOICE, EYES, BODY }

    private Route route = Route.CHOICE;

    private boolean bodySaved;

    private final BodyEditorOverlay bodyEditor = new BodyEditorOverlay(this::showChoice, this::savedBody);

    public boolean open;

    private int page,layer,brush,variant,strength=1,frequency=1,animations=EyeProfile.ALL,leftLid=-1,rightLid=-1;

    private long left,right,outerLeft,outerRight,protectedBase,protectedOuter;

    private boolean enabled=true,showOuter=true,compare,dragging,hexFocus;

    private int anchorX,anchorY,cursorX=1,cursorY=5;

    private long dragBefore;

    private int ox,oy,accent=0xFFBD95F3;

    private String notice="";

    private final ArrayDeque<EyeProfile> undo=new ArrayDeque<>();

    private EyeClient.Source source;

    private AbstractClientPlayer owner;

    private RemotePlayer preview;

    private EyeAnimation clip;

    private EditBox hex;

    private long savedUntil;

    public static Component tr(String key,Object...args){return Component.translatable("screen.mdkcosmetic.eyes."+key,args);}

    private Minecraft mc(){return Minecraft.getInstance();}

    private boolean in(double x,double y,int a,int b,int w,int h){return x>=a&&x<a+w&&y>=b&&y<b+h;}

    private void box(GuiGraphicsExtractor g,int x,int y,int w,int h,int color){g.fill(ox+x,oy+y,ox+x+w,oy+y+h,color);}

    private void frame(GuiGraphicsExtractor g,int x,int y,int w,int h,int color){box(g,x,y,w,1,color);box(g,x,y+h-1,w,1,color);box(g,x,y,1,h,color);box(g,x+w-1,y,1,h,color);}

    private void label(GuiGraphicsExtractor g,Component text,int x,int y,int max,int color){g.text(mc().font,mc().font.plainSubstrByWidth(text.getString(),max),ox+x,oy+y,color,false);}

    private void lines(GuiGraphicsExtractor g,Component text,int x,int y,int w,int color){for(var line:mc().font.split(text,w)){g.text(mc().font,line,ox+x,oy+y,color,false);y+=11;}}

    private void button(GuiGraphicsExtractor g,Component text,int x,int y,int w,int h,boolean selected,boolean available){box(g,x,y,w,h,selected?EquipmentResonanceTheme.mix(0xFF162432,accent,.28):0xFF1B2D3C);frame(g,x,y,w,h,available?(selected?accent:0xFF476074):0xFF2C3A49);label(g,text,x+7,y+(h-8)/2,w-13,available?0xFFE6F3FC:0xFF617889);}

    public static void drawEntry(GuiGraphicsExtractor g,int x,int y,int accent,double time){

        g.fill(x,y,x+65,y+19,EquipmentResonanceTheme.mix(0xFF162533,accent,.13+.025*Math.sin(time*2)));

        g.outline(x,y,65,19,accent);int cy=y+9;

        for(int i=0;i<9;i++){int h=Math.min(i,8-i)/2;g.fill(x+5+i,cy-h,x+6+i,cy+h+1,accent);}g.fill(x+8,cy-1,x+11,cy+2,0xFF15232E);

        g.text(Minecraft.getInstance().font,tr("entry"),x+18,y+6,0xFFE6F1FC,false);

    }

    public void open(AbstractClientPlayer player){

        route=Route.EYES;

        owner=player;source=EyeClient.source(player.getSkin().body().texturePath());page=0;variant=0;layer=0;brush=0;notice="";undo.clear();clip=null;compare=false;showOuter=true;hexFocus=false;

        if(source!=null){var p=EyeClient.resolve(source,EyeClient.preferred(player.getUUID(),source),true);set(p);if(!p.hasEyes())notice="not_found";else if(!source.detection().confident())notice="review";}

        preview=new RemotePlayer(mc().level,new GameProfile(player.getUUID(),player.getGameProfile().name())){{getEntityData().set(DATA_PLAYER_MODE_CUSTOMISATION,(byte)127);}@Override public PlayerSkin getSkin(){return owner.getSkin();}};

        preview.setNoGravity(true);

        open=true;update();

    }

    public void choose(AbstractClientPlayer player){

        owner=player;

        showChoice();

    }

    private void showChoice(){

        if(owner!=null)EyeClient.clearPreview(owner.getUUID());

        bodyEditor.close();

        route=Route.CHOICE;

        open=true;

        dragging=hexFocus=false;

    }

    private void savedBody(){

        bodySaved=true;

        savedUntil=net.minecraft.util.Util.getMillis()+3500;

        close();

    }

    private void set(EyeProfile p){enabled=p.enabled();left=p.left();right=p.right();outerLeft=p.outerLeft();outerRight=p.outerRight();protectedBase=p.protectedBase();protectedOuter=p.protectedOuter();leftLid=p.leftLid();rightLid=p.rightLid();strength=p.strength();frequency=p.frequency();animations=p.animations();}

    public EyeProfile draft(){return new EyeProfile(enabled,false,source==null?"":source.hash(),left,right,outerLeft,outerRight,protectedBase,protectedOuter,leftLid,rightLid,strength,frequency,animations);}

    private void checkpoint(){undo.push(draft());while(undo.size()>40)undo.removeLast();}

    private void update(){if(owner!=null){EyeProfile profile=draft();if(compare)profile=profile.enabled(false);else if(clip!=null)profile=profile.enabled(true);EyeClient.preview(owner.getUUID(),profile,clip);}}

    public void close(){if(owner!=null)EyeClient.clearPreview(owner.getUUID());bodyEditor.close();open=false;dragging=hexFocus=false;}

    public boolean savedNotice(){return net.minecraft.util.Util.getMillis()<savedUntil;}

    public Component savedLabel(){return bodySaved?BodyEditorOverlay.tr("saved"):tr("saved");}

    private void automatic(boolean next){if(source==null||!source.detection().found()){notice="not_found";return;}checkpoint();if(next)variant=(variant+1)%source.detection().candidates().size();else variant=0;var c=source.detection().candidates().get(variant);left=c.left();right=c.right();outerLeft=outerRight=0;enabled=true;notice=source.detection().confident()?"found":"review";update();}

    private long mask(){return layer==0?(brush==0?left:brush==1?right:protectedBase):(brush==0?outerLeft:brush==1?outerRight:protectedOuter);}

    private void mask(long value){if(layer==0){if(brush==0){left=value;right&=~value;}else if(brush==1){right=value;left&=~value;}else protectedBase=value;}else{if(brush==0){outerLeft=value;outerRight&=~value;}else if(brush==1){outerRight=value;outerLeft&=~value;}else protectedOuter=value;}}

    private void color(int rgb){checkpoint();if(brush==1)rightLid=rgb;else if(brush==0)leftLid=rgb;else leftLid=rightLid=rgb;update();}

    private void pickColour(){int[] pixels=layer==0?source.pixels().base():source.pixels().outer();int colour=pixels[cursorY*8+cursorX];if((colour>>>24)>0)color(colour&0xFFFFFF);}

    public void render(GuiGraphicsExtractor g,int parentLeft,int parentTop,int width,int height,int mouseX,int mouseY,int color){

        if(!open)return;

        if(route==Route.BODY){bodyEditor.render(g,parentLeft,parentTop,width,height,mouseX,mouseY,color);return;}

        if(route==Route.CHOICE){renderChoice(g,parentLeft,parentTop,width,height,color);return;}

        ox=parentLeft+(width-474)/2;oy=parentTop+(height-280)/2;accent=color;

        g.pose().pushMatrix();g.nextStratum(); g.pose().translate(0, 0);g.fill(parentLeft,parentTop,parentLeft+width,parentTop+height,0xD9070F19);box(g,0,0,474,280,0xFF101B28);frame(g,0,0,474,280,accent);

        g.fillGradient(ox+1,oy+1,ox+473,oy+38,EquipmentResonanceTheme.mix(0xFF192A3A,accent,.22),0xFF101B28);

        label(g,tr("title"),12,10,310,0xFFEAF5FD);label(g,tr("subtitle"),12,23,400,0xFF95ACBF);button(g,Component.empty(),446,8,18,18,false,true);

        for(int i=0;i<7;i++){box(g,451+i,13+i,1,1,0xFFCEDFE9);box(g,457-i,13+i,1,1,0xFFCEDFE9);}

        for(int i=0;i<3;i++)button(g,tr("tab_"+i),12+i*151,41,147,20,page==i,true);

        box(g,12,69,196,174,0xFF142432);frame(g,12,69,196,174,0xFF2D4B5B);

        if(source==null){lines(g,tr("loading"),225,83,232,0xFFB3C8D8);source=EyeClient.source(owner.getSkin().body().texturePath());if(source!=null){set(EyeClient.resolve(source,EyeClient.preferred(owner.getUUID(),source),true));update();}}

        if(source!=null){if(page==1)face(g);else portrait(g);if(page==0)quick(g);else if(page==1)advanced(g,mouseX,mouseY);else animationList(g,mouseX,mouseY);}

        if(!notice.isEmpty())label(g,tr(notice),13,247,287,notice.equals("save_failed")?0xFFFF9C91:0xFF9FBCCD);

        button(g,tr("cancel"),304,250,73,20,false,true);button(g,tr("save"),383,250,79,20,true,source!=null&&(!enabled||draft().hasEyes()));

        g.pose().popMatrix();

    }

    private void renderChoice(GuiGraphicsExtractor g,int parentLeft,int parentTop,int width,int height,int color){

        ox=parentLeft+(width-312)/2;oy=parentTop+(height-119)/2;accent=color;

        g.pose().pushMatrix();g.nextStratum(); g.pose().translate(0, 0);

        g.fill(parentLeft,parentTop,parentLeft+width,parentTop+height,0xD9070F19);

        box(g,0,0,312,119,0xFF101B28);frame(g,0,0,312,119,accent);

        g.fillGradient(ox+1,oy+1,ox+311,oy+36,EquipmentResonanceTheme.mix(0xFF192A3A,accent,.22),0xFF101B28);

        label(g,tr("entry"),14,12,190,0xFFEAF5FD);

        button(g,Component.literal("×"),277,7,20,19,false,true);

        button(g,BodyEditorOverlay.tr("entry_eyes"),14,43,139,32,true,true);

        button(g,BodyEditorOverlay.tr("entry_body"),159,43,139,32,true,true);

        lines(g,BodyEditorOverlay.tr("entry_hint"),14,86,283,0xFF9CB5C9);

        g.pose().popMatrix();

    }

    private void portrait(GuiGraphicsExtractor g){

        label(g,tr("preview"),22,76,174,0xFFA8C7D8);preview.tickCount=owner.tickCount;preview.yBodyRot=180;preview.setYRot(180);preview.yHeadRot=preview.yHeadRotO=180;preview.setXRot(0);

        g.enableScissor(ox + 14, oy + 90, ox + 206, oy + 222);

        com.mdk.cosmetic.client.GuiEntityPreview.draw(g,ox+14,oy+90,ox+206,oy+228,185,new Vector3f(0,1.62f,0),new Quaternionf().rotateZ((float)Math.PI).rotateY(-.11f),new Quaternionf(),preview);g.disableScissor();

        label(g,clip==null?tr("live"):Component.translatable(clip.translation()),22,229,175,accent);

    }

    private void face(GuiGraphicsExtractor g){

        var texture=compare?owner.getSkin().body().texturePath():EyeClient.texture(owner,owner.getSkin().body().texturePath());

        // Normalized UVs use a logical 64x64 skin, regardless of the uploaded texture resolution.

        g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, texture, ox+28, oy+78, 8, 8, 160, 160, 8, 8, 64, 64);if(showOuter)g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, texture, ox+28, oy+78, 40, 8, 160, 160, 8, 8, 64, 64);

        for(int i=0;i<8;i++){box(g,28+i*20,78,1,160,0x405C8194);box(g,28,78+i*20,160,1,0x405C8194);}

        long[] masks=layer==0?new long[]{left,right,protectedBase}:new long[]{outerLeft,outerRight,protectedOuter};

        for(int k=0;k<3;k++)for(int i=0;i<64;i++)if((masks[k]&(1L<<i))!=0)frame(g,28+i%8*20,78+i/8*20,20,20,k==2?0xFFFFC780:k==0?0xFF72E6ED:0xFFBE9DFA);

        frame(g,28+cursorX*20,78+cursorY*20,20,20,0xFFEAF6FD);

    }

    private void quick(GuiGraphicsExtractor g){

        int[] l=EyeProfile.bounds(left|outerLeft),r=EyeProfile.bounds(right|outerRight);label(g,tr("detected",l[2],l[3],r[2],r[3]),222,76,237,accent);lines(g,tr("quick_hint"),222,91,237,0xFF95ACBF);

        button(g,tr("auto"),222,121,115,21,false,true);button(g,tr("alternative"),343,121,119,21,false,source.detection().candidates().size()>1);

        button(g,tr(enabled?"enabled":"disabled"),222,149,240,21,enabled,true);

        button(g,tr("strength_"+strength),222,177,116,21,false,true);button(g,tr("frequency_"+frequency),344,177,118,21,false,true);

        button(g,tr("test_blink"),222,205,116,22,false,true);button(g,tr(compare?"animated":"original"),344,205,118,22,compare,true);

        label(g,tr("advanced_hint"),222,234,238,0xFF7F9DAF);

    }

    private void advanced(GuiGraphicsExtractor g,int mx,int my){

        button(g,tr("layer_"+layer),222,73,240,19,false,true);button(g,tr("brush_"+brush),222,97,240,19,true,true);

        lines(g,tr(brush==3?"pipette_hint":"drag_hint"),222,122,238,0xFF95ADBD);

        button(g,tr("lid_auto"),222,151,91,19,leftLid<0&&rightLid<0,true);

        int[] palette=source.pixels().palette();for(int i=0;i<Math.min(4,palette.length);i++){box(g,320+i*23,151,19,19,0xFF000000|palette[i]);frame(g,320+i*23,151,19,19,0xFFB0CADB);}

        label(g,tr("hex"),222,182,80,0xFFB2C8D7);

        if(hex==null){hex=new EditBox(mc().font,ox+282,oy+177,89,18,tr("hex"));hex.setMaxLength(6);com.mdk.cosmetic.platform.client.EditBoxFilter.set(hex, s->s.matches("[a-fA-F0-9]*"));hex.setValue("F1DCCD");}

        hex.setPosition(ox+282,oy+177);hex.setFocused(hexFocus);hex.extractRenderState(g,mx,my,0);button(g,tr("apply_color"),378,177,84,19,false,hex.getValue().length()==6);

        button(g,tr("undo"),222,203,114,19,false,!undo.isEmpty());button(g,tr(showOuter?"outer_on":"outer_off"),343,203,119,19,showOuter,true);

        box(g,222,232,6,6,0xFF72E6ED);

        label(g,tr("legend_left"),232,231,49,0xFF97AEC0);

        box(g,288,232,6,6,0xFFBE9DFA);

        label(g,tr("legend_right"),298,231,57,0xFF97AEC0);

        box(g,362,232,6,6,0xFFFFC780);

        label(g,tr("legend_protected"),372,231,90,0xFF97AEC0);

    }

    private void animationList(GuiGraphicsExtractor g,int mx,int my){

        label(g,tr("animations_hint"),222,73,238,0xFF9EB6C9);

        var choices=EyeAnimation.values();

        for(int i=0;i<choices.length;i++){

            var animation=choices[i];int y=89+i*11;boolean enabled=(animations&(1<<i))!=0;

            boolean hovered=in(mx-ox,my-oy,220,y-1,242,11);

            if(animation==clip||hovered)box(g,220,y-1,242,11,EquipmentResonanceTheme.mix(0xFF1A2B3C,accent,animation==clip?.20:.09));

            label(g,Component.translatable(animation.translation()),226,y,215,enabled?0xFFDFEDF7:0xFF718697);

            frame(g,450,y,8,8,enabled?accent:0xFF536879);

            if(enabled){box(g,451,y+4,1,1,accent);box(g,452,y+5,1,1,accent);for(int k=0;k<4;k++)box(g,453+k,y+4-k,1,1,accent);}

        }

    }

    public boolean click(double parentX,double parentY,int button,int parentWidth,int parentHeight){

        if(!open)return false;

        if(route==Route.BODY)return bodyEditor.click(parentX,parentY,button,parentWidth,parentHeight);

        if(route==Route.CHOICE){

            double choiceX=parentX-(parentWidth-312)/2,choiceY=parentY-(parentHeight-119)/2;

            if(button==0 && in(choiceX,choiceY,277,7,20,19))close();

            else if(button==0 && in(choiceX,choiceY,14,43,139,32))open(owner);

            else if(button==0 && in(choiceX,choiceY,159,43,139,32)){bodyEditor.open(owner);route=Route.BODY;}

            return true;

        }

        double x=parentX-(parentWidth-474)/2,y=parentY-(parentHeight-280)/2;

        if(button==0&&in(x,y,446,8,18,18)){close();return true;}

        if(button==0&&in(x,y,304,250,73,20)){close();return true;}

        if(button==0&&in(x,y,383,250,79,20)&&source!=null&&(!enabled||draft().hasEyes())){if(EyeClient.save(owner.getUUID(),draft())){bodySaved=false;savedUntil=net.minecraft.util.Util.getMillis()+3500;close();}else notice="save_failed";return true;}

        for(int i=0;i<3;i++)if(button==0&&in(x,y,12+i*151,41,147,20)){page=i;hexFocus=false;return true;}

        if(source==null)return true;

        if(page==0&&button==0){

            if(in(x,y,222,121,115,21))automatic(false);else if(in(x,y,343,121,119,21))automatic(true);

            else if(in(x,y,222,149,240,21)){checkpoint();enabled=!enabled;update();}

            else if(in(x,y,222,177,116,21)){strength=(strength+1)%3;update();}

            else if(in(x,y,344,177,118,21)){frequency=(frequency+1)%3;update();}

            else if(in(x,y,222,205,116,22)){clip=EyeAnimation.IDLE_BLINK;compare=false;update();}

            else if(in(x,y,344,205,118,22)){compare=!compare;update();}

        }else if(page==1){

            if(in(x,y,28,78,160,160)){cursorX=(int)(x-28)/20;cursorY=(int)(y-78)/20;if(brush==3){pickColour();return true;}

                checkpoint();if(button==1){mask(mask()&~EyeProfile.bit(cursorX,cursorY));update();}else if(button==0){dragging=true;anchorX=cursorX;anchorY=cursorY;dragBefore=mask();mask(brush==2?dragBefore|EyeProfile.bit(cursorX,cursorY):EyeProfile.bit(cursorX,cursorY));update();}return true;}

            if(button==0){

                hexFocus=hex!=null&&hex.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(ox+x,oy+y,new net.minecraft.client.input.MouseButtonInfo(button, 0)),false);

                if(in(x,y,222,73,240,19)){layer=1-layer;}

                else if(in(x,y,222,97,240,19)){brush=(brush+1)%4;}

                else if(in(x,y,222,151,91,19))color(-1);

                else if(in(x,y,320,151,92,19)){int i=(int)(x-320)/23;var palette=source.pixels().palette();if(i<palette.length)color(palette[i]&0xFFFFFF);}

                else if(in(x,y,378,177,84,19)&&hex!=null&&hex.getValue().length()==6){color(Integer.parseInt(hex.getValue(),16));hexFocus=false;}

                else if(in(x,y,222,203,114,19)&&!undo.isEmpty()){set(undo.pop());update();}

                else if(in(x,y,343,203,119,19)){showOuter=!showOuter;}

            }

        }else if(page==2&&button==0&&x>=220&&x<462&&y>=89&&y<243){int i=(int)(y-89)/11;if(i<EyeAnimation.values().length){if(x>=446)animations^=1<<i;else clip=EyeAnimation.values()[i];compare=false;update();}}

        return true;

    }

    public boolean drag(double parentX,double parentY,int button,int parentWidth,int parentHeight){if(!open)return false;if(route==Route.BODY)return bodyEditor.drag(parentX,button,parentWidth);if(!dragging||button!=0)return true;double x=parentX-(parentWidth-474)/2,y=parentY-(parentHeight-280)/2;cursorX=Math.clamp((int)(x-28)/20,0,7);cursorY=Math.clamp((int)(y-78)/20,0,7);int w=Math.min(4,Math.abs(cursorX-anchorX)+1),h=Math.min(4,Math.abs(cursorY-anchorY)+1);long rectangle=EyeProfile.rectangle(Math.min(cursorX,anchorX),Math.min(cursorY,anchorY),w,h);mask(brush==2?dragBefore|rectangle:rectangle);update();return true;}

    public boolean release(){if(route==Route.BODY&&open)return bodyEditor.release();dragging=false;return open;}

    public boolean character(char c,int mods){return open&&route==Route.EYES&&page==1&&hexFocus&&hex!=null&&hex.charTyped(new net.minecraft.client.input.CharacterEvent(c));}

    public boolean key(int key,int scan,int mods){

        if(!open)return false;if(route==Route.BODY)return bodyEditor.key(key);if(route==Route.CHOICE){if(key==256)close();return true;}if(key==256){if(hexFocus)hexFocus=false;else close();return true;}if(hexFocus&&hex!=null){hex.keyPressed(new net.minecraft.client.input.KeyEvent(key,scan,mods));return true;}

        if(page==1){if(key==263)cursorX=Math.max(0,cursorX-1);else if(key==262)cursorX=Math.min(7,cursorX+1);else if(key==265)cursorY=Math.max(0,cursorY-1);else if(key==264)cursorY=Math.min(7,cursorY+1);else if(key==32||key==257){if(brush==3)pickColour();else{checkpoint();mask(mask()^EyeProfile.bit(cursorX,cursorY));update();}}else if(key==90&&(mods&2)!=0&&!undo.isEmpty()){set(undo.pop());update();}}

        return true;

    }

}



