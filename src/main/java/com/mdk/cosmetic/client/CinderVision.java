package com.mdk.cosmetic.client;
import com.mdk.cosmetic.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.material.FogType;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
public final class CinderVision {
    private static volatile boolean hideLava;
    public static boolean hidesLava(){return hideLava;}
    public static void tick(){
        var mc=Minecraft.getInstance();boolean next=active()&&mc.gameRenderer.mainCamera().getFluidInCamera()==FogType.LAVA;
        if(next!=hideLava){hideLava=next;if(mc.level!=null)mc.levelRenderer.invalidateCompiledGeometry(mc.level, mc.options, mc.gameRenderer.mainCamera(), mc.getBlockColors());}
    }
    private static boolean active(){var p=Minecraft.getInstance().player;return p!=null&&CinderEffects.wears(p,EquipmentSlot.HEAD)&&p.hasEffect(CinderRegistry.LAVA_VISION.holder());}
    public static boolean fog(ViewportEvent.RenderFog e){
        boolean canceled = false;
        listener: {
    if(active()&&e.getType()==FogType.LAVA){e.setNearPlaneDistance(0);e.setFarPlaneDistance(128);canceled = true;}
        }
        return canceled;
    }
    public static void color(ViewportEvent.ComputeFogColor e){if(active()&&e.getCamera().getFluidInCamera()==FogType.LAVA){e.setRed(.16F);e.setGreen(.08F);e.setBlue(.05F);}}
    public static boolean overlay(RenderBlockScreenEffectEvent e){
        boolean canceled = false;
        listener: {
    if(active()&&e.getOverlayType()==RenderBlockScreenEffectEvent.OverlayType.FIRE)canceled = true;
        }
        return canceled;
    }
}
