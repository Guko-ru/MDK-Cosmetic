package com.mdk.cosmetic.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.event.MutableEvent;
import net.minecraftforge.eventbus.api.bus.EventBus;

public final class ForgeGuiEvent {
    private ForgeGuiEvent() {}

    public static final class Post extends MutableEvent {
        public static final EventBus<Post> BUS = EventBus.create(Post.class);
        private final GuiGraphics graphics;
        private final DeltaTracker time;

        public Post(GuiGraphics graphics, DeltaTracker time) {
            this.graphics = graphics;
            this.time = time;
        }

        public GuiGraphics getGuiGraphics() { return graphics; }
        public DeltaTracker getPartialTick() { return time; }
    }
    public static final class Layer extends MutableEvent implements net.minecraftforge.eventbus.api.event.characteristic.Cancellable {
        public static final net.minecraftforge.eventbus.api.bus.CancellableEventBus<Layer> BUS = net.minecraftforge.eventbus.api.bus.CancellableEventBus.create(Layer.class);
        private final ResourceLocation name;
        private final GuiGraphics graphics;

        public Layer(ResourceLocation name, GuiGraphics graphics) {
            this.name = name;
            this.graphics = graphics;
        }

        public ResourceLocation getName() { return name; }
        public GuiGraphics getGuiGraphics() { return graphics; }
    }
}
