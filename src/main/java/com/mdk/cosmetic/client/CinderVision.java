package com.mdk.cosmetic.client;
import com.mdk.cosmetic.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.material.FogType;
import com.mdk.cosmetic.platform.client.ClientEvents.*;
public final class CinderVision {
    private static volatile boolean hideLava;
    public static boolean hidesLava(){return hideLava;}
    public static void tick(){
        var mc=Minecraft.getInstance();boolean next=active()&&mc.gameRenderer.mainCamera().getFluidInCamera()==FogType.LAVA;
        if(next!=hideLava){hideLava=next;if(mc.level!=null)mc.levelRenderer.invalidateCompiledGeometry(mc.level, mc.options, mc.gameRenderer.mainCamera(), mc.getBlockColors());}
    }
    private static boolean active(){var p=Minecraft.getInstance().player;return p!=null&&CinderEffects.wears(p,EquipmentSlot.HEAD)&&p.hasEffect(CinderRegistry.LAVA_VISION.holder());}
    public static void fog(ViewportEvent.RenderFog e){if(active()&&e.getType()==FogType.LAVA){e.setNearPlaneDistance(0);e.setFarPlaneDistance(128);e.setCanceled(true);}}
    public static void color(ViewportEvent.ComputeFogColor e){if(active()&&e.getCamera().getFluidInCamera()==FogType.LAVA){e.setRed(.16F);e.setGreen(.08F);e.setBlue(.05F);}}
    public static void overlay(RenderBlockScreenEffectEvent e){if(active()&&e.getOverlayType()==RenderBlockScreenEffectEvent.OverlayType.FIRE)e.setCanceled(true);}
}
