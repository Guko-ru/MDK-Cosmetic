package com.mdk.cosmetic.client;

import com.mdk.cosmetic.mixin.WorldProjectionAccess;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;

public final class WorldProjection {
    private WorldProjection() {}

    public static Matrix4f current(Camera camera,float partial) {
        var renderer=Minecraft.getInstance().gameRenderer;
        return renderer.getProjectionMatrix(((WorldProjectionAccess)renderer).mdk$fov(camera,partial,true));
    }
}
