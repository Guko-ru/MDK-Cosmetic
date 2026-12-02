package com.mdk.cosmetic.client;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemDisplayContext;
import com.mojang.blaze3d.vertex.PoseStack;
public final class ModelSubmission {
 public static void item(ItemStack stack,ItemDisplayContext display,int light,int overlay,PoseStack pose,SubmitNodeCollector queue,int seed,int outline){var client=Minecraft.getInstance();var state=new ItemStackRenderState();client.getItemModelResolver().updateForTopItem(state,stack,display,client.level,null,seed);state.submit(pose,queue,light,overlay,outline);}

 public static void render(ItemStack stack, ItemDisplayContext display, int light, int overlay, PoseStack pose,
         net.minecraft.client.renderer.MultiBufferSource buffers, net.minecraft.world.level.Level level, int seed) {
     item(stack, display, light, overlay, pose, ((DeferredGeometry) buffers).queue(), seed,
             net.minecraft.client.renderer.entity.state.EntityRenderState.NO_OUTLINE, level, null);
 }

 public static void item(ItemStack stack, ItemDisplayContext display, int light, int overlay, PoseStack pose,
         SubmitNodeCollector queue, int seed, int outline, net.minecraft.world.level.Level level,
         net.minecraft.world.entity.ItemOwner holder) {
     var state = new ItemStackRenderState();
     Minecraft.getInstance().getItemModelResolver().updateForTopItem(state, stack, display, level, holder, seed);
     state.submit(pose, queue, light, overlay, outline);
 }
}
