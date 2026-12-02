package com.mdk.cosmetic.client;

import java.util.UUID;
import com.mdk.cosmetic.CollectorShipCannon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.world.phys.Vec3;
import com.mdk.cosmetic.CollectorShipCannonBlockEntity;

/** A captured mouse drives the gun; the first-person sight is anchored above its actual barrel. */
public final class CollectorCannonScreen extends Screen {
    private static UUID closed;
    private CollectorShipCannon.ManualState state;
    private final EquipmentResonanceTheme theme=new EquipmentResonanceTheme();
    private float yaw,pitch;
    private int ticks;
    private boolean hasMouse,closing;
    private double lastMouseX,lastMouseY;
    private CameraType previousPerspective;
    private boolean captured;
    private final Object sessionLevel;
    private CollectorCannonScreen(CollectorShipCannon.ManualState initial){super(tr(initial.kind().equals("harpoon")?"title_harpoon":"title"));state=initial;yaw=initial.yaw();pitch=initial.pitch();sessionLevel=Minecraft.getInstance().level;}
    @Override protected void init(){
        if(previousPerspective==null)previousPerspective=minecraft.options.getCameraType();
        lockPerspective();hasMouse=false;
        if(!captured){InputConstants.grabMouse(minecraft.getWindow(), minecraft.mouseHandler.xpos(), minecraft.mouseHandler.ypos());captured=true;}
    }
    public static boolean aiming(){return Minecraft.getInstance().gui.screen() instanceof CollectorCannonScreen screen&&!screen.closing;}
    public static void lockPerspective(){
        var game=Minecraft.getInstance();
        if(game.options.getCameraType()!=CameraType.FIRST_PERSON){game.options.setCameraType(CameraType.FIRST_PERSON);if(game.level!=null)game.levelRenderer.invalidateCompiledGeometry(game.level, game.options, game.gameRenderer.mainCamera(), game.getBlockColors());}
        while(game.options.keyTogglePerspective.consumeClick()){}
    }
    /** Uses the same ship render transform and the same interpolated angles as the actual barrel. */
    public static CollectorShipViewClient.Frame cameraFrame(float partial){
        var game=Minecraft.getInstance();
        if(!(game.gui.screen() instanceof CollectorCannonScreen screen)||screen.closing||game.player==null||game.level==null||game.level!=screen.sessionLevel)return null;
        var state=screen.state;CollectorShipCannonBlockEntity gun=null;
        if(state.ship()!=null)gun=CollectorShipRenderer.cannon(state.ship(),state.cannon());
        else if(game.level.getBlockEntity(state.pos()) instanceof CollectorShipCannonBlockEntity candidate&&candidate.identity().equals(state.cannon()))gun=candidate;
        float yaw=gun==null?state.yaw():gun.yaw(partial),pitch=gun==null?state.pitch():gun.pitch(partial);
        float heading=state.facing().toYRot()+yaw;
        var forward=Vec3.directionFromRotation(-pitch,heading).normalize();
        var right=Vec3.directionFromRotation(0,heading+90);
        var up=right.cross(forward).normalize();
        var base=new Vec3(state.anchor().getX(),state.anchor().getY()+.25,state.anchor().getZ());
        if(state.ship()==null)base=base.add(.5,.5,.5);
        var muzzle=base.add(forward.scale(state.kind().equals("harpoon")?com.mdk.cosmetic.CollectorShipHarpoonBlockEntity.MUZZLE_DISTANCE:1.25));
        var camera=muzzle.subtract(forward.scale(.6)).add(up.scale(.48));
        var aim=muzzle.add(forward.scale(50));
        if(state.ship()!=null){var pose=CollectorShipRenderer.renderPose(state.ship());if(pose==null)return null;camera=pose.toWorld(camera);aim=pose.toWorld(aim);}
        var look=aim.subtract(camera).normalize();
        return new CollectorShipViewClient.Frame(camera,(float)Math.toDegrees(Math.atan2(-look.x,look.z)),(float)-Math.toDegrees(Math.atan2(look.y,look.horizontalDistance())));
    }
    private static Component tr(String key,Object...args){return Component.translatable("screen.mdkcosmetic.cannon."+key,args);}
    public static void receive(CollectorShipCannon.ManualState message){
        if(message.session().equals(closed))return;
        var game=Minecraft.getInstance();
        if(game.gui.screen() instanceof CollectorCannonScreen screen && screen.state.session().equals(message.session()))screen.state=message;
        else game.gui.setScreen(new CollectorCannonScreen(message));
    }
    public static void end(UUID session){
        closed=session;var game=Minecraft.getInstance();
        if(game.gui.screen() instanceof CollectorCannonScreen screen && screen.state.session().equals(session))game.gui.setScreen(null);
    }
    private void send(boolean fire,boolean close){net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorShipCannon.ManualInput(state.session(),yaw,pitch,fire,close));}
    @Override public void tick(){
        if(minecraft.player==null||minecraft.level!=sessionLevel){minecraft.gui.setScreen(null);return;}
        lockPerspective();
        long window=minecraft.getWindow().handle();
        yaw+=((InputConstants.isKeyDown(com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT)?1:0)-(InputConstants.isKeyDown(com.mojang.blaze3d.platform.InputConstants.KEY_LEFT)?1:0))*1.2F;
        pitch+=((InputConstants.isKeyDown(com.mojang.blaze3d.platform.InputConstants.KEY_UP)?1:0)-(InputConstants.isKeyDown(com.mojang.blaze3d.platform.InputConstants.KEY_DOWN)?1:0))*.8F;
        yaw=Math.clamp(yaw,-90,90);pitch=Math.clamp(pitch,-15,45);
        if(++ticks%3==0)send(false,false);
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mouseX,int mouseY,float partial){
        theme.update(minecraft.player);
        int w=Math.min(384,width-12),left=(width-w)/2,top=height-62;
        theme.background(g,left,top,w,55,net.minecraft.util.Util.getMillis()/1000D);
        g.centeredText(font,title,width/2,top+7,theme.accent());
        var status=!state.connected()?tr("disconnected"):state.cooldown()>0?tr("cooldown",(state.cooldown()+19)/20):tr("ready",state.cost());
        g.centeredText(font,status,width/2,top+21,state.connected()?0xFFE1D5F4:0xFFFFA68D);
        g.centeredText(font,tr("aim_controls"),width/2,top+37,0xFF9FB7CA);
        int cx=width/2,cy=height/2,color=state.connected()?0xFFEAF5FF:0xFFAE8997;
        g.fill(cx-7,cy,cx-2,cy+1,color);g.fill(cx+3,cy,cx+8,cy+1,color);
        g.fill(cx,cy-7,cx+1,cy-2,color);g.fill(cx,cy+3,cx+1,cy+8,color);
        g.fill(cx,cy,cx+1,cy+1,theme.accent());
    }
    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent mdkMouse, double dx, double dy){
        double x = mdkMouse.x(), y = mdkMouse.y(); int button = mdkMouse.button();
        return true;
    }
    @Override public void mouseMoved(double x,double y){
        if(hasMouse){
            double sensitivity=Math.pow(minecraft.options.sensitivity().get()*.6+.2,3)*8*.15;
            var window=minecraft.getWindow();
            double dx=(x-lastMouseX)*window.getScreenWidth()/window.getGuiScaledWidth();
            double dy=(y-lastMouseY)*window.getScreenHeight()/window.getGuiScaledHeight();
            yaw=Math.clamp(yaw+(float)(dx*sensitivity),-90,90);
            pitch=Math.clamp(pitch-(float)(dy*sensitivity)*(minecraft.options.invertMouseY().get()?-1:1),-15,45);send(false,false);
        }
        hasMouse=true;lastMouseX=x;lastMouseY=y;super.mouseMoved(x,y);
    }
    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent mdkMouse, boolean mdkDouble){
        double x = mdkMouse.x(), y = mdkMouse.y(); int button = mdkMouse.button();
        if(button==com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT)send(true,false);
        return true;
    }
    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent mdkKey){
        int key = mdkKey.key(), scan = mdkKey.keycode(), modifiers = mdkKey.modifiers();
        if(key==com.mojang.blaze3d.platform.InputConstants.KEY_RETURN || key==com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER){send(true,false);return true;}
        if(minecraft.options.keyTogglePerspective.matches(mdkKey)){lockPerspective();return true;}
        if(key>=com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT&&key<=com.mojang.blaze3d.platform.InputConstants.KEY_UP)return true;
        return super.keyPressed(mdkKey);
    }
    private void closeLease(){if(!closing){closing=true;closed=state.session();if(Minecraft.getInstance().getConnection()!=null)send(false,true);}}
    @Override public void onClose(){closeLease();super.onClose();}
    @Override public void removed(){
        closeLease();
        if(captured){InputConstants.releaseMouse(minecraft.getWindow(), minecraft.mouseHandler.xpos(), minecraft.mouseHandler.ypos());captured=false;}
        if(previousPerspective!=null){minecraft.options.setCameraType(previousPerspective);if(minecraft.level!=null)minecraft.levelRenderer.invalidateCompiledGeometry(minecraft.level, minecraft.options, minecraft.gameRenderer.mainCamera(), minecraft.getBlockColors());}
        super.removed();
    }
    @Override public boolean isPauseScreen(){return false;}
}
