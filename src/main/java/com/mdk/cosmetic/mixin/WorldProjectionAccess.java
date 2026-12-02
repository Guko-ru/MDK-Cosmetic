package com.mdk.cosmetic.mixin;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
@Mixin(GameRenderer.class)
public interface WorldProjectionAccess {
    @Invoker("getFov") float mdk$fov(Camera camera,float partial,boolean useSettings);
}
