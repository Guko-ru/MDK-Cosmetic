package com.mdk.cosmetic.client;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.RenderType;

/** Transparent energy must not write depth over the soul/items behind it. */
final class CollectorMachineRenderTypes extends RenderType {
    private CollectorMachineRenderTypes(){super("collector_mechanical_energy",DefaultVertexFormat.POSITION_COLOR,VertexFormat.Mode.QUADS,2048,false,true,()->{},()->{});}
    static final RenderType SURFACE=create("collector_exterior_gradient",DefaultVertexFormat.POSITION_COLOR,VertexFormat.Mode.QUADS,2048,false,true,
            CompositeState.builder().setShaderState(RENDERTYPE_LIGHTNING_SHADER).setTransparencyState(TRANSLUCENT_TRANSPARENCY).setCullState(NO_CULL).setWriteMaskState(COLOR_DEPTH_WRITE).setOutputState(MAIN_TARGET).createCompositeState(false));
    static final RenderType ENERGY=create("collector_mechanical_energy",DefaultVertexFormat.POSITION_COLOR,VertexFormat.Mode.QUADS,2048,false,true,
            CompositeState.builder().setShaderState(RENDERTYPE_LIGHTNING_SHADER).setTransparencyState(TRANSLUCENT_TRANSPARENCY).setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE).setOutputState(MAIN_TARGET).createCompositeState(false));
}
